package com.photosync.desktop.model

import com.photosync.shared.protocol.RemoteMediaItem
import kotlinx.serialization.Serializable

/**
 * Paired Android phone record stored on the desktop PC.
 */
@Serializable
data class PairedDevice(
    val deviceId: String,
    val deviceName: String,
    val deviceKey: String,
    val pairedAtMillis: Long,
    val lastSeenMillis: Long? = null,
)

/**
 * Backed-up photo or video stored on the desktop PC.
 */
@Serializable
data class MediaItemRecord(
    val id: String,
    val fileName: String,
    val relativePath: String,
    val mimeType: String,
    val sizeBytes: Long,
    val sha256: String,
    val takenAtMillis: Long? = null,
    val modifiedAtMillis: Long,
    val deviceId: String,
    val storedFilePath: String,
    val createdAtMillis: Long,
) {
    fun toRemoteMediaItem(): RemoteMediaItem = RemoteMediaItem(
        id = id,
        fileName = fileName,
        relativePath = relativePath,
        mimeType = mimeType,
        sizeBytes = sizeBytes,
        sha256 = sha256,
        takenAtMillis = takenAtMillis,
        modifiedAtMillis = modifiedAtMillis,
    )
}

@Serializable
enum class SyncSessionStatus {
    RUNNING,
    COMPLETED,
    FAILED,
}

/**
 * History entry describing a backup session from a paired phone.
 */
@Serializable
data class SyncSessionRecord(
    val id: String,
    val deviceId: String,
    val deviceName: String,
    val startedAtMillis: Long,
    val finishedAtMillis: Long? = null,
    val fileCount: Int = 0,
    val totalBytes: Long = 0L,
    val status: SyncSessionStatus = SyncSessionStatus.RUNNING,
)
