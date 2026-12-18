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
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.LazyGridItemInfo
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.photosync.android.data.SyncMediaEntity
import com.photosync.android.data.SyncStatus
import com.photosync.android.ui.components.ThumbnailRequests
import com.photosync.android.ui.components.rememberThumbnailRequest
import com.photosync.android.ui.theme.LocalSyncStatusColors
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive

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

/**
 * Computes the updated selection set when sweeping across [orderedKeys] from
 * [anchorIndex] to [hoveredIndex] starting from [initialSelection].
 */
internal fun <K : Any> computeDragSelection(
    orderedKeys: List<K>,
    initialSelection: Set<K>,
    anchorIndex: Int,
    hoveredIndex: Int,
    shouldSelect: Boolean,
): Set<K> {
    if (orderedKeys.isEmpty()) return initialSelection
    val clampedAnchor = anchorIndex.coerceIn(0, orderedKeys.lastIndex)
    val clampedHovered = hoveredIndex.coerceIn(0, orderedKeys.lastIndex)
    val start = min(clampedAnchor, clampedHovered)
    val end = max(clampedAnchor, clampedHovered)
    val rangeKeys = orderedKeys.subList(start, end + 1)
    return if (shouldSelect) {
        initialSelection + rangeKeys
    } else {
        initialSelection - rangeKeys.toSet()
    }
}

/**
 * Finds the selectable item index at [pointerPos] inside a [LazyVerticalGrid],
 * tolerating narrow spacing gaps up to [gapTolerancePx].
 */
private fun <K : Any> findSelectableIndexAtPosition(
    gridState: LazyGridState,
    indexByKey: Map<K, Int>,
    pointerPos: Offset,
    startContentPaddingPx: Float,
    gapTolerancePx: Float,
): Int? {
    val layoutInfo = gridState.layoutInfo
    val topPaddingOffset = layoutInfo.beforeContentPadding.toFloat()
    val localX = pointerPos.x - startContentPaddingPx
    val localY = pointerPos.y - topPaddingOffset
    var closestIndex: Int? = null
    var closestDistanceSq = gapTolerancePx * gapTolerancePx

    for (itemInfo: LazyGridItemInfo in layoutInfo.visibleItemsInfo) {
        @Suppress("UNCHECKED_CAST")
        val key = itemInfo.key as? K ?: continue
        val idx = indexByKey[key] ?: continue
        val left = itemInfo.offset.x.toFloat()
        val top = itemInfo.offset.y.toFloat()
        val right = left + itemInfo.size.width.toFloat()
        val bottom = top + itemInfo.size.height.toFloat()

        if (localX in left..right && localY in top..bottom) {
            return idx
        }
        val dx = when {
            localX < left -> left - localX
            localX > right -> localX - right
            else -> 0f
        }
        val dy = when {
            localY < top -> top - localY
            localY > bottom -> localY - bottom
            else -> 0f
        }
        val distSq = dx * dx + dy * dy
        if (distSq <= closestDistanceSq) {
            closestDistanceSq = distSq
            closestIndex = idx
        }
    }
    return closestIndex
}

/**
 * Enables Google Photos / Samsung Gallery-style drag-to-select across a [LazyVerticalGrid].
 * Supports long-press-and-drag from normal or selection mode, horizontal quick-swipe when
 * already in selection mode, and smooth edge auto-scrolling near top/bottom viewport edges.
 */
