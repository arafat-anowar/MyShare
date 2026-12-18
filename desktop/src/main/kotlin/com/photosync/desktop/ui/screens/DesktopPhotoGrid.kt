package com.photosync.desktop.ui.screens

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import kotlinx.coroutines.launch
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.isCtrlPressed
import androidx.compose.ui.input.pointer.isSecondaryPressed
import androidx.compose.ui.input.pointer.isShiftPressed
import androidx.compose.ui.input.pointer.onPointerEvent
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.photosync.desktop.data.CustomAlbumRecord
import com.photosync.desktop.data.LibraryMediaItem
import com.photosync.desktop.ui.components.PhotoSyncIcons
import com.photosync.desktop.ui.components.ThumbnailBitmapLoader
import com.photosync.desktop.ui.theme.PhotoSyncSpacing
import com.photosync.shared.design.PhotoSyncRadiusTokens

data class SelectionState(
    val selectedIds: Set<String> = emptySet(),
    val anchorId: String? = null,
)

object PhotoGridSelection {

    fun filterByFileName(
        items: List<LibraryMediaItem>,
        query: String,
    ): List<LibraryMediaItem> {
        val trimmed = query.trim()
        if (trimmed.isEmpty()) return items
        return items.filter { item ->
            item.record.fileName.contains(trimmed, ignoreCase = true) ||
                item.record.relativePath.contains(trimmed, ignoreCase = true)
        }
    }

    fun applyClick(
        state: SelectionState,
        orderedIds: List<String>,
        clickedId: String,
        ctrlPressed: Boolean,
        shiftPressed: Boolean,
    ): SelectionState {
        if (shiftPressed && state.anchorId != null) {
            val anchorIdx = orderedIds.indexOf(state.anchorId)
            val targetIdx = orderedIds.indexOf(clickedId)
            if (anchorIdx >= 0 && targetIdx >= 0) {
                val range = if (anchorIdx <= targetIdx) anchorIdx..targetIdx else targetIdx..anchorIdx
                val rangeIds = range.map { orderedIds[it] }.toSet()
                val next = if (ctrlPressed) state.selectedIds + rangeIds else rangeIds
                return SelectionState(selectedIds = next, anchorId = state.anchorId)
            }
        }
        if (ctrlPressed) {
            val next = if (clickedId in state.selectedIds) {
                state.selectedIds - clickedId
            } else {
                state.selectedIds + clickedId
            }
            return SelectionState(selectedIds = next, anchorId = clickedId)
        }
        return SelectionState(selectedIds = setOf(clickedId), anchorId = clickedId)
    }
}

