package com.photosync.desktop.server

import com.photosync.desktop.DesktopAppConfig
import com.photosync.desktop.ai.AiWorkerManager
import com.photosync.desktop.data.MediaRepository
import com.photosync.shared.protocol.AiCreateJobRequest
import com.photosync.desktop.model.PairedDevice
import com.photosync.desktop.model.PairedDeviceStore
import com.photosync.desktop.storage.ChunkWriteResult
import com.photosync.desktop.storage.InsufficientDiskSpaceException
import com.photosync.desktop.storage.ThumbnailGenerator
import com.photosync.desktop.storage.UploadCompleteResult
import com.photosync.desktop.storage.UploadSessionManager
import com.photosync.shared.protocol.ApiEndpoints
import com.photosync.shared.protocol.FilesCheckRequest
import com.photosync.shared.protocol.FilesCheckResponse
import com.photosync.shared.protocol.MediaListResponse
import com.photosync.shared.protocol.PairRequest
import com.photosync.shared.protocol.PairResponse
import com.photosync.shared.protocol.PingResponse
import com.photosync.shared.protocol.ProtocolConstants
import com.photosync.shared.protocol.UploadChunkResponse
import com.photosync.shared.protocol.UploadCompleteRequest
import com.photosync.shared.protocol.UploadInitRequest
import io.ktor.http.ContentDisposition
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.serialization.kotlinx.json.json
import io.ktor.server.application.ApplicationCall
import io.ktor.server.application.install
import io.ktor.server.engine.EmbeddedServer
import io.ktor.server.engine.applicationEnvironment
import io.ktor.server.engine.embeddedServer
import io.ktor.server.engine.sslConnector
import io.ktor.server.netty.Netty
import io.ktor.server.netty.NettyApplicationEngine
import io.ktor.server.plugins.contentnegotiation.ContentNegotiation
import io.ktor.server.request.header
import io.ktor.server.request.receive
import io.ktor.server.request.receiveChannel
import io.ktor.server.response.header
import io.ktor.server.response.respond
import io.ktor.server.response.respondBytes
import io.ktor.server.response.respondOutputStream
import io.ktor.server.routing.Routing
import io.ktor.server.routing.get
import io.ktor.server.routing.post
import io.ktor.server.routing.put
import io.ktor.server.routing.routing
import io.ktor.utils.io.toByteArray
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import java.net.InetAddress

data class ServerStatus(
    val running: Boolean = false,
    val port: Int = 0,
    val certFingerprintFormatted: String = "",
    val errorMessage: String? = null,
)

/**
 * Embedded Ktor Netty HTTPS server hosting the PhotoSync local-network API.
 */
