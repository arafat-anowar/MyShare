package com.photosync.shared.mock

import com.photosync.shared.hashing.Sha256Hasher
import com.photosync.shared.protocol.AiCapabilitiesResponse
import com.photosync.shared.protocol.AiCreateJobRequest
import com.photosync.shared.protocol.AiJobStatusResponse
import com.photosync.shared.protocol.AiOperationType
import com.photosync.shared.protocol.AiRemoteJobStatus
import com.photosync.shared.protocol.ApiEndpoints
import com.photosync.shared.protocol.FilesCheckRequest
import com.photosync.shared.protocol.FilesCheckResponse
import com.photosync.shared.protocol.MediaListResponse
import com.photosync.shared.protocol.PairRequest
import com.photosync.shared.protocol.PairResponse
import com.photosync.shared.protocol.PairingQrPayload
import com.photosync.shared.protocol.PingResponse
import com.photosync.shared.protocol.ProtocolConstants
import com.photosync.shared.protocol.RemoteMediaItem
import com.photosync.shared.protocol.UploadChunkResponse
import com.photosync.shared.protocol.UploadCompleteRequest
import com.photosync.shared.protocol.UploadCompleteResponse
import com.photosync.shared.protocol.UploadInitRequest
import com.photosync.shared.protocol.UploadInitResponse
import io.ktor.http.ContentType
import io.ktor.http.HttpStatusCode
import io.ktor.network.tls.certificates.buildKeyStore
import io.ktor.serialization.kotlinx.json.json
import io.ktor.server.application.ApplicationCall
import io.ktor.server.application.install
import io.ktor.server.engine.EmbeddedServer
import io.ktor.server.engine.applicationEnvironment
import io.ktor.server.engine.connector
import io.ktor.server.engine.embeddedServer
import io.ktor.server.engine.sslConnector
import io.ktor.server.netty.Netty
import io.ktor.server.netty.NettyApplicationEngine
import io.ktor.server.plugins.contentnegotiation.ContentNegotiation
import io.ktor.server.request.header
import io.ktor.server.request.receive
import io.ktor.server.request.receiveChannel
import io.ktor.server.response.respond
import io.ktor.server.response.respondBytes
import io.ktor.server.routing.get
import io.ktor.server.routing.post
import io.ktor.server.routing.put
import io.ktor.server.routing.routing
import io.ktor.utils.io.toByteArray
import kotlinx.serialization.json.Json
import java.io.ByteArrayOutputStream
import java.security.KeyStore
import java.security.cert.X509Certificate
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

/**
 * Lightweight self-signed HTTPS mock server implementing the PhotoSync V1 API table
 * for pairing and upload verification.
 */
