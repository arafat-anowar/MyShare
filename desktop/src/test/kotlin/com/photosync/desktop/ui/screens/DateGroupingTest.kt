package com.photosync.desktop.ui.screens

import com.photosync.desktop.data.LibraryMediaItem
import com.photosync.desktop.model.MediaItemRecord
import org.junit.Test
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneOffset
import java.time.ZonedDateTime
import kotlin.test.assertEquals

class DateGroupingTest {

    private fun itemAt(id: String, date: LocalDate, hour: Int): LibraryMediaItem {
        val millis = ZonedDateTime.of(date.year, date.monthValue, date.dayOfMonth, hour, 0, 0, 0, ZoneOffset.UTC)
            .toInstant().toEpochMilli()
        return LibraryMediaItem(
            record = MediaItemRecord(
                id = id,
                fileName = "$id.jpg",
                relativePath = "$id.jpg",
                mimeType = "image/jpeg",
                sizeBytes = 100L,
                sha256 = "a".repeat(64),
                takenAtMillis = millis,
                modifiedAtMillis = millis,
                deviceId = "dev-1",
                storedFilePath = "C:/Photos/$id.jpg",
                createdAtMillis = millis,
            ),
        )
    }

    @Test
    fun `groups media newest-first with Today, Yesterday, and calendar headers`() {
        val today = LocalDate.of(2026, 12, 17)
        val items = listOf(
            itemAt("old", LocalDate.of(2024, 7, 4), 12),
            itemAt("today1", today, 14),
            itemAt("sameYear", LocalDate.of(2026, 10, 5), 11),
            itemAt("yesterday", today.minusDays(1), 16),
            itemAt("today2", today, 9),
        )

        val groups = DateGrouping.groupByDate(items, zoneId = ZoneOffset.UTC, today = today)
        assertEquals(listOf("Today", "Yesterday", "5 October", "4 July 2024"), groups.map { it.label })
        assertEquals(listOf("today1", "today2"), groups.first().items.map { it.record.id })

        val buckets = DateGrouping.buildTimelineBuckets(groups)
        assertEquals(
            listOf(YearMonth.of(2026, 12), YearMonth.of(2026, 10), YearMonth.of(2024, 7)),
            buckets.map { it.yearMonth },
        )
        assertEquals(listOf(0, 5, 7), buckets.map { it.gridHeaderIndex })
        assertEquals(YearMonth.of(2026, 10), DateGrouping.activeBucketForGridIndex(buckets, 5)?.yearMonth)
        assertEquals(YearMonth.of(2024, 7), DateGrouping.activeBucketForGridIndex(buckets, 8)?.yearMonth)
    }
}
