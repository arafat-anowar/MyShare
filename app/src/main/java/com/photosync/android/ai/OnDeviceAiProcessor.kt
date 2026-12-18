package com.photosync.android.ai

import android.graphics.Bitmap
import android.graphics.BlurMaskFilter
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.RadialGradient
import android.graphics.Shader
import com.photosync.shared.protocol.AiOperationType
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Pure-Android offline image AI/enhancement processor for operations that can execute
 * cleanly on-device without requiring a PC GPU connection.
 */
object OnDeviceAiProcessor {

    private const val MAX_UPSCALE_DIM_PX = 2560

    val supportedOperations: Set<AiOperationType> = setOf(
        AiOperationType.ENHANCE,
        AiOperationType.BLUR_BACKGROUND,
        AiOperationType.DEBLUR,
        AiOperationType.RESTORE,
        AiOperationType.UPSCALE_2X,
    )

    fun isSupportedOnDevice(operation: AiOperationType): Boolean = operation in supportedOperations

    /**
     * Runs the given [operation] on [source] and returns a newly allocated [Bitmap].
     * Does not recycle or mutate [source].
     */
    fun processBitmap(
        source: Bitmap,
        operation: AiOperationType,
        strokes: List<AiMaskStroke>,
        intensity: Float,
    ): Bitmap {
        val strength = intensity.coerceIn(0f, 1f)
        return when (operation) {
            AiOperationType.ENHANCE -> autoEnhance(source, strength)
            AiOperationType.RESTORE -> restoreToneAndColor(source, strength)
            AiOperationType.DEBLUR -> sharpenClarity(source, strength)
            AiOperationType.BLUR_BACKGROUND -> blurBackground(source, strokes, strength)
            AiOperationType.UPSCALE_2X -> upscale2x(source, strength)
            else -> throw UnsupportedOperationException(
                "${operation.displayName} requires PC Studio.",
            )
        }
    }

    internal fun computePercentileBounds(
        histogram: IntArray,
        totalSamples: Int,
        lowFraction: Float = 0.02f,
        highFraction: Float = 0.98f,
    ): Pair<Int, Int> {
        if (totalSamples <= 0) return 0 to 255
        val lowTarget = (totalSamples * lowFraction).roundToInt().coerceAtLeast(1)
        val highTarget = (totalSamples * highFraction).roundToInt().coerceAtLeast(lowTarget + 1)

        var cumulative = 0
        var low = 0
        var high = 255
        var foundLow = false
        for (bin in 0 until min(256, histogram.size)) {
            cumulative += histogram[bin]
            if (!foundLow && cumulative >= lowTarget) {
                low = bin
                foundLow = true
            }
            if (cumulative >= highTarget) {
                high = bin
                break
            }
        }
        if (high - low < 24) return 0 to 255
        return low to high
    }

