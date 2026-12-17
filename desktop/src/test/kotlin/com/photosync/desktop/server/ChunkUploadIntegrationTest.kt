package com.photosync.desktop.server

import com.photosync.desktop.data.DesktopDatabaseFactory
import com.photosync.desktop.data.MediaRepository
import com.photosync.desktop.model.PairedDevice
import com.photosync.desktop.model.PairedDeviceStore
import com.photosync.desktop.storage.ThumbnailGenerator
import com.photosync.desktop.storage.UploadSessionManager
import com.photosync.shared.hashing.Sha256Hasher
import com.photosync.shared.protocol.ApiEndpoints
import com.photosync.shared.protocol.ProtocolConstants
import com.photosync.shared.protocol.UploadChunkResponse
import com.photosync.shared.protocol.UploadCompleteRequest
import com.photosync.shared.protocol.UploadCompleteResponse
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

class ChunkUploadIntegrationTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun `resumes 8_5 MB 3-chunk upload after server restart with exact byte integrity`() = runTest {
        val root = tempFolder.newFolder("chunk-restart").toPath()
        val backupRoot = root.resolve("backup")
        val tlsDir = root.resolve("tls")
        val devicesFile = root.resolve("devices.json")
        val dbFile = root.resolve("photosync.db")
        val thumbsDir = root.resolve("thumbs")

        val certManager = TlsCertificateManager(tlsDir)
        val deviceStore = PairedDeviceStore(devicesFile)
        deviceStore.upsert(PairedDevice("dev-1", "Pixel 9", "dk_ci_1", 1000L))
        val repo1 = MediaRepository(DesktopDatabaseFactory.open(dbFile))

        val chunkSize = ProtocolConstants.CHUNK_SIZE_BYTES // 4 MB
        val payload = ByteArray(chunkSize * 2 + 512 * 1024) { i -> ((i * 13) % 251).toByte() }
        val sha = Sha256Hasher.hashBytes(payload)
        val initReq = UploadInitRequest(
            fileName = "vacation_video.mp4",
            albumName = "Camera",
            fileSize = payload.size.toLong(),
            sha256 = sha,
            mimeType = "video/mp4",
            takenAtMillis = 1_700_000_000_000L,
            modifiedAtMillis = 1_700_000_000_000L,
        )

        val server1 = PhotoSyncServer(
            host = "127.0.0.1",
            requestedPort = 0,
            serverName = "Test-PC",
            tlsCertificateManager = certManager,
            deviceStore = deviceStore,
            mediaRepository = repo1,
            uploadSessionManager = UploadSessionManager(
                backupRootProvider = { backupRoot },
                mediaRepository = repo1,
                thumbnailGenerator = ThumbnailGenerator(cacheDir = thumbsDir),
            ),
        )
        val port1 = server1.start()
        val fingerprint = server1.tlsMaterial.certFingerprintFormatted
        val firstUploadId: String
        try {
            PinnedTestClient.create(fingerprint).use { client ->
                val init = client.post("https://127.0.0.1:$port1${ApiEndpoints.UPLOAD_INIT}") {
                    header(ProtocolConstants.HEADER_DEVICE_KEY, "dk_ci_1")
                    contentType(ContentType.Application.Json)
                    setBody(initReq)
                }.body<UploadInitResponse>()
                firstUploadId = init.uploadId
                assertEquals(0L, init.uploadedBytes)

                // Upload chunk 0 and chunk 1 (8 MB total)
                val c0 = client.put("https://127.0.0.1:$port1${ApiEndpoints.uploadChunk(firstUploadId)}") {
                    header(ProtocolConstants.HEADER_DEVICE_KEY, "dk_ci_1")
                    header(ProtocolConstants.HEADER_CHUNK_OFFSET, "0")
                    contentType(ContentType.Application.OctetStream)
                    setBody(payload.copyOfRange(0, chunkSize))
                }.body<UploadChunkResponse>()
                assertEquals(chunkSize.toLong(), c0.bytesReceived)

                val c1 = client.put("https://127.0.0.1:$port1${ApiEndpoints.uploadChunk(firstUploadId)}") {
                    header(ProtocolConstants.HEADER_DEVICE_KEY, "dk_ci_1")
                    header(ProtocolConstants.HEADER_CHUNK_OFFSET, chunkSize.toString())
                    contentType(ContentType.Application.OctetStream)
                    setBody(payload.copyOfRange(chunkSize, chunkSize * 2))
                }.body<UploadChunkResponse>()
                assertEquals((chunkSize * 2).toLong(), c1.bytesReceived)
            }
        } finally {
            server1.close()
            repo1.close()
        }

