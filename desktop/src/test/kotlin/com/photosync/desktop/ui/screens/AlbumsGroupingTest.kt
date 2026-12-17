package com.photosync.desktop.ui.screens

import com.photosync.desktop.data.LibraryMediaItem
import com.photosync.desktop.model.MediaItemRecord
import org.junit.Test
import kotlin.test.assertEquals

class AlbumsGroupingTest {

    private fun media(id: String, album: String?, ts: Long): LibraryMediaItem =
        LibraryMediaItem(
            record = MediaItemRecord(
                id = id,
                fileName = "$id.jpg",
                relativePath = "$id.jpg",
                mimeType = "image/jpeg",
                sizeBytes = 100L,
                sha256 = "a".repeat(64),
                takenAtMillis = ts,
                modifiedAtMillis = ts,
                deviceId = "dev-1",
                storedFilePath = "C:/Photos/$id.jpg",
                createdAtMillis = ts,
            ),
            albumName = album,
        )

    @Test
    fun `groups media into albums, picks newest cover, and sorts by count`() {
        val items = listOf(
            media("c1", "Camera", 100L),
            media("s1", "Screenshots", 500L),
            media("c2", "Camera", 300L),
            media("c3", "Camera", 200L),
            media("u1", null, 50L),
        )

        val albums = AlbumGrouping.groupByAlbum(items)
        assertEquals(listOf("Camera", "Other", "Screenshots"), albums.map { it.name })
        assertEquals(3, albums[0].items.size)
        assertEquals("c2", albums[0].coverItem.record.id)
        assertEquals(1, albums[1].items.size)
        assertEquals(1, albums[2].items.size)
    }
}
