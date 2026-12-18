package com.photosync.android.ui.albums

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.material.icons.outlined.PhotoCamera
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CollectionsBookmark
import androidx.compose.material.icons.rounded.CreateNewFolder
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.FolderCopy
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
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
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.photosync.android.data.AlbumGroupSummary
import com.photosync.android.data.AlbumSelectionEntity
import com.photosync.android.data.CustomAlbumRepository
import com.photosync.android.data.CustomAlbumSummary
import com.photosync.android.data.SyncMediaEntity
import com.photosync.android.data.SyncStatus
import com.photosync.android.ui.components.ThumbnailRequests
import com.photosync.android.ui.components.rememberThumbnailRequest
import com.photosync.android.ui.home.lazyGridDragToSelect
import com.photosync.android.ui.theme.LocalGalleryChromeColors
import com.photosync.android.ui.theme.PhotoSyncTheme
import kotlin.math.roundToInt

data class AlbumSummaryItem(
    val albumName: String,
    val coverUri: String?,
    val totalCount: Int,
    val syncedCount: Int,
    val backupEnabled: Boolean,
)

fun buildAlbumSummaries(
    media: List<SyncMediaEntity>,
    selections: List<AlbumSelectionEntity>,
): List<AlbumSummaryItem> {
    val selectionMap = selections.associateBy { it.albumName }
    val grouped = media.groupBy { it.albumName }
    val allNames = (grouped.keys + selectionMap.keys).distinct().sorted()
    return allNames.map { name ->
        val items = grouped[name].orEmpty()
        AlbumSummaryItem(
            albumName = name,
            coverUri = items.firstOrNull()?.contentUri,
            totalCount = items.size,
            syncedCount = items.count { it.syncStatus == SyncStatus.SYNCED },
            backupEnabled = selectionMap[name]?.enabled ?: true,
        )
    }
}

/**
 * Albums tab matching the One UI 3-column rounded album card grid.
 */
