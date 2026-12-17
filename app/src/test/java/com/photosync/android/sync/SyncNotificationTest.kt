package com.photosync.android.sync

import org.junit.Assert.assertEquals
import org.junit.Test

class SyncNotificationTest {

    @Test
    fun `progress title formats active item count`() {
        assertEquals(
            "Checking for new media",
            SyncNotificationManager.formatProgressTitle(0, 0),
        )
        assertEquals(
            "Backing up 1 of 10",
            SyncNotificationManager.formatProgressTitle(0, 10),
        )
        assertEquals(
            "Backing up 10 of 10",
            SyncNotificationManager.formatProgressTitle(10, 10),
        )
    }

    @Test
    fun `completion summary handles success and partial failures`() {
        assertEquals("Backup complete", SyncNotificationManager.formatCompletionTitle(0))
        assertEquals("Backup finished with issues", SyncNotificationManager.formatCompletionTitle(2))
        assertEquals(
            "1 item safely backed up to your PC",
            SyncNotificationManager.formatCompletionText(1, 0),
        )
        assertEquals(
            "5 backed up, 2 failed",
            SyncNotificationManager.formatCompletionText(5, 2),
        )
    }
}
