package com.photosync.desktop.data

import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import androidx.sqlite.execSQL
import com.photosync.desktop.model.MediaItemRecord
import com.photosync.desktop.storage.ThumbnailGenerator
import kotlinx.coroutines.test.runTest
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.nio.file.Files
import java.nio.file.Path
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class SafeTrashManagerTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private fun createRecord(
        id: String,
        file: Path,
        shaSuffix: Char,
    ): MediaItemRecord = MediaItemRecord(
        id = id,
        fileName = file.fileName.toString(),
        relativePath = "2026/06/${file.fileName}",
        mimeType = "image/jpeg",
        sizeBytes = Files.size(file),
        sha256 = shaSuffix.toString().repeat(64),
        takenAtMillis = 1_700_000_000_000L,
        modifiedAtMillis = 1_700_000_000_000L,
        deviceId = "dev-1",
        storedFilePath = file.toString(),
        createdAtMillis = 1_700_000_000_000L,
    )

    @Test
    fun `soft-delete stages file, restore brings it back conflict-free, and 30-day purge deletes only expired items`() = runTest {
        val root = tempFolder.newFolder("trash-test").toPath()
        val backupRoot = root.resolve("backup")
        val yearMonth = backupRoot.resolve("2026").resolve("06")
        Files.createDirectories(yearMonth)

        val file1 = yearMonth.resolve("IMG_1.jpg").also { Files.write(it, byteArrayOf(1, 2, 3)) }
        val file2 = yearMonth.resolve("IMG_2.jpg").also { Files.write(it, byteArrayOf(4, 5, 6)) }
        val file3 = yearMonth.resolve("IMG_3.jpg").also { Files.write(it, byteArrayOf(7, 8, 9)) }

        val thumbs = ThumbnailGenerator(cacheDir = root.resolve("thumbs"))
        Files.createDirectories(thumbs.thumbnailPathFor("m3").parent)
        Files.write(thumbs.thumbnailPathFor("m3"), byteArrayOf(10))

        val repo = MediaRepository(DesktopDatabaseFactory.open(root.resolve("photosync.db")))
        val manager = SafeTrashManager(repo, backupRootProvider = { backupRoot }, thumbnailGenerator = thumbs)
        try {
            repo.saveMedia(createRecord("m1", file1, '1'), "Camera")
            repo.saveMedia(createRecord("m2", file2, '2'), "Camera")
            repo.saveMedia(createRecord("m3", file3, '3'), "Camera")
            repo.setFavorite("m1", true)

            val day0 = 1_700_000_000_000L
            assertEquals(2, manager.moveToTrash(listOf("m1", "m2"), nowMillis = day0))
            assertEquals(1, manager.moveToTrash(listOf("m3"), nowMillis = day0 - 31L * SafeTrashManager.MILLIS_PER_DAY))

            // Active library should only contain nothing, trash contains 3 items
            assertTrue(repo.listLibraryMedia().isEmpty())
            assertEquals(3, repo.listTrashedMedia().size)
            assertFalse(Files.exists(file1))
            assertTrue(Files.isDirectory(backupRoot.resolve(SafeTrashManager.TRASH_FOLDER_NAME)))

            // Create a conflicting file at IMG_1.jpg before restoring m1 -> should restore as IMG_1 (1).jpg
            Files.write(file1, byteArrayOf(99))
            assertEquals(1, manager.restoreFromTrash(listOf("m1")))

            val restoredLibrary = repo.listLibraryMedia()
            assertEquals(listOf("m1"), restoredLibrary.map { it.record.id })
            assertTrue(restoredLibrary.single().isFavorite)
            assertTrue(Files.isRegularFile(yearMonth.resolve("IMG_1 (1).jpg")))

            // Purge after 30 days: removes m3 (31d old), preserves m2 (0d old)
            val purged = manager.purgeExpired(nowMillis = day0 + SafeTrashManager.MILLIS_PER_DAY)
            assertEquals(1, purged)
            assertEquals(listOf("m2"), repo.listTrashedMedia().map { it.item.record.id })
            assertFalse(Files.exists(thumbs.thumbnailPathFor("m3")))

            // Days remaining calculation check
            assertEquals(29, SafeTrashManager.daysRemaining(day0, day0 + SafeTrashManager.MILLIS_PER_DAY))
        } finally {
            repo.close()
        }
    }

    @Test
    fun `migrates V3 database to V4 with trash columns`() = runTest {
        val root = tempFolder.newFolder("migration-3-4").toPath()
        val dbPath = root.resolve("v3.db")
        val conn = BundledSQLiteDriver().open(dbPath.toString())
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
                    albumName TEXT,
                    isFavorite INTEGER NOT NULL DEFAULT 0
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
                CREATE TABLE IF NOT EXISTS `custom_albums` (
                    `id` TEXT NOT NULL,
                    `name` TEXT NOT NULL,
                    `createdAtMillis` INTEGER NOT NULL,
                    `updatedAtMillis` INTEGER NOT NULL,
                    PRIMARY KEY(`id`)
                )
                """.trimIndent(),
            )
            conn.execSQL(
                """
                CREATE TABLE IF NOT EXISTS `custom_album_items` (
                    `albumId` TEXT NOT NULL,
                    `mediaId` TEXT NOT NULL,
                    `addedAtMillis` INTEGER NOT NULL,
                    PRIMARY KEY(`albumId`, `mediaId`),
                    FOREIGN KEY(`albumId`) REFERENCES `custom_albums`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE,
                    FOREIGN KEY(`mediaId`) REFERENCES `media_items`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE
                )
                """.trimIndent(),
            )
            conn.execSQL("CREATE INDEX IF NOT EXISTS `index_custom_album_items_albumId` ON `custom_album_items` (`albumId`)")
            conn.execSQL("CREATE INDEX IF NOT EXISTS `index_custom_album_items_mediaId` ON `custom_album_items` (`mediaId`)")
            conn.execSQL(
                """
                INSERT INTO media_items VALUES ('v3-1', 'OLD.jpg', '2025/01/OLD.jpg', 'image/jpeg', 12, '${"d".repeat(64)}', 1000, 1000, 'dev-1', 'C:/OLD.jpg', 1000, 'Camera', 1)
                """.trimIndent(),
            )
            conn.execSQL("PRAGMA user_version = 3")
        } finally {
            conn.close()
        }

        val repo = MediaRepository(DesktopDatabaseFactory.open(dbPath))
        try {
            val items = repo.listLibraryMedia()
            assertEquals(1, items.size)
            assertTrue(items.single().isFavorite)
            assertTrue(repo.listTrashedMedia().isEmpty())
        } finally {
            repo.close()
        }
    }
}
