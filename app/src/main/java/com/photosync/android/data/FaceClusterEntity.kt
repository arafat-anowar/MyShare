package com.photosync.android.data

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * Group of visually matching human faces clustered across the device library.
 */
@Entity(tableName = "face_clusters")
data class FaceClusterEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0L,
    val label: String,
    val coverMediaStoreId: Long,
    val coverContentUri: String,
    val signatureHex: String,
    val photoCount: Int = 1,
    val updatedAtMillis: Long = System.currentTimeMillis(),
)

/**
 * Many-to-many link associating detected face clusters with media items.
 */
@Entity(
    tableName = "face_cluster_media",
    primaryKeys = ["clusterId", "mediaStoreId"],
    foreignKeys = [
        ForeignKey(
            entity = FaceClusterEntity::class,
            parentColumns = ["id"],
            childColumns = ["clusterId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [
        Index(value = ["clusterId"]),
        Index(value = ["mediaStoreId"]),
    ],
)
data class FaceClusterMediaCrossRef(
    val clusterId: Long,
    val mediaStoreId: Long,
)
