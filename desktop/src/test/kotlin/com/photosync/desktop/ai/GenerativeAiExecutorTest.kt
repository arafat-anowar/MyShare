package com.photosync.desktop.ai

import com.photosync.desktop.editor.DrawStrokeLayer
import com.photosync.desktop.editor.NormalizedPoint
import com.photosync.shared.protocol.AiExpandDirection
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

class GenerativeAiExecutorTest {

    private fun encodePng(img: BufferedImage): ByteArray = ByteArrayOutputStream().use { out ->
        ImageIO.write(img, "png", out)
        out.toByteArray()
    }

    private fun landscapePhoto(w: Int = 80, h: Int = 60): BufferedImage {
        val img = BufferedImage(w, h, BufferedImage.TYPE_INT_RGB)
        val g = img.createGraphics()
        // Sky top
        g.color = Color(200, 210, 220)
        g.fillRect(0, 0, w, h / 2)
        // Ground bottom
        g.color = Color(60, 110, 70)
        g.fillRect(0, h / 2, w, h / 2)
        g.dispose()
        return img
    }

    @Test
    fun `executes all 6 V5 generative operations accurately`() = runTest {
        val executor = GenerativeAiExecutor()
        val src = landscapePhoto(80, 60)
        val srcBytes = encodePng(src)
        val maskBytes = LocalAiImageProcessor.encodeMaskPngFromStrokes(
            width = 80,
            height = 60,
            strokes = listOf(
                DrawStrokeLayer(
                    id = "m1",
                    points = listOf(NormalizedPoint(0.5f, 0.5f)),
                    colorArgb = 0xFFFFFFFF.toInt(),
                    widthFraction = 0.25f,
                ),
            ),
        )

        suspend fun runOp(
            op: AiOperationType,
            prompt: String? = null,
            mask: ByteArray? = null,
            dir: AiExpandDirection? = null,
            style: String? = null,
        ): BufferedImage {
            val out = executor.execute(
                AiWorkInput(
                    jobId = "v5-${op.name}",
                    operation = op,
                    fileName = "landscape.png",
                    imageBytes = srcBytes,
                    maskPngBytes = mask,
                    intensity = 0.85f,
                    prompt = prompt,
                    expandDirection = dir,
                    stylePreset = style,
                ),
            ) { _, _ -> }
            return ByteArrayInputStream(out.bytes).use { ImageIO.read(it) }
        }

        // GENERATIVE_ADD + GENERATIVE_REPLACE
        val added = runOp(AiOperationType.GENERATIVE_ADD, prompt = "bright golden sun", mask = maskBytes)
        val addedCenter = Color(added.getRGB(40, 30))
        assertTrue(addedCenter.red > addedCenter.blue)

        val replaced = runOp(AiOperationType.GENERATIVE_REPLACE, prompt = "pink rose", mask = maskBytes)
        assertEquals(80, replaced.width)

        // EXPAND_CANVAS (WIDE_16_9 and ALL)
        val wide = runOp(AiOperationType.EXPAND_CANVAS, dir = AiExpandDirection.WIDE_16_9)
        assertTrue(wide.width > 80)
        assertEquals(60, wide.height)

        val allSides = runOp(AiOperationType.EXPAND_CANVAS, dir = AiExpandDirection.ALL)
        assertTrue(allSides.width > 80 && allSides.height > 60)

        // SKY_REPLACE (golden sunset)
        val sunsetSky = runOp(AiOperationType.SKY_REPLACE, prompt = "golden sunset")
        val topLeft = Color(sunsetSky.getRGB(10, 5))
        assertNotEquals(Color(200, 210, 220).rgb, topLeft.rgb)

        // STYLE_TRANSFER (cyberpunk)
        val cyber = runOp(AiOperationType.STYLE_TRANSFER, style = "Cyberpunk")
        assertEquals(80, cyber.width)

        // PROMPT_EDIT (monochrome)
        val monoPrompt = runOp(AiOperationType.PROMPT_EDIT, prompt = "make black and white")
        val mPixel = Color(monoPrompt.getRGB(40, 45))
        assertEquals(mPixel.red, mPixel.green)
    }
}
