package com.photosync.android.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface CustomAlbumDao {
    @Query("SELECT * FROM custom_albums ORDER BY updatedAtMillis DESC, id DESC")
    fun observeAlbums(): Flow<List<CustomAlbumEntity>>

    @Query("SELECT * FROM custom_album_media ORDER BY addedAtMillis DESC")
    fun observeAllMemberships(): Flow<List<CustomAlbumMediaCrossRef>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAlbum(album: CustomAlbumEntity): Long

    @Query("UPDATE custom_albums SET name = :newName, updatedAtMillis = :updatedAtMillis WHERE id = :albumId")
    suspend fun renameAlbum(albumId: Long, newName: String, updatedAtMillis: Long)

    @Query("DELETE FROM custom_albums WHERE id = :albumId")
    suspend fun deleteAlbum(albumId: Long)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun addMediaToAlbum(refs: List<CustomAlbumMediaCrossRef>)

    @Query("DELETE FROM custom_album_media WHERE albumId = :albumId AND mediaStoreId = :mediaStoreId")
    suspend fun removeMediaFromAlbum(albumId: Long, mediaStoreId: Long)

    @Query("SELECT * FROM album_groups ORDER BY updatedAtMillis DESC, id DESC")
    fun observeGroups(): Flow<List<AlbumGroupEntity>>

    @Query("SELECT * FROM album_group_members ORDER BY addedAtMillis DESC")
    fun observeAllGroupMembers(): Flow<List<AlbumGroupMemberEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertGroup(group: AlbumGroupEntity): Long

    @Query("UPDATE album_groups SET name = :newName, updatedAtMillis = :updatedAtMillis WHERE id = :groupId")
    suspend fun renameGroup(groupId: Long, newName: String, updatedAtMillis: Long)

    @Query("DELETE FROM album_groups WHERE id = :groupId")
    suspend fun deleteGroup(groupId: Long)

    @Query("SELECT * FROM album_groups WHERE id = :groupId LIMIT 1")
    suspend fun getGroupById(groupId: Long): AlbumGroupEntity?

    @Query("UPDATE album_groups SET parentGroupId = :newParentGroupId, updatedAtMillis = :updatedAtMillis WHERE parentGroupId = :oldParentGroupId")
    suspend fun reparentChildGroups(
        oldParentGroupId: Long,
        newParentGroupId: Long?,
        updatedAtMillis: Long,
    )

    @Query("UPDATE album_groups SET parentGroupId = :parentGroupId, updatedAtMillis = :updatedAtMillis WHERE id = :groupId")
    suspend fun updateGroupParent(
        groupId: Long,
        parentGroupId: Long?,
        updatedAtMillis: Long,
    )

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun addMembersToGroup(members: List<AlbumGroupMemberEntity>)

    @Query("DELETE FROM album_group_members WHERE groupId = :groupId AND memberKey IN (:memberKeys)")
    suspend fun removeMembersFromGroup(groupId: Long, memberKeys: List<String>)
}