    internal fun boxBlurArgbInPlace(
        pixels: IntArray,
        width: Int,
        height: Int,
        radius: Int,
        passes: Int = 2,
    ) {
        if (width <= 2 || height <= 2 || radius < 1) return
        val scratch = IntArray(pixels.size)
        val span = radius * 2 + 1

        repeat(passes) {
            // Horizontal pass
            for (y in 0 until height) {
                val rowOffset = y * width
                var sumA = 0
                var sumR = 0
                var sumG = 0
                var sumB = 0
                for (dx in -radius..radius) {
                    val px = pixels[rowOffset + dx.coerceIn(0, width - 1)]
                    sumA += (px ushr 24) and 0xFF
                    sumR += (px ushr 16) and 0xFF
                    sumG += (px ushr 8) and 0xFF
                    sumB += px and 0xFF
                }
                for (x in 0 until width) {
                    scratch[rowOffset + x] =
                        ((sumA / span) shl 24) or
                            ((sumR / span) shl 16) or
                            ((sumG / span) shl 8) or
                            (sumB / span)

                    val removeX = (x - radius).coerceIn(0, width - 1)
                    val addX = (x + radius + 1).coerceIn(0, width - 1)
                    val outPx = pixels[rowOffset + removeX]
                    val inPx = pixels[rowOffset + addX]
                    sumA += ((inPx ushr 24) and 0xFF) - ((outPx ushr 24) and 0xFF)
                    sumR += ((inPx ushr 16) and 0xFF) - ((outPx ushr 16) and 0xFF)
                    sumG += ((inPx ushr 8) and 0xFF) - ((outPx ushr 8) and 0xFF)
                    sumB += (inPx and 0xFF) - (outPx and 0xFF)
                }
            }
            // Vertical pass back to pixels
            for (x in 0 until width) {
                var sumA = 0
                var sumR = 0
                var sumG = 0
                var sumB = 0
                for (dy in -radius..radius) {
                    val px = scratch[dy.coerceIn(0, height - 1) * width + x]
                    sumA += (px ushr 24) and 0xFF
                    sumR += (px ushr 16) and 0xFF
                    sumG += (px ushr 8) and 0xFF
                    sumB += px and 0xFF
                }
                for (y in 0 until height) {
                    pixels[y * width + x] =
                        ((sumA / span) shl 24) or
                            ((sumR / span) shl 16) or
                            ((sumG / span) shl 8) or
                            (sumB / span)

                    val removeY = (y - radius).coerceIn(0, height - 1)
                    val addY = (y + radius + 1).coerceIn(0, height - 1)
                    val outPx = scratch[removeY * width + x]
                    val inPx = scratch[addY * width + x]
                    sumA += ((inPx ushr 24) and 0xFF) - ((outPx ushr 24) and 0xFF)
                    sumR += ((inPx ushr 16) and 0xFF) - ((outPx ushr 16) and 0xFF)
                    sumG += ((inPx ushr 8) and 0xFF) - ((outPx ushr 8) and 0xFF)
                    sumB += (inPx and 0xFF) - (outPx and 0xFF)
                }
            }
        }
    }

    private fun autoEnhance(source: Bitmap, intensity: Float): Bitmap {
        val w = source.width
        val h = source.height
        val argb = ensureArgb8888(source)
        val pixels = IntArray(w * h)
        argb.getPixels(pixels, 0, w, 0, 0, w, h)
        if (argb !== source) argb.recycle()

        val hist = IntArray(256)
        val step = max(1, (pixels.size / 40_000))
        var samples = 0
        var i = 0
        while (i < pixels.size) {
            val px = pixels[i]
            val r = (px ushr 16) and 0xFF
            val g = (px ushr 8) and 0xFF
            val b = px and 0xFF
            val luma = ((77 * r + 150 * g + 29 * b) shr 8).coerceIn(0, 255)
            hist[luma]++
            samples++
            i += step
        }

        val (low, high) = computePercentileBounds(hist, samples, 0.015f, 0.985f)
        val range = (high - low).coerceAtLeast(1).toFloat()
        val blend = 0.25f + 0.70f * intensity
        val satBoost = 1f + 0.18f * intensity

        val lut = IntArray(256)
        for (v in 0..255) {
            val normalized = ((v - low) / range).coerceIn(0f, 1f)
            // Gentle S-curve midtone punch
            val sCurve = normalized * normalized * (3f - 2f * normalized)
            val stretched = (normalized * 0.65f + sCurve * 0.35f) * 255f
            val finalVal = v + (stretched - v) * blend
            lut[v] = finalVal.roundToInt().coerceIn(0, 255)
        }

        for (idx in pixels.indices) {
            val px = pixels[idx]
            val a = px and 0xFF000000.toInt()
            var r = lut[(px ushr 16) and 0xFF].toFloat()
            var g = lut[(px ushr 8) and 0xFF].toFloat()
            var b = lut[px and 0xFF].toFloat()

            val luma = 0.299f * r + 0.587f * g + 0.114f * b
            r = (luma + (r - luma) * satBoost).coerceIn(0f, 255f)
            g = (luma + (g - luma) * satBoost).coerceIn(0f, 255f)
            b = (luma + (b - luma) * satBoost).coerceIn(0f, 255f)

            pixels[idx] = a or
                (r.roundToInt() shl 16) or
                (g.roundToInt() shl 8) or
                b.roundToInt()
        }

        return Bitmap.createBitmap(pixels, w, h, Bitmap.Config.ARGB_8888)
    }

