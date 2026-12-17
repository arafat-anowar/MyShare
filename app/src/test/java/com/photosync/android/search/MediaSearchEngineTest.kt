package com.photosync.android.search

import com.photosync.android.data.SyncMediaEntity
import com.photosync.android.data.SyncStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneOffset

class MediaSearchEngineTest {

    private val today = LocalDate.of(2026, 12, 17)

    private val sampleLibrary = listOf(
        media(
            id = 1L,
            name = "IMG_BEACH.jpg",
            album = "Camera",
            date = LocalDate.of(2026, 12, 17),
            isVideo = false,
            status = SyncStatus.SYNCED,
        ),
        media(
            id = 2L,
            name = "VID_SUNSET.mp4",
            album = "Travel",
            date = LocalDate.of(2026, 12, 12),
            isVideo = true,
            status = SyncStatus.PENDING,
        ),
        media(
            id = 3L,
            name = "SCR_RECEIPT.png",
            album = "Screenshots",
            date = LocalDate.of(2026, 11, 20),
            isVideo = false,
            status = SyncStatus.FAILED,
        ),
        media(
            id = 4L,
            name = "OLD_WINTER.jpg",
            album = "Camera",
            date = LocalDate.of(2025, 1, 5),
            isVideo = false,
            status = SyncStatus.SYNCED,
        ),
    )

    @Test
    fun `empty query returns all items and reports no active criteria`() {
        val query = MediaSearchQuery()
        assertFalse(query.hasActiveCriteria)
        val result = MediaSearchEngine.filter(sampleLibrary, query, today, ZoneOffset.UTC)
        assertEquals(4, result.size)
    }

    @Test
    fun `filters by media type, album, sync status, and date range`() {
        val photosToday = MediaSearchEngine.filter(
            sampleLibrary,
            MediaSearchQuery(typeFilter = MediaTypeFilter.PHOTOS, dateRange = DateRangeFilter.TODAY),
            today,
            ZoneOffset.UTC,
        )
        assertEquals(listOf(1L), photosToday.map { it.mediaStoreId })

        val videosLastWeek = MediaSearchEngine.filter(
            sampleLibrary,
            MediaSearchQuery(typeFilter = MediaTypeFilter.VIDEOS, dateRange = DateRangeFilter.THIS_WEEK),
            today,
            ZoneOffset.UTC,
        )
        assertEquals(listOf(2L), videosLastWeek.map { it.mediaStoreId })

        val failedOnly = MediaSearchEngine.filter(
            sampleLibrary,
            MediaSearchQuery(syncStatus = SyncStatus.FAILED),
            today,
            ZoneOffset.UTC,
        )
        assertEquals(listOf(3L), failedOnly.map { it.mediaStoreId })

        val cameraOnly = MediaSearchEngine.filter(
            sampleLibrary,
            MediaSearchQuery(albumName = "camera"),
            today,
            ZoneOffset.UTC,
        )
        assertEquals(listOf(1L, 4L), cameraOnly.map { it.mediaStoreId })
    }

    @Test
    fun `multi-token text matches filename album month year and kind keywords`() {
        val decemberVideos = MediaSearchEngine.filter(
            sampleLibrary,
            MediaSearchQuery(text = "december video travel"),
            today,
            ZoneOffset.UTC,
        )
        assertEquals(listOf(2L), decemberVideos.map { it.mediaStoreId })

        val winter2025 = MediaSearchEngine.filter(
            sampleLibrary,
            MediaSearchQuery(text = "2025 winter"),
            today,
            ZoneOffset.UTC,
        )
        assertEquals(listOf(4L), winter2025.map { it.mediaStoreId })
    }

    @Test
    fun `extractTopAlbums orders albums by descending frequency`() {
        val top = MediaSearchEngine.extractTopAlbums(sampleLibrary)
        assertTrue(top.isNotEmpty())
        assertEquals("Camera", top.first())
    }

    private fun media(
        id: Long,
        name: String,
        album: String,
        date: LocalDate,
        isVideo: Boolean,
        status: SyncStatus,
    ): SyncMediaEntity {
        val millis = date.atTime(12, 0).toInstant(ZoneOffset.UTC).toEpochMilli()
        return SyncMediaEntity(
            mediaStoreId = id,
            contentUri = "content://media/$id",
            displayName = name,
            albumName = album,
            mimeType = if (isVideo) "video/mp4" else "image/jpeg",
            sizeBytes = 2048L,
            takenAtMillis = millis,
            modifiedAtMillis = millis,
            isVideo = isVideo,
            syncStatus = status,
        )
    }
}
