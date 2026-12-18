package com.photosync.desktop.data

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import com.photosync.desktop.model.MediaItemRecord
import com.photosync.desktop.model.SyncSessionRecord
import com.photosync.desktop.model.SyncSessionStatus

@Entity(
    tableName = "media_items",
    indices = [
        Index(value = ["sha256"]),
        Index(value = ["createdAtMillis"]),
    ],
)
data class MediaEntity(
    @PrimaryKey val id: String,
    val fileName: String,
    val relativePath: String,
    val mimeType: String,
    val sizeBytes: Long,
    val sha256: String,
    val takenAtMillis: Long?,
    val modifiedAtMillis: Long,
    val deviceId: String,
    val storedFilePath: String,
    val createdAtMillis: Long,
    val albumName: String? = null,
    val isFavorite: Boolean = false,
    val trashedAtMillis: Long? = null,
    val trashOriginalPath: String? = null,
    val isPrivate: Boolean = false,
    val latitude: Double? = null,
    val longitude: Double? = null,
) {
    fun toRecord(): MediaItemRecord = MediaItemRecord(
        id = id,
        fileName = fileName,
        relativePath = relativePath,
        mimeType = mimeType,
        sizeBytes = sizeBytes,
        sha256 = sha256,
        takenAtMillis = takenAtMillis,
        modifiedAtMillis = modifiedAtMillis,
        deviceId = deviceId,
        storedFilePath = storedFilePath,
        createdAtMillis = createdAtMillis,
    )
}

fun MediaItemRecord.toEntity(
    albumName: String? = null,
    isFavorite: Boolean = false,
    trashedAtMillis: Long? = null,
    trashOriginalPath: String? = null,
    isPrivate: Boolean = false,
    latitude: Double? = null,
    longitude: Double? = null,
): MediaEntity = MediaEntity(
    id = id,
    fileName = fileName,
    relativePath = relativePath,
    mimeType = mimeType,
    sizeBytes = sizeBytes,
    sha256 = sha256.lowercase(),
    takenAtMillis = takenAtMillis,
    modifiedAtMillis = modifiedAtMillis,
    deviceId = deviceId,
    storedFilePath = storedFilePath,
    createdAtMillis = createdAtMillis,
    albumName = albumName,
    isFavorite = isFavorite,
    trashedAtMillis = trashedAtMillis,
    trashOriginalPath = trashOriginalPath,
    isPrivate = isPrivate,
    latitude = latitude,
    longitude = longitude,
)

@Entity(tableName = "sync_sessions")
data class SyncSessionEntity(
    @PrimaryKey val id: String,
    val deviceId: String,
    val deviceName: String,
    val startedAtMillis: Long,
    val finishedAtMillis: Long?,
    val fileCount: Int,
    val totalBytes: Long,
    val status: String,
) {
    fun toRecord(): SyncSessionRecord = SyncSessionRecord(
        id = id,
        deviceId = deviceId,
        deviceName = deviceName,
        startedAtMillis = startedAtMillis,
        finishedAtMillis = finishedAtMillis,
        fileCount = fileCount,
        totalBytes = totalBytes,
        status = runCatching { SyncSessionStatus.valueOf(status) }.getOrDefault(SyncSessionStatus.COMPLETED),
    )
}

fun SyncSessionRecord.toEntity(): SyncSessionEntity = SyncSessionEntity(
    id = id,
    deviceId = deviceId,
    deviceName = deviceName,
    startedAtMillis = startedAtMillis,
    finishedAtMillis = finishedAtMillis,
    fileCount = fileCount,
    totalBytes = totalBytes,
    status = status.name,
)

@Entity(tableName = "custom_albums")
data class CustomAlbumEntity(
    @PrimaryKey val id: String,
    val name: String,
    val createdAtMillis: Long,
    val updatedAtMillis: Long,
)

@Entity(
    tableName = "custom_album_items",
    primaryKeys = ["albumId", "mediaId"],
    foreignKeys = [
        ForeignKey(
            entity = CustomAlbumEntity::class,
            parentColumns = ["id"],
            childColumns = ["albumId"],
            onDelete = ForeignKey.CASCADE,
        ),
        ForeignKey(
            entity = MediaEntity::class,
            parentColumns = ["id"],
            childColumns = ["mediaId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [
        Index(value = ["albumId"]),
        Index(value = ["mediaId"]),
    ],
)
data class CustomAlbumItemEntity(
    val albumId: String,
    val mediaId: String,
    val addedAtMillis: Long,
)

@Entity(
    tableName = "smart_media_index",
    foreignKeys = [
        ForeignKey(
            entity = MediaEntity::class,
            parentColumns = ["id"],
            childColumns = ["mediaId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [
        Index(value = ["perceptualHash"]),
        Index(value = ["faceClusterId"]),
        Index(value = ["blurScore"]),
    ],
)
data class SmartMediaIndexEntity(
    @PrimaryKey val mediaId: String,
    val contentSha256: String,
    val width: Int,
    val height: Int,
    val tagsCsv: String,
    val ocrText: String,
    val perceptualHash: String,
    val blurScore: Float,
    val isBlurry: Boolean,
    val faceCount: Int,
    val faceClusterId: String?,
    val faceSignatureHex: String?,
    val autoCategory: String,
    val indexedAtMillis: Long,
) {
    fun toRecord(): SmartMediaIndexRecord = SmartMediaIndexRecord(
        mediaId = mediaId,
        contentSha256 = contentSha256,
        width = width,
        height = height,
        tags = tagsCsv.split(',')
            .map { it.trim() }
            .filter { it.isNotEmpty() },
        ocrText = ocrText,
        perceptualHash = perceptualHash,
        blurScore = blurScore,
        isBlurry = isBlurry,
        faceCount = faceCount,
        faceClusterId = faceClusterId,
        faceSignatureHex = faceSignatureHex,
        autoCategory = autoCategory,
        indexedAtMillis = indexedAtMillis,
    )
}

data class SmartMediaIndexRecord(
    val mediaId: String,
    val contentSha256: String,
    val width: Int,
    val height: Int,
    val tags: List<String>,
    val ocrText: String,
    val perceptualHash: String,
    val blurScore: Float,
    val isBlurry: Boolean,
    val faceCount: Int,
    val faceClusterId: String?,
    val faceSignatureHex: String?,
    val autoCategory: String,
    val indexedAtMillis: Long,
) {
    fun toEntity(): SmartMediaIndexEntity = SmartMediaIndexEntity(
        mediaId = mediaId,
        contentSha256 = contentSha256,
        width = width,
        height = height,
        tagsCsv = tags.map { it.trim().lowercase() }.filter { it.isNotEmpty() }.distinct().joinToString(","),
        ocrText = ocrText,
        perceptualHash = perceptualHash,
        blurScore = blurScore,
        isBlurry = isBlurry,
        faceCount = faceCount,
        faceClusterId = faceClusterId,
        faceSignatureHex = faceSignatureHex,
        autoCategory = autoCategory,
        indexedAtMillis = indexedAtMillis,
    )
}
