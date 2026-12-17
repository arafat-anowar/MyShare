package com.photosync.android.editor

/**
 * Normalized crop rectangle (`0f..1f` along each axis of the currently rotated/flipped image).
 */
data class CropRect(
    val left: Float = 0f,
    val top: Float = 0f,
    val right: Float = 1f,
    val bottom: Float = 1f,
) {
    val width: Float get() = (right - left).coerceAtLeast(0f)
    val height: Float get() = (bottom - top).coerceAtLeast(0f)

    val isFullFrame: Boolean
        get() = left <= 0.001f && top <= 0.001f && right >= 0.999f && bottom >= 0.999f
}

enum class AspectRatioPreset(val label: String, val ratio: Float?) {
    Free("Free", null),
    Square("1:1", 1f),
    Ratio4_3("4:3", 4f / 3f),
    Ratio3_4("3:4", 3f / 4f),
    Ratio16_9("16:9", 16f / 9f),
}

data class EditorAdjustments(
    val brightness: Float = 0f,
    val contrast: Float = 0f,
    val saturation: Float = 0f,
    val warmth: Float = 0f,
) {
    val isNeutral: Boolean
        get() = brightness == 0f && contrast == 0f && saturation == 0f && warmth == 0f
}

enum class EditorFilter(val label: String) {
    Original("Original"),
    Vivid("Vivid"),
    Mono("Mono"),
    WarmVintage("Warm"),
    CoolClean("Cool"),
    HighContrast("B&W Hi"),
    Fade("Fade"),
}

data class DrawPoint(
    val x: Float,
    val y: Float,
)

data class MarkupStroke(
    val id: Long,
    val points: List<DrawPoint>,
    val colorArgb: Long,
    val widthFraction: Float = 0.01f,
)

data class TextOverlayItem(
    val id: Long,
    val text: String,
    val x: Float = 0.5f,
    val y: Float = 0.5f,
    val colorArgb: Long = 0xFFFFFFFFL,
    val scale: Float = 1f,
)

data class StickerOverlayItem(
    val id: Long,
    val emoji: String,
    val x: Float = 0.5f,
    val y: Float = 0.5f,
    val scale: Float = 1f,
)

enum class EditorToolTab(val label: String) {
    Crop("Crop"),
    Adjust("Adjust"),
    Filters("Filters"),
    Markup("Markup"),
}

data class PhotoEditState(
    val rotationDegrees: Int = 0,
    val flipHorizontal: Boolean = false,
    val flipVertical: Boolean = false,
    val cropRect: CropRect = CropRect(),
    val aspectPreset: AspectRatioPreset = AspectRatioPreset.Free,
    val adjustments: EditorAdjustments = EditorAdjustments(),
    val filter: EditorFilter = EditorFilter.Original,
    val strokes: List<MarkupStroke> = emptyList(),
    val texts: List<TextOverlayItem> = emptyList(),
    val stickers: List<StickerOverlayItem> = emptyList(),
) {
    val hasChanges: Boolean
        get() = rotationDegrees != 0 ||
            flipHorizontal ||
            flipVertical ||
            !cropRect.isFullFrame ||
            !adjustments.isNeutral ||
            filter != EditorFilter.Original ||
            strokes.isNotEmpty() ||
            texts.isNotEmpty() ||
            stickers.isNotEmpty()
}
