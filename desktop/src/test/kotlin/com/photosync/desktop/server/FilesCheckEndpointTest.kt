package com.photosync.desktop.server

import com.photosync.desktop.data.DesktopDatabaseFactory
import com.photosync.desktop.data.MediaRepository
import com.photosync.desktop.model.MediaItemRecord
import com.photosync.desktop.model.PairedDevice
import com.photosync.desktop.model.PairedDeviceStore
import com.photosync.shared.protocol.ApiEndpoints
import com.photosync.shared.protocol.FilesCheckRequest
import com.photosync.shared.protocol.FilesCheckResponse
import com.photosync.shared.protocol.ProtocolConstants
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

class FilesCheckEndpointTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun `POST files check requires auth and returns only hashes missing from PC`() = runTest {
        val root = tempFolder.newFolder("fc").toPath()
        val storedFile = root.resolve("photo.jpg")
        Files.write(storedFile, byteArrayOf(7, 8, 9))

        val certManager = TlsCertificateManager(root.resolve("tls"))
        val deviceStore = PairedDeviceStore(root.resolve("devices.json"))
        deviceStore.upsert(
            PairedDevice(
                deviceId = "dev-1",
                deviceName = "Pixel 9",
                deviceKey = "dk_fc_1",
                pairedAtMillis = 1000L,
            ),
        )
        val repo = MediaRepository(DesktopDatabaseFactory.open(root.resolve("photosync.db")))
        val knownHash = "a".repeat(64)
        val missingHash = "b".repeat(64)
        repo.saveMedia(
            MediaItemRecord(
                id = "m-1",
                fileName = "photo.jpg",
                relativePath = "2026/12/photo.jpg",
                mimeType = "image/jpeg",
                sizeBytes = 3L,
                sha256 = knownHash,
                takenAtMillis = 1000L,
                modifiedAtMillis = 1000L,
                deviceId = "dev-1",
                storedFilePath = storedFile.toString(),
                createdAtMillis = 1000L,
            ),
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
                val unauth = client.post("https://127.0.0.1:$port${ApiEndpoints.FILES_CHECK}") {
                    contentType(ContentType.Application.Json)
                    setBody(FilesCheckRequest(hashes = listOf(knownHash, missingHash)))
                }
                assertEquals(HttpStatusCode.Unauthorized, unauth.status)

                val res = client.post("https://127.0.0.1:$port${ApiEndpoints.FILES_CHECK}") {
                    header(ProtocolConstants.HEADER_DEVICE_KEY, "dk_fc_1")
                    contentType(ContentType.Application.Json)
                    setBody(FilesCheckRequest(hashes = listOf(knownHash.uppercase(), missingHash)))
                }
                assertEquals(HttpStatusCode.OK, res.status)
                assertEquals(listOf(missingHash), res.body<FilesCheckResponse>().missingHashes)
            }
        } finally {
            server.close()
            repo.close()
        }
    }
}
