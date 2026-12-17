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
