package com.photosync.desktop.server

import com.photosync.desktop.data.DesktopDatabaseFactory
import com.photosync.desktop.data.MediaRepository
import com.photosync.desktop.model.PairedDevice
import com.photosync.desktop.model.PairedDeviceStore
import com.photosync.desktop.storage.UploadSessionManager
import com.photosync.shared.hashing.Sha256Hasher
import com.photosync.shared.protocol.ApiEndpoints
import com.photosync.shared.protocol.ProtocolConstants
import com.photosync.shared.protocol.UploadChunkResponse
import com.photosync.shared.protocol.UploadInitRequest
import com.photosync.shared.protocol.UploadInitResponse
import io.ktor.client.call.body
import io.ktor.client.request.header
import io.ktor.client.request.post
import io.ktor.client.request.put
import io.ktor.client.request.setBody
import io.ktor.http.ContentType
import io.ktor.http.HttpStatusCode
import io.ktor.http.contentType
import kotlinx.coroutines.test.runTest
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.nio.file.Files
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals

class ChunkUploadEndpointTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun `PUT chunk writes sequentially, deduplicates overlapping retries, and rejects future offsets`() = runTest {
        val root = tempFolder.newFolder("chunks").toPath()
        val backupRoot = root.resolve("backup")
        val certManager = TlsCertificateManager(root.resolve("tls"))
        val deviceStore = PairedDeviceStore(root.resolve("devices.json"))
        deviceStore.upsert(PairedDevice("dev-1", "Pixel 9", "dk_chunk_1", 1000L))
        val repo = MediaRepository(DesktopDatabaseFactory.open(root.resolve("photosync.db")))
        val sessionManager = UploadSessionManager(backupRootProvider = { backupRoot }, mediaRepository = repo)

        val server = PhotoSyncServer(
            host = "127.0.0.1",
            requestedPort = 0,
            serverName = "Test-PC",
            tlsCertificateManager = certManager,
            deviceStore = deviceStore,
            mediaRepository = repo,
            uploadSessionManager = sessionManager,
        )
        val port = server.start()
        try {
            val payload = ByteArray(4 * 1024 * 1024 + 1024) { idx -> (idx % 251).toByte() }
            val sha = Sha256Hasher.hashBytes(payload)

            PinnedTestClient.create(server.tlsMaterial.certFingerprintFormatted).use { client ->
                val init = client.post("https://127.0.0.1:$port${ApiEndpoints.UPLOAD_INIT}") {
                    header(ProtocolConstants.HEADER_DEVICE_KEY, "dk_chunk_1")
                    contentType(ContentType.Application.Json)
                    setBody(
                        UploadInitRequest(
                            fileName = "big_photo.jpg",
                            fileSize = payload.size.toLong(),
                            sha256 = sha,
                            mimeType = "image/jpeg",
                            modifiedAtMillis = 1000L,
                        ),
                    )
                }.body<UploadInitResponse>()

                val split = 4 * 1024 * 1024
                val firstChunk = payload.copyOfRange(0, split)
                val secondChunk = payload.copyOfRange(split, payload.size)

                // Chunk 1
                val res1 = client.put("https://127.0.0.1:$port${ApiEndpoints.uploadChunk(init.uploadId)}") {
                    header(ProtocolConstants.HEADER_DEVICE_KEY, "dk_chunk_1")
                    header(ProtocolConstants.HEADER_CHUNK_OFFSET, "0")
                    contentType(ContentType.Application.OctetStream)
                    setBody(firstChunk)
                }
                assertEquals(HttpStatusCode.OK, res1.status)
                assertEquals(split.toLong(), res1.body<UploadChunkResponse>().bytesReceived)

                // Retry overlapping chunk at offset 0 -> stays at split bytes
                val retryRes = client.put("https://127.0.0.1:$port${ApiEndpoints.uploadChunk(init.uploadId)}") {
                    header(ProtocolConstants.HEADER_DEVICE_KEY, "dk_chunk_1")
                    header(ProtocolConstants.HEADER_CHUNK_OFFSET, "0")
                    contentType(ContentType.Application.OctetStream)
                    setBody(firstChunk)
                }
                assertEquals(HttpStatusCode.OK, retryRes.status)
                assertEquals(split.toLong(), retryRes.body<UploadChunkResponse>().bytesReceived)

                // Future offset must return 409 Conflict
                val gapRes = client.put("https://127.0.0.1:$port${ApiEndpoints.uploadChunk(init.uploadId)}") {
                    header(ProtocolConstants.HEADER_DEVICE_KEY, "dk_chunk_1")
                    header(ProtocolConstants.HEADER_CHUNK_OFFSET, (split + 100).toString())
                    contentType(ContentType.Application.OctetStream)
                    setBody(secondChunk)
                }
                assertEquals(HttpStatusCode.Conflict, gapRes.status)

                // Unknown uploadId returns 404
                val missingRes = client.put("https://127.0.0.1:$port${ApiEndpoints.uploadChunk("no-such-id")}") {
                    header(ProtocolConstants.HEADER_DEVICE_KEY, "dk_chunk_1")
                    header(ProtocolConstants.HEADER_CHUNK_OFFSET, "0")
                    contentType(ContentType.Application.OctetStream)
                    setBody(byteArrayOf(1, 2, 3))
                }
                assertEquals(HttpStatusCode.NotFound, missingRes.status)

                // Chunk 2 completes temp file
                val res2 = client.put("https://127.0.0.1:$port${ApiEndpoints.uploadChunk(init.uploadId)}") {
                    header(ProtocolConstants.HEADER_DEVICE_KEY, "dk_chunk_1")
                    header(ProtocolConstants.HEADER_CHUNK_OFFSET, split.toString())
                    contentType(ContentType.Application.OctetStream)
                    setBody(secondChunk)
                }
                assertEquals(HttpStatusCode.OK, res2.status)
                assertEquals(payload.size.toLong(), res2.body<UploadChunkResponse>().bytesReceived)

                val stagedBytes = Files.readAllBytes(sessionManager.getSession(init.uploadId)!!.tempFile)
                assertContentEquals(payload, stagedBytes)
            }
        } finally {
            server.close()
            repo.close()
        }
    }
}
