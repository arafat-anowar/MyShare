package com.photosync.android.media

import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import com.photosync.android.network.UploadClient
import com.photosync.android.security.PairedPcCredentials
import com.photosync.shared.protocol.RemoteMediaItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.IOException

/**
 * Downloads verified media backups from the paired PC and saves them back into Android MediaStore.
 */
class MediaRestoreManager(
    private val context: Context,
    private val uploadClient: UploadClient,
) {
    suspend fun restoreFromPc(
        creds: PairedPcCredentials,
        item: RemoteMediaItem,
    ): Result<Uri> = withContext(Dispatchers.IO) {
        runCatching {
            val bytes = uploadClient.downloadRemoteFile(
                creds = creds,
                mediaId = item.id,
                expectedSha256 = item.sha256,
            )
            writeToMediaStore(item, bytes)
        }
    }

    private fun writeToMediaStore(item: RemoteMediaItem, bytes: ByteArray): Uri {
        val resolver = context.contentResolver
        val isVideo = item.mimeType.startsWith("video/", ignoreCase = true)
        val collection = if (isVideo) {
            MediaStore.Video.Media.EXTERNAL_CONTENT_URI
        } else {
            MediaStore.Images.Media.EXTERNAL_CONTENT_URI
        }

        val values = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, item.fileName)
            put(MediaStore.MediaColumns.MIME_TYPE, item.mimeType)
            item.takenAtMillis?.takeIf { it > 0L }?.let {
                put(MediaStore.MediaColumns.DATE_TAKEN, it)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val baseDir = if (isVideo) Environment.DIRECTORY_MOVIES else Environment.DIRECTORY_PICTURES
                put(MediaStore.MediaColumns.RELATIVE_PATH, "$baseDir/PhotoSync")
                put(MediaStore.MediaColumns.IS_PENDING, 1)
            }
        }

        val insertedUri = resolver.insert(collection, values)
            ?: throw IOException("Failed to create MediaStore entry for ${item.fileName}")

        return try {
            resolver.openOutputStream(insertedUri)?.use { output ->
                output.write(bytes)
                output.flush()
            } ?: throw IOException("Failed to open output stream for $insertedUri")

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val readyValues = ContentValues().apply {
                    put(MediaStore.MediaColumns.IS_PENDING, 0)
                }
                resolver.update(insertedUri, readyValues, null, null)
            }
            insertedUri
        } catch (t: Throwable) {
            runCatching { resolver.delete(insertedUri, null, null) }
            throw t
        }
    }
}
