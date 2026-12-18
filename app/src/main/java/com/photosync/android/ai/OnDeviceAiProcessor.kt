package com.photosync.android.ai

import android.graphics.Bitmap
import android.graphics.BlurMaskFilter
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import com.photosync.shared.protocol.AiOperationType
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sqrt

/**
 * Pure-Android offline image AI & enhancement processor executing smart photo edits
 * on-device without requiring a PC GPU connection.
 */
object OnDeviceAiProcessor {

    private const val MAX_UPSCALE_DIM_PX = 2560

    val supportedOperations: Set<AiOperationType> = setOf(
        AiOperationType.ENHANCE,
        AiOperationType.ERASE_OBJECT,
        AiOperationType.BLUR_BACKGROUND,
        AiOperationType.REMOVE_BACKGROUND,
        AiOperationType.DEBLUR,
        AiOperationType.RESTORE,
        AiOperationType.UPSCALE_2X,
        AiOperationType.STYLE_TRANSFER,
    )

    fun isSupportedOnDevice(operation: AiOperationType): Boolean = operation in supportedOperations

    /**
     * Runs [operation] on [source] and returns a newly allocated [Bitmap].
     * Never recycles or mutates [source].
     */
    fun processBitmap(
        source: Bitmap,
        operation: AiOperationType,
        strokes: List<AiMaskStroke>,
        intensity: Float,
        stylePreset: String? = null,
    ): Bitmap {
        val strength = intensity.coerceIn(0f, 1f)
        return when (operation) {
            AiOperationType.ENHANCE -> autoEnhance(source, strength)
            AiOperationType.ERASE_OBJECT -> eraseObjectInpaint(source, strokes)
            AiOperationType.BLUR_BACKGROUND -> blurBackground(source, strokes, strength)
            AiOperationType.REMOVE_BACKGROUND -> removeBackground(source, strokes)
            AiOperationType.DEBLUR -> sharpenLuminanceClarity(source, strength)
            AiOperationType.RESTORE -> restoreToneAndWhiteBalance(source, strength)
            AiOperationType.UPSCALE_2X -> upscale2xBicubic(source, strength)
            AiOperationType.STYLE_TRANSFER -> applyStylePreset(source, stylePreset, strength)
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

    /**
     * Evaluates a clean 4-tap Catmull-Rom spline weight at fractional distance [x].
     */
    internal fun cubicWeight(x: Float): Float {
        val ax = abs(x)
        return when {
            ax < 1f -> 1.5f * ax * ax * ax - 2.5f * ax * ax + 1f
            ax < 2f -> -0.5f * ax * ax * ax + 2.5f * ax * ax - 4f * ax + 2f
            else -> 0f
        }
    }

    /**
     * Adaptive AI Enhance: lifts shadows, rolls highlights smoothly, boosts muted vibrance
     * while protecting skin/already-vivid tones, and adds subtle luminance micro-clarity.
     */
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
        var lumaSum = 0L
        var i = 0
        while (i < pixels.size) {
            val px = pixels[i]
            val r = (px ushr 16) and 0xFF
            val g = (px ushr 8) and 0xFF
            val b = px and 0xFF
            val luma = ((77 * r + 150 * g + 29 * b) shr 8).coerceIn(0, 255)
            hist[luma]++
            lumaSum += luma
            samples++
            i += step
        }

        val (low, high) = computePercentileBounds(hist, samples, 0.015f, 0.985f)
        val meanLuma = if (samples > 0) (lumaSum.toFloat() / samples / 255f) else 0.5f
        val shadowLift = if (meanLuma < 0.45f) (0.45f - meanLuma) * 0.65f * intensity else 0.08f * intensity
        val highlightProtect = 0.14f * intensity
        val range = (high - low).coerceAtLeast(1).toFloat()
        val blend = 0.30f + 0.65f * intensity

        val lut = FloatArray(256) { v ->
            val norm = ((v - low) / range).coerceIn(0f, 1f)
            // Lift dark midtones cleanly while compressing top highlights softly
            val lifted = (norm + shadowLift * (1f - norm) * (1f - norm)).coerceIn(0f, 1f)
            val sCurve = lifted * lifted * (3f - 2f * lifted)
            val hdrCurve = sCurve - highlightProtect * max(0f, lifted - 0.72f)
            val mapped = ((norm * 0.55f + hdrCurve * 0.45f) * 255f).coerceIn(0f, 255f)
            v + (mapped - v) * blend
        }

        // Compute blurred luma for crisp micro-clarity without chroma halos
        val blurred = pixels.clone()
        boxBlurArgbInPlace(blurred, w, h, radius = 2, passes = 1)
        val clarityAmount = 0.22f * intensity
        val maxVibrance = 0.32f * intensity

        for (idx in pixels.indices) {
            val px = pixels[idx]
            val bl = blurred[idx]
            val a = px and 0xFF000000.toInt()
            var r = lut[(px ushr 16) and 0xFF]
            var g = lut[(px ushr 8) and 0xFF]
            var b = lut[px and 0xFF]

            val lumaOrig = 0.299f * ((px ushr 16) and 0xFF) +
                0.587f * ((px ushr 8) and 0xFF) +
                0.114f * (px and 0xFF)
            val lumaBlur = 0.299f * ((bl ushr 16) and 0xFF) +
                0.587f * ((bl ushr 8) and 0xFF) +
                0.114f * (bl and 0xFF)
            val localDetail = (lumaOrig - lumaBlur) * clarityAmount

            val newLuma = 0.299f * r + 0.587f * g + 0.114f * b
            val maxC = max(r, max(g, b))
            val minC = min(r, min(g, b))
            val currentSat = if (maxC > 1f) (maxC - minC) / maxC else 0f
            // Vibrance boosts muted tones much more than already-rich skin/red pixels
            val vibScale = 1f + maxVibrance * (1f - currentSat)

            r = (newLuma + (r - newLuma) * vibScale + localDetail).coerceIn(0f, 255f)
            g = (newLuma + (g - newLuma) * vibScale + localDetail).coerceIn(0f, 255f)
            b = (newLuma + (b - newLuma) * vibScale + localDetail).coerceIn(0f, 255f)

            pixels[idx] = a or
                (r.roundToInt() shl 16) or
                (g.roundToInt() shl 8) or
                b.roundToInt()
        }

        return Bitmap.createBitmap(pixels, w, h, Bitmap.Config.ARGB_8888)
    }

    /**
     * Offline Magic Erase: multi-pass perimeter-inward directional inpainting over painted strokes
     * with a soft seam blend across the boundary ring.
     */
    private fun eraseObjectInpaint(
        source: Bitmap,
        strokes: List<AiMaskStroke>,
    ): Bitmap {
        if (strokes.isEmpty()) {
            throw IllegalArgumentException("Paint over the object or blemish you want to erase first.")
        }
        val w = source.width
        val h = source.height
        val argb = ensureArgb8888(source)
        val pixels = IntArray(w * h)
        argb.getPixels(pixels, 0, w, 0, 0, w, h)
        if (argb !== source) argb.recycle()

        val maskBmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        drawStrokeMaskOnBitmap(maskBmp, strokes, w, h, feather = false)
        val maskPixels = IntArray(w * h)
        maskBmp.getPixels(maskPixels, 0, w, 0, 0, w, h)
        maskBmp.recycle()

        // Track pixel states: 0 = valid/known, 1 = needs inpaint
        val state = ByteArray(w * h)
        var minX = w
        var minY = h
        var maxX = 0
        var maxY = 0
        var remaining = 0
        for (y in 0 until h) {
            val row = y * w
            for (x in 0 until w) {
                val alpha = (maskPixels[row + x] ushr 24) and 0xFF
                if (alpha > 48) {
                    state[row + x] = 1
                    remaining++
                    if (x < minX) minX = x
                    if (x > maxX) maxX = x
                    if (y < minY) minY = y
                    if (y > maxY) maxY = y
                }
            }
        }
        if (remaining == 0) return Bitmap.createBitmap(pixels, w, h, Bitmap.Config.ARGB_8888)

        minX = max(1, minX - 2)
        minY = max(1, minY - 2)
        maxX = min(w - 2, maxX + 2)
        maxY = min(h - 2, maxY + 2)

        // Concentric inward peeling fill
        val nextFillIndices = IntArray(remaining)
        val nextFillColors = IntArray(remaining)
        val dx8 = intArrayOf(-1, 0, 1, -1, 1, -1, 0, 1)
        val dy8 = intArrayOf(-1, -1, -1, 0, 0, 1, 1, 1)
        val weights8 = floatArrayOf(0.7f, 1.0f, 0.7f, 1.0f, 1.0f, 0.7f, 1.0f, 0.7f)

        var safetyIters = max(w, h)
        while (remaining > 0 && safetyIters-- > 0) {
            var count = 0
            for (y in minY..maxY) {
                val row = y * w
                for (x in minX..maxX) {
                    val idx = row + x
                    if (state[idx] != 1.toByte()) continue
                    var wSum = 0f
                    var rSum = 0f
                    var gSum = 0f
                    var bSum = 0f
                    var aSum = 0f
                    for (k in 0 until 8) {
                        val nx = x + dx8[k]
                        val ny = y + dy8[k]
                        val nIdx = ny * w + nx
                        if (state[nIdx] == 0.toByte()) {
                            val wt = weights8[k]
                            val np = pixels[nIdx]
                            aSum += ((np ushr 24) and 0xFF) * wt
                            rSum += ((np ushr 16) and 0xFF) * wt
                            gSum += ((np ushr 8) and 0xFF) * wt
                            bSum += (np and 0xFF) * wt
                            wSum += wt
                        }
                    }
                    if (wSum > 0f) {
                        // Subtle deterministic micro-texture variation reduces flat plastic smudging
                        val noise = (((x * 73856093 xor y * 19349663) and 7) - 3.5f) * 0.8f
                        val r = ((rSum / wSum) + noise).roundToInt().coerceIn(0, 255)
                        val g = ((gSum / wSum) + noise).roundToInt().coerceIn(0, 255)
                        val b = ((bSum / wSum) + noise).roundToInt().coerceIn(0, 255)
                        val a = (aSum / wSum).roundToInt().coerceIn(0, 255)
                        nextFillIndices[count] = idx
                        nextFillColors[count] = (a shl 24) or (r shl 16) or (g shl 8) or b
                        count++
                    }
                }
            }
            if (count == 0) break
            for (k in 0 until count) {
                val idx = nextFillIndices[k]
                pixels[idx] = nextFillColors[k]
                state[idx] = 0
            }
            remaining -= count
        }

        // Smooth interior & boundary transitions slightly so seams disappear
        val smoothed = pixels.clone()
        repeat(2) {
            for (y in minY..maxY) {
                val row = y * w
                for (x in minX..maxX) {
                    val idx = row + x
                    val wasMasked = ((maskPixels[idx] ushr 24) and 0xFF) > 16
                    if (!wasMasked) continue
                    var rSum = 0
                    var gSum = 0
                    var bSum = 0
                    for (dy in -1..1) {
                        val nr = (y + dy) * w
                        for (dx in -1..1) {
                            val px = smoothed[nr + x + dx]
                            rSum += (px ushr 16) and 0xFF
                            gSum += (px ushr 8) and 0xFF
                            bSum += px and 0xFF
                        }
                    }
                    val a = pixels[idx] and 0xFF000000.toInt()
                    pixels[idx] = a or ((rSum / 9) shl 16) or ((gSum / 9) shl 8) or (bSum / 9)
                }
            }
            if (it == 0) System.arraycopy(pixels, 0, smoothed, 0, pixels.size)
        }

        return Bitmap.createBitmap(pixels, w, h, Bitmap.Config.ARGB_8888)
    }

    /**
     * Thresholded luminance-only sharpening: sharpens real edges without amplifying shadow chroma noise
     * or blowing highlights into harsh halos.
     */
    private fun sharpenLuminanceClarity(source: Bitmap, intensity: Float): Bitmap {
        val w = source.width
        val h = source.height
        val argb = ensureArgb8888(source)
        val orig = IntArray(w * h)
        argb.getPixels(orig, 0, w, 0, 0, w, h)
        if (argb !== source) argb.recycle()

        val blurFine = orig.clone()
        boxBlurArgbInPlace(blurFine, w, h, radius = 1, passes = 1)
        val blurMedium = orig.clone()
        boxBlurArgbInPlace(blurMedium, w, h, radius = 2, passes = 1)

        val fineGain = 0.45f + 1.35f * intensity
        val localContrastGain = 0.12f + 0.28f * intensity
        val noiseFloor = 3.5f
        val out = IntArray(orig.size)

        for (idx in orig.indices) {
            val o = orig[idx]
            val bf = blurFine[idx]
            val bm = blurMedium[idx]
            val a = o and 0xFF000000.toInt()
            val oR = (o ushr 16) and 0xFF
            val oG = (o ushr 8) and 0xFF
            val oB = o and 0xFF

            val yOrig = 0.299f * oR + 0.587f * oG + 0.114f * oB
            val yFine = 0.299f * ((bf ushr 16) and 0xFF) +
                0.587f * ((bf ushr 8) and 0xFF) +
                0.114f * (bf and 0xFF)
            val yMed = 0.299f * ((bm ushr 16) and 0xFF) +
                0.587f * ((bm ushr 8) and 0xFF) +
                0.114f * (bm and 0xFF)

            val fineDiff = yOrig - yFine
            val gatedFine = if (abs(fineDiff) > noiseFloor) {
                (fineDiff * fineGain).coerceIn(-46f, 46f)
            } else {
                0f
            }
            val mediumDiff = ((yOrig - yMed) * localContrastGain).coerceIn(-22f, 22f)
            val lumaBoost = gatedFine + mediumDiff

            val r = (oR + lumaBoost).roundToInt().coerceIn(0, 255)
            val g = (oG + lumaBoost).roundToInt().coerceIn(0, 255)
            val b = (oB + lumaBoost).roundToInt().coerceIn(0, 255)
            out[idx] = a or (r shl 16) or (g shl 8) or b
        }

        return Bitmap.createBitmap(out, w, h, Bitmap.Config.ARGB_8888)
    }

    /**
     * Restore: reduces color speckle, applies bounded Gray-World white balance neutralization,
     * and recovers black/white contrast cleanly for old or faded prints.
     */
    private fun restoreToneAndWhiteBalance(source: Bitmap, intensity: Float): Bitmap {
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
        var sumR = 0L
        var sumG = 0L
        var sumB = 0L
        var i = 0
        while (i < pixels.size) {
            val px = pixels[i]
            val r = (px ushr 16) and 0xFF
            val g = (px ushr 8) and 0xFF
            val b = px and 0xFF
            histR[r]++
            histG[g]++
            histB[b]++
            sumR += r
            sumG += g
            sumB += b
            samples++
            i += step
        }

        val (rLow, rHigh) = computePercentileBounds(histR, samples, 0.01f, 0.99f)
        val (gLow, gHigh) = computePercentileBounds(histG, samples, 0.01f, 0.99f)
        val (bLow, bHigh) = computePercentileBounds(histB, samples, 0.01f, 0.99f)

        val avgR = (sumR.toFloat() / max(1, samples)).coerceAtLeast(1f)
        val avgG = (sumG.toFloat() / max(1, samples)).coerceAtLeast(1f)
        val avgB = (sumB.toFloat() / max(1, samples)).coerceAtLeast(1f)
        val gray = (avgR + avgG + avgB) / 3f
        val wbStrength = 0.45f * intensity
        val wbGainR = 1f + ((gray / avgR - 1f) * wbStrength).coerceIn(-0.18f, 0.18f)
        val wbGainG = 1f + ((gray / avgG - 1f) * wbStrength).coerceIn(-0.18f, 0.18f)
        val wbGainB = 1f + ((gray / avgB - 1f) * wbStrength).coerceIn(-0.18f, 0.18f)

        val blend = 0.30f + 0.68f * intensity

        fun channelLut(low: Int, high: Int, wbGain: Float): IntArray {
            val range = (high - low).coerceAtLeast(1).toFloat()
            return IntArray(256) { v ->
                val stretched = (((v - low) / range).coerceIn(0f, 1f)) * 255f
                val balanced = (stretched * wbGain).coerceIn(0f, 255f)
                (v + (balanced - v) * blend).roundToInt().coerceIn(0, 255)
            }
        }

        val rLut = channelLut(rLow, rHigh, wbGainR)
        val gLut = channelLut(gLow, gHigh, wbGainG)
        val bLut = channelLut(bLow, bHigh, wbGainB)

        // Mild chroma-friendly denoising before LUT pass
        val denoised = pixels.clone()
        boxBlurArgbInPlace(denoised, w, h, radius = 1, passes = 1)
        val denoiseMix = 0.28f * intensity

        for (idx in pixels.indices) {
            val px = pixels[idx]
            val dn = denoised[idx]
            val a = px and 0xFF000000.toInt()
            val rSrc = (px ushr 16) and 0xFF
            val gSrc = (px ushr 8) and 0xFF
            val bSrc = px and 0xFF
            val lumaSrc = 0.299f * rSrc + 0.587f * gSrc + 0.114f * bSrc
            val lumaDn = 0.299f * ((dn ushr 16) and 0xFF) +
                0.587f * ((dn ushr 8) and 0xFF) +
                0.114f * (dn and 0xFF)
            // Keep sharp edges untouched; denoise flat/grainy regions cleanly
            val flatMix = if (abs(lumaSrc - lumaDn) < 10f) denoiseMix else 0f

            val rBlend = (rSrc + (((dn ushr 16) and 0xFF) - rSrc) * flatMix).roundToInt().coerceIn(0, 255)
            val gBlend = (gSrc + (((dn ushr 8) and 0xFF) - gSrc) * flatMix).roundToInt().coerceIn(0, 255)
            val bBlend = (bSrc + ((dn and 0xFF) - bSrc) * flatMix).roundToInt().coerceIn(0, 255)

            pixels[idx] = a or (rLut[rBlend] shl 16) or (gLut[gBlend] shl 8) or bLut[bBlend]
        }

        return Bitmap.createBitmap(pixels, w, h, Bitmap.Config.ARGB_8888)
    }

    /**
     * Builds a feathered alpha mask identifying the foreground subject from either user brush strokes
     * (refined gently by color affinity) or an automatic downscaled saliency + border-contrast map.
     */
    private fun createForegroundSubjectMask(
        source: Bitmap,
        strokes: List<AiMaskStroke>,
    ): Bitmap {
        val w = source.width
        val h = source.height
        val maskBitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)

        if (strokes.isNotEmpty()) {
            drawStrokeMaskOnBitmap(maskBitmap, strokes, w, h, feather = true)
            return maskBitmap
        }

        // Compute fast 72x72 saliency combining border background color distance, edge focus, and center prior
        val sw = 72
        val sh = max(24, (72f * h / max(1, w)).roundToInt().coerceIn(24, 96))
        val tiny = Bitmap.createScaledBitmap(source, sw, sh, true)
        val tinyPixels = IntArray(sw * sh)
        tiny.getPixels(tinyPixels, 0, sw, 0, 0, sw, sh)
        tiny.recycle()

        var bgR = 0f
        var bgG = 0f
        var bgB = 0f
        var bgCount = 0
        for (x in 0 until sw) {
            for (y in intArrayOf(0, 1, sh - 2)) {
                val px = tinyPixels[y * sw + x]
                bgR += (px ushr 16) and 0xFF
                bgG += (px ushr 8) and 0xFF
                bgB += px and 0xFF
                bgCount++
            }
        }
        bgR /= max(1, bgCount)
        bgG /= max(1, bgCount)
        bgB /= max(1, bgCount)

        val maskSmall = IntArray(sw * sh)
        for (y in 0 until sh) {
            val ny = (y.toFloat() / max(1, sh - 1)) - 0.46f
            val row = y * sw
            for (x in 0 until sw) {
                val nx = (x.toFloat() / max(1, sw - 1)) - 0.50f
                val distSq = (nx * nx) / (0.34f * 0.34f) + (ny * ny) / (0.38f * 0.38f)
                val centerPrior = exp(-distSq.toDouble()).toFloat()

                val px = tinyPixels[row + x]
                val r = (px ushr 16) and 0xFF
                val g = (px ushr 8) and 0xFF
                val b = px and 0xFF
                val bgDist = sqrt(
                    ((r - bgR) * (r - bgR) + (g - bgG) * (g - bgG) + (b - bgB) * (b - bgB)).toDouble(),
                ).toFloat() / 220f

                val rightPx = tinyPixels[row + min(sw - 1, x + 1)]
                val downPx = tinyPixels[min(sh - 1, y + 1) * sw + x]
                val edgeEnergy = (abs(r - ((rightPx ushr 16) and 0xFF)) +
                    abs(r - ((downPx ushr 16) and 0xFF))) / 160f

                val score = (centerPrior * 0.62f + bgDist.coerceAtMost(1f) * 0.28f + edgeEnergy.coerceAtMost(1f) * 0.22f)
                val alpha = (((score - 0.32f) / 0.34f).coerceIn(0f, 1f) * 255f).roundToInt()
                maskSmall[row + x] = (alpha shl 24) or 0x00FFFFFF
            }
        }
        boxBlurArgbInPlace(maskSmall, sw, sh, radius = 2, passes = 2)
        val smallMaskBmp = Bitmap.createBitmap(maskSmall, sw, sh, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(maskBitmap)
        canvas.drawBitmap(smallMaskBmp, null, android.graphics.Rect(0, 0, w, h), Paint(Paint.FILTER_BITMAP_FLAG))
        smallMaskBmp.recycle()
        return maskBitmap
    }

    private fun blurBackground(
        source: Bitmap,
        strokes: List<AiMaskStroke>,
        intensity: Float,
    ): Bitmap {
        val w = source.width
        val h = source.height

        val blurScale = 0.25f
        val smallW = max(16, (w * blurScale).roundToInt())
        val smallH = max(16, (h * blurScale).roundToInt())
        val downscaled = Bitmap.createScaledBitmap(source, smallW, smallH, true)
        val smallPixels = IntArray(smallW * smallH)
        downscaled.getPixels(smallPixels, 0, smallW, 0, 0, smallW, smallH)
        downscaled.recycle()

        val radius = (3 + (intensity * 11f).roundToInt()).coerceIn(3, 14)
        boxBlurArgbInPlace(smallPixels, smallW, smallH, radius = radius, passes = 3)
        val smallBlurred = Bitmap.createBitmap(smallPixels, smallW, smallH, Bitmap.Config.ARGB_8888)
        val fullBlurred = Bitmap.createScaledBitmap(smallBlurred, w, h, true)
        smallBlurred.recycle()

        val maskBitmap = createForegroundSubjectMask(source, strokes)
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

    /**
     * Offline Studio Cutout: isolates foreground subject via stroke/saliency mask and composites
     * cleanly onto a subtle neutral studio white/off-white backdrop.
     */
    private fun removeBackground(
        source: Bitmap,
        strokes: List<AiMaskStroke>,
    ): Bitmap {
        val w = source.width
        val h = source.height
        val maskBitmap = createForegroundSubjectMask(source, strokes)
        val sharpMasked = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val sharpCanvas = Canvas(sharpMasked)
        sharpCanvas.drawBitmap(maskBitmap, 0f, 0f, null)
        maskBitmap.recycle()

        val srcInPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            xfermode = PorterDuffXfermode(PorterDuff.Mode.SRC_IN)
        }
        sharpCanvas.drawBitmap(source, 0f, 0f, srcInPaint)

        val output = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val outCanvas = Canvas(output)
        outCanvas.drawColor(0xFFF3F5F8.toInt())
        outCanvas.drawBitmap(sharpMasked, 0f, 0f, null)
        sharpMasked.recycle()
        return output
    }

    /**
     * Catmull-Rom 4x4 bicubic interpolation upscaler + gentle luminance micro-sharpening.
     */
    private fun upscale2xBicubic(source: Bitmap, intensity: Float): Bitmap {
        val srcW = source.width
        val srcH = source.height
        val maxSide = max(srcW, srcH).coerceAtLeast(1)
        val scale = min(2f, MAX_UPSCALE_DIM_PX.toFloat() / maxSide.toFloat()).coerceAtLeast(1f)
        val dstW = max(1, (srcW * scale).roundToInt())
        val dstH = max(1, (srcH * scale).roundToInt())

        if (dstW <= srcW || dstH <= srcH) {
            return sharpenLuminanceClarity(source, 0.35f + intensity * 0.35f)
        }

        val argb = ensureArgb8888(source)
        val srcPixels = IntArray(srcW * srcH)
        argb.getPixels(srcPixels, 0, srcW, 0, 0, srcW, srcH)
        if (argb !== source) argb.recycle()

        val dstPixels = IntArray(dstW * dstH)
        val xRatio = srcW.toFloat() / dstW.toFloat()
        val yRatio = srcH.toFloat() / dstH.toFloat()

        // Precompute horizontal weights for each dstX
        val xCoords = IntArray(dstW * 4)
        val xWeights = FloatArray(dstW * 4)
        for (dx in 0 until dstW) {
            val sxFloat = (dx + 0.5f) * xRatio - 0.5f
            val ix = kotlin.math.floor(sxFloat.toDouble()).toInt()
            val fx = sxFloat - ix
            val base = dx * 4
            for (k in 0 until 4) {
                xCoords[base + k] = (ix + k - 1).coerceIn(0, srcW - 1)
                xWeights[base + k] = cubicWeight((k - 1) - fx)
            }
        }

        val yIndices = IntArray(4)
        val yWeights = FloatArray(4)
        for (dy in 0 until dstH) {
            val syFloat = (dy + 0.5f) * yRatio - 0.5f
            val iy = kotlin.math.floor(syFloat.toDouble()).toInt()
            val fy = syFloat - iy
            for (k in 0 until 4) {
                yIndices[k] = (iy + k - 1).coerceIn(0, srcH - 1) * srcW
                yWeights[k] = cubicWeight((k - 1) - fy)
            }
            val dstRow = dy * dstW
            for (dx in 0 until dstW) {
                val xBase = dx * 4
                var rAcc = 0f
                var gAcc = 0f
                var bAcc = 0f
                var aAcc = 0f
                for (ky in 0 until 4) {
                    val wy = yWeights[ky]
                    val srcRow = yIndices[ky]
                    for (kx in 0 until 4) {
                        val wt = wy * xWeights[xBase + kx]
                        val px = srcPixels[srcRow + xCoords[xBase + kx]]
                        aAcc += ((px ushr 24) and 0xFF) * wt
                        rAcc += ((px ushr 16) and 0xFF) * wt
                        gAcc += ((px ushr 8) and 0xFF) * wt
                        bAcc += (px and 0xFF) * wt
                    }
                }
                val a = aAcc.roundToInt().coerceIn(0, 255)
                val r = rAcc.roundToInt().coerceIn(0, 255)
                val g = gAcc.roundToInt().coerceIn(0, 255)
                val b = bAcc.roundToInt().coerceIn(0, 255)
                dstPixels[dstRow + dx] = (a shl 24) or (r shl 16) or (g shl 8) or b
            }
        }

        val bicubic = Bitmap.createBitmap(dstPixels, dstW, dstH, Bitmap.Config.ARGB_8888)
        return try {
            sharpenLuminanceClarity(bicubic, (0.30f + intensity * 0.40f).coerceIn(0f, 0.75f))
        } finally {
            if (!bicubic.isRecycled) bicubic.recycle()
        }
    }

    /**
     * Algorithmic offline style transfer presets: Film Noir, Cyberpunk, Watercolor, Oil Painting, Anime, 3D Clay.
     */
    private fun applyStylePreset(
        source: Bitmap,
        stylePreset: String?,
        intensity: Float,
    ): Bitmap {
        val w = source.width
        val h = source.height
        val argb = ensureArgb8888(source)
        val pixels = IntArray(w * h)
        argb.getPixels(pixels, 0, w, 0, 0, w, h)
        if (argb !== source) argb.recycle()

        val preset = stylePreset.orEmpty().lowercase()
        val smoothed = if ("watercolor" in preset || "oil" in preset || "anime" in preset || "clay" in preset) {
            pixels.clone().also { boxBlurArgbInPlace(it, w, h, radius = 2, passes = 2) }
        } else {
            null
        }
        val mix = 0.35f + 0.65f * intensity
        val halfW = w * 0.5f
        val halfH = h * 0.5f

        for (y in 0 until h) {
            val row = y * w
            val ny = (y - halfH) / max(1f, halfH)
            for (x in 0 until w) {
                val idx = row + x
                val px = pixels[idx]
                val a = px and 0xFF000000.toInt()
                val r0 = ((px ushr 16) and 0xFF).toFloat()
                val g0 = ((px ushr 8) and 0xFF).toFloat()
                val b0 = (px and 0xFF).toFloat()

                var nr: Float
                var ng: Float
                var nb: Float

                when {
                    "noir" in preset -> {
                        val luma = (0.33f * r0 + 0.56f * g0 + 0.11f * b0) / 255f
                        val s = (luma * luma * (3f - 2f * luma)).pow(1.08f) * 255f
                        val nx = (x - halfW) / max(1f, halfW)
                        val vig = (1f - 0.38f * (nx * nx + ny * ny)).coerceIn(0.45f, 1f)
                        val v = (s * vig).coerceIn(0f, 255f)
                        nr = v; ng = v; nb = v
                    }
                    "cyber" in preset -> {
                        val luma = (0.299f * r0 + 0.587f * g0 + 0.114f * b0) / 255f
                        val shadowMix = (1f - luma).pow(1.4f)
                        val highMix = luma.pow(1.3f)
                        nr = r0 * 0.92f + highMix * 75f - shadowMix * 28f
                        ng = g0 * 0.88f + shadowMix * 52f - highMix * 18f
                        nb = b0 * 1.10f + shadowMix * 68f + highMix * 48f
                    }
                    "watercolor" in preset -> {
                        val sp = smoothed!![idx]
                        val sr = ((sp ushr 16) and 0xFF).toFloat()
                        val sg = ((sp ushr 8) and 0xFF).toFloat()
                        val sb = (sp and 0xFF).toFloat()
                        val edge = abs(r0 - sr) + abs(g0 - sg) + abs(b0 - sb)
                        val paintR = sr * 0.85f + r0 * 0.15f + 14f - (edge * 0.18f)
                        val paintG = sg * 0.85f + g0 * 0.15f + 12f - (edge * 0.18f)
                        val paintB = sb * 0.85f + b0 * 0.15f + 16f - (edge * 0.18f)
                        nr = paintR; ng = paintG; nb = paintB
                    }
                    "oil" in preset -> {
                        val sp = smoothed!![idx]
                        val sr = ((sp ushr 16) and 0xFF).toFloat()
                        val sg = ((sp ushr 8) and 0xFF).toFloat()
                        val sb = (sp and 0xFF).toFloat()
                        // Posterized brush steps + warm impasto saturation boost
                        fun q(v: Float) = ((v / 26f).roundToInt() * 26f)
                        val luma = 0.299f * sr + 0.587f * sg + 0.114f * sb
                        nr = luma + (q(sr) - luma) * 1.24f
                        ng = luma + (q(sg) - luma) * 1.22f
                        nb = luma + (q(sb) - luma) * 1.18f
                    }
                    "anime" in preset -> {
                        val sp = smoothed!![idx]
                        val sr = ((sp ushr 16) and 0xFF).toFloat()
                        val sg = ((sp ushr 8) and 0xFF).toFloat()
                        val sb = (sp and 0xFF).toFloat()
                        val right = pixels[row + min(w - 1, x + 1)]
                        val down = pixels[min(h - 1, y + 1) * w + x]
                        val edge = max(
                            abs(r0 - ((right ushr 16) and 0xFF)),
                            abs(r0 - ((down ushr 16) and 0xFF)),
                        )
                        fun cel(v: Float) = ((v / 32f).roundToInt() * 32f)
                        val luma = 0.299f * sr + 0.587f * sg + 0.114f * sb
                        val ink = if (edge > 22f) 0.35f else 1f
                        nr = (luma + (cel(sr) - luma) * 1.30f) * ink
                        ng = (luma + (cel(sg) - luma) * 1.30f) * ink
                        nb = (luma + (cel(sb) - luma) * 1.30f) * ink
                    }
                    else -> {
                        // Soft matte 3D Clay / Studio look
                        val sp = smoothed!![idx]
                        val sr = ((sp ushr 16) and 0xFF).toFloat()
                        val sg = ((sp ushr 8) and 0xFF).toFloat()
                        val sb = (sp and 0xFF).toFloat()
                        nr = sr * 0.65f + r0 * 0.35f + 10f
                        ng = sg * 0.65f + g0 * 0.35f + 8f
                        nb = sb * 0.65f + b0 * 0.35f + 12f
                    }
                }

                val r = (r0 + (nr - r0) * mix).roundToInt().coerceIn(0, 255)
                val g = (g0 + (ng - g0) * mix).roundToInt().coerceIn(0, 255)
                val b = (b0 + (nb - b0) * mix).roundToInt().coerceIn(0, 255)
                pixels[idx] = a or (r shl 16) or (g shl 8) or b
            }
        }

        return Bitmap.createBitmap(pixels, w, h, Bitmap.Config.ARGB_8888)
    }

    private fun drawStrokeMaskOnBitmap(
        maskBitmap: Bitmap,
        strokes: List<AiMaskStroke>,
        w: Int,
        h: Int,
        feather: Boolean,
    ) {
        val maskCanvas = Canvas(maskBitmap)
        val minDim = min(w, h).toFloat()
        val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFFFFFFFF.toInt()
            style = Paint.Style.STROKE
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
            if (feather) {
                val featherPx = max(6f, minDim * 0.025f)
                maskFilter = BlurMaskFilter(featherPx, BlurMaskFilter.Blur.NORMAL)
            }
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
    }

    private fun ensureArgb8888(source: Bitmap): Bitmap =
        if (source.config == Bitmap.Config.ARGB_8888) {
            source
        } else {
            source.copy(Bitmap.Config.ARGB_8888, false)
        }
}
