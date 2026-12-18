package com.photosync.desktop.editor

import kotlin.math.abs

/**
 * Normalized [0f, 1f] crop rectangle in post-rotation view coordinates.
 */
data class CropRect(
    val left: Float = 0f,
    val top: Float = 0f,
    val right: Float = 1f,
    val bottom: Float = 1f,
) {
    val width: Float get() = (right - left).coerceAtLeast(MIN_SPAN)
    val height: Float get() = (bottom - top).coerceAtLeast(MIN_SPAN)
    val isFullImage: Boolean
        get() = abs(left) < 0.001f &&
            abs(top) < 0.001f &&
            abs(1f - right) < 0.001f &&
            abs(1f - bottom) < 0.001f

    fun normalized(): CropRect {
        val l = left.coerceIn(0f, 1f - MIN_SPAN)
        val t = top.coerceIn(0f, 1f - MIN_SPAN)
        val r = right.coerceIn(l + MIN_SPAN, 1f)
        val b = bottom.coerceIn(t + MIN_SPAN, 1f)
        return CropRect(l, t, r, b)
    }

    companion object {
        const val MIN_SPAN = 0.05f
        val FULL = CropRect(0f, 0f, 1f, 1f)

        /**
         * Fits a centered crop rectangle of the requested target [aspectRatio] (width / height)
         * against an image of [imageWidth] x [imageHeight].
         */
        fun centeredForAspectRatio(
            aspectRatio: Float?,
            imageWidth: Int,
            imageHeight: Int,
        ): CropRect {
            if (aspectRatio == null || imageWidth <= 0 || imageHeight <= 0) return FULL
            val sourceAspect = imageWidth.toFloat() / imageHeight.toFloat()
            return if (sourceAspect > aspectRatio) {
                val targetNormalizedW = (aspectRatio / sourceAspect).coerceIn(MIN_SPAN, 1f)
                val marginX = (1f - targetNormalizedW) / 2f
                CropRect(left = marginX, top = 0f, right = 1f - marginX, bottom = 1f)
            } else {
                val targetNormalizedH = (sourceAspect / aspectRatio).coerceIn(MIN_SPAN, 1f)
                val marginY = (1f - targetNormalizedH) / 2f
                CropRect(left = 0f, top = marginY, right = 1f, bottom = 1f - marginY)
            }
        }
    }
}

enum class CropAspectPreset(val label: String, val ratio: Float?) {
    FREE("Original", null),
    SQUARE("1:1", 1f),
    FOUR_BY_THREE("4:3", 4f / 3f),
    SIXTEEN_BY_NINE("16:9", 16f / 9f),
    THREE_BY_TWO("3:2", 3f / 2f),
}

data class PhotoTransformState(
    val rotationDegrees: Int = 0,
    val flipHorizontal: Boolean = false,
    val flipVertical: Boolean = false,
    val cropRect: CropRect = CropRect.FULL,
) {
    val normalizedRotation: Int
        get() = ((rotationDegrees % 360) + 360) % 360

    val hasTransform: Boolean
        get() = normalizedRotation != 0 || flipHorizontal || flipVertical || !cropRect.isFullImage

    fun rotateLeft90(): PhotoTransformState =
        copy(rotationDegrees = (normalizedRotation + 270) % 360)

    fun rotateRight90(): PhotoTransformState =
        copy(rotationDegrees = (normalizedRotation + 90) % 360)

    fun toggleFlipHorizontal(): PhotoTransformState =
        copy(flipHorizontal = !flipHorizontal)

    fun toggleFlipVertical(): PhotoTransformState =
        copy(flipVertical = !flipVertical)
}

data class ColorAdjustments(
    val brightness: Float = 0f,
    val contrast: Float = 0f,
    val saturation: Float = 0f,
    val warmth: Float = 0f,
) {
    val hasAdjustments: Boolean
        get() = abs(brightness) > 0.001f ||
            abs(contrast) > 0.001f ||
            abs(saturation) > 0.001f ||
            abs(warmth) > 0.001f

    fun clamped(): ColorAdjustments = ColorAdjustments(
        brightness = brightness.coerceIn(-1f, 1f),
        contrast = contrast.coerceIn(-1f, 1f),
        saturation = saturation.coerceIn(-1f, 1f),
        warmth = warmth.coerceIn(-1f, 1f),
    )
}

enum class PhotoFilterPreset(val label: String) {
    ORIGINAL("Original"),
    VIVID("Vivid"),
    WARM("Warm"),
    COOL("Cool"),
    MONO("B&W"),
    SEPIA("Sepia"),
    FADE("Fade"),
    DRAMATIC("Dramatic"),
}

data class PhotoEditRecipe(
    val transform: PhotoTransformState = PhotoTransformState(),
    val adjustments: ColorAdjustments = ColorAdjustments(),
    val filterPreset: PhotoFilterPreset = PhotoFilterPreset.ORIGINAL,
) {
    val hasChanges: Boolean
        get() = transform.hasTransform ||
            adjustments.hasAdjustments ||
            filterPreset != PhotoFilterPreset.ORIGINAL
}