@Composable
fun DesktopPhotoGrid(
    items: List<LibraryMediaItem>,
    thumbnailSizeDp: Float,
    thumbnailLoader: ThumbnailBitmapLoader,
    selectionState: SelectionState,
    onSelectionChange: (SelectionState) -> Unit,
    onOpenItem: (LibraryMediaItem) -> Unit,
    onEditItem: ((LibraryMediaItem) -> Unit)? = null,
    onShowInFolder: (LibraryMediaItem) -> Unit,
    onShowInfo: (LibraryMediaItem) -> Unit,
    onToggleFavorite: ((LibraryMediaItem) -> Unit)? = null,
    onSetSelectionFavorite: ((Set<String>, Boolean) -> Unit)? = null,
    customAlbums: List<CustomAlbumRecord> = emptyList(),
    onAddSelectionToAlbum: ((albumId: String, mediaIds: Set<String>) -> Unit)? = null,
    onCreateAlbumWithSelection: ((albumName: String, mediaIds: Set<String>) -> Unit)? = null,
    onRemoveSelectionFromAlbum: ((Set<String>) -> Unit)? = null,
    onCopySelection: ((List<LibraryMediaItem>) -> Unit)? = null,
    onExportSelection: ((List<LibraryMediaItem>) -> Unit)? = null,
    onSetSelectionPrivate: ((Set<String>) -> Unit)? = null,
    privateActionLabel: String = "Hide in Private",
    onMoveSelectionToTrash: ((Set<String>) -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val dateGroups = remember(items) { DateGrouping.groupByDate(items) }
    val timelineBuckets = remember(dateGroups) { DateGrouping.buildTimelineBuckets(dateGroups) }
    val orderedItems = remember(dateGroups) { dateGroups.flatMap { it.items } }
    val orderedIds = remember(orderedItems) { orderedItems.map { it.record.id } }
    val focusRequester = remember { FocusRequester() }
    val gridState = rememberLazyGridState()
    val coroutineScope = rememberCoroutineScope()
    val activeTimelineBucket = remember(timelineBuckets, gridState.firstVisibleItemIndex) {
        DateGrouping.activeBucketForGridIndex(timelineBuckets, gridState.firstVisibleItemIndex)
    }

    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val gridContainerWidthDp = maxWidth.value
        Column(
            modifier = Modifier
                .fillMaxSize()
                .focusRequester(focusRequester)
                .focusable()
                .onKeyEvent { keyEvent ->
                    if (keyEvent.type != KeyEventType.KeyDown || orderedItems.isEmpty()) return@onKeyEvent false
                    val columns = GridNavigationMath.estimateColumnCount(
                        availableWidthDp = gridContainerWidthDp,
                        minThumbnailDp = thumbnailSizeDp,
                    )
                    val activeId = selectionState.anchorId ?: selectionState.selectedIds.firstOrNull()
                    val activeIndex = activeId?.let { orderedIds.indexOf(it) } ?: -1

                    fun move(direction: GridNavDirection): Boolean {
                        val nextIdx = GridNavigationMath.moveSelectionIndex(
                            currentIndex = activeIndex,
                            itemCount = orderedItems.size,
                            columns = columns,
                            direction = direction,
                        )
                        if (nextIdx in orderedIds.indices) {
                            val id = orderedIds[nextIdx]
                            onSelectionChange(SelectionState(selectedIds = setOf(id), anchorId = id))
                            return true
                        }
                        return false
                    }

                    when {
                        keyEvent.isCtrlPressed && keyEvent.key == Key.A -> {
                            onSelectionChange(
                                SelectionState(
                                    selectedIds = orderedIds.toSet(),
                                    anchorId = orderedIds.firstOrNull(),
                                ),
                            )
                            true
                        }
                        keyEvent.key == Key.DirectionLeft -> move(GridNavDirection.LEFT)
                        keyEvent.key == Key.DirectionRight -> move(GridNavDirection.RIGHT)
                        keyEvent.key == Key.DirectionUp -> move(GridNavDirection.UP)
                        keyEvent.key == Key.DirectionDown -> move(GridNavDirection.DOWN)
                        keyEvent.key == Key.Enter -> {
                            val target = orderedItems.getOrNull(activeIndex) ?: orderedItems.firstOrNull()
                            if (target != null) {
                                onOpenItem(target)
                                true
                            } else {
                                false
                            }
                        }
                        keyEvent.key == Key.Escape && selectionState.selectedIds.isNotEmpty() -> {
                            onSelectionChange(SelectionState())
                            true
                        }
                        else -> false
                    }
                },
        ) {
            if (selectionState.selectedIds.isNotEmpty()) {
                val selectedItems = orderedItems.filter { it.record.id in selectionState.selectedIds }
                val allFavorited = selectedItems.isNotEmpty() && selectedItems.all { it.isFavorite }
                SelectionActionBar(
                    selectedCount = selectionState.selectedIds.size,
                    allFavorited = allFavorited,
                    onToggleSelectionFavorite = onSetSelectionFavorite?.let { callback ->
                        { callback(selectionState.selectedIds, !allFavorited) }
                    },
                    customAlbums = customAlbums,
                    onAddToAlbum = onAddSelectionToAlbum?.let { callback ->
                        { albumId -> callback(albumId, selectionState.selectedIds) }
                    },
                    onCreateAlbum = onCreateAlbumWithSelection?.let { callback ->
                        { name -> callback(name, selectionState.selectedIds) }
                    },
                    onRemoveFromAlbum = onRemoveSelectionFromAlbum?.let { callback ->
                        { callback(selectionState.selectedIds) }
                    },
                    onCopy = onCopySelection?.let { callback ->
                        { callback(selectedItems) }
                    },
                    onExport = onExportSelection?.let { callback ->
                        { callback(selectedItems) }
                    },
                    onTogglePrivate = onSetSelectionPrivate?.let { callback ->
                        { callback(selectionState.selectedIds) }
                    },
                    privateActionLabel = privateActionLabel,
                    onMoveToTrash = onMoveSelectionToTrash?.let { callback ->
                        { callback(selectionState.selectedIds) }
                    },
                    onClear = { onSelectionChange(SelectionState()) },
                )
            }

            Row(modifier = Modifier.weight(1f).fillMaxWidth()) {
                LazyVerticalGrid(
                    columns = GridCells.Adaptive(minSize = thumbnailSizeDp.dp),
                    state = gridState,
                    modifier = Modifier.weight(1f).fillMaxHeight(),
                    contentPadding = PaddingValues(PhotoSyncSpacing.lg),
                    horizontalArrangement = Arrangement.spacedBy(GridSizeMetrics.GAP_DP.dp),
                    verticalArrangement = Arrangement.spacedBy(GridSizeMetrics.GAP_DP.dp),
                ) {
                dateGroups.forEach { group ->
                    item(
                        key = "header_${group.date}",
                        span = { GridItemSpan(maxLineSpan) },
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = PhotoSyncSpacing.lg, bottom = PhotoSyncSpacing.xs),
                            horizontalArrangement = Arrangement.spacedBy(PhotoSyncSpacing.md),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = group.label,
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onBackground,
                            )
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .height(1.dp)
                                    .background(MaterialTheme.colorScheme.outline.copy(alpha = 0.55f)),
                            )
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(MaterialTheme.colorScheme.surface)
                                    .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(10.dp))
                                    .padding(horizontal = PhotoSyncSpacing.sm, vertical = 2.dp),
                            ) {
                                Text(
                                    text = if (group.items.size == 1) "1 item" else "${group.items.size} items",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }

                    items(items = group.items, key = { it.record.id }) { item ->
                        PhotoGridThumbnailTile(
                            item = item,
                            selected = item.record.id in selectionState.selectedIds,
                            thumbnailLoader = thumbnailLoader,
                            onClick = { ctrl, shift ->
                                focusRequester.requestFocus()
                                onSelectionChange(
                                    PhotoGridSelection.applyClick(
                                        state = selectionState,
                                        orderedIds = orderedIds,
                                        clickedId = item.record.id,
                                        ctrlPressed = ctrl,
                                        shiftPressed = shift,
                                    ),
                                )
                            },
                            onDoubleClick = {
                                focusRequester.requestFocus()
                                onOpenItem(item)
                            },
                            onEdit = if (onEditItem != null && !item.isVideo) {
                                { onEditItem(item) }
                            } else {
                                null
                            },
                            onShowInFolder = { onShowInFolder(item) },
                            onShowInfo = { onShowInfo(item) },
                            onToggleFavorite = onToggleFavorite?.let { callback -> { callback(item) } },
                            customAlbums = customAlbums,
                            onAddToAlbum = onAddSelectionToAlbum?.let { callback ->
                                { albumId -> callback(albumId, setOf(item.record.id)) }
                            },
                            onRemoveFromAlbum = onRemoveSelectionFromAlbum?.let { callback ->
                                { callback(setOf(item.record.id)) }
                            },
                            onCopy = onCopySelection?.let { callback ->
                                { callback(listOf(item)) }
                            },
                            onExport = onExportSelection?.let { callback ->
                                { callback(listOf(item)) }
                            },
                            onTogglePrivate = onSetSelectionPrivate?.let { callback ->
                                { callback(setOf(item.record.id)) }
                            },
                            privateActionLabel = privateActionLabel,
                            onMoveToTrash = onMoveSelectionToTrash?.let { callback ->
                                { callback(setOf(item.record.id)) }
                            },
                        )
                    }
                }
            }

            if (timelineBuckets.size > 1) {
                TimelineScrubberRail(
                    buckets = timelineBuckets,
                    activeBucket = activeTimelineBucket,
                    onJumpToBucket = { bucket ->
                        coroutineScope.launch {
                            gridState.scrollToItem(bucket.gridHeaderIndex)
                        }
                    },
                )
            }
        }
        }
    }
}

