package com.photosync.desktop.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.onPointerEvent
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.photosync.desktop.data.LibraryMediaItem
import com.photosync.desktop.ui.components.PhotoSyncIcons
import com.photosync.desktop.ui.components.ThumbnailBitmapLoader
import com.photosync.desktop.ui.theme.PhotoSyncSpacing
import com.photosync.shared.design.PhotoSyncRadiusTokens
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.nio.file.Files
import java.nio.file.Paths
import javax.imageio.ImageIO

data class ViewerState(
    val items: List<LibraryMediaItem>,
    val currentIndex: Int,
    val showInfoPanel: Boolean = false,
) {
    val currentItem: LibraryMediaItem?
        get() = items.getOrNull(currentIndex)

    val hasPrevious: Boolean
        get() = currentIndex > 0

    val hasNext: Boolean
        get() = currentIndex in 0 until items.lastIndex

    fun previous(): ViewerState =
        if (hasPrevious) copy(currentIndex = currentIndex - 1) else this

    fun next(): ViewerState =
        if (hasNext) copy(currentIndex = currentIndex + 1) else this

    fun toggleInfo(): ViewerState = copy(showInfoPanel = !showInfoPanel)

    companion object {
        fun openAt(
            items: List<LibraryMediaItem>,
            targetId: String,
            showInfoPanel: Boolean = false,
        ): ViewerState? {
            if (items.isEmpty()) return null
            val idx = items.indexOfFirst { it.record.id == targetId }.coerceAtLeast(0)
            return ViewerState(items = items, currentIndex = idx, showInfoPanel = showInfoPanel)
        }
    }
}

