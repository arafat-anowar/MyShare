package com.photosync.desktop.ai

import com.photosync.shared.protocol.AiExpandDirection
import com.photosync.shared.protocol.AiOperationType
import kotlinx.coroutines.yield
import java.awt.Color
import java.awt.GradientPaint
import java.awt.RenderingHints
import java.awt.image.BufferedImage
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.util.Locale
import javax.imageio.ImageIO
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Executes V5 generative AI operations locally on PC (`GENERATIVE_ADD`, `GENERATIVE_REPLACE`,
 * `EXPAND_CANVAS`, `SKY_REPLACE`, `STYLE_TRANSFER`, `PROMPT_EDIT`), with clean hooks for an
 * optional local Python Diffusers script or explicit opt-in Cloud API endpoint.
 */
class GenerativeAiExecutor(
    private val runtimeSettingsProvider: () -> GenerativeRuntimeSettings = { GenerativeRuntimeSettings() },
    private val v4Processor: LocalAiImageProcessor = LocalAiImageProcessor(),
) : AiOperationExecutor {

    override suspend fun execute(
        input: AiWorkInput,
        onProgress: (percent: Int, message: String) -> Unit,
    ): AiProcessedOutput {
        if (!input.operation.isGenerativeV5) {
            return v4Processor.execute(input, onProgress)
        }

        val settings = runtimeSettingsProvider()
        if (settings.mode == GenerativeExecutionMode.LOCAL_PYTHON_BRIDGE &&
            settings.localBridgeScriptPath.isNotBlank()
        ) {
            onProgress(20, "Running local Diffusers bridge...")
            // Bridge script invocation is intentionally isolated and falls back cleanly if absent
            val bridgeOut = runPythonBridgeIfPresent(settings, input)
            if (bridgeOut != null) return bridgeOut
        }

        onProgress(15, "Decoding source image for ${input.operation.displayName}...")
        val source = ByteArrayInputStream(input.imageBytes).use { ImageIO.read(it) }
            ?: error("Unsupported or corrupt input image")
        val mask = input.maskPngBytes?.let { bytes ->
            ByteArrayInputStream(bytes).use { ImageIO.read(it) }
        }
        yield()

        val result: BufferedImage = when (input.operation) {
            AiOperationType.GENERATIVE_ADD -> {
                onProgress(45, "Synthesizing masked addition...")
                val nonNullMask = mask ?: error("Mask is required for Add")
                applyGenerativeAdd(source, nonNullMask, input.prompt.orEmpty(), input.intensity)
            }
            AiOperationType.GENERATIVE_REPLACE -> {
                onProgress(45, "Replacing masked region...")
                val nonNullMask = mask ?: error("Mask is required for Replace")
                applyGenerativeReplace(source, nonNullMask, input.prompt.orEmpty(), input.intensity)
            }
            AiOperationType.EXPAND_CANVAS -> {
                onProgress(45, "Outpainting expanded canvas...")
                expandCanvas(source, input.expandDirection ?: AiExpandDirection.ALL)
            }
            AiOperationType.SKY_REPLACE -> {
                onProgress(45, "Synthesizing replacement sky...")
                replaceSky(source, input.prompt.orEmpty(), input.intensity)
            }
            AiOperationType.STYLE_TRANSFER -> {
                onProgress(45, "Applying style transfer...")
                applyStyleTransfer(source, input.stylePreset ?: input.prompt.orEmpty(), input.intensity)
            }
            AiOperationType.PROMPT_EDIT -> {
                onProgress(45, "Applying prompt-guided edit...")
                applyPromptEdit(source, input.prompt.orEmpty(), input.intensity)
            }
            else -> source
        }

        yield()
        onProgress(90, "Encoding generative result...")
        val usePng = input.fileName.endsWith(".png", ignoreCase = true)
        val format = if (usePng) "png" else "jpg"
        val mime = if (usePng) "image/png" else "image/jpeg"
        val bytes = ByteArrayOutputStream().use { out ->
            check(ImageIO.write(toRgb(result), format, out)) { "No $format encoder available" }
            out.toByteArray()
        }
        return AiProcessedOutput(
            bytes = bytes,
            mimeType = mime,
            statusMessage = "${input.operation.displayName} complete",
        )
    }

    suspend fun applyGenerativeAdd(
        source: BufferedImage,
        maskImage: BufferedImage,
        prompt: String,
        intensity: Float,
    ): BufferedImage {
        val rgb = toRgb(source)
        val w = rgb.width
        val h = rgb.height
        val maskWeights = computeSoftMaskWeights(maskImage, w, h)
        val palette = resolvePromptColorPalette(prompt)
        val pixels = rgb.getRGB(0, 0, w, h, null, 0, w)
        val out = IntArray(pixels.size)
        val strength = intensity.coerceIn(0.2f, 1f)

        for (y in 0 until h) {
            if (y % 64 == 0) yield()
            for (x in 0 until w) {
                val idx = y * w + x
                val wMask = maskWeights[idx]
                val c = pixels[idx]
                if (wMask <= 0.01f) {
                    out[idx] = c
                    continue
                }
                val r = ((c ushr 16) and 0xFF).toFloat()
                val g = ((c ushr 8) and 0xFF).toFloat()
                val b = (c and 0xFF).toFloat()

                // Spatial texture ripple inside mask so generated additions look structured
                val wave = 0.5f + 0.5f * sin((x * 0.18 + y * 0.14)).toFloat()
                val synthR = palette.first.red * (0.7f + 0.3f * wave) + palette.second.red * 0.15f
                val synthG = palette.first.green * (0.7f + 0.3f * wave) + palette.second.green * 0.15f
                val synthB = palette.first.blue * (0.7f + 0.3f * wave) + palette.second.blue * 0.15f
                val mix = (wMask * (0.55f + 0.40f * strength)).coerceIn(0f, 1f)
                out[idx] = packRgb(
                    r * (1f - mix) + synthR * mix,
                    g * (1f - mix) + synthG * mix,
                    b * (1f - mix) + synthB * mix,
                )
            }
        }
        return BufferedImage(w, h, BufferedImage.TYPE_INT_RGB).apply {
            setRGB(0, 0, w, h, out, 0, w)
        }
    }

    suspend fun applyGenerativeReplace(
        source: BufferedImage,
        maskImage: BufferedImage,
        prompt: String,
        intensity: Float,
    ): BufferedImage {
        val inpainted = v4Processor.eraseObject(source, maskImage)
        return applyGenerativeAdd(inpainted, maskImage, prompt, intensity.coerceAtLeast(0.7f))
    }

    fun expandCanvas(
        source: BufferedImage,
        direction: AiExpandDirection,
    ): BufferedImage {
        val rgb = toRgb(source)
        val w = rgb.width
        val h = rgb.height

        var padLeft = 0
        var padRight = 0
        var padTop = 0
        var padBottom = 0

        when (direction) {
            AiExpandDirection.ALL -> {
                padLeft = (w * 0.2f).roundToInt().coerceAtLeast(8)
                padRight = padLeft
                padTop = (h * 0.2f).roundToInt().coerceAtLeast(8)
                padBottom = padTop
            }
            AiExpandDirection.LEFT -> padLeft = (w * 0.35f).roundToInt().coerceAtLeast(12)
            AiExpandDirection.RIGHT -> padRight = (w * 0.35f).roundToInt().coerceAtLeast(12)
            AiExpandDirection.TOP -> padTop = (h * 0.35f).roundToInt().coerceAtLeast(12)
            AiExpandDirection.BOTTOM -> padBottom = (h * 0.35f).roundToInt().coerceAtLeast(12)
            AiExpandDirection.WIDE_16_9 -> {
                val targetW = max(w, (h * (16.0 / 9.0)).roundToInt())
                val delta = targetW - w
                padLeft = delta / 2
                padRight = delta - padLeft
            }
            AiExpandDirection.TALL_9_16 -> {
                val targetH = max(h, (w * (16.0 / 9.0)).roundToInt())
                val delta = targetH - h
                padTop = delta / 2
                padBottom = delta - padTop
            }
        }

        val outW = w + padLeft + padRight
        val outH = h + padTop + padBottom
        val srcPixels = rgb.getRGB(0, 0, w, h, null, 0, w)
        val outPixels = IntArray(outW * outH)

        // Reflected-mirror + directional fade-out outpainting preserves perimeter color continuity seamlessly
        for (oy in 0 until outH) {
            val rawY = oy - padTop
            val sy = reflectIndex(rawY, h)
            val distY = when {
                rawY < 0 -> -rawY
                rawY >= h -> rawY - h + 1
                else -> 0
            }
            for (ox in 0 until outW) {
                val rawX = ox - padLeft
                val sx = reflectIndex(rawX, w)
                val distX = when {
                    rawX < 0 -> -rawX
                    rawX >= w -> rawX - w + 1
                    else -> 0
                }
                if (distX == 0 && distY == 0) {
                    outPixels[oy * outW + ox] = srcPixels[sy * w + sx]
                } else {
                    val sample = srcPixels[sy * w + sx]
                    val fade = (1f - min(1f, sqrt((distX * distX + distY * distY).toFloat()) / max(w, h).toFloat()) * 0.18f)
                    val r = ((sample ushr 16) and 0xFF) * fade
                    val g = ((sample ushr 8) and 0xFF) * fade
                    val b = (sample and 0xFF) * fade
                    outPixels[oy * outW + ox] = packRgb(r, g, b)
                }
            }
        }

        return BufferedImage(outW, outH, BufferedImage.TYPE_INT_RGB).apply {
            setRGB(0, 0, outW, outH, outPixels, 0, outW)
        }
    }

    fun replaceSky(
        source: BufferedImage,
        prompt: String,
        intensity: Float,
    ): BufferedImage {
        val rgb = toRgb(source)
        val w = rgb.width
        val h = rgb.height
        val (topColor, horizonColor) = resolveSkyColors(prompt)
        val skyLayer = BufferedImage(w, h, BufferedImage.TYPE_INT_RGB)
        val g = skyLayer.createGraphics()
        try {
            g.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY)
            g.paint = GradientPaint(0f, 0f, topColor, 0f, h * 0.65f, horizonColor)
            g.fillRect(0, 0, w, h)
        } finally {
            g.dispose()
        }

        val srcPixels = rgb.getRGB(0, 0, w, h, null, 0, w)
        val skyPixels = skyLayer.getRGB(0, 0, w, h, null, 0, w)
        val out = IntArray(srcPixels.size)
        val strength = intensity.coerceIn(0.2f, 1f)

        for (y in 0 until h) {
            val yNorm = y.toFloat() / h.toFloat()
            val heightWeight = if (yNorm < 0.55f) 1f else (1f - ((yNorm - 0.55f) / 0.2f)).coerceIn(0f, 1f)
            for (x in 0 until w) {
                val idx = y * w + x
                val c = srcPixels[idx]
                val s = skyPixels[idx]
                val r = ((c ushr 16) and 0xFF).toFloat()
                val gCh = ((c ushr 8) and 0xFF).toFloat()
                val b = (c and 0xFF).toFloat()
                val luma = (0.299f * r + 0.587f * gCh + 0.114f * b) / 255f
                val skyLikeness = ((luma - 0.35f) * 1.4f + (b - r) / 255f * 0.5f).coerceIn(0.25f, 1f)
                val blend = (heightWeight * skyLikeness * strength).coerceIn(0f, 0.92f)
                val sr = ((s ushr 16) and 0xFF).toFloat()
                val sg = ((s ushr 8) and 0xFF).toFloat()
                val sb = (s and 0xFF).toFloat()
                out[idx] = packRgb(
                    r * (1f - blend) + sr * blend,
                    gCh * (1f - blend) + sg * blend,
                    b * (1f - blend) + sb * blend,
                )
            }
        }
        return BufferedImage(w, h, BufferedImage.TYPE_INT_RGB).apply {
            setRGB(0, 0, w, h, out, 0, w)
        }
    }

    fun applyStyleTransfer(
        source: BufferedImage,
        styleNameOrPrompt: String,
        intensity: Float,
    ): BufferedImage {
        val rgb = toRgb(source)
        val w = rgb.width
        val h = rgb.height
        val src = rgb.getRGB(0, 0, w, h, null, 0, w)
        val out = IntArray(src.size)
        val lower = styleNameOrPrompt.lowercase(Locale.US)
        val strength = intensity.coerceIn(0.15f, 1f)

        for (y in 0 until h) {
            for (x in 0 until w) {
                val idx = y * w + x
                val c = src[idx]
                val or = ((c ushr 16) and 0xFF).toFloat()
                val og = ((c ushr 8) and 0xFF).toFloat()
                val ob = (c and 0xFF).toFloat()

                // Local edge magnitude for sketch / anime outline styles
                val right = if (x + 1 < w) src[idx + 1] else c
                val edge = (abs(((right ushr 16) and 0xFF) - or) +
                    abs(((right ushr 8) and 0xFF) - og) +
                    abs((right and 0xFF) - ob)) / 3f

                var sr = or
                var sg = og
                var sb = ob
                when {
                    lower.contains("cyber") || lower.contains("neon") -> {
                        sr = (or * 1.15f + 22f).coerceAtMost(255f)
                        sg = og * 0.72f
                        sb = (ob * 1.32f + 42f).coerceAtMost(255f)
                    }
                    lower.contains("noir") || lower.contains("sketch") -> {
                        val luma = 0.299f * or + 0.587f * og + 0.114f * ob
                        val inked = if (lower.contains("sketch")) (255f - edge * 2.2f).coerceIn(0f, 255f) else (luma - 128f) * 1.35f + 128f
                        sr = inked; sg = inked; sb = inked
                    }
                    lower.contains("anime") || lower.contains("oil") || lower.contains("paint") -> {
                        val levels = 6f
                        sr = (or / 255f * levels).roundToInt() * (255f / levels)
                        sg = (og / 255f * levels).roundToInt() * (255f / levels)
                        sb = (ob / 255f * levels).roundToInt() * (255f / levels)
                        if (edge > 28f && lower.contains("anime")) {
                            sr *= 0.45f; sg *= 0.45f; sb *= 0.45f
                        }
                    }
                    lower.contains("water") -> {
                        sr = or * 0.88f + 26f
                        sg = og * 0.92f + 24f
                        sb = ob * 0.95f + 28f
                    }
                    else -> {
                        // Vintage Golden Painting default style
                        sr = (or * 1.14f + 16f).coerceAtMost(255f)
                        sg = (og * 1.03f + 8f).coerceAtMost(255f)
                        sb = ob * 0.84f
                    }
                }
                out[idx] = packRgb(
                    or * (1f - strength) + sr * strength,
                    og * (1f - strength) + sg * strength,
                    ob * (1f - strength) + sb * strength,
                )
            }
        }
        return BufferedImage(w, h, BufferedImage.TYPE_INT_RGB).apply {
            setRGB(0, 0, w, h, out, 0, w)
        }
    }

    fun applyPromptEdit(
        source: BufferedImage,
        prompt: String,
        intensity: Float,
    ): BufferedImage {
        val lower = prompt.lowercase(Locale.US)
        val rgb = toRgb(source)
        val w = rgb.width
        val h = rgb.height
        val src = rgb.getRGB(0, 0, w, h, null, 0, w)
        val out = IntArray(src.size)
        val strength = intensity.coerceIn(0.15f, 1f)

        val warmDelta = if (lower.contains("warm") || lower.contains("sunset") || lower.contains("gold")) 32f * strength else 0f
        val coolDelta = if (lower.contains("cool") || lower.contains("blue") || lower.contains("winter")) 32f * strength else 0f
        val brightDelta = when {
            lower.contains("bright") || lower.contains("light") -> 36f * strength
            lower.contains("dark") || lower.contains("moody") || lower.contains("night") -> -34f * strength
            else -> 8f * strength
        }
        val contrastMul = if (lower.contains("cinematic") || lower.contains("dramatic") || lower.contains("pop")) {
            1f + 0.35f * strength
        } else {
            1f + 0.12f * strength
        }
        val mono = lower.contains("black and white") || lower.contains("monochrome") || lower.contains("b&w")

        for (i in src.indices) {
            val c = src[i]
            var r = ((c ushr 16) and 0xFF).toFloat()
            var g = ((c ushr 8) and 0xFF).toFloat()
            var b = (c and 0xFF).toFloat()

            r = (r - 128f) * contrastMul + 128f + brightDelta + warmDelta - coolDelta * 0.5f
            g = (g - 128f) * contrastMul + 128f + brightDelta
            b = (b - 128f) * contrastMul + 128f + brightDelta + coolDelta - warmDelta * 0.6f

            if (mono) {
                val luma = 0.299f * r + 0.587f * g + 0.114f * b
                r = luma; g = luma; b = luma
            }
            out[i] = packRgb(r, g, b)
        }
        return BufferedImage(w, h, BufferedImage.TYPE_INT_RGB).apply {
            setRGB(0, 0, w, h, out, 0, w)
        }
    }

    private fun runPythonBridgeIfPresent(
        settings: GenerativeRuntimeSettings,
        input: AiWorkInput,
    ): AiProcessedOutput? {
        val scriptPath = java.nio.file.Paths.get(settings.localBridgeScriptPath)
        if (!java.nio.file.Files.isRegularFile(scriptPath)) return null
        return runCatching {
            val tmpIn = java.nio.file.Files.createTempFile("ps_ai_in_", ".png")
            val tmpOut = java.nio.file.Files.createTempFile("ps_ai_out_", ".png")
            try {
                java.nio.file.Files.write(tmpIn, input.imageBytes)
                val proc = ProcessBuilder(
                    settings.pythonCommand,
                    scriptPath.toString(),
                    "--op", input.operation.name,
                    "--input", tmpIn.toString(),
                    "--output", tmpOut.toString(),
                    "--prompt", input.prompt.orEmpty(),
                ).redirectErrorStream(true).start()
                if (!proc.waitFor(60, java.util.concurrent.TimeUnit.SECONDS)) {
                    proc.destroyForcibly()
                    return@runCatching null
                }
                if (proc.exitValue() != 0 || !java.nio.file.Files.isRegularFile(tmpOut) || java.nio.file.Files.size(tmpOut) == 0L) {
                    return@runCatching null
                }
                AiProcessedOutput(
                    bytes = java.nio.file.Files.readAllBytes(tmpOut),
                    mimeType = "image/png",
                    statusMessage = "${input.operation.displayName} (Diffusers)",
                )
            } finally {
                runCatching { java.nio.file.Files.deleteIfExists(tmpIn) }
                runCatching { java.nio.file.Files.deleteIfExists(tmpOut) }
            }
        }.getOrNull()
    }

    private fun computeSoftMaskWeights(maskImage: BufferedImage, targetW: Int, targetH: Int): FloatArray {
        val scaled = if (maskImage.width == targetW && maskImage.height == targetH) {
            maskImage
        } else {
            BufferedImage(targetW, targetH, BufferedImage.TYPE_INT_RGB).apply {
                val g = createGraphics()
                g.drawImage(maskImage, 0, 0, targetW, targetH, null)
                g.dispose()
            }
        }
        val raw = scaled.getRGB(0, 0, targetW, targetH, null, 0, targetW)
        return FloatArray(raw.size) { idx ->
            val c = raw[idx]
            val luma = (((c ushr 16) and 0xFF) + ((c ushr 8) and 0xFF) + (c and 0xFF)) / 765f
            luma.coerceIn(0f, 1f)
        }
    }

    private fun resolvePromptColorPalette(prompt: String): Pair<Color, Color> {
        val lower = prompt.lowercase(Locale.US)
        return when {
            lower.contains("sun") || lower.contains("gold") || lower.contains("yellow") ->
                Color(248, 194, 72) to Color(255, 232, 140)
            lower.contains("flower") || lower.contains("pink") || lower.contains("rose") ->
                Color(232, 92, 140) to Color(255, 190, 212)
            lower.contains("tree") || lower.contains("grass") || lower.contains("green") || lower.contains("leaf") ->
                Color(64, 152, 78) to Color(138, 206, 128)
            lower.contains("sky") || lower.contains("blue") || lower.contains("water") || lower.contains("ocean") ->
                Color(68, 152, 232) to Color(172, 218, 252)
            lower.contains("snow") || lower.contains("cloud") || lower.contains("white") ->
                Color(236, 242, 248) to Color(255, 255, 255)
            lower.contains("neon") || lower.contains("purple") ->
                Color(168, 68, 244) to Color(68, 224, 244)
            else -> Color(224, 162, 108) to Color(246, 212, 168)
        }
    }

    private fun resolveSkyColors(prompt: String): Pair<Color, Color> {
        val lower = prompt.lowercase(Locale.US)
        return when {
            lower.contains("sunset") || lower.contains("golden") || lower.contains("dusk") ->
                Color(72, 62, 138) to Color(248, 158, 92)
            lower.contains("night") || lower.contains("star") ->
                Color(12, 20, 48) to Color(42, 62, 118)
            lower.contains("aurora") ->
                Color(16, 48, 72) to Color(72, 214, 162)
            lower.contains("storm") || lower.contains("dramatic") ->
                Color(48, 56, 72) to Color(132, 144, 162)
            else -> Color(46, 122, 218) to Color(174, 218, 250)
        }
    }

    private fun reflectIndex(coord: Int, size: Int): Int {
        if (size <= 1) return 0
        var c = coord
        while (c < 0 || c >= size) {
            c = if (c < 0) -c - 1 else 2 * size - c - 1
        }
        return c.coerceIn(0, size - 1)
    }

    private fun toRgb(source: BufferedImage): BufferedImage {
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
}
