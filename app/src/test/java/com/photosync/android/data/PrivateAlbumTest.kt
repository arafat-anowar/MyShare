package com.photosync.android.data

import com.photosync.android.media.LocalMediaItem
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PrivateAlbumTest {

    @Test
    fun `moving items to Private hides them from active library and Favorites without breaking sync metadata`() = runTest {
        var now = 2_000_000_000L
        val repo = SyncRepository(FakeSyncMediaDao(), FakeAlbumSelectionDao(), clockMillis = { now })

        val item1 = localSample(101L, "SECRET.jpg")
        val item2 = localSample(102L, "PUBLIC.jpg")
        repo.ingestDiscoveredMedia(listOf(item1, item2))
        repo.markSynced(101L, sha256 = "hash-secret", remoteMediaId = "pc-secret-1")
        repo.toggleFavorite(101L, isFavorite = true)

        repo.moveToPrivate(setOf(101L))

        assertEquals(listOf(102L), repo.observeAllMedia().first().map { it.mediaStoreId })
        assertTrue(repo.observeFavorites().first().isEmpty())

        val hidden = repo.observeHidden().first()
        assertEquals(listOf(101L), hidden.map { it.mediaStoreId })
        assertEquals(SyncStatus.SYNCED, hidden.first().syncStatus)
        assertEquals("pc-secret-1", hidden.first().remoteMediaId)

        // Re-scanning MediaStore must never unhide or duplicate hidden items.
        assertEquals(0, repo.ingestDiscoveredMedia(listOf(item1, item2)))
        assertEquals(listOf(101L), repo.observeHidden().first().map { it.mediaStoreId })
        assertEquals(listOf(102L), repo.observeAllMedia().first().map { it.mediaStoreId })

        // Summary counts still reflect backed-up library items.
        val summary = repo.observeSummaryCounts().first()
        assertEquals(2, summary.totalCount)
        assertEquals(1, summary.syncedCount)

        // Unhiding returns item to Pictures and Favorites.
        now += 1000L
        repo.removeFromPrivate(setOf(101L))
        assertTrue(repo.observeHidden().first().isEmpty())
        assertEquals(listOf(102L, 101L), repo.observeAllMedia().first().map { it.mediaStoreId })
        assertEquals(listOf(101L), repo.observeFavorites().first().map { it.mediaStoreId })
    }

    private fun localSample(id: Long, name: String) = LocalMediaItem(
        mediaStoreId = id,
        contentUri = "content://media/$id",
        displayName = name,
        albumName = "Camera",
        relativePath = "DCIM/Camera/",
        mimeType = "image/jpeg",
        sizeBytes = 4096L,
        dateTakenMillis = 1_700_000_000_000L + id,
        dateModifiedMillis = 1_700_000_000_000L + id,
        width = 1080,
        height = 1080,
    )
}
