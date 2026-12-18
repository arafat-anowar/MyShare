package com.photosync.desktop.smart

import com.photosync.desktop.data.LibraryMediaItem
import com.photosync.desktop.data.SmartMediaIndexRecord
import java.time.Instant
import java.time.ZoneId
import kotlin.math.max

data class SmartAutoAlbum(
    val category: String,
    val title: String,
    val subtitle: String,
    val items: List<LibraryMediaItem>,
)

data class MemoryCollection(
    val id: String,
    val title: String,
    val subtitle: String,
    val badge: String,
    val items: List<LibraryMediaItem>,
)

data class SmartGallerySnapshot(
    val indexedCount: Int = 0,
    val autoAlbums: List<SmartAutoAlbum> = emptyList(),
    val faceGroups: List<FaceClusterGroup> = emptyList(),
    val duplicateGroups: List<DuplicateGroup> = emptyList(),
    val blurryItems: List<LibraryMediaItem> = emptyList(),
    val ocrItems: List<LibraryMediaItem> = emptyList(),
    val memories: List<MemoryCollection> = emptyList(),
)

/**
 * Builds Smart Gallery derived collections: Auto Albums, People/Faces, Duplicate & Blurry
 * cleanup suggestions, OCR text items, and On This Day / Highlights Memories.
 */
object SmartGalleryCollections {

    private val CATEGORY_META: Map<String, Pair<String, String>> = mapOf(
        "Portraits" to ("People & Portraits" to "Detected faces and portraits"),
        "Nature" to ("Nature & Outdoors" to "Skies, sunsets, and scenery"),
        "Documents" to ("Documents & Notes" to "Receipts, scans, and text pages"),
        "Screenshots" to ("Screenshots" to "Captured screen grabs"),
        "Night" to ("Night & Low Light" to "Evening and dimly lit shots"),
        "General" to ("Everyday Shots" to "General library photos"),
    )

    fun buildSnapshot(
        items: List<LibraryMediaItem>,
        indexes: List<SmartMediaIndexRecord>,
        nowMillis: Long = System.currentTimeMillis(),
        zoneId: ZoneId = ZoneId.systemDefault(),
    ): SmartGallerySnapshot {
        val byId = indexes.associateBy { it.mediaId }
        val imageItems = items.filter { !it.isVideo }
        val indexedImages = imageItems.filter { it.record.id in byId }

        val autoAlbums = buildAutoAlbums(indexedImages, byId)
        val faceGroups = SmartPhotoAnalyzer.buildFaceGroups(
            indexedImages.mapNotNull { byId[it.record.id] },
        )
        val duplicateGroups = SmartPhotoAnalyzer.findNearDuplicates(indexedImages, byId)
        val blurryItems = indexedImages.filter { byId[it.record.id]?.isBlurry == true }
            .sortedBy { byId[it.record.id]?.blurScore ?: 0f }
        val ocrItems = indexedImages.filter { !byId[it.record.id]?.ocrText.isNullOrBlank() }
        val memories = buildMemories(items, byId, nowMillis, zoneId)

        return SmartGallerySnapshot(
            indexedCount = indexedImages.size,
            autoAlbums = autoAlbums,
            faceGroups = faceGroups,
            duplicateGroups = duplicateGroups,
            blurryItems = blurryItems,
            ocrItems = ocrItems,
            memories = memories,
        )
    }

    fun buildAutoAlbums(
        items: List<LibraryMediaItem>,
        indexesById: Map<String, SmartMediaIndexRecord>,
    ): List<SmartAutoAlbum> {
        if (items.isEmpty()) return emptyList()
        return items
            .mapNotNull { item -> indexesById[item.record.id]?.let { idx -> idx.autoCategory to item } }
            .groupBy({ it.first }, { it.second })
            .entries
            .sortedByDescending { it.value.size }
            .map { (category, members) ->
                val (title, subtitle) = CATEGORY_META[category] ?: (category to "Auto-grouped $category items")
                SmartAutoAlbum(
                    category = category,
                    title = title,
                    subtitle = subtitle,
                    items = members,
                )
            }
    }

    fun buildMemories(
        items: List<LibraryMediaItem>,
        indexesById: Map<String, SmartMediaIndexRecord>,
        nowMillis: Long = System.currentTimeMillis(),
        zoneId: ZoneId = ZoneId.systemDefault(),
    ): List<MemoryCollection> {
        if (items.isEmpty()) return emptyList()
        val today = Instant.ofEpochMilli(nowMillis).atZone(zoneId).toLocalDate()
        val out = mutableListOf<MemoryCollection>()

        val datedItems = items.map { item ->
            val date = Instant.ofEpochMilli(item.effectiveTimestampMillis).atZone(zoneId).toLocalDate()
            item to date
        }

        // 1. "On This Day" memories across prior years
        val onThisDayByYear = datedItems
            .filter { (_, date) ->
                date.month == today.month &&
                    date.dayOfMonth == today.dayOfMonth &&
                    date.year < today.year
            }
            .groupBy { it.second.year }
            .toSortedMap(compareByDescending { it })

        onThisDayByYear.forEach { (year, pairs) ->
            val yearsAgo = max(1, today.year - year)
            val label = if (yearsAgo == 1) "1 Year Ago" else "$yearsAgo Years Ago"
            out.add(
                MemoryCollection(
                    id = "on_this_day_$year",
                    title = "$label · ${today.month.name.lowercase().replaceFirstChar { it.uppercase() }} ${today.dayOfMonth}",
                    subtitle = "${pairs.size} photo(s) from $year",
                    badge = "On This Day",
                    items = pairs.map { it.first },
                ),
            )
        }

        // 2. Favorite & Sharp Highlights
        val sharpHighlights = items
            .filter { !it.isVideo }
            .filter { item ->
                val idx = indexesById[item.record.id]
                item.isFavorite || (idx != null && !idx.isBlurry && idx.blurScore >= SmartPhotoAnalyzer.BLUR_THRESHOLD)
            }
            .sortedWith(
                compareByDescending<LibraryMediaItem> { it.isFavorite }
                    .thenByDescending { indexesById[it.record.id]?.blurScore ?: 0f }
                    .thenByDescending { it.effectiveTimestampMillis },
            )
            .take(16)

        if (sharpHighlights.size >= 2) {
            out.add(
                MemoryCollection(
                    id = "highlights_sharp",
                    title = "Best Highlights",
                    subtitle = "${sharpHighlights.size} favorite & sharpest moments",
                    badge = "Highlights",
                    items = sharpHighlights,
                ),
            )
        }

        // 3. Past Year in Review
        datedItems
            .filter { (_, date) -> date.year < today.year }
            .groupBy { it.second.year }
            .toSortedMap(compareByDescending { it })
            .entries
            .take(2)
            .forEach { (year, pairs) ->
                if (pairs.size >= 2) {
                    out.add(
                        MemoryCollection(
                            id = "year_review_$year",
                            title = "$year Rewind",
                            subtitle = "${pairs.size} memories from $year",
                            badge = "Rewind",
                            items = pairs.map { it.first },
                        ),
                    )
                }
            }

        return out
    }
}
