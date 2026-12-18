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
        CustomAlbumEntity::class,
        CustomAlbumMediaCrossRef::class,
        AiJobEntity::class,
        FaceClusterEntity::class,
        FaceClusterMediaCrossRef::class,
        AlbumGroupEntity::class,
        AlbumGroupMemberEntity::class,
    ],
    version = 11,
    exportSchema = false,
)
@TypeConverters(SyncConverters::class)
abstract class PhotoSyncDatabase : RoomDatabase() {
    abstract fun syncMediaDao(): SyncMediaDao
    abstract fun albumSelectionDao(): AlbumSelectionDao
    abstract fun customAlbumDao(): CustomAlbumDao
    abstract fun aiJobDao(): AiJobDao
    abstract fun faceClusterDao(): FaceClusterDao

    companion object {
        private const val DB_NAME = "photosync.db"

        val MIGRATION_1_2: Migration = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "ALTER TABLE sync_media ADD COLUMN isFavorite INTEGER NOT NULL DEFAULT 0",
                )
            }
        }

        val MIGRATION_2_3: Migration = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS custom_albums (
                        id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        name TEXT NOT NULL,
                        createdAtMillis INTEGER NOT NULL,
                        updatedAtMillis INTEGER NOT NULL
                    )
                    """.trimIndent(),
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS custom_album_media (
                        albumId INTEGER NOT NULL,
                        mediaStoreId INTEGER NOT NULL,
                        addedAtMillis INTEGER NOT NULL,
                        PRIMARY KEY(albumId, mediaStoreId),
                        FOREIGN KEY(albumId) REFERENCES custom_albums(id) ON UPDATE NO ACTION ON DELETE CASCADE
                    )
                    """.trimIndent(),
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS index_custom_album_media_albumId ON custom_album_media(albumId)",
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS index_custom_album_media_mediaStoreId ON custom_album_media(mediaStoreId)",
                )
            }
        }

        val MIGRATION_3_4: Migration = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "ALTER TABLE sync_media ADD COLUMN trashedAtMillis INTEGER",
                )
            }
        }

        val MIGRATION_4_5: Migration = object : Migration(4, 5) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "ALTER TABLE sync_media ADD COLUMN isHidden INTEGER NOT NULL DEFAULT 0",
                )
            }
        }

        val MIGRATION_5_6: Migration = object : Migration(5, 6) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE sync_media ADD COLUMN latitude REAL")
                db.execSQL("ALTER TABLE sync_media ADD COLUMN longitude REAL")
                db.execSQL(
                    "ALTER TABLE sync_media ADD COLUMN locationIndexed INTEGER NOT NULL DEFAULT 0",
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS index_sync_media_latitude_longitude ON sync_media(latitude, longitude)",
                )
            }
        }

        val MIGRATION_6_7: Migration = object : Migration(6, 7) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS ai_jobs (
                        id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        mediaStoreId INTEGER NOT NULL,
                        contentUri TEXT NOT NULL,
                        displayName TEXT NOT NULL,
                        operation TEXT NOT NULL,
                        remoteJobId TEXT,
                        status TEXT NOT NULL,
                        progressPercent INTEGER NOT NULL,
                        statusMessage TEXT,
                        errorMessage TEXT,
                        maskStrokesCount INTEGER NOT NULL,
                        intensity REAL NOT NULL,
                        resultLocalPath TEXT,
                        createdAtMillis INTEGER NOT NULL,
                        updatedAtMillis INTEGER NOT NULL
                    )
                    """.trimIndent(),
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS index_ai_jobs_mediaStoreId ON ai_jobs(mediaStoreId)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_ai_jobs_status ON ai_jobs(status)")
            }
        }

        val MIGRATION_7_8: Migration = object : Migration(7, 8) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE ai_jobs ADD COLUMN prompt TEXT")
                db.execSQL("ALTER TABLE ai_jobs ADD COLUMN expandDirection TEXT")
                db.execSQL("ALTER TABLE ai_jobs ADD COLUMN stylePreset TEXT")
            }
        }

        val MIGRATION_8_9: Migration = object : Migration(8, 9) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE sync_media ADD COLUMN perceptualHash TEXT")
                db.execSQL("ALTER TABLE sync_media ADD COLUMN blurScore REAL")
                db.execSQL("ALTER TABLE sync_media ADD COLUMN faceCount INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE sync_media ADD COLUMN sceneTags TEXT")
                db.execSQL("ALTER TABLE sync_media ADD COLUMN ocrText TEXT")
                db.execSQL("ALTER TABLE sync_media ADD COLUMN smartIndexed INTEGER NOT NULL DEFAULT 0")
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS face_clusters (
                        id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        label TEXT NOT NULL,
                        coverMediaStoreId INTEGER NOT NULL,
                        coverContentUri TEXT NOT NULL,
                        signatureHex TEXT NOT NULL,
                        photoCount INTEGER NOT NULL,
                        updatedAtMillis INTEGER NOT NULL
                    )
                    """.trimIndent(),
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS face_cluster_media (
                        clusterId INTEGER NOT NULL,
                        mediaStoreId INTEGER NOT NULL,
                        PRIMARY KEY(clusterId, mediaStoreId),
                        FOREIGN KEY(clusterId) REFERENCES face_clusters(id) ON UPDATE NO ACTION ON DELETE CASCADE
                    )
                    """.trimIndent(),
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS index_face_cluster_media_clusterId ON face_cluster_media(clusterId)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_face_cluster_media_mediaStoreId ON face_cluster_media(mediaStoreId)")
            }
        }

        val MIGRATION_9_10: Migration = object : Migration(9, 10) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS album_groups (
                        id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        name TEXT NOT NULL,
                        createdAtMillis INTEGER NOT NULL,
                        updatedAtMillis INTEGER NOT NULL
                    )
                    """.trimIndent(),
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS album_group_members (
                        groupId INTEGER NOT NULL,
                        memberKey TEXT NOT NULL,
                        addedAtMillis INTEGER NOT NULL,
                        PRIMARY KEY(groupId, memberKey),
                        FOREIGN KEY(groupId) REFERENCES album_groups(id) ON UPDATE NO ACTION ON DELETE CASCADE
                    )
                    """.trimIndent(),
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS index_album_group_members_groupId ON album_group_members(groupId)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_album_group_members_memberKey ON album_group_members(memberKey)")
            }
        }

        val MIGRATION_10_11: Migration = object : Migration(10, 11) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE album_groups ADD COLUMN parentGroupId INTEGER")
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
                ).addMigrations(
                    MIGRATION_1_2,
                    MIGRATION_2_3,
                    MIGRATION_3_4,
                    MIGRATION_4_5,
                    MIGRATION_5_6,
                    MIGRATION_6_7,
                    MIGRATION_7_8,
                    MIGRATION_8_9,
                    MIGRATION_9_10,
                    MIGRATION_10_11,
                ).build().also { db ->
                    instance = db
                }
            }
    }
}
