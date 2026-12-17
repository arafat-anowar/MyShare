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

enum class SmartCategoryFilter(val label: String) {
    ALL("Everything"),
    DOCUMENTS("Documents & Text"),
    PEOPLE("People"),
    SCENIC("Scenic & Sky"),
    STUDIO("Studio Edits"),
    BLURRY("Blurry"),
}

data class MediaSearchQuery(
    val text: String = "",
    val typeFilter: MediaTypeFilter = MediaTypeFilter.ALL,
    val dateRange: DateRangeFilter = DateRangeFilter.ANYTIME,
    val smartCategory: SmartCategoryFilter = SmartCategoryFilter.ALL,
    val albumName: String? = null,
    val syncStatus: SyncStatus? = null,
) {
    val hasActiveCriteria: Boolean
        get() = text.isNotBlank() ||
            typeFilter != MediaTypeFilter.ALL ||
            dateRange != DateRangeFilter.ANYTIME ||
            smartCategory != SmartCategoryFilter.ALL ||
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
        personLabelsByMediaId: Map<Long, List<String>> = emptyMap(),
    ): List<SyncMediaEntity> {
        if (items.isEmpty()) return emptyList()
        val tokens = query.text
            .trim()
            .lowercase(Locale.getDefault())
            .split(Regex("\\s+"))
            .filter { it.isNotEmpty() }

        return items.filter { item ->
            matchesType(item, query.typeFilter) &&
                matchesSmartCategory(item, query.smartCategory) &&
                matchesAlbum(item, query.albumName) &&
                matchesSyncStatus(item, query.syncStatus) &&
                matchesDateRange(item, query.dateRange, today, zoneId) &&
                matchesTokens(item, tokens, zoneId, personLabelsByMediaId)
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

    private fun matchesSmartCategory(item: SyncMediaEntity, category: SmartCategoryFilter): Boolean {
        val tags = item.sceneTags.orEmpty().lowercase(Locale.getDefault())
        return when (category) {
            SmartCategoryFilter.ALL -> true
            SmartCategoryFilter.DOCUMENTS ->
                !item.ocrText.isNullOrBlank() || tags.contains("document") || tags.contains("screenshot")
            SmartCategoryFilter.PEOPLE ->
                item.faceCount > 0 || tags.contains("people")
            SmartCategoryFilter.SCENIC ->
                tags.contains("sky") || tags.contains("nature") || tags.contains("sunset")
            SmartCategoryFilter.STUDIO ->
                tags.contains("studio") || item.displayName.contains("_edit_") || item.displayName.contains("_ai_")
            SmartCategoryFilter.BLURRY ->
                item.smartIndexed && !item.isVideo && item.blurScore != null &&
                    item.blurScore < com.photosync.android.smart.SmartMediaAnalyzer.DEFAULT_BLUR_THRESHOLD
        }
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
        personLabelsByMediaId: Map<Long, List<String>>,
    ): Boolean {
        if (tokens.isEmpty()) return true
        val itemDate = itemLocalDate(item, zoneId)
        val dateText = itemDate.format(monthYearFormatter)
        val kindTag = if (item.isVideo) "video" else "photo"
        val personNames = personLabelsByMediaId[item.mediaStoreId].orEmpty().joinToString(" ")
        val faceKeywords = if (item.faceCount > 0) "face faces person people portrait" else ""
        val searchable = buildString {
            append(item.displayName).append(' ')
            append(item.albumName).append(' ')
            append(item.relativePath.orEmpty()).append(' ')
            append(item.mimeType).append(' ')
            append(dateText).append(' ')
            append(kindTag).append(' ')
            append(item.sceneTags.orEmpty()).append(' ')
            append(item.ocrText.orEmpty()).append(' ')
            append(faceKeywords).append(' ')
            append(personNames)
        }.lowercase(Locale.getDefault())

        return tokens.all { token -> searchable.contains(token) }
    }

    private fun itemLocalDate(item: SyncMediaEntity, zoneId: ZoneId): LocalDate {
        val millis = item.takenAtMillis?.takeIf { it > 0L } ?: item.modifiedAtMillis
        return Instant.ofEpochMilli(millis).atZone(zoneId).toLocalDate()
    }
}