fun <K : Any> Modifier.lazyGridDragToSelect(
    gridState: LazyGridState,
    orderedSelectableKeys: List<K>,
    selectedKeys: Set<K>,
    isSelectionMode: Boolean,
    enabled: Boolean = true,
    enableHorizontalQuickSwipe: Boolean = true,
    startContentPadding: Dp = 0.dp,
    onSelectedKeysChange: (Set<K>) -> Unit,
): Modifier = composed {
    val haptics = LocalHapticFeedback.current
    val density = LocalDensity.current
    val currentEnabled by rememberUpdatedState(enabled)
    val currentKeys by rememberUpdatedState(orderedSelectableKeys)
    val currentSelection by rememberUpdatedState(selectedKeys)
    val currentSelectionMode by rememberUpdatedState(isSelectionMode)
    val currentQuickSwipe by rememberUpdatedState(enableHorizontalQuickSwipe)
    val currentOnChange by rememberUpdatedState(onSelectedKeysChange)
    val indexByKey = remember(orderedSelectableKeys) {
        HashMap<K, Int>(orderedSelectableKeys.size).apply {
            orderedSelectableKeys.forEachIndexed { index, key -> put(key, index) }
        }
    }
    val currentIndexByKey by rememberUpdatedState(indexByKey)

    val startPaddingPx = with(density) { startContentPadding.toPx() }
    val gapTolerancePx = with(density) { 18.dp.toPx() }
    val autoScrollEdgePx = with(density) { 72.dp.toPx() }
    val maxAutoScrollPxPerFrame = with(density) { 18.dp.toPx() }

    var activeSessionId by remember { mutableIntStateOf(0) }
    var isDragSelecting by remember { mutableStateOf(false) }
    var activeAnchorIdx by remember { mutableIntStateOf(-1) }
    var activeShouldSelect by remember { mutableStateOf(true) }
    var activeInitialSelection by remember { mutableStateOf<Set<K>>(emptySet()) }
    var activeLastHoveredIdx by remember { mutableIntStateOf(-1) }
    var activePointerOffset by remember { mutableStateOf(Offset.Zero) }

    LaunchedEffect(activeSessionId, isDragSelecting) {
        if (!isDragSelecting || activeSessionId == 0) return@LaunchedEffect
        while (isActive && isDragSelecting) {
            delay(16L)
            val viewportHeight = gridState.layoutInfo.viewportSize.height.toFloat()
            if (viewportHeight <= 0f) continue
            val y = activePointerOffset.y
            val scrollDelta = when {
                y > viewportHeight - autoScrollEdgePx -> {
                    val fraction = ((y - (viewportHeight - autoScrollEdgePx)) / autoScrollEdgePx).coerceIn(0.15f, 1.4f)
                    maxAutoScrollPxPerFrame * fraction
                }
                y < autoScrollEdgePx -> {
                    val fraction = ((autoScrollEdgePx - y) / autoScrollEdgePx).coerceIn(0.15f, 1.4f)
                    -maxAutoScrollPxPerFrame * fraction
                }
                else -> 0f
            }
            if (scrollDelta != 0f) {
                val scrolled = gridState.scrollBy(scrollDelta)
                if (scrolled != 0f) {
                    val hitIdx = findSelectableIndexAtPosition(
                        gridState = gridState,
                        indexByKey = currentIndexByKey,
                        pointerPos = activePointerOffset,
                        startContentPaddingPx = startPaddingPx,
                        gapTolerancePx = gapTolerancePx,
                    )
                    if (hitIdx != null && hitIdx != activeLastHoveredIdx) {
                        activeLastHoveredIdx = hitIdx
                        currentOnChange(
                            computeDragSelection(
                                orderedKeys = currentKeys,
                                initialSelection = activeInitialSelection,
                                anchorIndex = activeAnchorIdx,
                                hoveredIndex = hitIdx,
                                shouldSelect = activeShouldSelect,
                            ),
                        )
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    }
                }
            }
        }
    }

    pointerInput(gridState, startPaddingPx) {
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
            if (!currentEnabled || currentKeys.isEmpty()) return@awaitEachGesture

            val anchorIdx = findSelectableIndexAtPosition(
                gridState = gridState,
                indexByKey = currentIndexByKey,
                pointerPos = down.position,
                startContentPaddingPx = startPaddingPx,
                gapTolerancePx = gapTolerancePx,
            ) ?: return@awaitEachGesture

            val longPressTriggerMs = (viewConfiguration.longPressTimeoutMillis - 20L).coerceAtLeast(240L)
            val touchSlop = viewConfiguration.touchSlop
            var latestPos = down.position
            var triggerDrag = false
            var cancelledBeforeDrag = false

            val waitResult = withTimeoutOrNull(longPressTriggerMs) {
                while (true) {
                    val event = awaitPointerEvent(pass = PointerEventPass.Initial)
                    val pressedCount = event.changes.count { it.pressed }
                    if (pressedCount >= 2) {
                        cancelledBeforeDrag = true
                        return@withTimeoutOrNull Unit
                    }
                    val activeChange = event.changes.firstOrNull { it.id == down.id }
                        ?: event.changes.firstOrNull()
                    if (activeChange == null || !activeChange.pressed) {
                        cancelledBeforeDrag = true
                        return@withTimeoutOrNull Unit
                    }
                    latestPos = activeChange.position
                    val delta = latestPos - down.position
                    if (delta.getDistance() > touchSlop) {
                        val horizontalQuick = currentQuickSwipe &&
                            currentSelectionMode &&
                            abs(delta.x) > abs(delta.y) * 1.15f
                        if (horizontalQuick) {
                            triggerDrag = true
                            activeChange.consume()
                        } else {
                            cancelledBeforeDrag = true
                        }
                        return@withTimeoutOrNull Unit
                    }
                }
            }
            if (cancelledBeforeDrag) return@awaitEachGesture
            if (waitResult == null) {
                triggerDrag = true
            }
            if (!triggerDrag || !currentEnabled) return@awaitEachGesture

            val anchorKey = currentKeys.getOrNull(anchorIdx) ?: return@awaitEachGesture
            val initialSnapshot = currentSelection
            val shouldSelect = if (!currentSelectionMode) true else anchorKey !in initialSnapshot

            activeAnchorIdx = anchorIdx
            activeLastHoveredIdx = anchorIdx
            activeInitialSelection = initialSnapshot
            activeShouldSelect = shouldSelect
            activePointerOffset = latestPos
            activeSessionId += 1
            isDragSelecting = true

            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
            currentOnChange(
                computeDragSelection(
                    orderedKeys = currentKeys,
                    initialSelection = initialSnapshot,
                    anchorIndex = anchorIdx,
                    hoveredIndex = anchorIdx,
                    shouldSelect = shouldSelect,
                ),
            )

            try {
                while (true) {
                    val event = awaitPointerEvent(pass = PointerEventPass.Initial)
                    event.changes.forEach { it.consume() }
                    val activeChange = event.changes.firstOrNull { it.id == down.id && it.pressed }
                        ?: event.changes.firstOrNull { it.pressed }
                    if (activeChange == null) {
                        break
                    }
                    activePointerOffset = activeChange.position
                    val hitIdx = findSelectableIndexAtPosition(
                        gridState = gridState,
                        indexByKey = currentIndexByKey,
                        pointerPos = activeChange.position,
                        startContentPaddingPx = startPaddingPx,
                        gapTolerancePx = gapTolerancePx,
                    )
                    if (hitIdx != null && hitIdx != activeLastHoveredIdx) {
                        activeLastHoveredIdx = hitIdx
                        currentOnChange(
                            computeDragSelection(
                                orderedKeys = currentKeys,
                                initialSelection = initialSnapshot,
                                anchorIndex = anchorIdx,
                                hoveredIndex = hitIdx,
                                shouldSelect = shouldSelect,
                            ),
                        )
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    }
                }
            } finally {
                isDragSelecting = false
            }
        }
    }
}
