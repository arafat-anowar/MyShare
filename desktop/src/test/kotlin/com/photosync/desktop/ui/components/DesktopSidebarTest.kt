package com.photosync.desktop.ui.components

import androidx.compose.ui.unit.dp
import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class DesktopSidebarTest {
    @Test
    fun `sidebar collapses below 900dp and expands at 900dp and above`() {
        assertTrue(SidebarLayoutMetrics.isCollapsed(800.dp))
        assertTrue(SidebarLayoutMetrics.isCollapsed(899.dp))
        assertFalse(SidebarLayoutMetrics.isCollapsed(900.dp))
        assertFalse(SidebarLayoutMetrics.isCollapsed(1120.dp))

        assertEquals(64.dp, SidebarLayoutMetrics.widthForWindow(850.dp))
        assertEquals(220.dp, SidebarLayoutMetrics.widthForWindow(900.dp))
    }

    @Test
    fun `storage state computes clamped fraction and readable summary`() {
        val unset = SidebarStorageState()
        assertEquals(0f, unset.usedFraction)
        assertEquals("Backup drive not set", unset.summaryLabel())

        val halfUsed = SidebarStorageState(
            usedBytes = 50L * 1024 * 1024 * 1024,
            totalBytes = 100L * 1024 * 1024 * 1024,
        )
        assertEquals(0.5f, halfUsed.usedFraction)
        assertEquals("50.0 GB / 100.0 GB", halfUsed.summaryLabel())
    }
}
