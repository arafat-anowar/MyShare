package com.photosync.desktop.server

import com.photosync.desktop.data.DesktopDatabaseFactory
import com.photosync.desktop.data.MediaRepository
import com.photosync.desktop.model.PairedDevice
import com.photosync.desktop.model.PairedDeviceStore
import com.photosync.desktop.storage.ThumbnailGenerator
import com.photosync.desktop.storage.UploadSessionManager
import com.photosync.shared.hashing.Sha256Hasher
import com.photosync.shared.protocol.ApiEndpoints
import com.photosync.shared.protocol.FilesCheckRequest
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
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class UnpairDeviceTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun `unpairing revokes device key, cancels staged uploads, and keeps backed-up files safe`() = runTest {
        val root = tempFolder.newFolder("unpair").toPath()
        val backupRoot = root.resolve("backup")
        val certManager = TlsCertificateManager(root.resolve("tls"))
        val deviceStore = PairedDeviceStore(root.resolve("devices.json"))
        deviceStore.upsert(PairedDevice("dev-1", "Pixel 9", "dk_unpair_1", 1000L))
        deviceStore.upsert(PairedDevice("dev-2", "Pixel 8", "dk_keep_2", 1000L))

        val repo = MediaRepository(DesktopDatabaseFactory.open(root.resolve("photosync.db")))
        val sessionManager = UploadSessionManager(
            backupRootProvider = { backupRoot },
            mediaRepository = repo,
            thumbnailGenerator = ThumbnailGenerator(cacheDir = root.resolve("thumbs")),
        )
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
            val savedPayload = "Keep this photo safe".toByteArray()
            val savedSha = Sha256Hasher.hashBytes(savedPayload)

            PinnedTestClient.create(server.tlsMaterial.certFingerprintFormatted).use { client ->
                // Complete one photo from dev-1
                val doneInit = client.post("https://127.0.0.1:$port${ApiEndpoints.UPLOAD_INIT}") {
                    header(ProtocolConstants.HEADER_DEVICE_KEY, "dk_unpair_1")
                    contentType(ContentType.Application.Json)
                    setBody(
                        UploadInitRequest(
                            fileName = "keep_me.jpg",
                            fileSize = savedPayload.size.toLong(),
                            sha256 = savedSha,
                            mimeType = "image/jpeg",
                            takenAtMillis = 1_700_000_000_000L,
                            modifiedAtMillis = 1_700_000_000_000L,
                        ),
                    )
                }.body<UploadInitResponse>()
                client.put("https://127.0.0.1:$port${ApiEndpoints.uploadChunk(doneInit.uploadId)}") {
                    header(ProtocolConstants.HEADER_DEVICE_KEY, "dk_unpair_1")
                    header(ProtocolConstants.HEADER_CHUNK_OFFSET, "0")
                    contentType(ContentType.Application.OctetStream)
                    setBody(savedPayload)
                }
                val completed = client.post("https://127.0.0.1:$port${ApiEndpoints.uploadComplete(doneInit.uploadId)}") {
                    header(ProtocolConstants.HEADER_DEVICE_KEY, "dk_unpair_1")
                    contentType(ContentType.Application.Json)
                    setBody(UploadCompleteRequest(sha256 = savedSha))
                }.body<UploadCompleteResponse>()

                // Start an incomplete upload from dev-1
                val pendingInit = client.post("https://127.0.0.1:$port${ApiEndpoints.UPLOAD_INIT}") {
                    header(ProtocolConstants.HEADER_DEVICE_KEY, "dk_unpair_1")
                    contentType(ContentType.Application.Json)
                    setBody(
                        UploadInitRequest(
                            fileName = "in_flight.jpg",
                            fileSize = 1000L,
                            sha256 = "e".repeat(64),
                            mimeType = "image/jpeg",
                            modifiedAtMillis = 1000L,
                        ),
                    )
                }.body<UploadInitResponse>()
                assertNotNull(sessionManager.getSession(pendingInit.uploadId))

                // Perform desktop unpair for dev-1
                val cancelled = sessionManager.cancelSessionsForDevice("dev-1")
                assertEquals(1, cancelled)
                assertTrue(deviceStore.remove("dev-1"))
                assertNull(sessionManager.getSession(pendingInit.uploadId))
                assertFalse(Files.exists(sessionManager.tempDir().resolve("${pendingInit.uploadId}.part")))

                // dev-1 is rejected across all authenticated routes
                assertEquals(
                    HttpStatusCode.Unauthorized,
                    client.get("https://127.0.0.1:$port${ApiEndpoints.PING}") {
                        header(ProtocolConstants.HEADER_DEVICE_KEY, "dk_unpair_1")
                    }.status,
                )
                assertEquals(
                    HttpStatusCode.Unauthorized,
                    client.post("https://127.0.0.1:$port${ApiEndpoints.FILES_CHECK}") {
                        header(ProtocolConstants.HEADER_DEVICE_KEY, "dk_unpair_1")
                        contentType(ContentType.Application.Json)
                        setBody(FilesCheckRequest(hashes = listOf(savedSha)))
                    }.status,
                )
                assertEquals(
                    HttpStatusCode.Unauthorized,
                    client.get("https://127.0.0.1:$port${ApiEndpoints.MEDIA}") {
                        header(ProtocolConstants.HEADER_DEVICE_KEY, "dk_unpair_1")
                    }.status,
                )

                // Other paired devices still work & backed-up file remains intact
                assertEquals(
                    HttpStatusCode.OK,
                    client.get("https://127.0.0.1:$port${ApiEndpoints.PING}") {
                        header(ProtocolConstants.HEADER_DEVICE_KEY, "dk_keep_2")
                    }.status,
                )
                assertTrue(Files.isRegularFile(backupRoot.resolve(completed.storedRelativePath)))
            }
        } finally {
            server.close()
            repo.close()
        }
    }
}
