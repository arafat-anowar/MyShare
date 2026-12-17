package com.photosync.android.media

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MediaStoreScannerTest {

    @Test
    fun `normalizeAlbumName prefers bucket name and falls back to relative path`() {
        assertEquals("Screenshots", MediaStoreScanner.normalizeAlbumName("Screenshots", "Pictures/Screenshots/"))
        assertEquals("Camera", MediaStoreScanner.normalizeAlbumName(null, "DCIM/Camera/"))
        assertEquals("Camera", MediaStoreScanner.normalizeAlbumName("  ", null))
    }

    @Test
    fun `effectiveTimestampMillis prefers positive dateTaken over modified time`() {
        val withTaken = samplePhoto(id = 1L, taken = 1_700_000_000_000L, modifiedSec = 1_700_000_500L)
        assertEquals(1_700_000_000_000L, withTaken.effectiveTimestampMillis)

        val withoutTaken = withTaken.copy(dateTakenMillis = null)
        assertEquals(1_700_000_500_000L, withoutTaken.effectiveTimestampMillis)
    }

    @Test
    fun `mergeAndSortMedia orders photos and videos newest first`() {
        val olderPhoto = samplePhoto(id = 1L, taken = 1_000_000L, modifiedSec = 1_000L)
        val newerVideo = LocalMediaItem(
            mediaStoreId = 2L,
            contentUri = "content://media/video/2",
            displayName = "VID_2.mp4",
            albumName = "Camera",
            relativePath = "DCIM/Camera/",
            mimeType = "video/mp4",
            sizeBytes = 8_000_000L,
            dateTakenMillis = 2_000_000L,
            dateModifiedMillis = 2_000_000L,
            width = 1920,
            height = 1080,
            durationMillis = 15_000L,
            isVideo = true,
        )

        val merged = MediaStoreScanner.mergeAndSortMedia(listOf(olderPhoto), listOf(newerVideo))
        assertEquals(listOf(2L, 1L), merged.map { it.mediaStoreId })
        assertTrue(merged.first().isVideo)
        assertEquals(15_000L, merged.first().durationMillis)
    }

    private fun samplePhoto(id: Long, taken: Long?, modifiedSec: Long) = LocalMediaItem(
        mediaStoreId = id,
        contentUri = "content://media/$id",
        displayName = "IMG_$id.jpg",
        albumName = "Camera",
        relativePath = "DCIM/Camera/",
        mimeType = "image/jpeg",
        sizeBytes = 1024L,
        dateTakenMillis = taken,
        dateModifiedMillis = MediaStoreScanner.secondsToMillis(modifiedSec),
        width = 4000,
        height = 3000,
    )
}
