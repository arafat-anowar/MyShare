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

    @Query("SELECT * FROM media_items WHERE sha256 = :sha256Lower AND trashedAtMillis IS NULL LIMIT 1")
    suspend fun findBySha256(sha256Lower: String): MediaEntity?

    @Query("SELECT * FROM media_items WHERE sha256 IN (:hashesLower) AND trashedAtMillis IS NULL")
    suspend fun findBySha256In(hashesLower: List<String>): List<MediaEntity>

    @Query("SELECT * FROM media_items WHERE id = :id LIMIT 1")
    suspend fun findById(id: String): MediaEntity?

    @Query("SELECT * FROM media_items WHERE id = :id AND trashedAtMillis IS NULL LIMIT 1")
    suspend fun findActiveById(id: String): MediaEntity?

    @Query("SELECT * FROM media_items WHERE id IN (:ids)")
    suspend fun findByIds(ids: List<String>): List<MediaEntity>

    @Query("SELECT * FROM media_items WHERE trashedAtMillis IS NULL AND isPrivate = 0 ORDER BY COALESCE(takenAtMillis, modifiedAtMillis) DESC, createdAtMillis DESC")
    suspend fun listAll(): List<MediaEntity>

    @Query("SELECT * FROM media_items WHERE trashedAtMillis IS NULL AND isPrivate = 0 ORDER BY COALESCE(takenAtMillis, modifiedAtMillis) DESC, createdAtMillis DESC")
    fun observeAll(): Flow<List<MediaEntity>>

    @Query("SELECT * FROM media_items WHERE trashedAtMillis IS NULL AND isPrivate = 1 ORDER BY COALESCE(takenAtMillis, modifiedAtMillis) DESC, createdAtMillis DESC")
    fun observePrivate(): Flow<List<MediaEntity>>

    @Query("SELECT * FROM media_items WHERE trashedAtMillis IS NULL AND isPrivate = 1 ORDER BY COALESCE(takenAtMillis, modifiedAtMillis) DESC, createdAtMillis DESC")
    suspend fun listPrivate(): List<MediaEntity>

    @Query("SELECT COUNT(*) FROM media_items WHERE trashedAtMillis IS NULL")
    suspend fun count(): Int

    @Query("UPDATE media_items SET isPrivate = :isPrivate WHERE id IN (:ids)")
    suspend fun setPrivateBatch(ids: List<String>, isPrivate: Boolean)

    @Query("SELECT * FROM media_items WHERE trashedAtMillis IS NOT NULL ORDER BY trashedAtMillis DESC")
    fun observeTrashed(): Flow<List<MediaEntity>>

    @Query("SELECT * FROM media_items WHERE trashedAtMillis IS NOT NULL ORDER BY trashedAtMillis DESC")
    suspend fun listTrashed(): List<MediaEntity>

    @Query("SELECT * FROM media_items WHERE trashedAtMillis IS NOT NULL AND trashedAtMillis <= :cutoffMillis")
    suspend fun listExpiredTrash(cutoffMillis: Long): List<MediaEntity>

    @Query("UPDATE media_items SET trashedAtMillis = :trashedAtMillis, trashOriginalPath = :originalPath, storedFilePath = :stagedPath WHERE id = :id")
    suspend fun markTrashed(id: String, trashedAtMillis: Long, originalPath: String, stagedPath: String)

    @Query("UPDATE media_items SET trashedAtMillis = NULL, trashOriginalPath = NULL, storedFilePath = :restoredPath WHERE id = :id")
    suspend fun restoreFromTrash(id: String, restoredPath: String)

    @Query("DELETE FROM media_items WHERE id IN (:ids)")
    suspend fun deleteByIds(ids: List<String>)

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

@Dao
interface CustomAlbumDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAlbum(album: CustomAlbumEntity)

    @Query("UPDATE custom_albums SET name = :name, updatedAtMillis = :updatedAtMillis WHERE id = :albumId")
    suspend fun renameAlbum(albumId: String, name: String, updatedAtMillis: Long): Int

    @Query("DELETE FROM custom_albums WHERE id = :albumId")
    suspend fun deleteAlbum(albumId: String)

    @Query("SELECT * FROM custom_albums ORDER BY updatedAtMillis DESC, name ASC")
    suspend fun listAlbums(): List<CustomAlbumEntity>

    @Query("SELECT * FROM custom_albums ORDER BY updatedAtMillis DESC, name ASC")
    fun observeAlbums(): Flow<List<CustomAlbumEntity>>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun addItems(items: List<CustomAlbumItemEntity>)

    @Query("DELETE FROM custom_album_items WHERE albumId = :albumId AND mediaId IN (:mediaIds)")
    suspend fun removeItems(albumId: String, mediaIds: List<String>)

    @Query("SELECT * FROM custom_album_items ORDER BY addedAtMillis DESC")
    suspend fun listAllLinks(): List<CustomAlbumItemEntity>

    @Query("SELECT * FROM custom_album_items ORDER BY addedAtMillis DESC")
    fun observeAllLinks(): Flow<List<CustomAlbumItemEntity>>
}

@Dao
interface SmartMediaIndexDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entry: SmartMediaIndexEntity)

    @Query("SELECT * FROM smart_media_index WHERE mediaId = :mediaId LIMIT 1")
    suspend fun findByMediaId(mediaId: String): SmartMediaIndexEntity?

    @Query("SELECT * FROM smart_media_index")
    suspend fun listAll(): List<SmartMediaIndexEntity>

    @Query("SELECT * FROM smart_media_index")
    fun observeAll(): Flow<List<SmartMediaIndexEntity>>

    @Query("DELETE FROM smart_media_index WHERE mediaId = :mediaId")
    suspend fun deleteByMediaId(mediaId: String)

    @Query("DELETE FROM smart_media_index")
    suspend fun clearAll()
}
