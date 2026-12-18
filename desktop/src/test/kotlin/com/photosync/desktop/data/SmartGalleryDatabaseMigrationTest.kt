package com.photosync.desktop.data

import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import androidx.sqlite.execSQL
import com.photosync.desktop.model.MediaItemRecord
import com.photosync.shared.protocol.AiModelLicenseRegistry
import kotlinx.coroutines.test.runTest
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class SmartGalleryDatabaseMigrationTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun `V6 smart gallery built-in components all use permitted SPDX licenses`() {
        assertTrue(AiModelLicenseRegistry.BUILTIN_V6_COMPONENTS.isNotEmpty())
        AiModelLicenseRegistry.BUILTIN_V6_COMPONENTS.forEach { component ->
            assertTrue(component.runsLocally, "${component.componentId} must run locally")
            assertTrue(
                AiModelLicenseRegistry.isPermitted(component),
                "Expected permitted license for ${component.componentId}, got ${component.licenseSpdx}",
            )
            AiModelLicenseRegistry.requirePermitted(component)
        }
    }

    @Test
    fun `migration 6 to 7 creates smart_media_index and preserves media rows with cascade delete`() = runTest {
        val dbFile = tempFolder.newFile("photosync-v6.db").toPath()
        val driver = BundledSQLiteDriver()
        driver.open(dbFile.toAbsolutePath().toString()).use { conn ->
            conn.execSQL(
                """
                CREATE TABLE `media_items` (
                    `id` TEXT NOT NULL,
                    `fileName` TEXT NOT NULL,
                    `relativePath` TEXT NOT NULL,
                    `mimeType` TEXT NOT NULL,
                    `sizeBytes` INTEGER NOT NULL,
                    `sha256` TEXT NOT NULL,
                    `takenAtMillis` INTEGER,
                    `modifiedAtMillis` INTEGER NOT NULL,
                    `deviceId` TEXT NOT NULL,
                    `storedFilePath` TEXT NOT NULL,
                    `createdAtMillis` INTEGER NOT NULL,
                    `albumName` TEXT,
                    `isFavorite` INTEGER NOT NULL DEFAULT 0,
                    `trashedAtMillis` INTEGER,
                    `trashOriginalPath` TEXT,
                    `isPrivate` INTEGER NOT NULL DEFAULT 0,
                    `latitude` REAL,
                    `longitude` REAL,
                    PRIMARY KEY(`id`)
                )
                """.trimIndent(),
            )
            conn.execSQL("CREATE INDEX `index_media_items_sha256` ON `media_items` (`sha256`)")
            conn.execSQL("CREATE INDEX `index_media_items_createdAtMillis` ON `media_items` (`createdAtMillis`)")
            conn.execSQL(
                """
                CREATE TABLE `sync_sessions` (
                    `id` TEXT NOT NULL,
                    `deviceId` TEXT NOT NULL,
                    `deviceName` TEXT NOT NULL,
                    `startedAtMillis` INTEGER NOT NULL,
                    `finishedAtMillis` INTEGER,
                    `fileCount` INTEGER NOT NULL,
                    `totalBytes` INTEGER NOT NULL,
                    `status` TEXT NOT NULL,
                    PRIMARY KEY(`id`)
                )
                """.trimIndent(),
            )
            conn.execSQL(
                """
                CREATE TABLE `custom_albums` (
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
                CREATE TABLE `custom_album_items` (
                    `albumId` TEXT NOT NULL,
                    `mediaId` TEXT NOT NULL,
                    `addedAtMillis` INTEGER NOT NULL,
                    PRIMARY KEY(`albumId`, `mediaId`),
                    FOREIGN KEY(`albumId`) REFERENCES `custom_albums`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE,
                    FOREIGN KEY(`mediaId`) REFERENCES `media_items`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE
                )
                """.trimIndent(),
            )
            conn.execSQL("CREATE INDEX `index_custom_album_items_albumId` ON `custom_album_items` (`albumId`)")
            conn.execSQL("CREATE INDEX `index_custom_album_items_mediaId` ON `custom_album_items` (`mediaId`)")
            conn.execSQL(
                """
                INSERT INTO `media_items`
                (id, fileName, relativePath, mimeType, sizeBytes, sha256, takenAtMillis, modifiedAtMillis, deviceId, storedFilePath, createdAtMillis, albumName, isFavorite, isPrivate)
                VALUES ('m1', 'sunset.jpg', '2026/08/sunset.jpg', 'image/jpeg', 1200, 'abc123', 1000, 1000, 'phone-1', 'C:\\backup\\sunset.jpg', 1000, 'Camera', 1, 0)
                """.trimIndent(),
            )
            conn.execSQL("PRAGMA user_version = 6")
        }

        val repo = MediaRepository(DesktopDatabaseFactory.open(dbFile))
        try {
            val migrated = repo.findMediaById("m1")
            assertNotNull(migrated)
            assertEquals("sunset.jpg", migrated.fileName)

            val record = SmartMediaIndexRecord(
                mediaId = "m1",
                contentSha256 = "abc123",
                width = 1920,
                height = 1080,
                tags = listOf("outdoor", "sunset", "sky"),
                ocrText = "BEACH BOARDWALK 2026",
                perceptualHash = "ff00ff00aa55aa55",
                blurScore = 142.5f,
                isBlurry = false,
                faceCount = 1,
                faceClusterId = "face_1",
                faceSignatureHex = "01020304",
                autoCategory = "Nature",
                indexedAtMillis = 2000L,
            )
            repo.upsertSmartIndex(record)

            val loaded = repo.findSmartIndex("m1")
            assertNotNull(loaded)
            assertEquals(listOf("outdoor", "sunset", "sky"), loaded.tags)
            assertEquals("BEACH BOARDWALK 2026", loaded.ocrText)
            assertEquals("face_1", loaded.faceClusterId)

            // Deleting the parent media row should cascade-delete its Smart Gallery index
            repo.deleteByIds(listOf("m1"))
            assertNull(repo.findSmartIndex("m1"))
        } finally {
            repo.close()
        }
    }
}
