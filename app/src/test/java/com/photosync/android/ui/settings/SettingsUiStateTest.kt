package com.photosync.android.ui.settings

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SettingsUiStateTest {
    @Test
    fun `default settings state has safe defaults and unpaired state`() {
        val state = SettingsUiState()
        assertFalse(state.isPaired)
        assertTrue(state.wifiOnly)
        assertFalse(state.chargingOnly)
        assertTrue(state.backupVideos)
        assertEquals(ThemeMode.System, state.themeMode)
    }

    @Test
    fun `isPaired reflects non-blank paired PC name`() {
        assertFalse(SettingsUiState(pairedPcName = "  ").isPaired)
        assertTrue(SettingsUiState(pairedPcName = "Desktop-PC").isPaired)
    }
}
