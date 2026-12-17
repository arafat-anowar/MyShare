package com.photosync.desktop.ui.screens

import com.photosync.desktop.data.CustomAlbumRecord
import com.photosync.desktop.data.LibraryMediaItem
import com.photosync.desktop.model.MediaItemRecord
import org.junit.Test
import kotlin.test.assertEquals

class AlbumsGroupingTest {

    private fun media(
        id: String,
        album: String?,
        ts: Long,
        favorite: Boolean = false,
    ): LibraryMediaItem = LibraryMediaItem(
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
        isFavorite = favorite,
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

    @Test
    fun `buildAllAlbumCards places Favorites, Private, Custom albums, and Device albums in order`() {
        val items = listOf(
            media("c1", "Camera", 100L, favorite = true),
            media("s1", "Screenshots", 500L, favorite = false),
        )
        val hidden = listOf(media("h1", "Camera", 900L))
        val custom = listOf(
            CustomAlbumRecord(
                id = "ca-1",
                name = "Best Shots",
                createdAtMillis = 10L,
                updatedAtMillis = 20L,
                mediaIds = listOf("s1", "c1"),
            ),
        )

        val cards = AlbumGrouping.buildAllAlbumCards(
            mediaItems = items,
            customAlbums = custom,
            privateItems = hidden,
            privateLocked = false,
        )
        assertEquals(listOf("Favorites", "Private", "Best Shots", "Camera", "Screenshots"), cards.map { it.name })
        assertEquals(
            listOf(AlbumKind.FAVORITES, AlbumKind.PRIVATE, AlbumKind.CUSTOM, AlbumKind.DEVICE, AlbumKind.DEVICE),
            cards.map { it.kind },
        )
        assertEquals(listOf("c1"), cards[0].items.map { it.record.id })
        assertEquals(listOf("h1"), cards[1].items.map { it.record.id })
        assertEquals(listOf("s1", "c1"), cards[2].items.map { it.record.id })

        val lockedCards = AlbumGrouping.buildAllAlbumCards(
            mediaItems = items,
            customAlbums = custom,
            privateItems = hidden,
            privateLocked = true,
        )
        val lockedPrivate = lockedCards.first { it.kind == AlbumKind.PRIVATE }
        assertEquals(emptyList(), lockedPrivate.items)
        assertEquals(null, lockedPrivate.coverItem)
    }
}
