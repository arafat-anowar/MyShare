package com.photosync.android.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import kotlinx.coroutines.flow.Flow

data class MediaLocationUpdate(
    val mediaStoreId: Long,
    val latitude: Double?,
    val longitude: Double?,
    val locationIndexed: Boolean,
)

data class SmartMetadataUpdate(
    val mediaStoreId: Long,
    val perceptualHash: String?,
    val blurScore: Float?,
    val faceCount: Int,
    val sceneTags: String?,
    val ocrText: String?,
    val smartIndexed: Boolean = true,
)

data class SyncSummaryCounts(
    val totalCount: Int = 0,
    val syncedCount: Int = 0,
    val pendingCount: Int = 0,
    val uploadingCount: Int = 0,
    val failedCount: Int = 0,
) {
    val activeOrPendingCount: Int
        get() = pendingCount + uploadingCount
}

@Dao
interface SyncMediaDao {
    @Query("SELECT * FROM sync_media WHERE trashedAtMillis IS NULL AND isHidden = 0 ORDER BY COALESCE(takenAtMillis, modifiedAtMillis) DESC, mediaStoreId DESC")
    fun observeAll(): Flow<List<SyncMediaEntity>>

    @Query("SELECT * FROM sync_media WHERE isFavorite = 1 AND trashedAtMillis IS NULL AND isHidden = 0 ORDER BY COALESCE(takenAtMillis, modifiedAtMillis) DESC, mediaStoreId DESC")
    fun observeFavorites(): Flow<List<SyncMediaEntity>>

    @Query("SELECT * FROM sync_media WHERE isHidden = 1 AND trashedAtMillis IS NULL ORDER BY COALESCE(takenAtMillis, modifiedAtMillis) DESC, mediaStoreId DESC")
    fun observeHidden(): Flow<List<SyncMediaEntity>>

    @Query("SELECT * FROM sync_media WHERE latitude IS NOT NULL AND longitude IS NOT NULL AND trashedAtMillis IS NULL AND isHidden = 0 ORDER BY COALESCE(takenAtMillis, modifiedAtMillis) DESC, mediaStoreId DESC")
    fun observeLocatedMedia(): Flow<List<SyncMediaEntity>>

    @Query("SELECT * FROM sync_media WHERE trashedAtMillis IS NOT NULL ORDER BY trashedAtMillis DESC, mediaStoreId DESC")
    fun observeTrash(): Flow<List<SyncMediaEntity>>

    @Query(
        """
        SELECT
            COUNT(*) AS totalCount,
            COALESCE(SUM(CASE WHEN syncStatus = 'SYNCED' THEN 1 ELSE 0 END), 0) AS syncedCount,
            COALESCE(SUM(CASE WHEN syncStatus = 'PENDING' THEN 1 ELSE 0 END), 0) AS pendingCount,
            COALESCE(SUM(CASE WHEN syncStatus = 'UPLOADING' THEN 1 ELSE 0 END), 0) AS uploadingCount,
            COALESCE(SUM(CASE WHEN syncStatus = 'FAILED' THEN 1 ELSE 0 END), 0) AS failedCount
        FROM sync_media
        WHERE trashedAtMillis IS NULL
        """,
    )
    fun observeSummaryCounts(): Flow<SyncSummaryCounts>

    @Query("SELECT * FROM sync_media WHERE mediaStoreId = :mediaStoreId LIMIT 1")
    suspend fun getById(mediaStoreId: Long): SyncMediaEntity?

    @Query("SELECT mediaStoreId FROM sync_media")
    suspend fun getAllIds(): List<Long>

    @Query("SELECT mediaStoreId FROM sync_media WHERE isVideo = 0")
    suspend fun getAllPhotoIds(): List<Long>

    @Query(
        """
        SELECT * FROM sync_media
        WHERE trashedAtMillis IS NULL
          AND (syncStatus IN ('PENDING', 'UPLOADING') OR (syncStatus = 'FAILED' AND retryCount < 5))
        ORDER BY COALESCE(takenAtMillis, modifiedAtMillis) DESC, mediaStoreId DESC
        LIMIT :limit
        """,
    )
    suspend fun getQueuedItems(limit: Int = 100): List<SyncMediaEntity>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertMissing(items: List<SyncMediaEntity>): List<Long>

    @Query(
        """
        UPDATE sync_media
        SET sha256 = :sha256,
            uploadId = :uploadId,
            uploadedBytes = :uploadedBytes,
            syncStatus = :status,
            lastError = NULL,
            updatedAtMillis = :updatedAtMillis
        WHERE mediaStoreId = :mediaStoreId
        """,
    )
    suspend fun updateUploadSession(
        mediaStoreId: Long,
        sha256: String,
        uploadId: String?,
        uploadedBytes: Long,
        status: SyncStatus,
        updatedAtMillis: Long,
    )

    @Query(
        """
        UPDATE sync_media
        SET uploadedBytes = :uploadedBytes,
            syncStatus = :status,
            updatedAtMillis = :updatedAtMillis
        WHERE mediaStoreId = :mediaStoreId
        """,
    )
    suspend fun updateUploadProgress(
        mediaStoreId: Long,
        uploadedBytes: Long,
        status: SyncStatus,
        updatedAtMillis: Long,
    )

    @Query(
        """
        UPDATE sync_media
        SET sha256 = :sha256,
            remoteMediaId = :remoteMediaId,
            uploadedBytes = sizeBytes,
            uploadId = NULL,
            syncStatus = 'SYNCED',
            lastError = NULL,
            updatedAtMillis = :updatedAtMillis
        WHERE mediaStoreId = :mediaStoreId
        """,
    )
    suspend fun markSynced(
        mediaStoreId: Long,
        sha256: String,
        remoteMediaId: String,
        updatedAtMillis: Long,
    )

