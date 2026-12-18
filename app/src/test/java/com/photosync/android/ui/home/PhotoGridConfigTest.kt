package com.photosync.android.ui.home

import com.photosync.android.data.SyncStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PhotoGridConfigTest {

    @Test
    fun `pinch column adjustment clamps between 2 and 5 columns`() {
        assertEquals(2, PhotoGridConfig.adjustColumnsForPinch(3, 1.3f))
        assertEquals(2, PhotoGridConfig.adjustColumnsForPinch(2, 1.5f))
        assertEquals(4, PhotoGridConfig.adjustColumnsForPinch(3, 0.7f))
        assertEquals(5, PhotoGridConfig.adjustColumnsForPinch(5, 0.5f))
        assertEquals(3, PhotoGridConfig.adjustColumnsForPinch(3, 1.05f))
    }

    @Test
    fun `formatDuration formats mm_ss and returns null for non-positive`() {
        assertNull(PhotoGridConfig.formatDuration(null))
        assertNull(PhotoGridConfig.formatDuration(0L))
        assertEquals("0:09", PhotoGridConfig.formatDuration(9_000L))
        assertEquals("2:05", PhotoGridConfig.formatDuration(125_000L))
    }

    @Test
    fun `shouldShowBadge hides badge when synced and shows for pending or failed`() {
        assertFalse(PhotoGridConfig.shouldShowBadge(SyncStatus.SYNCED))
        assertTrue(PhotoGridConfig.shouldShowBadge(SyncStatus.PENDING))
        assertTrue(PhotoGridConfig.shouldShowBadge(SyncStatus.UPLOADING))
        assertTrue(PhotoGridConfig.shouldShowBadge(SyncStatus.FAILED))
    }

    @Test
    fun `computeDragSelection selects forward and backward ranges while preserving snapshot`() {
        val keys = listOf(10L, 20L, 30L, 40L, 50L)
        val initial = setOf(10L)

        assertEquals(
            setOf(10L, 20L, 30L, 40L),
            computeDragSelection(keys, initial, anchorIndex = 1, hoveredIndex = 3, shouldSelect = true),
        )
        assertEquals(
            setOf(10L, 20L, 30L, 40L),
            computeDragSelection(keys, initial, anchorIndex = 3, hoveredIndex = 1, shouldSelect = true),
        )
    }

    @Test
    fun `computeDragSelection deselects range cleanly when starting on selected item`() {
        val keys = listOf("a", "b", "c", "d", "e")
        val initial = setOf("a", "b", "c", "d", "e")

        assertEquals(
            setOf("a", "e"),
            computeDragSelection(keys, initial, anchorIndex = 1, hoveredIndex = 3, shouldSelect = false),
        )
        assertEquals(
            setOf("a", "b", "d", "e"),
            computeDragSelection(keys, initial, anchorIndex = 2, hoveredIndex = 2, shouldSelect = false),
        )
    }
}
