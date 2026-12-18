package com.photosync.desktop.editor

import com.photosync.desktop.data.DesktopDatabaseFactory
import com.photosync.desktop.data.LibraryMediaItem
import com.photosync.desktop.data.MediaRepository
import com.photosync.desktop.model.MediaItemRecord
import com.photosync.desktop.storage.FileHashing
import com.photosync.desktop.storage.ThumbnailGenerator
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
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

class PhotoEditEngineTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private fun quadrantImage(width: Int = 40, height: Int = 20): BufferedImage {
        val img = BufferedImage(width, height, BufferedImage.TYPE_INT_RGB)
        val g = img.createGraphics()
        try {
            g.color = Color.RED
            g.fillRect(0, 0, width / 2, height / 2)
            g.color = Color.GREEN
            g.fillRect(width / 2, 0, width / 2, height / 2)
            g.color = Color.BLUE
            g.fillRect(0, height / 2, width / 2, height / 2)
            g.color = Color.YELLOW
            g.fillRect(width / 2, height / 2, width / 2, height / 2)
        } finally {
            g.dispose()
        }
        return img
    }

    @Test
    fun `rotates, flips, and crops without mutating orientation rules`() {
        val src = quadrantImage(width = 40, height = 20)

        val rotated90 = PhotoEditEngine.applyOrientation(
            src,
            PhotoTransformState(rotationDegrees = 90),
        )
        assertEquals(20, rotated90.width)
        assertEquals(40, rotated90.height)

        val flippedH = PhotoEditEngine.applyOrientation(
            src,
            PhotoTransformState(flipHorizontal = true),
        )
        assertEquals(Color.GREEN.rgb, flippedH.getRGB(2, 2))
        assertEquals(Color.RED.rgb, flippedH.getRGB(37, 2))

        val croppedBottomRight = PhotoEditEngine.applyRecipe(
            src,
            PhotoEditRecipe(
                transform = PhotoTransformState(
                    cropRect = CropRect(left = 0.5f, top = 0.5f, right = 1.0f, bottom = 1.0f),
                ),
            ),
        )
        assertEquals(20, croppedBottomRight.width)
        assertEquals(10, croppedBottomRight.height)
        assertEquals(Color.YELLOW.rgb, croppedBottomRight.getRGB(5, 5))

        val squareCrop = CropRect.centeredForAspectRatio(1f, 40, 20)
        assertEquals(0.25f, squareCrop.left, 0.001f)
        assertEquals(0.75f, squareCrop.right, 0.001f)
    }

    @Test
    fun `applies brightness, warmth, mono, and sepia color grading accurately`() {
        val neutral = BufferedImage(10, 10, BufferedImage.TYPE_INT_RGB).apply {
            val g = createGraphics()
            g.color = Color(120, 80, 60)
            g.fillRect(0, 0, 10, 10)
            g.dispose()
        }

        val brighter = PhotoEditEngine.applyColorGrade(
            neutral,
            ColorAdjustments(brightness = 0.5f),
            PhotoFilterPreset.ORIGINAL,
        )
        val bColor = Color(brighter.getRGB(5, 5))
        assertTrue(bColor.red > 120 && bColor.green > 80 && bColor.blue > 60)

        val mono = PhotoEditEngine.applyColorGrade(
            neutral,
            ColorAdjustments(),
            PhotoFilterPreset.MONO,
        )
        val mColor = Color(mono.getRGB(5, 5))
        assertEquals(mColor.red, mColor.green)
        assertEquals(mColor.green, mColor.blue)

        val sepia = PhotoEditEngine.applyColorGrade(
            neutral,
            ColorAdjustments(),
            PhotoFilterPreset.SEPIA,
        )
        val sColor = Color(sepia.getRGB(5, 5))
        assertTrue(sColor.red >= sColor.green && sColor.green >= sColor.blue)
    }

    @Test
    fun `saveEditedCopy creates conflict-free edited file, preserves original bytes, and persists Room item`() = runTest {
        val root = tempFolder.newFolder("edit-save").toPath()
        val backupRoot = root.resolve("backup")
        val origDir = backupRoot.resolve("2026").resolve("06")
        Files.createDirectories(origDir)

        val origFile = origDir.resolve("sunset.png")
        Files.newOutputStream(origFile).use { ImageIO.write(quadrantImage(40, 20), "png", it) }
        val origBytes = Files.readAllBytes(origFile)
        val origSha = FileHashing.sha256(origFile)

        val repo = MediaRepository(DesktopDatabaseFactory.open(root.resolve("photosync.db")))
        val thumbs = ThumbnailGenerator(cacheDir = root.resolve("thumbs"))
        val ts = 1_781_000_000_000L // June 2026 UTC
        val origRecord = MediaItemRecord(
            id = "orig-1",
            fileName = "sunset.png",
            relativePath = "2026/06/sunset.png",
            mimeType = "image/png",
            sizeBytes = origBytes.size.toLong(),
            sha256 = origSha,
            takenAtMillis = ts,
            modifiedAtMillis = ts,
            deviceId = "dev-1",
            storedFilePath = origFile.toString(),
            createdAtMillis = ts,
        )
        repo.saveMedia(origRecord, albumName = "Trips", latitude = 23.81, longitude = 90.41)

        try {
            val sourceItem = repo.listLibraryMedia().single()
            val recipe = PhotoEditRecipe(
                transform = PhotoTransformState(rotationDegrees = 90),
            )
            val saved1 = PhotoEditEngine.saveEditedCopy(
                sourceItem = sourceItem,
                recipe = recipe,
                backupRoot = backupRoot,
                mediaRepository = repo,
                thumbnailGenerator = thumbs,
                zoneId = ZoneOffset.UTC,
            )
            val saved2 = PhotoEditEngine.saveEditedCopy(
                sourceItem = sourceItem,
                recipe = recipe,
                backupRoot = backupRoot,
                mediaRepository = repo,
                thumbnailGenerator = thumbs,
                zoneId = ZoneOffset.UTC,
            )

            // Original must remain byte-for-byte intact
            assertContentEquals(origBytes, Files.readAllBytes(origFile))
            assertEquals("sunset_edited.png", saved1.record.fileName)
            assertEquals("sunset_edited (1).png", saved2.record.fileName)
            assertNotEquals(origRecord.id, saved1.record.id)
            assertEquals(23.81, saved1.latitude)
            assertEquals(3, repo.listLibraryMedia().size)

            val savedImg = ImageIO.read(Paths.get(saved1.record.storedFilePath).toFile())
            assertEquals(20, savedImg.width)
            assertEquals(40, savedImg.height)
            assertTrue(Files.isRegularFile(thumbs.thumbnailPathFor(saved1.record.id)))
        } finally {
            repo.close()
        }
    }
}
