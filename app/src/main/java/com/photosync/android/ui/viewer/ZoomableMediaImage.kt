package com.photosync.android.ui.viewer

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.IntSize
import coil3.compose.AsyncImage

object ZoomMath {
    const val MIN_SCALE = 1f
    const val DOUBLE_TAP_SCALE = 2.5f
    const val MAX_SCALE = 5f

    fun clampScale(scale: Float): Float = scale.coerceIn(MIN_SCALE, MAX_SCALE)

    fun clampOffset(offset: Offset, scale: Float, size: IntSize): Offset {
        if (scale <= MIN_SCALE || size.width <= 0 || size.height <= 0) return Offset.Zero
        val maxX = ((scale - 1f) * size.width) / 2f
        val maxY = ((scale - 1f) * size.height) / 2f
        return Offset(
            x = offset.x.coerceIn(-maxX, maxX),
            y = offset.y.coerceIn(-maxY, maxY),
        )
    }
}

/**
 * Full-screen zoomable photo view supporting pinch-to-zoom, pan when zoomed,
 * double-tap zoom toggle, and single-tap to toggle chrome controls.
 */
@Composable
fun ZoomableMediaImage(
    contentUri: String,
    contentDescription: String,
    onSingleTap: () -> Unit,
    onZoomStateChanged: (isZoomed: Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    var scale by remember(contentUri) { mutableFloatStateOf(ZoomMath.MIN_SCALE) }
    var offset by remember(contentUri) { mutableStateOf(Offset.Zero) }
    var containerSize by remember { mutableStateOf(IntSize.Zero) }

    fun updateTransform(nextScale: Float, nextOffset: Offset) {
        val clampedScale = ZoomMath.clampScale(nextScale)
        val clampedOffset = ZoomMath.clampOffset(nextOffset, clampedScale, containerSize)
        scale = clampedScale
        offset = clampedOffset
        onZoomStateChanged(clampedScale > 1.01f)
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .onSizeChanged { containerSize = it }
            .pointerInput(contentUri) {
                detectTapGestures(
                    onTap = { onSingleTap() },
                    onDoubleTap = {
                        if (scale > 1.05f) {
                            updateTransform(ZoomMath.MIN_SCALE, Offset.Zero)
                        } else {
                            updateTransform(ZoomMath.DOUBLE_TAP_SCALE, Offset.Zero)
                        }
                    },
                )
            }
            .pointerInput(contentUri) {
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false)
                    while (true) {
                        val event = awaitPointerEvent()
                        val pointerCount = event.changes.count { it.pressed }
                        if (pointerCount >= 2 || scale > 1.01f) {
                            val zoomChange = event.calculateZoom()
                            val panChange = event.calculatePan()
                            if (zoomChange != 1f || panChange != Offset.Zero) {
                                updateTransform(scale * zoomChange, offset + panChange)
                                event.changes.forEach { it.consume() }
                            }
                        }
                        if (event.changes.none { it.pressed }) break
                    }
                }
            },
    ) {
        AsyncImage(
            model = contentUri,
            contentDescription = contentDescription,
            contentScale = ContentScale.Fit,
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    scaleX = scale
                    scaleY = scale
                    translationX = offset.x
                    translationY = offset.y
                },
        )
    }
}