@Composable
fun AlbumsScreen(
    albums: List<AlbumSummaryItem>,
    customAlbums: List<CustomAlbumSummary> = emptyList(),
    albumGroups: List<AlbumGroupSummary> = emptyList(),
    favoritesCount: Int = 0,
    favoritesCoverUri: String? = null,
    onAlbumClick: (String) -> Unit = {},
    onCustomAlbumClick: (Long) -> Unit = {},
    onAlbumGroupClick: (Long) -> Unit = {},
    onFavoritesClick: () -> Unit = {},
    onCreateCustomAlbum: (String) -> Unit = {},
    onCreateAlbumGroup: (String, Set<String>) -> Unit = { _, _ -> },
    onAddAlbumsToGroup: (Long, Set<String>) -> Unit = { _, _ -> },
    onMoveGroupToParent: (Long, Long?) -> Unit = { _, _ -> },
    onToggleAlbumBackup: (albumName: String, enabled: Boolean) -> Unit,
    onPairPcClick: () -> Unit = {},
    onSyncNowClick: () -> Unit = {},
    onOpenSearchClick: (() -> Unit)? = null,
    onSelectionModeChange: (Boolean) -> Unit = {},
    modifier: Modifier = Modifier,
) {
    var isSearchVisible by rememberSaveable { mutableStateOf(false) }
    var searchQuery by rememberSaveable { mutableStateOf("") }
    var isBackupSelectMode by rememberSaveable { mutableStateOf(false) }
    var isAlbumSelectMode by rememberSaveable { mutableStateOf(false) }
    var selectedAlbumKeys by rememberSaveable { mutableStateOf(setOf<String>()) }
    var showMoreMenu by remember { mutableStateOf(false) }
    var showCreateChoiceSheet by remember { mutableStateOf(false) }
    var showCreateAlbumDialog by remember { mutableStateOf(false) }
    var showCreateGroupSheet by remember { mutableStateOf(false) }
    var showNameSelectedGroupDialog by remember { mutableStateOf(false) }
    var showPickExistingGroupSheet by remember { mutableStateOf(false) }

    val haptics = LocalHapticFeedback.current
    var rootOriginInRoot by remember { mutableStateOf(Offset.Zero) }
    val cardBounds = remember { mutableStateMapOf<String, Rect>() }
    var draggedOption by remember { mutableStateOf<GroupableAlbumOption?>(null) }
    var dragPointerInRoot by remember { mutableStateOf(Offset.Zero) }
    var hoveredTargetKey by remember { mutableStateOf<String?>(null) }
    var pendingDropPair by remember { mutableStateOf<Pair<GroupableAlbumOption, GroupableAlbumOption>?>(null) }

    LaunchedEffect(isAlbumSelectMode) {
        onSelectionModeChange(isAlbumSelectMode)
    }
    DisposableEffect(Unit) {
        onDispose { onSelectionModeChange(false) }
    }

    val allGroupableOptions = remember(customAlbums, albums) {
        val customOptions = customAlbums.map { custom ->
            GroupableAlbumOption(
                memberKey = CustomAlbumRepository.customMemberKey(custom.albumId),
                title = custom.name,
                count = custom.itemCount,
                coverUri = custom.coverUri,
                isCustom = true,
            )
        }
        val deviceOptions = albums.map { album ->
            GroupableAlbumOption(
                memberKey = CustomAlbumRepository.deviceMemberKey(album.albumName),
                title = album.albumName,
                count = album.totalCount,
                coverUri = album.coverUri,
                isCustom = false,
            )
        }
        customOptions + deviceOptions
    }
    val optionByMemberKey = remember(allGroupableOptions) {
        allGroupableOptions.associateBy { it.memberKey }
    }
    val groupedMemberKeys = remember(albumGroups) {
        albumGroups.flatMap { it.memberKeys }.toSet()
    }
    val topLevelGroups = remember(albumGroups) {
        albumGroups.filter { it.parentGroupId == null }
    }
    val groupsByParent = remember(albumGroups) {
        albumGroups.groupBy { it.parentGroupId }
    }
    val groupById = remember(albumGroups) {
        albumGroups.associateBy { it.groupId }
    }
    val filteredGroups = remember(albumGroups, topLevelGroups, searchQuery) {
        val q = searchQuery.trim()
        if (q.isEmpty()) topLevelGroups else albumGroups.filter { it.name.contains(q, ignoreCase = true) }
    }

    BackHandler(enabled = isAlbumSelectMode || isBackupSelectMode || isSearchVisible) {
        when {
            isAlbumSelectMode -> {
                isAlbumSelectMode = false
                selectedAlbumKeys = emptySet()
            }
            isBackupSelectMode -> isBackupSelectMode = false
            isSearchVisible -> {
                searchQuery = ""
                isSearchVisible = false
            }
        }
    }
    val filteredAlbums = remember(albums, searchQuery, isBackupSelectMode, groupedMemberKeys) {
        val q = searchQuery.trim()
        if (q.isEmpty()) {
            if (isBackupSelectMode) {
                albums
            } else {
                albums.filterNot { CustomAlbumRepository.deviceMemberKey(it.albumName) in groupedMemberKeys }
            }
        } else {
            albums.filter { it.albumName.contains(q, ignoreCase = true) }
        }
    }
    val filteredCustomAlbums = remember(customAlbums, searchQuery, isBackupSelectMode, groupedMemberKeys) {
        val q = searchQuery.trim()
        if (q.isEmpty()) {
            if (isBackupSelectMode) {
                customAlbums
            } else {
                customAlbums.filterNot { CustomAlbumRepository.customMemberKey(it.albumId) in groupedMemberKeys }
            }
        } else {
            customAlbums.filter { it.name.contains(q, ignoreCase = true) }
        }
    }
    val selectableVisibleKeys = remember(filteredCustomAlbums, filteredAlbums) {
        buildSet {
            filteredCustomAlbums.forEach { add(CustomAlbumRepository.customMemberKey(it.albumId)) }
            filteredAlbums.forEach { add(CustomAlbumRepository.deviceMemberKey(it.albumName)) }
        }
    }
    val bottomClearance = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding() + 96.dp
    val activeDropTargetKeys = remember(filteredGroups, filteredCustomAlbums, filteredAlbums, isBackupSelectMode, isAlbumSelectMode) {
        if (isBackupSelectMode || isAlbumSelectMode) {
            emptySet()
        } else {
            buildSet {
                filteredGroups.forEach { add("group:${it.groupId}") }
                filteredCustomAlbums.forEach { add(CustomAlbumRepository.customMemberKey(it.albumId)) }
                filteredAlbums.forEach { add(CustomAlbumRepository.deviceMemberKey(it.albumName)) }
            }
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .onGloballyPositioned { coords ->
                rootOriginInRoot = coords.boundsInRoot().topLeft
            },
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding(),
        ) {
        when {
            isSearchVisible -> {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        placeholder = { Text("Search albums") },
                        singleLine = true,
                        shape = RoundedCornerShape(24.dp),
                        leadingIcon = {
                            Icon(imageVector = Icons.Rounded.Search, contentDescription = null)
                        },
                        trailingIcon = {
                            IconButton(
                                onClick = {
                                    searchQuery = ""
                                    isSearchVisible = false
                                },
                            ) {
                                Icon(imageVector = Icons.Rounded.Close, contentDescription = "Close")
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
            isAlbumSelectMode -> {
                val allSelected = selectableVisibleKeys.isNotEmpty() && selectedAlbumKeys.containsAll(selectableVisibleKeys)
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
                            onClick = {
                                isAlbumSelectMode = false
                                selectedAlbumKeys = emptySet()
                            },
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.surface,
                            modifier = Modifier.size(38.dp),
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Rounded.Close,
                                    contentDescription = "Cancel album selection",
                                    tint = MaterialTheme.colorScheme.onBackground,
                                    modifier = Modifier.size(20.dp),
                                )
                            }
                        }
                        Text(
                            text = if (selectedAlbumKeys.isEmpty()) {
                                "Choose albums to group"
                            } else {
                                "${selectedAlbumKeys.size} selected"
                            },
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onBackground,
                        )
                    }

                    Surface(
                        onClick = {
                            selectedAlbumKeys = if (allSelected) {
                                emptySet()
                            } else {
                                selectableVisibleKeys
                            }
                        },
                        shape = RoundedCornerShape(999.dp),
                        color = if (allSelected) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.surface
                        },
                    ) {
                        Text(
                            text = if (allSelected) "Deselect all" else "Select all",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold,
                            color = if (allSelected) {
                                MaterialTheme.colorScheme.onPrimary
                            } else {
                                MaterialTheme.colorScheme.onSurface
                            },
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                        )
                    }
                }
            }
            isBackupSelectMode -> {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "Tap albums to toggle backup",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onBackground,
                        modifier = Modifier.padding(start = 4.dp),
                    )
                    TextButton(onClick = { isBackupSelectMode = false }) {
                        Text("Done")
                    }
                }
            }
            else -> {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (selectableVisibleKeys.isNotEmpty()) {
                        Surface(
                            onClick = {
                                isAlbumSelectMode = true
                                selectedAlbumKeys = emptySet()
                            },
                            shape = RoundedCornerShape(999.dp),
                            color = MaterialTheme.colorScheme.surface,
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.FolderCopy,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(16.dp),
                                )
                                Text(
                                    text = "Group albums",
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.Medium,
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                            }
                        }
                    } else {
                        Box(modifier = Modifier.size(1.dp))
                    }

                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(onClick = { showCreateChoiceSheet = true }) {
                            Icon(
                                imageVector = Icons.Rounded.Add,
                                contentDescription = "Create album or group",
                                tint = MaterialTheme.colorScheme.onBackground,
                            )
                        }
                        IconButton(
                            onClick = {
                                if (onOpenSearchClick != null) {
                                    onOpenSearchClick()
                                } else {
                                    isSearchVisible = true
                                }
                            },
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Search,
                                contentDescription = "Search albums",
                                tint = MaterialTheme.colorScheme.onBackground,
                            )
                        }
                        Box {
                            IconButton(onClick = { showMoreMenu = true }) {
                                Icon(
                                    imageVector = Icons.Rounded.MoreVert,
                                    contentDescription = "More options",
                                    tint = MaterialTheme.colorScheme.onBackground,
                                )
                            }
                            DropdownMenu(
                                expanded = showMoreMenu,
                                onDismissRequest = { showMoreMenu = false },
                            ) {
                                DropdownMenuItem(
                                    text = { Text("Select albums to group") },
                                    onClick = {
                                        showMoreMenu = false
                                        isAlbumSelectMode = true
                                        selectedAlbumKeys = emptySet()
                                    },
                                )
                                DropdownMenuItem(
                                    text = { Text("Create album") },
                                    onClick = {
                                        showMoreMenu = false
                                        showCreateAlbumDialog = true
                                    },
                                )
                                DropdownMenuItem(
                                    text = { Text("Create group") },
                                    onClick = {
                                        showMoreMenu = false
                                        showCreateGroupSheet = true
                                    },
                                )
                                DropdownMenuItem(
                                    text = { Text("Choose backup albums") },
                                    onClick = {
                                        showMoreMenu = false
                                        isBackupSelectMode = true
                                    },
                                )
                                DropdownMenuItem(
                                    text = { Text("Pair PC") },
                                    onClick = {
                                        showMoreMenu = false
                                        onPairPcClick()
                                    },
                                )
                                DropdownMenuItem(
                                    text = { Text("Sync now") },
                                    onClick = {
                                        showMoreMenu = false
                                        onSyncNowClick()
                                    },
                                )
                            }
                        }
                    }
                }
            }
        }

            if (draggedOption != null) {
                val isDraggingGroup = draggedOption?.memberKey?.startsWith("group:") == true
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.primary.copy(alpha = 0.14f),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 4.dp),
                ) {
                    Text(
                        text = when {
                            isDraggingGroup && hoveredTargetKey?.startsWith("group:") == true -> {
                                val targetName = hoveredTargetKey
                                    ?.removePrefix("group:")
                                    ?.toLongOrNull()
                                    ?.let { groupById[it]?.name } ?: "group"
                                "Release to nest \"${draggedOption?.title}\" inside \"$targetName\""
                            }
                            isDraggingGroup && hoveredTargetKey != null -> {
                                "Release to add \"${optionByMemberKey[hoveredTargetKey]?.title ?: "album"}\" into \"${draggedOption?.title}\""
                            }
                            hoveredTargetKey?.startsWith("group:") == true ->
                                "Release to add \"${draggedOption?.title}\" to group"
                            hoveredTargetKey != null ->
                                "Release to group with \"${optionByMemberKey[hoveredTargetKey]?.title ?: "album"}\""
                            isDraggingGroup ->
                                "Drop \"${draggedOption?.title}\" onto another group to create a sub-group"
                            else ->
                                "Drop \"${draggedOption?.title}\" onto a group or another album"
                        },
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                    )
                }
            }

            if (filteredGroups.isEmpty() && filteredAlbums.isEmpty() && filteredCustomAlbums.isEmpty() && favoritesCount == 0) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(24.dp)
                        .padding(bottom = bottomClearance),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = if (searchQuery.isNotBlank()) {
                            "No albums match \"$searchQuery\"."
                        } else {
                            "Device albums will appear here after scanning."
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                    )
                }
            } else {
                val albumGridState = rememberLazyGridState()
                val orderedSelectableAlbumKeys = remember(filteredCustomAlbums, filteredAlbums) {
                    filteredCustomAlbums.map { CustomAlbumRepository.customMemberKey(it.albumId) } +
                        filteredAlbums.map { CustomAlbumRepository.deviceMemberKey(it.albumName) }
                }
                LazyVerticalGrid(
                    state = albumGridState,
                    columns = GridCells.Fixed(3),
                    userScrollEnabled = draggedOption == null,
                    contentPadding = PaddingValues(
                        start = 12.dp,
                        end = 12.dp,
                        top = 4.dp,
                        bottom = bottomClearance,
                    ),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier
                        .fillMaxSize()
                        .lazyGridDragToSelect(
                            gridState = albumGridState,
                            orderedSelectableKeys = orderedSelectableAlbumKeys,
                            selectedKeys = selectedAlbumKeys,
                            isSelectionMode = isAlbumSelectMode,
                            enabled = isAlbumSelectMode,
                            enableHorizontalQuickSwipe = true,
                            startContentPadding = 12.dp,
                            onSelectedKeysChange = { selectedAlbumKeys = it },
                        ),
                ) {
                    if (filteredGroups.isNotEmpty() && !isBackupSelectMode && !isAlbumSelectMode) {
                        item(
                            key = "header_album_groups",
                            span = { GridItemSpan(3) },
                            contentType = "section_header",
                        ) {
                            Text(
                                text = "Album groups",
                                fontSize = 16.sp,
                                fontWeight = FontWeight.Medium,
                                color = MaterialTheme.colorScheme.onBackground,
                                modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp),
                            )
                        }
                        items(
                            items = filteredGroups,
                            key = { "group_${it.groupId}" },
                            contentType = { "album_group" },
                        ) { group ->
                            val targetKey = "group:${group.groupId}"
                            val nestedCovers = remember(group, groupsByParent, optionByMemberKey) {
                                collectGroupPreviewCovers(group, groupsByParent, optionByMemberKey)
                            }
                            val subGroupCount = groupsByParent[group.groupId]?.size ?: 0
                            val albumMemberCount = group.memberKeys.count { it in optionByMemberKey }
                            val groupDragOption = remember(group, nestedCovers, albumMemberCount) {
                                GroupableAlbumOption(
                                    memberKey = targetKey,
                                    title = group.name,
                                    count = albumMemberCount,
                                    coverUri = nestedCovers.firstOrNull(),
                                    isCustom = true,
                                )
                            }
                            DisposableEffect(targetKey) {
                                onDispose { cardBounds.remove(targetKey) }
                            }
                            val groupDragMod = if (!isBackupSelectMode && !isAlbumSelectMode) {
                                Modifier.albumDragToGroupSource(
                                    option = groupDragOption,
                                    cardBounds = cardBounds,
                                    activeTargetKeys = activeDropTargetKeys,
                                    onDragStarted = { pointer ->
                                        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                        draggedOption = groupDragOption
                                        dragPointerInRoot = pointer
                                        hoveredTargetKey = null
                                    },
                                    onDragMoved = { pointer, hitKey ->
                                        dragPointerInRoot = pointer
                                        if (hitKey != hoveredTargetKey) {
                                            if (hitKey != null) {
                                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            }
                                            hoveredTargetKey = hitKey
                                        }
                                    },
                                    onDragCompleted = { target ->
                                        draggedOption = null
                                        hoveredTargetKey = null
                                        if (target != null) {
                                            if (target.startsWith("group:")) {
                                                val targetGroupId = target.removePrefix("group:").toLongOrNull()
                                                if (targetGroupId != null && targetGroupId != group.groupId) {
                                                    onMoveGroupToParent(group.groupId, targetGroupId)
                                                }
                                            } else {
                                                onAddAlbumsToGroup(group.groupId, setOf(target))
                                            }
                                        }
                                    },
                                    onDragCancelled = {
                                        draggedOption = null
                                        hoveredTargetKey = null
                                    },
                                )
                            } else {
                                Modifier
                            }
                            AlbumGroupGridCard(
                                group = group,
                                coverUris = nestedCovers,
                                resolvedAlbumCount = albumMemberCount,
                                subGroupCount = subGroupCount,
                                isDraggingThis = draggedOption?.memberKey == targetKey,
                                isDropTargetHovered = hoveredTargetKey == targetKey,
                                dropOverlayLabel = if (draggedOption?.memberKey?.startsWith("group:") == true) {
                                    "Nest here"
                                } else {
                                    "Add here"
                                },
                                onClick = { onAlbumGroupClick(group.groupId) },
                                modifier = Modifier
                                    .onGloballyPositioned { coords ->
                                        cardBounds[targetKey] = coords.boundsInRoot()
                                    }
                                    .then(groupDragMod),
                            )
                        }
                    }
                    if (filteredCustomAlbums.isNotEmpty() || (favoritesCount > 0 && !isAlbumSelectMode)) {
                        item(
                            key = "header_my_albums",
                            span = { GridItemSpan(3) },
                            contentType = "section_header",
                        ) {
                            Text(
                                text = "My albums",
                                fontSize = 16.sp,
                                fontWeight = FontWeight.Medium,
                                color = MaterialTheme.colorScheme.onBackground,
                                modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp),
                            )
                        }
                        if (favoritesCount > 0 && !isAlbumSelectMode) {
                            item(
                                key = "virtual_favorites",
                                contentType = "virtual_album",
                            ) {
                                VirtualAlbumGridCard(
                                    title = "Favorites",
                                    count = favoritesCount,
                                    coverUri = favoritesCoverUri,
                                    badgeIcon = Icons.Rounded.Favorite,
                                    badgeTint = Color(0xFFFF5252),
                                    onClick = onFavoritesClick,
                                )
                            }
                        }
                        items(
                            items = filteredCustomAlbums,
                            key = { CustomAlbumRepository.customMemberKey(it.albumId) },
                            contentType = { "virtual_album" },
                        ) { custom ->
                            val memberKey = CustomAlbumRepository.customMemberKey(custom.albumId)
                            val dragOption = optionByMemberKey[memberKey] ?: GroupableAlbumOption(
                                memberKey = memberKey,
                                title = custom.name,
                                count = custom.itemCount,
                                coverUri = custom.coverUri,
                                isCustom = true,
                            )
                            DisposableEffect(memberKey) {
                                onDispose { cardBounds.remove(memberKey) }
                            }
                            val dragMod = if (!isBackupSelectMode && !isAlbumSelectMode) {
                                Modifier.albumDragToGroupSource(
                                    option = dragOption,
                                    cardBounds = cardBounds,
                                    activeTargetKeys = activeDropTargetKeys,
                                    onDragStarted = { pointer ->
                                        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                        draggedOption = dragOption
                                        dragPointerInRoot = pointer
                                        hoveredTargetKey = null
                                    },
                                    onDragMoved = { pointer, hitKey ->
                                        dragPointerInRoot = pointer
                                        if (hitKey != hoveredTargetKey) {
                                            if (hitKey != null) {
                                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            }
                                            hoveredTargetKey = hitKey
                                        }
                                    },
                                    onDragCompleted = { target ->
                                        draggedOption = null
                                        hoveredTargetKey = null
                                        if (target != null) {
                                            if (target.startsWith("group:")) {
                                                val groupId = target.removePrefix("group:").toLongOrNull()
                                                if (groupId != null) {
                                                    onAddAlbumsToGroup(groupId, setOf(memberKey))
                                                }
                                            } else {
                                                val targetOpt = optionByMemberKey[target]
                                                if (targetOpt != null && targetOpt.memberKey != memberKey) {
                                                    pendingDropPair = dragOption to targetOpt
                                                }
                                            }
                                        }
                                    },
                                    onDragCancelled = {
                                        draggedOption = null
                                        hoveredTargetKey = null
                                    },
                                )
                            } else {
                                Modifier
                            }
                            VirtualAlbumGridCard(
                                title = custom.name,
                                count = custom.itemCount,
                                coverUri = custom.coverUri,
                                badgeIcon = Icons.Rounded.CollectionsBookmark,
                                badgeTint = Color.White.copy(alpha = 0.92f),
                                isDraggingThis = draggedOption?.memberKey == memberKey,
                                isDropTargetHovered = hoveredTargetKey == memberKey,
                                isSelectionMode = isAlbumSelectMode,
                                isSelected = memberKey in selectedAlbumKeys,
                                onClick = {
                                    if (isAlbumSelectMode) {
                                        selectedAlbumKeys = if (memberKey in selectedAlbumKeys) {
                                            selectedAlbumKeys - memberKey
                                        } else {
                                            selectedAlbumKeys + memberKey
                                        }
                                    } else {
                                        onCustomAlbumClick(custom.albumId)
                                    }
                                },
                                modifier = Modifier
                                    .onGloballyPositioned { coords ->
                                        cardBounds[memberKey] = coords.boundsInRoot()
                                    }
                                    .then(dragMod),
                            )
                        }
                    }

                    if (filteredAlbums.isNotEmpty()) {
                        item(
                            key = "header_all_albums",
                            span = { GridItemSpan(3) },
                            contentType = "section_header",
                        ) {
                            Text(
                                text = "All albums",
                                fontSize = 16.sp,
                                fontWeight = FontWeight.Medium,
                                color = MaterialTheme.colorScheme.onBackground,
                                modifier = Modifier.padding(horizontal = 4.dp, vertical = 6.dp),
                            )
                        }
                        items(
                            items = filteredAlbums,
                            key = { CustomAlbumRepository.deviceMemberKey(it.albumName) },
                            contentType = { "device_album" },
                        ) { album ->
                            val memberKey = CustomAlbumRepository.deviceMemberKey(album.albumName)
                            val dragOption = optionByMemberKey[memberKey] ?: GroupableAlbumOption(
                                memberKey = memberKey,
                                title = album.albumName,
                                count = album.totalCount,
                                coverUri = album.coverUri,
                                isCustom = false,
                            )
                            DisposableEffect(memberKey) {
                                onDispose { cardBounds.remove(memberKey) }
                            }
                            val dragMod = if (!isBackupSelectMode && !isAlbumSelectMode) {
                                Modifier.albumDragToGroupSource(
                                    option = dragOption,
                                    cardBounds = cardBounds,
                                    activeTargetKeys = activeDropTargetKeys,
                                    onDragStarted = { pointer ->
                                        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                        draggedOption = dragOption
                                        dragPointerInRoot = pointer
                                        hoveredTargetKey = null
                                    },
                                    onDragMoved = { pointer, hitKey ->
                                        dragPointerInRoot = pointer
                                        if (hitKey != hoveredTargetKey) {
                                            if (hitKey != null) {
                                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            }
                                            hoveredTargetKey = hitKey
                                        }
                                    },
                                    onDragCompleted = { target ->
                                        draggedOption = null
                                        hoveredTargetKey = null
                                        if (target != null) {
                                            if (target.startsWith("group:")) {
                                                val groupId = target.removePrefix("group:").toLongOrNull()
                                                if (groupId != null) {
                                                    onAddAlbumsToGroup(groupId, setOf(memberKey))
                                                }
                                            } else {
                                                val targetOpt = optionByMemberKey[target]
                                                if (targetOpt != null && targetOpt.memberKey != memberKey) {
                                                    pendingDropPair = dragOption to targetOpt
                                                }
                                            }
                                        }
                                    },
                                    onDragCancelled = {
                                        draggedOption = null
                                        hoveredTargetKey = null
                                    },
                                )
                            } else {
                                Modifier
                            }
                            AlbumGridCard(
                                album = album,
                                isBackupSelectMode = isBackupSelectMode,
                                isSelectionMode = isAlbumSelectMode,
                                isSelected = memberKey in selectedAlbumKeys,
                                isDraggingThis = draggedOption?.memberKey == memberKey,
                                isDropTargetHovered = hoveredTargetKey == memberKey,
                                onClick = {
                                    when {
                                        isAlbumSelectMode -> {
                                            selectedAlbumKeys = if (memberKey in selectedAlbumKeys) {
                                                selectedAlbumKeys - memberKey
                                            } else {
                                                selectedAlbumKeys + memberKey
                                            }
                                        }
                                        isBackupSelectMode -> onToggleAlbumBackup(album.albumName, !album.backupEnabled)
                                        else -> onAlbumClick(album.albumName)
                                    }
                                },
                                modifier = Modifier
                                    .onGloballyPositioned { coords ->
                                        cardBounds[memberKey] = coords.boundsInRoot()
                                    }
                                    .then(dragMod),
                            )
                        }
                    }
                }
            }
        }

        val activeDragged = draggedOption
        if (activeDragged != null) {
            DraggedCardPreviewOverlay(
                title = activeDragged.title,
                coverUri = activeDragged.coverUri,
                dragPointerInRoot = dragPointerInRoot,
                rootOriginInRoot = rootOriginInRoot,
            )
        }

        AnimatedVisibility(
            visible = isAlbumSelectMode,
            enter = fadeIn(tween(180, easing = FastOutSlowInEasing)) +
                slideInVertically(tween(200, easing = FastOutSlowInEasing)) { it / 2 },
            exit = fadeOut(tween(140, easing = FastOutSlowInEasing)) +
                slideOutVertically(tween(160, easing = FastOutSlowInEasing)) { it / 2 },
            modifier = Modifier.align(Alignment.BottomCenter),
        ) {
            AlbumSelectionActionDock(
                hasSelection = selectedAlbumKeys.isNotEmpty(),
                hasExistingGroups = albumGroups.isNotEmpty(),
                onCreateNewGroup = { showNameSelectedGroupDialog = true },
                onAddToExistingGroup = { showPickExistingGroupSheet = true },
                onCancel = {
                    isAlbumSelectMode = false
                    selectedAlbumKeys = emptySet()
                },
            )
        }
    }

    if (showCreateChoiceSheet) {
        CreateAlbumOrGroupSheet(
            onDismiss = { showCreateChoiceSheet = false },
            onSelectCreateAlbum = {
                showCreateChoiceSheet = false
                showCreateAlbumDialog = true
            },
            onSelectCreateGroup = {
                showCreateChoiceSheet = false
                showCreateGroupSheet = true
            },
        )
    }

    if (showCreateAlbumDialog) {
        AlbumNameDialog(
            title = "Create album",
            placeholder = "Album name",
            subtitle = "Collect photos & videos in a custom album",
            confirmLabel = "Create",
            isGroupDialog = false,
            onDismiss = { showCreateAlbumDialog = false },
            onConfirm = { name ->
                showCreateAlbumDialog = false
                onCreateCustomAlbum(name)
            },
        )
    }

    if (showCreateGroupSheet) {
        CreateGroupSheet(
            availableAlbums = allGroupableOptions,
            onDismiss = { showCreateGroupSheet = false },
            onCreateGroup = { name, selectedKeys ->
                showCreateGroupSheet = false
                onCreateAlbumGroup(name, selectedKeys)
            },
        )
    }

    if (showNameSelectedGroupDialog && selectedAlbumKeys.isNotEmpty()) {
        val targetKeys = selectedAlbumKeys
        AlbumNameDialog(
            title = "Create group",
            placeholder = "Group name",
            subtitle = "Group ${targetKeys.size} chosen ${if (targetKeys.size == 1) "album" else "albums"}",
            confirmLabel = "Group",
            isGroupDialog = true,
            onDismiss = { showNameSelectedGroupDialog = false },
            onConfirm = { name ->
                showNameSelectedGroupDialog = false
                onCreateAlbumGroup(name, targetKeys)
                isAlbumSelectMode = false
                selectedAlbumKeys = emptySet()
            },
        )
    }

    if (showPickExistingGroupSheet && selectedAlbumKeys.isNotEmpty() && albumGroups.isNotEmpty()) {
        val targetKeys = selectedAlbumKeys
        SelectExistingGroupSheet(
            groups = albumGroups,
            selectedAlbumCount = targetKeys.size,
            optionByMemberKey = optionByMemberKey,
            onDismiss = { showPickExistingGroupSheet = false },
            onSelectGroup = { groupId ->
                showPickExistingGroupSheet = false
                onAddAlbumsToGroup(groupId, targetKeys)
                isAlbumSelectMode = false
                selectedAlbumKeys = emptySet()
            },
            onCreateNewGroupInstead = {
                showPickExistingGroupSheet = false
                showNameSelectedGroupDialog = true
            },
        )
    }

    pendingDropPair?.let { (firstOpt, secondOpt) ->
        AlbumNameDialog(
            title = "Create group",
            placeholder = "Group name",
            subtitle = "Group \"${firstOpt.title}\" & \"${secondOpt.title}\"",
            confirmLabel = "Group",
            isGroupDialog = true,
            onDismiss = { pendingDropPair = null },
            onConfirm = { name ->
                pendingDropPair = null
                onCreateAlbumGroup(name, setOf(firstOpt.memberKey, secondOpt.memberKey))
            },
        )
    }
}

