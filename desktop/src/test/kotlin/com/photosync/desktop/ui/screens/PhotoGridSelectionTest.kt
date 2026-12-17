package com.photosync.desktop.ui.screens

import com.photosync.desktop.data.LibraryMediaItem
import com.photosync.desktop.model.MediaItemRecord
import org.junit.Test
import kotlin.test.assertEquals

class PhotoGridSelectionTest {

    private fun sampleItems(): List<LibraryMediaItem> = listOf("a", "b", "c", "d", "e").mapIndexed { index, id ->
        LibraryMediaItem(
            record = MediaItemRecord(
                id = id,
                fileName = "IMG_00$index.jpg",
                relativePath = "2026/12/IMG_00$index.jpg",
                mimeType = "image/jpeg",
                sizeBytes = 100L,
                sha256 = id.repeat(64),
                takenAtMillis = 1000L - index,
                modifiedAtMillis = 1000L - index,
                deviceId = "dev-1",
                storedFilePath = "C:/Photos/IMG_00$index.jpg",
                createdAtMillis = 1000L,
            ),
            albumName = "Camera",
        )
    }

    @Test
    fun `click, ctrl-click, and shift-click select one, many, and range`() {
        val ordered = listOf("a", "b", "c", "d", "e")
        var state = SelectionState()

        state = PhotoGridSelection.applyClick(state, ordered, "b", ctrlPressed = false, shiftPressed = false)
        assertEquals(setOf("b"), state.selectedIds)

        state = PhotoGridSelection.applyClick(state, ordered, "d", ctrlPressed = false, shiftPressed = true)
        assertEquals(setOf("b", "c", "d"), state.selectedIds)

        state = PhotoGridSelection.applyClick(state, ordered, "c", ctrlPressed = true, shiftPressed = false)
        assertEquals(setOf("b", "d"), state.selectedIds)

        state = PhotoGridSelection.applyClick(state, ordered, "a", ctrlPressed = true, shiftPressed = false)
        assertEquals(setOf("b", "d", "a"), state.selectedIds)
    }

    @Test
    fun `filters items by filename case-insensitively`() {
        val items = sampleItems()
        val filtered = PhotoGridSelection.filterByFileName(items, "003")
        assertEquals(listOf("d"), filtered.map { it.record.id })
        assertEquals(5, PhotoGridSelection.filterByFileName(items, "   ").size)
    }
}
