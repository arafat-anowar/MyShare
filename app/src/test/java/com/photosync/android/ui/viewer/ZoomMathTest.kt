package com.photosync.android.ui.viewer

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.unit.IntSize
import org.junit.Assert.assertEquals
import org.junit.Test

class ZoomMathTest {

    @Test
    fun `clampScale keeps zoom within 1x to 5x`() {
        assertEquals(1f, ZoomMath.clampScale(0.5f), 0.0001f)
        assertEquals(2.5f, ZoomMath.clampScale(2.5f), 0.0001f)
        assertEquals(5f, ZoomMath.clampScale(8f), 0.0001f)
    }

    @Test
    fun `clampOffset resets at 1x and bounds pan at 2x`() {
        val size = IntSize(1000, 2000)
        assertEquals(Offset.Zero, ZoomMath.clampOffset(Offset(100f, -200f), 1f, size))

        // At 2x scale, maxX = 500, maxY = 1000
        val clamped = ZoomMath.clampOffset(Offset(800f, -1500f), 2f, size)
        assertEquals(Offset(500f, -1000f), clamped)
    }
}
