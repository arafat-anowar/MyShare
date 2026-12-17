package com.photosync.desktop.ui.screens

import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.awt.image.BufferedImage
import java.nio.file.Files
import javax.imageio.ImageIO
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class PhotoInfoFormatterTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun `formats byte sizes across B, KB, MB, and GB`() {
        assertEquals("512 B", PhotoInfoFormatter.formatByteSize(512L))
        assertEquals("2.5 KB", PhotoInfoFormatter.formatByteSize(2560L))
        assertEquals("4.00 MB", PhotoInfoFormatter.formatByteSize(4L * 1024 * 1024))
        assertEquals("1.50 GB", PhotoInfoFormatter.formatByteSize((1.5 * 1024 * 1024 * 1024).toLong()))
    }

    @Test
    fun `reads image dimensions from file header without full decode`() {
        val file = tempFolder.newFile("sample.png").toPath()
        val img = BufferedImage(640, 360, BufferedImage.TYPE_INT_RGB)
        Files.newOutputStream(file).use { ImageIO.write(img, "png", it) }

        val dims = PhotoInfoFormatter.readImageDimensions(file)
        assertNotNull(dims)
        assertEquals(640 to 360, dims)

        assertNull(PhotoInfoFormatter.readImageDimensions(tempFolder.root.toPath().resolve("missing.png")))
        assertTrue(PhotoInfoFormatter.formatTimestamp(1_700_000_000_000L).isNotBlank())
    }
}
