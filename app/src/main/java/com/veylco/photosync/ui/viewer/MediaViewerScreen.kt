package com.veylco.photosync.ui.viewer

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.outlined.AutoFixHigh
import androidx.compose.material.icons.outlined.CloudDone
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.material.icons.outlined.CloudSync
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.LockOpen
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.Forward10
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.RepeatOne
import androidx.compose.material.icons.rounded.Replay10
import androidx.compose.material.icons.rounded.VolumeOff
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.veylco.photosync.data.SyncMediaEntity
import com.veylco.photosync.data.SyncStatus
import com.veylco.photosync.media.MediaShareHelper
import com.veylco.photosync.ui.components.ThumbnailRequests
import com.veylco.photosync.ui.components.rememberReducedMotion
import com.veylco.photosync.ui.components.rememberThumbnailRequest
import com.veylco.photosync.ui.theme.LocalGalleryChromeColors
import com.veylco.photosync.ui.theme.LocalSyncStatusColors
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.roundToLong

object ViewerFormatter {
    private val dateFormatter = DateTimeFormatter.ofPattern("d MMM yyyy", Locale.getDefault())
    private val timeFormatter = DateTimeFormatter.ofPattern("h:mm a", Locale.getDefault())

    fun formatDate(millis: Long, zoneId: ZoneId = ZoneId.systemDefault()): String =
        Instant.ofEpochMilli(millis).atZone(zoneId).format(dateFormatter)

    fun formatTime(millis: Long, zoneId: ZoneId = ZoneId.systemDefault()): String =
        Instant.ofEpochMilli(millis).atZone(zoneId).format(timeFormatter)
}

/**
 * Full-screen media viewer matching Image 5:
 * floating circular back & top action pill, bottom thumbnail filmstrip scrubber,
 * and floating bottom pill bar with Info, Sync, Share, and quick controls.
 */
