package com.photosync.android.ai

import com.photosync.shared.protocol.AiOperationType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class OnDeviceAiProcessorTest {

    @Test
    fun `reports exact set of offline on-device supported operations`() {
        assertTrue(OnDeviceAiProcessor.isSupportedOnDevice(AiOperationType.ENHANCE))
        assertTrue(OnDeviceAiProcessor.isSupportedOnDevice(AiOperationType.ERASE_OBJECT))
        assertTrue(OnDeviceAiProcessor.isSupportedOnDevice(AiOperationType.BLUR_BACKGROUND))
        assertTrue(OnDeviceAiProcessor.isSupportedOnDevice(AiOperationType.REMOVE_BACKGROUND))
        assertTrue(OnDeviceAiProcessor.isSupportedOnDevice(AiOperationType.DEBLUR))
        assertTrue(OnDeviceAiProcessor.isSupportedOnDevice(AiOperationType.RESTORE))
        assertTrue(OnDeviceAiProcessor.isSupportedOnDevice(AiOperationType.UPSCALE_2X))
        assertTrue(OnDeviceAiProcessor.isSupportedOnDevice(AiOperationType.STYLE_TRANSFER))

        assertFalse(OnDeviceAiProcessor.isSupportedOnDevice(AiOperationType.GENERATIVE_ADD))
        assertFalse(OnDeviceAiProcessor.isSupportedOnDevice(AiOperationType.GENERATIVE_REPLACE))
        assertFalse(OnDeviceAiProcessor.isSupportedOnDevice(AiOperationType.EXPAND_CANVAS))
        assertFalse(OnDeviceAiProcessor.isSupportedOnDevice(AiOperationType.SKY_REPLACE))
        assertFalse(OnDeviceAiProcessor.isSupportedOnDevice(AiOperationType.PROMPT_EDIT))
        assertFalse(OnDeviceAiProcessor.isSupportedOnDevice(AiOperationType.COLORIZE))
        assertFalse(OnDeviceAiProcessor.isSupportedOnDevice(AiOperationType.UPSCALE_4X))
    }

    @Test
    fun `catmull-rom cubic weights satisfy cardinal interpolation nodes`() {
        assertEquals(1f, OnDeviceAiProcessor.cubicWeight(0f), 1e-4f)
        assertEquals(0f, OnDeviceAiProcessor.cubicWeight(1f), 1e-4f)
        assertEquals(0f, OnDeviceAiProcessor.cubicWeight(-1f), 1e-4f)
        assertEquals(0f, OnDeviceAiProcessor.cubicWeight(2f), 1e-4f)
        assertTrue(OnDeviceAiProcessor.cubicWeight(0.5f) > 0.5f)
        assertTrue(OnDeviceAiProcessor.cubicWeight(1.5f) < 0f)
    }

    @Test
    fun `percentile bounds find dark and bright histogram bounds accurately`() {
        val hist = IntArray(256)
        // 100 samples spanning bins 40..200
        for (bin in 40 until 140) {
            hist[bin] = 1
        }
        val (low, high) = OnDeviceAiProcessor.computePercentileBounds(
            histogram = hist,
            totalSamples = 100,
            lowFraction = 0.02f,
            highFraction = 0.98f,
        )
        assertTrue(low in 40..43)
        assertTrue(high in 136..139)
    }

    @Test
    fun `percentile bounds fall back safely for flat low-contrast histograms`() {
        val hist = IntArray(256).apply {
            this[120] = 100
        }
        val (low, high) = OnDeviceAiProcessor.computePercentileBounds(hist, 100)
        assertEquals(0, low)
        assertEquals(255, high)
    }

    @Test
    fun `box blur smooths sharp center impulse without throwing`() {
        val w = 7
        val h = 7
        val pixels = IntArray(w * h) { 0xFF000000.toInt() }
        // Bright white center pixel
        pixels[3 * w + 3] = 0xFFFFFFFF.toInt()

        OnDeviceAiProcessor.boxBlurArgbInPlace(pixels, w, h, radius = 1, passes = 1)

        val centerRed = (pixels[3 * w + 3] ushr 16) and 0xFF
        val neighborRed = (pixels[3 * w + 2] ushr 16) and 0xFF
        assertTrue(centerRed < 255)
        assertTrue(neighborRed > 0)
    }
}
