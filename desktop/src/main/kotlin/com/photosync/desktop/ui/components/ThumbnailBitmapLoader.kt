package com.photosync.desktop.ui.components

import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.toComposeImageBitmap
import com.photosync.desktop.storage.ThumbnailGenerator
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.nio.file.Files
import java.nio.file.Paths
import java.util.Collections
import javax.imageio.ImageIO

/**
 * In-memory LRU cache + IO loader for Compose thumbnail bitmaps.
 */
class ThumbnailBitmapLoader(
    private val thumbnailGenerator: ThumbnailGenerator,
    private val maxCachedEntries: Int = 240,
) {
    private val cache: MutableMap<String, ImageBitmap> = Collections.synchronizedMap(
        object : LinkedHashMap<String, ImageBitmap>(maxCachedEntries, 0.75f, true) {
            override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, ImageBitmap>?): Boolean =
                size > maxCachedEntries
        },
    )

    suspend fun loadThumbnail(
        mediaId: String,
        storedFilePath: String,
        mimeType: String,
    ): ImageBitmap? {
        cache[mediaId]?.let { return it }
        return withContext(Dispatchers.IO) {
            cache[mediaId]?.let { return@withContext it }
            val thumbPath = thumbnailGenerator.getOrCreateThumbnail(
                mediaId = mediaId,
                sourcePath = Paths.get(storedFilePath),
                mimeType = mimeType,
            ) ?: return@withContext null

            val bitmap = runCatching {
                Files.newInputStream(thumbPath).use { input ->
                    ImageIO.read(input)?.toComposeImageBitmap()
                }
            }.getOrNull() ?: return@withContext null

            cache[mediaId] = bitmap
            bitmap
        }
    }
}
