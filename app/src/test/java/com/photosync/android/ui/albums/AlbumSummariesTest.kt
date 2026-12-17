package com.photosync.android.ui.albums

import com.photosync.android.data.AlbumSelectionEntity
import com.photosync.android.data.SyncMediaEntity
import com.photosync.android.data.SyncStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AlbumSummariesTest {

    @Test
    fun `buildAlbumSummaries groups media by album and applies selection state`() {
        val media = listOf(
            sample(1L, "Camera", SyncStatus.SYNCED),
            sample(2L, "Camera", SyncStatus.PENDING),
            sample(3L, "Screenshots", SyncStatus.PENDING),
        )
        val selections = listOf(
            AlbumSelectionEntity("Screenshots", enabled = false),
        )

        val summaries = buildAlbumSummaries(media, selections)
        assertEquals(listOf("Camera", "Screenshots"), summaries.map { it.albumName })
        assertEquals(2, summaries[0].totalCount)
        assertEquals(1, summaries[0].syncedCount)
        assertTrue(summaries[0].backupEnabled)

        assertEquals(1, summaries[1].totalCount)
        assertFalse(summaries[1].backupEnabled)
    }

    private fun sample(id: Long, album: String, status: SyncStatus) = SyncMediaEntity(
        mediaStoreId = id,
        contentUri = "content://media/$id",
        displayName = "IMG_$id.jpg",
        albumName = album,
        mimeType = "image/jpeg",
        sizeBytes = 1000L,
        modifiedAtMillis = 1000L,
        syncStatus = status,
    )
}
