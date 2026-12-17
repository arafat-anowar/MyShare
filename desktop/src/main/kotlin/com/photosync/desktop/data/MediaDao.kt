package com.photosync.desktop.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface MediaDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(item: MediaEntity)

    @Query("SELECT * FROM media_items WHERE sha256 = :sha256Lower LIMIT 1")
    suspend fun findBySha256(sha256Lower: String): MediaEntity?

    @Query("SELECT * FROM media_items WHERE sha256 IN (:hashesLower)")
    suspend fun findBySha256In(hashesLower: List<String>): List<MediaEntity>

    @Query("SELECT * FROM media_items WHERE id = :id LIMIT 1")
    suspend fun findById(id: String): MediaEntity?

    @Query("SELECT * FROM media_items ORDER BY COALESCE(takenAtMillis, modifiedAtMillis) DESC, createdAtMillis DESC")
    suspend fun listAll(): List<MediaEntity>

    @Query("SELECT * FROM media_items ORDER BY COALESCE(takenAtMillis, modifiedAtMillis) DESC, createdAtMillis DESC")
    fun observeAll(): Flow<List<MediaEntity>>

    @Query("SELECT COUNT(*) FROM media_items")
    suspend fun count(): Int

    @Query("UPDATE media_items SET isFavorite = :favorite WHERE id = :id")
    suspend fun setFavorite(id: String, favorite: Boolean)

    @Query("UPDATE media_items SET isFavorite = :favorite WHERE id IN (:ids)")
    suspend fun setFavoriteBatch(ids: List<String>, favorite: Boolean)
}

@Dao
interface SyncSessionDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(session: SyncSessionEntity)

    @Query("SELECT * FROM sync_sessions ORDER BY startedAtMillis DESC")
    suspend fun listAll(): List<SyncSessionEntity>

    @Query("SELECT * FROM sync_sessions ORDER BY startedAtMillis DESC")
    fun observeAll(): Flow<List<SyncSessionEntity>>
}
