package com.photosync.android.data

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * User-created virtual album stored locally in Room.
 */
@Entity(tableName = "custom_albums")
data class CustomAlbumEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0L,
    val name: String,
    val createdAtMillis: Long,
    val updatedAtMillis: Long,
)

/**
 * Many-to-many membership linking media items to user-created custom albums.
 */
@Entity(
    tableName = "custom_album_media",
    primaryKeys = ["albumId", "mediaStoreId"],
    indices = [
        Index(value = ["albumId"]),
        Index(value = ["mediaStoreId"]),
    ],
    foreignKeys = [
        ForeignKey(
            entity = CustomAlbumEntity::class,
            parentColumns = ["id"],
            childColumns = ["albumId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
)
data class CustomAlbumMediaCrossRef(
    val albumId: Long,
    val mediaStoreId: Long,
    val addedAtMillis: Long,
)

/**
 * User-created folder group organizing multiple device or custom albums together in AlbumsScreen.
 */
@Entity(tableName = "album_groups")
data class AlbumGroupEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0L,
    val name: String,
    val parentGroupId: Long? = null,
    val createdAtMillis: Long,
    val updatedAtMillis: Long,
)

/**
 * Associates device albums (`device:<albumName>`) or custom albums (`custom:<albumId>`) with an [AlbumGroupEntity].
 */
@Entity(
    tableName = "album_group_members",
    primaryKeys = ["groupId", "memberKey"],
    indices = [
        Index(value = ["groupId"]),
        Index(value = ["memberKey"]),
    ],
    foreignKeys = [
        ForeignKey(
            entity = AlbumGroupEntity::class,
            parentColumns = ["id"],
            childColumns = ["groupId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
)
data class AlbumGroupMemberEntity(
    val groupId: Long,
    val memberKey: String,
    val addedAtMillis: Long,
)