@Composable
private fun AlbumSelectionActionDock(
    hasSelection: Boolean,
    hasExistingGroups: Boolean,
    onCreateNewGroup: () -> Unit,
    onAddToExistingGroup: () -> Unit,
    onCancel: () -> Unit,
) {
    val chrome = LocalGalleryChromeColors.current
    Surface(
        shape = RoundedCornerShape(32.dp),
        color = chrome.pillBackground,
        border = BorderStroke(1.dp, chrome.pillBorder),
        shadowElevation = 12.dp,
        modifier = Modifier
            .navigationBarsPadding()
            .padding(horizontal = 16.dp, vertical = 14.dp)
            .widthIn(max = 420.dp)
            .fillMaxWidth()
            .height(68.dp),
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 10.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            AlbumDockButton(
                icon = Icons.Rounded.FolderCopy,
                label = "New group",
                enabled = hasSelection,
                tint = MaterialTheme.colorScheme.primary,
                onClick = onCreateNewGroup,
                modifier = Modifier.weight(1f),
            )
            AlbumDockButton(
                icon = Icons.Rounded.CreateNewFolder,
                label = "Add to group",
                enabled = hasSelection && hasExistingGroups,
                tint = MaterialTheme.colorScheme.onBackground,
                onClick = onAddToExistingGroup,
                modifier = Modifier.weight(1f),
            )
            AlbumDockButton(
                icon = Icons.Rounded.Close,
                label = "Cancel",
                enabled = true,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                onClick = onCancel,
                modifier = Modifier.weight(1f),
            )
        }
    }
}

