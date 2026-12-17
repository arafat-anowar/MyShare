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
 * Measures backup drive capacity and PhotoSync's stored library footprint.
 */
object StorageUsageMonitor {

    fun inspect(
        backupFolder: Path,
        libraryItems: List<LibraryMediaItem> = emptyList(),
    ): StorageUsageStats {
        val store = findFileStore(backupFolder)
        val total = store?.totalSpace?.coerceAtLeast(0L) ?: 0L
        val usable = store?.usableSpace?.coerceAtLeast(0L) ?: 0L
        val used = (total - usable).coerceAtLeast(0L)
        val libraryBytes = libraryItems.sumOf { it.record.sizeBytes.coerceAtLeast(0L) }

        return StorageUsageStats(
            totalBytes = total,
            usableBytes = usable,
            usedBytes = used,
            libraryBytes = libraryBytes,
            libraryItemCount = libraryItems.size,
        )
    }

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