    @Query(
        """
        UPDATE sync_media
        SET syncStatus = 'FAILED',
            lastError = :errorMessage,
            retryCount = retryCount + 1,
            updatedAtMillis = :updatedAtMillis
        WHERE mediaStoreId = :mediaStoreId
        """,
    )
    suspend fun markFailed(
        mediaStoreId: Long,
        errorMessage: String,
        updatedAtMillis: Long,
    )

    @Query(
        """
        UPDATE sync_media
        SET syncStatus = 'PENDING',
            retryCount = 0,
            lastError = NULL,
            updatedAtMillis = :updatedAtMillis
        WHERE syncStatus = 'FAILED'
        """,
    )
    suspend fun resetFailedToPending(updatedAtMillis: Long)

    @Query(
        """
        UPDATE sync_media
        SET isFavorite = :isFavorite,
            updatedAtMillis = :updatedAtMillis
        WHERE mediaStoreId = :mediaStoreId
        """,
    )
    suspend fun setFavorite(
        mediaStoreId: Long,
        isFavorite: Boolean,
        updatedAtMillis: Long,
    )

    @Query(
        """
        UPDATE sync_media
        SET trashedAtMillis = :trashedAtMillis,
            updatedAtMillis = :trashedAtMillis
        WHERE mediaStoreId IN (:mediaStoreIds)
        """,
    )
    suspend fun moveToTrash(
        mediaStoreIds: List<Long>,
        trashedAtMillis: Long,
    )

    @Query(
        """
        UPDATE sync_media
        SET trashedAtMillis = NULL,
            updatedAtMillis = :updatedAtMillis
        WHERE mediaStoreId IN (:mediaStoreIds)
        """,
    )
    suspend fun restoreFromTrash(
        mediaStoreIds: List<Long>,
        updatedAtMillis: Long,
    )

    @Query(
        """
        UPDATE sync_media
        SET isHidden = :isHidden,
            updatedAtMillis = :updatedAtMillis
        WHERE mediaStoreId IN (:mediaStoreIds)
        """,
    )
    suspend fun setHidden(
        mediaStoreIds: List<Long>,
        isHidden: Boolean,
        updatedAtMillis: Long,
    )

    @Query(
        """
        SELECT * FROM sync_media
        WHERE locationIndexed = 0 AND trashedAtMillis IS NULL
        ORDER BY COALESCE(takenAtMillis, modifiedAtMillis) DESC, mediaStoreId DESC
        LIMIT :limit
        """,
    )
    suspend fun getUnindexedLocationItems(limit: Int = 150): List<SyncMediaEntity>

    @Query(
        """
        UPDATE sync_media
        SET latitude = :latitude,
            longitude = :longitude,
            locationIndexed = :locationIndexed,
            updatedAtMillis = :updatedAtMillis
        WHERE mediaStoreId = :mediaStoreId
        """,
    )
    suspend fun updateLocation(
        mediaStoreId: Long,
        latitude: Double?,
        longitude: Double?,
        locationIndexed: Boolean,
        updatedAtMillis: Long,
    )

    @Transaction
    suspend fun updateLocationsBatch(
        updates: List<MediaLocationUpdate>,
        updatedAtMillis: Long,
    ) {
        updates.forEach { item ->
            updateLocation(
                mediaStoreId = item.mediaStoreId,
                latitude = item.latitude,
                longitude = item.longitude,
                locationIndexed = item.locationIndexed,
                updatedAtMillis = updatedAtMillis,
            )
        }
    }

    @Query(
        """
        SELECT * FROM sync_media
        WHERE smartIndexed = 0 AND trashedAtMillis IS NULL
        ORDER BY COALESCE(takenAtMillis, modifiedAtMillis) DESC, mediaStoreId DESC
        LIMIT :limit
        """,
    )
    suspend fun getUnindexedSmartItems(limit: Int = 60): List<SyncMediaEntity>

    @Query(
        """
        UPDATE sync_media
        SET perceptualHash = :perceptualHash,
            blurScore = :blurScore,
            faceCount = :faceCount,
            sceneTags = :sceneTags,
            ocrText = :ocrText,
            smartIndexed = :smartIndexed,
            updatedAtMillis = :updatedAtMillis
        WHERE mediaStoreId = :mediaStoreId
        """,
    )
    suspend fun updateSmartMetadata(
        mediaStoreId: Long,
        perceptualHash: String?,
        blurScore: Float?,
        faceCount: Int,
        sceneTags: String?,
        ocrText: String?,
        smartIndexed: Boolean,
        updatedAtMillis: Long,
    )

    @Transaction
    suspend fun updateSmartMetadataBatch(
        updates: List<SmartMetadataUpdate>,
        updatedAtMillis: Long,
    ) {
        updates.forEach { item ->
            updateSmartMetadata(
                mediaStoreId = item.mediaStoreId,
                perceptualHash = item.perceptualHash,
                blurScore = item.blurScore,
                faceCount = item.faceCount,
                sceneTags = item.sceneTags,
                ocrText = item.ocrText,
                smartIndexed = item.smartIndexed,
                updatedAtMillis = updatedAtMillis,
            )
        }
    }

    @Query("DELETE FROM sync_media WHERE mediaStoreId IN (:mediaStoreIds)")
    suspend fun deleteByIds(mediaStoreIds: List<Long>)

    @Query("DELETE FROM sync_media WHERE trashedAtMillis IS NOT NULL AND trashedAtMillis <= :cutoffMillis")
    suspend fun purgeExpiredTrash(cutoffMillis: Long): Int
}
