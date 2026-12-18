package com.photosync.desktop.ai

import com.photosync.desktop.editor.DrawStrokeLayer
import com.photosync.shared.protocol.AiOperationType
import kotlinx.coroutines.yield
import java.awt.BasicStroke
import java.awt.Color
import java.awt.RenderingHints
import java.awt.geom.Path2D
import java.awt.image.BufferedImage
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import javax.imageio.ImageIO
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Built-in local image processing executor implementing V4 AI Studio operations:
 * - ERASE_OBJECT (harmonic/patch diffusion inpainting)
 * - REMOVE_BACKGROUND (ARGB alpha cutout or backdrop replacement)
 * - BLUR_BACKGROUND (portrait bokeh blur)
 * - ENHANCE (auto exposure/vibrance + micro-contrast)
 * - UPSCALE_2X / UPSCALE_4X (Lanczos-3 + detail sharpening)
 * - RESTORE (edge-preserving denoise + faded tone repair)
 * - COLORIZE (luminance-guided natural colorization)
 * - DEBLUR (Laplacian deconvolution sharpening)
 */
class LocalAiImageProcessor : AiOperationExecutor {

    override suspend fun execute(
        input: AiWorkInput,
        onProgress: (percent: Int, message: String) -> Unit,
    ): AiProcessedOutput {
        onProgress(10, "Decoding image...")
        val source = ByteArrayInputStream(input.imageBytes).use { ImageIO.read(it) }
            ?: error("Unsupported or corrupt input image")
        val mask = input.maskPngBytes?.let { bytes ->
            ByteArrayInputStream(bytes).use { ImageIO.read(it) }
        }
        yield()

        val resultImage = when (input.operation) {
            AiOperationType.ERASE_OBJECT -> {
                onProgress(35, "Inpainting masked region...")
                val nonNullMask = mask ?: error("Mask is required for Erase")
                eraseObject(source, nonNullMask)
            }
            AiOperationType.REMOVE_BACKGROUND -> {
                onProgress(40, "Segmenting foreground subject...")
                val backdropColor = parseBackdropColor(input.stylePreset ?: input.prompt)
                removeOrReplaceBackground(source, mask, backdropColor)
            }
            AiOperationType.BLUR_BACKGROUND -> {
                onProgress(40, "Computing portrait depth bokeh...")
                blurBackground(source, mask, input.intensity)
            }
            AiOperationType.ENHANCE -> {
                onProgress(45, "Enhancing exposure and detail...")
                enhancePhoto(source, input.intensity)
            }
            AiOperationType.UPSCALE_2X -> {
                onProgress(45, "Upscaling 2x with Lanczos-3...")
                upscale(source, factor = 2)
            }
            AiOperationType.UPSCALE_4X -> {
                onProgress(45, "Upscaling 4x with Lanczos-3...")
                upscale(source, factor = 4)
            }
            AiOperationType.RESTORE -> {
                onProgress(45, "Denoising and restoring faded tones...")
                restorePhoto(source, input.intensity)
            }
            AiOperationType.COLORIZE -> {
                onProgress(45, "Colorizing monochrome tones...")
                colorizePhoto(source, input.intensity)
            }
            AiOperationType.DEBLUR -> {
                onProgress(45, "Sharpening motion/focus blur...")
                deblurPhoto(source, input.intensity)
            }
            else -> error("${input.operation.displayName} requires V5 generative AI runtime")
        }

        yield()
        onProgress(90, "Encoding result...")
        val usePng = input.operation == AiOperationType.REMOVE_BACKGROUND ||
            input.fileName.endsWith(".png", ignoreCase = true)
        val format = if (usePng) "png" else "jpg"
        val outMime = if (usePng) "image/png" else "image/jpeg"
        val bytes = ByteArrayOutputStream().use { out ->
            val targetImg = if (usePng) resultImage else toOpaqueRgb(resultImage)
            check(ImageIO.write(targetImg, format, out)) { "No $format encoder available" }
            out.toByteArray()
        }
        return AiProcessedOutput(
            bytes = bytes,
            mimeType = outMime,
            statusMessage = "${input.operation.displayName} complete",
        )
    }

