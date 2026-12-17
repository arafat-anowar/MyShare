package com.photosync.android.ui.home

import com.photosync.android.data.SyncMediaEntity
import com.photosync.android.data.SyncStatus
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneOffset

class DateGroupingTest {

    @Test
    fun `groups media newest date first and tracks synced counts`() {
        val dec17Morning = LocalDate.of(2026, 12, 17).atTime(9, 0).toInstant(ZoneOffset.UTC).toEpochMilli()
        val dec17Evening = LocalDate.of(2026, 12, 17).atTime(18, 0).toInstant(ZoneOffset.UTC).toEpochMilli()
        val dec15 = LocalDate.of(2025, 12, 15).atTime(12, 0).toInstant(ZoneOffset.UTC).toEpochMilli()

        val items = listOf(
            sample(1L, dec17Evening, SyncStatus.SYNCED),
            sample(2L, dec17Morning, SyncStatus.PENDING),
            sample(3L, dec15, SyncStatus.SYNCED),
        )

        val groups = DateGrouping.groupByDate(
            items = items,
            zoneId = ZoneOffset.UTC,
            currentYear = 2026,
        )

        assertEquals(2, groups.size)
        assertEquals("17 December", groups[0].title)
        assertEquals(2, groups[0].totalCount)
        assertEquals(1, groups[0].syncedCount)

        assertEquals("15 December 2025", groups[1].title)
        assertEquals(1, groups[1].syncedCount)
    }

    @Test
    fun `formatDisplayTitle formats Today Yesterday and compact dates`() {
        val today = LocalDate.of(2026, 12, 17)
        assertEquals("Today", DateGrouping.formatDisplayTitle(today, today))
        assertEquals("Yesterday", DateGrouping.formatDisplayTitle(today.minusDays(1), today))
        val mayDate = DateGrouping.formatDisplayTitle(LocalDate.of(2026, 5, 12), today)
        assertEquals(true, mayDate.contains("12"))
        assertEquals("15 December 2025", DateGrouping.formatDisplayTitle(LocalDate.of(2025, 12, 15), today))
    }

    private fun sample(id: Long, millis: Long, status: SyncStatus) = SyncMediaEntity(
        mediaStoreId = id,
        contentUri = "content://media/$id",
        displayName = "IMG_$id.jpg",
        albumName = "Camera",
        mimeType = "image/jpeg",
        sizeBytes = 1024L,
        takenAtMillis = millis,
        modifiedAtMillis = millis,
        syncStatus = status,
    )
}
