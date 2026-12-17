package com.photosync.android.data

import androidx.room.TypeConverter

/**
 * Room type converters for [SyncStatus].
 */
class SyncConverters {
    @TypeConverter
    fun fromSyncStatus(status: SyncStatus): String = status.name

    @TypeConverter
    fun toSyncStatus(raw: String): SyncStatus =
        runCatching { SyncStatus.valueOf(raw) }.getOrDefault(SyncStatus.PENDING)
}