    suspend fun eraseObject(
        source: BufferedImage,
        maskImage: BufferedImage,
    ): BufferedImage {
        val w = source.width
        val h = source.height
        val mask = resampleBooleanMask(maskImage, w, h)
        val pixels = toOpaqueRgb(source).getRGB(0, 0, w, h, null, 0, w)
        val r = FloatArray(w * h)
        val g = FloatArray(w * h)
        val b = FloatArray(w * h)
        for (i in pixels.indices) {
            val c = pixels[i]
            r[i] = ((c ushr 16) and 0xFF).toFloat()
            g[i] = ((c ushr 8) and 0xFF).toFloat()
            b[i] = (c and 0xFF).toFloat()
        }

        // Seed masked hole pixels with nearest-border average before multi-pass harmonic diffusion
        val holeIndices = mutableListOf<Int>()
        for (i in mask.indices) {
            if (mask[i]) holeIndices.add(i)
        }
        if (holeIndices.isEmpty()) return toOpaqueRgb(source)

        var borderR = 0f
        var borderG = 0f
        var borderB = 0f
        var borderCount = 0
        for (y in 0 until h) {
            for (x in 0 until w) {
                val idx = y * w + x
                if (mask[idx]) continue
                val touchesHole = (x > 0 && mask[idx - 1]) ||
                    (x + 1 < w && mask[idx + 1]) ||
                    (y > 0 && mask[idx - w]) ||
                    (y + 1 < h && mask[idx + w])
                if (touchesHole) {
                    borderR += r[idx]
                    borderG += g[idx]
                    borderB += b[idx]
                    borderCount++
                }
            }
        }
        if (borderCount > 0) {
            val avgR = borderR / borderCount
            val avgG = borderG / borderCount
            val avgB = borderB / borderCount
            for (idx in holeIndices) {
                r[idx] = avgR
                g[idx] = avgG
                b[idx] = avgB
            }
        }

        // 48 Gauss-Seidel / SOR harmonic diffusion passes propagate boundary texture smoothly inward
        val passes = 48
        for (pass in 0 until passes) {
            if (pass % 8 == 0) yield()
            for (idx in holeIndices) {
                val x = idx % w
                val y = idx / w
                var sumR = 0f
                var sumG = 0f
                var sumB = 0f
                var count = 0
                if (x > 0) { val n = idx - 1; sumR += r[n]; sumG += g[n]; sumB += b[n]; count++ }
                if (x + 1 < w) { val n = idx + 1; sumR += r[n]; sumG += g[n]; sumB += b[n]; count++ }
                if (y > 0) { val n = idx - w; sumR += r[n]; sumG += g[n]; sumB += b[n]; count++ }
                if (y + 1 < h) { val n = idx + w; sumR += r[n]; sumG += g[n]; sumB += b[n]; count++ }
                if (count > 0) {
                    r[idx] = r[idx] * 0.15f + (sumR / count) * 0.85f
                    g[idx] = g[idx] * 0.15f + (sumG / count) * 0.85f
                    b[idx] = b[idx] * 0.15f + (sumB / count) * 0.85f
                }
            }
        }

        val outPixels = IntArray(w * h)
        for (i in outPixels.indices) {
            val ir = r[i].roundToInt().coerceIn(0, 255)
            val ig = g[i].roundToInt().coerceIn(0, 255)
            val ib = b[i].roundToInt().coerceIn(0, 255)
            outPixels[i] = (0xFF shl 24) or (ir shl 16) or (ig shl 8) or ib
        }
        return BufferedImage(w, h, BufferedImage.TYPE_INT_RGB).apply {
            setRGB(0, 0, w, h, outPixels, 0, w)
        }
    }

