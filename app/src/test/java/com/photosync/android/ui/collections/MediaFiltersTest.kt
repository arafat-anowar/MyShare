package com.photosync.android.ui.collections

import com.photosync.android.data.SyncMediaEntity
import com.photosync.android.data.SyncStatus
import org.junit.Assert.assertEquals
import org.junit.Test

class MediaFiltersTest {

    @Test
    fun `recent filter sorts descending by latest modified or taken timestamp`() {
        val older = item(id = 1L, modifiedAt = 100L)
        val newest = item(id = 2L, modifiedAt = 500L)
        val middle = item(id = 3L, modifiedAt = 200L, takenAt = 400L)

        val (title, result) = MediaLibraryFilters.filter(listOf(older, newest, middle), "recent")
        assertEquals("Recent", title)
        assertEquals(listOf(2L, 3L, 1L), result.map { it.mediaStoreId })
    }

    @Test
    fun `shot types classify camera, screenshots, videos, and social downloads`() {
        val cam = item(id = 10L, album = "Camera", path = "DCIM/Camera/")
        val shot = item(id = 11L, album = "Screenshots", path = "Pictures/Screenshots/")
        val vid = item(id = 12L, album = "Camera", isVideo = true)
        val social = item(id = 13L, album = "WhatsApp Images", path = "Android/media/")

        val items = listOf(cam, shot, vid, social)

        assertEquals(listOf(10L), MediaLibraryFilters.filter(items, "camera").second.map { it.mediaStoreId })
        assertEquals(listOf(11L), MediaLibraryFilters.filter(items, "screenshots").second.map { it.mediaStoreId })
        assertEquals(listOf(12L), MediaLibraryFilters.filter(items, "videos").second.map { it.mediaStoreId })
        assertEquals(listOf(13L), MediaLibraryFilters.filter(items, "other_shots").second.map { it.mediaStoreId })
    }

    private fun item(
        id: Long,
        album: String = "Camera",
        path: String? = null,
        isVideo: Boolean = false,
        modifiedAt: Long = 1_000L + id,
        takenAt: Long? = null,
    ) = SyncMediaEntity(
        mediaStoreId = id,
        contentUri = "content://media/$id",
        displayName = "FILE_$id",
        albumName = album,
        relativePath = path,
        mimeType = if (isVideo) "video/mp4" else "image/jpeg",
        sizeBytes = 1024L,
        takenAtMillis = takenAt,
        modifiedAtMillis = modifiedAt,
        isVideo = isVideo,
        syncStatus = SyncStatus.SYNCED,
    )
}
