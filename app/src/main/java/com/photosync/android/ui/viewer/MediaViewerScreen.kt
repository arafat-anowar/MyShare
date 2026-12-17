package com.photosync.android.ui.viewer

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.photosync.android.data.SyncMediaEntity
import com.photosync.android.ui.components.rememberReducedMotion
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

object ViewerFormatter {
    private val dateFormatter = DateTimeFormatter.ofPattern("d MMM yyyy", Locale.getDefault())
    private val timeFormatter = DateTimeFormatter.ofPattern("h:mm a", Locale.getDefault())

    fun formatDate(millis: Long, zoneId: ZoneId = ZoneId.systemDefault()): String =
        Instant.ofEpochMilli(millis).atZone(zoneId).format(dateFormatter)

    fun formatTime(millis: Long, zoneId: ZoneId = ZoneId.systemDefault()): String =
        Instant.ofEpochMilli(millis).atZone(zoneId).format(timeFormatter)
}

/**
 * Full-screen media viewer matching design-mobile.md Section 4.4:
 * black background, swipe between items, zoom/pan, tap to hide controls,
 * top bar (back, date, more), and bottom bar (Info, Sync now).
 */
@Composable
fun MediaViewerScreen(
    items: List<SyncMediaEntity>,
    initialIndex: Int,
    onBackClick: () -> Unit,
    onSyncNowClick: (SyncMediaEntity) -> Unit,
    modifier: Modifier = Modifier,
) {
    if (items.isEmpty()) {
        Box(
            modifier = modifier
                .fillMaxSize()
                .background(Color.Black),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = "Media unavailable",
                style = MaterialTheme.typography.bodyMedium,
                color = Color.White,
            )
        }
        return
    }

    val safeInitialIndex = initialIndex.coerceIn(0, items.lastIndex)
    val pagerState = rememberPagerState(
        initialPage = safeInitialIndex,
        pageCount = { items.size },
    )
    var showControls by remember { mutableStateOf(true) }
    var showMoreMenu by remember { mutableStateOf(false) }
    var showInfoSheet by remember { mutableStateOf(false) }
    var isCurrentPageZoomed by remember { mutableStateOf(false) }
    val reducedMotion = rememberReducedMotion()

    LaunchedEffect(pagerState.currentPage) {
        isCurrentPageZoomed = false
    }

    val currentItem = items[pagerState.currentPage]

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color.Black),
    ) {
        HorizontalPager(
            state = pagerState,
            userScrollEnabled = !isCurrentPageZoomed,
            key = { index -> items[index].mediaStoreId },
            modifier = Modifier.fillMaxSize(),
        ) { page ->
            val pageItem = items[page]
            if (pageItem.isVideo) {
                VideoPlayerView(
                    contentUri = pageItem.contentUri,
                    isActive = page == pagerState.currentPage,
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
            item = currentItem,
            showMoreMenu = showMoreMenu,
            onToggleMoreMenu = { showMoreMenu = it },
            onBackClick = onBackClick,
            onInfoClick = { showInfoSheet = true },
            onSyncNowClick = { onSyncNowClick(currentItem) },
        )

        if (showInfoSheet) {
            PhotoInfoBottomSheet(
                item = currentItem,
                onDismiss = { showInfoSheet = false },
            )
        }
    }
}

@Composable
private fun ViewerChromeOverlay(
    visible: Boolean,
    reducedMotion: Boolean,
    item: SyncMediaEntity,
    showMoreMenu: Boolean,
    onToggleMoreMenu: (Boolean) -> Unit,
    onBackClick: () -> Unit,
    onInfoClick: () -> Unit,
    onSyncNowClick: () -> Unit,
) {
    val content: @Composable () -> Unit = {
        Box(modifier = Modifier.fillMaxSize()) {
            ViewerTopBar(
                item = item,
                showMoreMenu = showMoreMenu,
                onToggleMoreMenu = onToggleMoreMenu,
                onBackClick = onBackClick,
                onInfoClick = onInfoClick,
                modifier = Modifier.align(Alignment.TopCenter),
            )
            ViewerBottomBar(
                onInfoClick = onInfoClick,
                onSyncNowClick = onSyncNowClick,
                modifier = Modifier.align(Alignment.BottomCenter),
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

@Composable
private fun ViewerTopBar(
    item: SyncMediaEntity,
    showMoreMenu: Boolean,
    onToggleMoreMenu: (Boolean) -> Unit,
    onBackClick: () -> Unit,
    onInfoClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val timestamp = item.takenAtMillis?.takeIf { it > 0L } ?: item.modifiedAtMillis
    Row(
        modifier = modifier
            .fillMaxWidth()
            .background(
                Brush.verticalGradient(
                    listOf(Color.Black.copy(alpha = 0.72f), Color.Transparent),
                ),
            )
            .statusBarsPadding()
            .padding(horizontal = 8.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBackClick) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                    contentDescription = "Back",
                    tint = Color.White,
                )
            }
            Column {
                Text(
                    text = ViewerFormatter.formatDate(timestamp),
                    style = MaterialTheme.typography.titleMedium,
                    color = Color.White,
                )
                Text(
                    text = ViewerFormatter.formatTime(timestamp),
                    style = MaterialTheme.typography.bodySmall,
                    color = Color.White.copy(alpha = 0.75f),
                )
            }
        }

        Box {
            IconButton(onClick = { onToggleMoreMenu(true) }) {
                Icon(
                    imageVector = Icons.Rounded.MoreVert,
                    contentDescription = "More options",
                    tint = Color.White,
                )
            }
            DropdownMenu(
                expanded = showMoreMenu,
                onDismissRequest = { onToggleMoreMenu(false) },
            ) {
                DropdownMenuItem(
                    text = { Text("Details") },
                    onClick = {
                        onToggleMoreMenu(false)
                        onInfoClick()
                    },
                )
            }
        }
    }
}

@Composable
private fun ViewerBottomBar(
    onInfoClick: () -> Unit,
    onSyncNowClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .background(
                Brush.verticalGradient(
                    listOf(Color.Transparent, Color.Black.copy(alpha = 0.75f)),
                ),
            )
            .navigationBarsPadding()
            .padding(horizontal = 24.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.SpaceEvenly,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        TextButton(
            onClick = onInfoClick,
            modifier = Modifier.defaultMinSize(minHeight = 48.dp),
        ) {
            Icon(
                imageVector = Icons.Rounded.Info,
                contentDescription = null,
                tint = Color.White,
            )
            Text(
                text = "Info",
                color = Color.White,
                modifier = Modifier.padding(start = 6.dp),
            )
        }
        TextButton(
            onClick = onSyncNowClick,
            modifier = Modifier.defaultMinSize(minHeight = 48.dp),
        ) {
            Icon(
                imageVector = Icons.Rounded.Sync,
                contentDescription = null,
                tint = Color.White,
            )
            Text(
                text = "Sync now",
                color = Color.White,
                modifier = Modifier.padding(start = 6.dp),
            )
        }
    }
}
