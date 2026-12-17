package com.photosync.desktop.ui.screens

import org.junit.Test
import kotlin.test.assertEquals

class KeyboardNavigationTest {

    @Test
    fun `estimates adaptive column count from container width and thumbnail size`() {
        assertEquals(4, GridNavigationMath.estimateColumnCount(availableWidthDp = 800f, minThumbnailDp = 180f))
        assertEquals(1, GridNavigationMath.estimateColumnCount(availableWidthDp = 100f, minThumbnailDp = 180f))
    }

    @Test
    fun `arrow navigation moves across rows and clamps within grid bounds`() {
        // 10 items in 4-column layout
        assertEquals(0, GridNavigationMath.moveSelectionIndex(-1, 10, 4, GridNavDirection.RIGHT))
        assertEquals(1, GridNavigationMath.moveSelectionIndex(0, 10, 4, GridNavDirection.RIGHT))
        assertEquals(0, GridNavigationMath.moveSelectionIndex(0, 10, 4, GridNavDirection.LEFT))
        assertEquals(4, GridNavigationMath.moveSelectionIndex(0, 10, 4, GridNavDirection.DOWN))
        assertEquals(0, GridNavigationMath.moveSelectionIndex(4, 10, 4, GridNavDirection.UP))
        assertEquals(9, GridNavigationMath.moveSelectionIndex(7, 10, 4, GridNavDirection.DOWN))
        assertEquals(9, GridNavigationMath.moveSelectionIndex(9, 10, 4, GridNavDirection.RIGHT))
    }
}
