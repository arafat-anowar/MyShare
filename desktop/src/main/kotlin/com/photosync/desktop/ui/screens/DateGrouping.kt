package com.photosync.desktop.ui.screens

import com.photosync.desktop.data.LibraryMediaItem
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

data class MediaDateGroup(
    val date: LocalDate,
    val label: String,
    val items: List<LibraryMediaItem>,
)

data class TimelineBucket(
    val yearMonth: YearMonth,
    val shortLabel: String,
    val fullLabel: String,
    val gridHeaderIndex: Int,
    val itemCount: Int,
)

object DateGrouping {

    private val SAME_YEAR_FORMAT = DateTimeFormatter.ofPattern("d MMMM", Locale.US)
    private val OTHER_YEAR_FORMAT = DateTimeFormatter.ofPattern("d MMMM yyyy", Locale.US)
    private val MONTH_SHORT_FORMAT = DateTimeFormatter.ofPattern("MMM yy", Locale.US)
    private val MONTH_FULL_FORMAT = DateTimeFormatter.ofPattern("MMMM yyyy", Locale.US)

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

    /**
     * Maps each distinct YearMonth in [groups] to the LazyVerticalGrid item index
     * of its first date header (`+1` per header + `group.items.size` per group).
     */
    fun buildTimelineBuckets(groups: List<MediaDateGroup>): List<TimelineBucket> {
        if (groups.isEmpty()) return emptyList()
        val buckets = mutableListOf<TimelineBucket>()
        var currentMonth: YearMonth? = null
        var firstIndex = 0
        var count = 0
        var runningGridIndex = 0

        for (group in groups) {
            val ym = YearMonth.from(group.date)
            if (currentMonth == null) {
                currentMonth = ym
                firstIndex = runningGridIndex
                count = group.items.size
            } else if (ym == currentMonth) {
                count += group.items.size
            } else {
                buckets.add(createBucket(currentMonth, firstIndex, count))
                currentMonth = ym
                firstIndex = runningGridIndex
                count = group.items.size
            }
            runningGridIndex += 1 + group.items.size
        }
        if (currentMonth != null) {
            buckets.add(createBucket(currentMonth, firstIndex, count))
        }
        return buckets
    }

    fun activeBucketForGridIndex(
        buckets: List<TimelineBucket>,
        firstVisibleItemIndex: Int,
    ): TimelineBucket? {
        if (buckets.isEmpty()) return null
        return buckets.lastOrNull { it.gridHeaderIndex <= firstVisibleItemIndex } ?: buckets.first()
    }

    private fun createBucket(ym: YearMonth, index: Int, count: Int): TimelineBucket = TimelineBucket(
        yearMonth = ym,
        shortLabel = ym.format(MONTH_SHORT_FORMAT),
        fullLabel = ym.format(MONTH_FULL_FORMAT),
        gridHeaderIndex = index,
        itemCount = count,
    )
}
