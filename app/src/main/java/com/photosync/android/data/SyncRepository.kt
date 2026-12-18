package com.photosync.android.data

import com.photosync.android.media.LocalMediaItem
import kotlinx.coroutines.flow.Flow

/**
 * Coordinates MediaStore discoveries with persistent Room sync tracking.
 */
class SyncRepository(
    private val syncMediaDao: SyncMediaDao,
    private val albumSelectionDao: AlbumSelectionDao,
    private val clockMillis: () -> Long = { System.currentTimeMillis() },
) {
    fun observeAllMedia(): Flow<List<SyncMediaEntity>> = syncMediaDao.observeAll()

    fun observeFavorites(): Flow<List<SyncMediaEntity>> = syncMediaDao.observeFavorites()

    fun observeHidden(): Flow<List<SyncMediaEntity>> = syncMediaDao.observeHidden()

    fun observeLocatedMedia(): Flow<List<SyncMediaEntity>> = syncMediaDao.observeLocatedMedia()

    fun observeTrash(): Flow<List<SyncMediaEntity>> = syncMediaDao.observeTrash()

    fun observeSummaryCounts(): Flow<SyncSummaryCounts> = syncMediaDao.observeSummaryCounts()

    fun observeAlbumSelections(): Flow<List<AlbumSelectionEntity>> = albumSelectionDao.observeAll()

    /**
     * Inserts newly discovered MediaStore items without overwriting existing sync progress
     * or SYNCED records. Returns the number of newly inserted records.
     */
    suspend fun ingestDiscoveredMedia(items: List<LocalMediaItem>): Int {
        if (items.isEmpty()) return 0
        val now = clockMillis()
        val albums = items.map { it.albumName }.distinct().map { name ->
            AlbumSelectionEntity(albumName = name, enabled = true, updatedAtMillis = now)
        }
        albumSelectionDao.insertMissing(albums)

        val entities = items.map { SyncMediaEntity.fromLocalMedia(it, nowMillis = now) }
        val rowIds = syncMediaDao.insertMissing(entities)
        return rowIds.count { it != -1L }
    }

    suspend fun getQueuedItems(limit: Int = 100): List<SyncMediaEntity> =
        syncMediaDao.getQueuedItems(limit)

    suspend fun getEnabledAlbumNames(): Set<String> =
        albumSelectionDao.getEnabledAlbumNames().toSet()

    suspend fun getById(mediaStoreId: Long): SyncMediaEntity? =
        syncMediaDao.getById(mediaStoreId)

    suspend fun updateUploadSession(
        mediaStoreId: Long,
        sha256: String,
        uploadId: String?,
        uploadedBytes: Long,
        status: SyncStatus = SyncStatus.UPLOADING,
    ) {
        syncMediaDao.updateUploadSession(
            mediaStoreId = mediaStoreId,
            sha256 = sha256,
            uploadId = uploadId,
            uploadedBytes = uploadedBytes,
            status = status,
            updatedAtMillis = clockMillis(),
        )
    }

    suspend fun updateUploadProgress(
        mediaStoreId: Long,
        uploadedBytes: Long,
        status: SyncStatus = SyncStatus.UPLOADING,
    ) {
        syncMediaDao.updateUploadProgress(
            mediaStoreId = mediaStoreId,
            uploadedBytes = uploadedBytes,
            status = status,
            updatedAtMillis = clockMillis(),
        )
    }

    suspend fun markSynced(
        mediaStoreId: Long,
        sha256: String,
        remoteMediaId: String,
    ) {
        syncMediaDao.markSynced(
            mediaStoreId = mediaStoreId,
            sha256 = sha256,
            remoteMediaId = remoteMediaId,
            updatedAtMillis = clockMillis(),
        )
    }

    suspend fun markFailed(mediaStoreId: Long, errorMessage: String) {
        syncMediaDao.markFailed(
            mediaStoreId = mediaStoreId,
            errorMessage = errorMessage,
            updatedAtMillis = clockMillis(),
        )
    }

    suspend fun retryAllFailed() {
        syncMediaDao.resetFailedToPending(updatedAtMillis = clockMillis())
    }

    suspend fun setAlbumEnabled(albumName: String, enabled: Boolean) {
        albumSelectionDao.upsert(
            AlbumSelectionEntity(
                albumName = albumName,
                enabled = enabled,
                updatedAtMillis = clockMillis(),
            ),
        )
    }

    suspend fun toggleFavorite(mediaStoreId: Long, isFavorite: Boolean) {
        syncMediaDao.setFavorite(
            mediaStoreId = mediaStoreId,
            isFavorite = isFavorite,
            updatedAtMillis = clockMillis(),
        )
    }

    suspend fun moveToPrivate(mediaIds: Set<Long>) {
        if (mediaIds.isEmpty()) return
        syncMediaDao.setHidden(mediaIds.toList(), isHidden = true, updatedAtMillis = clockMillis())
    }

    suspend fun removeFromPrivate(mediaIds: Set<Long>) {
        if (mediaIds.isEmpty()) return
        syncMediaDao.setHidden(mediaIds.toList(), isHidden = false, updatedAtMillis = clockMillis())
    }

    suspend fun moveToTrash(mediaIds: Set<Long>) {
        if (mediaIds.isEmpty()) return
        syncMediaDao.moveToTrash(mediaIds.toList(), trashedAtMillis = clockMillis())
    }

    suspend fun restoreFromTrash(mediaIds: Set<Long>) {
        if (mediaIds.isEmpty()) return
        syncMediaDao.restoreFromTrash(mediaIds.toList(), updatedAtMillis = clockMillis())
    }

    suspend fun deleteLocallyForever(mediaIds: Set<Long>) {
        if (mediaIds.isEmpty()) return
        syncMediaDao.deleteByIds(mediaIds.toList())
    }

    /**
     * Prunes stale local records whose MediaStore IDs were removed externally
     * (e.g. deleted from the device's system gallery app).
     */
    suspend fun pruneDeletedLocalMedia(
        presentMediaIds: Set<Long>,
        includeVideos: Boolean = true,
    ): Int {
        val existingIds = if (includeVideos) {
            syncMediaDao.getAllIds()
        } else {
            syncMediaDao.getAllPhotoIds()
        }
        val missingIds = existingIds.filter { it !in presentMediaIds }
        if (missingIds.isEmpty()) return 0
        missingIds.chunked(500).forEach { chunk ->
            syncMediaDao.deleteByIds(chunk)
        }
        return missingIds.size
    }

    suspend fun getUnindexedLocationItems(limit: Int = 150): List<SyncMediaEntity> =
        syncMediaDao.getUnindexedLocationItems(limit)

    suspend fun saveLocationResult(
        mediaStoreId: Long,
        latitude: Double?,
        longitude: Double?,
        locationIndexed: Boolean,
    ) {
        syncMediaDao.updateLocation(
            mediaStoreId = mediaStoreId,
            latitude = latitude,
            longitude = longitude,
            locationIndexed = locationIndexed,
            updatedAtMillis = clockMillis(),
        )
    }

    suspend fun saveLocationBatch(updates: List<MediaLocationUpdate>) {
        if (updates.isEmpty()) return
        syncMediaDao.updateLocationsBatch(updates = updates, updatedAtMillis = clockMillis())
    }

    suspend fun getUnindexedSmartItems(limit: Int = 60): List<SyncMediaEntity> =
        syncMediaDao.getUnindexedSmartItems(limit)

    suspend fun saveSmartMetadataBatch(updates: List<SmartMetadataUpdate>) {
        if (updates.isEmpty()) return
        syncMediaDao.updateSmartMetadataBatch(updates = updates, updatedAtMillis = clockMillis())
    }

    suspend fun purgeExpiredTrash(): Int =
        syncMediaDao.purgeExpiredTrash(TrashRetentionPolicy.cutoffMillis(clockMillis()))
}
