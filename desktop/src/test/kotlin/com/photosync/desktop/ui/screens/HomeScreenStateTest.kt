package com.photosync.desktop.ui.screens

import com.photosync.desktop.data.MediaSearchFilter
import com.photosync.desktop.data.MediaTypeFilter
import org.junit.Test
import kotlin.test.assertEquals

class HomeScreenStateTest {
    @Test
    fun `grid thumbnail size clamps between 120dp and 280dp`() {
        assertEquals(120f, GridSizeMetrics.clamp(60f))
        assertEquals(280f, GridSizeMetrics.clamp(400f))
        assertEquals(200f, GridSizeMetrics.clamp(200f))

        assertEquals(196f, GridSizeMetrics.adjustByWheel(180f, scrollDeltaY = -1f))
        assertEquals(164f, GridSizeMetrics.adjustByWheel(180f, scrollDeltaY = 1f))
        assertEquals(120f, GridSizeMetrics.adjustByWheel(120f, scrollDeltaY = 1f))
        assertEquals(280f, GridSizeMetrics.adjustByWheel(280f, scrollDeltaY = -1f))
    }

    @Test
    fun `photos empty message reflects pairing and filter state`() {
        val unpaired = PhotosScreenState(connectionStatus = PhoneConnectionStatus.NO_PHONE)
        assertEquals("Pair a phone to start your library.", unpaired.emptyMessage())

        val pairedEmpty = PhotosScreenState(connectionStatus = PhoneConnectionStatus.ONLINE)
        assertEquals("Backed up photos will appear here.", pairedEmpty.emptyMessage())

        val activeQueryEmpty = PhotosScreenState(
            searchFilter = MediaSearchFilter(query = "sunset", mediaType = MediaTypeFilter.PHOTOS),
            photoCount = 5,
        )
        assertEquals(
            "No photos matching \"sunset\" with the active filters.",
            activeQueryEmpty.emptyMessage(hasLibraryItems = true),
        )
    }
}
