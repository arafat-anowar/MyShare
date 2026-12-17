package com.photosync.android.search

import com.photosync.android.data.SyncMediaEntity
import com.photosync.android.data.SyncStatus
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

enum class MediaTypeFilter(val label: String) {
    ALL("All"),
    PHOTOS("Photos"),
    VIDEOS("Videos"),
}

enum class DateRangeFilter(val label: String) {
    ANYTIME("Anytime"),
    TODAY("Today"),
    THIS_WEEK("Last 7 days"),
    THIS_MONTH("Last 30 days"),
}

data class MediaSearchQuery(
    val text: String = "",
    val typeFilter: MediaTypeFilter = MediaTypeFilter.ALL,
    val dateRange: DateRangeFilter = DateRangeFilter.ANYTIME,
    val albumName: String? = null,
    val syncStatus: SyncStatus? = null,
) {
    val hasActiveCriteria: Boolean
        get() = text.isNotBlank() ||
            typeFilter != MediaTypeFilter.ALL ||
            dateRange != DateRangeFilter.ANYTIME ||
            !albumName.isNullOrBlank() ||
            syncStatus != null
}

/**
 * Pure filter engine matching library text queries (filename, album, path, date keywords),
 * media type, date range, album, and sync status.
 */
object MediaSearchEngine {
    private val monthYearFormatter = DateTimeFormatter.ofPattern("MMMM yyyy d MMM", Locale.ENGLISH)

    fun filter(
        items: List<SyncMediaEntity>,
        query: MediaSearchQuery,
        today: LocalDate = LocalDate.now(),
        zoneId: ZoneId = ZoneId.systemDefault(),
    ): List<SyncMediaEntity> {
        if (items.isEmpty()) return emptyList()
        val tokens = query.text
            .trim()
            .lowercase(Locale.getDefault())
            .split(Regex("\\s+"))
            .filter { it.isNotEmpty() }

        return items.filter { item ->
            matchesType(item, query.typeFilter) &&
                matchesAlbum(item, query.albumName) &&
                matchesSyncStatus(item, query.syncStatus) &&
                matchesDateRange(item, query.dateRange, today, zoneId) &&
                matchesTokens(item, tokens, zoneId)
        }
    }

    fun extractTopAlbums(items: List<SyncMediaEntity>, limit: Int = 8): List<String> =
        items.groupingBy { it.albumName }
            .eachCount()
            .entries
            .sortedByDescending { it.value }
            .take(limit)
            .map { it.key }

    private fun matchesType(item: SyncMediaEntity, filter: MediaTypeFilter): Boolean = when (filter) {
        MediaTypeFilter.ALL -> true
        MediaTypeFilter.PHOTOS -> !item.isVideo
        MediaTypeFilter.VIDEOS -> item.isVideo
    }

    private fun matchesAlbum(item: SyncMediaEntity, albumName: String?): Boolean =
        albumName.isNullOrBlank() || item.albumName.equals(albumName, ignoreCase = true)

    private fun matchesSyncStatus(item: SyncMediaEntity, status: SyncStatus?): Boolean =
        status == null || item.syncStatus == status

    private fun matchesDateRange(
        item: SyncMediaEntity,
        range: DateRangeFilter,
        today: LocalDate,
        zoneId: ZoneId,
    ): Boolean {
        if (range == DateRangeFilter.ANYTIME) return true
        val itemDate = itemLocalDate(item, zoneId)
        val minDate = when (range) {
            DateRangeFilter.ANYTIME -> LocalDate.MIN
            DateRangeFilter.TODAY -> today
            DateRangeFilter.THIS_WEEK -> today.minusDays(6)
            DateRangeFilter.THIS_MONTH -> today.minusDays(29)
        }
        return !itemDate.isBefore(minDate) && !itemDate.isAfter(today)
    }

    private fun matchesTokens(
        item: SyncMediaEntity,
        tokens: List<String>,
        zoneId: ZoneId,
    ): Boolean {
        if (tokens.isEmpty()) return true
        val itemDate = itemLocalDate(item, zoneId)
        val dateText = itemDate.format(monthYearFormatter)
        val kindTag = if (item.isVideo) "video" else "photo"
        val searchable = buildString {
            append(item.displayName).append(' ')
            append(item.albumName).append(' ')
            append(item.relativePath.orEmpty()).append(' ')
            append(item.mimeType).append(' ')
            append(dateText).append(' ')
            append(kindTag)
        }.lowercase(Locale.getDefault())

        return tokens.all { token -> searchable.contains(token) }
    }

    private fun itemLocalDate(item: SyncMediaEntity, zoneId: ZoneId): LocalDate {
        val millis = item.takenAtMillis?.takeIf { it > 0L } ?: item.modifiedAtMillis
        return Instant.ofEpochMilli(millis).atZone(zoneId).toLocalDate()
    }
}
