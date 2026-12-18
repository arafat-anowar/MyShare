package com.photosync.desktop.data

import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.SQLiteConnection
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import androidx.sqlite.execSQL
import com.photosync.desktop.ui.theme.AppDataPaths
import kotlinx.coroutines.Dispatchers
import java.nio.file.Files
import java.nio.file.Path

@Database(
    entities = [
        MediaEntity::class,
        SyncSessionEntity::class,
        CustomAlbumEntity::class,
        CustomAlbumItemEntity::class,
        SmartMediaIndexEntity::class,
    ],
    version = 7,
    exportSchema = false,
)
abstract class PhotoSyncDesktopDatabase : RoomDatabase() {
    abstract fun mediaDao(): MediaDao
    abstract fun syncSessionDao(): SyncSessionDao
    abstract fun customAlbumDao(): CustomAlbumDao
    abstract fun smartMediaIndexDao(): SmartMediaIndexDao
}

object DesktopDatabaseMigrations {
    val MIGRATION_1_2: Migration = object : Migration(1, 2) {
        override fun migrate(connection: SQLiteConnection) {
            connection.execSQL("ALTER TABLE media_items ADD COLUMN isFavorite INTEGER NOT NULL DEFAULT 0")
        }
    }

    val MIGRATION_2_3: Migration = object : Migration(2, 3) {
        override fun migrate(connection: SQLiteConnection) {
            connection.execSQL(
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
            connection.execSQL(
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
            connection.execSQL(
                "CREATE INDEX IF NOT EXISTS `index_custom_album_items_albumId` ON `custom_album_items` (`albumId`)",
            )
            connection.execSQL(
                "CREATE INDEX IF NOT EXISTS `index_custom_album_items_mediaId` ON `custom_album_items` (`mediaId`)",
            )
        }
    }

    val MIGRATION_3_4: Migration = object : Migration(3, 4) {
        override fun migrate(connection: SQLiteConnection) {
            connection.execSQL("ALTER TABLE media_items ADD COLUMN trashedAtMillis INTEGER")
            connection.execSQL("ALTER TABLE media_items ADD COLUMN trashOriginalPath TEXT")
        }
    }

    val MIGRATION_4_5: Migration = object : Migration(4, 5) {
        override fun migrate(connection: SQLiteConnection) {
            connection.execSQL("ALTER TABLE media_items ADD COLUMN isPrivate INTEGER NOT NULL DEFAULT 0")
        }
    }

    val MIGRATION_5_6: Migration = object : Migration(5, 6) {
        override fun migrate(connection: SQLiteConnection) {
            connection.execSQL("ALTER TABLE media_items ADD COLUMN latitude REAL")
            connection.execSQL("ALTER TABLE media_items ADD COLUMN longitude REAL")
        }
    }

    val MIGRATION_6_7: Migration = object : Migration(6, 7) {
        override fun migrate(connection: SQLiteConnection) {
            connection.execSQL(
                """
                CREATE TABLE IF NOT EXISTS `smart_media_index` (
                    `mediaId` TEXT NOT NULL,
                    `contentSha256` TEXT NOT NULL,
                    `width` INTEGER NOT NULL,
                    `height` INTEGER NOT NULL,
                    `tagsCsv` TEXT NOT NULL,
                    `ocrText` TEXT NOT NULL,
                    `perceptualHash` TEXT NOT NULL,
                    `blurScore` REAL NOT NULL,
                    `isBlurry` INTEGER NOT NULL,
                    `faceCount` INTEGER NOT NULL,
                    `faceClusterId` TEXT,
                    `faceSignatureHex` TEXT,
                    `autoCategory` TEXT NOT NULL,
                    `indexedAtMillis` INTEGER NOT NULL,
                    PRIMARY KEY(`mediaId`),
                    FOREIGN KEY(`mediaId`) REFERENCES `media_items`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE
                )
                """.trimIndent(),
            )
            connection.execSQL(
                "CREATE INDEX IF NOT EXISTS `index_smart_media_index_perceptualHash` ON `smart_media_index` (`perceptualHash`)",
            )
            connection.execSQL(
                "CREATE INDEX IF NOT EXISTS `index_smart_media_index_faceClusterId` ON `smart_media_index` (`faceClusterId`)",
            )
            connection.execSQL(
                "CREATE INDEX IF NOT EXISTS `index_smart_media_index_blurScore` ON `smart_media_index` (`blurScore`)",
            )
        }
    }

    val ALL: Array<Migration> = arrayOf(
        MIGRATION_1_2,
        MIGRATION_2_3,
        MIGRATION_3_4,
        MIGRATION_4_5,
        MIGRATION_5_6,
        MIGRATION_6_7,
    )
}

object DesktopDatabaseFactory {
    fun open(
        dbPath: Path = AppDataPaths.appDataDir().resolve("photosync.db"),
    ): PhotoSyncDesktopDatabase {
        dbPath.parent?.let { Files.createDirectories(it) }
        return Room.databaseBuilder<PhotoSyncDesktopDatabase>(
            name = dbPath.toAbsolutePath().toString(),
        )
            .setDriver(BundledSQLiteDriver())
            .addMigrations(*DesktopDatabaseMigrations.ALL)
            .setQueryCoroutineContext(Dispatchers.IO)
            .build()
    }
}
