package com.photosync.android.media

import android.content.Context
import android.content.IntentSender
import android.os.Build
import android.provider.MediaStore
import androidx.core.net.toUri

sealed class PermanentDeleteDispatch {
    data object DeletedDirectly : PermanentDeleteDispatch()
    data class NeedsUserConfirmation(val intentSender: IntentSender) : PermanentDeleteDispatch()
}

/**
 * Safely deletes local phone copies from MediaStore without ever affecting PC backups.
 */
object LocalMediaDeleter {
    fun prepareDelete(context: Context, contentUris: List<String>): PermanentDeleteDispatch {
        val parsed = contentUris.mapNotNull { raw ->
            runCatching { raw.toUri() }.getOrNull()
        }
        if (parsed.isEmpty()) return PermanentDeleteDispatch.DeletedDirectly

        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val pendingIntent = MediaStore.createDeleteRequest(context.contentResolver, parsed)
            PermanentDeleteDispatch.NeedsUserConfirmation(pendingIntent.intentSender)
        } else {
            parsed.forEach { uri ->
                runCatching { context.contentResolver.delete(uri, null, null) }
            }
            PermanentDeleteDispatch.DeletedDirectly
        }
    }
}
