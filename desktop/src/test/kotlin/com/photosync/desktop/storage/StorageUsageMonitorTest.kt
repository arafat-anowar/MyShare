package com.photosync.desktop.storage

import com.photosync.desktop.data.LibraryMediaItem
import com.photosync.desktop.model.MediaItemRecord
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class StorageUsageMonitorTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun `measures drive space even for nested non-existent backup folder and sums library bytes`() {
        val uncreatedSubdir = tempFolder.root.toPath().resolve("PhotoSync").resolve("Nested")
        val items = listOf(
            LibraryMediaItem(
                MediaItemRecord(
                    id = "1",
                    fileName = "a.jpg",
                    relativePath = "2026/12/a.jpg",
                    mimeType = "image/jpeg",
                    sizeBytes = 1_500L,
                    sha256 = "a".repeat(64),
                    takenAtMillis = 1000L,
                    modifiedAtMillis = 1000L,
                    deviceId = "d1",
                    storedFilePath = "a.jpg",
                    createdAtMillis = 1000L,
                ),
            ),
            LibraryMediaItem(
                MediaItemRecord(
                    id = "2",
                    fileName = "b.mp4",
                    relativePath = "2026/12/b.mp4",
                    mimeType = "video/mp4",
                    sizeBytes = 2_500L,
                    sha256 = "b".repeat(64),
                    takenAtMillis = 2000L,
                    modifiedAtMillis = 2000L,
                    deviceId = "d1",
                    storedFilePath = "b.mp4",
                    createdAtMillis = 2000L,
                ),
            ),
        )

        val stats = StorageUsageMonitor.inspect(uncreatedSubdir, items)
        assertTrue(stats.totalBytes > 0L)
        assertTrue(stats.usableBytes >= 0L)
        assertTrue(stats.usedBytes <= stats.totalBytes)
        assertEquals(4_000L, stats.libraryBytes)
        assertEquals(2, stats.libraryItemCount)
        assertTrue(stats.toSidebarState().usedFraction in 0f..1f)
    }
}
