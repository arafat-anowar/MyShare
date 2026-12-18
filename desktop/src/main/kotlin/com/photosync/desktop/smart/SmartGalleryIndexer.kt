package com.photosync.desktop.smart

import com.photosync.desktop.data.LibraryMediaItem
import com.photosync.desktop.data.MediaRepository
import com.photosync.desktop.data.SmartMediaIndexRecord
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.util.Locale

data class SmartIndexProgress(
    val isRunning: Boolean = false,
    val indexedCount: Int = 0,
    val totalCount: Int = 0,
    val lastCompletedAtMillis: Long? = null,
)

data class SmartIndexSummary(
    val totalPhotos: Int,
    val newlyIndexed: Int,
    val cachedCount: Int,
)

/**
 * Incrementally indexes library photos in the background on PC and assigns consistent
 * local face cluster IDs across all indexed items.
 */
class SmartGalleryIndexer(
    private val mediaRepository: MediaRepository,
) {
    private val mutex = Mutex()
    private val _progress = MutableStateFlow(SmartIndexProgress())
    val progress: StateFlow<SmartIndexProgress> = _progress.asStateFlow()

    fun startAutoIndexing(
        scope: CoroutineScope,
        itemsFlow: Flow<List<LibraryMediaItem>>,
    ): Job = scope.launch(Dispatchers.IO) {
        itemsFlow.collect { items ->
            indexLibrary(items, forceReindex = false)
        }
    }

    suspend fun indexLibrary(
        items: List<LibraryMediaItem>,
        forceReindex: Boolean = false,
    ): SmartIndexSummary = mutex.withLock {
        val imageItems = items.filter { !it.isVideo }
        if (imageItems.isEmpty()) {
            _progress.value = SmartIndexProgress(
                isRunning = false,
                indexedCount = 0,
                totalCount = 0,
                lastCompletedAtMillis = System.currentTimeMillis(),
            )
            return@withLock SmartIndexSummary(totalPhotos = 0, newlyIndexed = 0, cachedCount = 0)
        }

        val existingById = mediaRepository.listSmartIndex().associateBy { it.mediaId }
        val toAnalyze = mutableListOf<LibraryMediaItem>()
        val upToDate = mutableListOf<SmartMediaIndexRecord>()

        for (item in imageItems) {
            val existing = existingById[item.record.id]
            val shaLower = item.record.sha256.lowercase(Locale.US)
            if (!forceReindex && existing != null && existing.contentSha256.equals(shaLower, ignoreCase = true)) {
                upToDate.add(existing)
            } else {
                toAnalyze.add(item)
            }
        }

        if (toAnalyze.isEmpty()) {
            _progress.value = SmartIndexProgress(
                isRunning = false,
                indexedCount = upToDate.size,
                totalCount = imageItems.size,
                lastCompletedAtMillis = System.currentTimeMillis(),
            )
            return@withLock SmartIndexSummary(
                totalPhotos = imageItems.size,
                newlyIndexed = 0,
                cachedCount = upToDate.size,
            )
        }

        _progress.value = SmartIndexProgress(
            isRunning = true,
            indexedCount = upToDate.size,
            totalCount = imageItems.size,
            lastCompletedAtMillis = _progress.value.lastCompletedAtMillis,
        )

        val analyzed = mutableListOf<SmartMediaIndexRecord>()
        toAnalyze.forEachIndexed { idx, item ->
            val rec = SmartPhotoAnalyzer.analyzeFile(item)
            if (rec != null) {
                analyzed.add(rec)
            }
            _progress.value = _progress.value.copy(
                indexedCount = upToDate.size + idx + 1,
            )
        }

        val combined = SmartPhotoAnalyzer.assignFaceClusters(upToDate + analyzed)
        val analyzedIds = analyzed.map { it.mediaId }.toSet()
        for (record in combined) {
            if (record.mediaId in analyzedIds || existingById[record.mediaId]?.faceClusterId != record.faceClusterId) {
                mediaRepository.upsertSmartIndex(record)
            }
        }

        _progress.value = SmartIndexProgress(
            isRunning = false,
            indexedCount = imageItems.size,
            totalCount = imageItems.size,
            lastCompletedAtMillis = System.currentTimeMillis(),
        )
        SmartIndexSummary(
            totalPhotos = imageItems.size,
            newlyIndexed = analyzed.size,
            cachedCount = upToDate.size,
        )
    }
}