@Composable
private fun TimelineScrubberRail(
    buckets: List<TimelineBucket>,
    activeBucket: TimelineBucket?,
    onJumpToBucket: (TimelineBucket) -> Unit,
) {
    var railHeightPx by remember { mutableStateOf(0) }
    val jumpAtY: (Float) -> Unit = { y ->
        if (railHeightPx > 0 && buckets.isNotEmpty()) {
            val fraction = (y / railHeightPx.toFloat()).coerceIn(0f, 0.9999f)
            val index = (fraction * buckets.size).toInt().coerceIn(0, buckets.lastIndex)
            onJumpToBucket(buckets[index])
        }
    }

    Column(
        modifier = Modifier
            .width(68.dp)
            .fillMaxHeight()
            .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.72f))
            .onSizeChanged { size -> railHeightPx = size.height }
            .pointerInput(buckets) {
                detectTapGestures { offset -> jumpAtY(offset.y) }
            }
            .pointerInput(buckets) {
                detectVerticalDragGestures { change, _ ->
                    change.consume()
                    jumpAtY(change.position.y)
                }
            }
            .padding(vertical = PhotoSyncSpacing.md, horizontal = PhotoSyncSpacing.xs),
        verticalArrangement = Arrangement.SpaceEvenly,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        val step = (buckets.size / 14).coerceAtLeast(1)
        val displayed = buckets.filterIndexed { index, _ -> index % step == 0 || index == buckets.lastIndex }
        displayed.forEach { bucket ->
            val isActive = activeBucket?.yearMonth == bucket.yearMonth
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(6.dp))
                    .background(
                        if (isActive) MaterialTheme.colorScheme.primary.copy(alpha = 0.18f) else Color.Transparent,
                    )
                    .clickable { onJumpToBucket(bucket) }
                    .padding(vertical = 3.dp, horizontal = 4.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = bucket.shortLabel,
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = if (isActive) FontWeight.Bold else FontWeight.Normal,
                    color = if (isActive) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SelectionActionBar(
    selectedCount: Int,
    allFavorited: Boolean = false,
    onToggleSelectionFavorite: (() -> Unit)? = null,
    customAlbums: List<CustomAlbumRecord> = emptyList(),
    onAddToAlbum: ((String) -> Unit)? = null,
    onCreateAlbum: ((String) -> Unit)? = null,
    onRemoveFromAlbum: (() -> Unit)? = null,
    onCopy: (() -> Unit)? = null,
    onExport: (() -> Unit)? = null,
    onTogglePrivate: (() -> Unit)? = null,
    privateActionLabel: String = "Hide in Private",
    onMoveToTrash: (() -> Unit)? = null,
    onClear: () -> Unit,
) {
    var albumMenuExpanded by remember { mutableStateOf(false) }
    var showCreateDialog by remember { mutableStateOf(false) }
    var newAlbumName by remember { mutableStateOf("") }

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = PhotoSyncSpacing.lg, vertical = PhotoSyncSpacing.xs),
        shape = RoundedCornerShape(PhotoSyncRadiusTokens.CARD.dp),
        color = MaterialTheme.colorScheme.surfaceVariant,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = PhotoSyncSpacing.md, vertical = PhotoSyncSpacing.xs),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(10.dp))
                    .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.16f))
                    .padding(horizontal = PhotoSyncSpacing.md, vertical = 4.dp),
            ) {
                Text(
                    text = "$selectedCount selected",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.SemiBold,
                )
            }
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(PhotoSyncSpacing.xs),
                verticalArrangement = Arrangement.spacedBy(PhotoSyncSpacing.xs),
            ) {
                if (onToggleSelectionFavorite != null) {
                    TextButton(onClick = onToggleSelectionFavorite) {
                        Text(if (allFavorited) "Remove favorites" else "Favorite selected")
                    }
                }
                if (onAddToAlbum != null || onCreateAlbum != null) {
                    Box {
                        TextButton(onClick = { albumMenuExpanded = true }) {
                            Text("Add to album")
                        }
                        DropdownMenu(
                            expanded = albumMenuExpanded,
                            onDismissRequest = { albumMenuExpanded = false },
                        ) {
                            customAlbums.forEach { album ->
                                DropdownMenuItem(
                                    text = { Text(album.name) },
                                    onClick = {
                                        albumMenuExpanded = false
                                        onAddToAlbum?.invoke(album.id)
                                    },
                                )
                            }
                            if (onCreateAlbum != null) {
                                DropdownMenuItem(
                                    text = { Text("+ New album...") },
                                    onClick = {
                                        albumMenuExpanded = false
                                        newAlbumName = ""
                                        showCreateDialog = true
                                    },
                                )
                            }
                        }
                    }
                }
                if (onRemoveFromAlbum != null) {
                    TextButton(onClick = onRemoveFromAlbum) {
                        Text("Remove from album")
                    }
                }
                if (onCopy != null) {
                    TextButton(onClick = onCopy) {
                        Text("Copy")
                    }
                }
                if (onExport != null) {
                    TextButton(onClick = onExport) {
                        Text("Export...")
                    }
                }
                if (onTogglePrivate != null) {
                    TextButton(onClick = onTogglePrivate) {
                        Text(privateActionLabel)
                    }
                }
                if (onMoveToTrash != null) {
                    TextButton(onClick = onMoveToTrash) {
                        Text("Move to Trash", color = MaterialTheme.colorScheme.error)
                    }
                }
                TextButton(onClick = onClear) {
                    Text("Clear selection")
                }
            }
        }
    }

    if (showCreateDialog && onCreateAlbum != null) {
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { showCreateDialog = false },
            title = { Text("New custom album") },
            text = {
                androidx.compose.material3.OutlinedTextField(
                    value = newAlbumName,
                    onValueChange = { newAlbumName = it },
                    label = { Text("Album name") },
                    singleLine = true,
                )
            },
            confirmButton = {
                androidx.compose.material3.Button(
                    enabled = newAlbumName.trim().isNotEmpty(),
                    onClick = {
                        onCreateAlbum(newAlbumName.trim())
                        showCreateDialog = false
                    },
                ) {
                    Text("Create & add")
                }
            },
            dismissButton = {
                androidx.compose.material3.OutlinedButton(onClick = { showCreateDialog = false }) {
                    Text("Cancel")
                }
            },
        )
    }
}

