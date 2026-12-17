package com.photosync.android.ui.viewer

import com.photosync.android.data.SyncMediaEntity
import com.photosync.android.data.SyncStatus
import org.junit.Assert.assertEquals
import org.junit.Test

class MediaInfoFormatterTest {

    @Test
    fun `formatSize, formatResolution, and formatCamera format edge cases cleanly`() {
        assertEquals("512 B", MediaInfoFormatter.formatSize(512L))
        assertEquals("2.0 MB", MediaInfoFormatter.formatSize(2L * 1024L * 1024L))
        assertEquals("4032 × 3024", MediaInfoFormatter.formatResolution(4032, 3024))
        assertEquals("Unavailable", MediaInfoFormatter.formatResolution(0, 0))
        assertEquals("Samsung SM-A166P", MediaInfoFormatter.formatCamera("Samsung", "SM-A166P"))
        assertEquals("Google Pixel 9", MediaInfoFormatter.formatCamera("Google", "Google Pixel 9"))
        assertEquals("Unavailable", MediaInfoFormatter.formatCamera(null, " "))
    }

    @Test
    fun `formatBackupPath appends sync state label`() {
        val synced = SyncMediaEntity(
            mediaStoreId = 1L,
            contentUri = "content://media/1",
            displayName = "IMG_1.jpg",
            albumName = "Camera",
            relativePath = "DCIM/Camera/",
            mimeType = "image/jpeg",
            sizeBytes = 100L,
            modifiedAtMillis = 100L,
            syncStatus = SyncStatus.SYNCED,
        )
        assertEquals("DCIM/Camera/IMG_1.jpg (Backed up)", MediaInfoFormatter.formatBackupPath(synced))
    }
}
