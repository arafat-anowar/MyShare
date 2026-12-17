package com.photosync.desktop.data

import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import androidx.sqlite.execSQL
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

            // Favorites toggle and preservation on upsert
            repo.setFavorite("m-1", true)
            assertTrue(repo.listLibraryMedia().first().isFavorite)

            repo.saveMedia(record, albumName = "Camera")
            assertTrue(repo.listLibraryMedia().first().isFavorite)

            repo.setFavoriteBatch(listOf("m-1"), false)
            assertTrue(!repo.listLibraryMedia().first().isFavorite)
        } finally {
            repo.close()
        }
    }

    @Test
    fun `migrates V1 schema database to V2 with isFavorite column`() = runTest {
        val root = tempFolder.newFolder("migration-1-2").toPath()
        val dbPath = root.resolve("v1.db")
        val driver = BundledSQLiteDriver()
        val conn = driver.open(dbPath.toString())
        try {
            conn.execSQL(
                """
                CREATE TABLE IF NOT EXISTS media_items (
                    id TEXT NOT NULL PRIMARY KEY,
                    fileName TEXT NOT NULL,
                    relativePath TEXT NOT NULL,
                    mimeType TEXT NOT NULL,
                    sizeBytes INTEGER NOT NULL,
                    sha256 TEXT NOT NULL,
                    takenAtMillis INTEGER,
                    modifiedAtMillis INTEGER NOT NULL,
                    deviceId TEXT NOT NULL,
                    storedFilePath TEXT NOT NULL,
                    createdAtMillis INTEGER NOT NULL,
                    albumName TEXT
                )
                """.trimIndent(),
            )
            conn.execSQL("CREATE INDEX IF NOT EXISTS index_media_items_sha256 ON media_items (sha256)")
            conn.execSQL("CREATE INDEX IF NOT EXISTS index_media_items_createdAtMillis ON media_items (createdAtMillis)")
            conn.execSQL(
                """
                CREATE TABLE IF NOT EXISTS sync_sessions (
                    id TEXT NOT NULL PRIMARY KEY,
                    deviceId TEXT NOT NULL,
                    deviceName TEXT NOT NULL,
                    startedAtMillis INTEGER NOT NULL,
                    finishedAtMillis INTEGER,
                    fileCount INTEGER NOT NULL,
                    totalBytes INTEGER NOT NULL,
                    status TEXT NOT NULL
                )
                """.trimIndent(),
            )
            conn.execSQL(
                """
                INSERT INTO media_items (id, fileName, relativePath, mimeType, sizeBytes, sha256, takenAtMillis, modifiedAtMillis, deviceId, storedFilePath, createdAtMillis, albumName)
                VALUES ('old-1', 'IMG_OLD.jpg', '2025/01/IMG_OLD.jpg', 'image/jpeg', 42, '${"c".repeat(64)}', 1000, 1000, 'dev-1', 'C:/old.jpg', 1000, 'Camera')
                """.trimIndent(),
            )
            conn.execSQL("PRAGMA user_version = 1")
        } finally {
            conn.close()
        }

        val migratedDb = DesktopDatabaseFactory.open(dbPath)
        val repo = MediaRepository(migratedDb)
        try {
            val items = repo.listLibraryMedia()
            assertEquals(1, items.size)
            assertEquals("IMG_OLD.jpg", items.first().record.fileName)
            assertTrue(!items.first().isFavorite)
            repo.setFavorite("old-1", true)
            assertTrue(repo.listLibraryMedia().first().isFavorite)
        } finally {
            repo.close()
        }
    }
}