        // Restart server with fresh instances backed by same disk folders
        val repo2 = MediaRepository(DesktopDatabaseFactory.open(dbFile))
        val deviceStore2 = PairedDeviceStore(devicesFile)
        val server2 = PhotoSyncServer(
            host = "127.0.0.1",
            requestedPort = 0,
            serverName = "Test-PC",
            tlsCertificateManager = TlsCertificateManager(tlsDir),
            deviceStore = deviceStore2,
            mediaRepository = repo2,
            uploadSessionManager = UploadSessionManager(
                backupRootProvider = { backupRoot },
                mediaRepository = repo2,
                thumbnailGenerator = ThumbnailGenerator(cacheDir = thumbsDir),
            ),
        )
        val port2 = server2.start()
        try {
            PinnedTestClient.create(fingerprint).use { client ->
                val resumed = client.post("https://127.0.0.1:$port2${ApiEndpoints.UPLOAD_INIT}") {
                    header(ProtocolConstants.HEADER_DEVICE_KEY, "dk_ci_1")
                    contentType(ContentType.Application.Json)
                    setBody(initReq)
                }.body<UploadInitResponse>()
                assertEquals(firstUploadId, resumed.uploadId)
                assertEquals((chunkSize * 2).toLong(), resumed.uploadedBytes)

                // Negative offset and oversized payload rejected with 400
                val negOffset = client.put("https://127.0.0.1:$port2${ApiEndpoints.uploadChunk(firstUploadId)}") {
                    header(ProtocolConstants.HEADER_DEVICE_KEY, "dk_ci_1")
                    header(ProtocolConstants.HEADER_CHUNK_OFFSET, "-1")
                    contentType(ContentType.Application.OctetStream)
                    setBody(byteArrayOf(1, 2, 3))
                }
                assertEquals(HttpStatusCode.Conflict, negOffset.status)

                val oversized = client.put("https://127.0.0.1:$port2${ApiEndpoints.uploadChunk(firstUploadId)}") {
                    header(ProtocolConstants.HEADER_DEVICE_KEY, "dk_ci_1")
                    header(ProtocolConstants.HEADER_CHUNK_OFFSET, (chunkSize * 2).toString())
                    contentType(ContentType.Application.OctetStream)
                    setBody(ByteArray(1024 * 1024)) // exceeds declared 512 KB tail
                }
                assertEquals(HttpStatusCode.BadRequest, oversized.status)

                // Upload remaining 512 KB chunk
                val c2 = client.put("https://127.0.0.1:$port2${ApiEndpoints.uploadChunk(firstUploadId)}") {
                    header(ProtocolConstants.HEADER_DEVICE_KEY, "dk_ci_1")
                    header(ProtocolConstants.HEADER_CHUNK_OFFSET, (chunkSize * 2).toString())
                    contentType(ContentType.Application.OctetStream)
                    setBody(payload.copyOfRange(chunkSize * 2, payload.size))
                }.body<UploadChunkResponse>()
                assertEquals(payload.size.toLong(), c2.bytesReceived)

                val complete = client.post("https://127.0.0.1:$port2${ApiEndpoints.uploadComplete(firstUploadId)}") {
                    header(ProtocolConstants.HEADER_DEVICE_KEY, "dk_ci_1")
                    contentType(ContentType.Application.Json)
                    setBody(UploadCompleteRequest(sha256 = sha))
                }
                assertEquals(HttpStatusCode.OK, complete.status)
                val completeBody = complete.body<UploadCompleteResponse>()
                val finalFile = backupRoot.resolve(completeBody.storedRelativePath)
                assertContentEquals(payload, Files.readAllBytes(finalFile))
            }
        } finally {
            server2.close()
            repo2.close()
        }
    }
}
