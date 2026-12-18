package com.veylco.photosync.smart

import com.veylco.photosync.data.SyncMediaEntity
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.max

/**
 * Curated memory story card rendered in CollectionsScreen.
 */
data class MemoryHighlight(
    val id: String,
    val title: String,
    val subtitle: String,
    val badge: String,
    val coverUri: String?,
    val filterKey: String,
    val items: List<SyncMediaEntity>,
)

/**
 * Automatically grouped thematic album without touching MediaStore folders.
 */
data class SmartAlbumItem(
    val id: String,
    val title: String,
    val subtitle: String,
    val coverUri: String?,
    val filterKey: String,
    val items: List<SyncMediaEntity>,
)

/**
 * Generates curated Memories stories and thematic Auto Albums directly from local metadata
 * and V6 smart analysis tags.
 */
object MemoriesGenerator {

    private val monthYearFormatter = DateTimeFormatter.ofPattern("MMMM yyyy", Locale.getDefault())

    fun generateMemories(
        items: List<SyncMediaEntity>,
        nowMillis: Long = System.currentTimeMillis(),
        zoneId: ZoneId = ZoneId.systemDefault(),
    ): List<MemoryHighlight> {
        val clean = items.filter { it.trashedAtMillis == null && !it.isHidden }
        if (clean.isEmpty()) return emptyList()

        val memories = mutableListOf<MemoryHighlight>()

        // 1. Recent Highlights (last 14 days, favoring favorites & sharper shots)
        val fourteenDaysAgo = nowMillis - 14L * 86_400_000L
        val recentBest = clean
            .filter { (it.takenAtMillis ?: it.modifiedAtMillis) >= fourteenDaysAgo }
            .sortedWith(
                compareByDescending<SyncMediaEntity> { it.isFavorite }
                    .thenByDescending { it.blurScore ?: 50f }
                    .thenByDescending { it.takenAtMillis ?: it.modifiedAtMillis },
            )
        if (recentBest.isNotEmpty()) {
            memories += MemoryHighlight(
                id = "mem_recent",
                title = "Recent Highlights",
                subtitle = "${recentBest.size} moments from the past 2 weeks",
                badge = "New",
                coverUri = recentBest.first().contentUri,
                filterKey = "smart_recent",
                items = recentBest,
            )
        }

        // 2. People & Portraits highlight
        val peopleShots = clean.filter {
            it.faceCount > 0 || (it.sceneTags?.contains("people", ignoreCase = true) == true)
        }
        if (peopleShots.size >= 2) {
            memories += MemoryHighlight(
                id = "mem_people",
                title = "Faces & Portraits",
                subtitle = "${peopleShots.size} shots with people",
                badge = "People",
                coverUri = peopleShots.first().contentUri,
                filterKey = "smart_people",
                items = peopleShots,
            )
        }

        // 3. Sunny Outdoors & Landscapes
        val outdoorShots = clean.filter { item ->
            val tags = item.sceneTags.orEmpty().lowercase()
            tags.contains("sky") || tags.contains("nature") || tags.contains("sunset")
        }
        if (outdoorShots.size >= 2) {
            memories += MemoryHighlight(
                id = "mem_outdoors",
                title = "Golden Skies & Nature",
                subtitle = "${outdoorShots.size} outdoor scenes",
                badge = "Scenic",
                coverUri = outdoorShots.first().contentUri,
                filterKey = "smart_outdoors",
                items = outdoorShots,
            )
        }

        // 4. Busiest Month Flashback
        val busiestMonth = clean
            .groupBy { item ->
                val ts = item.takenAtMillis ?: item.modifiedAtMillis
                val zdt = Instant.ofEpochMilli(ts).atZone(zoneId)
                zdt.year * 100 + zdt.monthValue
            }
            .maxByOrNull { (_, group) -> group.size }
        if (busiestMonth != null && busiestMonth.value.size >= 3) {
            val monthItems = busiestMonth.value
            val ts = monthItems.first().takenAtMillis ?: monthItems.first().modifiedAtMillis
            val label = Instant.ofEpochMilli(ts).atZone(zoneId).format(monthYearFormatter)
            memories += MemoryHighlight(
                id = "mem_month_${busiestMonth.key}",
                title = "Spotlight: $label",
                subtitle = "${monthItems.size} photos & videos",
                badge = "Throwback",
                coverUri = monthItems.first().contentUri,
                filterKey = "smart_month_${busiestMonth.key}",
                items = monthItems,
            )
        }

        // 5. Fallback so brand new libraries still get a curated highlight
        if (memories.isEmpty()) {
            val sample = clean.take(max(1, minOf(12, clean.size)))
            memories += MemoryHighlight(
                id = "mem_library",
                title = "Your Story Begins",
                subtitle = "${sample.size} latest items",
                badge = "PhotoSync",
                coverUri = sample.first().contentUri,
                filterKey = "recent",
                items = sample,
            )
        }

        return memories
    }

    fun generateAutoAlbums(items: List<SyncMediaEntity>): List<SmartAlbumItem> {
        val clean = items.filter { it.trashedAtMillis == null && !it.isHidden }
        if (clean.isEmpty()) return emptyList()

        val albums = mutableListOf<SmartAlbumItem>()

        fun addIfNotEmpty(id: String, title: String, filterKey: String, matched: List<SyncMediaEntity>) {
            if (matched.isNotEmpty()) {
                albums += SmartAlbumItem(
                    id = id,
                    title = title,
                    subtitle = "${matched.size} items",
                    coverUri = matched.first().contentUri,
                    filterKey = filterKey,
                    items = matched,
                )
            }
        }

        addIfNotEmpty(
            id = "auto_docs",
            title = "Documents & Text",
            filterKey = "smart_docs",
            matched = clean.filter { item ->
                val tags = item.sceneTags.orEmpty().lowercase()
                !item.ocrText.isNullOrBlank() || tags.contains("document") || tags.contains("screenshot")
            },
        )
        addIfNotEmpty(
            id = "auto_people",
            title = "People & Portraits",
            filterKey = "smart_people",
            matched = clean.filter { it.faceCount > 0 || it.sceneTags.orEmpty().contains("people", ignoreCase = true) },
        )
        addIfNotEmpty(
            id = "auto_scenic",
            title = "Nature & Skies",
            filterKey = "smart_outdoors",
            matched = clean.filter { item ->
                val tags = item.sceneTags.orEmpty().lowercase()
                tags.contains("sky") || tags.contains("nature") || tags.contains("sunset")
            },
        )
        addIfNotEmpty(
            id = "auto_night",
            title = "Night & Warm Glow",
            filterKey = "smart_night",
            matched = clean.filter { item ->
                val tags = item.sceneTags.orEmpty().lowercase()
                tags.contains("night") || tags.contains("warm")
            },
        )
        addIfNotEmpty(
            id = "auto_studio",
            title = "Studio Edits & AI",
            filterKey = "smart_studio",
            matched = clean.filter { item ->
                val path = item.relativePath.orEmpty().lowercase()
                val name = item.displayName.lowercase()
                path.contains("photosync edits") || name.contains("_edit_") || name.contains("_ai_")
            },
        )

        return albums
    }
}