@OptIn(ExperimentalFoundationApi::class, ExperimentalComposeUiApi::class)
@Composable
fun PhotoGridThumbnailTile(
    item: LibraryMediaItem,
    selected: Boolean,
    thumbnailLoader: ThumbnailBitmapLoader,
    onClick: (ctrlPressed: Boolean, shiftPressed: Boolean) -> Unit,
    onDoubleClick: () -> Unit,
    onEdit: (() -> Unit)? = null,
    onShowInFolder: () -> Unit,
    onShowInfo: () -> Unit,
    onToggleFavorite: (() -> Unit)? = null,
    customAlbums: List<CustomAlbumRecord> = emptyList(),
    onAddToAlbum: ((String) -> Unit)? = null,
    onRemoveFromAlbum: (() -> Unit)? = null,
    onCopy: (() -> Unit)? = null,
    onExport: (() -> Unit)? = null,
    onTogglePrivate: (() -> Unit)? = null,
    privateActionLabel: String = "Hide in Private",
    onMoveToTrash: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val bitmap by produceState<ImageBitmap?>(
        initialValue = null,
        key1 = item.record.id,
        key2 = item.record.storedFilePath,
    ) {
        value = thumbnailLoader.loadThumbnail(
            mediaId = item.record.id,
            storedFilePath = item.record.storedFilePath,
            mimeType = item.record.mimeType,
        )
    }

    var hovered by remember { mutableStateOf(false) }
    var ctrlDown by remember { mutableStateOf(false) }
    var shiftDown by remember { mutableStateOf(false) }
    var menuExpanded by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(6.dp)
    val imageScale by animateFloatAsState(
        targetValue = if (hovered && !selected) 1.035f else 1f,
        label = "thumbHoverScale",
    )

    Box(
        modifier = modifier
            .aspectRatio(1f)
            .clip(shape)
            .background(MaterialTheme.colorScheme.surface)
            .border(
                width = if (selected) 2.dp else 1.dp,
                color = when {
                    selected -> MaterialTheme.colorScheme.primary
                    hovered -> MaterialTheme.colorScheme.primary.copy(alpha = 0.6f)
                    else -> MaterialTheme.colorScheme.outline.copy(alpha = 0.45f)
                },
                shape = shape,
            )
            .onPointerEvent(PointerEventType.Enter) { hovered = true }
            .onPointerEvent(PointerEventType.Exit) { hovered = false }
            .onPointerEvent(PointerEventType.Press) { event ->
                ctrlDown = event.keyboardModifiers.isCtrlPressed
                shiftDown = event.keyboardModifiers.isShiftPressed
                if (event.buttons.isSecondaryPressed) {
                    menuExpanded = true
                }
            }
            .combinedClickable(
                onClick = { onClick(ctrlDown, shiftDown) },
                onDoubleClick = onDoubleClick,
            ),
    ) {
        val loaded = bitmap
        if (loaded != null) {
            Image(
                bitmap = loaded,
                contentDescription = item.record.fileName,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer(
                        scaleX = imageScale,
                        scaleY = imageScale,
                    ),
            )
        } else {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(PhotoSyncSpacing.sm),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Icon(
                    imageVector = PhotoSyncIcons.Photos,
                    contentDescription = item.record.fileName,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(28.dp),
                )
                Text(
                    text = item.record.fileName,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }

        if (selected) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.16f)),
            )
        }

        if (hovered && !item.isVideo) {
            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(Color.Transparent, Color(0xCC0C1118)),
                        ),
                    )
                    .padding(horizontal = 6.dp, vertical = 5.dp),
            ) {
                Text(
                    text = item.record.fileName,
                    style = MaterialTheme.typography.labelSmall,
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }

        if (item.isVideo) {
            Box(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(6.dp)
                    .clip(RoundedCornerShape(4.dp))
                    .background(Color.Black.copy(alpha = 0.72f))
                    .padding(horizontal = 6.dp, vertical = 2.dp),
            ) {
                Text(
                    text = "VIDEO",
                    style = MaterialTheme.typography.labelSmall,
                    color = Color.White,
                )
            }
        }

        if (item.isFavorite || (hovered && onToggleFavorite != null)) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(6.dp)
                    .clip(CircleShape)
                    .background(Color.Black.copy(alpha = if (item.isFavorite) 0.68f else 0.48f))
                    .then(
                        if (onToggleFavorite != null) {
                            Modifier.clickable { onToggleFavorite() }
                        } else {
                            Modifier
                        },
                    )
                    .padding(5.dp),
            ) {
                Icon(
                    imageVector = if (item.isFavorite) PhotoSyncIcons.HeartFilled else PhotoSyncIcons.HeartOutline,
                    contentDescription = if (item.isFavorite) "Favorite" else "Mark favorite",
                    tint = if (item.isFavorite) Color(0xFFFF6B81) else Color.White,
                    modifier = Modifier.size(13.dp),
                )
            }
        }

        if (selected || hovered) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(6.dp)
                    .size(20.dp)
                    .clip(CircleShape)
                    .background(
                        if (selected) MaterialTheme.colorScheme.primary else Color.Black.copy(alpha = 0.45f),
                    )
                    .border(
                        width = 1.5.dp,
                        color = Color.White.copy(alpha = if (selected) 1f else 0.75f),
                        shape = CircleShape,
                    ),
                contentAlignment = Alignment.Center,
            ) {
                if (selected) {
                    Text(
                        text = "✓",
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White,
                    )
                }
            }
        }

        DropdownMenu(
            expanded = menuExpanded,
            onDismissRequest = { menuExpanded = false },
        ) {
            DropdownMenuItem(
                text = { Text("Open") },
                onClick = {
                    menuExpanded = false
                    onDoubleClick()
                },
            )
            if (onEdit != null) {
                DropdownMenuItem(
                    text = { Text("Edit") },
                    onClick = {
                        menuExpanded = false
                        onEdit()
                    },
                )
            }
            if (onToggleFavorite != null) {
                DropdownMenuItem(
                    text = { Text(if (item.isFavorite) "Remove favorite" else "Favorite") },
                    onClick = {
                        menuExpanded = false
                        onToggleFavorite()
                    },
                )
            }
            if (onAddToAlbum != null && customAlbums.isNotEmpty()) {
                customAlbums.forEach { album ->
                    DropdownMenuItem(
                        text = { Text("Add to \"${album.name}\"") },
                        onClick = {
                            menuExpanded = false
                            onAddToAlbum(album.id)
                        },
                    )
                }
            }
            if (onRemoveFromAlbum != null) {
                DropdownMenuItem(
                    text = { Text("Remove from album") },
                    onClick = {
                        menuExpanded = false
                        onRemoveFromAlbum()
                    },
                )
            }
            if (onCopy != null) {
                DropdownMenuItem(
                    text = { Text("Copy") },
                    onClick = {
                        menuExpanded = false
                        onCopy()
                    },
                )
            }
            if (onExport != null) {
                DropdownMenuItem(
                    text = { Text("Export...") },
                    onClick = {
                        menuExpanded = false
                        onExport()
                    },
                )
            }
            if (onTogglePrivate != null) {
                DropdownMenuItem(
                    text = { Text(privateActionLabel) },
                    onClick = {
                        menuExpanded = false
                        onTogglePrivate()
                    },
                )
            }
            if (onMoveToTrash != null) {
                DropdownMenuItem(
                    text = { Text("Move to Trash") },
                    onClick = {
                        menuExpanded = false
                        onMoveToTrash()
                    },
                )
            }
            DropdownMenuItem(
                text = { Text("Show in folder") },
                onClick = {
                    menuExpanded = false
                    onShowInFolder()
                },
            )
            DropdownMenuItem(
                text = { Text("Info") },
                onClick = {
                    menuExpanded = false
                    onShowInfo()
                },
            )
        }
    }
}
