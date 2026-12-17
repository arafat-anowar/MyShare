package com.photosync.desktop

import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class DesktopAppConfigTest {
    @Test
    fun `window minimums match design specification`() {
        assertEquals(800, DesktopAppConfig.MIN_WINDOW_WIDTH)
        assertEquals(600, DesktopAppConfig.MIN_WINDOW_HEIGHT)
        assertTrue(DesktopAppConfig.DEFAULT_WINDOW_WIDTH >= DesktopAppConfig.MIN_WINDOW_WIDTH)
        assertTrue(DesktopAppConfig.DEFAULT_WINDOW_HEIGHT >= DesktopAppConfig.MIN_WINDOW_HEIGHT)
    }

    @Test
    fun `desktop module links shared protocol version`() {
        assertEquals(1, DesktopAppConfig.protocolVersion)
    }
}
