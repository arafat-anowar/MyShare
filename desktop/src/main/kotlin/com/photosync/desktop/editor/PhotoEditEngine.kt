package com.photosync.desktop.editor

import com.photosync.desktop.data.LibraryMediaItem
import com.photosync.desktop.data.MediaRepository
import com.photosync.desktop.model.MediaItemRecord
import com.photosync.desktop.storage.BackupPathOrganizer
import com.photosync.desktop.storage.FileHashing
import com.photosync.desktop.storage.MediaMetadataPreserver
import com.photosync.desktop.storage.ThumbnailGenerator
import java.awt.BasicStroke
import java.awt.Color
import java.awt.Font
import java.awt.Graphics2D
import java.awt.RenderingHints
import java.awt.geom.AffineTransform
import java.awt.geom.GeneralPath
import java.awt.geom.Path2D
import java.awt.image.BufferedImage
import java.nio.file.FileAlreadyExistsException
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.Paths
import java.nio.file.StandardCopyOption
import java.time.ZoneId
import java.util.UUID
import javax.imageio.ImageIO
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Non-destructive image transform and save-as-copy renderer.
 * Never mutates the original file on disk.
 */
object PhotoEditEngine {

    fun loadSourceImage(sourcePath: Path): BufferedImage? {
        if (!Files.isRegularFile(sourcePath)) return null
        return runCatching {
            Files.newInputStream(sourcePath).use { ImageIO.read(it) }
        }.getOrNull()
    }

    fun applyRecipe(
        source: BufferedImage,
        recipe: PhotoEditRecipe,
    ): BufferedImage {
        val oriented = applyOrientation(source, recipe.transform)
        val cropped = applyCrop(oriented, recipe.transform.cropRect)
        val graded = applyColorGrade(cropped, recipe.adjustments, recipe.filterPreset)
        return applyMarkupOverlays(graded, recipe)
    }

    fun applyMarkupOverlays(
        source: BufferedImage,
        recipe: PhotoEditRecipe,
    ): BufferedImage {
        if (recipe.strokes.isEmpty() && recipe.textOverlays.isEmpty() && recipe.stickerOverlays.isEmpty()) {
            return source
        }
        val rgb = ensureRgb(source)
        val w = rgb.width
        val h = rgb.height
        val out = BufferedImage(w, h, BufferedImage.TYPE_INT_RGB)
        val g = out.createGraphics()
        try {
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON)
            g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON)
            g.drawImage(rgb, 0, 0, null)

            val minDim = min(w, h).toFloat().coerceAtLeast(1f)

            // 1. Freehand strokes
            for (strokeLayer in recipe.strokes) {
                if (strokeLayer.points.isEmpty()) continue
                g.color = Color(strokeLayer.colorArgb, true)
                val strokePx = (strokeLayer.widthFraction * minDim).coerceAtLeast(2f)
                g.stroke = BasicStroke(strokePx, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND)
                if (strokeLayer.points.size == 1) {
                    val p = strokeLayer.points.first()
                    val r = (strokePx / 2f).roundToInt().coerceAtLeast(1)
                    g.fillOval((p.x * w).roundToInt() - r, (p.y * h).roundToInt() - r, r * 2, r * 2)
                } else {
                    val path = Path2D.Float()
                    val first = strokeLayer.points.first()
                    path.moveTo(first.x * w, first.y * h)
                    for (idx in 1 until strokeLayer.points.size) {
                        val pt = strokeLayer.points[idx]
                        path.lineTo(pt.x * w, pt.y * h)
                    }
                    g.draw(path)
                }
            }

            // 2. Vector stickers
            for (sticker in recipe.stickerOverlays) {
                val cx = sticker.x * w
                val cy = sticker.y * h
                val radius = (sticker.sizeFraction * minDim * 0.5f).coerceAtLeast(8f)
                drawVectorSticker(g, sticker.kind, cx, cy, radius, Color(sticker.colorArgb, true))
            }

