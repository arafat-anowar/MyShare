package com.photosync.android.media

/**
 * Local photo or video discovered via Android's MediaStore.
 */
data class LocalMediaItem(
    val mediaStoreId: Long,
    val contentUri: String,
    val displayName: String,
    val albumName: String,
    val relativePath: String?,
    val mimeType: String,
    val sizeBytes: Long,
    val dateTakenMillis: Long?,
    val dateModifiedMillis: Long,
    val width: Int,
    val height: Int,
    val durationMillis: Long? = null,
    val isVideo: Boolean = false,
) {
    val effectiveTimestampMillis: Long
        get() = dateTakenMillis?.takeIf { it > 0L } ?: dateModifiedMillis
}
