package com.photosync.android.media

import android.content.ClipData
import android.content.Context
import android.content.Intent
import androidx.core.net.toUri
import com.photosync.android.data.SyncMediaEntity

/**
 * Builds single-item and multi-item Android share intents with accurate MIME resolution.
 */
object MediaShareHelper {
    fun resolveShareMimeType(items: List<SyncMediaEntity>): String {
        if (items.isEmpty()) return "*/*"
        if (items.size == 1) {
            val single = items.first()
            return single.mimeType.ifBlank { if (single.isVideo) "video/*" else "image/*" }
        }
        val hasVideo = items.any { it.isVideo }
        val hasPhoto = items.any { !it.isVideo }
        return when {
            hasPhoto && !hasVideo -> "image/*"
            hasVideo && !hasPhoto -> "video/*"
            else -> "*/*"
        }
    }

    fun buildShareIntent(items: List<SyncMediaEntity>): Intent? {
        if (items.isEmpty()) return null
        val uris = ArrayList(items.map { it.contentUri.toUri() })
        val mime = resolveShareMimeType(items)

        return if (uris.size == 1) {
            val uri = uris.first()
            Intent(Intent.ACTION_SEND).apply {
                type = mime
                putExtra(Intent.EXTRA_STREAM, uri)
                clipData = ClipData.newRawUri(items.first().displayName, uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
        } else {
            Intent(Intent.ACTION_SEND_MULTIPLE).apply {
                type = mime
                putParcelableArrayListExtra(Intent.EXTRA_STREAM, uris)
                clipData = ClipData.newRawUri(items.first().displayName, uris.first()).apply {
                    for (index in 1 until uris.size) {
                        addItem(ClipData.Item(uris[index]))
                    }
                }
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
        }
    }

    fun shareMediaItems(context: Context, items: List<SyncMediaEntity>) {
        val intent = buildShareIntent(items) ?: return
        val title = if (items.size == 1) {
            "Share ${items.first().displayName}"
        } else {
            "Share ${items.size} items"
        }
        context.startActivity(Intent.createChooser(intent, title))
    }
}
