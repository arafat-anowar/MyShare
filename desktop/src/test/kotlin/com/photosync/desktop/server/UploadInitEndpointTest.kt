package com.photosync.desktop.server

import com.photosync.desktop.data.DesktopDatabaseFactory
import com.photosync.desktop.data.MediaRepository
import com.photosync.desktop.model.MediaItemRecord
import com.photosync.desktop.model.PairedDevice
import com.photosync.desktop.model.PairedDeviceStore
import com.photosync.desktop.storage.UploadSessionManager
import com.photosync.shared.protocol.ApiEndpoints
import com.photosync.shared.protocol.ProtocolConstants
import com.photosync.shared.protocol.UploadInitRequest
import io.ktor.client.call.body
import io.ktor.client.request.header
import io.ktor.client.request.post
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
import kotlin.test.assertTrue

class UploadInitEndpointTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun `POST upload init accepts video larger than 2 GiB without narrowing file size`() = runTest {
        val root = tempFolder.newFolder("large-video-init").toPath()
        val backupRoot = root.resolve("backup")
        val certManager = TlsCertificateManager(root.resolve("tls"))
        val deviceStore = PairedDeviceStore(root.resolve("devices.json"))
        deviceStore.upsert(PairedDevice("dev-1", "Pixel 9", "dk_large_video", 1000L))
        val repo = MediaRepository(DesktopDatabaseFactory.open(root.resolve("photosync.db")))
        val sessionManager = UploadSessionManager(
            backupRootProvider = { backupRoot },
            mediaRepository = repo,
            usableSpaceProvider = { Long.MAX_VALUE },
            uploadReserveBytes = 0L,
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
        val videoSize = 2L * 1024L * 1024L * 1024L + 1L
        try {
            PinnedTestClient.create(server.tlsMaterial.certFingerprintFormatted).use { client ->
                val response = client.post("https://127.0.0.1:$port${ApiEndpoints.UPLOAD_INIT}") {
                    header(ProtocolConstants.HEADER_DEVICE_KEY, "dk_large_video")
                    contentType(ContentType.Application.Json)
                    setBody(
                        UploadInitRequest(
                            fileName = "large_video.mp4",
                            fileSize = videoSize,
                            sha256 = "c".repeat(64),
                            mimeType = "video/mp4",
                            modifiedAtMillis = 2000L,
                        ),
                    )
                }

                assertEquals(HttpStatusCode.OK, response.status)
                val init = response.body<com.photosync.shared.protocol.UploadInitResponse>()
                assertFalse(init.alreadyExists)
                assertEquals(videoSize, sessionManager.getSession(init.uploadId)?.init?.fileSize)
                assertEquals(0L, init.uploadedBytes)
            }
        } finally {
            server.close()
            repo.close()
        }
    }

    @Test
    fun `POST upload init creates new session, detects duplicates, and resumes partial sessions`() = runTest {
        val root = tempFolder.newFolder("up-init").toPath()
        val backupRoot = root.resolve("backup")
        val existingFile = backupRoot.resolve("existing.jpg")
        Files.createDirectories(backupRoot)
        Files.write(existingFile, byteArrayOf(1, 2, 3))

        val certManager = TlsCertificateManager(root.resolve("tls"))
        val deviceStore = PairedDeviceStore(root.resolve("devices.json"))
        deviceStore.upsert(PairedDevice("dev-1", "Pixel 9", "dk_ui_1", 1000L))

        val repo = MediaRepository(DesktopDatabaseFactory.open(root.resolve("photosync.db")))
        val existingHash = "a".repeat(64)
        repo.saveMedia(
            MediaItemRecord(
                id = "m-existing",
                fileName = "existing.jpg",
                relativePath = "2026/12/existing.jpg",
                mimeType = "image/jpeg",
                sizeBytes = 3L,
                sha256 = existingHash,
                takenAtMillis = 1000L,
                modifiedAtMillis = 1000L,
                deviceId = "dev-1",
                storedFilePath = existingFile.toString(),
                createdAtMillis = 1000L,
            ),
        )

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
            PinnedTestClient.create(server.tlsMaterial.certFingerprintFormatted).use { client ->
                // 1. Existing file returns alreadyExists = true
                val dupRes = client.post("https://127.0.0.1:$port${ApiEndpoints.UPLOAD_INIT}") {
                    header(ProtocolConstants.HEADER_DEVICE_KEY, "dk_ui_1")
                    contentType(ContentType.Application.Json)
                    setBody(
                        UploadInitRequest(
                            fileName = "existing.jpg",
                            fileSize = 3L,
                            sha256 = existingHash.uppercase(),
                            mimeType = "image/jpeg",
                            modifiedAtMillis = 1000L,
                        ),
                    )
                }
                assertEquals(HttpStatusCode.OK, dupRes.status)
                val dupBody = dupRes.body<com.photosync.shared.protocol.UploadInitResponse>()
                assertTrue(dupBody.alreadyExists)
                assertEquals("m-existing", dupBody.uploadId)

                // 2. New file starts at offset 0
                val newHash = "b".repeat(64)
                val initRes = client.post("https://127.0.0.1:$port${ApiEndpoints.UPLOAD_INIT}") {
                    header(ProtocolConstants.HEADER_DEVICE_KEY, "dk_ui_1")
                    contentType(ContentType.Application.Json)
                    setBody(
                        UploadInitRequest(
                            fileName = "new_photo.jpg",
                            fileSize = 1000L,
                            sha256 = newHash,
                            mimeType = "image/jpeg",
                            modifiedAtMillis = 2000L,
                        ),
                    )
                }
                assertEquals(HttpStatusCode.OK, initRes.status)
                val initBody = initRes.body<com.photosync.shared.protocol.UploadInitResponse>()
                assertFalse(initBody.alreadyExists)
                assertEquals(0L, initBody.uploadedBytes)
                assertEquals(ProtocolConstants.CHUNK_SIZE_BYTES, initBody.chunkSizeBytes)

                // Simulate partial bytes written to temp file and restart session manager
                val active = sessionManager.getSession(initBody.uploadId)!!
                Files.write(active.tempFile, ByteArray(256))

                val restartedManager = UploadSessionManager(backupRootProvider = { backupRoot }, mediaRepository = repo)
                val resumed = restartedManager.initUpload(
                    deviceId = "dev-1",
                    request = UploadInitRequest(
                        fileName = "new_photo.jpg",
                        fileSize = 1000L,
                        sha256 = newHash,
                        mimeType = "image/jpeg",
                        modifiedAtMillis = 2000L,
                    ),
                )
                assertEquals(initBody.uploadId, resumed.uploadId)
                assertEquals(256L, resumed.uploadedBytes)
                assertFalse(resumed.alreadyExists)
            }
        } finally {
            server.close()
            repo.close()
        }
    }
}
