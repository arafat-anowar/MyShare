package com.photosync.desktop.ai

import com.photosync.desktop.editor.DrawStrokeLayer
import com.photosync.desktop.editor.NormalizedPoint
import com.photosync.shared.protocol.AiOperationType
import kotlinx.coroutines.test.runTest
import org.junit.Test
import java.awt.Color
import java.awt.image.BufferedImage
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import javax.imageio.ImageIO
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

class LocalAiImageProcessorTest {

    private fun encodePng(img: BufferedImage): ByteArray = ByteArrayOutputStream().use { out ->
        ImageIO.write(img, "png", out)
        out.toByteArray()
    }

    private fun checkerboardPhoto(w: Int = 48, h: Int = 48): BufferedImage {
        val img = BufferedImage(w, h, BufferedImage.TYPE_INT_RGB)
        val g = img.createGraphics()
        g.color = Color(210, 215, 220)
        g.fillRect(0, 0, w, h)
        // Bright red object in center
        g.color = Color(220, 30, 30)
        g.fillRect(w / 3, h / 3, w / 3, h / 3)
        g.dispose()
        return img
    }

    private fun grayPhoto(w: Int = 32, h: Int = 32): BufferedImage {
        val img = BufferedImage(w, h, BufferedImage.TYPE_INT_RGB)
        val g = img.createGraphics()
        g.color = Color(90, 90, 90)
        g.fillRect(0, 0, w, h / 2)
        g.color = Color(180, 180, 180)
        g.fillRect(0, h / 2, w, h / 2)
        g.dispose()
        return img
    }

    @Test
    fun `eraseObject inpaints red box using mask encoded from strokes`() = runTest {
        val processor = LocalAiImageProcessor()
        val src = checkerboardPhoto(48, 48)
        val maskBytes = LocalAiImageProcessor.encodeMaskPngFromStrokes(
            width = 48,
            height = 48,
            strokes = listOf(
                DrawStrokeLayer(
                    id = "m1",
                    points = listOf(NormalizedPoint(0.5f, 0.5f)),
                    colorArgb = 0xFFFFFFFF.toInt(),
                    widthFraction = 0.45f,
                ),
            ),
        )
        val out = processor.execute(
            AiWorkInput(
                jobId = "j-erase",
                operation = AiOperationType.ERASE_OBJECT,
                fileName = "test.png",
                imageBytes = encodePng(src),
                maskPngBytes = maskBytes,
                intensity = 0.8f,
                prompt = null,
                expandDirection = null,
                stylePreset = null,
            ),
        ) { _, _ -> }

        val decoded = ByteArrayInputStream(out.bytes).use { ImageIO.read(it) }
        val center = Color(decoded.getRGB(24, 24))
        // Red object replaced close to background gray (~210)
        assertTrue(center.green > 160 && center.blue > 160)
    }

    @Test
    fun `executes remove background, replace background, blur bg, enhance, upscale 2x and 4x, restore, colorize, and deblur`() = runTest {
        val processor = LocalAiImageProcessor()
        val srcBytes = encodePng(checkerboardPhoto(40, 30))

        suspend fun runOp(op: AiOperationType, style: String? = null): BufferedImage {
            val res = processor.execute(
                AiWorkInput(
                    jobId = "j-${op.name}",
                    operation = op,
                    fileName = "sample.png",
                    imageBytes = srcBytes,
                    maskPngBytes = null,
                    intensity = 0.8f,
                    prompt = null,
                    expandDirection = null,
                    stylePreset = style,
                ),
            ) { _, _ -> }
            return ByteArrayInputStream(res.bytes).use { ImageIO.read(it) }
        }

        val removed = runOp(AiOperationType.REMOVE_BACKGROUND)
        assertTrue(removed.colorModel.hasAlpha())

        val replaced = runOp(AiOperationType.REMOVE_BACKGROUND, style = "Studio White")
        val cornerColor = Color(replaced.getRGB(1, 1))
        assertTrue(cornerColor.red > 220 && cornerColor.green > 220 && cornerColor.blue > 220)

        val blurredBg = runOp(AiOperationType.BLUR_BACKGROUND)
        assertEquals(40, blurredBg.width)

        val enhanced = runOp(AiOperationType.ENHANCE)
        assertEquals(40, enhanced.width)

        val up2 = runOp(AiOperationType.UPSCALE_2X)
        assertEquals(80, up2.width)
        assertEquals(60, up2.height)

        val up4 = runOp(AiOperationType.UPSCALE_4X)
        assertEquals(160, up4.width)
        assertEquals(120, up4.height)

        val restored = runOp(AiOperationType.RESTORE)
        assertEquals(40, restored.width)

        val deblurred = runOp(AiOperationType.DEBLUR)
        assertEquals(40, deblurred.width)

        val colorizedOut = processor.execute(
            AiWorkInput(
                jobId = "j-col",
                operation = AiOperationType.COLORIZE,
                fileName = "bw.png",
                imageBytes = encodePng(grayPhoto()),
                maskPngBytes = null,
                intensity = 0.9f,
                prompt = null,
                expandDirection = null,
                stylePreset = null,
            ),
        ) { _, _ -> }
        val colorized = ByteArrayInputStream(colorizedOut.bytes).use { ImageIO.read(it) }
        val cTop = Color(colorized.getRGB(16, 8))
        assertNotEquals(cTop.red, cTop.blue)
    }
}
