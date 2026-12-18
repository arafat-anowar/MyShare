package com.photosync.android.ui.home

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CloudUpload
import androidx.compose.material.icons.outlined.CreateNewFolder
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.CreateNewFolder
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.QrCodeScanner
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.photosync.android.data.CustomAlbumSummary
import com.photosync.android.data.SyncMediaEntity
import com.photosync.android.media.MediaShareHelper
import com.photosync.android.permissions.MediaAccessLevel
import com.photosync.android.ui.albums.AddToAlbumPickerDialog
import com.photosync.android.ui.components.PcConnectionStatus
import com.photosync.android.ui.components.PcStatusChip
import com.photosync.android.ui.theme.LocalGalleryChromeColors
import com.photosync.android.ui.theme.LocalSyncStatusColors
import com.photosync.android.ui.theme.PhotoSyncTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalDate

/**
 * Pictures timeline modeled after the One UI 4-column edge-to-edge photo grid.
 */
@Composable
fun HomeScreen(
    state: HomeUiState,
    onStatusClick: () -> Unit,
    onScanQrClick: () -> Unit,
    onRetryClick: () -> Unit,
    onRequestMediaPermissionClick: () -> Unit,
    onOpenSettingsClick: () -> Unit,
    onPhotoClick: (SyncMediaEntity) -> Unit = {},
    onSyncSelectedClick: (Set<Long>) -> Unit = {},
    onHideSelectedClick: (Set<Long>) -> Unit = {},
    onMoveToTrashClick: (Set<Long>) -> Unit = {},
    customAlbums: List<CustomAlbumSummary> = emptyList(),
    onAddToCustomAlbum: (Long, Set<Long>) -> Unit = { _, _ -> },
    onCreateCustomAlbumWithItems: (String, Set<Long>) -> Unit = { _, _ -> },
    onOpenSearchClick: (() -> Unit)? = null,
    openSearchSignal: Int = 0,
    onSelectionModeChange: (Boolean) -> Unit = {},
    modifier: Modifier = Modifier,
) {
    var columnCount by rememberSaveable { mutableIntStateOf(PhotoGridConfig.DEFAULT_COLUMNS) }
    var selectedIds by rememberSaveable { mutableStateOf(emptySet<Long>()) }
    var isSelectionRequested by rememberSaveable { mutableStateOf(false) }
    var isSearchVisible by rememberSaveable { mutableStateOf(false) }
    var searchQuery by rememberSaveable { mutableStateOf("") }
    var showAlbumPicker by remember { mutableStateOf(false) }
    var showTrashConfirm by remember { mutableStateOf(false) }
    val context = LocalContext.current
    val isSelectionMode = selectedIds.isNotEmpty() || isSelectionRequested

    LaunchedEffect(isSelectionMode) {
        onSelectionModeChange(isSelectionMode)
    }
    DisposableEffect(Unit) {
        onDispose { onSelectionModeChange(false) }
    }

    LaunchedEffect(openSearchSignal) {
        if (openSearchSignal > 0) {
            isSearchVisible = true
        }
    }

    val filteredItems = remember(state.mediaItems, searchQuery) {
        val q = searchQuery.trim()
        if (q.isEmpty()) {
            state.mediaItems
        } else {
            state.mediaItems.filter {
                it.displayName.contains(q, ignoreCase = true) ||
                    it.albumName.contains(q, ignoreCase = true)
            }
        }
    }

    val bottomClearance = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding() + 96.dp

    val allFilteredSelected = filteredItems.isNotEmpty() && selectedIds.size >= filteredItems.size &&
        filteredItems.all { it.mediaStoreId in selectedIds }

    BackHandler(enabled = isSelectionMode || isSearchVisible) {
        when {
            isSelectionMode -> {
                selectedIds = emptySet()
                isSelectionRequested = false
            }
            isSearchVisible -> {
                searchQuery = ""
                isSearchVisible = false
            }
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding(),
        ) {
            when {
                isSelectionMode -> SelectionTopBar(
                    selectedCount = selectedIds.size,
                    allSelected = allFilteredSelected,
                    onClearSelection = {
                        selectedIds = emptySet()
                        isSelectionRequested = false
                    },
                    onToggleSelectAll = {
                        selectedIds = if (allFilteredSelected) {
                            emptySet()
                        } else {
                            filteredItems.mapTo(HashSet(filteredItems.size)) { it.mediaStoreId }
                        }
                        isSelectionRequested = selectedIds.isNotEmpty()
                    },
                )
                isSearchVisible -> SearchTopBar(
                query = searchQuery,
                onQueryChange = { searchQuery = it },
                onClose = {
                    searchQuery = ""
                    isSearchVisible = false
                },
            )
            else -> PicturesTopBar(
                pcStatus = state.pcStatus,
                onCloudClick = onStatusClick,
                onSearchClick = {
                    if (onOpenSearchClick != null) {
                        onOpenSearchClick()
                    } else {
                        isSearchVisible = true
                    }
                },
            )
        }

        if (state.mediaAccessLevel == MediaAccessLevel.PartialSelected) {
            NoticeBanner(
                icon = Icons.Rounded.WarningAmber,
                tint = LocalSyncStatusColors.current.pending,
                message = "Only selected photos are accessible. Allow full access to back up all.",
                actionLabel = "Allow all",
                onAction = onOpenSettingsClick,
            )
        }

        if (filteredItems.isEmpty()) {
            if (state.isLoading) {
                Box(modifier = Modifier.fillMaxSize())
            } else {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 24.dp)
                        .padding(bottom = bottomClearance),
                    contentAlignment = Alignment.Center,
                ) {
                    when {
                        searchQuery.isNotBlank() -> HomeStateCard(
                            icon = Icons.Rounded.Search,
                            message = "No photos or albums match \"$searchQuery\".",
                            actionLabel = "Clear search",
                            onAction = { searchQuery = "" },
                        )
                        state.bodyState == HomeBodyState.NoPermission -> HomeStateCard(
                            icon = Icons.Rounded.Lock,
                            message = "Allow photo access to view and back up your gallery.",
                            actionLabel = "Grant permission",
                            onAction = onRequestMediaPermissionClick,
                        )
                        state.bodyState == HomeBodyState.NotPaired -> HomeStateCard(
                            icon = Icons.Rounded.QrCodeScanner,
                            message = "Pair your PC to start backing up photos.",
                            actionLabel = "Scan QR",
                            onAction = onScanQrClick,
                        )
                        state.bodyState == HomeBodyState.PcOffline -> HomeStateCard(
                            icon = Icons.Rounded.CloudOff,
                            message = "Can't find your PC. Check that both are on the same Wi-Fi.",
                            actionLabel = "Retry",
                            onAction = onRetryClick,
                        )
                        else -> HomeStateCard(
                            icon = Icons.Rounded.PhotoLibrary,
                            message = "Photos you take will appear here.",
                            actionLabel = null,
                            onAction = null,
                        )
                    }
                }
            }
        } else {
            val today = remember { LocalDate.now() }
            val timelineState by produceState(
                initialValue = remember(filteredItems.size.coerceAtMost(80)) {
                    val groups = DateGrouping.groupByDate(filteredItems.take(80))
                    Triple(groups, TimelineIndex.buildMonthAnchors(groups), groups.sumOf { 1 + it.items.size })
                },
                key1 = filteredItems,
            ) {
                value = if (filteredItems.size <= 120) {
                    val groups = DateGrouping.groupByDate(filteredItems)
                    Triple(groups, TimelineIndex.buildMonthAnchors(groups), groups.sumOf { 1 + it.items.size })
                } else {
                    withContext(Dispatchers.Default) {
                        val groups = DateGrouping.groupByDate(filteredItems)
                        val anchors = TimelineIndex.buildMonthAnchors(groups)
                        val count = groups.sumOf { 1 + it.items.size }
                        Triple(groups, anchors, count)
                    }
                }
            }
            val dateGroups = timelineState.first
            val monthAnchors = timelineState.second
            val totalGridItems = timelineState.third
            val orderedMediaKeys = remember(dateGroups) {
                dateGroups.flatMap { group -> group.items.map { it.mediaStoreId } }
            }
            val gridState = rememberLazyGridState()
            val coroutineScope = rememberCoroutineScope()

            Box(modifier = Modifier.fillMaxSize()) {
                LazyVerticalGrid(
                    state = gridState,
                    columns = GridCells.Fixed(columnCount),
                    contentPadding = PaddingValues(
                        start = 0.dp,
                        end = 0.dp,
                        top = 2.dp,
                        bottom = bottomClearance,
                    ),
                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                    modifier = Modifier
                        .fillMaxSize()
                        .pinchToResizeColumns(
                            currentColumns = columnCount,
                            onColumnsChange = { columnCount = it },
                        )
                        .lazyGridDragToSelect(
                            gridState = gridState,
                            orderedSelectableKeys = orderedMediaKeys,
                            selectedKeys = selectedIds,
                            isSelectionMode = isSelectionMode,
                            enableHorizontalQuickSwipe = true,
                            onSelectedKeysChange = { updated ->
                                selectedIds = updated
                                if (updated.isEmpty()) {
                                    isSelectionRequested = false
                                }
                            },
                        ),
                ) {
                    dateGroups.forEach { group ->
                        stickyHeader(
                            key = "date_${group.date}",
                            contentType = "date_header",
                        ) {
                            val headerSubtitle = remember(group) {
                                val primaryAlbum = group.items.firstOrNull()?.albumName
                                when {
                                    primaryAlbum != null && group.syncedCount > 0 -> "$primaryAlbum • ${group.syncedCount}/${group.totalCount} synced"
                                    primaryAlbum != null -> primaryAlbum
                                    else -> "${group.totalCount} items"
                                }
                            }
                            DateSectionHeader(
                                title = DateGrouping.formatDisplayTitle(group.date, today),
                                subtitle = headerSubtitle,
                            )
                        }
                        items(
                            items = group.items,
                            key = { it.mediaStoreId },
                            contentType = { if (it.isVideo) "video_cell" else "photo_cell" },
                        ) { item ->
                            PhotoGridItemCell(
                                item = item,
                                isSelectionMode = isSelectionMode,
                                context = context,
                                isSelectedProvider = { item.mediaStoreId in selectedIds },
                                onClick = {
                                    if (isSelectionMode) {
                                        selectedIds = if (item.mediaStoreId in selectedIds) {
                                            selectedIds - item.mediaStoreId
                                        } else {
                                            selectedIds + item.mediaStoreId
                                        }
                                        if (selectedIds.isEmpty()) {
                                            isSelectionRequested = false
                                        }
                                    } else {
                                        onPhotoClick(item)
                                    }
                                },
                                onLongClick = {},
                            )
                        }
                    }
                }

                if (!isSelectionMode) {
                    TimelineFastScrubber(
                        anchors = monthAnchors,
                        firstVisibleItemIndexProvider = { gridState.firstVisibleItemIndex },
                        totalGridItems = totalGridItems,
                        onJumpToIndex = { targetIndex ->
                            coroutineScope.launch {
                                gridState.scrollToItem(targetIndex)
                            }
                        },
                        modifier = Modifier.align(Alignment.CenterEnd),
                    )
                }
            }
        }
        }

        AnimatedVisibility(
            visible = isSelectionMode,
            enter = fadeIn(tween(180, easing = FastOutSlowInEasing)) +
                slideInVertically(tween(200, easing = FastOutSlowInEasing)) { it / 2 },
            exit = fadeOut(tween(140, easing = FastOutSlowInEasing)) +
                slideOutVertically(tween(160, easing = FastOutSlowInEasing)) { it / 2 },
            modifier = Modifier.align(Alignment.BottomCenter),
        ) {
            SelectionActionDock(
                hasSelection = selectedIds.isNotEmpty(),
                onShareSelected = {
                    val chosen = state.mediaItems.filter { it.mediaStoreId in selectedIds }
                    if (chosen.isNotEmpty()) {
                        MediaShareHelper.shareMediaItems(context, chosen)
                    }
                    selectedIds = emptySet()
                    isSelectionRequested = false
                },
                onAddToAlbum = {
                    if (selectedIds.isNotEmpty()) {
                        showAlbumPicker = true
                    }
                },
                onSyncSelected = {
                    if (selectedIds.isNotEmpty()) {
                        onSyncSelectedClick(selectedIds)
                    }
                    selectedIds = emptySet()
                    isSelectionRequested = false
                },
                onHideSelected = {
                    if (selectedIds.isNotEmpty()) {
                        onHideSelectedClick(selectedIds)
                    }
                    selectedIds = emptySet()
                    isSelectionRequested = false
                },
                onTrashSelected = {
                    if (selectedIds.isNotEmpty()) {
                        showTrashConfirm = true
                    }
                },
            )
        }
    }

    if (showAlbumPicker && selectedIds.isNotEmpty()) {
        val targetIds = selectedIds
        AddToAlbumPickerDialog(
            customAlbums = customAlbums,
            onDismiss = { showAlbumPicker = false },
            onSelectExisting = { albumId ->
                showAlbumPicker = false
                onAddToCustomAlbum(albumId, targetIds)
                selectedIds = emptySet()
                isSelectionRequested = false
            },
            onCreateNewAlbum = { name ->
                showAlbumPicker = false
                onCreateCustomAlbumWithItems(name, targetIds)
                selectedIds = emptySet()
                isSelectionRequested = false
            },
        )
    }

    if (showTrashConfirm && selectedIds.isNotEmpty()) {
        val targetIds = selectedIds
        AlertDialog(
            onDismissRequest = { showTrashConfirm = false },
            title = { Text("Move ${targetIds.size} item(s) to Trash?") },
            text = { Text("Items remain in Trash for 30 days. Your PC backup stays safe.") },
            confirmButton = {
                TextButton(
                    onClick = {
                        showTrashConfirm = false
                        onMoveToTrashClick(targetIds)
                        selectedIds = emptySet()
                        isSelectionRequested = false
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

@Composable
private fun PicturesTopBar(
    pcStatus: PcConnectionStatus,
    onCloudClick: () -> Unit,
    onSearchClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp, Alignment.End),
    ) {
        PcStatusChip(
            status = pcStatus,
            onClick = onCloudClick,
        )
        IconButton(
            onClick = onSearchClick,
            modifier = Modifier.size(34.dp),
        ) {
            Icon(
                imageVector = Icons.Rounded.Search,
                contentDescription = "Search photos",
                tint = MaterialTheme.colorScheme.onBackground,
                modifier = Modifier.size(21.dp),
            )
        }
    }
}

@Composable
private fun SearchTopBar(
    query: String,
    onQueryChange: (String) -> Unit,
    onClose: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        OutlinedTextField(
            value = query,
            onValueChange = onQueryChange,
            placeholder = { Text("Search photos or albums") },
            singleLine = true,
            shape = RoundedCornerShape(24.dp),
            leadingIcon = {
                Icon(
                    imageVector = Icons.Rounded.Search,
                    contentDescription = null,
                )
            },
            trailingIcon = {
                IconButton(onClick = onClose) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "Close search",
                    )
                }
            },
            colors = OutlinedTextFieldDefaults.colors(
                focusedContainerColor = MaterialTheme.colorScheme.surface,
                unfocusedContainerColor = MaterialTheme.colorScheme.surface,
                focusedBorderColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.5f),
                unfocusedBorderColor = MaterialTheme.colorScheme.surface,
            ),
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

@Composable
private fun DateSectionHeader(
    title: String,
    subtitle: String,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.background)
            .padding(horizontal = 14.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text(
            text = title,
            fontSize = 17.sp,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onBackground,
        )
        Text(
            text = subtitle,
            fontSize = 13.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun SelectionTopBar(
    selectedCount: Int,
    allSelected: Boolean,
    onClearSelection: () -> Unit,
    onToggleSelectAll: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Surface(
                onClick = onClearSelection,
                shape = CircleShape,
                color = MaterialTheme.colorScheme.surface,
                modifier = Modifier.size(38.dp),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "Clear selection",
                        tint = MaterialTheme.colorScheme.onBackground,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
            Text(
                text = if (selectedCount == 0) "Select items" else "$selectedCount selected",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onBackground,
            )
        }

        Surface(
            onClick = onToggleSelectAll,
            shape = RoundedCornerShape(999.dp),
            color = if (allSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surface,
        ) {
            Text(
                text = if (allSelected) "Deselect all" else "Select all",
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
                color = if (allSelected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
            )
        }
    }
}

@Composable
private fun SelectionActionDock(
    hasSelection: Boolean,
    onShareSelected: () -> Unit,
    onAddToAlbum: () -> Unit,
    onSyncSelected: () -> Unit,
    onHideSelected: () -> Unit,
    onTrashSelected: () -> Unit,
) {
    val chrome = LocalGalleryChromeColors.current
    Surface(
        shape = RoundedCornerShape(32.dp),
        color = chrome.pillBackground,
        border = BorderStroke(1.dp, chrome.pillBorder),
        shadowElevation = 12.dp,
        modifier = Modifier
            .navigationBarsPadding()
            .padding(horizontal = 12.dp, vertical = 14.dp)
            .widthIn(max = 440.dp)
            .fillMaxWidth()
            .height(68.dp),
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 8.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            SelectionDockButton(
                icon = Icons.Outlined.Share,
                label = "Share",
                enabled = hasSelection,
                tint = MaterialTheme.colorScheme.onBackground,
                onClick = onShareSelected,
                modifier = Modifier.weight(1f),
            )
            SelectionDockButton(
                icon = Icons.Outlined.CreateNewFolder,
                label = "Album",
                enabled = hasSelection,
                tint = MaterialTheme.colorScheme.onBackground,
                onClick = onAddToAlbum,
                modifier = Modifier.weight(1f),
            )
            SelectionDockButton(
                icon = Icons.Outlined.CloudUpload,
                label = "Sync",
                enabled = hasSelection,
                tint = MaterialTheme.colorScheme.primary,
                onClick = onSyncSelected,
                modifier = Modifier.weight(1f),
            )
            SelectionDockButton(
                icon = Icons.Outlined.Lock,
                label = "Private",
                enabled = hasSelection,
                tint = MaterialTheme.colorScheme.onBackground,
                onClick = onHideSelected,
                modifier = Modifier.weight(1f),
            )
            SelectionDockButton(
                icon = Icons.Outlined.Delete,
                label = "Trash",
                enabled = hasSelection,
                tint = MaterialTheme.colorScheme.error,
                onClick = onTrashSelected,
                modifier = Modifier.weight(1f),
            )
        }
    }
}

@Composable
private fun SelectionDockButton(
    icon: ImageVector,
    label: String,
    enabled: Boolean,
    tint: androidx.compose.ui.graphics.Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val activeTint = if (enabled) tint else tint.copy(alpha = 0.35f)
    Column(
        modifier = modifier
            .fillMaxHeight()
            .clickable(enabled = enabled, onClick = onClick),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = activeTint,
            modifier = Modifier.size(22.dp),
        )
        Text(
            text = label,
            fontSize = 11.sp,
            fontWeight = FontWeight.Medium,
            color = activeTint,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun NoticeBanner(
    icon: ImageVector,
    tint: androidx.compose.ui.graphics.Color,
    message: String,
    actionLabel: String,
    onAction: () -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surface,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp, vertical = 4.dp),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = tint,
                modifier = Modifier.size(18.dp),
            )
            Text(
                text = message,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.weight(1f),
            )
            TextButton(
                onClick = onAction,
                modifier = Modifier.defaultMinSize(minHeight = 40.dp),
            ) {
                Text(actionLabel)
            }
        }
    }
}

@Composable
private fun HomeStateCard(
    icon: ImageVector,
    message: String,
    actionLabel: String?,
    onAction: (() -> Unit)?,
) {
    Card(
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surface,
        ),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(36.dp),
            )
            Text(
                text = message,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center,
            )
            if (actionLabel != null && onAction != null) {
                Spacer(modifier = Modifier.height(4.dp))
                Button(
                    onClick = onAction,
                    shape = RoundedCornerShape(24.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary,
                    ),
                    modifier = Modifier.defaultMinSize(minHeight = 48.dp),
                ) {
                    Text(
                        text = actionLabel,
                        style = MaterialTheme.typography.titleMedium,
                    )
                }
            }
        }
    }
}

@Preview(name = "Pictures Light")
@Composable
private fun HomeScreenLightPreview() {
    PhotoSyncTheme(darkTheme = false) {
        HomeScreen(
            state = HomeUiState(
                pcStatus = PcConnectionStatus.NotPaired,
                bodyState = HomeBodyState.NotPaired,
            ),
            onStatusClick = {},
            onScanQrClick = {},
            onRetryClick = {},
            onRequestMediaPermissionClick = {},
            onOpenSettingsClick = {},
        )
    }
}
