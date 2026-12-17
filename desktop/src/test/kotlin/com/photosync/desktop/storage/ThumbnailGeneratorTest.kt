package com.photosync.desktop.storage

import com.photosync.desktop.data.DesktopDatabaseFactory
import com.photosync.desktop.data.MediaRepository
import com.photosync.desktop.model.MediaItemRecord
import com.photosync.desktop.model.PairedDevice
import com.photosync.desktop.model.PairedDeviceStore
import com.photosync.desktop.server.PhotoSyncServer
import com.photosync.desktop.server.PinnedTestClient
import com.photosync.desktop.server.TlsCertificateManager
import com.photosync.shared.protocol.ApiEndpoints
import com.photosync.shared.protocol.ProtocolConstants
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.statement.readRawBytes
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.test.runTest
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.awt.Color
import java.awt.image.BufferedImage
import java.io.ByteArrayInputStream
import java.nio.file.Files
import javax.imageio.ImageIO
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class ThumbnailGeneratorTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun `generates cached JPEG thumbnail preserving aspect ratio and serves GET thumb`() = runTest {
        val root = tempFolder.newFolder("thumbs").toPath()
        val cacheDir = root.resolve("cache")
        val sourceFile = root.resolve("wide_photo.png")

        val source = BufferedImage(1200, 600, BufferedImage.TYPE_INT_ARGB).apply {
            val g = createGraphics()
            g.color = Color(40, 120, 220, 255)
            g.fillRect(0, 0, 1200, 600)
            g.dispose()
        }
        Files.newOutputStream(sourceFile).use { ImageIO.write(source, "png", it) }

        val generator = ThumbnailGenerator(cacheDir = cacheDir, maxEdgePx = 480)
        val thumbPath = generator.getOrCreateThumbnail("m-wide", sourceFile, "image/png")
        assertNotNull(thumbPath)
        assertTrue(Files.isRegularFile(thumbPath))

        val decoded = Files.newInputStream(thumbPath).use { ImageIO.read(it) }
        assertEquals(480, decoded.width)
        assertEquals(240, decoded.height)

        // Verify GET /media/{id}/thumb endpoint
        val certManager = TlsCertificateManager(root.resolve("tls"))
        val deviceStore = PairedDeviceStore(root.resolve("devices.json"))
        deviceStore.upsert(PairedDevice("dev-1", "Pixel 9", "dk_th_1", 1000L))
        val repo = MediaRepository(DesktopDatabaseFactory.open(root.resolve("photosync.db")))
        repo.saveMedia(
            MediaItemRecord(
                id = "m-wide",
                fileName = "wide_photo.png",
                relativePath = "2026/12/wide_photo.png",
                mimeType = "image/png",
                sizeBytes = Files.size(sourceFile),
                sha256 = "c".repeat(64),
                takenAtMillis = 1000L,
                modifiedAtMillis = 1000L,
                deviceId = "dev-1",
                storedFilePath = sourceFile.toString(),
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
            thumbnailGenerator = generator,
        )
        val port = server.start()
        try {
            PinnedTestClient.create(server.tlsMaterial.certFingerprintFormatted).use { client ->
                val res = client.get("https://127.0.0.1:$port${ApiEndpoints.mediaThumb("m-wide")}") {
                    header(ProtocolConstants.HEADER_DEVICE_KEY, "dk_th_1")
                }
                assertEquals(HttpStatusCode.OK, res.status)
                val bytes = res.readRawBytes()
                val img = ImageIO.read(ByteArrayInputStream(bytes))
                assertEquals(480, img.width)
                assertEquals(240, img.height)
            }
        } finally {
            server.close()
            repo.close()
        }
    }
}
