package com.photosync.android.ui.home

import android.content.Context
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.CloudUpload
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.photosync.android.data.SyncMediaEntity
import com.photosync.android.data.SyncStatus
import com.photosync.android.ui.components.ThumbnailRequests
import com.photosync.android.ui.components.rememberThumbnailRequest
import com.photosync.android.ui.theme.LocalSyncStatusColors

object PhotoGridConfig {
    const val MIN_COLUMNS = 2
    const val DEFAULT_COLUMNS = 4
    const val MAX_COLUMNS = 5

    fun adjustColumnsForPinch(currentColumns: Int, cumulativeZoom: Float): Int {
        val next = when {
            cumulativeZoom >= 1.25f -> currentColumns - 1
            cumulativeZoom <= 0.8f -> currentColumns + 1
            else -> currentColumns
        }
        return next.coerceIn(MIN_COLUMNS, MAX_COLUMNS)
    }

    fun formatDuration(durationMillis: Long?): String? {
        val ms = durationMillis?.takeIf { it > 0L } ?: return null
        val totalSeconds = (ms / 1000L).toInt()
        val minutes = totalSeconds / 60
        val seconds = totalSeconds % 60
        return "%d:%02d".format(minutes, seconds)
    }

    /**
     * Per design-mobile.md Section 4.2: badges appear only on pending/uploading or failed items.
     */
    fun shouldShowBadge(status: SyncStatus): Boolean = status != SyncStatus.SYNCED
}

/**
 * Detects two-finger pinch gestures without interfering with single-finger vertical scrolling.
 */
fun Modifier.pinchToResizeColumns(
    currentColumns: Int,
    onColumnsChange: (Int) -> Unit,
): Modifier = pointerInput(currentColumns) {
    awaitEachGesture {
        awaitFirstDown(requireUnconsumed = false)
        var cumulativeZoom = 1f
        while (true) {
            val event = awaitPointerEvent()
            if (event.changes.count { it.pressed } >= 2) {
                val zoomChange = event.calculateZoom()
                cumulativeZoom *= zoomChange
                val adjusted = PhotoGridConfig.adjustColumnsForPinch(currentColumns, cumulativeZoom)
                if (adjusted != currentColumns) {
                    onColumnsChange(adjusted)
                    cumulativeZoom = 1f
                }
                event.changes.forEach { it.consume() }
            }
            if (event.changes.none { it.pressed }) break
        }
    }
}

/**
 * Crisp edge-to-edge square media thumbnail cell matching the One UI 4-column Pictures grid.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun PhotoGridItemCell(
    item: SyncMediaEntity,
    isSelectionMode: Boolean,
    isSelected: Boolean = false,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    modifier: Modifier = Modifier,
    context: Context = LocalContext.current,
    isSelectedProvider: (() -> Boolean)? = null,
) {
    val selected = isSelectedProvider?.invoke() ?: isSelected
    val imageRequest = rememberThumbnailRequest(
        context = context,
        contentUri = item.contentUri,
        targetSizePx = ThumbnailRequests.GRID_THUMB_PX,
    )
    val durationText = remember(item.isVideo, item.durationMillis) {
        if (item.isVideo) PhotoGridConfig.formatDuration(item.durationMillis) else null
    }
    val selectedInset by animateDpAsState(
        targetValue = if (selected) 3.dp else 0.dp,
        label = "tile_selected_inset",
    )
    val tileShape = RoundedCornerShape(if (selected) 10.dp else 0.dp)
    val borderModifier = if (selected) {
        Modifier.border(
            width = 2.dp,
            color = MaterialTheme.colorScheme.primary,
            shape = tileShape,
        )
    } else {
        Modifier
    }

    Box(
        modifier = modifier
            .aspectRatio(1f)
            .padding(selectedInset)
            .clip(tileShape)
            .then(borderModifier)
            .background(MaterialTheme.colorScheme.surface)
            .combinedClickable(
                onClick = onClick,
                onLongClick = onLongClick,
            ),
    ) {
        AsyncImage(
            model = imageRequest,
            contentDescription = item.displayName,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize(),
        )

        if (selected) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.20f)),
            )
        }

        if (item.isVideo) {
            Box(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(4.dp)
                    .background(Color.Black.copy(alpha = 0.55f), RoundedCornerShape(4.dp))
                    .padding(horizontal = 4.dp, vertical = 2.dp),
            ) {
                if (durationText != null) {
                    Text(
                        text = durationText,
                        style = MaterialTheme.typography.bodySmall,
                        color = Color.White,
                    )
                } else {
                    Icon(
                        imageVector = Icons.Rounded.PlayArrow,
                        contentDescription = "Video",
                        tint = Color.White,
                        modifier = Modifier.size(14.dp),
                    )
                }
            }
        }

        if (PhotoGridConfig.shouldShowBadge(item.syncStatus)) {
            ThumbnailSyncBadge(
                status = item.syncStatus,
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(4.dp),
            )
        }

        if (isSelectionMode) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(6.dp)
                    .size(22.dp)
                    .background(
                        color = if (selected) MaterialTheme.colorScheme.primary else Color.Black.copy(alpha = 0.38f),
                        shape = CircleShape,
                    )
                    .border(
                        width = 1.5.dp,
                        color = if (selected) MaterialTheme.colorScheme.primary else Color.White.copy(alpha = 0.85f),
                        shape = CircleShape,
                    ),
                contentAlignment = Alignment.Center,
            ) {
                if (selected) {
                    Icon(
                        imageVector = Icons.Rounded.CheckCircle,
                        contentDescription = "Selected",
                        tint = MaterialTheme.colorScheme.onPrimary,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
        } else if (item.isFavorite) {
            Icon(
                imageVector = Icons.Rounded.Favorite,
                contentDescription = "Favorite",
                tint = Color.White,
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(5.dp)
                    .size(14.dp),
            )
        }
    }
}

@Composable
private fun ThumbnailSyncBadge(
    status: SyncStatus,
    modifier: Modifier = Modifier,
) {
    if (status == SyncStatus.SYNCED) return
    val syncColors = LocalSyncStatusColors.current
    val icon = when (status) {
        SyncStatus.PENDING -> Icons.Rounded.Schedule
        SyncStatus.UPLOADING -> Icons.Rounded.CloudUpload
        SyncStatus.FAILED -> Icons.Rounded.ErrorOutline
        SyncStatus.SYNCED -> return
    }
    val tint = when (status) {
        SyncStatus.PENDING -> syncColors.pending
        SyncStatus.UPLOADING -> MaterialTheme.colorScheme.primary
        SyncStatus.FAILED -> syncColors.failed
        SyncStatus.SYNCED -> return
    }
    val label = when (status) {
        SyncStatus.PENDING -> "Pending backup"
        SyncStatus.UPLOADING -> "Uploading"
        SyncStatus.FAILED -> "Backup failed"
        SyncStatus.SYNCED -> return
    }

    Box(
        modifier = modifier
            .size(22.dp)
            .background(Color.Black.copy(alpha = 0.65f), CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = tint,
            modifier = Modifier.size(14.dp),
        )
    }
}
