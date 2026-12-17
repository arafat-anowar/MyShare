package com.photosync.android.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverters

import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

/**
 * Room database tracking synced media state, favorites, and album backup preferences.
 */
@Database(
    entities = [
        SyncMediaEntity::class,
        AlbumSelectionEntity::class,
    ],
    version = 2,
    exportSchema = false,
)
@TypeConverters(SyncConverters::class)
abstract class PhotoSyncDatabase : RoomDatabase() {
    abstract fun syncMediaDao(): SyncMediaDao
    abstract fun albumSelectionDao(): AlbumSelectionDao

    companion object {
        private const val DB_NAME = "photosync.db"

        val MIGRATION_1_2: Migration = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "ALTER TABLE sync_media ADD COLUMN isFavorite INTEGER NOT NULL DEFAULT 0",
                )
            }
        }

        @Volatile
        private var instance: PhotoSyncDatabase? = null

        fun getInstance(context: Context): PhotoSyncDatabase =
            instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    PhotoSyncDatabase::class.java,
                    DB_NAME,
                ).addMigrations(MIGRATION_1_2).build().also { db ->
                    instance = db
                }
            }
    }
}
