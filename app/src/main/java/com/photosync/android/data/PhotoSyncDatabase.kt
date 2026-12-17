package com.photosync.android.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverters

/**
 * Room database tracking synced media state and album backup preferences.
 */
@Database(
    entities = [
        SyncMediaEntity::class,
        AlbumSelectionEntity::class,
    ],
    version = 1,
    exportSchema = false,
)
@TypeConverters(SyncConverters::class)
abstract class PhotoSyncDatabase : RoomDatabase() {
    abstract fun syncMediaDao(): SyncMediaDao
    abstract fun albumSelectionDao(): AlbumSelectionDao

    companion object {
        private const val DB_NAME = "photosync.db"

        @Volatile
        private var instance: PhotoSyncDatabase? = null

        fun getInstance(context: Context): PhotoSyncDatabase =
            instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    PhotoSyncDatabase::class.java,
                    DB_NAME,
                ).build().also { db ->
                    instance = db
                }
            }
    }
}