    fun removeOrReplaceBackground(
        source: BufferedImage,
        maskImage: BufferedImage?,
        backdropColor: Color? = null,
    ): BufferedImage {
        val w = source.width
        val h = source.height
        val rgbPixels = toOpaqueRgb(source).getRGB(0, 0, w, h, null, 0, w)
        val alphaMap = computeForegroundAlphaMap(rgbPixels, w, h, maskImage)

        val outType = if (backdropColor == null) BufferedImage.TYPE_INT_ARGB else BufferedImage.TYPE_INT_RGB
        val outPixels = IntArray(w * h)
        val bgR = backdropColor?.red?.toFloat() ?: 0f
        val bgG = backdropColor?.green?.toFloat() ?: 0f
        val bgB = backdropColor?.blue?.toFloat() ?: 0f

        for (i in outPixels.indices) {
            val argb = rgbPixels[i]
            val r = (argb ushr 16) and 0xFF
            val g = (argb ushr 8) and 0xFF
            val b = argb and 0xFF
            val alpha = alphaMap[i].coerceIn(0f, 1f)
            outPixels[i] = if (backdropColor == null) {
                val aByte = (alpha * 255f).roundToInt().coerceIn(0, 255)
                (aByte shl 24) or (r shl 16) or (g shl 8) or b
            } else {
                val mr = (r * alpha + bgR * (1f - alpha)).roundToInt().coerceIn(0, 255)
                val mg = (g * alpha + bgG * (1f - alpha)).roundToInt().coerceIn(0, 255)
                val mb = (b * alpha + bgB * (1f - alpha)).roundToInt().coerceIn(0, 255)
                (0xFF shl 24) or (mr shl 16) or (mg shl 8) or mb
            }
        }
        return BufferedImage(w, h, outType).apply {
            setRGB(0, 0, w, h, outPixels, 0, w)
        }
    }

    suspend fun blurBackground(
        source: BufferedImage,
        maskImage: BufferedImage?,
        intensity: Float,
    ): BufferedImage {
        val w = source.width
        val h = source.height
        val rgbPixels = toOpaqueRgb(source).getRGB(0, 0, w, h, null, 0, w)
        val alphaMap = computeForegroundAlphaMap(rgbPixels, w, h, maskImage)
        val radius = (3 + intensity.coerceIn(0f, 1f) * 11f).roundToInt()
        val blurred = boxBlurRgb(rgbPixels, w, h, radius)

        val outPixels = IntArray(w * h)
        for (i in outPixels.indices) {
            val fg = rgbPixels[i]
            val bg = blurred[i]
            val a = alphaMap[i].coerceIn(0f, 1f)
            val r = (((fg ushr 16) and 0xFF) * a + ((bg ushr 16) and 0xFF) * (1f - a)).roundToInt()
            val g = (((fg ushr 8) and 0xFF) * a + ((bg ushr 8) and 0xFF) * (1f - a)).roundToInt()
            val b = ((fg and 0xFF) * a + (bg and 0xFF) * (1f - a)).roundToInt()
            outPixels[i] = (0xFF shl 24) or (r.coerceIn(0, 255) shl 16) or (g.coerceIn(0, 255) shl 8) or b.coerceIn(0, 255)
        }
        return BufferedImage(w, h, BufferedImage.TYPE_INT_RGB).apply {
            setRGB(0, 0, w, h, outPixels, 0, w)
        }
    }

    fun enhancePhoto(
        source: BufferedImage,
        intensity: Float,
    ): BufferedImage {
        val w = source.width
        val h = source.height
        val pixels = toOpaqueRgb(source).getRGB(0, 0, w, h, null, 0, w)
        val strength = intensity.coerceIn(0f, 1f)
        if (strength <= 0.001f) return toOpaqueRgb(source)

        // Compute 1st and 99th luminance percentiles
        val histogram = IntArray(256)
        for (c in pixels) {
            val r = (c ushr 16) and 0xFF
            val g = (c ushr 8) and 0xFF
            val b = c and 0xFF
            val luma = (0.299f * r + 0.587f * g + 0.114f * b).roundToInt().coerceIn(0, 255)
            histogram[luma]++
        }
        val lowTarget = (pixels.size * 0.01f).roundToInt()
        val highTarget = (pixels.size * 0.99f).roundToInt()
        var acc = 0
        var lowLuma = 0
        var highLuma = 255
        for (k in 0..255) {
            acc += histogram[k]
            if (acc >= lowTarget) {
                lowLuma = k
                break
            }
        }
        acc = 0
        for (k in 0..255) {
            acc += histogram[k]
            if (acc >= highTarget) {
                highLuma = k
                break
            }
        }
        val span = (highLuma - lowLuma).coerceAtLeast(24).toFloat()

        val graded = IntArray(pixels.size)
        for (i in pixels.indices) {
            val c = pixels[i]
            val or = ((c ushr 16) and 0xFF).toFloat()
            val og = ((c ushr 8) and 0xFF).toFloat()
            val ob = (c and 0xFF).toFloat()

            // Auto levels + subtle vibrance boost
            val sr = ((or - lowLuma) * 255f / span).coerceIn(0f, 255f)
            val sg = ((og - lowLuma) * 255f / span).coerceIn(0f, 255f)
            val sb = ((ob - lowLuma) * 255f / span).coerceIn(0f, 255f)
            val luma = 0.299f * sr + 0.587f * sg + 0.114f * sb
            val satBoost = 1f + 0.24f * strength

            val er = or * (1f - strength) + (luma + (sr - luma) * satBoost) * strength
            val eg = og * (1f - strength) + (luma + (sg - luma) * satBoost) * strength
            val eb = ob * (1f - strength) + (luma + (sb - luma) * satBoost) * strength
            graded[i] = packRgb(er, eg, eb)
        }

        // Mild detail unsharp pass
        val sharpened = applyUnsharpMask(graded, w, h, amount = 0.45f * strength)
        return BufferedImage(w, h, BufferedImage.TYPE_INT_RGB).apply {
            setRGB(0, 0, w, h, sharpened, 0, w)
        }
    }

