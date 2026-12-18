package com.photosync.desktop.smart

import com.photosync.desktop.data.DesktopDatabaseFactory
import com.photosync.desktop.data.LibraryMediaItem
import com.photosync.desktop.data.MediaRepository
import com.photosync.desktop.model.MediaItemRecord
import kotlinx.coroutines.test.runTest
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.awt.Color
import java.awt.Font
import java.awt.RenderingHints
import java.awt.image.BufferedImage
import java.nio.file.Files
import javax.imageio.ImageIO
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class SmartPhotoAnalyzerTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private fun sharpLandscape(): BufferedImage {
        val img = BufferedImage(160, 120, BufferedImage.TYPE_INT_RGB)
        val g = img.createGraphics()
        try {
            // Blue sky upper half, textured green hills lower half
            g.color = Color(80, 150, 235)
            g.fillRect(0, 0, 160, 58)
            g.color = Color(45, 145, 65)
            g.fillRect(0, 58, 160, 62)
            g.color = Color(25, 95, 35)
            for (x in 0 until 160 step 8) {
                g.drawLine(x, 60, x + 4, 118)
                g.fillRect(x + 2, 75, 3, 20)
            }
        } finally {
            g.dispose()
        }
        return img
    }

    private fun blurredBlankImage(): BufferedImage {
        val img = BufferedImage(160, 120, BufferedImage.TYPE_INT_RGB)
        val g = img.createGraphics()
        try {
            g.color = Color(128, 130, 134)
            g.fillRect(0, 0, 160, 120)
        } finally {
            g.dispose()
        }
        return img
    }

    private fun portraitWithSkinFace(skinTone: Color, bg: Color = Color(40, 55, 70)): BufferedImage {
        val img = BufferedImage(120, 120, BufferedImage.TYPE_INT_RGB)
        val g = img.createGraphics()
        try {
            g.color = bg
            g.fillRect(0, 0, 120, 120)
            g.color = skinTone
            g.fillOval(38, 22, 44, 54)
        } finally {
            g.dispose()
        }
        return img
    }

    private fun documentWithText(line: String): BufferedImage {
        val img = BufferedImage(260, 100, BufferedImage.TYPE_INT_RGB)
        val g = img.createGraphics()
        try {
            g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_OFF)
            g.color = Color.WHITE
            g.fillRect(0, 0, 260, 100)
            g.color = Color.BLACK
            g.font = Font(Font.SANS_SERIF, Font.BOLD, 20)
            g.drawString(line, 14, 52)
        } finally {
            g.dispose()
        }
        return img
    }

    @Test
    fun `detects scene tags, sharpness vs blur, near duplicates, face clusters, and document OCR`() {
        val landscape = sharpLandscape()
        val copyLandscape = sharpLandscape().apply { setRGB(0, 0, Color(82, 152, 236).rgb) }
        val blurry = blurredBlankImage()
        val faceA1 = portraitWithSkinFace(Color(218, 168, 136))
        val faceA2 = portraitWithSkinFace(Color(216, 166, 134), Color(70, 90, 60))
        val receipt = documentWithText("INVOICE 2026")

        val landRec = SmartPhotoAnalyzer.analyzeImage("l1", "hill.png", "2026/08/hill.png", "s1", landscape)
        val copyRec = SmartPhotoAnalyzer.analyzeImage("l2", "hill_copy.png", "2026/08/hill_copy.png", "s2", copyLandscape)
        val blurRec = SmartPhotoAnalyzer.analyzeImage("b1", "blur.png", "2026/08/blur.png", "s3", blurry)
        val f1Rec = SmartPhotoAnalyzer.analyzeImage("f1", "me1.png", "2026/08/me1.png", "s4", faceA1)
        val f2Rec = SmartPhotoAnalyzer.analyzeImage("f2", "me2.png", "2026/08/me2.png", "s5", faceA2)
        val docRec = SmartPhotoAnalyzer.analyzeImage("d1", "receipt.png", "2026/08/receipt.png", "s6", receipt)

        assertTrue("sky" in landRec.tags && "nature" in landRec.tags, "Tags were ${landRec.tags}")
        assertEquals("Nature", landRec.autoCategory)
        assertFalse(landRec.isBlurry)

        assertTrue(blurRec.isBlurry)
        assertTrue("blurry" in blurRec.tags)

        assertTrue(
            SmartPhotoAnalyzer.hammingDistance(landRec.perceptualHash, copyRec.perceptualHash) <=
                SmartPhotoAnalyzer.DEFAULT_DUPLICATE_HAMMING_MAX,
        )

        assertTrue(f1Rec.faceCount >= 1)
        assertTrue(f2Rec.faceCount >= 1)
        assertEquals("Portraits", f1Rec.autoCategory)
        val clustered = SmartPhotoAnalyzer.assignFaceClusters(listOf(f1Rec, f2Rec))
        assertNotNull(clustered[0].faceClusterId)
        assertEquals(clustered[0].faceClusterId, clustered[1].faceClusterId)

        assertEquals("Documents", docRec.autoCategory)
        assertTrue(docRec.ocrText.contains("INVOICE") || docRec.ocrText.contains("2026"), "OCR was '${docRec.ocrText}'")
    }

    @Test
    fun `indexer populates smart_media_index incrementally without recomputing unchanged sha256`() = runTest {
        val root = tempFolder.newFolder("indexer").toPath()
        val p1 = root.resolve("nature.png")
        val p2 = root.resolve("doc.png")
        Files.newOutputStream(p1).use { ImageIO.write(sharpLandscape(), "png", it) }
        Files.newOutputStream(p2).use { ImageIO.write(documentWithText("TAX 2026"), "png", it) }

        val repo = MediaRepository(DesktopDatabaseFactory.open(root.resolve("db.sqlite")))
        try {
            val m1 = MediaItemRecord("m1", "nature.png", "nature.png", "image/png", Files.size(p1), "sha_1", 1000L, 1000L, "dev", p1.toString(), 1000L)
            val m2 = MediaItemRecord("m2", "doc.png", "doc.png", "image/png", Files.size(p2), "sha_2", 2000L, 2000L, "dev", p2.toString(), 2000L)
            repo.saveMedia(m1, "Camera")
            repo.saveMedia(m2, "Camera")

            val items = listOf(LibraryMediaItem(m1, "Camera"), LibraryMediaItem(m2, "Camera"))
            val indexer = SmartGalleryIndexer(repo)

            val first = indexer.indexLibrary(items)
            assertEquals(2, first.newlyIndexed)
            assertEquals(0, first.cachedCount)
            assertEquals(2, repo.listSmartIndex().size)

            val second = indexer.indexLibrary(items)
            assertEquals(0, second.newlyIndexed)
            assertEquals(2, second.cachedCount)
        } finally {
            repo.close()
        }
    }
}