@Composable
fun MediaViewerScreen(
    items: List<SyncMediaEntity>,
    initialIndex: Int,
    onBackClick: () -> Unit,
    onSyncNowClick: (SyncMediaEntity) -> Unit,
    onToggleFavoriteClick: (SyncMediaEntity) -> Unit = {},
    onMoveToTrashClick: (SyncMediaEntity) -> Unit = {},
    isPrivateView: Boolean = false,
    onTogglePrivateClick: ((SyncMediaEntity) -> Unit)? = null,
    onEditClick: ((SyncMediaEntity) -> Unit)? = null,
    onAiStudioClick: ((SyncMediaEntity) -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    if (items.isEmpty()) {
        Box(
            modifier = modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = "Media unavailable",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onBackground,
            )
        }
        return
    }

    val safeInitialIndex = initialIndex.coerceIn(0, items.lastIndex)
    val pagerState = rememberPagerState(
        initialPage = safeInitialIndex,
        pageCount = { items.size },
    )
    val filmstripState = rememberLazyListState(
        initialFirstVisibleItemIndex = (safeInitialIndex - 3).coerceAtLeast(0),
    )
    val coroutineScope = rememberCoroutineScope()
    val context = LocalContext.current

    var showControls by remember { mutableStateOf(true) }
    var showInfoSheet by remember { mutableStateOf(false) }
    var showTrashConfirm by remember { mutableStateOf(false) }
    var isCurrentPageZoomed by remember { mutableStateOf(false) }
    var activeVideoController by remember { mutableStateOf<VideoPlaybackController?>(null) }
    var isScrubbingVideo by remember { mutableStateOf(false) }
    val reducedMotion = rememberReducedMotion()

    LaunchedEffect(pagerState.currentPage) {
        isCurrentPageZoomed = false
        showControls = true
        if (!items[pagerState.currentPage].isVideo) {
            activeVideoController = null
        }
        val targetIndex = (pagerState.currentPage - 3).coerceAtLeast(0)
        filmstripState.animateScrollToItem(targetIndex)
    }

    val currentItem = items[pagerState.currentPage]
    val activeVideoPlaying = currentItem.isVideo && activeVideoController?.isPlaying == true
    LaunchedEffect(currentItem.mediaStoreId, activeVideoPlaying, showControls, isScrubbingVideo) {
        if (currentItem.isVideo && activeVideoPlaying && showControls && !isScrubbingVideo) {
            delay(3500L)
            showControls = false
        }
    }

    val backdropColor = if (currentItem.isVideo || !showControls) {
        Color.Black
    } else {
        MaterialTheme.colorScheme.background
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(backdropColor),
    ) {
        HorizontalPager(
            state = pagerState,
            beyondViewportPageCount = 1,
            userScrollEnabled = !isCurrentPageZoomed && !isScrubbingVideo,
            key = { index -> items[index].mediaStoreId },
            modifier = Modifier.fillMaxSize(),
        ) { page ->
            val pageItem = items[page]
            if (pageItem.isVideo) {
                VideoPlayerView(
                    contentUri = pageItem.contentUri,
                    isActive = page == pagerState.currentPage,
                    onSingleTap = { showControls = !showControls },
                    onControllerChanged = { ctrl ->
                        if (ctrl != null) {
                            activeVideoController = ctrl
                        } else if (activeVideoController?.contentUri == pageItem.contentUri) {
                            activeVideoController = null
                        }
                    },
                )
            } else {
                ZoomableMediaImage(
                    contentUri = pageItem.contentUri,
                    contentDescription = pageItem.displayName,
                    onSingleTap = { showControls = !showControls },
                    onZoomStateChanged = { zoomed ->
                        if (page == pagerState.currentPage) {
                            isCurrentPageZoomed = zoomed
                        }
                    },
                )
            }
        }

        ViewerChromeOverlay(
            visible = showControls,
            reducedMotion = reducedMotion,
            items = items,
            currentIndex = pagerState.currentPage,
            filmstripState = filmstripState,
            videoController = if (currentItem.isVideo) activeVideoController else null,
            onScrubbingChange = { scrubbing -> isScrubbingVideo = scrubbing },
            onBackClick = onBackClick,
            onSelectThumbnail = { targetIndex ->
                coroutineScope.launch {
                    pagerState.animateScrollToPage(targetIndex)
                }
            },
            onInfoClick = { showInfoSheet = true },
            onShareClick = { MediaShareHelper.shareMediaItems(context, listOf(currentItem)) },
            onSyncNowClick = { onSyncNowClick(currentItem) },
            onToggleFavoriteClick = { onToggleFavoriteClick(currentItem) },
            onMoveToTrashClick = { showTrashConfirm = true },
            isPrivateView = isPrivateView,
            onTogglePrivateClick = if (onTogglePrivateClick != null) {
                {
                    onTogglePrivateClick(currentItem)
                    if (items.size <= 1) onBackClick()
                }
            } else {
                null
            },
            onEditClick = if (onEditClick != null && !currentItem.isVideo) {
                { onEditClick(currentItem) }
            } else {
                null
            },
            onAiStudioClick = if (onAiStudioClick != null && !currentItem.isVideo) {
                { onAiStudioClick(currentItem) }
            } else {
                null
            },
        )

        if (showInfoSheet) {
            PhotoInfoBottomSheet(
                item = currentItem,
                onDismiss = { showInfoSheet = false },
            )
        }

        if (showTrashConfirm) {
            AlertDialog(
                onDismissRequest = { showTrashConfirm = false },
                title = { Text("Move to Trash?") },
                text = { Text("This hides the file locally for 30 days. Your PC backup stays safe.") },
                confirmButton = {
                    TextButton(
                        onClick = {
                            showTrashConfirm = false
                            onMoveToTrashClick(currentItem)
                            if (items.size <= 1) onBackClick()
                        },
                    ) {
                        Text("Move to Trash", color = MaterialTheme.colorScheme.error)
                    }
                },
                dismissButton = {
                    TextButton(onClick = { showTrashConfirm = false }) {
                        Text("Cancel")
                    }
                },
            )
        }
    }
}