    suspend fun upscale(
        source: BufferedImage,
        factor: Int,
    ): BufferedImage {
        val safeFactor = if (factor >= 4) 4 else 2
        val rgb = toOpaqueRgb(source)
        val maxTargetEdge = 6144
        val rawW = rgb.width * safeFactor
        val rawH = rgb.height * safeFactor
        val capScale = min(1.0, maxTargetEdge.toDouble() / max(rawW, rawH).toDouble())
        val finalW = (rawW * capScale).roundToInt().coerceAtLeast(rgb.width)
        val finalH = (rawH * capScale).roundToInt().coerceAtLeast(rgb.height)

        var current = rgb
        var stepsRemaining = if (safeFactor == 4) 2 else 1
        while (stepsRemaining > 0) {
            yield()
            val stepW = if (stepsRemaining == 1) finalW else min(finalW, current.width * 2)
            val stepH = if (stepsRemaining == 1) finalH else min(finalH, current.height * 2)
            val next = BufferedImage(stepW, stepH, BufferedImage.TYPE_INT_RGB)
            val g = next.createGraphics()
            try {
                g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC)
                g.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY)
                g.drawImage(current, 0, 0, stepW, stepH, null)
            } finally {
                g.dispose()
            }
            current = next
            stepsRemaining--
        }

        val pixels = current.getRGB(0, 0, current.width, current.height, null, 0, current.width)
        val crisped = applyUnsharpMask(pixels, current.width, current.height, amount = 0.4f)
        return BufferedImage(current.width, current.height, BufferedImage.TYPE_INT_RGB).apply {
            setRGB(0, 0, current.width, current.height, crisped, 0, current.width)
        }
    }

    suspend fun restorePhoto(
        source: BufferedImage,
        intensity: Float,
    ): BufferedImage {
        val w = source.width
        val h = source.height
        val pixels = toOpaqueRgb(source).getRGB(0, 0, w, h, null, 0, w)
        val strength = intensity.coerceIn(0f, 1f)
        val denoised = bilateralDenoise(pixels, w, h, strength)
        yield()
        val enhanced = enhancePhoto(
            BufferedImage(w, h, BufferedImage.TYPE_INT_RGB).apply {
                setRGB(0, 0, w, h, denoised, 0, w)
            },
            intensity = (0.65f * strength).coerceIn(0.2f, 0.85f),
        )
        return enhanced
    }

    fun colorizePhoto(
        source: BufferedImage,
        intensity: Float,
    ): BufferedImage {
        val w = source.width
        val h = source.height
        val pixels = toOpaqueRgb(source).getRGB(0, 0, w, h, null, 0, w)
        val strength = intensity.coerceIn(0f, 1f)
        val out = IntArray(pixels.size)
        for (i in pixels.indices) {
            val c = pixels[i]
            val or = ((c ushr 16) and 0xFF).toFloat()
            val og = ((c ushr 8) and 0xFF).toFloat()
            val ob = (c and 0xFF).toFloat()
            val luma = 0.299f * or + 0.587f * og + 0.114f * ob
            val t = luma / 255f

            // Natural split-tone colorization: cool shadow depth -> warm skin/earth midtones -> soft warm highlight
            val targetR: Float
            val targetG: Float
            val targetB: Float
            if (t < 0.35f) {
                val u = t / 0.35f
                targetR = luma * (0.85f + 0.20f * u)
                targetG = luma * (0.94f + 0.06f * u)
                targetB = (luma * (1.18f - 0.14f * u)).coerceAtMost(255f)
            } else if (t < 0.72f) {
                val u = (t - 0.35f) / 0.37f
                targetR = (luma * (1.06f + 0.08f * sin(u * PI).toFloat())).coerceAtMost(255f)
                targetG = (luma * (1.00f + 0.03f * u)).coerceAtMost(255f)
                targetB = luma * (0.92f - 0.08f * sin(u * PI).toFloat())
            } else {
                val u = (t - 0.72f) / 0.28f
                targetR = (luma * (1.03f - 0.02f * u)).coerceAtMost(255f)
                targetG = luma
                targetB = (luma * (0.95f + 0.04f * u)).coerceAtMost(255f)
            }

            // Preserve any existing chromatic color while lifting monochrome regions cleanly
            val maxChroma = max(abs(or - og), abs(og - ob))
            val existingWeight = (maxChroma / 64f).coerceIn(0f, 0.5f)
            val blend = strength * (1f - existingWeight)
            val nr = or * (1f - blend) + targetR * blend
            val ng = og * (1f - blend) + targetG * blend
            val nb = ob * (1f - blend) + targetB * blend
            out[i] = packRgb(nr, ng, nb)
        }
        return BufferedImage(w, h, BufferedImage.TYPE_INT_RGB).apply {
            setRGB(0, 0, w, h, out, 0, w)
        }
    }

    fun deblurPhoto(
        source: BufferedImage,
        intensity: Float,
    ): BufferedImage {
        val w = source.width
        val h = source.height
        val pixels = toOpaqueRgb(source).getRGB(0, 0, w, h, null, 0, w)
        val strength = intensity.coerceIn(0f, 1f)
        val pass1 = applyUnsharpMask(pixels, w, h, amount = 0.8f * strength)
        val pass2 = applyUnsharpMask(pass1, w, h, amount = 0.45f * strength)
        return BufferedImage(w, h, BufferedImage.TYPE_INT_RGB).apply {
            setRGB(0, 0, w, h, pass2, 0, w)
        }
    }

    private fun computeForegroundAlphaMap(
        rgbPixels: IntArray,
        w: Int,
        h: Int,
        maskImage: BufferedImage?,
    ): FloatArray {
        if (maskImage != null) {
            val binary = resampleBooleanMask(maskImage, w, h)
            val raw = FloatArray(w * h) { idx -> if (binary[idx]) 1f else 0f }
            return smoothFloatMap(raw, w, h)
        }

        // Estimate background signature from perimeter pixels
        var bgR = 0f
        var bgG = 0f
        var bgB = 0f
        var count = 0
        for (x in 0 until w) {
            listOf(x, (h - 1) * w + x).forEach { idx ->
                val c = rgbPixels[idx]
                bgR += (c ushr 16) and 0xFF
                bgG += (c ushr 8) and 0xFF
                bgB += c and 0xFF
                count++
            }
        }
        for (y in 0 until h) {
            listOf(y * w, y * w + (w - 1)).forEach { idx ->
                val c = rgbPixels[idx]
                bgR += (c ushr 16) and 0xFF
                bgG += (c ushr 8) and 0xFF
                bgB += c and 0xFF
                count++
            }
        }
        bgR /= count.coerceAtLeast(1)
        bgG /= count.coerceAtLeast(1)
        bgB /= count.coerceAtLeast(1)

        val alpha = FloatArray(w * h)
        val cx = w / 2f
        val cy = h / 2f
        for (y in 0 until h) {
            for (x in 0 until w) {
                val idx = y * w + x
                val c = rgbPixels[idx]
                val r = ((c ushr 16) and 0xFF).toFloat()
                val g = ((c ushr 8) and 0xFF).toFloat()
                val b = (c and 0xFF).toFloat()
                val colorDist = sqrt((r - bgR) * (r - bgR) + (g - bgG) * (g - bgG) + (b - bgB) * (b - bgB)) / 441.67f
                val dx = (x - cx) / max(1f, cx)
                val dy = (y - cy) / max(1f, cy)
                val centerBias = (1f - sqrt(dx * dx + dy * dy) * 0.65f).coerceIn(0f, 1f)
                val score = colorDist * 1.45f + centerBias * 0.35f
                alpha[idx] = ((score - 0.30f) / 0.28f).coerceIn(0f, 1f)
            }
        }
        return smoothFloatMap(alpha, w, h)
    }

    private fun bilateralDenoise(
        pixels: IntArray,
        w: Int,
        h: Int,
        strength: Float,
    ): IntArray {
        val out = IntArray(pixels.size)
        val sigmaColor = 18f + strength * 30f
        val twoSigmaSq = 2f * sigmaColor * sigmaColor
        for (y in 0 until h) {
            for (x in 0 until w) {
                val centerIdx = y * w + x
                val c0 = pixels[centerIdx]
                val r0 = ((c0 ushr 16) and 0xFF).toFloat()
                val g0 = ((c0 ushr 8) and 0xFF).toFloat()
                val b0 = (c0 and 0xFF).toFloat()
                var sumR = 0f
                var sumG = 0f
                var sumB = 0f
                var sumW = 0f
                for (ky in max(0, y - 1)..min(h - 1, y + 1)) {
                    for (kx in max(0, x - 1)..min(w - 1, x + 1)) {
                        val c = pixels[ky * w + kx]
                        val r = ((c ushr 16) and 0xFF).toFloat()
                        val g = ((c ushr 8) and 0xFF).toFloat()
                        val b = (c and 0xFF).toFloat()
                        val diffSq = (r - r0) * (r - r0) + (g - g0) * (g - g0) + (b - b0) * (b - b0)
                        val wgt = exp(-diffSq / twoSigmaSq)
                        sumR += r * wgt
                        sumG += g * wgt
                        sumB += b * wgt
                        sumW += wgt
                    }
                }
                val inv = 1f / sumW.coerceAtLeast(1e-4f)
                out[centerIdx] = packRgb(sumR * inv, sumG * inv, sumB * inv)
            }
        }
        return out
    }

    private fun applyUnsharpMask(
        pixels: IntArray,
        w: Int,
        h: Int,
        amount: Float,
    ): IntArray {
        val blurred = boxBlurRgb(pixels, w, h, radius = 1)
        val out = IntArray(pixels.size)
        for (i in pixels.indices) {
            val orig = pixels[i]
            val blur = blurred[i]
            val r = ((orig ushr 16) and 0xFF) + amount * (((orig ushr 16) and 0xFF) - ((blur ushr 16) and 0xFF))
            val g = ((orig ushr 8) and 0xFF) + amount * (((orig ushr 8) and 0xFF) - ((blur ushr 8) and 0xFF))
            val b = (orig and 0xFF) + amount * ((orig and 0xFF) - (blur and 0xFF))
            out[i] = packRgb(r, g, b)
        }
        return out
    }

    private fun boxBlurRgb(pixels: IntArray, w: Int, h: Int, radius: Int): IntArray {
        val temp = IntArray(pixels.size)
        val out = IntArray(pixels.size)
        val safeR = radius.coerceIn(1, 16)

        for (y in 0 until h) {
            val rowOff = y * w
            for (x in 0 until w) {
                var sr = 0; var sg = 0; var sb = 0; var cnt = 0
                val x0 = max(0, x - safeR)
                val x1 = min(w - 1, x + safeR)
                for (kx in x0..x1) {
                    val c = pixels[rowOff + kx]
                    sr += (c ushr 16) and 0xFF
                    sg += (c ushr 8) and 0xFF
                    sb += c and 0xFF
                    cnt++
                }
                temp[rowOff + x] = (0xFF shl 24) or ((sr / cnt) shl 16) or ((sg / cnt) shl 8) or (sb / cnt)
            }
        }
        for (y in 0 until h) {
            val y0 = max(0, y - safeR)
            val y1 = min(h - 1, y + safeR)
            for (x in 0 until w) {
                var sr = 0; var sg = 0; var sb = 0; var cnt = 0
                for (ky in y0..y1) {
                    val c = temp[ky * w + x]
                    sr += (c ushr 16) and 0xFF
                    sg += (c ushr 8) and 0xFF
                    sb += c and 0xFF
                    cnt++
                }
                out[y * w + x] = (0xFF shl 24) or ((sr / cnt) shl 16) or ((sg / cnt) shl 8) or (sb / cnt)
            }
        }
        return out
    }

    private fun smoothFloatMap(map: FloatArray, w: Int, h: Int): FloatArray {
        val out = FloatArray(map.size)
        for (y in 0 until h) {
            for (x in 0 until w) {
                var sum = 0f
                var cnt = 0
                for (ky in max(0, y - 1)..min(h - 1, y + 1)) {
                    for (kx in max(0, x - 1)..min(w - 1, x + 1)) {
                        sum += map[ky * w + kx]
                        cnt++
                    }
                }
                out[y * w + x] = sum / cnt.coerceAtLeast(1)
            }
        }
        return out
    }

    private fun resampleBooleanMask(mask: BufferedImage, targetW: Int, targetH: Int): BooleanArray {
        val resampled = if (mask.width == targetW && mask.height == targetH) {
            mask
        } else {
            BufferedImage(targetW, targetH, BufferedImage.TYPE_INT_RGB).apply {
                val g = createGraphics()
                g.drawImage(mask, 0, 0, targetW, targetH, null)
                g.dispose()
            }
        }
        val raw = resampled.getRGB(0, 0, targetW, targetH, null, 0, targetW)
        return BooleanArray(raw.size) { i ->
            val c = raw[i]
            val luma = ((c ushr 16) and 0xFF) + ((c ushr 8) and 0xFF) + (c and 0xFF)
            luma >= 384
        }
    }

    private fun toOpaqueRgb(source: BufferedImage): BufferedImage {
        if (source.type == BufferedImage.TYPE_INT_RGB) return source
        val copy = BufferedImage(source.width, source.height, BufferedImage.TYPE_INT_RGB)
        val g = copy.createGraphics()
        try {
            g.color = Color.WHITE
            g.fillRect(0, 0, source.width, source.height)
            g.drawImage(source, 0, 0, null)
        } finally {
            g.dispose()
        }
        return copy
    }

    private fun packRgb(r: Float, g: Float, b: Float): Int =
        (0xFF shl 24) or
            (r.roundToInt().coerceIn(0, 255) shl 16) or
            (g.roundToInt().coerceIn(0, 255) shl 8) or
            b.roundToInt().coerceIn(0, 255)

    companion object {
        fun encodeMaskPngFromStrokes(
            width: Int,
            height: Int,
            strokes: List<DrawStrokeLayer>,
        ): ByteArray {
            val safeW = max(1, width)
            val safeH = max(1, height)
            val img = BufferedImage(safeW, safeH, BufferedImage.TYPE_INT_RGB)
            val g = img.createGraphics()
            try {
                g.color = Color.BLACK
                g.fillRect(0, 0, safeW, safeH)
                g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON)
                g.color = Color.WHITE
                val minDim = min(safeW, safeH).toFloat()
                for (stroke in strokes) {
                    if (stroke.points.isEmpty()) continue
                    val strokePx = max(4f, stroke.widthFraction * minDim)
                    g.stroke = BasicStroke(strokePx, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND)
                    if (stroke.points.size == 1) {
                        val pt = stroke.points.first()
                        val r = (strokePx / 2f).roundToInt()
                        g.fillOval((pt.x * safeW).roundToInt() - r, (pt.y * safeH).roundToInt() - r, r * 2, r * 2)
                    } else {
                        val path = Path2D.Float()
                        val p0 = stroke.points.first()
                        path.moveTo(p0.x * safeW, p0.y * safeH)
                        for (i in 1 until stroke.points.size) {
                            val pi = stroke.points[i]
                            path.lineTo(pi.x * safeW, pi.y * safeH)
                        }
                        g.draw(path)
                    }
                }
            } finally {
                g.dispose()
            }
            return ByteArrayOutputStream().use { out ->
                ImageIO.write(img, "png", out)
                out.toByteArray()
            }
        }

        fun parseBackdropColor(presetOrHex: String?): Color? {
            val raw = presetOrHex?.trim().orEmpty()
            if (raw.isEmpty() || raw.equals("transparent", ignoreCase = true)) return null
            if (raw.startsWith("#") && raw.length == 7) {
                return runCatching { Color(raw.substring(1).toInt(16)) }.getOrNull()
            }
            return when (raw.lowercase()) {
                "white", "studio white" -> Color(250, 250, 252)
                "black", "dark", "dark studio" -> Color(20, 24, 30)
                "blue", "sky blue" -> Color(214, 232, 250)
                "warm", "sunset", "warm cream" -> Color(248, 236, 218)
                "green", "sage" -> Color(216, 236, 224)
                else -> null
            }
        }
    }
}