class MockPhotoSyncServer(
    private val host: String = "127.0.0.1",
    private val requestedPort: Int = 0,
    private val serverName: String = "Mock-PC",
    private val tokenTtlMillis: Long = 120_000L,
    private val clockMillis: () -> Long = { System.currentTimeMillis() },
    private val aiPollsBeforeComplete: Int = 1,
    private val aiResultTransform: (AiCreateJobRequest, ByteArray) -> ByteArray = { _, src -> src },
) : AutoCloseable {

    private data class PairingTokenEntry(val token: String, val expiresAtMillis: Long)
    private data class UploadSession(
        val id: String,
        val init: UploadInitRequest,
        val buffer: ByteArrayOutputStream = ByteArrayOutputStream(),
    )
    private data class AiJobSession(
        val id: String,
        val operation: AiOperationType,
        var status: AiRemoteJobStatus,
        var progressPercent: Int,
        var pollCount: Int,
        var statusMessage: String? = null,
        var errorMessage: String? = null,
        var resultBytes: ByteArray? = null,
        var resultSha256: String? = null,
    )

    private val keyPassword = "photosync-mock-key".toCharArray()
    private val keyAlias = "photosync"
    private val keyStore: KeyStore = buildKeyStore {
        certificate(keyAlias) {
            password = String(keyPassword)
            domains = listOf("localhost", "127.0.0.1", host)
        }
    }

    val certFingerprintHex: String by lazy {
        val cert = keyStore.getCertificate(keyAlias) as X509Certificate
        Sha256Hasher.hashBytes(cert.encoded)
    }

    val certFingerprintFormatted: String
        get() = "SHA256:" + certFingerprintHex.uppercase().chunked(2).joinToString(":")

    private val activeTokens = ConcurrentHashMap<String, PairingTokenEntry>()
    private val validDeviceKeys = ConcurrentHashMap<String, String>()
    private val uploads = ConcurrentHashMap<String, UploadSession>()
    private val storedMedia = ConcurrentHashMap<String, Pair<RemoteMediaItem, ByteArray>>()
    private val aiJobs = ConcurrentHashMap<String, AiJobSession>()

    @Volatile
    var failNextAiJob: Boolean = false

    @Volatile
    var gpuCapabilities: AiCapabilitiesResponse = AiCapabilitiesResponse(
        gpuAvailable = true,
        gpuName = "NVIDIA GeForce RTX 4070",
        vramGb = 12f,
        backendName = "CUDA",
        supportedOperations = AiOperationType.entries,
    )

    private var server: EmbeddedServer<NettyApplicationEngine, NettyApplicationEngine.Configuration>? = null
    var actualPort: Int = requestedPort
        private set

    fun start(): Int {
        val env = applicationEnvironment()
        val engine = embeddedServer(
            factory = Netty,
            environment = env,
            configure = {
                sslConnector(
                    keyStore = keyStore,
                    keyAlias = keyAlias,
                    keyStorePassword = { keyPassword },
                    privateKeyPassword = { keyPassword },
                ) {
                    this.host = this@MockPhotoSyncServer.host
                    this.port = requestedPort
                }
            },
        ) {
            install(ContentNegotiation) {
                json(Json { ignoreUnknownKeys = true })
            }
            routing {
                post(ApiEndpoints.PAIR) {
                    val req = call.receive<PairRequest>()
                    val entry = activeTokens.remove(req.pairingToken)
                    if (entry == null || clockMillis() > entry.expiresAtMillis) {
                        call.respond(HttpStatusCode.Unauthorized, mapOf("error" to "Invalid or expired token"))
                        return@post
                    }
                    val deviceKey = "dk_${UUID.randomUUID()}"
                    validDeviceKeys[deviceKey] = req.deviceId
                    call.respond(
                        PairResponse(
                            deviceKey = deviceKey,
                            serverName = serverName,
                            serverVersion = "0.3-mock",
                        ),
                    )
                }

                get(ApiEndpoints.PING) {
                    if (!call.requireAuthorized()) return@get
                    call.respond(
                        PingResponse(
                            ok = true,
                            serverName = serverName,
                            serverVersion = "0.3-mock",
                        ),
                    )
                }

                post(ApiEndpoints.FILES_CHECK) {
                    if (!call.requireAuthorized()) return@post
                    val req = call.receive<FilesCheckRequest>()
                    val knownHashes = storedMedia.values.map { it.first.sha256 }.toSet()
                    call.respond(FilesCheckResponse(missingHashes = req.hashes.filterNot { it in knownHashes }))
                }

                post(ApiEndpoints.UPLOAD_INIT) {
                    if (!call.requireAuthorized()) return@post
                    val req = call.receive<UploadInitRequest>()
                    val existing = storedMedia.values.firstOrNull { it.first.sha256.equals(req.sha256, ignoreCase = true) }
                    if (existing != null) {
                        call.respond(
                            UploadInitResponse(
                                uploadId = existing.first.id,
                                uploadedBytes = req.fileSize,
                                alreadyExists = true,
                            ),
                        )
                        return@post
                    }
                    val partial = uploads.values.firstOrNull { it.init.sha256.equals(req.sha256, ignoreCase = true) }
                    if (partial != null) {
                        val received = synchronized(partial.buffer) { partial.buffer.size().toLong() }
                        call.respond(
                            UploadInitResponse(
                                uploadId = partial.id,
                                uploadedBytes = received,
                            ),
                        )
                        return@post
                    }
                    val uploadId = UUID.randomUUID().toString()
                    uploads[uploadId] = UploadSession(id = uploadId, init = req)
                    call.respond(UploadInitResponse(uploadId = uploadId))
                }

                put("/upload/{id}/chunk") {
                    if (!call.requireAuthorized()) return@put
                    val id = call.parameters["id"] ?: return@put call.respond(HttpStatusCode.BadRequest)
                    val session = uploads[id] ?: return@put call.respond(HttpStatusCode.NotFound)
                    val offsetHeader = call.request.header(ProtocolConstants.HEADER_CHUNK_OFFSET)?.toLongOrNull()
                    val bytes = call.receiveChannel().toByteArray()
                    var conflictMessage: String? = null
                    val totalReceived = synchronized(session.buffer) {
                        val currentSize = session.buffer.size().toLong()
                        val offset = offsetHeader ?: currentSize
                        if (offset > currentSize) {
                            conflictMessage = "Offset $offset exceeds received $currentSize"
                            currentSize
                        } else {
                            val overlap = (currentSize - offset).toInt()
                            if (bytes.size > overlap) {
                                session.buffer.write(bytes, overlap, bytes.size - overlap)
                            }
                            session.buffer.size().toLong()
                        }
                    }
                    if (conflictMessage != null) {
                        return@put call.respond(HttpStatusCode.Conflict, mapOf("error" to conflictMessage))
                    }
                    call.respond(
                        UploadChunkResponse(
                            uploadId = id,
                            bytesReceived = totalReceived,
                        ),
                    )
                }

                post("/upload/{id}/complete") {
                    if (!call.requireAuthorized()) return@post
                    val id = call.parameters["id"] ?: return@post call.respond(HttpStatusCode.BadRequest)
                    val session = uploads.remove(id) ?: return@post call.respond(HttpStatusCode.NotFound)
                    val req = call.receive<UploadCompleteRequest>()
                    val bytes = session.buffer.toByteArray()
                    val actualHash = Sha256Hasher.hashBytes(bytes)
                    if (!actualHash.equals(req.sha256, ignoreCase = true)) {
                        call.respond(HttpStatusCode.BadRequest, mapOf("error" to "Hash mismatch"))
                        return@post
                    }
                    val mediaId = UUID.randomUUID().toString()
                    val safeName = session.init.fileName.substringAfterLast('/').substringAfterLast('\\')
                    val item = RemoteMediaItem(
                        id = mediaId,
                        fileName = safeName,
                        relativePath = session.init.albumName?.let { "$it/$safeName" } ?: safeName,
                        mimeType = session.init.mimeType,
                        sizeBytes = bytes.size.toLong(),
                        sha256 = actualHash,
                        takenAtMillis = session.init.takenAtMillis,
                        modifiedAtMillis = session.init.modifiedAtMillis,
                    )
                    storedMedia[mediaId] = item to bytes
                    call.respond(
                        UploadCompleteResponse(
                            mediaId = mediaId,
                            storedRelativePath = item.relativePath,
                            sha256 = actualHash,
                        ),
                    )
                }

                get(ApiEndpoints.MEDIA) {
                    if (!call.requireAuthorized()) return@get
                    call.respond(MediaListResponse(items = storedMedia.values.map { it.first }))
                }

                get("/media/{id}/thumb") {
                    if (!call.requireAuthorized()) return@get
                    val id = call.parameters["id"] ?: return@get call.respond(HttpStatusCode.BadRequest)
                    val found = storedMedia[id] ?: return@get call.respond(HttpStatusCode.NotFound)
                    call.respondBytes(found.second, ContentType.parse(found.first.mimeType))
                }

                get("/media/{id}/file") {
                    if (!call.requireAuthorized()) return@get
                    val id = call.parameters["id"] ?: return@get call.respond(HttpStatusCode.BadRequest)
                    val found = storedMedia[id] ?: return@get call.respond(HttpStatusCode.NotFound)
                    call.respondBytes(found.second, ContentType.parse(found.first.mimeType))
                }

                get(ApiEndpoints.AI_CAPABILITIES) {
                    if (!call.requireAuthorized()) return@get
                    call.respond(gpuCapabilities)
                }

                post(ApiEndpoints.AI_JOBS) {
                    if (!call.requireAuthorized()) return@post
                    val req = call.receive<AiCreateJobRequest>()
                    val decoder = java.util.Base64.getDecoder()
                    val imageBytes = runCatching { decoder.decode(req.imageBase64) }.getOrNull()
                    if (imageBytes == null || imageBytes.isEmpty()) {
                        return@post call.respond(HttpStatusCode.BadRequest, mapOf("error" to "Invalid imageBase64"))
                    }
                    val actualSha = Sha256Hasher.hashBytes(imageBytes)
                    if (!actualSha.equals(req.imageSha256, ignoreCase = true)) {
                        return@post call.respond(HttpStatusCode.BadRequest, mapOf("error" to "Image hash mismatch"))
                    }
                    if (req.operation.requiresMask && req.maskPngBase64.isNullOrBlank()) {
                        return@post call.respond(HttpStatusCode.BadRequest, mapOf("error" to "Mask required for ${req.operation.displayName}"))
                    }
                    if (req.operation.requiresPrompt && req.prompt.isNullOrBlank()) {
                        return@post call.respond(HttpStatusCode.BadRequest, mapOf("error" to "Prompt required for ${req.operation.displayName}"))
                    }
                    val caps = gpuCapabilities
                    if (req.operation.isGenerativeV5 && (!caps.gpuAvailable || req.operation !in caps.supportedOperations)) {
                        return@post call.respond(
                            HttpStatusCode.ServiceUnavailable,
                            mapOf("error" to (caps.unavailableReason ?: "Compatible PC GPU required for ${req.operation.displayName}")),
                        )
                    }
                    if (failNextAiJob) {
                        failNextAiJob = false
                        val jobId = "ai_${UUID.randomUUID().toString().take(8)}"
                        val failedSession = AiJobSession(
                            id = jobId,
                            operation = req.operation,
                            status = AiRemoteJobStatus.FAILED,
                            progressPercent = 0,
                            pollCount = 0,
                            errorMessage = "PC GPU worker returned simulated failure",
                        )
                        aiJobs[jobId] = failedSession
                        return@post call.respond(failedSession.toResponse())
                    }
                    val processedBytes = aiResultTransform(req, imageBytes)
                    val processedSha = Sha256Hasher.hashBytes(processedBytes)
                    val jobId = "ai_${UUID.randomUUID().toString().take(8)}"
                    val immediateComplete = aiPollsBeforeComplete <= 0
                    val targetDevice = if (req.operation.isGenerativeV5) caps.gpuName else serverName
                    val detailSuffix = req.prompt?.trim()?.take(28)?.takeIf { it.isNotEmpty() }
                        ?: req.expandDirection?.label
                    val completionMsg = if (detailSuffix != null) {
                        "${req.operation.displayName} ($detailSuffix) ready on $targetDevice"
                    } else {
                        "Completed on $targetDevice"
                    }
                    val session = AiJobSession(
                        id = jobId,
                        operation = req.operation,
                        status = if (immediateComplete) AiRemoteJobStatus.COMPLETED else AiRemoteJobStatus.QUEUED,
                        progressPercent = if (immediateComplete) 100 else 10,
                        pollCount = 0,
                        statusMessage = if (immediateComplete) completionMsg else "Queued on $targetDevice",
                        resultBytes = processedBytes,
                        resultSha256 = processedSha,
                    )
                    aiJobs[jobId] = session
                    call.respond(HttpStatusCode.Accepted, session.toResponse())
                }

                get("/ai/jobs/{id}") {
                    if (!call.requireAuthorized()) return@get
                    val id = call.parameters["id"] ?: return@get call.respond(HttpStatusCode.BadRequest)
                    val session = aiJobs[id] ?: return@get call.respond(HttpStatusCode.NotFound)
                    val snapshot = synchronized(session) {
                        if (!session.status.isTerminal) {
                            session.pollCount += 1
                            if (session.pollCount > aiPollsBeforeComplete) {
                                session.status = AiRemoteJobStatus.COMPLETED
                                session.progressPercent = 100
                                session.statusMessage = "Completed on $serverName"
                            } else {
                                session.status = AiRemoteJobStatus.PROCESSING
                                val stepFraction = session.pollCount.toFloat() / (aiPollsBeforeComplete + 1).toFloat()
                                session.progressPercent = (20 + (stepFraction * 70f).toInt()).coerceIn(20, 95)
                                session.statusMessage = "Running ${session.operation.displayName} on PC"
                            }
                        }
                        session.toResponse()
                    }
                    call.respond(snapshot)
                }

                get("/ai/jobs/{id}/result") {
                    if (!call.requireAuthorized()) return@get
                    val id = call.parameters["id"] ?: return@get call.respond(HttpStatusCode.BadRequest)
                    val session = aiJobs[id] ?: return@get call.respond(HttpStatusCode.NotFound)
                    val bytes = synchronized(session) {
                        if (session.status != AiRemoteJobStatus.COMPLETED) null else session.resultBytes
                    } ?: return@get call.respond(HttpStatusCode.Conflict, mapOf("error" to "Job not completed"))
                    call.respondBytes(bytes, ContentType.Image.JPEG)
                }

                post("/ai/jobs/{id}/cancel") {
                    if (!call.requireAuthorized()) return@post
                    val id = call.parameters["id"] ?: return@post call.respond(HttpStatusCode.BadRequest)
                    val session = aiJobs[id] ?: return@post call.respond(HttpStatusCode.NotFound)
                    val snapshot = synchronized(session) {
                        if (!session.status.isTerminal) {
                            session.status = AiRemoteJobStatus.CANCELLED
                            session.statusMessage = "Cancelled by phone"
                        }
                        session.toResponse()
                    }
                    call.respond(snapshot)
                }
            }
        }.start(wait = false)

        server = engine
        actualPort = kotlinx.coroutines.runBlocking {
            engine.engine.resolvedConnectors().first().port
        }
        return actualPort
    }

    fun issuePairingPayload(advertiseIp: String = host): PairingQrPayload {
        val token = "tok_${UUID.randomUUID().toString().take(8)}"
        activeTokens[token] = PairingTokenEntry(
            token = token,
            expiresAtMillis = clockMillis() + tokenTtlMillis,
        )
        return PairingQrPayload(
            ip = advertiseIp,
            port = actualPort,
            certFingerprint = certFingerprintFormatted,
            pairingToken = token,
        )
    }

    fun registerDeviceKey(deviceKey: String, deviceId: String = "test-device") {
        validDeviceKeys[deviceKey] = deviceId
    }

    fun seedRemoteMedia(item: RemoteMediaItem, bytes: ByteArray) {
        storedMedia[item.id] = item to bytes
    }

    private suspend fun ApplicationCall.requireAuthorized(): Boolean {
        val key = request.header(ProtocolConstants.HEADER_DEVICE_KEY)
        if (key.isNullOrBlank() || !validDeviceKeys.containsKey(key)) {
            respond(HttpStatusCode.Unauthorized, mapOf("error" to "Missing or invalid device key"))
            return false
        }
        return true
    }

    private fun AiJobSession.toResponse(): AiJobStatusResponse = AiJobStatusResponse(
        jobId = id,
        operation = operation,
        status = status,
        progressPercent = progressPercent,
        statusMessage = statusMessage,
        errorMessage = errorMessage,
        resultSha256 = if (status == AiRemoteJobStatus.COMPLETED) resultSha256 else null,
        resultSizeBytes = if (status == AiRemoteJobStatus.COMPLETED) resultBytes?.size?.toLong() else null,
    )

    override fun close() {
        server?.stop(100, 500)
        server = null
    }
}
