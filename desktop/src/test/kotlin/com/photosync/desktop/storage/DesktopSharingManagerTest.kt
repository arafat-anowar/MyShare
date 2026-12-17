package com.photosync.desktop.storage

import com.photosync.desktop.data.LibraryMediaItem
import com.photosync.desktop.model.MediaItemRecord
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.awt.datatransfer.DataFlavor
import java.awt.image.BufferedImage
import java.nio.file.Files
import java.nio.file.Path
import javax.imageio.ImageIO
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class DesktopSharingManagerTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private fun item(id: String, path: Path, mimeType: String = "image/jpeg"): LibraryMediaItem = LibraryMediaItem(
        record = MediaItemRecord(
            id = id,
            fileName = path.fileName.toString(),
            relativePath = "2026/06/${path.fileName}",
            mimeType = mimeType,
            sizeBytes = if (Files.exists(path)) Files.size(path) else 0L,
            sha256 = id.padEnd(64, 'a'),
            takenAtMillis = 1_700_000_000_000L,
            modifiedAtMillis = 1_700_000_000_000L,
            deviceId = "dev-1",
            storedFilePath = path.toString(),
            createdAtMillis = 1_700_000_000_000L,
        ),
        albumName = "Camera",
    )

    @Test
    fun `buildTransferable attaches image and fileList flavor for single image and fileList only for multi-select`() {
        val root = tempFolder.newFolder("share-clip").toPath()
        val imgPath = root.resolve("photo.png")
        val buffered = BufferedImage(4, 4, BufferedImage.TYPE_INT_RGB)
        Files.newOutputStream(imgPath).use { ImageIO.write(buffered, "png", it) }

        val videoPath = root.resolve("clip.mp4")
        Files.write(videoPath, byteArrayOf(1, 2, 3, 4))

        val (singleTransferable, singleSkipped) = DesktopSharingManager.buildTransferable(
            listOf(item("1", imgPath, "image/png")),
        )
        assertEquals(0, singleSkipped)
        assertNotNull(singleTransferable)
        assertTrue(singleTransferable.isDataFlavorSupported(DataFlavor.javaFileListFlavor))
        assertTrue(singleTransferable.isDataFlavorSupported(DataFlavor.imageFlavor))

        val (multiTransferable, multiSkipped) = DesktopSharingManager.buildTransferable(
            listOf(
                item("1", imgPath, "image/png"),
                item("2", videoPath, "video/mp4"),
                item("3", root.resolve("missing.jpg")),
            ),
        )
        assertEquals(1, multiSkipped)
        assertNotNull(multiTransferable)
        assertTrue(multiTransferable.isDataFlavorSupported(DataFlavor.javaFileListFlavor))
        assertFalse(multiTransferable.isDataFlavorSupported(DataFlavor.imageFlavor))
        @Suppress("UNCHECKED_CAST")
        val files = multiTransferable.getTransferData(DataFlavor.javaFileListFlavor) as List<*>
        assertEquals(2, files.size)
    }

    @Test
    fun `exportToFolder copies multiple files without overwriting existing conflicts`() {
        val root = tempFolder.newFolder("share-export").toPath()
        val srcDir = root.resolve("src")
        val exportDir = root.resolve("export")
        Files.createDirectories(srcDir)
        Files.createDirectories(exportDir)

        val p1 = srcDir.resolve("holiday.jpg").also { Files.write(it, "first".toByteArray()) }
        val p2 = root.resolve("other").also { Files.createDirectories(it) }.resolve("holiday.jpg")
            .also { Files.write(it, "second".toByteArray()) }
        Files.write(exportDir.resolve("holiday.jpg"), "pre-existing".toByteArray())

        val outcome = DesktopSharingManager.exportToFolder(
            items = listOf(item("a", p1), item("b", p2), item("c", root.resolve("gone.jpg"))),
            destinationDir = exportDir,
        )

        assertEquals(2, outcome.exportedFiles.size)
        assertEquals(1, outcome.skippedCount)
        assertEquals("pre-existing", Files.readString(exportDir.resolve("holiday.jpg")))
        assertEquals("first", Files.readString(exportDir.resolve("holiday (1).jpg")))
        assertEquals("second", Files.readString(exportDir.resolve("holiday (2).jpg")))
    }
}
