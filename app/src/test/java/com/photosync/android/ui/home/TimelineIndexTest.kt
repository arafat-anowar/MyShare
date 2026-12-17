package com.photosync.android.ui.home

import com.photosync.android.data.SyncMediaEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDate
import java.time.YearMonth

class TimelineIndexTest {

    @Test
    fun `builds accurate month anchors with LazyVerticalGrid header offsets`() {
        val groups = listOf(
            DateGroup(
                date = LocalDate.of(2026, 12, 17),
                title = "17 December",
                syncedCount = 1,
                totalCount = 3,
                items = listOf(sample(1L), sample(2L), sample(3L)),
            ),
            DateGroup(
                date = LocalDate.of(2026, 12, 5),
                title = "5 December",
                syncedCount = 0,
                totalCount = 2,
                items = listOf(sample(4L), sample(5L)),
            ),
            DateGroup(
                date = LocalDate.of(2026, 11, 20),
                title = "20 November",
                syncedCount = 1,
                totalCount = 4,
                items = listOf(sample(6L), sample(7L), sample(8L), sample(9L)),
            ),
            DateGroup(
                date = LocalDate.of(2025, 6, 10),
                title = "10 June 2025",
                syncedCount = 1,
                totalCount = 1,
                items = listOf(sample(10L)),
            ),
        )

        val anchors = TimelineIndex.buildMonthAnchors(groups)
        assertEquals(3, anchors.size)

        // Dec 2026 starts at index 0, spanning 1+3 + 1+2 = 7 grid items (5 photos)
        assertEquals(YearMonth.of(2026, 12), anchors[0].yearMonth)
        assertEquals(0, anchors[0].firstItemIndex)
        assertEquals(5, anchors[0].itemCount)

        // Nov 2026 starts at index 7 (after Dec's 2 sticky headers + 5 photos)
        assertEquals(YearMonth.of(2026, 11), anchors[1].yearMonth)
        assertEquals(7, anchors[1].firstItemIndex)
        assertEquals(4, anchors[1].itemCount)

        // Jun 2025 starts at index 12 (7 + 1 header + 4 photos)
        assertEquals(YearMonth.of(2025, 6), anchors[2].yearMonth)
        assertEquals(12, anchors[2].firstItemIndex)
        assertEquals(1, anchors[2].itemCount)

        assertEquals(anchors[0], TimelineIndex.anchorForFraction(anchors, 0f))
        assertEquals(anchors[1], TimelineIndex.anchorForFraction(anchors, 0.5f))
        assertEquals(anchors[2], TimelineIndex.anchorForFraction(anchors, 1f))
        assertEquals(anchors[1], TimelineIndex.anchorForVisibleItem(anchors, 8))
        assertNull(TimelineIndex.anchorForFraction(emptyList(), 0.5f))
    }

    private fun sample(id: Long) = SyncMediaEntity(
        mediaStoreId = id,
        contentUri = "content://media/$id",
        displayName = "IMG_$id.jpg",
        albumName = "Camera",
        mimeType = "image/jpeg",
        sizeBytes = 1024L,
        modifiedAtMillis = 1_700_000_000_000L,
    )
}
