package com.veylco.photosync.data

/**
 * Per-item backup status tracked in the local Room database.
 */
enum class SyncStatus {
    PENDING,
    UPLOADING,
    SYNCED,
    FAILED,
}
