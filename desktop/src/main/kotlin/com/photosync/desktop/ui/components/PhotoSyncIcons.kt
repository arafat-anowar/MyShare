package com.photosync.desktop.ui.components

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.unit.dp

/**
 * Rounded 24dp vector icons aligned with design-mobile.md's Material Symbols Rounded style.
 */
object PhotoSyncIcons {

    val Photos: ImageVector by lazy {
        vectorIcon("Photos") {
            // Outer rounded frame
            path(
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 1.9f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            ) {
                moveTo(5f, 3f)
                lineTo(19f, 3f)
                arcTo(2f, 2f, 0f, false, true, 21f, 5f)
                lineTo(21f, 19f)
                arcTo(2f, 2f, 0f, false, true, 19f, 21f)
                lineTo(5f, 21f)
                arcTo(2f, 2f, 0f, false, true, 3f, 19f)
                lineTo(3f, 5f)
                arcTo(2f, 2f, 0f, false, true, 5f, 3f)
                close()
            }
            // Mountain line
            path(
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 1.9f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            ) {
                moveTo(3.5f, 16.5f)
                lineTo(8.5f, 11.5f)
                lineTo(13f, 16f)
                lineTo(16f, 13f)
                lineTo(20.5f, 17.5f)
            }
            // Sun circle
            path(fill = SolidColor(Color.Black)) {
                moveTo(15.5f, 8.5f)
                arcTo(1.5f, 1.5f, 0f, true, true, 15.49f, 8.5f)
                close()
            }
        }
    }

    val Albums: ImageVector by lazy {
        vectorIcon("Albums") {
            path(
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 1.9f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            ) {
                moveTo(3f, 6f)
                arcTo(2f, 2f, 0f, false, true, 5f, 4f)
                lineTo(9.5f, 4f)
                lineTo(11.5f, 6.5f)
                lineTo(19f, 6.5f)
                arcTo(2f, 2f, 0f, false, true, 21f, 8.5f)
                lineTo(21f, 18f)
                arcTo(2f, 2f, 0f, false, true, 19f, 20f)
                lineTo(5f, 20f)
                arcTo(2f, 2f, 0f, false, true, 3f, 18f)
                close()
            }
        }
    }

    val Devices: ImageVector by lazy {
        vectorIcon("Devices") {
            path(
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 1.9f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            ) {
                moveTo(7f, 2.5f)
                lineTo(17f, 2.5f)
                arcTo(2f, 2f, 0f, false, true, 19f, 4.5f)
                lineTo(19f, 19.5f)
                arcTo(2f, 2f, 0f, false, true, 17f, 21.5f)
                lineTo(7f, 21.5f)
                arcTo(2f, 2f, 0f, false, true, 5f, 19.5f)
                lineTo(5f, 4.5f)
                arcTo(2f, 2f, 0f, false, true, 7f, 2.5f)
                close()
            }
            path(
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 1.9f,
                strokeLineCap = StrokeCap.Round,
            ) {
                moveTo(10.5f, 18f)
                lineTo(13.5f, 18f)
            }
        }
    }

    val History: ImageVector by lazy {
        vectorIcon("History") {
            path(
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 1.9f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            ) {
                moveTo(4f, 12f)
                arcTo(8f, 8f, 0f, true, true, 6.3f, 17.7f)
                moveTo(4f, 7.5f)
                lineTo(4f, 12f)
                lineTo(8.5f, 12f)
            }
            path(
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 1.9f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            ) {
                moveTo(12f, 7.5f)
                lineTo(12f, 12.2f)
                lineTo(15.2f, 14f)
            }
        }
    }

    val Settings: ImageVector by lazy {
        vectorIcon("Settings") {
            // Sliders icon (clean modern settings glyph)
            path(
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 1.9f,
                strokeLineCap = StrokeCap.Round,
            ) {
                moveTo(4f, 7f)
                lineTo(9f, 7f)
                moveTo(13f, 7f)
                lineTo(20f, 7f)
                moveTo(4f, 12f)
                lineTo(14f, 12f)
                moveTo(18f, 12f)
                lineTo(20f, 12f)
                moveTo(4f, 17f)
                lineTo(7f, 17f)
                moveTo(11f, 17f)
                lineTo(20f, 17f)
            }
            path(
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 1.9f,
            ) {
                moveTo(11f, 5.2f)
                arcTo(1.8f, 1.8f, 0f, true, true, 10.99f, 5.2f)
                close()
                moveTo(16f, 10.2f)
                arcTo(1.8f, 1.8f, 0f, true, true, 15.99f, 10.2f)
                close()
                moveTo(9f, 15.2f)
                arcTo(1.8f, 1.8f, 0f, true, true, 8.99f, 15.2f)
                close()
            }
        }
    }

    val Storage: ImageVector by lazy {
        vectorIcon("Storage") {
            path(
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 1.9f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            ) {
                moveTo(4f, 6f)
                arcTo(2f, 2f, 0f, false, true, 6f, 4f)
                lineTo(18f, 4f)
                arcTo(2f, 2f, 0f, false, true, 20f, 6f)
                lineTo(20f, 18f)
                arcTo(2f, 2f, 0f, false, true, 18f, 20f)
                lineTo(6f, 20f)
                arcTo(2f, 2f, 0f, false, true, 4f, 18f)
                close()
                moveTo(4f, 14f)
                lineTo(20f, 14f)
            }
            path(fill = SolidColor(Color.Black), pathFillType = PathFillType.NonZero) {
                moveTo(16.5f, 17f)
                arcTo(1f, 1f, 0f, true, true, 16.49f, 17f)
                close()
            }
        }
    }

