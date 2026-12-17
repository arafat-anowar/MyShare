package com.photosync.android.ui.home

import com.photosync.android.data.SyncMediaEntity
import com.photosync.android.data.SyncStatus
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

data class DateGroup(
    val date: LocalDate,
    val title: String,
    val syncedCount: Int,
    val totalCount: Int,
    val items: List<SyncMediaEntity>,
)

object DateGrouping {
    private val sameYearFormatter = DateTimeFormatter.ofPattern("d MMMM", Locale.getDefault())
    private val otherYearFormatter = DateTimeFormatter.ofPattern("d MMMM yyyy", Locale.getDefault())

    fun groupByDate(
        items: List<SyncMediaEntity>,
        zoneId: ZoneId = ZoneId.systemDefault(),
        currentYear: Int = LocalDate.now(zoneId).year,
    ): List<DateGroup> {
        if (items.isEmpty()) return emptyList()
        val grouped = items.groupBy { item ->
            val millis = item.takenAtMillis?.takeIf { it > 0L } ?: item.modifiedAtMillis
            Instant.ofEpochMilli(millis).atZone(zoneId).toLocalDate()
        }
        return grouped.entries
            .sortedByDescending { it.key }
            .map { (date, dayItems) ->
                val title = if (date.year == currentYear) {
                    date.format(sameYearFormatter)
                } else {
                    date.format(otherYearFormatter)
                }
                DateGroup(
                    date = date,
                    title = title,
                    syncedCount = dayItems.count { it.syncStatus == SyncStatus.SYNCED },
                    totalCount = dayItems.size,
                    items = dayItems,
                )
            }
    }
}