@OptIn(ExperimentalComposeUiApi::class)
@Composable
fun DesktopPhotoViewer(
    state: ViewerState,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    onSelectIndex: ((Int) -> Unit)? = null,
    thumbnailLoader: ThumbnailBitmapLoader? = null,
    onToggleInfo: () -> Unit,
    onToggleFavorite: ((LibraryMediaItem) -> Unit)? = null,
    onEditItem: ((LibraryMediaItem) -> Unit)? = null,
    onCopyItem: ((LibraryMediaItem) -> Unit)? = null,
    onExportItem: ((LibraryMediaItem) -> Unit)? = null,
    onMoveToTrash: ((LibraryMediaItem) -> Unit)? = null,
    onOpenExternally: (LibraryMediaItem) -> Unit,
    onShowInFolder: (LibraryMediaItem) -> Unit,
    onClose: () -> Unit,
    infoPanelContent: (@Composable (LibraryMediaItem) -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val item = state.currentItem ?: return
    var zoomScale by remember(item.record.id) { mutableStateOf(1f) }
    var panX by remember(item.record.id) { mutableStateOf(0f) }
    var panY by remember(item.record.id) { mutableStateOf(0f) }
    val fullBitmap by produceState<ImageBitmap?>(
        initialValue = null,
        key1 = item.record.id,
        key2 = item.record.storedFilePath,
    ) {
        value = if (item.isVideo) {
            null
        } else {
            withContext(Dispatchers.IO) {
                runCatching {
                    val path = Paths.get(item.record.storedFilePath)
                    if (!Files.isRegularFile(path)) return@runCatching null
                    Files.newInputStream(path).use { ImageIO.read(it)?.toComposeImageBitmap() }
                }.getOrNull()
            }
        }
    }

    Surface(
        modifier = modifier.fillMaxSize(),
        color = Color(0xFF0A0E14),
        contentColor = Color(0xFFE8EDF4),
    ) {
        Row(modifier = Modifier.fillMaxSize()) {
            Column(modifier = Modifier.weight(1f).fillMaxHeight()) {
                // Top viewer bar
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Color(0xE610151C))
                        .padding(horizontal = PhotoSyncSpacing.lg, vertical = PhotoSyncSpacing.md),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(PhotoSyncSpacing.md),
                        modifier = Modifier.weight(1f),
                    ) {
                        OutlinedButton(onClick = onClose) {
                            Text("Close", color = Color(0xFFE8EDF4))
                        }
                        Column {
                            Text(
                                text = item.record.fileName,
                                style = MaterialTheme.typography.titleMedium,
                                color = Color(0xFFE8EDF4),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = "${state.currentIndex + 1} / ${state.items.size}",
                                style = MaterialTheme.typography.bodySmall,
                                color = Color(0xFF93A0B1),
                            )
                        }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(PhotoSyncSpacing.sm)) {
                        if (!item.isVideo) {
                            OutlinedButton(
                                onClick = {
                                    zoomScale = if (zoomScale > 1.05f) 1f else 2f
                                    if (zoomScale == 1f) { panX = 0f; panY = 0f }
                                },
                            ) {
                                Text(
                                    text = "${(zoomScale * 100).toInt()}%",
                                    color = Color(0xFFE8EDF4),
                                )
                            }
                        }
                        if (onToggleFavorite != null) {
                            OutlinedButton(onClick = { onToggleFavorite(item) }) {
                                Icon(
                                    imageVector = if (item.isFavorite) PhotoSyncIcons.HeartFilled else PhotoSyncIcons.HeartOutline,
                                    contentDescription = if (item.isFavorite) "Remove favorite" else "Favorite",
                                    tint = if (item.isFavorite) Color(0xFFFF6B81) else Color(0xFFE8EDF4),
                                    modifier = Modifier.size(16.dp),
                                )
                                Spacer(modifier = Modifier.size(6.dp))
                                Text(
                                    text = if (item.isFavorite) "Favorited" else "Favorite",
                                    color = Color(0xFFE8EDF4),
                                )
                            }
                        }
                        if (onEditItem != null && !item.isVideo) {
                            OutlinedButton(onClick = { onEditItem(item) }) {
                                Text("Edit", color = Color(0xFFE8EDF4))
                            }
                        }
                        if (onCopyItem != null) {
                            TextButton(onClick = { onCopyItem(item) }) {
                                Text("Copy", color = Color(0xFFE8EDF4))
                            }
                        }
                        if (onExportItem != null) {
                            TextButton(onClick = { onExportItem(item) }) {
                                Text("Export", color = Color(0xFFE8EDF4))
                            }
                        }
                        if (onMoveToTrash != null) {
                            TextButton(onClick = { onMoveToTrash(item) }) {
                                Text("Trash", color = Color(0xFFFFB4AB))
                            }
                        }
                        TextButton(onClick = { onShowInFolder(item) }) {
                            Text("Show in folder", color = Color(0xFFE8EDF4))
                        }
                        OutlinedButton(onClick = onToggleInfo) {
                            Text(
                                text = if (state.showInfoPanel) "Hide info" else "Info",
                                color = Color(0xFFE8EDF4),
                            )
                        }
                    }
                }

                // Media canvas with previous/next arrows and scroll zoom
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(0.dp))
                        .onPointerEvent(PointerEventType.Scroll) { event ->
                            if (!item.isVideo) {
                                val deltaY = event.changes.firstOrNull()?.scrollDelta?.y ?: 0f
                                if (deltaY != 0f) {
                                    val factor = if (deltaY < 0f) 1.15f else 0.87f
                                    zoomScale = (zoomScale * factor).coerceIn(1f, 4f)
                                    if (zoomScale <= 1.02f) { panX = 0f; panY = 0f }
                                }
                            }
                        }
                        .pointerInput(item.record.id, zoomScale) {
                            detectDragGestures { change, dragAmount ->
                                if (zoomScale > 1.05f) {
                                    change.consume()
                                    panX += dragAmount.x
                                    panY += dragAmount.y
                                }
                            }
                        }
                        .padding(horizontal = PhotoSyncSpacing.lg, vertical = PhotoSyncSpacing.sm),
                    contentAlignment = Alignment.Center,
                ) {
                    if (item.isVideo) {
                        Column(
                            modifier = Modifier
                                .clip(RoundedCornerShape(PhotoSyncRadiusTokens.CARD.dp))
                                .background(Color(0xFF1A212B))
                                .padding(PhotoSyncSpacing.xl),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(PhotoSyncSpacing.md),
                        ) {
                            Icon(
                                imageVector = PhotoSyncIcons.Photos,
                                contentDescription = item.record.fileName,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(48.dp),
                            )
                            Text(
                                text = item.record.fileName,
                                style = MaterialTheme.typography.titleMedium,
                                color = Color(0xFFE8EDF4),
                            )
                            Text(
                                text = "Video file (${item.record.mimeType})",
                                style = MaterialTheme.typography.bodySmall,
                                color = Color(0xFF93A0B1),
                            )
                            Button(onClick = { onOpenExternally(item) }) {
                                Text("Open in Windows Player")
                            }
                        }
                    } else {
                        val loaded = fullBitmap
                        if (loaded != null) {
                            Image(
                                bitmap = loaded,
                                contentDescription = item.record.fileName,
                                contentScale = ContentScale.Fit,
                                modifier = Modifier
                                    .fillMaxSize()
                                    .graphicsLayer(
                                        scaleX = zoomScale,
                                        scaleY = zoomScale,
                                        translationX = panX,
                                        translationY = panY,
                                    ),
                            )
                        } else {
                            Text(
                                text = "Loading ${item.record.fileName}...",
                                style = MaterialTheme.typography.bodyMedium,
                                color = Color(0xFF93A0B1),
                            )
                        }
                    }

                    if (state.hasPrevious) {
                        ViewerNavArrow(
                            label = "<",
                            onClick = onPrevious,
                            modifier = Modifier.align(Alignment.CenterStart),
                        )
                    }
                    if (state.hasNext) {
                        ViewerNavArrow(
                            label = ">",
                            onClick = onNext,
                            modifier = Modifier.align(Alignment.CenterEnd),
                        )
                    }
                }

                if (thumbnailLoader != null && state.items.size > 1 && onSelectIndex != null) {
                    val stripState = rememberLazyListState()
                    LaunchedEffect(state.currentIndex) {
                        stripState.animateScrollToItem(state.currentIndex.coerceIn(0, state.items.lastIndex))
                    }
                    LazyRow(
                        state = stripState,
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(Color(0xE610151C))
                            .padding(vertical = PhotoSyncSpacing.sm),
                        contentPadding = PaddingValues(horizontal = PhotoSyncSpacing.lg),
                        horizontalArrangement = Arrangement.spacedBy(PhotoSyncSpacing.xs),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        itemsIndexed(state.items, key = { _, it -> it.record.id }) { idx, stripItem ->
                            val isActive = idx == state.currentIndex
                            val stripThumb by produceState<ImageBitmap?>(
                                initialValue = null,
                                key1 = stripItem.record.id,
                                key2 = stripItem.record.storedFilePath,
                            ) {
                                value = thumbnailLoader.loadThumbnail(
                                    mediaId = stripItem.record.id,
                                    storedFilePath = stripItem.record.storedFilePath,
                                    mimeType = stripItem.record.mimeType,
                                )
                            }
                            Box(
                                modifier = Modifier
                                    .size(52.dp)
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(Color(0xFF1A212B))
                                    .border(
                                        width = if (isActive) 2.dp else 1.dp,
                                        color = if (isActive) MaterialTheme.colorScheme.primary else Color(0x33FFFFFF),
                                        shape = RoundedCornerShape(6.dp),
                                    )
                                    .clickable { onSelectIndex(idx) },
                                contentAlignment = Alignment.Center,
                            ) {
                                val loadedStrip = stripThumb
                                if (loadedStrip != null) {
                                    Image(
                                        bitmap = loadedStrip,
                                        contentDescription = stripItem.record.fileName,
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier.fillMaxSize(),
                                    )
                                }
                            }
                        }
                    }
                }
            }

            if (state.showInfoPanel && infoPanelContent != null) {
                infoPanelContent(item)
            }
        }
    }
}

@Composable
private fun ViewerNavArrow(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        onClick = onClick,
        modifier = modifier.size(44.dp),
        shape = CircleShape,
        color = Color(0xD91A212B),
        contentColor = Color(0xFFE8EDF4),
        border = BorderStroke(1.dp, Color(0x40FFFFFF)),
    ) {
        Box(contentAlignment = Alignment.Center) {
            Text(
                text = label,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
            )
        }
    }
}
