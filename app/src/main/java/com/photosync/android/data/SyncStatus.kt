package com.photosync.android.data

/**
 * Per-item backup status tracked in the local Room database.
 */
enum class SyncStatus {
    PENDING,
    UPLOADING,
    SYNCED,
    FAILED,
}