    private fun restoreToneAndColor(source: Bitmap, intensity: Float): Bitmap {
        val w = source.width
        val h = source.height
        val argb = ensureArgb8888(source)
        val pixels = IntArray(w * h)
        argb.getPixels(pixels, 0, w, 0, 0, w, h)
        if (argb !== source) argb.recycle()

        val histR = IntArray(256)
        val histG = IntArray(256)
        val histB = IntArray(256)
        val step = max(1, (pixels.size / 40_000))
        var samples = 0
        var i = 0
        while (i < pixels.size) {
            val px = pixels[i]
            histR[(px ushr 16) and 0xFF]++
            histG[(px ushr 8) and 0xFF]++
            histB[px and 0xFF]++
            samples++
            i += step
        }

        val (rLow, rHigh) = computePercentileBounds(histR, samples, 0.01f, 0.99f)
        val (gLow, gHigh) = computePercentileBounds(histG, samples, 0.01f, 0.99f)
        val (bLow, bHigh) = computePercentileBounds(histB, samples, 0.01f, 0.99f)
        val blend = 0.25f + 0.72f * intensity

        fun channelLut(low: Int, high: Int): IntArray {
            val range = (high - low).coerceAtLeast(1).toFloat()
            return IntArray(256) { v ->
                val stretched = (((v - low) / range).coerceIn(0f, 1f)) * 255f
                (v + (stretched - v) * blend).roundToInt().coerceIn(0, 255)
            }
        }

        val rLut = channelLut(rLow, rHigh)
        val gLut = channelLut(gLow, gHigh)
        val bLut = channelLut(bLow, bHigh)

        for (idx in pixels.indices) {
            val px = pixels[idx]
            val a = px and 0xFF000000.toInt()
            val nr = rLut[(px ushr 16) and 0xFF]
            val ng = gLut[(px ushr 8) and 0xFF]
            val nb = bLut[px and 0xFF]
            pixels[idx] = a or (nr shl 16) or (ng shl 8) or nb
        }

        return Bitmap.createBitmap(pixels, w, h, Bitmap.Config.ARGB_8888)
    }

    private fun sharpenClarity(source: Bitmap, intensity: Float): Bitmap {
        val w = source.width
        val h = source.height
        val argb = ensureArgb8888(source)
        val orig = IntArray(w * h)
        argb.getPixels(orig, 0, w, 0, 0, w, h)
        if (argb !== source) argb.recycle()

        val blurred = orig.clone()
        boxBlurArgbInPlace(blurred, w, h, radius = 1, passes = 1)

        val amount = 0.35f + 1.25f * intensity
        val out = IntArray(orig.size)
        for (idx in orig.indices) {
            val o = orig[idx]
            val bl = blurred[idx]
            val a = o and 0xFF000000.toInt()
            val oR = (o ushr 16) and 0xFF
            val oG = (o ushr 8) and 0xFF
            val oB = o and 0xFF
            val bR = (bl ushr 16) and 0xFF
            val bG = (bl ushr 8) and 0xFF
            val bB = bl and 0xFF

            val r = (oR + amount * (oR - bR)).roundToInt().coerceIn(0, 255)
            val g = (oG + amount * (oG - bG)).roundToInt().coerceIn(0, 255)
            val b = (oB + amount * (oB - bB)).roundToInt().coerceIn(0, 255)
            out[idx] = a or (r shl 16) or (g shl 8) or b
        }

        return Bitmap.createBitmap(out, w, h, Bitmap.Config.ARGB_8888)
    }

