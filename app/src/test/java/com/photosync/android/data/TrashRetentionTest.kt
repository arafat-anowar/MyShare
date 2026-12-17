package com.photosync.android.data

import com.photosync.android.media.LocalMediaItem
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.TimeUnit

class TrashRetentionTest {

    @Test
    fun `soft delete hides items from active gallery and sync queue while preserving synced metadata`() = runTest {
        var now = 1_000_000_000L
        val repo = SyncRepository(FakeSyncMediaDao(), FakeAlbumSelectionDao(), clockMillis = { now })

        val item1 = localSample(1L, "IMG_1.jpg")
        val item2 = localSample(2L, "IMG_2.jpg")
        repo.ingestDiscoveredMedia(listOf(item1, item2))
        repo.markSynced(1L, sha256 = "hash-1", remoteMediaId = "pc-remote-1")
        repo.toggleFavorite(1L, isFavorite = true)

        repo.moveToTrash(setOf(1L))

        val active = repo.observeAllMedia().first()
        assertEquals(listOf(2L), active.map { it.mediaStoreId })
        assertTrue(repo.observeFavorites().first().isEmpty())

        val trashed = repo.observeTrash().first()
        assertEquals(listOf(1L), trashed.map { it.mediaStoreId })
        // Synced PC copy metadata stays untouched.
        assertEquals(SyncStatus.SYNCED, trashed.first().syncStatus)
        assertEquals("pc-remote-1", trashed.first().remoteMediaId)

        // Re-scanning MediaStore must not restore or duplicate trashed items.
        assertEquals(0, repo.ingestDiscoveredMedia(listOf(item1, item2)))
        assertEquals(listOf(2L), repo.observeAllMedia().first().map { it.mediaStoreId })

        // Restoring returns item back to active library and Favorites.
        now += 5000L
        repo.restoreFromTrash(setOf(1L))
        assertEquals(listOf(2L, 1L), repo.observeAllMedia().first().map { it.mediaStoreId })
        assertEquals(listOf(1L), repo.observeFavorites().first().map { it.mediaStoreId })
        assertTrue(repo.observeTrash().first().isEmpty())
    }

    @Test
    fun `purgeExpiredTrash only removes local trash items older than 30 days`() = runTest {
        var now = TimeUnit.DAYS.toMillis(100)
        val repo = SyncRepository(FakeSyncMediaDao(), FakeAlbumSelectionDao(), clockMillis = { now })

        repo.ingestDiscoveredMedia(
            listOf(
                localSample(10L, "OLD_TRASH.jpg"),
                localSample(11L, "RECENT_TRASH.jpg"),
                localSample(12L, "ACTIVE.jpg"),
            ),
        )

        // Move 10L to trash at day 100, and 11L to trash at day 125.
        repo.moveToTrash(setOf(10L))
        now = TimeUnit.DAYS.toMillis(125)
        repo.moveToTrash(setOf(11L))

        // At day 131, 10L is 31 days old (expired) while 11L is 6 days old.
        now = TimeUnit.DAYS.toMillis(131)
        val purged = repo.purgeExpiredTrash()

        assertEquals(1, purged)
        assertNull(repo.getById(10L))
        assertEquals(listOf(11L), repo.observeTrash().first().map { it.mediaStoreId })
        assertEquals(listOf(12L), repo.observeAllMedia().first().map { it.mediaStoreId })
    }

    @Test
    fun `retention policy calculates daysRemaining and expiry accurately`() {
        val base = 1_000_000L
        assertEquals(30, TrashRetentionPolicy.daysRemaining(base, base))
        assertFalse(TrashRetentionPolicy.isExpired(base, base + TimeUnit.DAYS.toMillis(29)))
        assertEquals(1, TrashRetentionPolicy.daysRemaining(base, base + TimeUnit.DAYS.toMillis(29)))
        assertTrue(TrashRetentionPolicy.isExpired(base, base + TimeUnit.DAYS.toMillis(30)))
        assertEquals(0, TrashRetentionPolicy.daysRemaining(base, base + TimeUnit.DAYS.toMillis(35)))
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