@Composable
private fun ViewerChromeOverlay(
    visible: Boolean,
    reducedMotion: Boolean,
    items: List<SyncMediaEntity>,
    currentIndex: Int,
    filmstripState: LazyListState,
    videoController: VideoPlaybackController?,
    onScrubbingChange: (Boolean) -> Unit,
    onBackClick: () -> Unit,
    onSelectThumbnail: (Int) -> Unit,
    onInfoClick: () -> Unit,
    onShareClick: () -> Unit,
    onSyncNowClick: () -> Unit,
    onToggleFavoriteClick: () -> Unit,
    onMoveToTrashClick: () -> Unit,
    isPrivateView: Boolean = false,
    onTogglePrivateClick: (() -> Unit)? = null,
    onEditClick: (() -> Unit)? = null,
    onAiStudioClick: (() -> Unit)? = null,
) {
    val currentItem = items[currentIndex]
    val content: @Composable () -> Unit = {
        Box(modifier = Modifier.fillMaxSize()) {
            ViewerFloatingTopBar(
                item = currentItem,
                onBackClick = onBackClick,
                onSyncNowClick = onSyncNowClick,
                modifier = Modifier.align(Alignment.TopCenter),
            )
            if (videoController != null) {
                CenterVideoTransportButtons(
                    controller = videoController,
                    modifier = Modifier.align(Alignment.Center),
                )
            }
            ViewerBottomDock(
                items = items,
                currentIndex = currentIndex,
                filmstripState = filmstripState,
                videoController = videoController,
                onScrubbingChange = onScrubbingChange,
                isPrivateView = isPrivateView,
                onTogglePrivateClick = onTogglePrivateClick,
                onEditClick = onEditClick,
                onAiStudioClick = onAiStudioClick,
                onSelectThumbnail = onSelectThumbnail,
                onInfoClick = onInfoClick,
                onShareClick = onShareClick,
                onToggleFavoriteClick = onToggleFavoriteClick,
                onMoveToTrashClick = onMoveToTrashClick,
                modifier = Modifier.align(Alignment.BottomCenter),
            )
        }
    }

    if (reducedMotion) {
        if (visible) content()
    } else {
        AnimatedVisibility(
            visible = visible,
            enter = fadeIn(tween(150, easing = FastOutSlowInEasing)),
            exit = fadeOut(tween(140, easing = FastOutSlowInEasing)),
        ) {
            content()
        }
    }
}

@Composable
private fun ViewerFloatingTopBar(
    item: SyncMediaEntity,
    onBackClick: () -> Unit,
    onSyncNowClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val chrome = LocalGalleryChromeColors.current
    val syncColors = LocalSyncStatusColors.current
    val (syncLabel, syncIcon, syncTint) = when (item.syncStatus) {
        SyncStatus.SYNCED -> Triple("Synced", Icons.Outlined.CloudDone, syncColors.synced)
        SyncStatus.UPLOADING -> Triple("Syncing", Icons.Outlined.CloudSync, MaterialTheme.colorScheme.primary)
        SyncStatus.FAILED -> Triple("Sync failed", Icons.Outlined.CloudOff, syncColors.failed)
        SyncStatus.PENDING -> Triple("Not synced", Icons.Outlined.CloudOff, syncColors.pending)
    }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .statusBarsPadding()
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Surface(
            shape = CircleShape,
            color = chrome.pillBackground,
            border = BorderStroke(1.dp, chrome.pillBorder),
            shadowElevation = 6.dp,
            modifier = Modifier.size(44.dp),
        ) {
            IconButton(onClick = onBackClick) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowLeft,
                    contentDescription = "Back",
                    tint = MaterialTheme.colorScheme.onBackground,
                )
            }
        }

        Surface(
            onClick = onSyncNowClick,
            shape = RoundedCornerShape(22.dp),
            color = chrome.pillBackground,
            border = BorderStroke(1.dp, chrome.pillBorder),
            shadowElevation = 6.dp,
            modifier = Modifier.height(38.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.padding(horizontal = 12.dp),
            ) {
                Icon(
                    imageVector = syncIcon,
                    contentDescription = syncLabel,
                    tint = syncTint,
                    modifier = Modifier.size(18.dp),
                )
                Text(
                    text = syncLabel,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.onBackground,
                )
            }
        }
    }
}

@Composable
private fun CenterVideoTransportButtons(
    controller: VideoPlaybackController,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(24.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Surface(
            onClick = { controller.seekBy(-10_000L) },
            shape = CircleShape,
            color = Color.Black.copy(alpha = 0.52f),
            modifier = Modifier.size(46.dp),
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = Icons.Rounded.Replay10,
                    contentDescription = "Back 10 seconds",
                    tint = Color.White,
                    modifier = Modifier.size(24.dp),
                )
            }
        }
        Surface(
            onClick = { controller.togglePlayPause() },
            shape = CircleShape,
            color = Color.Black.copy(alpha = 0.62f),
            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.25f)),
            modifier = Modifier.size(64.dp),
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = if (controller.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                    contentDescription = if (controller.isPlaying) "Pause" else "Play",
                    tint = Color.White,
                    modifier = Modifier.size(34.dp),
                )
            }
        }
        Surface(
            onClick = { controller.seekBy(10_000L) },
            shape = CircleShape,
            color = Color.Black.copy(alpha = 0.52f),
            modifier = Modifier.size(46.dp),
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = Icons.Rounded.Forward10,
                    contentDescription = "Forward 10 seconds",
                    tint = Color.White,
                    modifier = Modifier.size(24.dp),
                )
            }
        }
    }
}

