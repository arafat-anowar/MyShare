package com.photosync.desktop.storage

import com.photosync.desktop.data.DesktopDatabaseFactory
import com.photosync.desktop.data.MediaRepository
import com.photosync.desktop.model.PairedDevice
import com.photosync.desktop.model.PairedDeviceStore
import com.photosync.desktop.server.PhotoSyncServer
import com.photosync.desktop.server.PinnedTestClient
import com.photosync.desktop.server.TlsCertificateManager
import com.photosync.shared.protocol.ApiEndpoints
import com.photosync.shared.protocol.ProtocolConstants
import com.photosync.shared.protocol.UploadInitRequest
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
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class DiskFullWarningTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun `detects low disk space below 2 GB or under 5 percent free`() {
        val oneTb = 1000L * 1024 * 1024 * 1024
        assertFalse(StorageUsageMonitor.isLowDiskSpace(usableBytes = 100L * 1024 * 1024 * 1024, totalBytes = oneTb))

        // Under 5% free on a 1 TB drive (even if > 2 GB)
        assertTrue(StorageUsageMonitor.isLowDiskSpace(usableBytes = 10L * 1024 * 1024 * 1024, totalBytes = oneTb))

        // Under 2 GB free on a 20 GB drive (even if > 5%)
        val twentyGb = 20L * 1024 * 1024 * 1024
        assertTrue(StorageUsageMonitor.isLowDiskSpace(usableBytes = 1500L * 1024 * 1024, totalBytes = twentyGb))
    }

    @Test
    fun `POST upload init rejects uploads with 507 Insufficient Storage when disk is full`() = runTest {
        val root = tempFolder.newFolder("disk-full").toPath()
        val backupRoot = root.resolve("backup")
        val certManager = TlsCertificateManager(root.resolve("tls"))
        val deviceStore = PairedDeviceStore(root.resolve("devices.json"))
        deviceStore.upsert(PairedDevice("dev-1", "Pixel 9", "dk_df_1", 1000L))
        val repo = MediaRepository(DesktopDatabaseFactory.open(root.resolve("photosync.db")))

        var simulatedFreeBytes = 10_000L
        val sessionManager = UploadSessionManager(
            backupRootProvider = { backupRoot },
            mediaRepository = repo,
            thumbnailGenerator = ThumbnailGenerator(cacheDir = root.resolve("thumbs")),
            usableSpaceProvider = { simulatedFreeBytes },
            uploadReserveBytes = 64L * 1024L,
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
            PinnedTestClient.create(server.tlsMaterial.certFingerprintFormatted).use { client ->
                val fullRes = client.post("https://127.0.0.1:$port${ApiEndpoints.UPLOAD_INIT}") {
                    header(ProtocolConstants.HEADER_DEVICE_KEY, "dk_df_1")
                    contentType(ContentType.Application.Json)
                    setBody(
                        UploadInitRequest(
                            fileName = "big.jpg",
                            fileSize = 5_000L,
                            sha256 = "a".repeat(64),
                            mimeType = "image/jpeg",
                            modifiedAtMillis = 1000L,
                        ),
                    )
                }
                assertEquals(HttpStatusCode.InsufficientStorage, fullRes.status)

                simulatedFreeBytes = 100_000_000L
                val okRes = client.post("https://127.0.0.1:$port${ApiEndpoints.UPLOAD_INIT}") {
                    header(ProtocolConstants.HEADER_DEVICE_KEY, "dk_df_1")
                    contentType(ContentType.Application.Json)
                    setBody(
                        UploadInitRequest(
                            fileName = "big.jpg",
                            fileSize = 5_000L,
                            sha256 = "a".repeat(64),
                            mimeType = "image/jpeg",
                            modifiedAtMillis = 1000L,
                        ),
                    )
                }
                assertEquals(HttpStatusCode.OK, okRes.status)
            }
        } finally {
            server.close()
            repo.close()
        }
    }
}
