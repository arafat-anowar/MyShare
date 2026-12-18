package com.photosync.android.data

import com.photosync.android.media.LocalMediaItem
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test

internal class FakeSyncMediaDao : SyncMediaDao {
    private val rows = linkedMapOf<Long, SyncMediaEntity>()
    private val flow = MutableStateFlow<List<SyncMediaEntity>>(emptyList())

    private fun publish() {
        flow.value = rows.values.sortedWith(
            compareByDescending<SyncMediaEntity> { it.takenAtMillis ?: it.modifiedAtMillis }
                .thenByDescending { it.mediaStoreId },
        )
    }

    override fun observeAll(): Flow<List<SyncMediaEntity>> =
        flow.map { list -> list.filter { it.trashedAtMillis == null && !it.isHidden } }

    override fun observeFavorites(): Flow<List<SyncMediaEntity>> =
        flow.map { list -> list.filter { it.isFavorite && it.trashedAtMillis == null && !it.isHidden } }

    override fun observeHidden(): Flow<List<SyncMediaEntity>> =
        flow.map { list -> list.filter { it.isHidden && it.trashedAtMillis == null } }

    override fun observeLocatedMedia(): Flow<List<SyncMediaEntity>> =
        flow.map { list ->
            list.filter {
                it.latitude != null && it.longitude != null && it.trashedAtMillis == null && !it.isHidden
            }
        }

    override fun observeTrash(): Flow<List<SyncMediaEntity>> =
        flow.map { list ->
            list.filter { it.trashedAtMillis != null }
                .sortedByDescending { it.trashedAtMillis }
        }

    override fun observeSummaryCounts(): Flow<SyncSummaryCounts> = flow.map { list ->
        val active = list.filter { it.trashedAtMillis == null }
        SyncSummaryCounts(
            totalCount = active.size,
            syncedCount = active.count { it.syncStatus == SyncStatus.SYNCED },
            pendingCount = active.count { it.syncStatus == SyncStatus.PENDING },
            uploadingCount = active.count { it.syncStatus == SyncStatus.UPLOADING },
            failedCount = active.count { it.syncStatus == SyncStatus.FAILED },
        )
    }

    override suspend fun getById(mediaStoreId: Long): SyncMediaEntity? = rows[mediaStoreId]

    override suspend fun getAllIds(): List<Long> = rows.keys.toList()

    override suspend fun getAllPhotoIds(): List<Long> =
        rows.values.filter { !it.isVideo }.map { it.mediaStoreId }

    override suspend fun getQueuedItems(limit: Int): List<SyncMediaEntity> =
        flow.value.filter {
            it.trashedAtMillis == null &&
                (
                    it.syncStatus == SyncStatus.PENDING ||
                        it.syncStatus == SyncStatus.UPLOADING ||
                        (it.syncStatus == SyncStatus.FAILED && it.retryCount < 5)
                    )
        }.take(limit)

    override suspend fun insertMissing(items: List<SyncMediaEntity>): List<Long> {
        val result = items.map { item ->
            if (rows.containsKey(item.mediaStoreId)) {
                -1L
            } else {
                rows[item.mediaStoreId] = item
                item.mediaStoreId
            }
        }
        publish()
        return result
    }

    override suspend fun updateUploadSession(
        mediaStoreId: Long,
        sha256: String,
        uploadId: String?,
        uploadedBytes: Long,
        status: SyncStatus,
        updatedAtMillis: Long,
    ) {
        rows[mediaStoreId]?.let { current ->
            rows[mediaStoreId] = current.copy(
                sha256 = sha256,
                uploadId = uploadId,
                uploadedBytes = uploadedBytes,
                syncStatus = status,
                lastError = null,
                updatedAtMillis = updatedAtMillis,
            )
            publish()
        }
    }

    override suspend fun updateUploadProgress(
        mediaStoreId: Long,
        uploadedBytes: Long,
        status: SyncStatus,
        updatedAtMillis: Long,
    ) {
        rows[mediaStoreId]?.let { current ->
            rows[mediaStoreId] = current.copy(
                uploadedBytes = uploadedBytes,
                syncStatus = status,
                updatedAtMillis = updatedAtMillis,
            )
            publish()
        }
    }

    override suspend fun markSynced(
        mediaStoreId: Long,
        sha256: String,
        remoteMediaId: String,
        updatedAtMillis: Long,
    ) {
        rows[mediaStoreId]?.let { current ->
            rows[mediaStoreId] = current.copy(
                sha256 = sha256,
                remoteMediaId = remoteMediaId,
                uploadedBytes = current.sizeBytes,
                uploadId = null,
                syncStatus = SyncStatus.SYNCED,
                lastError = null,
                updatedAtMillis = updatedAtMillis,
            )
            publish()
        }
    }