@Composable
private fun VideoControlBar(
    controller: VideoPlaybackController,
    onScrubbingChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    val chrome = LocalGalleryChromeColors.current
    val duration = controller.durationMs.coerceAtLeast(1L)
    var isDragging by remember { mutableStateOf(false) }
    var dragFraction by remember { mutableFloatStateOf(0f) }

    val progressFraction = if (isDragging) {
        dragFraction
    } else {
        (controller.positionMs.toFloat() / duration.toFloat()).coerceIn(0f, 1f)
    }
    val displayedMs = if (isDragging) {
        (dragFraction * duration).roundToLong()
    } else {
        controller.positionMs
    }

    Surface(
        shape = RoundedCornerShape(24.dp),
        color = chrome.pillBackground,
        border = BorderStroke(1.dp, chrome.pillBorder),
        shadowElevation = 8.dp,
        modifier = modifier
            .padding(horizontal = 12.dp)
            .widthIn(max = 440.dp)
            .fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(
                    text = formatDurationLabel(displayedMs),
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.onBackground,
                )
                Slider(
                    value = progressFraction,
                    onValueChange = { next ->
                        if (!isDragging) {
                            isDragging = true
                            onScrubbingChange(true)
                        }
                        dragFraction = next
                    },
                    onValueChangeFinished = {
                        controller.seekTo((dragFraction * duration).roundToLong())
                        isDragging = false
                        onScrubbingChange(false)
                    },
                    colors = SliderDefaults.colors(
                        thumbColor = MaterialTheme.colorScheme.primary,
                        activeTrackColor = MaterialTheme.colorScheme.primary,
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .height(28.dp),
                )
                Text(
                    text = formatDurationLabel(controller.durationMs),
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    IconButton(
                        onClick = { controller.togglePlayPause() },
                        modifier = Modifier.size(34.dp),
                    ) {
                        Icon(
                            imageVector = if (controller.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                            contentDescription = if (controller.isPlaying) "Pause" else "Play",
                            tint = MaterialTheme.colorScheme.onBackground,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                    IconButton(
                        onClick = { controller.toggleMute() },
                        modifier = Modifier.size(34.dp),
                    ) {
                        Icon(
                            imageVector = if (controller.isMuted) Icons.Rounded.VolumeOff else Icons.Rounded.VolumeUp,
                            contentDescription = if (controller.isMuted) "Unmute" else "Mute",
                            tint = if (controller.isMuted) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onBackground,
                            modifier = Modifier.size(19.dp),
                        )
                    }
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Surface(
                        onClick = { controller.cycleSpeed() },
                        shape = RoundedCornerShape(999.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
                    ) {
                        val speedLabel = if (controller.playbackSpeed == 1f) {
                            "1x"
                        } else {
                            "${controller.playbackSpeed.toString().removeSuffix(".0")}x"
                        }
                        Text(
                            text = speedLabel,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                        )
                    }
                    IconButton(
                        onClick = { controller.toggleLoop() },
                        modifier = Modifier.size(34.dp),
                    ) {
                        Icon(
                            imageVector = if (controller.isLooping) Icons.Rounded.RepeatOne else Icons.Rounded.Repeat,
                            contentDescription = if (controller.isLooping) "Loop on" else "Loop off",
                            tint = if (controller.isLooping) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(19.dp),
                        )
                    }
                }
            }
        }
    }
}

private fun formatDurationLabel(ms: Long): String {
    val totalSeconds = (ms.coerceAtLeast(0L) / 1000L)
    val hours = totalSeconds / 3600L
    val minutes = (totalSeconds % 3600L) / 60L
    val seconds = totalSeconds % 60L
    return if (hours > 0L) {
        "%d:%02d:%02d".format(hours, minutes, seconds)
    } else {
        "%d:%02d".format(minutes, seconds)
    }
}

@Composable
private fun ViewerBottomDock(
    items: List<SyncMediaEntity>,
    currentIndex: Int,
    filmstripState: LazyListState,
    videoController: VideoPlaybackController?,
    onScrubbingChange: (Boolean) -> Unit,
    isPrivateView: Boolean = false,
    onTogglePrivateClick: (() -> Unit)? = null,
    onEditClick: (() -> Unit)? = null,
    onAiStudioClick: (() -> Unit)? = null,
    onSelectThumbnail: (Int) -> Unit,
    onInfoClick: () -> Unit,
    onShareClick: () -> Unit,
    onToggleFavoriteClick: () -> Unit,
    onMoveToTrashClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val chrome = LocalGalleryChromeColors.current
    val context = LocalContext.current
    Column(
        modifier = modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(bottom = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        if (videoController != null) {
            VideoControlBar(
                controller = videoController,
                onScrubbingChange = onScrubbingChange,
            )
        }
        if (items.size > 1) {
            LazyRow(
                state = filmstripState,
                contentPadding = PaddingValues(horizontal = 24.dp),
                horizontalArrangement = Arrangement.spacedBy(3.dp),
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp),
            ) {
                itemsIndexed(
                    items = items,
                    key = { _, item -> item.mediaStoreId },
                    contentType = { _, item -> if (item.isVideo) "video_thumb" else "photo_thumb" },
                ) { index, thumb ->
                    val isCurrent = index == currentIndex
                    val thumbRequest = rememberThumbnailRequest(
                        context = context,
                        contentUri = thumb.contentUri,
                        targetSizePx = ThumbnailRequests.FILMSTRIP_THUMB_PX,
                    )
                    Box(
                        modifier = Modifier
                            .width(if (isCurrent) 42.dp else 32.dp)
                            .height(if (isCurrent) 48.dp else 40.dp)
                            .clip(RoundedCornerShape(4.dp))
                            .then(
                                if (isCurrent) {
                                    Modifier.border(
                                        width = 2.dp,
                                        color = Color.White,
                                        shape = RoundedCornerShape(4.dp),
                                    )
                                } else {
                                    Modifier
                                },
                            )
                            .clickable { onSelectThumbnail(index) },
                    ) {
                        AsyncImage(
                            model = thumbRequest,
                            contentDescription = thumb.displayName,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize(),
                        )
                        if (thumb.isVideo) {
                            Icon(
                                imageVector = Icons.Rounded.PlayArrow,
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier
                                    .align(Alignment.BottomEnd)
                                    .padding(2.dp)
                                    .size(11.dp),
                            )
                        }
                    }
                }
            }
        }

        Surface(
            shape = RoundedCornerShape(32.dp),
            color = chrome.pillBackground,
            border = BorderStroke(1.dp, chrome.pillBorder),
            shadowElevation = 10.dp,
            modifier = Modifier
                .padding(horizontal = 12.dp, vertical = 2.dp)
                .widthIn(max = 440.dp)
                .fillMaxWidth()
                .height(64.dp),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 8.dp),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                val isFavorite = items[currentIndex].isFavorite
                IconButton(
                    onClick = onToggleFavoriteClick,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight(),
                ) {
                    Icon(
                        imageVector = if (isFavorite) Icons.Rounded.Favorite else Icons.Outlined.FavoriteBorder,
                        contentDescription = if (isFavorite) "Remove favorite" else "Add to favorites",
                        tint = if (isFavorite) Color(0xFFE53935) else MaterialTheme.colorScheme.onBackground,
                        modifier = Modifier.size(24.dp),
                    )
                }
                if (onEditClick != null && !items[currentIndex].isVideo) {
                    IconButton(
                        onClick = onEditClick,
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight(),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Edit,
                            contentDescription = "Edit photo",
                            tint = MaterialTheme.colorScheme.onBackground,
                            modifier = Modifier.size(24.dp),
                        )
                    }
                }
                if (onAiStudioClick != null && !items[currentIndex].isVideo) {
                    IconButton(
                        onClick = onAiStudioClick,
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight(),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.AutoFixHigh,
                            contentDescription = "AI Studio",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(24.dp),
                        )
                    }
                }
                if (onTogglePrivateClick != null) {
                    IconButton(
                        onClick = onTogglePrivateClick,
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight(),
                    ) {
                        Icon(
                            imageVector = if (isPrivateView) Icons.Outlined.LockOpen else Icons.Outlined.Lock,
                            contentDescription = if (isPrivateView) "Remove from Private" else "Move to Private",
                            tint = MaterialTheme.colorScheme.onBackground,
                            modifier = Modifier.size(24.dp),
                        )
                    }
                }
                IconButton(
                    onClick = onShareClick,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight(),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Share,
                        contentDescription = "Share",
                        tint = MaterialTheme.colorScheme.onBackground,
                        modifier = Modifier.size(24.dp),
                    )
                }
                IconButton(
                    onClick = onInfoClick,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight(),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Info,
                        contentDescription = "Info",
                        tint = MaterialTheme.colorScheme.onBackground,
                        modifier = Modifier.size(24.dp),
                    )
                }
                IconButton(
                    onClick = onMoveToTrashClick,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight(),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Delete,
                        contentDescription = "Move to Trash",
                        tint = MaterialTheme.colorScheme.onBackground,
                        modifier = Modifier.size(24.dp),
                    )
                }
            }
        }
    }
}
