package com.photosync.android.ui.home

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PhotoGridConfigTest {

    @Test
    fun `pinch column adjustment clamps between 2 and 5 columns`() {
        assertEquals(2, PhotoGridConfig.adjustColumnsForPinch(3, 1.3f))
        assertEquals(2, PhotoGridConfig.adjustColumnsForPinch(2, 1.5f))
        assertEquals(4, PhotoGridConfig.adjustColumnsForPinch(3, 0.7f))
        assertEquals(5, PhotoGridConfig.adjustColumnsForPinch(5, 0.5f))
        assertEquals(3, PhotoGridConfig.adjustColumnsForPinch(3, 1.05f))
    }

    @Test
    fun `formatDuration formats mm_ss and returns null for non-positive`() {
        assertNull(PhotoGridConfig.formatDuration(null))
        assertNull(PhotoGridConfig.formatDuration(0L))
        assertEquals("0:09", PhotoGridConfig.formatDuration(9_000L))
        assertEquals("2:05", PhotoGridConfig.formatDuration(125_000L))
    }
}
