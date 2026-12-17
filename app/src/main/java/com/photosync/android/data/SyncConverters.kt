package com.photosync.android.data

import androidx.room.TypeConverter
import com.photosync.shared.protocol.AiOperationType
import com.photosync.shared.protocol.AiRemoteJobStatus

/**
 * Room type converters for [SyncStatus], [AiOperationType], and [AiRemoteJobStatus].
 */
class SyncConverters {
    @TypeConverter
    fun fromSyncStatus(status: SyncStatus): String = status.name

    @TypeConverter
    fun toSyncStatus(raw: String): SyncStatus =
        runCatching { SyncStatus.valueOf(raw) }.getOrDefault(SyncStatus.PENDING)

    @TypeConverter
    fun fromAiOperationType(operation: AiOperationType): String = operation.name

    @TypeConverter
    fun toAiOperationType(raw: String): AiOperationType =
        runCatching { AiOperationType.valueOf(raw) }.getOrDefault(AiOperationType.ENHANCE)

    @TypeConverter
    fun fromAiRemoteJobStatus(status: AiRemoteJobStatus): String = status.name

    @TypeConverter
    fun toAiRemoteJobStatus(raw: String): AiRemoteJobStatus =
        runCatching { AiRemoteJobStatus.valueOf(raw) }.getOrDefault(AiRemoteJobStatus.QUEUED)
}
