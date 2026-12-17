package com.photosync.android.media

import org.junit.Assert.assertEquals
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
        val withTaken = LocalMediaItem(
            mediaStoreId = 1L,
            contentUri = "content://media/1",
            displayName = "IMG_1.jpg",
            albumName = "Camera",
            relativePath = "DCIM/Camera/",
            mimeType = "image/jpeg",
            sizeBytes = 1024L,
            dateTakenMillis = 1_700_000_000_000L,
            dateModifiedMillis = MediaStoreScanner.secondsToMillis(1_700_000_500L),
            width = 4000,
            height = 3000,
        )
        assertEquals(1_700_000_000_000L, withTaken.effectiveTimestampMillis)

        val withoutTaken = withTaken.copy(dateTakenMillis = null)
        assertEquals(1_700_000_500_000L, withoutTaken.effectiveTimestampMillis)
    }
}
