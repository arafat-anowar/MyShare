package com.photosync.desktop.data

import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import com.photosync.desktop.ui.theme.AppDataPaths
import kotlinx.coroutines.Dispatchers
import java.nio.file.Files
import java.nio.file.Path

@Database(
    entities = [MediaEntity::class, SyncSessionEntity::class],
    version = 1,
    exportSchema = false,
)
abstract class PhotoSyncDesktopDatabase : RoomDatabase() {
    abstract fun mediaDao(): MediaDao
    abstract fun syncSessionDao(): SyncSessionDao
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
            .setQueryCoroutineContext(Dispatchers.IO)
            .build()
    }
}
