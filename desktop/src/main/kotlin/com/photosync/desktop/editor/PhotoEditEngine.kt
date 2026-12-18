package com.photosync.desktop.editor

import com.photosync.desktop.data.LibraryMediaItem
import com.photosync.desktop.data.MediaRepository
import com.photosync.desktop.model.MediaItemRecord
import com.photosync.desktop.storage.BackupPathOrganizer
import com.photosync.desktop.storage.FileHashing
import com.photosync.desktop.storage.MediaMetadataPreserver
import com.photosync.desktop.storage.ThumbnailGenerator
import java.awt.Color
import java.awt.Graphics2D
import java.awt.RenderingHints
import java.awt.geom.AffineTransform
import java.awt.image.BufferedImage
import java.nio.file.FileAlreadyExistsException
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.Paths
import java.nio.file.StandardCopyOption
import java.time.ZoneId
import java.util.UUID
import javax.imageio.ImageIO
import kotlin.math.max
import kotlin.math.roundToInt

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
        return applyCrop(oriented, recipe.transform.cropRect)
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