    override suspend fun markFailed(mediaStoreId: Long, errorMessage: String, updatedAtMillis: Long) {
        rows[mediaStoreId]?.let { current ->
            rows[mediaStoreId] = current.copy(
                syncStatus = SyncStatus.FAILED,
                lastError = errorMessage,
                retryCount = current.retryCount + 1,
                updatedAtMillis = updatedAtMillis,
            )
            publish()
        }
    }

    override suspend fun resetFailedToPending(updatedAtMillis: Long) {
        rows.keys.toList().forEach { id ->
            val current = rows[id]!!
            if (current.syncStatus == SyncStatus.FAILED) {
                rows[id] = current.copy(
                    syncStatus = SyncStatus.PENDING,
                    retryCount = 0,
                    lastError = null,
                    updatedAtMillis = updatedAtMillis,
                )
            }
        }
        publish()
    }

    override suspend fun setFavorite(mediaStoreId: Long, isFavorite: Boolean, updatedAtMillis: Long) {
        rows[mediaStoreId]?.let { current ->
            rows[mediaStoreId] = current.copy(
                isFavorite = isFavorite,
                updatedAtMillis = updatedAtMillis,
            )
            publish()
        }
    }

    override suspend fun moveToTrash(mediaStoreIds: List<Long>, trashedAtMillis: Long) {
        mediaStoreIds.forEach { id ->
            rows[id]?.let { current ->
                rows[id] = current.copy(
                    trashedAtMillis = trashedAtMillis,
                    updatedAtMillis = trashedAtMillis,
                )
            }
        }
        publish()
    }

    override suspend fun restoreFromTrash(mediaStoreIds: List<Long>, updatedAtMillis: Long) {
        mediaStoreIds.forEach { id ->
            rows[id]?.let { current ->
                rows[id] = current.copy(
                    trashedAtMillis = null,
                    updatedAtMillis = updatedAtMillis,
                )
            }
        }
        publish()
    }

    override suspend fun setHidden(
        mediaStoreIds: List<Long>,
        isHidden: Boolean,
        updatedAtMillis: Long,
    ) {
        mediaStoreIds.forEach { id ->
            rows[id]?.let { current ->
                rows[id] = current.copy(
                    isHidden = isHidden,
                    updatedAtMillis = updatedAtMillis,
                )
            }
        }
        publish()
    }

    override suspend fun getUnindexedLocationItems(limit: Int): List<SyncMediaEntity> =
        flow.value
            .filter { !it.locationIndexed && it.trashedAtMillis == null }
            .take(limit)

    override suspend fun updateLocation(
        mediaStoreId: Long,
        latitude: Double?,
        longitude: Double?,
        locationIndexed: Boolean,
        updatedAtMillis: Long,
    ) {
        rows[mediaStoreId]?.let { current ->
            rows[mediaStoreId] = current.copy(
                latitude = latitude,
                longitude = longitude,
                locationIndexed = locationIndexed,
                updatedAtMillis = updatedAtMillis,
            )
            publish()
        }
    }

    override suspend fun updateLocationsBatch(
        updates: List<MediaLocationUpdate>,
        updatedAtMillis: Long,
    ) {
        if (updates.isEmpty()) return
        var changed = false
        updates.forEach { update ->
            rows[update.mediaStoreId]?.let { current ->
                rows[update.mediaStoreId] = current.copy(
                    latitude = update.latitude,
                    longitude = update.longitude,
                    locationIndexed = update.locationIndexed,
                    updatedAtMillis = updatedAtMillis,
                )
                changed = true
            }
        }
        if (changed) publish()
    }

    override suspend fun getUnindexedSmartItems(limit: Int): List<SyncMediaEntity> =
        flow.value
            .filter { !it.smartIndexed && it.trashedAtMillis == null }
            .take(limit)

    override suspend fun updateSmartMetadata(
        mediaStoreId: Long,
        perceptualHash: String?,
        blurScore: Float?,
        faceCount: Int,
        sceneTags: String?,
        ocrText: String?,
        smartIndexed: Boolean,
        updatedAtMillis: Long,
    ) {
        rows[mediaStoreId]?.let { current ->
            rows[mediaStoreId] = current.copy(
                perceptualHash = perceptualHash,
                blurScore = blurScore,
                faceCount = faceCount,
                sceneTags = sceneTags,
                ocrText = ocrText,
                smartIndexed = smartIndexed,
                updatedAtMillis = updatedAtMillis,
            )
            publish()
        }
    }

