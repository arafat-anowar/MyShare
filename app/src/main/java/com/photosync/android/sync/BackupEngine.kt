package com.photosync.android.sync

import com.photosync.android.data.FaceClusterRepository
import com.photosync.android.data.MediaLocationUpdate
import com.photosync.android.data.SmartMetadataUpdate
import com.photosync.android.data.SyncMediaEntity
import com.photosync.android.data.SyncRepository
import com.photosync.android.media.GpsExtractionOutcome
import com.photosync.android.media.LocalMediaItem
import com.photosync.android.network.UploadClient
import com.photosync.android.pairing.PairingRepository
import com.photosync.android.smart.SmartAnalysisResult
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlin.coroutines.coroutineContext

data class BackupProgressState(
    val isSyncing: Boolean = false,
    val currentFileName: String? = null,
    val currentContentUri: String? = null,
    val currentBytesUploaded: Long = 0L,
    val currentFileTotalBytes: Long = 0L,
    val completedCount: Int = 0,
    val totalCount: Int = 0,
    val lastError: String? = null,
)

sealed class BackupRunResult {
    data class Completed(val uploadedCount: Int, val failedCount: Int) : BackupRunResult()
    data object NothingToUpload : BackupRunResult()
    data object NotPaired : BackupRunResult()
    data object Paused : BackupRunResult()
    data object PcOffline : BackupRunResult()
}

/**
 * Orchestrates full and incremental MediaStore scans, hash deduplication, and resumable uploads.
 */
