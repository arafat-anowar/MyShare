package com.photosync.android.ui.home

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class HomeUiStateTest {
    @Test
    fun `sync thread is hidden when idle or all items complete`() {
        val idle = HomeUiState(totalPendingOrActive = 0, completedInBatch = 0)
        assertFalse(idle.isSyncThreadVisible)
        assertEquals(0f, idle.syncThreadProgress, 0.0001f)

        val finished = HomeUiState(totalPendingOrActive = 12, completedInBatch = 12)
        assertFalse(finished.isSyncThreadVisible)
        assertEquals(1f, finished.syncThreadProgress, 0.0001f)
    }

    @Test
    fun `sync thread is visible with proportional progress while syncing`() {
        val active = HomeUiState(totalPendingOrActive = 8, completedInBatch = 3)
        assertTrue(active.isSyncThreadVisible)
        assertEquals(0.375f, active.syncThreadProgress, 0.0001f)
    }
}
