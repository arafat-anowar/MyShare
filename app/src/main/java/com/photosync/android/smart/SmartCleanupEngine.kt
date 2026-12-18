package com.photosync.android.smart

import com.photosync.android.data.SyncMediaEntity
import com.photosync.android.data.SyncStatus

/**
 * Resolution metadata for ranking duplicate image quality accurately.
 */
data class PhotoQualityInfo(
    val width: Int,
    val height: Int,
) {
    val pixels: Long get() = width.toLong().coerceAtLeast(0L) * height.toLong().coerceAtLeast(0L)
}

/**
 * A cluster of identical or visually near-duplicate photos with a suggested highest-quality keep candidate.
 */
data class DuplicateGroup(
    val groupId: String,
    val reason: String,
    val items: List<SyncMediaEntity>,
    val suggestedKeepId: Long,
    val potentialSavingsBytes: Long,
)

/**
 * Detects duplicate / near-duplicate sets and blurry shots for safe local cleanup.
 */
object SmartCleanupEngine {

    fun findDuplicateGroups(
        items: List<SyncMediaEntity>,
        maxHammingDistance: Int = 6,
        qualityByMediaId: Map<Long, PhotoQualityInfo> = emptyMap(),
    ): List<DuplicateGroup> {
        val photos = items.filter { !it.isVideo && it.trashedAtMillis == null && !it.isHidden }
        if (photos.size < 2) return emptyList()

        val assignedIds = HashSet<Long>()
        val groups = mutableListOf<DuplicateGroup>()

        // 1. Exact SHA-256 duplicates first
        photos.filter { !it.sha256.isNullOrBlank() }
            .groupBy { it.sha256!!.lowercase() }
            .values
            .filter { it.size > 1 }
            .forEachIndexed { idx, bucket ->
                val sorted = sortBestFirst(bucket, qualityByMediaId)
                val keep = sorted.first()
                sorted.forEach { assignedIds += it.mediaStoreId }
                val savings = sorted.drop(1).sumOf { it.sizeBytes.coerceAtLeast(0L) }
                groups += DuplicateGroup(
                    groupId = "sha_${idx}_${keep.mediaStoreId}",
                    reason = "Exact duplicate (${sorted.size})",
                    items = sorted,
                    suggestedKeepId = keep.mediaStoreId,
                    potentialSavingsBytes = savings,
                )
            }

        // 2. Perceptual dHash near-duplicates among remaining photos
        val remaining = photos.filter { it.mediaStoreId !in assignedIds && !it.perceptualHash.isNullOrBlank() }
        val visited = HashSet<Long>()
        var nearIdx = 0
        for (i in remaining.indices) {
            val anchor = remaining[i]
            if (anchor.mediaStoreId in visited) continue
            val anchorHash = anchor.perceptualHash ?: continue
            val cluster = mutableListOf(anchor)
            visited += anchor.mediaStoreId

            for (j in i + 1 until remaining.size) {
                val candidate = remaining[j]
                if (candidate.mediaStoreId in visited) continue
                val dist = SmartMediaAnalyzer.hammingDistanceHex(anchorHash, candidate.perceptualHash)
                if (dist <= maxHammingDistance) {
                    cluster += candidate
                    visited += candidate.mediaStoreId
                }
            }
            if (cluster.size > 1) {
                val sorted = sortBestFirst(cluster, qualityByMediaId)
                val keep = sorted.first()
                val savings = sorted.drop(1).sumOf { it.sizeBytes.coerceAtLeast(0L) }
                groups += DuplicateGroup(
                    groupId = "dhash_${nearIdx++}_${keep.mediaStoreId}",
                    reason = "Similar shots (${sorted.size})",
                    items = sorted,
                    suggestedKeepId = keep.mediaStoreId,
                    potentialSavingsBytes = savings,
                )
            }
        }

        return groups.sortedByDescending { it.potentialSavingsBytes }
    }

    fun findBlurryPhotos(
        items: List<SyncMediaEntity>,
        threshold: Float = SmartMediaAnalyzer.DEFAULT_BLUR_THRESHOLD,
    ): List<SyncMediaEntity> =
        items.filter { item ->
            !item.isVideo &&
                item.trashedAtMillis == null &&
                !item.isHidden &&
                item.smartIndexed &&
                item.blurScore != null &&
                item.blurScore < threshold
        }.sortedBy { it.blurScore ?: Float.MAX_VALUE }

    /**
     * Ranks candidates highest-quality first:
     * 1) Higher pixel resolution (megapixels),
     * 2) Meaningfully higher file quality / bitrate tier (~400KB buckets),
     * 3) User favorite,
     * 4) Higher sharpness (blurScore),
     * 5) Synced copy & exact byte size.
     */
    private fun sortBestFirst(
        bucket: List<SyncMediaEntity>,
        qualityByMediaId: Map<Long, PhotoQualityInfo>,
    ): List<SyncMediaEntity> =
        bucket.sortedWith(
            compareByDescending<SyncMediaEntity> { qualityByMediaId[it.mediaStoreId]?.pixels ?: 0L }
                .thenByDescending { it.sizeBytes.coerceAtLeast(0L) / 400_000L }
                .thenByDescending { it.isFavorite }
                .thenByDescending { it.blurScore ?: 0f }
                .thenByDescending { it.syncStatus == SyncStatus.SYNCED }
                .thenByDescending { it.sizeBytes }
                .thenByDescending { it.takenAtMillis ?: it.modifiedAtMillis },
        )
}
