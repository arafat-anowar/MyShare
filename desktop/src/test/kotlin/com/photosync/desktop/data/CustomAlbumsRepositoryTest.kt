package com.photosync.desktop.data

import com.photosync.desktop.model.MediaItemRecord
import kotlinx.coroutines.test.runTest
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class CustomAlbumsRepositoryTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private fun sampleRecord(id: String): MediaItemRecord = MediaItemRecord(
        id = id,
        fileName = "$id.jpg",
        relativePath = "Camera/$id.jpg",
        mimeType = "image/jpeg",
        sizeBytes = 500L,
        sha256 = id.padEnd(64, '0'),
        takenAtMillis = 1_700_000_000_000L,
        modifiedAtMillis = 1_700_000_000_000L,
        deviceId = "dev-1",
        storedFilePath = "C:/Backup/$id.jpg",
        createdAtMillis = 1_700_000_000_000L,
    )

    @Test
    fun `creates, renames, populates, shrinks, and deletes custom albums`() = runTest {
        val dbPath = tempFolder.newFolder("albums-db").toPath().resolve("photosync.db")
        val repo = MediaRepository(DesktopDatabaseFactory.open(dbPath))
        try {
            repo.saveMedia(sampleRecord("m1"), "Camera")
            repo.saveMedia(sampleRecord("m2"), "Camera")
            repo.saveMedia(sampleRecord("m3"), "Screenshots")

            val created = repo.createCustomAlbum("  Vacation 2026 ", initialMediaIds = listOf("m1", "m2"))
            assertEquals("Vacation 2026", created.name)
            assertEquals(setOf("m1", "m2"), created.mediaIds.toSet())

            assertTrue(repo.renameCustomAlbum(created.id, "Summer Vacation"))
            assertFalse(repo.renameCustomAlbum(created.id, "   "))

            repo.addItemsToCustomAlbum(created.id, listOf("m2", "m3"))
            var loaded = repo.listCustomAlbums().single()
            assertEquals("Summer Vacation", loaded.name)
            assertEquals(setOf("m1", "m2", "m3"), loaded.mediaIds.toSet())

            repo.removeItemsFromCustomAlbum(created.id, listOf("m2"))
            loaded = repo.listCustomAlbums().single()
            assertEquals(setOf("m1", "m3"), loaded.mediaIds.toSet())

            repo.deleteCustomAlbum(created.id)
            assertTrue(repo.listCustomAlbums().isEmpty())
            assertEquals(3, repo.listLibraryMedia().size)
        } finally {
            repo.close()
        }
    }
}