            // 3. Text overlays
            for (overlay in recipe.textOverlays) {
                val text = overlay.text.trim()
                if (text.isEmpty()) continue
                val fontSizePx = (minDim * 0.055f * overlay.fontScale).roundToInt().coerceIn(12, 240)
                g.font = Font(Font.SANS_SERIF, Font.BOLD, fontSizePx)
                val metrics = g.fontMetrics
                val tx = (overlay.x * w - metrics.stringWidth(text) / 2f).roundToInt()
                val ty = (overlay.y * h + metrics.ascent / 2f).roundToInt()
                g.color = Color(0, 0, 0, 175)
                g.drawString(text, tx + 2, ty + 2)
                g.color = Color(overlay.colorArgb, true)
                g.drawString(text, tx, ty)
            }
        } finally {
            g.dispose()
        }
        return out
    }

    private fun drawVectorSticker(
        g: Graphics2D,
        kind: StickerKind,
        cx: Float,
        cy: Float,
        radius: Float,
        color: Color,
    ) {
        g.color = color
        g.stroke = BasicStroke((radius * 0.16f).coerceAtLeast(2f), BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND)
        when (kind) {
            StickerKind.STAR -> {
                val star = GeneralPath()
                val spikes = 5
                val innerRadius = radius * 0.44f
                for (i in 0 until spikes * 2) {
                    val r = if (i % 2 == 0) radius else innerRadius
                    val angle = -PI / 2.0 + i * (PI / spikes)
                    val px = (cx + cos(angle) * r).toFloat()
                    val py = (cy + sin(angle) * r).toFloat()
                    if (i == 0) star.moveTo(px, py) else star.lineTo(px, py)
                }
                star.closePath()
                g.fill(star)
            }
            StickerKind.HEART -> {
                val heart = Path2D.Float()
                heart.moveTo(cx, cy + radius * 0.85f)
                heart.curveTo(cx - radius * 1.2f, cy + radius * 0.15f, cx - radius * 0.9f, cy - radius * 0.85f, cx, cy - radius * 0.3f)
                heart.curveTo(cx + radius * 0.9f, cy - radius * 0.85f, cx + radius * 1.2f, cy + radius * 0.15f, cx, cy + radius * 0.85f)
                heart.closePath()
                g.fill(heart)
            }
            StickerKind.SMILE -> {
                val d = (radius * 2f).roundToInt()
                g.fillOval((cx - radius).roundToInt(), (cy - radius).roundToInt(), d, d)
                g.color = Color(0x20, 0x24, 0x2B)
                val eyeR = (radius * 0.14f).roundToInt().coerceAtLeast(2)
                g.fillOval((cx - radius * 0.35f - eyeR).roundToInt(), (cy - radius * 0.25f - eyeR).roundToInt(), eyeR * 2, eyeR * 2)
                g.fillOval((cx + radius * 0.35f - eyeR).roundToInt(), (cy - radius * 0.25f - eyeR).roundToInt(), eyeR * 2, eyeR * 2)
                g.drawArc(
                    (cx - radius * 0.48f).roundToInt(),
                    (cy - radius * 0.2f).roundToInt(),
                    (radius * 0.96f).roundToInt(),
                    (radius * 0.65f).roundToInt(),
                    200,
                    140,
                )
            }
            StickerKind.CHECK -> {
                val d = (radius * 2f).roundToInt()
                g.fillOval((cx - radius).roundToInt(), (cy - radius).roundToInt(), d, d)
                g.color = Color.WHITE
                val check = Path2D.Float()
                check.moveTo(cx - radius * 0.45f, cy + radius * 0.05f)
                check.lineTo(cx - radius * 0.1f, cy + radius * 0.4f)
                check.lineTo(cx + radius * 0.5f, cy - radius * 0.35f)
                g.draw(check)
            }
            StickerKind.PIN -> {
                val pin = Path2D.Float()
                pin.moveTo(cx, cy + radius)
                pin.curveTo(cx - radius * 0.95f, cy + radius * 0.1f, cx - radius * 0.8f, cy - radius, cx, cy - radius)
                pin.curveTo(cx + radius * 0.8f, cy - radius, cx + radius * 0.95f, cy + radius * 0.1f, cx, cy + radius)
                pin.closePath()
                g.fill(pin)
                g.color = Color.WHITE
                val holeR = (radius * 0.32f).roundToInt().coerceAtLeast(2)
                g.fillOval((cx - holeR).roundToInt(), (cy - radius * 0.32f - holeR).roundToInt(), holeR * 2, holeR * 2)
            }
            StickerKind.SPARKLE -> {
                val sparkle = Path2D.Float()
                val inner = radius * 0.26f
                sparkle.moveTo(cx, cy - radius)
                sparkle.lineTo(cx + inner, cy - inner)
                sparkle.lineTo(cx + radius, cy)
                sparkle.lineTo(cx + inner, cy + inner)
                sparkle.lineTo(cx, cy + radius)
                sparkle.lineTo(cx - inner, cy + inner)
                sparkle.lineTo(cx - radius, cy)
                sparkle.lineTo(cx - inner, cy - inner)
                sparkle.closePath()
                g.fill(sparkle)
            }
        }
    }

    fun applyColorGrade(
        source: BufferedImage,
        adjustments: ColorAdjustments,
        filterPreset: PhotoFilterPreset,
    ): BufferedImage {
        val clamped = adjustments.clamped()
        if (!clamped.hasAdjustments && filterPreset == PhotoFilterPreset.ORIGINAL) {
            return source
        }
        val rgbSource = ensureRgb(source)
        val width = rgbSource.width
        val height = rgbSource.height
        val out = BufferedImage(width, height, BufferedImage.TYPE_INT_RGB)
        val srcPixels = rgbSource.getRGB(0, 0, width, height, null, 0, width)
        val dstPixels = IntArray(srcPixels.size)

        val brightnessOffset = clamped.brightness * 90f
        val contrastFactor = if (clamped.contrast >= 0f) {
            1f + clamped.contrast * 1.4f
        } else {
            1f + clamped.contrast * 0.7f
        }
        val saturationScale = (1f + clamped.saturation).coerceAtLeast(0f)
        val warmthShift = clamped.warmth * 42f

        for (i in srcPixels.indices) {
            val argb = srcPixels[i]
            var r = ((argb ushr 16) and 0xFF).toFloat()
            var g = ((argb ushr 8) and 0xFF).toFloat()
            var b = (argb and 0xFF).toFloat()

            // Preset filter pass first
            when (filterPreset) {
                PhotoFilterPreset.ORIGINAL -> Unit
                PhotoFilterPreset.VIVID -> {
                    val luma = 0.299f * r + 0.587f * g + 0.114f * b
                    r = luma + (r - luma) * 1.38f
                    g = luma + (g - luma) * 1.38f
                    b = luma + (b - luma) * 1.38f
                    r = (r - 128f) * 1.12f + 128f
                    g = (g - 128f) * 1.12f + 128f
                    b = (b - 128f) * 1.12f + 128f
                }
                PhotoFilterPreset.WARM -> {
                    r += 24f
                    g += 6f
                    b -= 18f
                }
                PhotoFilterPreset.COOL -> {
                    r -= 16f
                    g += 4f
                    b += 24f
                }
                PhotoFilterPreset.MONO -> {
                    val luma = 0.299f * r + 0.587f * g + 0.114f * b
                    r = luma; g = luma; b = luma
                }
                PhotoFilterPreset.SEPIA -> {
                    val sr = 0.393f * r + 0.769f * g + 0.189f * b
                    val sg = 0.349f * r + 0.686f * g + 0.168f * b
                    val sb = 0.272f * r + 0.534f * g + 0.131f * b
                    r = sr; g = sg; b = sb
                }
                PhotoFilterPreset.FADE -> {
                    val luma = 0.299f * r + 0.587f * g + 0.114f * b
                    r = luma + (r - luma) * 0.72f
                    g = luma + (g - luma) * 0.72f
                    b = luma + (b - luma) * 0.72f
                    r = r * 0.86f + 28f
                    g = g * 0.86f + 26f
                    b = b * 0.86f + 30f
                }
                PhotoFilterPreset.DRAMATIC -> {
                    val luma = 0.299f * r + 0.587f * g + 0.114f * b
                    r = luma + (r - luma) * 0.85f
                    g = luma + (g - luma) * 0.85f
                    b = luma + (b - luma) * 0.85f
                    r = (r - 128f) * 1.32f + 122f
                    g = (g - 128f) * 1.32f + 122f
                    b = (b - 128f) * 1.32f + 122f
                }
            }

            // Contrast + Brightness
            if (clamped.contrast != 0f || clamped.brightness != 0f) {
                r = (r - 128f) * contrastFactor + 128f + brightnessOffset
                g = (g - 128f) * contrastFactor + 128f + brightnessOffset
                b = (b - 128f) * contrastFactor + 128f + brightnessOffset
            }

            // Saturation
            if (clamped.saturation != 0f && filterPreset != PhotoFilterPreset.MONO) {
                val luma = 0.299f * r + 0.587f * g + 0.114f * b
                r = luma + (r - luma) * saturationScale
                g = luma + (g - luma) * saturationScale
                b = luma + (b - luma) * saturationScale
            }

            // Warmth
            if (clamped.warmth != 0f) {
                r += warmthShift
                b -= warmthShift
            }

            val ir = r.roundToInt().coerceIn(0, 255)
            val ig = g.roundToInt().coerceIn(0, 255)
            val ib = b.roundToInt().coerceIn(0, 255)
            dstPixels[i] = (0xFF shl 24) or (ir shl 16) or (ig shl 8) or ib
        }
        out.setRGB(0, 0, width, height, dstPixels, 0, width)
        return out
    }

    fun renderFilterThumbnail(
        source: BufferedImage,
        preset: PhotoFilterPreset,
        thumbEdgePx: Int = 88,
    ): BufferedImage {
        val tiny = scaleDownIfLarger(source, thumbEdgePx)
        return applyColorGrade(tiny, ColorAdjustments(), preset)
    }

    fun renderPreview(
        source: BufferedImage,
        recipe: PhotoEditRecipe,
        maxEdgePx: Int = 1400,
    ): BufferedImage {
        val downsampled = scaleDownIfLarger(source, maxEdgePx)
        return applyRecipe(downsampled, recipe)
    }

    fun applyOrientation(
        source: BufferedImage,
        transform: PhotoTransformState,
    ): BufferedImage {
        val rotation = transform.normalizedRotation
        if (rotation == 0 && !transform.flipHorizontal && !transform.flipVertical) {
            return ensureRgb(source)
        }
        val swapAxes = rotation == 90 || rotation == 270
        val outW = if (swapAxes) source.height else source.width
        val outH = if (swapAxes) source.width else source.height

        val target = BufferedImage(outW, outH, BufferedImage.TYPE_INT_RGB)
        val g: Graphics2D = target.createGraphics()
        try {
            g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC)
            g.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY)
            g.color = Color.BLACK
            g.fillRect(0, 0, outW, outH)

            val at = AffineTransform()
            at.translate(outW / 2.0, outH / 2.0)
            if (rotation != 0) {
                at.rotate(Math.toRadians(rotation.toDouble()))
            }
            at.scale(
                if (transform.flipHorizontal) -1.0 else 1.0,
                if (transform.flipVertical) -1.0 else 1.0,
            )
            at.translate(-source.width / 2.0, -source.height / 2.0)
            g.drawImage(source, at, null)
        } finally {
            g.dispose()
        }
        return target
    }

    fun applyCrop(
        source: BufferedImage,
        cropRect: CropRect,
    ): BufferedImage {
        val norm = cropRect.normalized()
        if (norm.isFullImage) return source
        val x = (norm.left * source.width).roundToInt().coerceIn(0, source.width - 1)
        val y = (norm.top * source.height).roundToInt().coerceIn(0, source.height - 1)
        val maxW = source.width - x
        val maxH = source.height - y
        val w = (norm.width * source.width).roundToInt().coerceIn(1, maxW)
        val h = (norm.height * source.height).roundToInt().coerceIn(1, maxH)

        val cropped = BufferedImage(w, h, BufferedImage.TYPE_INT_RGB)
        val g = cropped.createGraphics()
        try {
            g.drawImage(source, 0, 0, w, h, x, y, x + w, y + h, null)
        } finally {
            g.dispose()
        }
        return cropped
    }

    suspend fun saveEditedCopy(
        sourceItem: LibraryMediaItem,
        recipe: PhotoEditRecipe,
        backupRoot: Path,
        mediaRepository: MediaRepository? = null,
        thumbnailGenerator: ThumbnailGenerator? = null,
        zoneId: ZoneId = ZoneId.systemDefault(),
    ): LibraryMediaItem {
        val sourcePath = Paths.get(sourceItem.record.storedFilePath)
        val sourceImage = loadSourceImage(sourcePath)
            ?: error("Unable to read source photo: $sourcePath")
        val rendered = applyRecipe(sourceImage, recipe)

        val timestamp = sourceItem.effectiveTimestampMillis
        val (year, month) = BackupPathOrganizer.yearMonthSegments(timestamp, zoneId)
        val targetDir = backupRoot.toAbsolutePath().normalize().resolve(year).resolve(month)
        Files.createDirectories(targetDir)

        val isPng = sourceItem.record.mimeType.equals("image/png", ignoreCase = true) ||
            sourceItem.record.fileName.endsWith(".png", ignoreCase = true)
        val formatName = if (isPng) "png" else "jpg"
        val outMime = if (isPng) "image/png" else "image/jpeg"
        val (baseName, _) = BackupPathOrganizer.splitNameAndExtension(
            BackupPathOrganizer.sanitizeFileName(sourceItem.record.fileName),
        )
        val cleanBase = baseName.removeSuffix("_edited")
        val desiredFileName = "${cleanBase}_edited.$formatName"

        val tempOut = Files.createTempFile(targetDir, ".edit_", ".$formatName.tmp")
        val targetFile = try {
            Files.newOutputStream(tempOut).use { out ->
                check(ImageIO.write(rendered, formatName, out)) { "No $formatName image writer available" }
            }
            moveConflictFree(tempOut, targetDir, desiredFileName)
        } catch (t: Throwable) {
            runCatching { Files.deleteIfExists(tempOut) }
            throw t
        }

        return registerSavedCopy(
            sourceItem = sourceItem,
            targetFile = targetFile,
            outMime = outMime,
            timestamp = timestamp,
            year = year,
            month = month,
            mediaRepository = mediaRepository,
            thumbnailGenerator = thumbnailGenerator,
        )
    }

    suspend fun saveEncodedBytesAsCopy(
        sourceItem: LibraryMediaItem,
        encodedBytes: ByteArray,
        mimeType: String,
        suffixTag: String,
        backupRoot: Path,
        mediaRepository: MediaRepository? = null,
        thumbnailGenerator: ThumbnailGenerator? = null,
        zoneId: ZoneId = ZoneId.systemDefault(),
    ): LibraryMediaItem {
        val timestamp = sourceItem.effectiveTimestampMillis
        val (year, month) = BackupPathOrganizer.yearMonthSegments(timestamp, zoneId)
        val targetDir = backupRoot.toAbsolutePath().normalize().resolve(year).resolve(month)
        Files.createDirectories(targetDir)

        val isPng = mimeType.contains("png", ignoreCase = true)
        val ext = if (isPng) "png" else "jpg"
        val (baseName, _) = BackupPathOrganizer.splitNameAndExtension(
            BackupPathOrganizer.sanitizeFileName(sourceItem.record.fileName),
        )
        val cleanBase = baseName.removeSuffix("_edited").removeSuffix("_ai")
        val cleanTag = BackupPathOrganizer.sanitizeFileName(suffixTag.lowercase().replace(' ', '_'))
        val desiredFileName = "${cleanBase}_${cleanTag}.$ext"

        val tempOut = Files.createTempFile(targetDir, ".ai_", ".$ext.tmp")
        val targetFile = try {
            Files.write(tempOut, encodedBytes)
            moveConflictFree(tempOut, targetDir, desiredFileName)
        } catch (t: Throwable) {
            runCatching { Files.deleteIfExists(tempOut) }
            throw t
        }

        return registerSavedCopy(
            sourceItem = sourceItem,
            targetFile = targetFile,
            outMime = if (isPng) "image/png" else "image/jpeg",
            timestamp = timestamp,
            year = year,
            month = month,
            mediaRepository = mediaRepository,
            thumbnailGenerator = thumbnailGenerator,
        )
    }

    private suspend fun registerSavedCopy(
        sourceItem: LibraryMediaItem,
        targetFile: Path,
        outMime: String,
        timestamp: Long,
        year: String,
        month: String,
        mediaRepository: MediaRepository?,
        thumbnailGenerator: ThumbnailGenerator?,
    ): LibraryMediaItem {
        MediaMetadataPreserver.applyFileTimestamps(targetFile, timestamp)
        val sizeBytes = Files.size(targetFile)
        val sha256 = FileHashing.sha256(targetFile)
        val mediaId = UUID.randomUUID().toString()
        val now = System.currentTimeMillis()
        val relativePath = "$year/$month/${targetFile.fileName}"

        val newRecord = MediaItemRecord(
            id = mediaId,
            fileName = targetFile.fileName.toString(),
            relativePath = relativePath,
            mimeType = outMime,
            sizeBytes = sizeBytes,
            sha256 = sha256,
            takenAtMillis = sourceItem.record.takenAtMillis ?: timestamp,
            modifiedAtMillis = now,
            deviceId = sourceItem.record.deviceId,
            storedFilePath = targetFile.toAbsolutePath().toString(),
            createdAtMillis = now,
        )
        mediaRepository?.saveMedia(
            record = newRecord,
            albumName = sourceItem.albumName,
            latitude = sourceItem.latitude,
            longitude = sourceItem.longitude,
        )
        thumbnailGenerator?.getOrCreateThumbnail(
            mediaId = mediaId,
            sourcePath = targetFile,
            mimeType = outMime,
        )
        return LibraryMediaItem(
            record = newRecord,
            albumName = sourceItem.albumName,
            isFavorite = false,
            isPrivate = sourceItem.isPrivate,
            latitude = sourceItem.latitude,
            longitude = sourceItem.longitude,
        )
    }

    private fun moveConflictFree(tempFile: Path, dir: Path, desiredName: String): Path {
        val (base, ext) = BackupPathOrganizer.splitNameAndExtension(desiredName)
        var attempt = 0
        while (true) {
            val candidateName = if (attempt == 0) desiredName else "$base ($attempt)$ext"
            val candidate = dir.resolve(candidateName).normalize()
            if (!Files.exists(candidate)) {
                try {
                    return Files.move(tempFile, candidate, StandardCopyOption.ATOMIC_MOVE)
                } catch (_: FileAlreadyExistsException) {
                    // Retry next suffix
                } catch (_: UnsupportedOperationException) {
                    return Files.move(tempFile, candidate)
                }
            }
            attempt++
        }
    }

    private fun scaleDownIfLarger(source: BufferedImage, maxEdgePx: Int): BufferedImage {
        val longest = max(source.width, source.height)
        if (longest <= maxEdgePx) return ensureRgb(source)
        val scale = maxEdgePx.toDouble() / longest.toDouble()
        val w = (source.width * scale).roundToInt().coerceAtLeast(1)
        val h = (source.height * scale).roundToInt().coerceAtLeast(1)
        val scaled = BufferedImage(w, h, BufferedImage.TYPE_INT_RGB)
        val g = scaled.createGraphics()
        try {
            g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR)
            g.drawImage(source, 0, 0, w, h, null)
        } finally {
            g.dispose()
        }
        return scaled
    }

    private fun ensureRgb(source: BufferedImage): BufferedImage {
        if (source.type == BufferedImage.TYPE_INT_RGB) return source
        val copy = BufferedImage(source.width, source.height, BufferedImage.TYPE_INT_RGB)
        val g = copy.createGraphics()
        try {
            g.color = Color.BLACK
            g.fillRect(0, 0, source.width, source.height)
            g.drawImage(source, 0, 0, null)
        } finally {
            g.dispose()
        }
        return copy
    }
}