class PhotoSyncServer(
    private val host: String = "0.0.0.0",
    private val requestedPort: Int = DEFAULT_PORT,
    val serverName: String = resolveHostName(),
    private val tlsCertificateManager: TlsCertificateManager = TlsCertificateManager(),
    private val deviceStore: PairedDeviceStore = PairedDeviceStore(),
    private val pairingManager: PairingManager = PairingManager(),
    private val mediaRepository: MediaRepository? = null,
    private val thumbnailGenerator: ThumbnailGenerator = ThumbnailGenerator(),
    private val uploadSessionManager: UploadSessionManager = UploadSessionManager(
        mediaRepository = mediaRepository,
        thumbnailGenerator = thumbnailGenerator,
    ),
    private val aiWorkerManager: AiWorkerManager? = null,
    private val clockMillis: () -> Long = { System.currentTimeMillis() },
    private val extraRoutes: Routing.() -> Unit = {},
) : AutoCloseable {

    private var engine: EmbeddedServer<NettyApplicationEngine, NettyApplicationEngine.Configuration>? = null
    private val _status = MutableStateFlow(ServerStatus())
    val status: StateFlow<ServerStatus> = _status.asStateFlow()
    private val _syncPaused = MutableStateFlow(false)
    val syncPaused: StateFlow<Boolean> = _syncPaused.asStateFlow()

    fun setSyncPaused(paused: Boolean) {
        _syncPaused.value = paused
    }

    val tlsMaterial: ServerTlsMaterial by lazy {
        tlsCertificateManager.loadOrCreate(extraDomains = listOf(host))
    }

    val actualPort: Int
        get() = _status.value.port

    @Synchronized
    fun start(): Int {
        engine?.let {
            return _status.value.port
        }

        val tls = tlsMaterial
        val env = applicationEnvironment()
        val created = embeddedServer(
            factory = Netty,
            environment = env,
            configure = {
                sslConnector(
                    keyStore = tls.keyStore,
                    keyAlias = tls.keyAlias,
                    keyStorePassword = { tls.keyPassword },
                    privateKeyPassword = { tls.keyPassword },
                ) {
                    this.host = this@PhotoSyncServer.host
                    this.port = requestedPort
                }
            },
        ) {
            install(ContentNegotiation) {
                json(Json { ignoreUnknownKeys = true })
            }
            routing {
                post(ApiEndpoints.PAIR) {
                    val req = runCatching { call.receive<PairRequest>() }.getOrNull()
                    if (req == null || req.deviceId.isBlank() || req.deviceName.isBlank()) {
                        call.respond(HttpStatusCode.BadRequest, mapOf("error" to "Invalid pairing request"))
                        return@post
                    }
                    if (!pairingManager.consumeToken(req.pairingToken)) {
                        call.respond(HttpStatusCode.Unauthorized, mapOf("error" to "Invalid or expired pairing token"))
                        return@post
                    }
                    val allowed = pairingManager.awaitUserApproval(
                        deviceId = req.deviceId.trim(),
                        deviceName = req.deviceName.trim(),
                    )
                    if (!allowed) {
                        call.respond(HttpStatusCode.Forbidden, mapOf("error" to "Pairing declined on PC"))
                        return@post
                    }

                    val now = clockMillis()
                    val deviceKey = pairingManager.generateDeviceKey()
                    deviceStore.upsert(
                        PairedDevice(
                            deviceId = req.deviceId.trim(),
                            deviceName = req.deviceName.trim(),
                            deviceKey = deviceKey,
                            pairedAtMillis = now,
                            lastSeenMillis = now,
                        ),
                    )
                    call.respond(
                        PairResponse(
                            deviceKey = deviceKey,
                            serverName = serverName,
                            serverVersion = DesktopAppConfig.APP_VERSION,
                            protocolVersion = ProtocolConstants.PROTOCOL_VERSION,
                        ),
                    )
                }

                get(ApiEndpoints.PING) {
                    requireAuthorizedDevice(call) ?: return@get
                    call.respond(
                        PingResponse(
                            ok = true,
                            serverName = serverName,
                            serverVersion = DesktopAppConfig.APP_VERSION,
                            protocolVersion = ProtocolConstants.PROTOCOL_VERSION,
                        ),
                    )
                }

                post(ApiEndpoints.FILES_CHECK) {
                    requireAuthorizedDevice(call) ?: return@post
                    if (!ensureSyncActive(call)) return@post
                    val req = runCatching { call.receive<FilesCheckRequest>() }.getOrNull()
                    if (req == null) {
                        call.respond(HttpStatusCode.BadRequest, mapOf("error" to "Invalid files check request"))
                        return@post
                    }
                    val missing = mediaRepository?.findMissingHashes(req.hashes) ?: req.hashes
                    call.respond(FilesCheckResponse(missingHashes = missing))
                }

                post(ApiEndpoints.UPLOAD_INIT) {
                    val device = requireAuthorizedDevice(call) ?: return@post
                    if (!ensureSyncActive(call)) return@post
                    val req = runCatching { call.receive<UploadInitRequest>() }.getOrNull()
                    if (req == null) {
                        call.respond(HttpStatusCode.BadRequest, mapOf("error" to "Invalid upload init request"))
                        return@post
                    }
                    val response = runCatching {
                        uploadSessionManager.initUpload(deviceId = device.deviceId, request = req)
                    }.getOrElse { err ->
                        val status = if (err is InsufficientDiskSpaceException) {
                            HttpStatusCode.InsufficientStorage
                        } else {
                            HttpStatusCode.BadRequest
                        }
                        call.respond(status, mapOf("error" to (err.message ?: "Invalid upload metadata")))
                        return@post
                    }
                    call.respond(response)
                }

                put("/upload/{id}/chunk") {
                    requireAuthorizedDevice(call) ?: return@put
                    if (!ensureSyncActive(call)) return@put
                    val id = call.parameters["id"]
                    if (id.isNullOrBlank()) {
                        call.respond(HttpStatusCode.BadRequest, mapOf("error" to "Missing upload id"))
                        return@put
                    }
                    val offsetHeader = call.request.header(ProtocolConstants.HEADER_CHUNK_OFFSET)
                    val offset = if (offsetHeader != null) {
                        offsetHeader.toLongOrNull() ?: return@put call.respond(
                            HttpStatusCode.BadRequest,
                            mapOf("error" to "Invalid chunk offset"),
                        )
                    } else {
                        null
                    }
                    val bytes = call.receiveChannel().toByteArray()
                    when (val result = uploadSessionManager.appendChunk(id, offset, bytes)) {
                        ChunkWriteResult.NotFound ->
                            call.respond(HttpStatusCode.NotFound, mapOf("error" to "Unknown upload session"))
                        is ChunkWriteResult.OffsetConflict ->
                            call.respond(
                                HttpStatusCode.Conflict,
                                mapOf("error" to "Offset ${result.requestedOffset} exceeds received ${result.currentSize}"),
                            )
                        is ChunkWriteResult.SizeExceeded ->
                            call.respond(
                                HttpStatusCode.BadRequest,
                                mapOf("error" to "Chunk exceeds declared file size ${result.expectedMax}"),
                            )
                        is ChunkWriteResult.Success ->
                            call.respond(
                                UploadChunkResponse(
                                    uploadId = id,
                                    bytesReceived = result.bytesReceived,
                                ),
                            )
                    }
                }

                post("/upload/{id}/complete") {
                    requireAuthorizedDevice(call) ?: return@post
                    if (!ensureSyncActive(call)) return@post
                    val id = call.parameters["id"]
                    if (id.isNullOrBlank()) {
                        call.respond(HttpStatusCode.BadRequest, mapOf("error" to "Missing upload id"))
                        return@post
                    }
                    val req = runCatching { call.receive<UploadCompleteRequest>() }.getOrNull()
                    if (req == null) {
                        call.respond(HttpStatusCode.BadRequest, mapOf("error" to "Invalid upload complete request"))
                        return@post
                    }
                    when (val result = uploadSessionManager.completeUpload(id, req.sha256)) {
                        UploadCompleteResult.NotFound ->
                            call.respond(HttpStatusCode.NotFound, mapOf("error" to "Unknown upload session"))
                        is UploadCompleteResult.HashMismatch ->
                            call.respond(HttpStatusCode.BadRequest, mapOf("error" to result.reason))
                        is UploadCompleteResult.Success ->
                            call.respond(result.response)
                    }
                }

                get(ApiEndpoints.MEDIA) {
                    requireAuthorizedDevice(call) ?: return@get
                    val items = mediaRepository?.listAllMedia()?.map { it.toRemoteMediaItem() }.orEmpty()
                    call.respond(MediaListResponse(items = items))
                }

                get("/media/{id}/thumb") {
                    requireAuthorizedDevice(call) ?: return@get
                    val id = call.parameters["id"]
                    if (id.isNullOrBlank()) {
                        call.respond(HttpStatusCode.BadRequest, mapOf("error" to "Missing media id"))
                        return@get
                    }
                    val item = mediaRepository?.findActiveMediaById(id)
                    if (item == null) {
                        call.respond(HttpStatusCode.NotFound, mapOf("error" to "Media not found"))
                        return@get
                    }
                    val bytes = thumbnailGenerator.readThumbnailBytes(
                        mediaId = item.id,
                        sourcePath = java.nio.file.Paths.get(item.storedFilePath),
                        mimeType = item.mimeType,
                    )
                    if (bytes == null) {
                        call.respond(HttpStatusCode.NotFound, mapOf("error" to "Thumbnail unavailable"))
                        return@get
                    }
                    call.respondBytes(bytes, ContentType.Image.JPEG)
                }

                get("/media/{id}/file") {
                    respondMediaDownload(call)
                }

                get("/media/{id}/download") {
                    respondMediaDownload(call)
                }

                get(ApiEndpoints.AI_CAPABILITIES) {
                    requireAuthorizedDevice(call) ?: return@get
                    val worker = aiWorkerManager
                    if (worker == null) {
                        call.respond(HttpStatusCode.ServiceUnavailable, mapOf("error" to "AI worker unavailable"))
                        return@get
                    }
                    call.respond(worker.capabilities)
                }

                post(ApiEndpoints.AI_JOBS) {
                    requireAuthorizedDevice(call) ?: return@post
                    val worker = aiWorkerManager
                    if (worker == null) {
                        call.respond(HttpStatusCode.ServiceUnavailable, mapOf("error" to "AI worker unavailable"))
                        return@post
                    }
                    val req = runCatching { call.receive<AiCreateJobRequest>() }.getOrNull()
                    if (req == null) {
                        call.respond(HttpStatusCode.BadRequest, mapOf("error" to "Invalid AI job request"))
                        return@post
                    }
                    worker.submit(req).onSuccess { status ->
                        call.respond(HttpStatusCode.Accepted, status)
                    }.onFailure { err ->
                        val code = if (err is IllegalStateException) {
                            HttpStatusCode.Forbidden
                        } else {
                            HttpStatusCode.BadRequest
                        }
                        call.respond(code, mapOf("error" to (err.message ?: "AI job rejected")))
                    }
                }

                get("/ai/jobs/{id}") {
                    requireAuthorizedDevice(call) ?: return@get
                    val worker = aiWorkerManager
                    val id = call.parameters["id"]
                    if (worker == null || id.isNullOrBlank()) {
                        call.respond(HttpStatusCode.NotFound, mapOf("error" to "AI job not found"))
                        return@get
                    }
                    val status = worker.getStatus(id)
                    if (status == null) {
                        call.respond(HttpStatusCode.NotFound, mapOf("error" to "AI job not found"))
                    } else {
                        call.respond(status)
                    }
                }

                get("/ai/jobs/{id}/result") {
                    requireAuthorizedDevice(call) ?: return@get
                    val worker = aiWorkerManager
                    val id = call.parameters["id"]
                    if (worker == null || id.isNullOrBlank()) {
                        call.respond(HttpStatusCode.NotFound, mapOf("error" to "AI job not found"))
                        return@get
                    }
                    val status = worker.getStatus(id)
                    if (status == null) {
                        call.respond(HttpStatusCode.NotFound, mapOf("error" to "AI job not found"))
                        return@get
                    }
                    val result = worker.readResult(id)
                    if (result == null) {
                        call.respond(
                            HttpStatusCode.Conflict,
                            mapOf("error" to "AI job is ${status.status.name}"),
                        )
                        return@get
                    }
                    val (bytes, snap) = result
                    snap.resultSha256?.let { sha -> call.response.header("X-File-Sha256", sha) }
                    val contentType = runCatching {
                        ContentType.parse(snap.resultMimeType ?: "image/png")
                    }.getOrDefault(ContentType.Image.PNG)
                    call.respondBytes(bytes, contentType)
                }

                post("/ai/jobs/{id}/cancel") {
                    requireAuthorizedDevice(call) ?: return@post
                    val worker = aiWorkerManager
                    val id = call.parameters["id"]
                    if (worker == null || id.isNullOrBlank()) {
                        call.respond(HttpStatusCode.NotFound, mapOf("error" to "AI job not found"))
                        return@post
                    }
                    val cancelled = worker.cancel(id)
                    if (cancelled == null) {
                        call.respond(HttpStatusCode.NotFound, mapOf("error" to "AI job not found"))
                    } else {
                        call.respond(cancelled)
                    }
                }
                extraRoutes()
            }
        }.start(wait = false)

        val resolvedPort = runBlocking {
            created.engine.resolvedConnectors().first().port
        }
        engine = created
        _status.value = ServerStatus(
            running = true,
            port = resolvedPort,
            certFingerprintFormatted = tls.certFingerprintFormatted,
        )
        return resolvedPort
    }

    private suspend fun respondMediaDownload(call: ApplicationCall) {
        requireAuthorizedDevice(call) ?: return
        val id = call.parameters["id"]
        if (id.isNullOrBlank()) {
            call.respond(HttpStatusCode.BadRequest, mapOf("error" to "Missing media id"))
            return
        }
        val item = mediaRepository?.findActiveMediaById(id)
        if (item == null) {
            call.respond(HttpStatusCode.NotFound, mapOf("error" to "Media not found"))
            return
        }
        val path = java.nio.file.Paths.get(item.storedFilePath)
        if (!java.nio.file.Files.isRegularFile(path)) {
            call.respond(HttpStatusCode.NotFound, mapOf("error" to "Backed-up file missing on disk"))
            return
        }
        val contentType = runCatching { ContentType.parse(item.mimeType) }
            .getOrDefault(ContentType.Application.OctetStream)
        val safeFileName = item.fileName.replace('"', '_')
        call.response.header("X-File-Sha256", item.sha256)
        call.response.header(
            HttpHeaders.ContentDisposition,
            ContentDisposition.Attachment.withParameter(
                ContentDisposition.Parameters.FileName,
                safeFileName,
            ).toString(),
        )
        call.respondOutputStream(
            contentType = contentType,
            contentLength = runCatching { java.nio.file.Files.size(path) }.getOrNull(),
        ) {
            java.nio.file.Files.newInputStream(path).use { input ->
                input.copyTo(this)
            }
        }
    }

    private suspend fun ensureSyncActive(call: ApplicationCall): Boolean {
        if (_syncPaused.value) {
            call.respond(HttpStatusCode.ServiceUnavailable, mapOf("error" to "Sync is paused on PC"))
            return false
        }
        return true
    }

    suspend fun requireAuthorizedDevice(call: ApplicationCall): PairedDevice? {
        val key = call.request.header(ProtocolConstants.HEADER_DEVICE_KEY)?.trim()
        val matched = if (key.isNullOrEmpty()) null else deviceStore.findByDeviceKey(key)
        if (matched == null) {
            call.respond(HttpStatusCode.Unauthorized, mapOf("error" to "Missing or invalid device key"))
            return null
        }
        deviceStore.touchLastSeen(matched.deviceId, clockMillis())
        return matched
    }

    @Synchronized
    override fun close() {
        engine?.stop(gracePeriodMillis = 200, timeoutMillis = 1000)
        engine = null
        _status.value = ServerStatus(running = false, port = 0)
    }

    companion object {
        const val DEFAULT_PORT = 8443

        fun resolveHostName(): String =
            runCatching { InetAddress.getLocalHost().hostName }
                .getOrNull()
                ?.takeIf { it.isNotBlank() }
                ?: "PhotoSync-PC"
    }
}
