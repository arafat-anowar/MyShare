package com.photosync.desktop.ui.screens

import com.photosync.desktop.data.LibraryMediaItem
import com.photosync.desktop.model.MediaItemRecord
import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ViewerNavigationTest {

    private fun sampleItems(): List<LibraryMediaItem> = listOf("m1", "m2", "m3").map { id ->
        LibraryMediaItem(
            record = MediaItemRecord(
                id = id,
                fileName = "$id.jpg",
                relativePath = "$id.jpg",
                mimeType = "image/jpeg",
                sizeBytes = 100L,
                sha256 = "a".repeat(64),
                takenAtMillis = 1000L,
                modifiedAtMillis = 1000L,
                deviceId = "dev-1",
                storedFilePath = "C:/Photos/$id.jpg",
                createdAtMillis = 1000L,
            ),
        )
    }

    @Test
    fun `viewer navigates safely within bounds and toggles info panel`() {
        assertNull(ViewerState.openAt(emptyList(), "m1"))

        val items = sampleItems()
        var state = ViewerState.openAt(items, "m2")
        assertNotNull(state)
        assertEquals("m2", state.currentItem?.record?.id)
        assertTrue(state.hasPrevious)
        assertTrue(state.hasNext)

        state = state.previous()
        assertEquals("m1", state.currentItem?.record?.id)
        assertFalse(state.hasPrevious)
        // Clamped at start
        assertEquals("m1", state.previous().currentItem?.record?.id)

        state = state.next().next()
        assertEquals("m3", state.currentItem?.record?.id)
        assertFalse(state.hasNext)
        // Clamped at end
        assertEquals("m3", state.next().currentItem?.record?.id)

        state = state.toggleInfo()
        assertTrue(state.showInfoPanel)
    }
}
