package com.photosync.desktop.storage

import com.photosync.desktop.data.LibraryMediaItem
import com.photosync.desktop.ui.components.SidebarStorageState
import java.nio.file.FileStore
import java.nio.file.Files
import java.nio.file.Path

data class StorageUsageStats(
    val totalBytes: Long = 0L,
    val usableBytes: Long = 0L,
    val usedBytes: Long = 0L,
    val libraryBytes: Long = 0L,
    val libraryItemCount: Int = 0,
    val lowSpaceWarning: Boolean = false,
) {
    fun toSidebarState(): SidebarStorageState = SidebarStorageState(
        usedBytes = usedBytes,
        totalBytes = totalBytes,
        lowSpaceWarning = lowSpaceWarning,
    )
}

/**
 * Measures backup drive capacity, PhotoSync's stored library footprint, and low-disk thresholds.
 */
object StorageUsageMonitor {

    const val DEFAULT_LOW_SPACE_BYTES: Long = 2L * 1024L * 1024L * 1024L // 2 GB
    const val DEFAULT_LOW_SPACE_RATIO: Double = 0.05
    const val DEFAULT_UPLOAD_RESERVE_BYTES: Long = 64L * 1024L * 1024L // 64 MB

    fun inspect(
        backupFolder: Path,
        libraryItems: List<LibraryMediaItem> = emptyList(),
        lowSpaceThresholdBytes: Long = DEFAULT_LOW_SPACE_BYTES,
    ): StorageUsageStats {
        val store = findFileStore(backupFolder)
        val total = store?.totalSpace?.coerceAtLeast(0L) ?: 0L
        val usable = store?.usableSpace?.coerceAtLeast(0L) ?: 0L
        val used = (total - usable).coerceAtLeast(0L)
        val libraryBytes = libraryItems.sumOf { it.record.sizeBytes.coerceAtLeast(0L) }
        val lowSpace = isLowDiskSpace(
            usableBytes = usable,
            totalBytes = total,
            minFreeBytes = lowSpaceThresholdBytes,
        )

        return StorageUsageStats(
            totalBytes = total,
            usableBytes = usable,
            usedBytes = used,
            libraryBytes = libraryBytes,
            libraryItemCount = libraryItems.size,
            lowSpaceWarning = lowSpace,
        )
    }

    fun isLowDiskSpace(
        usableBytes: Long,
        totalBytes: Long,
        minFreeBytes: Long = DEFAULT_LOW_SPACE_BYTES,
    ): Boolean {
        if (totalBytes <= 0L) return false
        val freeRatio = usableBytes.toDouble() / totalBytes.toDouble()
        return usableBytes < minFreeBytes || freeRatio < DEFAULT_LOW_SPACE_RATIO
    }

    fun hasSpaceForUpload(
        usableBytes: Long,
        incomingBytes: Long,
        reserveBytes: Long = DEFAULT_UPLOAD_RESERVE_BYTES,
    ): Boolean = usableBytes >= incomingBytes.coerceAtLeast(0L) + reserveBytes

    fun usableBytesAt(path: Path): Long =
        findFileStore(path)?.usableSpace?.coerceAtLeast(0L) ?: Long.MAX_VALUE

    fun findFileStore(path: Path): FileStore? {
        var current: Path? = path.toAbsolutePath().normalize()
        while (current != null) {
            if (Files.exists(current)) {
                return runCatching { Files.getFileStore(current) }.getOrNull()
            }
            current = current.parent
        }
        return null
    }
}
