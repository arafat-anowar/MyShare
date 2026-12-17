package com.photosync.android.ui.viewer

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.IntSize
import coil3.compose.AsyncImage
import com.photosync.android.ui.components.ThumbnailRequests
import com.photosync.android.ui.components.rememberThumbnailRequest
import kotlinx.coroutines.launch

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
 * Full-screen zoomable photo view using GPU draw-phase transforms and spring double-tap zoom.
 */
@Composable
fun ZoomableMediaImage(
    contentUri: String,
    contentDescription: String,
    onSingleTap: () -> Unit,
    onZoomStateChanged: (isZoomed: Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val request = rememberThumbnailRequest(
        context = context,
        contentUri = contentUri,
        targetSizePx = ThumbnailRequests.VIEWER_PREVIEW_PX,
    )
    val scaleAnim = remember(contentUri) { Animatable(ZoomMath.MIN_SCALE) }
    val offsetXAnim = remember(contentUri) { Animatable(0f) }
    val offsetYAnim = remember(contentUri) { Animatable(0f) }
    var containerSize by remember { mutableStateOf(IntSize.Zero) }
    val coroutineScope = rememberCoroutineScope()

    LaunchedEffect(contentUri) {
        onZoomStateChanged(false)
    }

    suspend fun snapTransform(nextScale: Float, nextOffset: Offset) {
        val clampedScale = ZoomMath.clampScale(nextScale)
        val clampedOffset = ZoomMath.clampOffset(nextOffset, clampedScale, containerSize)
        scaleAnim.snapTo(clampedScale)
        offsetXAnim.snapTo(clampedOffset.x)
        offsetYAnim.snapTo(clampedOffset.y)
        onZoomStateChanged(clampedScale > 1.01f)
    }

    fun animateZoomTo(targetScale: Float) {
        val clampedScale = ZoomMath.clampScale(targetScale)
        onZoomStateChanged(clampedScale > 1.01f)
        coroutineScope.launch {
            val spec = spring<Float>(
                dampingRatio = Spring.DampingRatioNoBouncy,
                stiffness = Spring.StiffnessMediumLow,
            )
            launch { scaleAnim.animateTo(clampedScale, spec) }
            if (clampedScale <= 1.01f) {
                launch { offsetXAnim.animateTo(0f, spec) }
                launch { offsetYAnim.animateTo(0f, spec) }
            }
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .onSizeChanged { containerSize = it }
            .pointerInput(contentUri) {
                detectTapGestures(
                    onTap = { onSingleTap() },
                    onDoubleTap = {
                        if (scaleAnim.value > 1.05f) {
                            animateZoomTo(ZoomMath.MIN_SCALE)
                        } else {
                            animateZoomTo(ZoomMath.DOUBLE_TAP_SCALE)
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
                        if (pointerCount >= 2 || scaleAnim.value > 1.01f) {
                            val zoomChange = event.calculateZoom()
                            val panChange = event.calculatePan()
                            if (zoomChange != 1f || panChange != Offset.Zero) {
                                val nextScale = scaleAnim.value * zoomChange
                                val nextOffset = Offset(offsetXAnim.value, offsetYAnim.value) + panChange
                                coroutineScope.launch {
                                    snapTransform(nextScale, nextOffset)
                                }
                                event.changes.forEach { it.consume() }
                            }
                        }
                        if (event.changes.none { it.pressed }) break
                    }
                }
            },
    ) {
        AsyncImage(
            model = request,
            contentDescription = contentDescription,
            contentScale = ContentScale.Fit,
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    scaleX = scaleAnim.value
                    scaleY = scaleAnim.value
                    translationX = offsetXAnim.value
                    translationY = offsetYAnim.value
                },
        )
    }
}
