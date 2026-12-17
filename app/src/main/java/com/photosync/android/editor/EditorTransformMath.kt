package com.photosync.android.editor

import kotlin.math.abs

enum class CropCorner {
    TopLeft,
    TopRight,
    BottomLeft,
    BottomRight,
}

/**
 * Pure geometry math for 90-degree rotations, flips, aspect ratios, and crop clamping.
 */
object EditorTransformMath {
    const val MIN_CROP_SPAN = 0.1f

    fun rotateClockwise90(currentDegrees: Int): Int =
        ((currentDegrees + 90) % 360 + 360) % 360

    fun rotateCounterClockwise90(currentDegrees: Int): Int =
        ((currentDegrees - 90) % 360 + 360) % 360

    fun clampCropRect(candidate: CropRect, minSpan: Float = MIN_CROP_SPAN): CropRect {
        val safeMin = minSpan.coerceIn(0.05f, 0.5f)
        val left = candidate.left.coerceIn(0f, 1f - safeMin)
        val top = candidate.top.coerceIn(0f, 1f - safeMin)
        val right = candidate.right.coerceIn(left + safeMin, 1f)
        val bottom = candidate.bottom.coerceIn(top + safeMin, 1f)
        return CropRect(left = left, top = top, right = right, bottom = bottom)
    }

    fun applyAspectRatioPreset(
        preset: AspectRatioPreset,
        orientedWidth: Int,
        orientedHeight: Int,
    ): CropRect {
        val targetRatio = preset.ratio ?: return CropRect()
        val safeW = orientedWidth.coerceAtLeast(1).toFloat()
        val safeH = orientedHeight.coerceAtLeast(1).toFloat()
        val imageAspect = safeW / safeH

        // Normalized width w and height h satisfy (w * safeW) / (h * safeH) = targetRatio.
        val normalizedAspect = targetRatio / imageAspect
        val (w, h) = if (normalizedAspect >= 1f) {
            val wCandidate = 1f
            val hCandidate = (1f / normalizedAspect).coerceAtMost(1f)
            if (hCandidate >= MIN_CROP_SPAN) wCandidate to hCandidate else 1f to 1f
        } else {
            val hCandidate = 1f
            val wCandidate = normalizedAspect.coerceAtMost(1f)
            if (wCandidate >= MIN_CROP_SPAN) wCandidate to hCandidate else 1f to 1f
        }

        val left = ((1f - w) / 2f).coerceIn(0f, 1f - MIN_CROP_SPAN)
        val top = ((1f - h) / 2f).coerceIn(0f, 1f - MIN_CROP_SPAN)
        return clampCropRect(
            CropRect(
                left = left,
                top = top,
                right = left + w,
                bottom = top + h,
            ),
        )
    }

    fun dragCorner(
        current: CropRect,
        corner: CropCorner,
        deltaX: Float,
        deltaY: Float,
        aspectPreset: AspectRatioPreset,
        orientedWidth: Int,
        orientedHeight: Int,
    ): CropRect {
        var left = current.left
        var top = current.top
        var right = current.right
        var bottom = current.bottom

        when (corner) {
            CropCorner.TopLeft -> {
                left = (left + deltaX).coerceIn(0f, right - MIN_CROP_SPAN)
                top = (top + deltaY).coerceIn(0f, bottom - MIN_CROP_SPAN)
            }
            CropCorner.TopRight -> {
                right = (right + deltaX).coerceIn(left + MIN_CROP_SPAN, 1f)
                top = (top + deltaY).coerceIn(0f, bottom - MIN_CROP_SPAN)
            }
            CropCorner.BottomLeft -> {
                left = (left + deltaX).coerceIn(0f, right - MIN_CROP_SPAN)
                bottom = (bottom + deltaY).coerceIn(top + MIN_CROP_SPAN, 1f)
            }
            CropCorner.BottomRight -> {
                right = (right + deltaX).coerceIn(left + MIN_CROP_SPAN, 1f)
                bottom = (bottom + deltaY).coerceIn(top + MIN_CROP_SPAN, 1f)
            }
        }

        val targetRatio = aspectPreset.ratio
        if (targetRatio != null && orientedWidth > 0 && orientedHeight > 0) {
            val imageAspect = orientedWidth.toFloat() / orientedHeight.toFloat()
            val normRatio = targetRatio / imageAspect
            val newW = (right - left).coerceAtLeast(MIN_CROP_SPAN)
            val newH = (bottom - top).coerceAtLeast(MIN_CROP_SPAN)

            val adjustHeight = abs(deltaX) >= abs(deltaY)
            if (adjustHeight) {
                val desiredH = (newW / normRatio).coerceIn(MIN_CROP_SPAN, 1f)
                when (corner) {
                    CropCorner.TopLeft, CropCorner.TopRight -> {
                        top = (bottom - desiredH).coerceAtLeast(0f)
                        val clampedW = ((bottom - top) * normRatio).coerceIn(MIN_CROP_SPAN, 1f)
                        if (corner == CropCorner.TopLeft) {
                            left = (right - clampedW).coerceAtLeast(0f)
                        } else {
                            right = (left + clampedW).coerceAtMost(1f)
                        }
                    }
                    CropCorner.BottomLeft, CropCorner.BottomRight -> {
                        bottom = (top + desiredH).coerceAtMost(1f)
                        val clampedW = ((bottom - top) * normRatio).coerceIn(MIN_CROP_SPAN, 1f)
                        if (corner == CropCorner.BottomLeft) {
                            left = (right - clampedW).coerceAtLeast(0f)
                        } else {
                            right = (left + clampedW).coerceAtMost(1f)
                        }
                    }
                }
            } else {
                val desiredW = (newH * normRatio).coerceIn(MIN_CROP_SPAN, 1f)
                when (corner) {
                    CropCorner.TopLeft, CropCorner.BottomLeft -> {
                        left = (right - desiredW).coerceAtLeast(0f)
                        val clampedH = ((right - left) / normRatio).coerceIn(MIN_CROP_SPAN, 1f)
                        if (corner == CropCorner.TopLeft) {
                            top = (bottom - clampedH).coerceAtLeast(0f)
                        } else {
                            bottom = (top + clampedH).coerceAtMost(1f)
                        }
                    }
                    CropCorner.TopRight, CropCorner.BottomRight -> {
                        right = (left + desiredW).coerceAtMost(1f)
                        val clampedH = ((right - left) / normRatio).coerceIn(MIN_CROP_SPAN, 1f)
                        if (corner == CropCorner.TopRight) {
                            top = (bottom - clampedH).coerceAtLeast(0f)
                        } else {
                            bottom = (top + clampedH).coerceAtMost(1f)
                        }
                    }
                }
            }
        }

        return clampCropRect(CropRect(left, top, right, bottom))
    }

    fun isQuarterTurn(degrees: Int): Boolean {
        val norm = ((degrees % 360) + 360) % 360
        return norm == 90 || norm == 270
    }
}