    override suspend fun updateSmartMetadataBatch(
        updates: List<SmartMetadataUpdate>,
        updatedAtMillis: Long,
    ) {
        if (updates.isEmpty()) return
        var changed = false
        updates.forEach { update ->
            rows[update.mediaStoreId]?.let { current ->
                rows[update.mediaStoreId] = current.copy(
                    perceptualHash = update.perceptualHash,
                    blurScore = update.blurScore,
                    faceCount = update.faceCount,
                    sceneTags = update.sceneTags,
                    ocrText = update.ocrText,
                    smartIndexed = update.smartIndexed,
                    updatedAtMillis = updatedAtMillis,
                )
                changed = true
            }
        }
        if (changed) publish()
    }

    override suspend fun deleteByIds(mediaStoreIds: List<Long>) {
        mediaStoreIds.forEach { rows.remove(it) }
        publish()
    }

    override suspend fun purgeExpiredTrash(cutoffMillis: Long): Int {
        val expired = rows.values
            .filter { it.trashedAtMillis != null && it.trashedAtMillis <= cutoffMillis }
            .map { it.mediaStoreId }
        expired.forEach { rows.remove(it) }
        if (expired.isNotEmpty()) publish()
        return expired.size
    }
}

internal class FakeAlbumSelectionDao : AlbumSelectionDao {
    private val albums = linkedMapOf<String, AlbumSelectionEntity>()
    private val flow = MutableStateFlow<List<AlbumSelectionEntity>>(emptyList())

    override fun observeAll(): Flow<List<AlbumSelectionEntity>> = flow

    override suspend fun getEnabledAlbumNames(): List<String> =
        albums.values.filter { it.enabled }.map { it.albumName }

    override suspend fun insertMissing(albums: List<AlbumSelectionEntity>) {
        albums.forEach { album ->
            this.albums.putIfAbsent(album.albumName, album)
        }
        flow.value = this.albums.values.sortedBy { it.albumName }
    }

    override suspend fun upsert(album: AlbumSelectionEntity) {
        albums[album.albumName] = album
        flow.value = albums.values.sortedBy { it.albumName }
    }
}

class SyncRepositoryTest {

    @Test
    fun `re-ingesting discovered media preserves existing SYNCED records`() = runTest {
        val repo = SyncRepository(FakeSyncMediaDao(), FakeAlbumSelectionDao(), clockMillis = { 100L })
        val item = LocalMediaItem(
            mediaStoreId = 10L,
            contentUri = "content://media/10",
            displayName = "IMG_10.jpg",
            albumName = "Camera",
            relativePath = "DCIM/Camera/",
            mimeType = "image/jpeg",
            sizeBytes = 2048L,
            dateTakenMillis = 5000L,
            dateModifiedMillis = 5000L,
            width = 1000,
            height = 1000,
        )

        assertEquals(1, repo.ingestDiscoveredMedia(listOf(item)))
        repo.markSynced(10L, sha256 = "abc", remoteMediaId = "pc-10")

        // Second MediaStore scan sees the same file; must not overwrite SYNCED status.
        assertEquals(0, repo.ingestDiscoveredMedia(listOf(item)))
        assertEquals(SyncStatus.SYNCED, repo.getById(10L)?.syncStatus)
        assertEquals("pc-10", repo.getById(10L)?.remoteMediaId)
    }

    @Test
    fun `toggling favorite persists state and preserves synced metadata`() = runTest {
        val repo = SyncRepository(FakeSyncMediaDao(), FakeAlbumSelectionDao(), clockMillis = { 200L })
        val item = LocalMediaItem(
            mediaStoreId = 20L,
            contentUri = "content://media/20",
            displayName = "IMG_20.jpg",
            albumName = "Camera",
            relativePath = "DCIM/Camera/",
            mimeType = "image/jpeg",
            sizeBytes = 2048L,
            dateTakenMillis = 5000L,
            dateModifiedMillis = 5000L,
            width = 1000,
            height = 1000,
        )

        repo.ingestDiscoveredMedia(listOf(item))
        repo.markSynced(20L, sha256 = "hash20", remoteMediaId = "pc-20")
        repo.toggleFavorite(20L, isFavorite = true)

        val updated = repo.getById(20L)!!
        assertEquals(true, updated.isFavorite)
        assertEquals(SyncStatus.SYNCED, updated.syncStatus)

        repo.toggleFavorite(20L, isFavorite = false)
        assertEquals(false, repo.getById(20L)?.isFavorite)
    }
}
