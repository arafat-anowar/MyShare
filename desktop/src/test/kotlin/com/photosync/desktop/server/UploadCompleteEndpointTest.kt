package com.photosync.desktop.server

import com.photosync.desktop.data.DesktopDatabaseFactory
import com.photosync.desktop.data.MediaRepository
import com.photosync.desktop.model.PairedDevice
import com.photosync.desktop.model.PairedDeviceStore
import com.photosync.desktop.storage.UploadSessionManager
import com.photosync.shared.hashing.Sha256Hasher
import com.photosync.shared.protocol.ApiEndpoints
import com.photosync.shared.protocol.MediaListResponse
import com.photosync.shared.protocol.ProtocolConstants
import com.photosync.shared.protocol.UploadCompleteRequest
import com.photosync.shared.protocol.UploadCompleteResponse
import com.photosync.shared.protocol.UploadInitRequest
import com.photosync.shared.protocol.UploadInitResponse
import io.ktor.client.call.body
import io.ktor.client.request.get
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
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class UploadCompleteEndpointTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun `completing upload verifies SHA-256, moves file to backup root, and lists in GET media`() = runTest {
        val root = tempFolder.newFolder("up-complete").toPath()
        val backupRoot = root.resolve("backup")
        val certManager = TlsCertificateManager(root.resolve("tls"))
        val deviceStore = PairedDeviceStore(root.resolve("devices.json"))
        deviceStore.upsert(PairedDevice("dev-1", "Pixel 9", "dk_comp_1", 1000L))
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
            val payload = "PhotoSync end-to-end upload bytes".toByteArray(Charsets.UTF_8)
            val sha = Sha256Hasher.hashBytes(payload)

            PinnedTestClient.create(server.tlsMaterial.certFingerprintFormatted).use { client ->
                val init = client.post("https://127.0.0.1:$port${ApiEndpoints.UPLOAD_INIT}") {
                    header(ProtocolConstants.HEADER_DEVICE_KEY, "dk_comp_1")
                    contentType(ContentType.Application.Json)
                    setBody(
                        UploadInitRequest(
                            fileName = "sunset.jpg",
                            albumName = "Camera",
                            fileSize = payload.size.toLong(),
                            sha256 = sha,
                            mimeType = "image/jpeg",
                            takenAtMillis = 1_700_000_000_000L,
                            modifiedAtMillis = 1_700_000_000_000L,
                        ),
                    )
                }.body<UploadInitResponse>()

                client.put("https://127.0.0.1:$port${ApiEndpoints.uploadChunk(init.uploadId)}") {
                    header(ProtocolConstants.HEADER_DEVICE_KEY, "dk_comp_1")
                    header(ProtocolConstants.HEADER_CHUNK_OFFSET, "0")
                    contentType(ContentType.Application.OctetStream)
                    setBody(payload)
                }

                val completeRes = client.post("https://127.0.0.1:$port${ApiEndpoints.uploadComplete(init.uploadId)}") {
                    header(ProtocolConstants.HEADER_DEVICE_KEY, "dk_comp_1")
                    contentType(ContentType.Application.Json)
                    setBody(UploadCompleteRequest(sha256 = sha))
                }
                assertEquals(HttpStatusCode.OK, completeRes.status)
                val body = completeRes.body<UploadCompleteResponse>()
                assertEquals(sha, body.sha256)

                val savedFile = backupRoot.resolve(body.storedRelativePath)
                assertTrue(Files.isRegularFile(savedFile))
                assertContentEquals(payload, Files.readAllBytes(savedFile))
                assertFalse(Files.exists(sessionManager.tempDir().resolve("${init.uploadId}.part")))

                val mediaList = client.get("https://127.0.0.1:$port${ApiEndpoints.MEDIA}") {
                    header(ProtocolConstants.HEADER_DEVICE_KEY, "dk_comp_1")
                }.body<MediaListResponse>()
                assertEquals(1, mediaList.items.size)
                assertEquals(body.mediaId, mediaList.items.first().id)
            }
        } finally {
            server.close()
            repo.close()
        }
    }

    @Test
    fun `hash mismatch during complete rejects with 400 and cleans temp file without storing`() = runTest {
        val root = tempFolder.newFolder("up-corrupt").toPath()
        val backupRoot = root.resolve("backup")
        val certManager = TlsCertificateManager(root.resolve("tls"))
        val deviceStore = PairedDeviceStore(root.resolve("devices.json"))
        deviceStore.upsert(PairedDevice("dev-1", "Pixel 9", "dk_comp_2", 1000L))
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
            val declared = "Expected original content".toByteArray(Charsets.UTF_8)
            val corrupt = "Corrupted payload!!".toByteArray(Charsets.UTF_8)
            val expectedSha = Sha256Hasher.hashBytes(declared)

            PinnedTestClient.create(server.tlsMaterial.certFingerprintFormatted).use { client ->
                val init = client.post("https://127.0.0.1:$port${ApiEndpoints.UPLOAD_INIT}") {
                    header(ProtocolConstants.HEADER_DEVICE_KEY, "dk_comp_2")
                    contentType(ContentType.Application.Json)
                    setBody(
                        UploadInitRequest(
                            fileName = "corrupt.jpg",
                            fileSize = corrupt.size.toLong(),
                            sha256 = expectedSha,
                            mimeType = "image/jpeg",
                            modifiedAtMillis = 1000L,
                        ),
                    )
                }.body<UploadInitResponse>()

                client.put("https://127.0.0.1:$port${ApiEndpoints.uploadChunk(init.uploadId)}") {
                    header(ProtocolConstants.HEADER_DEVICE_KEY, "dk_comp_2")
                    header(ProtocolConstants.HEADER_CHUNK_OFFSET, "0")
                    contentType(ContentType.Application.OctetStream)
                    setBody(corrupt)
                }

                val completeRes = client.post("https://127.0.0.1:$port${ApiEndpoints.uploadComplete(init.uploadId)}") {
                    header(ProtocolConstants.HEADER_DEVICE_KEY, "dk_comp_2")
                    contentType(ContentType.Application.Json)
                    setBody(UploadCompleteRequest(sha256 = expectedSha))
                }
                assertEquals(HttpStatusCode.BadRequest, completeRes.status)
                assertFalse(Files.exists(sessionManager.tempDir().resolve("${init.uploadId}.part")))
                assertTrue(repo.listAllMedia().isEmpty())
            }
        } finally {
            server.close()
            repo.close()
        }
    }
}
