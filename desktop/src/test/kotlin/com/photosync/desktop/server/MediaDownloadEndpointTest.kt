package com.photosync.desktop.server

import com.photosync.desktop.data.DesktopDatabaseFactory
import com.photosync.desktop.data.MediaRepository
import com.photosync.desktop.data.SafeTrashManager
import com.photosync.desktop.model.MediaItemRecord
import com.photosync.desktop.model.PairedDevice
import com.photosync.desktop.model.PairedDeviceStore
import com.photosync.shared.hashing.Sha256Hasher
import com.photosync.shared.protocol.ApiEndpoints
import com.photosync.shared.protocol.ProtocolConstants
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.statement.readRawBytes
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.test.runTest
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.nio.file.Files
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals

class MediaDownloadEndpointTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun `serves backed-up file via phone restore endpoint, rejects unauthenticated, and excludes trash`() = runTest {
        val root = tempFolder.newFolder("download-test").toPath()
        val backupRoot = root.resolve("backup")
        val targetDir = backupRoot.resolve("2026").resolve("06")
        Files.createDirectories(targetDir)

        val payload = "EXIF_ORIGINAL_IMAGE_BYTES_123456".toByteArray(Charsets.UTF_8)
        val sha = Sha256Hasher.hashBytes(payload)
        val filePath = targetDir.resolve("vacation.jpg").also { Files.write(it, payload) }

        val certManager = TlsCertificateManager(root.resolve("tls"))
        val deviceStore = PairedDeviceStore(root.resolve("devices.json"))
        deviceStore.upsert(PairedDevice("dev-1", "Pixel 9", "dk_dl_1", 1000L))
        val repo = MediaRepository(DesktopDatabaseFactory.open(root.resolve("photosync.db")))
        val trashManager = SafeTrashManager(repo, backupRootProvider = { backupRoot })
        repo.saveMedia(
            MediaItemRecord(
                id = "m-restore-1",
                fileName = "vacation.jpg",
                relativePath = "2026/06/vacation.jpg",
                mimeType = "image/jpeg",
                sizeBytes = payload.size.toLong(),
                sha256 = sha,
                takenAtMillis = 1_700_000_000_000L,
                modifiedAtMillis = 1_700_000_000_000L,
                deviceId = "dev-1",
                storedFilePath = filePath.toString(),
                createdAtMillis = 1_700_000_000_000L,
            ),
            albumName = "Camera",
        )

        val server = PhotoSyncServer(
            host = "127.0.0.1",
            requestedPort = 0,
            serverName = "Test-PC",
            tlsCertificateManager = certManager,
            deviceStore = deviceStore,
            mediaRepository = repo,
        )
        val port = server.start()
        try {
            PinnedTestClient.create(server.tlsMaterial.certFingerprintFormatted).use { client ->
                val unauthorized = client.get("https://127.0.0.1:$port${ApiEndpoints.mediaDownload("m-restore-1")}")
                assertEquals(HttpStatusCode.Unauthorized, unauthorized.status)

                // Android ApiEndpoints.mediaDownload path (/media/{id}/file)
                val viaFileRoute = client.get("https://127.0.0.1:$port${ApiEndpoints.mediaDownload("m-restore-1")}") {
                    header(ProtocolConstants.HEADER_DEVICE_KEY, "dk_dl_1")
                }
                assertEquals(HttpStatusCode.OK, viaFileRoute.status)
                assertEquals(sha, viaFileRoute.headers["X-File-Sha256"])
                assertEquals("image/jpeg", viaFileRoute.headers[HttpHeaders.ContentType])
                val downloadedBytes = viaFileRoute.readRawBytes()
                assertContentEquals(payload, downloadedBytes)
                assertEquals(sha, Sha256Hasher.hashBytes(downloadedBytes))

                // Alias /media/{id}/download
                val viaDownloadAlias = client.get("https://127.0.0.1:$port/media/m-restore-1/download") {
                    header(ProtocolConstants.HEADER_DEVICE_KEY, "dk_dl_1")
                }
                assertEquals(HttpStatusCode.OK, viaDownloadAlias.status)
                assertContentEquals(payload, viaDownloadAlias.readRawBytes())

                // Trashed items return 404
                trashManager.moveToTrash(listOf("m-restore-1"))
                val afterTrash = client.get("https://127.0.0.1:$port${ApiEndpoints.mediaDownload("m-restore-1")}") {
                    header(ProtocolConstants.HEADER_DEVICE_KEY, "dk_dl_1")
                }
                assertEquals(HttpStatusCode.NotFound, afterTrash.status)
            }
        } finally {
            server.close()
            repo.close()
        }
    }
}
