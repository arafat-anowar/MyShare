package com.photosync.android.data

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import com.photosync.android.media.LocalMediaItem

/**
 * Persistent sync state for a single local photo or video.
 */
@Entity(
    tableName = "sync_media",
    indices = [
        Index(value = ["syncStatus"]),
        Index(value = ["albumName"]),
        Index(value = ["sha256"]),
        Index(value = ["latitude", "longitude"]),
    ],
)
data class SyncMediaEntity(
    @PrimaryKey
    val mediaStoreId: Long,
    val contentUri: String,
    val displayName: String,
    val albumName: String,
    val relativePath: String? = null,
    val mimeType: String,
    val sizeBytes: Long,
    val takenAtMillis: Long? = null,
    val modifiedAtMillis: Long,
    val durationMillis: Long? = null,
    val isVideo: Boolean = false,
    val sha256: String? = null,
    val syncStatus: SyncStatus = SyncStatus.PENDING,
    val uploadId: String? = null,
    val uploadedBytes: Long = 0L,
    val remoteMediaId: String? = null,
    val lastError: String? = null,
    val retryCount: Int = 0,
    val isFavorite: Boolean = false,
    val trashedAtMillis: Long? = null,
    val isHidden: Boolean = false,
    val latitude: Double? = null,
    val longitude: Double? = null,
    val locationIndexed: Boolean = false,
    val perceptualHash: String? = null,
    val blurScore: Float? = null,
    val faceCount: Int = 0,
    val sceneTags: String? = null,
    val ocrText: String? = null,
    val smartIndexed: Boolean = false,
    val updatedAtMillis: Long = System.currentTimeMillis(),
) {
    companion object {
        fun fromLocalMedia(
            item: LocalMediaItem,
            nowMillis: Long = System.currentTimeMillis(),
        ): SyncMediaEntity = SyncMediaEntity(
            mediaStoreId = item.mediaStoreId,
            contentUri = item.contentUri,
            displayName = item.displayName,
            albumName = item.albumName,
            relativePath = item.relativePath,
            mimeType = item.mimeType,
            sizeBytes = item.sizeBytes,
            takenAtMillis = item.dateTakenMillis,
            modifiedAtMillis = item.dateModifiedMillis,
            durationMillis = item.durationMillis,
            isVideo = item.isVideo,
            syncStatus = SyncStatus.PENDING,
            updatedAtMillis = nowMillis,
        )
    }
}
