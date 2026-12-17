package com.photosync.desktop.ui.screens

import kotlin.math.floor

enum class GridNavDirection {
    LEFT,
    RIGHT,
    UP,
    DOWN,
}

object GridNavigationMath {

    fun estimateColumnCount(
        availableWidthDp: Float,
        minThumbnailDp: Float,
        gapDp: Float = GridSizeMetrics.GAP_DP.toFloat(),
        horizontalPaddingDp: Float = 32f,
    ): Int {
        val usable = (availableWidthDp - horizontalPaddingDp).coerceAtLeast(minThumbnailDp)
        val raw = floor(((usable + gapDp) / (minThumbnailDp + gapDp)).toDouble()).toInt()
        return raw.coerceAtLeast(1)
    }

    fun moveSelectionIndex(
        currentIndex: Int,
        itemCount: Int,
        columns: Int,
        direction: GridNavDirection,
    ): Int {
        if (itemCount <= 0) return -1
        val safeCols = columns.coerceAtLeast(1)
        if (currentIndex !in 0 until itemCount) return 0

        return when (direction) {
            GridNavDirection.LEFT -> (currentIndex - 1).coerceAtLeast(0)
            GridNavDirection.RIGHT -> (currentIndex + 1).coerceAtMost(itemCount - 1)
            GridNavDirection.UP -> (currentIndex - safeCols).coerceAtLeast(0)
            GridNavDirection.DOWN -> (currentIndex + safeCols).coerceAtMost(itemCount - 1)
        }
    }
}
