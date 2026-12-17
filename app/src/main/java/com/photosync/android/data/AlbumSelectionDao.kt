package com.photosync.android.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface AlbumSelectionDao {
    @Query("SELECT * FROM album_selection ORDER BY albumName ASC")
    fun observeAll(): Flow<List<AlbumSelectionEntity>>

    @Query("SELECT albumName FROM album_selection WHERE enabled = 1")
    suspend fun getEnabledAlbumNames(): List<String>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertMissing(albums: List<AlbumSelectionEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(album: AlbumSelectionEntity)
}