class BackupEngine(
    private val mediaScanner: (includeVideos: Boolean, sinceModifiedSeconds: Long?) -> List<LocalMediaItem>,
    private val syncRepository: SyncRepository,
    private val pairingRepository: PairingRepository,
    private val preferencesStore: SyncPreferencesStore,
    private val uploadClient: UploadClient,
    private val resumableUploader: ResumableUploader,
    private val locationExtractor: ((SyncMediaEntity) -> GpsExtractionOutcome)? = null,
    private val smartAnalyzer: ((SyncMediaEntity) -> SmartAnalysisResult)? = null,
    private val faceClusterRepository: FaceClusterRepository? = null,
    private val clockMillis: () -> Long = { System.currentTimeMillis() },
) {
    private val syncMutex = Mutex()
    private val _progress = MutableStateFlow(BackupProgressState())
    val progress: StateFlow<BackupProgressState> = _progress.asStateFlow()

    suspend fun scanLibrary(sinceModifiedSeconds: Long? = null): Int {
        val prefs = preferencesStore.preferences.value
        val items = mediaScanner(prefs.backupVideos, sinceModifiedSeconds)
        val inserted = syncRepository.ingestDiscoveredMedia(items)
        if (sinceModifiedSeconds == null) {
            val presentIds = items.mapTo(HashSet(items.size)) { it.mediaStoreId }
            syncRepository.pruneDeletedLocalMedia(
                presentMediaIds = presentIds,
                includeVideos = prefs.backupVideos,
            )
        }
        indexPendingLocations()
        indexPendingSmartMetadata()
        preferencesStore.markScanCompleted(clockMillis())
        return inserted
    }

    suspend fun indexPendingSmartMetadata(batchLimit: Int = SMART_BATCH_SIZE): Int {
        val analyzer = smartAnalyzer ?: return 0
        val unindexed = syncRepository.getUnindexedSmartItems(limit = batchLimit)
        if (unindexed.isEmpty()) return 0
        val updates = ArrayList<SmartMetadataUpdate>(unindexed.size)
        for (entity in unindexed) {
            coroutineContext.ensureActive()
            val result = runCatching { analyzer(entity) }.getOrNull() ?: continue
            updates += SmartMetadataUpdate(
                mediaStoreId = entity.mediaStoreId,
                perceptualHash = result.perceptualHash,
                blurScore = result.blurScore,
                faceCount = result.faceCount,
                sceneTags = result.sceneTags,
                ocrText = result.ocrText,
                smartIndexed = true,
            )
            val faceRepo = faceClusterRepository
            if (result.faceSignatureHexes.isNotEmpty() && faceRepo != null) {
                runCatching {
                    faceRepo.assignDetectedFaces(
                        mediaStoreId = entity.mediaStoreId,
                        contentUri = entity.contentUri,
                        faceSignatureHexes = result.faceSignatureHexes,
                    )
                }
            }
        }
        syncRepository.saveSmartMetadataBatch(updates)
        return updates.size
    }

    suspend fun indexPendingLocations(batchLimit: Int = LOCATION_BATCH_SIZE): Int {
        val extractor = locationExtractor ?: return 0
        val unindexed = syncRepository.getUnindexedLocationItems(limit = batchLimit)
        if (unindexed.isEmpty()) return 0
        val updates = ArrayList<MediaLocationUpdate>(unindexed.size)
        for (entity in unindexed) {
            coroutineContext.ensureActive()
            when (val outcome = extractor(entity)) {
                is GpsExtractionOutcome.Indexed -> {
                    updates += MediaLocationUpdate(
                        mediaStoreId = entity.mediaStoreId,
                        latitude = outcome.latitude,
                        longitude = outcome.longitude,
                        locationIndexed = true,
                    )
                }
                GpsExtractionOutcome.DeferredPermissionRequired -> Unit
            }
        }
        syncRepository.saveLocationBatch(updates)
        return updates.size
    }

    suspend fun runBackup(
        fullScan: Boolean = !preferencesStore.preferences.value.firstBackupCompleted,
        onProgress: suspend (BackupProgressState) -> Unit = {},
    ): BackupRunResult = syncMutex.withLock {
        val creds = pairingRepository.credentials.value ?: return@withLock BackupRunResult.NotPaired
        val prefs = preferencesStore.preferences.value
        if (prefs.isPaused) return@withLock BackupRunResult.Paused

        val sinceSeconds = if (fullScan || prefs.lastScanMillis <= 0L) {
            null
        } else {
            ((prefs.lastScanMillis / 1000L) - 60L).coerceAtLeast(0L)
        }
        scanLibrary(sinceModifiedSeconds = sinceSeconds)

        if (!pairingRepository.pingOrRediscover()) {
            return@withLock BackupRunResult.PcOffline
        }

        val allQueued = syncRepository.getQueuedItems(limit = Int.MAX_VALUE)
        val enabledAlbums = syncRepository.getEnabledAlbumNames()
        val queue = allQueued.filter { item ->
            item.albumName in enabledAlbums && (prefs.backupVideos || !item.isVideo)
        }
        if (queue.isEmpty()) {
            preferencesStore.markScanCompleted(clockMillis(), firstBackupCompleted = true)
            _progress.value = BackupProgressState()
            return@withLock BackupRunResult.NothingToUpload
        }

        val remainingQueue = queue
            .chunked(BATCH_SIZE)
            .flatMap { batch -> deduplicateKnownHashes(creds, batch) }
        if (remainingQueue.isEmpty()) {
            preferencesStore.markScanCompleted(clockMillis(), firstBackupCompleted = true)
            _progress.value = BackupProgressState()
            return@withLock BackupRunResult.Completed(uploadedCount = 0, failedCount = 0)
        }

        var uploadedCount = 0
        var failedCount = 0
        var lastError: String? = null
        val total = remainingQueue.size

        try {
            remainingQueue.forEachIndexed { index, item ->
                coroutineContext.ensureActive()
                if (preferencesStore.preferences.value.isPaused) {
                    return@withLock BackupRunResult.Paused
                }

                val activeCreds = pairingRepository.credentials.value ?: return@withLock BackupRunResult.NotPaired
                val startState = BackupProgressState(
                    isSyncing = true,
                    currentFileName = item.displayName,
                    currentContentUri = item.contentUri,
                    currentBytesUploaded = item.uploadedBytes,
                    currentFileTotalBytes = item.sizeBytes,
                    completedCount = index,
                    totalCount = total,
                    lastError = lastError,
                )
                _progress.value = startState
                onProgress(startState)

                val outcome = resumableUploader.uploadItem(activeCreds, item) { bytesSent, totalBytes ->
                    val chunkState = _progress.value.copy(
                        currentBytesUploaded = bytesSent,
                        currentFileTotalBytes = totalBytes,
                    )
                    _progress.value = chunkState
                    onProgress(chunkState)
                }

                when (outcome) {
                    is ResumableUploadOutcome.Synced -> uploadedCount += 1
                    is ResumableUploadOutcome.Failed -> {
                        failedCount += 1
                        lastError = outcome.errorMessage
                    }
                }
            }

            if (failedCount == 0) {
                preferencesStore.markScanCompleted(clockMillis(), firstBackupCompleted = true)
            }
            return@withLock BackupRunResult.Completed(uploadedCount = uploadedCount, failedCount = failedCount)
        } finally {
            _progress.value = BackupProgressState(lastError = lastError)
            onProgress(_progress.value)
        }
    }

    private suspend fun deduplicateKnownHashes(
        creds: com.photosync.android.security.PairedPcCredentials,
        queue: List<SyncMediaEntity>,
    ): List<SyncMediaEntity> {
        val hashed = queue.mapNotNull { entity -> entity.sha256?.let { entity to it } }
        if (hashed.isEmpty()) return queue
        val missing = runCatching {
            uploadClient.checkMissingHashes(creds, hashed.map { it.second }.distinct())
        }.getOrNull() ?: return queue

        val skippedIds = mutableSetOf<Long>()
        for ((entity, hash) in hashed) {
            if (hash !in missing) {
                syncRepository.markSynced(entity.mediaStoreId, hash, remoteMediaId = "dedup-$hash")
                skippedIds += entity.mediaStoreId
            }
        }
        return queue.filterNot { it.mediaStoreId in skippedIds }
    }

    private companion object {
        const val BATCH_SIZE = 500
        const val LOCATION_BATCH_SIZE = 150
        const val SMART_BATCH_SIZE = 60
    }
}
