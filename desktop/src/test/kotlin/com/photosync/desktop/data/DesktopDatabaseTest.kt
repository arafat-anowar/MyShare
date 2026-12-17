package com.photosync.desktop.data

import com.photosync.desktop.model.MediaItemRecord
import com.photosync.desktop.model.SyncSessionRecord
import com.photosync.desktop.model.SyncSessionStatus
import kotlinx.coroutines.test.runTest
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.nio.file.Files
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class DesktopDatabaseTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun `persists media records, checks missing hashes against disk, and stores sync sessions`() = runTest {
        val root = tempFolder.newFolder("db").toPath()
        val dbPath = root.resolve("photosync.db")
        val mediaFile = root.resolve("IMG_001.jpg")
        Files.write(mediaFile, byteArrayOf(1, 2, 3))

        val db = DesktopDatabaseFactory.open(dbPath)
        val repo = MediaRepository(db)
        try {
            val hash1 = "a".repeat(64)
            val hash2 = "b".repeat(64)
            val record = MediaItemRecord(
                id = "m-1",
                fileName = "IMG_001.jpg",
                relativePath = "2026/12/IMG_001.jpg",
                mimeType = "image/jpeg",
                sizeBytes = 3L,
                sha256 = hash1.uppercase(),
                takenAtMillis = 1_700_000_000_000L,
                modifiedAtMillis = 1_700_000_000_000L,
                deviceId = "dev-1",
                storedFilePath = mediaFile.toString(),
                createdAtMillis = 1_700_000_001_000L,
            )
            repo.saveMedia(record, albumName = "Camera")

            assertNotNull(repo.findExistingBySha256(hash1.uppercase()))
            assertNull(repo.findExistingBySha256(hash2))

            val missing = repo.findMissingHashes(listOf(hash1.uppercase(), hash2))
            assertEquals(listOf(hash2), missing)

            // If file is removed from disk, repository treats hash as missing again (never silently skips!)
            Files.delete(mediaFile)
            assertNull(repo.findExistingBySha256(hash1))
            assertEquals(listOf(hash1.uppercase(), hash2), repo.findMissingHashes(listOf(hash1.uppercase(), hash2)))

            repo.saveSyncSession(
                SyncSessionRecord(
                    id = "s-1",
                    deviceId = "dev-1",
                    deviceName = "Pixel 9",
                    startedAtMillis = 1000L,
                    finishedAtMillis = 2000L,
                    fileCount = 1,
                    totalBytes = 3L,
                    status = SyncSessionStatus.COMPLETED,
                ),
            )
            val sessions = repo.listSyncSessions()
            assertEquals(1, sessions.size)
            assertTrue(sessions.first().status == SyncSessionStatus.COMPLETED)
        } finally {
            repo.close()
        }
    }
}
