package com.photosync.android.data

import androidx.room.Entity
import androidx.room.PrimaryKey

/**
 * Per-album backup opt-in state.
 */
@Entity(tableName = "album_selection")
data class AlbumSelectionEntity(
    @PrimaryKey
    val albumName: String,
    val enabled: Boolean = true,
    val updatedAtMillis: Long = System.currentTimeMillis(),
)
