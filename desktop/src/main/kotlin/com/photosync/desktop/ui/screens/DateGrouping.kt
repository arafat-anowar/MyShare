package com.photosync.desktop.ui.screens

import com.photosync.desktop.data.LibraryMediaItem
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

data class MediaDateGroup(
    val date: LocalDate,
    val label: String,
    val items: List<LibraryMediaItem>,
)

object DateGrouping {

    private val SAME_YEAR_FORMAT = DateTimeFormatter.ofPattern("d MMMM", Locale.US)
    private val OTHER_YEAR_FORMAT = DateTimeFormatter.ofPattern("d MMMM yyyy", Locale.US)

    fun formatDateHeader(date: LocalDate, today: LocalDate): String = when (date) {
        today -> "Today"
        today.minusDays(1) -> "Yesterday"
        else -> if (date.year == today.year) {
            date.format(SAME_YEAR_FORMAT)
        } else {
            date.format(OTHER_YEAR_FORMAT)
        }
    }

    fun groupByDate(
        items: List<LibraryMediaItem>,
        zoneId: ZoneId = ZoneId.systemDefault(),
        today: LocalDate = LocalDate.now(zoneId),
    ): List<MediaDateGroup> {
        if (items.isEmpty()) return emptyList()
        val sorted = items.sortedByDescending { it.effectiveTimestampMillis }
        val grouped = LinkedHashMap<LocalDate, MutableList<LibraryMediaItem>>()
        for (item in sorted) {
            val localDate = Instant.ofEpochMilli(item.effectiveTimestampMillis)
                .atZone(zoneId)
                .toLocalDate()
            grouped.getOrPut(localDate) { mutableListOf() }.add(item)
        }
        return grouped.entries.map { (date, groupItems) ->
            MediaDateGroup(
                date = date,
                label = formatDateHeader(date, today),
                items = groupItems,
            )
        }
    }
}
