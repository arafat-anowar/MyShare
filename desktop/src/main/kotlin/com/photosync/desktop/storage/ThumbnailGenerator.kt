package com.photosync.desktop.storage

import com.photosync.desktop.ui.theme.AppDataPaths
import java.awt.Color
import java.awt.RenderingHints
import java.awt.image.BufferedImage
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.Paths
import javax.imageio.ImageIO
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * Generates and caches JPEG thumbnails for backed-up photos in the app data folder.
 */
class ThumbnailGenerator(
    private val cacheDir: Path = AppDataPaths.appDataDir().resolve("thumbnails"),
    private val maxEdgePx: Int = DEFAULT_MAX_EDGE_PX,
) {
    fun thumbnailPathFor(mediaId: String): Path {
        val safeId = BackupPathOrganizer.sanitizeFileName(mediaId)
        return cacheDir.resolve("$safeId.jpg")
    }

    fun getOrCreateThumbnail(
        mediaId: String,
        sourcePath: Path,
        mimeType: String,
    ): Path? {
        val cached = thumbnailPathFor(mediaId)
        if (Files.isRegularFile(cached) && Files.size(cached) > 0L) {
            return cached
        }
        if (!mimeType.startsWith("image/", ignoreCase = true) || !Files.isRegularFile(sourcePath)) {
            return null
        }

        return runCatching {
            val source = Files.newInputStream(sourcePath).use { ImageIO.read(it) } ?: return@runCatching null
            val scaled = scaleToFitRgb(source, maxEdgePx)
            Files.createDirectories(cacheDir)
            val tmp = cacheDir.resolve("${cached.fileName}.tmp")
            Files.newOutputStream(tmp).use { out ->
                check(ImageIO.write(scaled, "jpg", out)) { "No JPEG writer available" }
            }
            Files.move(tmp, cached, java.nio.file.StandardCopyOption.REPLACE_EXISTING)
            cached
        }.getOrNull()
    }

    fun readThumbnailBytes(
        mediaId: String,
        sourcePath: Path,
        mimeType: String,
    ): ByteArray? {
        val thumbPath = getOrCreateThumbnail(mediaId, sourcePath, mimeType) ?: return null
        return runCatching { Files.readAllBytes(thumbPath) }.getOrNull()
    }

    fun getOrCreateForMedia(mediaId: String, storedFilePath: String, mimeType: String): Path? =
        getOrCreateThumbnail(mediaId, Paths.get(storedFilePath), mimeType)

    companion object {
        const val DEFAULT_MAX_EDGE_PX = 480

        fun scaleToFitRgb(source: BufferedImage, maxEdgePx: Int): BufferedImage {
            val srcW = source.width.coerceAtLeast(1)
            val srcH = source.height.coerceAtLeast(1)
            val longest = max(srcW, srcH)
            val scale = if (longest > maxEdgePx) maxEdgePx.toDouble() / longest.toDouble() else 1.0
            val targetW = (srcW * scale).roundToInt().coerceAtLeast(1)
            val targetH = (srcH * scale).roundToInt().coerceAtLeast(1)

            // JPEG requires 3-channel RGB without alpha
            val out = BufferedImage(targetW, targetH, BufferedImage.TYPE_INT_RGB)
            val graphics = out.createGraphics()
            try {
                graphics.color = Color.BLACK
                graphics.fillRect(0, 0, targetW, targetH)
                graphics.setRenderingHint(
                    RenderingHints.KEY_INTERPOLATION,
                    RenderingHints.VALUE_INTERPOLATION_BICUBIC,
                )
                graphics.setRenderingHint(
                    RenderingHints.KEY_RENDERING,
                    RenderingHints.VALUE_RENDER_QUALITY,
                )
                graphics.drawImage(source, 0, 0, targetW, targetH, null)
            } finally {
                graphics.dispose()
            }
            return out
        }
    }
}
