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
    entities = [MediaEntity::class, SyncSessionEntity::class],
    version = 2,
    exportSchema = false,
)
abstract class PhotoSyncDesktopDatabase : RoomDatabase() {
    abstract fun mediaDao(): MediaDao
    abstract fun syncSessionDao(): SyncSessionDao
}

object DesktopDatabaseMigrations {
    val MIGRATION_1_2: Migration = object : Migration(1, 2) {
        override fun migrate(connection: SQLiteConnection) {
            connection.execSQL("ALTER TABLE media_items ADD COLUMN isFavorite INTEGER NOT NULL DEFAULT 0")
        }
    }

    val ALL: Array<Migration> = arrayOf(MIGRATION_1_2)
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
