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

data class NormalizedPoint(
    val x: Float,
    val y: Float,
)

data class DrawStrokeLayer(
    val id: String,
    val points: List<NormalizedPoint>,
    val colorArgb: Int,
    val widthFraction: Float = 0.008f,
)

data class TextOverlayLayer(
    val id: String,
    val text: String,
    val x: Float = 0.5f,
    val y: Float = 0.5f,
    val colorArgb: Int = 0xFFFFFFFF.toInt(),
    val fontScale: Float = 1f,
)

enum class StickerKind(val label: String) {
    STAR("Star"),
    HEART("Heart"),
    SMILE("Smile"),
    CHECK("Check"),
    PIN("Pin"),
    SPARKLE("Sparkle"),
}

data class StickerOverlayLayer(
    val id: String,
    val kind: StickerKind,
    val x: Float = 0.5f,
    val y: Float = 0.5f,
    val sizeFraction: Float = 0.12f,
    val colorArgb: Int = 0xFFFFD54F.toInt(),
)

data class PhotoEditRecipe(
    val transform: PhotoTransformState = PhotoTransformState(),
    val adjustments: ColorAdjustments = ColorAdjustments(),
    val filterPreset: PhotoFilterPreset = PhotoFilterPreset.ORIGINAL,
    val strokes: List<DrawStrokeLayer> = emptyList(),
    val textOverlays: List<TextOverlayLayer> = emptyList(),
    val stickerOverlays: List<StickerOverlayLayer> = emptyList(),
) {
    val hasChanges: Boolean
        get() = transform.hasTransform ||
            adjustments.hasAdjustments ||
            filterPreset != PhotoFilterPreset.ORIGINAL ||
            strokes.isNotEmpty() ||
            textOverlays.isNotEmpty() ||
            stickerOverlays.isNotEmpty()
}

data class EditorHistoryStack(
    val past: List<PhotoEditRecipe> = emptyList(),
    val current: PhotoEditRecipe = PhotoEditRecipe(),
    val future: List<PhotoEditRecipe> = emptyList(),
) {
    val canUndo: Boolean get() = past.isNotEmpty()
    val canRedo: Boolean get() = future.isNotEmpty()

    fun push(next: PhotoEditRecipe): EditorHistoryStack {
        if (next == current) return this
        val nextPast = (past + current).takeLast(MAX_HISTORY_DEPTH)
        return EditorHistoryStack(
            past = nextPast,
            current = next,
            future = emptyList(),
        )
    }

    fun undo(): EditorHistoryStack {
        if (past.isEmpty()) return this
        val prev = past.last()
        return EditorHistoryStack(
            past = past.dropLast(1),
            current = prev,
            future = listOf(current) + future,
        )
    }

    fun redo(): EditorHistoryStack {
        if (future.isEmpty()) return this
        val next = future.first()
        return EditorHistoryStack(
            past = past + current,
            current = next,
            future = future.drop(1),
        )
    }

    fun reset(): EditorHistoryStack = push(PhotoEditRecipe())

    companion object {
        const val MAX_HISTORY_DEPTH = 50
    }
}
