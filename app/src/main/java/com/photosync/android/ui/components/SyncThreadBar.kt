package com.photosync.android.ui.components

import android.provider.Settings
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp

/**
 * Checks whether system animations are disabled (reduced motion preference).
 */
@Composable
fun rememberReducedMotion(): Boolean {
    val context = LocalContext.current
    return remember(context) {
        val scale = runCatching {
            Settings.Global.getFloat(
                context.contentResolver,
                Settings.Global.ANIMATOR_DURATION_SCALE,
                1f,
            )
        }.getOrDefault(1f)
        scale == 0f
    }
}

/**
 * Signature PhotoSync indicator (design-mobile.md): a thin accent line under the top bar
 * that fills as files reach the PC and disappears when everything is safe.
 */
@Composable
fun SyncThreadBar(
    visible: Boolean,
    progress: Float,
    modifier: Modifier = Modifier,
) {
    val clampedProgress = progress.coerceIn(0f, 1f)
    val reducedMotion = rememberReducedMotion()
    val animatedProgress by animateFloatAsState(
        targetValue = clampedProgress,
        label = "syncThreadProgress",
    )
    val displayProgress = if (reducedMotion) clampedProgress else animatedProgress

    val trackColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.12f)
    val fillColor = MaterialTheme.colorScheme.primary

    val content: @Composable () -> Unit = {
        Box(
            modifier = modifier
                .fillMaxWidth()
                .height(2.dp)
                .background(trackColor)
                .semantics {
                    contentDescription = "Backup progress ${(clampedProgress * 100).toInt()} percent"
                    progressBarRangeInfo = ProgressBarRangeInfo(clampedProgress, 0f..1f)
                },
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(fraction = displayProgress)
                    .fillMaxHeight()
                    .background(fillColor),
            )
        }
    }

    if (reducedMotion) {
        if (visible) content()
    } else {
        AnimatedVisibility(
            visible = visible,
            enter = fadeIn(),
            exit = fadeOut(),
        ) {
            content()
        }
    }
}