    val Search: ImageVector by lazy {
        vectorIcon("Search") {
            path(
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 1.9f,
                strokeLineCap = StrokeCap.Round,
            ) {
                moveTo(10.5f, 4f)
                arcTo(6.5f, 6.5f, 0f, true, true, 10.49f, 4f)
                close()
                moveTo(15.5f, 15.5f)
                lineTo(20f, 20f)
            }
        }
    }

    val HeartOutline: ImageVector by lazy {
        vectorIcon("HeartOutline") {
            path(
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 1.9f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            ) {
                moveTo(12f, 20.2f)
                lineTo(4.7f, 13.1f)
                curveTo(2.4f, 10.9f, 2.4f, 7.2f, 4.7f, 5.1f)
                curveTo(6.6f, 3.3f, 9.7f, 3.6f, 11.4f, 5.7f)
                lineTo(12f, 6.4f)
                lineTo(12.6f, 5.7f)
                curveTo(14.3f, 3.6f, 17.4f, 3.3f, 19.3f, 5.1f)
                curveTo(21.6f, 7.2f, 21.6f, 10.9f, 19.3f, 13.1f)
                close()
            }
        }
    }

    val HeartFilled: ImageVector by lazy {
        vectorIcon("HeartFilled") {
            path(fill = SolidColor(Color.Black)) {
                moveTo(12f, 20.5f)
                lineTo(4.5f, 13.3f)
                curveTo(2.1f, 11f, 2.1f, 7.1f, 4.5f, 4.9f)
                curveTo(6.5f, 3f, 9.7f, 3.3f, 11.5f, 5.5f)
                lineTo(12f, 6.1f)
                lineTo(12.5f, 5.5f)
                curveTo(14.3f, 3.3f, 17.5f, 3f, 19.5f, 4.9f)
                curveTo(21.9f, 7.1f, 21.9f, 11f, 19.5f, 13.3f)
                close()
            }
        }
    }

    val Trash: ImageVector by lazy {
        vectorIcon("Trash") {
            path(
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 1.9f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            ) {
                moveTo(4f, 6.5f)
                lineTo(20f, 6.5f)
                moveTo(9f, 6.5f)
                lineTo(9f, 4.5f)
                arcTo(1f, 1f, 0f, false, true, 10f, 3.5f)
                lineTo(14f, 3.5f)
                arcTo(1f, 1f, 0f, false, true, 15f, 4.5f)
                lineTo(15f, 6.5f)
                moveTo(6.5f, 6.5f)
                lineTo(7.4f, 19.2f)
                arcTo(1.5f, 1.5f, 0f, false, false, 8.9f, 20.5f)
                lineTo(15.1f, 20.5f)
                arcTo(1.5f, 1.5f, 0f, false, false, 16.6f, 19.2f)
                lineTo(17.5f, 6.5f)
            }
        }
    }

    val Lock: ImageVector by lazy {
        vectorIcon("Lock") {
            path(
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 1.9f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            ) {
                moveTo(6f, 10.5f)
                lineTo(18f, 10.5f)
                arcTo(2f, 2f, 0f, false, true, 20f, 12.5f)
                lineTo(20f, 19f)
                arcTo(2f, 2f, 0f, false, true, 18f, 21f)
                lineTo(6f, 21f)
                arcTo(2f, 2f, 0f, false, true, 4f, 19f)
                lineTo(4f, 12.5f)
                arcTo(2f, 2f, 0f, false, true, 6f, 10.5f)
                close()
                moveTo(8f, 10.5f)
                lineTo(8f, 7.5f)
                arcTo(4f, 4f, 0f, false, true, 16f, 7.5f)
                lineTo(16f, 10.5f)
            }
        }
    }

    val Location: ImageVector by lazy {
        vectorIcon("Location") {
            path(
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 1.9f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            ) {
                moveTo(12f, 21f)
                curveTo(12f, 21f, 6f, 14.8f, 6f, 10f)
                arcTo(6f, 6f, 0f, true, true, 18f, 10f)
                curveTo(18f, 14.8f, 12f, 21f, 12f, 21f)
                close()
            }
            path(fill = SolidColor(Color.Black)) {
                moveTo(12f, 8.5f)
                arcTo(1.5f, 1.5f, 0f, true, true, 11.99f, 8.5f)
                close()
            }
        }
    }

    val Smart: ImageVector by lazy {
        vectorIcon("Smart") {
            path(
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 1.9f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            ) {
                moveTo(12f, 3f)
                lineTo(14.3f, 9.7f)
                lineTo(21f, 12f)
                lineTo(14.3f, 14.3f)
                lineTo(12f, 21f)
                lineTo(9.7f, 14.3f)
                lineTo(3f, 12f)
                lineTo(9.7f, 9.7f)
                close()
            }
        }
    }

    private inline fun vectorIcon(
        name: String,
        block: ImageVector.Builder.() -> Unit,
    ): ImageVector = ImageVector.Builder(
        name = name,
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f,
    ).apply(block).build()
}