@Composable
private fun AlbumDockButton(
    icon: ImageVector,
    label: String,
    enabled: Boolean,
    tint: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val alpha = if (enabled) 1f else 0.35f
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(22.dp))
            .clickable(enabled = enabled, onClick = onClick)
            .padding(vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = tint.copy(alpha = alpha),
            modifier = Modifier.size(21.dp),
        )
        Text(
            text = label,
            fontSize = 11.sp,
            fontWeight = FontWeight.Medium,
            color = tint.copy(alpha = alpha),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
internal fun DraggedCardPreviewOverlay(
    title: String,
    coverUri: String?,
    dragPointerInRoot: Offset,
    rootOriginInRoot: Offset,
) {
    val density = LocalDensity.current
    val previewW = 104.dp
    val previewH = 124.dp
    val halfW = with(density) { (previewW / 2).toPx() }
    val halfH = with(density) { (previewH / 2).toPx() }
    val relX = (dragPointerInRoot.x - rootOriginInRoot.x - halfW).roundToInt()
    val relY = (dragPointerInRoot.y - rootOriginInRoot.y - halfH).roundToInt()
    Surface(
        shape = RoundedCornerShape(18.dp),
        shadowElevation = 18.dp,
        border = BorderStroke(2.dp, MaterialTheme.colorScheme.primary),
        color = MaterialTheme.colorScheme.surface,
        modifier = Modifier
            .offset { IntOffset(relX, relY) }
            .size(width = previewW, height = previewH)
            .graphicsLayer {
                scaleX = 1.06f
                scaleY = 1.06f
            },
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            if (coverUri != null) {
                AsyncImage(
                    model = rememberThumbnailRequest(
                        context = LocalContext.current,
                        contentUri = coverUri,
                        targetSizePx = ThumbnailRequests.ALBUM_COVER_PX,
                    ),
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            } else {
                Icon(
                    imageVector = Icons.Rounded.FolderCopy,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier
                        .size(34.dp)
                        .align(Alignment.Center),
                )
            }
            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .background(Color.Black.copy(alpha = 0.65f))
                    .padding(horizontal = 6.dp, vertical = 5.dp),
            ) {
                Text(
                    text = title,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }
}

internal fun Modifier.albumDragToGroupSource(
    option: GroupableAlbumOption,
    cardBounds: Map<String, Rect>,
    activeTargetKeys: Set<String>,
    onDragStarted: (Offset) -> Unit,
    onDragMoved: (pointer: Offset, hoveredTargetKey: String?) -> Unit,
    onDragCompleted: (hoveredTargetKey: String?) -> Unit,
    onDragCancelled: () -> Unit,
): Modifier = pointerInput(option.memberKey, activeTargetKeys) {
    var pointerInRoot = Offset.Zero
    var latestHit: String? = null
    detectDragGesturesAfterLongPress(
        onDragStart = { localOffset ->
            val rect = cardBounds[option.memberKey]
            pointerInRoot = (rect?.topLeft ?: Offset.Zero) + localOffset
            latestHit = null
            onDragStarted(pointerInRoot)
        },
        onDrag = { change, dragAmount ->
            change.consume()
            pointerInRoot += dragAmount
            val hit = activeTargetKeys.firstOrNull { candidateKey ->
                candidateKey != option.memberKey &&
                    cardBounds[candidateKey]?.contains(pointerInRoot) == true
            }
            latestHit = hit
            onDragMoved(pointerInRoot, hit)
        },
        onDragEnd = {
            onDragCompleted(latestHit)
            latestHit = null
        },
        onDragCancel = {
            latestHit = null
            onDragCancelled()
        },
    )
}

internal fun collectGroupPreviewCovers(
    group: AlbumGroupSummary,
    groupsByParent: Map<Long?, List<AlbumGroupSummary>>,
    optionByMemberKey: Map<String, GroupableAlbumOption>,
    visited: MutableSet<Long> = HashSet(),
): List<String> {
    if (!visited.add(group.groupId)) return emptyList()
    val covers = ArrayList<String>(4)
    for (key in group.memberKeys) {
        optionByMemberKey[key]?.coverUri?.let { uri ->
            covers += uri
            if (covers.size >= 4) return covers
        }
    }
    for (child in groupsByParent[group.groupId].orEmpty()) {
        for (uri in collectGroupPreviewCovers(child, groupsByParent, optionByMemberKey, visited)) {
            covers += uri
            if (covers.size >= 4) return covers
        }
    }
    return covers
}

@Composable
internal fun AlbumGroupGridCard(
    group: AlbumGroupSummary,
    coverUris: List<String>,
    resolvedAlbumCount: Int,
    subGroupCount: Int = 0,
    onClick: () -> Unit,
    isDraggingThis: Boolean = false,
    isDropTargetHovered: Boolean = false,
    dropOverlayLabel: String = "Add here",
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val scale by animateFloatAsState(
        targetValue = if (isDropTargetHovered) 1.04f else 1f,
        label = "group_drop_scale",
    )
    Box(
        modifier = modifier
            .fillMaxWidth()
            .aspectRatio(0.84f)
            .graphicsLayer {
                alpha = if (isDraggingThis) 0.35f else 1f
                scaleX = scale
                scaleY = scale
            }
            .clip(RoundedCornerShape(16.dp))
            .then(
                if (isDropTargetHovered) {
                    Modifier.border(
                        width = 3.dp,
                        color = MaterialTheme.colorScheme.primary,
                        shape = RoundedCornerShape(16.dp),
                    )
                } else {
                    Modifier
                },
            )
            .background(MaterialTheme.colorScheme.surface)
            .clickable(onClick = onClick),
    ) {
        if (coverUris.isNotEmpty()) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .drawWithCache {
                        val gradient = Brush.verticalGradient(
                            colors = listOf(
                                Color.Transparent,
                                Color.Black.copy(alpha = 0.10f),
                                Color.Black.copy(alpha = 0.70f),
                            ),
                        )
                        onDrawWithContent {
                            drawContent()
                            drawRect(gradient)
                        }
                    },
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    repeat(2) { col ->
                        val uri = coverUris.getOrNull(col)
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxSize()
                                .background(MaterialTheme.colorScheme.surfaceVariant),
                        ) {
                            if (uri != null) {
                                AsyncImage(
                                    model = rememberThumbnailRequest(
                                        context = context,
                                        contentUri = uri,
                                        targetSizePx = ThumbnailRequests.ALBUM_COVER_PX,
                                    ),
                                    contentDescription = null,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize(),
                                )
                            }
                        }
                    }
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    repeat(2) { col ->
                        val uri = coverUris.getOrNull(2 + col)
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxSize()
                                .background(MaterialTheme.colorScheme.surfaceVariant),
                        ) {
                            if (uri != null) {
                                AsyncImage(
                                    model = rememberThumbnailRequest(
                                        context = context,
                                        contentUri = uri,
                                        targetSizePx = ThumbnailRequests.ALBUM_COVER_PX,
                                    ),
                                    contentDescription = null,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize(),
                                )
                            }
                        }
                    }
                }
            }
        } else {
            Icon(
                imageVector = Icons.Rounded.FolderCopy,
                contentDescription = group.name,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier
                    .size(34.dp)
                    .align(Alignment.Center),
            )
        }

        Surface(
            shape = CircleShape,
            color = Color.Black.copy(alpha = 0.42f),
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(7.dp)
                .size(22.dp),
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = Icons.Rounded.FolderCopy,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(13.dp),
                )
            }
        }

        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            val subtitleColor = if (coverUris.isNotEmpty()) {
                Color.White
            } else {
                MaterialTheme.colorScheme.onSurface
            }
            val countColor = if (coverUris.isNotEmpty()) {
                Color.White.copy(alpha = 0.85f)
            } else {
                MaterialTheme.colorScheme.onSurfaceVariant
            }
            Text(
                text = group.name,
                fontSize = 13.sp,
                lineHeight = 16.sp,
                fontWeight = FontWeight.SemiBold,
                color = subtitleColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center,
            )
            Text(
                text = when {
                    subGroupCount > 0 && resolvedAlbumCount > 0 ->
                        "$resolvedAlbumCount ${if (resolvedAlbumCount == 1) "album" else "albums"} • $subGroupCount sub"
                    subGroupCount > 0 ->
                        "$subGroupCount ${if (subGroupCount == 1) "sub-group" else "sub-groups"}"
                    else ->
                        "$resolvedAlbumCount ${if (resolvedAlbumCount == 1) "album" else "albums"}"
                },
                fontSize = 11.sp,
                lineHeight = 13.sp,
                color = countColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center,
            )
        }

        if (isDropTargetHovered) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.25f)),
                contentAlignment = Alignment.Center,
            ) {
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = MaterialTheme.colorScheme.primary,
                ) {
                    Text(
                        text = dropOverlayLabel,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onPrimary,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun AlbumSelectBadge(
    isSelected: Boolean,
    contentDescription: String,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .padding(7.dp)
            .size(24.dp)
            .clip(CircleShape)
            .background(
                if (isSelected) MaterialTheme.colorScheme.primary else Color.Black.copy(alpha = 0.36f),
            )
            .border(
                width = 1.5.dp,
                color = Color.White.copy(alpha = if (isSelected) 0.95f else 0.78f),
                shape = CircleShape,
            ),
        contentAlignment = Alignment.Center,
    ) {
        if (isSelected) {
            Icon(
                imageVector = Icons.Rounded.CheckCircle,
                contentDescription = contentDescription,
                tint = Color.White,
                modifier = Modifier.size(16.dp),
            )
        }
    }
}

@Composable
private fun VirtualAlbumGridCard(
    title: String,
    count: Int,
    coverUri: String?,
    badgeIcon: androidx.compose.ui.graphics.vector.ImageVector,
    badgeTint: Color,
    onClick: () -> Unit,
    isDraggingThis: Boolean = false,
    isDropTargetHovered: Boolean = false,
    isSelectionMode: Boolean = false,
    isSelected: Boolean = false,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val scale by animateFloatAsState(
        targetValue = if (isDropTargetHovered) 1.04f else 1f,
        label = "virtual_drop_scale",
    )
    val selectedPadding by animateDpAsState(
        targetValue = if (isSelectionMode && isSelected) 3.dp else 0.dp,
        label = "virtual_select_pad",
    )
    Box(
        modifier = modifier
            .fillMaxWidth()
            .aspectRatio(0.84f)
            .padding(selectedPadding)
            .graphicsLayer {
                alpha = if (isDraggingThis) 0.35f else 1f
                scaleX = scale
                scaleY = scale
            }
            .clip(RoundedCornerShape(16.dp))
            .then(
                when {
                    isDropTargetHovered -> Modifier.border(
                        width = 3.dp,
                        color = MaterialTheme.colorScheme.primary,
                        shape = RoundedCornerShape(16.dp),
                    )
                    isSelectionMode && isSelected -> Modifier.border(
                        width = 2.5.dp,
                        color = MaterialTheme.colorScheme.primary,
                        shape = RoundedCornerShape(16.dp),
                    )
                    else -> Modifier
                },
            )
            .background(MaterialTheme.colorScheme.surface)
            .clickable(onClick = onClick),
    ) {
        if (coverUri != null) {
            val coverRequest = rememberThumbnailRequest(
                context = context,
                contentUri = coverUri,
                targetSizePx = ThumbnailRequests.ALBUM_COVER_PX,
            )
            AsyncImage(
                model = coverRequest,
                contentDescription = title,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxSize()
                    .drawWithCache {
                        val gradient = Brush.verticalGradient(
                            colors = listOf(
                                Color.Transparent,
                                Color.Black.copy(alpha = 0.08f),
                                Color.Black.copy(alpha = 0.65f),
                            ),
                        )
                        onDrawWithContent {
                            drawContent()
                            drawRect(gradient)
                        }
                    },
            )
        } else {
            Icon(
                imageVector = badgeIcon,
                contentDescription = title,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier
                    .size(34.dp)
                    .align(Alignment.Center),
            )
        }
        Icon(
            imageVector = badgeIcon,
            contentDescription = null,
            tint = badgeTint,
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(8.dp)
                .size(16.dp),
        )
        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                text = title,
                fontSize = 13.sp,
                lineHeight = 16.sp,
                fontWeight = FontWeight.SemiBold,
                color = Color.White,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center,
            )
            Text(
                text = "$count",
                fontSize = 11.sp,
                lineHeight = 13.sp,
                color = Color.White.copy(alpha = 0.85f),
                maxLines = 1,
                textAlign = TextAlign.Center,
            )
        }

        if (isSelectionMode) {
            AlbumSelectBadge(
                isSelected = isSelected,
                contentDescription = if (isSelected) "Album selected" else "Select album",
                modifier = Modifier.align(Alignment.TopStart),
            )
        }

        if (isDropTargetHovered) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.25f)),
                contentAlignment = Alignment.Center,
            ) {
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = MaterialTheme.colorScheme.primary,
                ) {
                    Text(
                        text = "Group",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onPrimary,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun AlbumGridCard(
    album: AlbumSummaryItem,
    isBackupSelectMode: Boolean,
    onClick: () -> Unit,
    isDraggingThis: Boolean = false,
    isDropTargetHovered: Boolean = false,
    isSelectionMode: Boolean = false,
    isSelected: Boolean = false,
    modifier: Modifier = Modifier,
) {
    val cardBorder = when {
        isDropTargetHovered -> Modifier.border(
            width = 3.dp,
            color = MaterialTheme.colorScheme.primary,
            shape = RoundedCornerShape(16.dp),
        )
        isSelectionMode && isSelected -> Modifier.border(
            width = 2.5.dp,
            color = MaterialTheme.colorScheme.primary,
            shape = RoundedCornerShape(16.dp),
        )
        isBackupSelectMode && album.backupEnabled -> Modifier.border(
            width = 2.dp,
            color = MaterialTheme.colorScheme.primary,
            shape = RoundedCornerShape(16.dp),
        )
        else -> Modifier
    }

    val context = LocalContext.current
    val scale by animateFloatAsState(
        targetValue = if (isDropTargetHovered) 1.04f else 1f,
        label = "album_drop_scale",
    )
    val selectedPadding by animateDpAsState(
        targetValue = if (isSelectionMode && isSelected) 3.dp else 0.dp,
        label = "album_select_pad",
    )
    Box(
        modifier = modifier
            .fillMaxWidth()
            .aspectRatio(0.84f)
            .padding(selectedPadding)
            .graphicsLayer {
                alpha = if (isDraggingThis) 0.35f else 1f
                scaleX = scale
                scaleY = scale
            }
            .clip(RoundedCornerShape(16.dp))
            .then(cardBorder)
            .background(MaterialTheme.colorScheme.surface)
            .clickable(onClick = onClick),
    ) {
        if (album.coverUri != null) {
            val coverRequest = rememberThumbnailRequest(
                context = context,
                contentUri = album.coverUri,
                targetSizePx = ThumbnailRequests.ALBUM_COVER_PX,
            )
            AsyncImage(
                model = coverRequest,
                contentDescription = album.albumName,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxSize()
                    .drawWithCache {
                        val gradient = Brush.verticalGradient(
                            colors = listOf(
                                Color.Transparent,
                                Color.Black.copy(alpha = 0.08f),
                                Color.Black.copy(alpha = 0.65f),
                            ),
                        )
                        onDrawWithContent {
                            drawContent()
                            drawRect(gradient)
                        }
                    },
            )
        } else {
            Icon(
                imageVector = Icons.Rounded.Folder,
                contentDescription = album.albumName,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier
                    .size(36.dp)
                    .align(Alignment.Center),
            )
        }

        if (album.albumName.equals("Camera", ignoreCase = true)) {
            Icon(
                imageVector = Icons.Outlined.PhotoCamera,
                contentDescription = null,
                tint = Color.White.copy(alpha = 0.92f),
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(8.dp)
                    .size(16.dp),
            )
        }

        when {
            isSelectionMode -> {
                AlbumSelectBadge(
                    isSelected = isSelected,
                    contentDescription = if (isSelected) "Album selected" else "Select album",
                    modifier = Modifier.align(Alignment.TopStart),
                )
            }
            isBackupSelectMode -> {
                AlbumSelectBadge(
                    isSelected = album.backupEnabled,
                    contentDescription = "Backup enabled",
                    modifier = Modifier.align(Alignment.TopStart),
                )
            }
            !album.backupEnabled -> {
                Surface(
                    shape = CircleShape,
                    color = Color.Black.copy(alpha = 0.48f),
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(7.dp)
                        .size(22.dp),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Outlined.CloudOff,
                            contentDescription = "Backup paused for album",
                            tint = Color.White.copy(alpha = 0.88f),
                            modifier = Modifier.size(13.dp),
                        )
                    }
                }
            }
        }

        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                text = album.albumName,
                fontSize = 13.sp,
                lineHeight = 16.sp,
                fontWeight = FontWeight.SemiBold,
                color = Color.White,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center,
            )
            Text(
                text = "${album.totalCount}",
                fontSize = 11.sp,
                lineHeight = 13.sp,
                color = Color.White.copy(alpha = 0.85f),
                maxLines = 1,
                textAlign = TextAlign.Center,
            )
        }

        if (isDropTargetHovered) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.25f)),
                contentAlignment = Alignment.Center,
            ) {
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = MaterialTheme.colorScheme.primary,
                ) {
                    Text(
                        text = "Group",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onPrimary,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                    )
                }
            }
        }
    }
}

@Preview(name = "Albums Light")
@Composable
private fun AlbumsScreenLightPreview() {
    PhotoSyncTheme(darkTheme = false) {
        AlbumsScreen(
            albums = listOf(
                AlbumSummaryItem("Camera", null, 128, 120, true),
                AlbumSummaryItem("Downloads", null, 23, 0, false),
                AlbumSummaryItem("Travel", null, 100, 92, true),
            ),
            onToggleAlbumBackup = { _, _ -> },
        )
    }
}