    private fun blurBackground(
        source: Bitmap,
        strokes: List<AiMaskStroke>,
        intensity: Float,
    ): Bitmap {
        val w = source.width
        val h = source.height

        // 1. Create softly blurred background via fast downscaled multi-pass blur
        val blurScale = 0.25f
        val smallW = max(16, (w * blurScale).roundToInt())
        val smallH = max(16, (h * blurScale).roundToInt())
        val downscaled = Bitmap.createScaledBitmap(source, smallW, smallH, true)
        val smallPixels = IntArray(smallW * smallH)
        downscaled.getPixels(smallPixels, 0, smallW, 0, 0, smallW, smallH)
        downscaled.recycle()

        val radius = (2 + (intensity * 10f).roundToInt()).coerceIn(2, 12)
        boxBlurArgbInPlace(smallPixels, smallW, smallH, radius = radius, passes = 2)
        val smallBlurred = Bitmap.createBitmap(smallPixels, smallW, smallH, Bitmap.Config.ARGB_8888)
        val fullBlurred = Bitmap.createScaledBitmap(smallBlurred, w, h, true)
        smallBlurred.recycle()

        // 2. Build foreground subject alpha mask (user brush strokes OR soft center portrait focus)
        val maskBitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val maskCanvas = Canvas(maskBitmap)
        if (strokes.isNotEmpty()) {
            val minDim = min(w, h).toFloat()
            val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = 0xFFFFFFFF.toInt()
                style = Paint.Style.STROKE
                strokeCap = Paint.Cap.ROUND
                strokeJoin = Paint.Join.ROUND
                val feather = max(6f, minDim * 0.025f)
                maskFilter = BlurMaskFilter(feather, BlurMaskFilter.Blur.NORMAL)
            }
            val dotPaint = Paint(strokePaint).apply {
                style = Paint.Style.FILL
            }
            for (stroke in strokes) {
                val radiusPx = max(8f, stroke.brushRadiusFraction * minDim)
                strokePaint.strokeWidth = radiusPx * 2f
                val pts = stroke.points
                if (pts.size == 1) {
                    maskCanvas.drawCircle(pts.first().x * w, pts.first().y * h, radiusPx, dotPaint)
                } else if (pts.size > 1) {
                    val path = Path().apply {
                        moveTo(pts.first().x * w, pts.first().y * h)
                        for (j in 1 until pts.size) {
                            lineTo(pts[j].x * w, pts[j].y * h)
                        }
                    }
                    maskCanvas.drawPath(path, strokePaint)
                }
            }
        } else {
            // Portrait-friendly soft centered oval focus map when no brush mask is painted
            val cx = w * 0.5f
            val cy = h * 0.46f
            val gradRadius = max(w, h) * 0.45f
            val portraitPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                shader = RadialGradient(
                    cx,
                    cy,
                    gradRadius,
                    intArrayOf(0xFFFFFFFF.toInt(), 0xEEFFFFFF.toInt(), 0x00FFFFFF),
                    floatArrayOf(0f, 0.48f, 1f),
                    Shader.TileMode.CLAMP,
                )
            }
            maskCanvas.drawRect(0f, 0f, w.toFloat(), h.toFloat(), portraitPaint)
        }

        // 3. Extract sharp foreground subject masked by alpha, then overlay on blurred background
        val sharpMasked = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val sharpCanvas = Canvas(sharpMasked)
        sharpCanvas.drawBitmap(maskBitmap, 0f, 0f, null)
        maskBitmap.recycle()

        val srcInPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            xfermode = PorterDuffXfermode(PorterDuff.Mode.SRC_IN)
        }
        sharpCanvas.drawBitmap(source, 0f, 0f, srcInPaint)

        val output = fullBlurred.copy(Bitmap.Config.ARGB_8888, true)
        fullBlurred.recycle()
        val outCanvas = Canvas(output)
        outCanvas.drawBitmap(sharpMasked, 0f, 0f, null)
        sharpMasked.recycle()

        return output
    }

    private fun upscale2x(source: Bitmap, intensity: Float): Bitmap {
        val maxSide = max(source.width, source.height).coerceAtLeast(1)
        val scale = min(2f, MAX_UPSCALE_DIM_PX.toFloat() / maxSide.toFloat()).coerceAtLeast(1f)
        val targetW = max(1, (source.width * scale).roundToInt())
        val targetH = max(1, (source.height * scale).roundToInt())
        val scaled = Bitmap.createScaledBitmap(source, targetW, targetH, true)
        return try {
            sharpenClarity(scaled, (0.35f + intensity * 0.45f).coerceIn(0f, 0.8f))
        } finally {
            if (scaled !== source && !scaled.isRecycled) scaled.recycle()
        }
    }

    private fun ensureArgb8888(source: Bitmap): Bitmap =
        if (source.config == Bitmap.Config.ARGB_8888) {
            source
        } else {
            source.copy(Bitmap.Config.ARGB_8888, false)
        }
}
