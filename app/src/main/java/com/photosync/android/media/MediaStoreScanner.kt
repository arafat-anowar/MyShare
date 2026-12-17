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
 * Reads local photos and videos from Android's MediaStore and opens original-quality streams
 * preserving EXIF and location metadata when permitted.
 */
open class MediaStoreScanner(
    private val context: Context,
) {
    private val contentResolver: ContentResolver
        get() = context.contentResolver

    open fun scanMedia(
        includeVideos: Boolean = true,
        sinceModifiedSeconds: Long? = null,
    ): List<LocalMediaItem> {
        val photos = queryPhotos(sinceModifiedSeconds)
        val videos = if (includeVideos) queryVideos(sinceModifiedSeconds) else emptyList()
        return mergeAndSortMedia(photos, videos)
    }

    open fun queryPhotos(sinceModifiedSeconds: Long? = null): List<LocalMediaItem> =
        queryMediaTable(
            tableUri = MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
            isVideo = false,
            sinceModifiedSeconds = sinceModifiedSeconds,
        )

    open fun queryVideos(sinceModifiedSeconds: Long? = null): List<LocalMediaItem> =
        queryMediaTable(
            tableUri = MediaStore.Video.Media.EXTERNAL_CONTENT_URI,
            isVideo = true,
            sinceModifiedSeconds = sinceModifiedSeconds,
        )

    private fun queryMediaTable(
        tableUri: Uri,
        isVideo: Boolean,
        sinceModifiedSeconds: Long?,
    ): List<LocalMediaItem> {
        val projection = buildList {
            add(MediaStore.MediaColumns._ID)
            add(MediaStore.MediaColumns.DISPLAY_NAME)
            add(MediaStore.MediaColumns.BUCKET_DISPLAY_NAME)
            add(MediaStore.MediaColumns.MIME_TYPE)
            add(MediaStore.MediaColumns.SIZE)
            add(MediaStore.MediaColumns.DATE_TAKEN)
            add(MediaStore.MediaColumns.DATE_MODIFIED)
            add(MediaStore.MediaColumns.WIDTH)
            add(MediaStore.MediaColumns.HEIGHT)
            if (isVideo) {
                add(MediaStore.Video.VideoColumns.DURATION)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                add(MediaStore.MediaColumns.RELATIVE_PATH)
            }
        }.toTypedArray()

        val (selection, selectionArgs) = buildSelection(sinceModifiedSeconds)
        val sortOrder = "${MediaStore.MediaColumns.DATE_MODIFIED} DESC"
        val results = mutableListOf<LocalMediaItem>()

        contentResolver.query(
            tableUri,
            projection,
            selection,
            selectionArgs,
            sortOrder,
        )?.use { cursor ->
            while (cursor.moveToNext()) {
                readRow(cursor, tableUri, isVideo)?.let(results::add)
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

    private fun readRow(cursor: Cursor, tableUri: Uri, isVideo: Boolean): LocalMediaItem? {
        val id = cursor.getLong(cursor.getColumnIndexOrThrow(MediaStore.MediaColumns._ID))
        val defaultName = if (isVideo) "video_$id.mp4" else "photo_$id.jpg"
        val defaultMime = if (isVideo) "video/mp4" else "image/jpeg"

        val name = cursor.getStringOrNull(MediaStore.MediaColumns.DISPLAY_NAME) ?: defaultName
        val bucket = cursor.getStringOrNull(MediaStore.MediaColumns.BUCKET_DISPLAY_NAME)
        val relativePath = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            cursor.getStringOrNull(MediaStore.MediaColumns.RELATIVE_PATH)
        } else {
            null
        }
        val mime = cursor.getStringOrNull(MediaStore.MediaColumns.MIME_TYPE) ?: defaultMime
        val size = cursor.getLongOrZero(MediaStore.MediaColumns.SIZE)
        if (size <= 0L) return null

        val dateTaken = cursor.getLongOrZero(MediaStore.MediaColumns.DATE_TAKEN).takeIf { it > 0L }
        val dateModifiedSeconds = cursor.getLongOrZero(MediaStore.MediaColumns.DATE_MODIFIED)
        val width = cursor.getIntOrZero(MediaStore.MediaColumns.WIDTH)
        val height = cursor.getIntOrZero(MediaStore.MediaColumns.HEIGHT)
        val duration = if (isVideo) {
            cursor.getLongOrZero(MediaStore.Video.VideoColumns.DURATION).takeIf { it > 0L }
        } else {
            null
        }
        val uri = ContentUris.withAppendedId(tableUri, id)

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
            durationMillis = duration,
            isVideo = isVideo,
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

        fun mergeAndSortMedia(
            photos: List<LocalMediaItem>,
            videos: List<LocalMediaItem>,
        ): List<LocalMediaItem> =
            (photos + videos).sortedWith(
                compareByDescending<LocalMediaItem> { it.effectiveTimestampMillis }
                    .thenByDescending { it.mediaStoreId },
            )
    }
}
