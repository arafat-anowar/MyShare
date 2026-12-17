package com.photosync.android.media

import android.Manifest
import android.content.ContentResolver
import android.content.ContentUris
import android.content.Context
import android.content.pm.PackageManager
import android.database.Cursor
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import androidx.core.content.ContextCompat
import java.io.InputStream

/**
 * Reads local media items from Android's MediaStore and opens original-quality streams
 * preserving EXIF and location metadata when permitted.
 */
open class MediaStoreScanner(
    private val context: Context,
) {
    private val contentResolver: ContentResolver
        get() = context.contentResolver

    open fun queryPhotos(sinceModifiedSeconds: Long? = null): List<LocalMediaItem> {
        val projection = buildList {
            add(MediaStore.Images.Media._ID)
            add(MediaStore.Images.Media.DISPLAY_NAME)
            add(MediaStore.Images.Media.BUCKET_DISPLAY_NAME)
            add(MediaStore.Images.Media.MIME_TYPE)
            add(MediaStore.Images.Media.SIZE)
            add(MediaStore.Images.Media.DATE_TAKEN)
            add(MediaStore.Images.Media.DATE_MODIFIED)
            add(MediaStore.Images.Media.WIDTH)
            add(MediaStore.Images.Media.HEIGHT)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                add(MediaStore.Images.Media.RELATIVE_PATH)
            }
        }.toTypedArray()

        val (selection, selectionArgs) = buildSelection(sinceModifiedSeconds)
        val sortOrder = "${MediaStore.Images.Media.DATE_MODIFIED} DESC"
        val results = mutableListOf<LocalMediaItem>()

        contentResolver.query(
            MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
            projection,
            selection,
            selectionArgs,
            sortOrder,
        )?.use { cursor ->
            while (cursor.moveToNext()) {
                readPhotoRow(cursor)?.let(results::add)
            }
        }
        return results
    }

    open fun openOriginalInputStream(contentUri: String): InputStream? {
        val uri = Uri.parse(contentUri)
        val targetUri = if (
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q &&
            hasMediaLocationPermission()
        ) {
            runCatching { MediaStore.setRequireOriginal(uri) }.getOrDefault(uri)
        } else {
            uri
        }
        return runCatching { contentResolver.openInputStream(targetUri) }
            .recoverCatching { contentResolver.openInputStream(uri) }
            .getOrNull()
    }

    private fun hasMediaLocationPermission(): Boolean =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.ACCESS_MEDIA_LOCATION,
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }

    protected fun buildSelection(sinceModifiedSeconds: Long?): Pair<String?, Array<String>?> {
        val clauses = mutableListOf<String>()
        val args = mutableListOf<String>()

        clauses += "${MediaStore.MediaColumns.SIZE} > 0"
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            clauses += "${MediaStore.MediaColumns.IS_PENDING} = 0"
        }
        if (sinceModifiedSeconds != null && sinceModifiedSeconds > 0L) {
            clauses += "${MediaStore.MediaColumns.DATE_MODIFIED} >= ?"
            args += sinceModifiedSeconds.toString()
        }

        return clauses.joinToString(" AND ") to args.toTypedArray().takeIf { it.isNotEmpty() }
    }

    private fun readPhotoRow(cursor: Cursor): LocalMediaItem? {
        val id = cursor.getLong(cursor.getColumnIndexOrThrow(MediaStore.Images.Media._ID))
        val name = cursor.getStringOrNull(MediaStore.Images.Media.DISPLAY_NAME) ?: "photo_$id.jpg"
        val bucket = cursor.getStringOrNull(MediaStore.Images.Media.BUCKET_DISPLAY_NAME)
        val relativePath = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            cursor.getStringOrNull(MediaStore.Images.Media.RELATIVE_PATH)
        } else {
            null
        }
        val mime = cursor.getStringOrNull(MediaStore.Images.Media.MIME_TYPE) ?: "image/jpeg"
        val size = cursor.getLongOrZero(MediaStore.Images.Media.SIZE)
        if (size <= 0L) return null

        val dateTaken = cursor.getLongOrZero(MediaStore.Images.Media.DATE_TAKEN).takeIf { it > 0L }
        val dateModifiedSeconds = cursor.getLongOrZero(MediaStore.Images.Media.DATE_MODIFIED)
        val width = cursor.getIntOrZero(MediaStore.Images.Media.WIDTH)
        val height = cursor.getIntOrZero(MediaStore.Images.Media.HEIGHT)
        val uri = ContentUris.withAppendedId(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, id)

        return LocalMediaItem(
            mediaStoreId = id,
            contentUri = uri.toString(),
            displayName = name,
            albumName = normalizeAlbumName(bucket, relativePath),
            relativePath = relativePath,
            mimeType = mime,
            sizeBytes = size,
            dateTakenMillis = dateTaken,
            dateModifiedMillis = secondsToMillis(dateModifiedSeconds),
            width = width,
            height = height,
            isVideo = false,
        )
    }

    protected fun Cursor.getStringOrNull(column: String): String? {
        val idx = getColumnIndex(column)
        return if (idx >= 0 && !isNull(idx)) getString(idx) else null
    }

    protected fun Cursor.getLongOrZero(column: String): Long {
        val idx = getColumnIndex(column)
        return if (idx >= 0 && !isNull(idx)) getLong(idx) else 0L
    }

    protected fun Cursor.getIntOrZero(column: String): Int {
        val idx = getColumnIndex(column)
        return if (idx >= 0 && !isNull(idx)) getInt(idx) else 0
    }

    companion object {
        fun secondsToMillis(seconds: Long): Long =
            if (seconds > 0L) seconds * 1000L else 0L

        fun normalizeAlbumName(bucket: String?, relativePath: String?): String {
            val cleanBucket = bucket?.trim()?.takeIf { it.isNotEmpty() }
            if (cleanBucket != null) return cleanBucket
            val fromPath = relativePath
                ?.trim('/')
                ?.substringAfterLast('/')
                ?.takeIf { it.isNotEmpty() }
            return fromPath ?: "Camera"
        }
    }
}
