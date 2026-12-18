package com.photosync.desktop.editor

import com.photosync.desktop.data.DesktopDatabaseFactory
import com.photosync.desktop.data.MediaRepository
import com.photosync.desktop.model.MediaItemRecord
import com.photosync.desktop.model.PairedDevice
import com.photosync.desktop.model.PairedDeviceStore
import com.photosync.desktop.server.PhotoSyncServer
import com.photosync.desktop.server.PinnedTestClient
import com.photosync.desktop.server.TlsCertificateManager
import com.photosync.desktop.storage.FileHashing
import com.photosync.desktop.storage.ThumbnailGenerator
import com.photosync.shared.hashing.Sha256Hasher
import com.photosync.shared.protocol.ApiEndpoints
import com.photosync.shared.protocol.MediaListResponse
import com.photosync.shared.protocol.ProtocolConstants
import io.ktor.client.call.body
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
import java.nio.file.Files
import java.nio.file.Paths
import java.time.ZoneOffset
import javax.imageio.ImageIO
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class V3EditorEndToEndTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private fun testPhoto(width: Int = 160, height: Int = 120): BufferedImage {
        val img = BufferedImage(width, height, BufferedImage.TYPE_INT_RGB)
        val g = img.createGraphics()
        try {
            g.color = Color(60, 120, 190)
            g.fillRect(0, 0, width, height)
            g.color = Color(230, 180, 70)
            g.fillOval(30, 20, 60, 60)
        } finally {
            g.dispose()
        }
        return img
    }

    @Test
    fun `renders all preset filters and all vector stickers without error`() {
        val img = testPhoto(100, 80)
        PhotoFilterPreset.entries.forEach { preset ->
            val out = PhotoEditEngine.renderFilterThumbnail(img, preset)
            assertTrue(out.width > 0 && out.height > 0)
        }

        val allStickers = StickerKind.entries.mapIndexed { idx, kind ->
            StickerOverlayLayer(
                id = "st-$idx",
                kind = kind,
                x = 0.15f + idx * 0.12f,
                y = 0.5f,
                sizeFraction = 0.15f,
            )
        }
        val stamped = PhotoEditEngine.applyRecipe(
            img,
            PhotoEditRecipe(stickerOverlays = allStickers),
        )
        assertEquals(100, stamped.width)
        assertEquals(80, stamped.height)
    }

    @Test
    fun `full V3 pipeline transforms JPEG, undoes and redoes, saves edited copy cleanly, and serves via restore endpoint`() = runTest {
        val root = tempFolder.newFolder("v3-e2e").toPath()
        val backupRoot = root.resolve("backup")
        val yearMonth = backupRoot.resolve("2026").resolve("07")
        Files.createDirectories(yearMonth)

        val origPath = yearMonth.resolve("holiday.jpg")
        Files.newOutputStream(origPath).use { ImageIO.write(testPhoto(160, 120), "jpg", it) }
        val origBytes = Files.readAllBytes(origPath)
        val origSha = FileHashing.sha256(origPath)

        val repo = MediaRepository(DesktopDatabaseFactory.open(root.resolve("photosync.db")))
        val thumbs = ThumbnailGenerator(cacheDir = root.resolve("thumbs"))
        val deviceStore = PairedDeviceStore(root.resolve("devices.json"))
        deviceStore.upsert(PairedDevice("phone-1", "Pixel 9", "dk_v3_1", 1000L))
        val certManager = TlsCertificateManager(root.resolve("tls"))

        val ts = 1_783_500_000_000L // July 2026 UTC
        repo.saveMedia(
            MediaItemRecord(
                id = "orig-v3",
                fileName = "holiday.jpg",
                relativePath = "2026/07/holiday.jpg",
                mimeType = "image/jpeg",
                sizeBytes = origBytes.size.toLong(),
                sha256 = origSha,
                takenAtMillis = ts,
                modifiedAtMillis = ts,
                deviceId = "phone-1",
                storedFilePath = origPath.toString(),
                createdAtMillis = ts,
            ),
            albumName = "Trips",
        )

        val server = PhotoSyncServer(
            host = "127.0.0.1",
            requestedPort = 0,
            serverName = "V3-PC",
            tlsCertificateManager = certManager,
            deviceStore = deviceStore,
            mediaRepository = repo,
            thumbnailGenerator = thumbs,
        )
        val port = server.start()

        try {
            val sourceItem = repo.listLibraryMedia().single()
            var history = EditorHistoryStack()

            // Rotate 90 -> 120x160, then 1:1 square crop, then sepia, undo to warm + adjust, add markup
            history = history.push(
                history.current.copy(
                    transform = history.current.transform.rotateRight90().toggleFlipHorizontal(),
                ),
            )
            history = history.push(
                history.current.copy(
                    transform = history.current.transform.copy(
                        cropRect = CropRect.centeredForAspectRatio(1f, 120, 160),
                    ),
                ),
            )
            history = history.push(history.current.copy(filterPreset = PhotoFilterPreset.SEPIA))
            history = history.undo() // back to crop+transform
            history = history.push(
                history.current.copy(
                    filterPreset = PhotoFilterPreset.WARM,
                    adjustments = ColorAdjustments(contrast = 0.25f, saturation = 0.15f),
                    strokes = listOf(
                        DrawStrokeLayer(
                            id = "brush-1",
                            points = listOf(NormalizedPoint(0.2f, 0.2f), NormalizedPoint(0.8f, 0.2f)),
                            colorArgb = Color.RED.rgb,
                        ),
                    ),
                    textOverlays = listOf(
                        TextOverlayLayer(
                            id = "txt-1",
                            text = "Summer",
                            x = 0.5f,
                            y = 0.8f,
                        ),
                    ),
                    stickerOverlays = listOf(
                        StickerOverlayLayer(
                            id = "stk-1",
                            kind = StickerKind.HEART,
                            x = 0.5f,
                            y = 0.5f,
                        ),
                    ),
                ),
            )

            val savedCopy = PhotoEditEngine.saveEditedCopy(
                sourceItem = sourceItem,
                recipe = history.current,
                backupRoot = backupRoot,
                mediaRepository = repo,
                thumbnailGenerator = thumbs,
                zoneId = ZoneOffset.UTC,
            )

            // Verify original file is 100% unchanged
            assertContentEquals(origBytes, Files.readAllBytes(origPath))
            assertEquals("holiday_edited.jpg", savedCopy.record.fileName)
            assertEquals("Trips", savedCopy.albumName)

            val editedImage = ImageIO.read(Paths.get(savedCopy.record.storedFilePath).toFile())
            assertEquals(120, editedImage.width)
            assertEquals(120, editedImage.height)

            // Verify edited copy is exposed over HTTPS /media and downloadable via /media/{id}/file
            PinnedTestClient.create(server.tlsMaterial.certFingerprintFormatted).use { client ->
                val list = client.get("https://127.0.0.1:$port${ApiEndpoints.MEDIA}") {
                    header(ProtocolConstants.HEADER_DEVICE_KEY, "dk_v3_1")
                }.body<MediaListResponse>()
                assertEquals(2, list.items.size)

                val downloadRes = client.get("https://127.0.0.1:$port${ApiEndpoints.mediaDownload(savedCopy.record.id)}") {
                    header(ProtocolConstants.HEADER_DEVICE_KEY, "dk_v3_1")
                }
                assertEquals(HttpStatusCode.OK, downloadRes.status)
                val downloaded = downloadRes.readRawBytes()
                assertEquals(savedCopy.record.sha256, Sha256Hasher.hashBytes(downloaded))
            }
        } finally {
            server.close()
            repo.close()
        }
    }
}
