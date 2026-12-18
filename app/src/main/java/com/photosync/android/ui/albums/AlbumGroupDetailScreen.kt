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
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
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
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CollectionsBookmark
import androidx.compose.material.icons.rounded.CreateNewFolder
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.FolderCopy
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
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
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.photosync.android.data.AlbumGroupSummary
import com.photosync.android.ui.components.ThumbnailRequests
import com.photosync.android.ui.components.rememberThumbnailRequest
import com.photosync.android.ui.home.lazyGridDragToSelect
import com.photosync.android.ui.theme.LocalGalleryChromeColors

/**
 * Detail screen for an [AlbumGroupSummary] displaying nested sub-groups and grouped albums
 * with Create sub-group, drag-and-drop nesting, drag/multi-select to sub-group, Add, Remove,
 * Rename, and Ungroup controls.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun AlbumGroupDetailScreen(
    group: AlbumGroupSummary,
    subGroups: List<AlbumGroupSummary> = emptyList(),
    groupsByParent: Map<Long?, List<AlbumGroupSummary>> = emptyMap(),
    optionByMemberKey: Map<String, GroupableAlbumOption> = emptyMap(),
    memberAlbums: List<GroupableAlbumOption>,
    availableCandidates: List<GroupableAlbumOption>,
    onBackClick: () -> Unit,
    onOpenSubGroup: (Long) -> Unit = {},
    onOpenMemberAlbum: (GroupableAlbumOption) -> Unit,
    onCreateSubGroup: (name: String, memberKeys: Set<String>) -> Unit = { _, _ -> },
    onMoveGroupToParent: (draggedGroupId: Long, targetParentGroupId: Long?) -> Unit = { _, _ -> },
    onMoveAlbumToSubGroup: (subGroupId: Long, memberKey: String) -> Unit = { _, _ -> },
    onAddMembers: (Set<String>) -> Unit,
    onRemoveMembers: (Set<String>) -> Unit,
    onRenameGroup: (String) -> Unit,
    onDeleteGroup: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var showMenu by remember { mutableStateOf(false) }
    var showAddSheet by remember { mutableStateOf(false) }
    var showCreateSubGroupSheet by remember { mutableStateOf(false) }
    var showNameSelectedSubGroupDialog by remember { mutableStateOf(false) }
    var showRenameDialog by remember { mutableStateOf(false) }
    var showUngroupConfirm by remember { mutableStateOf(false) }
    var removingMode by remember { mutableStateOf(false) }
    var isSubGroupSelectMode by rememberSaveable { mutableStateOf(false) }
    var selectedMemberKeys by rememberSaveable { mutableStateOf(emptySet<String>()) }

    val haptics = LocalHapticFeedback.current
    var rootOriginInRoot by remember { mutableStateOf(Offset.Zero) }
    val cardBounds = remember { mutableStateMapOf<String, Rect>() }
    var draggedOption by remember { mutableStateOf<GroupableAlbumOption?>(null) }
    var dragPointerInRoot by remember { mutableStateOf(Offset.Zero) }
    var hoveredTargetKey by remember { mutableStateOf<String?>(null) }
    var pendingDropPair by remember { mutableStateOf<Pair<GroupableAlbumOption, GroupableAlbumOption>?>(null) }

    BackHandler(enabled = removingMode || isSubGroupSelectMode) {
        removingMode = false
        isSubGroupSelectMode = false
        selectedMemberKeys = emptySet()
    }

    val subGroupPickerCandidates = remember(memberAlbums, availableCandidates) {
        memberAlbums + availableCandidates
    }
    val subGroupById = remember(subGroups) { subGroups.associateBy { it.groupId } }
    val memberByKey = remember(memberAlbums) { memberAlbums.associateBy { it.memberKey } }
    val activeDropTargetKeys = remember(subGroups, memberAlbums, removingMode, isSubGroupSelectMode) {
        if (removingMode || isSubGroupSelectMode) {
            emptySet()
        } else {
            buildSet {
                subGroups.forEach { add("group:${it.groupId}") }
                memberAlbums.forEach { add(it.memberKey) }
            }
        }
    }

    Scaffold(
        modifier = modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding(),
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            if (isSubGroupSelectMode) {
                val allSelected = memberAlbums.isNotEmpty() &&
                    memberAlbums.all { it.memberKey in selectedMemberKeys }
                TopAppBar(
                    title = {
                        Text(
                            text = if (selectedMemberKeys.isEmpty()) {
                                "Select albums for sub-group"
                            } else {
                                "${selectedMemberKeys.size} selected"
                            },
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    },
                    navigationIcon = {
                        IconButton(
                            onClick = {
                                isSubGroupSelectMode = false
                                selectedMemberKeys = emptySet()
                            },
                        ) {
                            Icon(Icons.Rounded.Close, contentDescription = "Cancel")
                        }
                    },
                    actions = {
                        TextButton(
                            onClick = {
                                selectedMemberKeys = if (allSelected) {
                                    emptySet()
                                } else {
                                    memberAlbums.mapTo(HashSet(memberAlbums.size)) { it.memberKey }
                                }
                            },
                        ) {
                            Text(if (allSelected) "Deselect all" else "Select all")
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.background,
                    ),
                )
            } else {
                TopAppBar(
                    title = {
                        Column {
                            Text(group.name, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(
                                text = when {
                                    removingMode -> "Tap - on any album to remove from group"
                                    subGroups.isNotEmpty() && memberAlbums.isNotEmpty() ->
                                        "${subGroups.size} sub-groups • ${memberAlbums.size} albums"
                                    subGroups.isNotEmpty() ->
                                        "${subGroups.size} ${if (subGroups.size == 1) "sub-group" else "sub-groups"}"
                                    else ->
                                        "${memberAlbums.size} ${if (memberAlbums.size == 1) "album" else "albums"}"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    },
                    navigationIcon = {
                        IconButton(onClick = onBackClick) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowLeft,
                                contentDescription = "Back",
                            )
                        }
                    },
                    actions = {
                        if (removingMode) {
                            TextButton(onClick = { removingMode = false }) {
                                Text("Done")
                            }
                        } else {
                            IconButton(onClick = { showCreateSubGroupSheet = true }) {
                                Icon(
                                    imageVector = Icons.Rounded.CreateNewFolder,
                                    contentDescription = "Create sub-group",
                                )
                            }
                            IconButton(onClick = { showAddSheet = true }) {
                                Icon(Icons.Rounded.Add, contentDescription = "Add albums")
                            }
                            Box {
                                IconButton(onClick = { showMenu = true }) {
                                    Icon(Icons.Rounded.MoreVert, contentDescription = "Group options")
                                }
                                DropdownMenu(
                                    expanded = showMenu,
                                    onDismissRequest = { showMenu = false },
                                ) {
                                    DropdownMenuItem(
                                        text = { Text("Create sub-group") },
                                        onClick = {
                                            showMenu = false
                                            showCreateSubGroupSheet = true
                                        },
                                    )
                                    if (memberAlbums.isNotEmpty()) {
                                        DropdownMenuItem(
                                            text = { Text("Select albums for sub-group") },
                                            onClick = {
                                                showMenu = false
                                                isSubGroupSelectMode = true
                                                selectedMemberKeys = emptySet()
                                            },
                                        )
                                    }
                                    DropdownMenuItem(
                                        text = { Text("Add albums") },
                                        onClick = {
                                            showMenu = false
                                            showAddSheet = true
                                        },
                                    )
                                    if (memberAlbums.isNotEmpty()) {
                                        DropdownMenuItem(
                                            text = { Text("Remove albums from group") },
                                            onClick = {
                                                showMenu = false
                                                removingMode = true
                                            },
                                        )
                                    }
                                    DropdownMenuItem(
                                        text = { Text("Rename group") },
                                        onClick = {
                                            showMenu = false
                                            showRenameDialog = true
                                        },
                                    )
                                    DropdownMenuItem(
                                        text = { Text("Ungroup albums", color = MaterialTheme.colorScheme.error) },
                                        onClick = {
                                            showMenu = false
                                            showUngroupConfirm = true
                                        },
                                    )
                                }
                            }
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.background,
                    ),
                )
            }
        },
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .onGloballyPositioned { coords ->
                    rootOriginInRoot = coords.boundsInRoot().topLeft
                },
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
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
                                    val tName = hoveredTargetKey?.removePrefix("group:")?.toLongOrNull()
                                        ?.let { subGroupById[it]?.name } ?: "sub-group"
                                    "Release to nest \"${draggedOption?.title}\" inside \"$tName\""
                                }
                                isDraggingGroup && hoveredTargetKey != null ->
                                    "Release to move \"${memberByKey[hoveredTargetKey]?.title ?: "album"}\" into \"${draggedOption?.title}\""
                                hoveredTargetKey?.startsWith("group:") == true ->
                                    "Release to move \"${draggedOption?.title}\" to sub-group"
                                hoveredTargetKey != null ->
                                    "Release to group with \"${memberByKey[hoveredTargetKey]?.title ?: "album"}\""
                                else ->
                                    "Drop onto a sub-group or another album"
                            },
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        )
                    }
                }

                if (memberAlbums.isEmpty() && subGroups.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(28.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.FolderCopy,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(48.dp),
                            )
                            Text("No albums in \"${group.name}\" yet", style = MaterialTheme.typography.titleMedium)
                            Text(
                                text = "Add device or custom albums, or organize them into sub-groups.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center,
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                FilledTonalButton(
                                    onClick = { showCreateSubGroupSheet = true },
                                    shape = RoundedCornerShape(999.dp),
                                ) {
                                    Text("Sub-group")
                                }
                                Button(
                                    onClick = { showAddSheet = true },
                                    shape = RoundedCornerShape(999.dp),
                                ) {
                                    Text("Add albums")
                                }
                            }
                        }
                    }
                } else {
                    val context = LocalContext.current
                    val gridState = rememberLazyGridState()
                    val orderedMemberKeys = remember(memberAlbums) {
                        memberAlbums.map { it.memberKey }
                    }
                    LazyVerticalGrid(
                        state = gridState,
                        columns = GridCells.Fixed(3),
                        userScrollEnabled = draggedOption == null,
                        contentPadding = PaddingValues(
                            start = 12.dp,
                            end = 12.dp,
                            top = 12.dp,
                            bottom = if (isSubGroupSelectMode) 96.dp else 16.dp,
                        ),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier
                            .fillMaxSize()
                            .lazyGridDragToSelect(
                                gridState = gridState,
                                orderedSelectableKeys = orderedMemberKeys,
                                selectedKeys = selectedMemberKeys,
                                isSelectionMode = isSubGroupSelectMode,
                                enabled = isSubGroupSelectMode && !removingMode && memberAlbums.isNotEmpty(),
                                enableHorizontalQuickSwipe = true,
                                startContentPadding = 12.dp,
                                onSelectedKeysChange = { updated ->
                                    selectedMemberKeys = updated
                                    isSubGroupSelectMode = updated.isNotEmpty()
                                },
                            ),
                    ) {
                        if (subGroups.isNotEmpty() && !isSubGroupSelectMode) {
                            item(
                                key = "header_subgroups",
                                span = { GridItemSpan(3) },
                                contentType = "section_header",
                            ) {
                                Text(
                                    text = "Sub-groups",
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp),
                                )
                            }
                            items(subGroups, key = { "subgroup_${it.groupId}" }) { childGroup ->
                                val targetKey = "group:${childGroup.groupId}"
                                val childCovers = remember(childGroup, groupsByParent, optionByMemberKey) {
                                    collectGroupPreviewCovers(childGroup, groupsByParent, optionByMemberKey)
                                }
                                val nestedCount = groupsByParent[childGroup.groupId]?.size ?: 0
                                val albumMemberCount = childGroup.memberKeys.count { it in optionByMemberKey }
                                val childDragOption = remember(childGroup, childCovers, albumMemberCount) {
                                    GroupableAlbumOption(
                                        memberKey = targetKey,
                                        title = childGroup.name,
                                        count = albumMemberCount,
                                        coverUri = childCovers.firstOrNull(),
                                        isCustom = true,
                                    )
                                }
                                DisposableEffect(targetKey) {
                                    onDispose { cardBounds.remove(targetKey) }
                                }
                                val dragMod = if (!removingMode) {
                                    Modifier.albumDragToGroupSource(
                                        option = childDragOption,
                                        cardBounds = cardBounds,
                                        activeTargetKeys = activeDropTargetKeys,
                                        onDragStarted = { pointer ->
                                            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                            draggedOption = childDragOption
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
                                                    val targetSubId = target.removePrefix("group:").toLongOrNull()
                                                    if (targetSubId != null && targetSubId != childGroup.groupId) {
                                                        onMoveGroupToParent(childGroup.groupId, targetSubId)
                                                    }
                                                } else {
                                                    onMoveAlbumToSubGroup(childGroup.groupId, target)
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
                                    group = childGroup,
                                    coverUris = childCovers,
                                    resolvedAlbumCount = albumMemberCount,
                                    subGroupCount = nestedCount,
                                    isDraggingThis = draggedOption?.memberKey == targetKey,
                                    isDropTargetHovered = hoveredTargetKey == targetKey,
                                    dropOverlayLabel = if (draggedOption?.memberKey?.startsWith("group:") == true) {
                                        "Nest here"
                                    } else {
                                        "Add here"
                                    },
                                    onClick = { onOpenSubGroup(childGroup.groupId) },
                                    modifier = Modifier
                                        .onGloballyPositioned { coords ->
                                            cardBounds[targetKey] = coords.boundsInRoot()
                                        }
                                        .then(dragMod),
                                )
                            }
                        }

                        if (memberAlbums.isNotEmpty()) {
                            if (subGroups.isNotEmpty() && !isSubGroupSelectMode) {
                                item(
                                    key = "header_member_albums",
                                    span = { GridItemSpan(3) },
                                    contentType = "section_header",
                                ) {
                                    Text(
                                        text = "Albums",
                                        fontSize = 15.sp,
                                        fontWeight = FontWeight.Medium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp),
                                    )
                                }
                            }
                            items(memberAlbums, key = { it.memberKey }) { member ->
                                val isSelected = isSubGroupSelectMode && member.memberKey in selectedMemberKeys
                                val isDropTarget = hoveredTargetKey == member.memberKey
                                val isDraggingThis = draggedOption?.memberKey == member.memberKey
                                val selectInset by animateDpAsState(
                                    targetValue = if (isSelected) 3.dp else 0.dp,
                                    label = "subgroup_member_inset",
                                )
                                val dropScale by animateFloatAsState(
                                    targetValue = if (isDropTarget) 1.04f else 1f,
                                    label = "member_drop_scale",
                                )
                                DisposableEffect(member.memberKey) {
                                    onDispose { cardBounds.remove(member.memberKey) }
                                }
                                val dragMod = if (!removingMode && !isSubGroupSelectMode) {
                                    Modifier.albumDragToGroupSource(
                                        option = member,
                                        cardBounds = cardBounds,
                                        activeTargetKeys = activeDropTargetKeys,
                                        onDragStarted = { pointer ->
                                            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                            draggedOption = member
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
                                                    val targetSubId = target.removePrefix("group:").toLongOrNull()
                                                    if (targetSubId != null) {
                                                        onMoveAlbumToSubGroup(targetSubId, member.memberKey)
                                                    }
                                                } else {
                                                    val targetOpt = memberByKey[target]
                                                    if (targetOpt != null && targetOpt.memberKey != member.memberKey) {
                                                        pendingDropPair = member to targetOpt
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
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .aspectRatio(0.84f)
                                        .padding(selectInset)
                                        .graphicsLayer {
                                            alpha = if (isDraggingThis) 0.35f else 1f
                                            scaleX = dropScale
                                            scaleY = dropScale
                                        }
                                        .clip(RoundedCornerShape(16.dp))
                                        .then(
                                            when {
                                                isDropTarget -> Modifier.border(
                                                    width = 3.dp,
                                                    color = MaterialTheme.colorScheme.primary,
                                                    shape = RoundedCornerShape(16.dp),
                                                )
                                                isSelected -> Modifier.border(
                                                    width = 2.5.dp,
                                                    color = MaterialTheme.colorScheme.primary,
                                                    shape = RoundedCornerShape(16.dp),
                                                )
                                                else -> Modifier
                                            },
                                        )
                                        .background(MaterialTheme.colorScheme.surface)
                                        .onGloballyPositioned { coords ->
                                            cardBounds[member.memberKey] = coords.boundsInRoot()
                                        }
                                        .then(dragMod)
                                        .combinedClickable(
                                            onClick = {
                                                when {
                                                    isSubGroupSelectMode -> {
                                                        selectedMemberKeys = if (member.memberKey in selectedMemberKeys) {
                                                            selectedMemberKeys - member.memberKey
                                                        } else {
                                                            selectedMemberKeys + member.memberKey
                                                        }
                                                    }
                                                    removingMode -> onRemoveMembers(setOf(member.memberKey))
                                                    else -> onOpenMemberAlbum(member)
                                                }
                                            },
                                            onLongClick = {},
                                        ),
                                ) {
                                    if (member.coverUri != null) {
                                        val req = rememberThumbnailRequest(
                                            context = context,
                                            contentUri = member.coverUri,
                                            targetSizePx = ThumbnailRequests.ALBUM_COVER_PX,
                                        )
                                        AsyncImage(
                                            model = req,
                                            contentDescription = member.title,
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
                                            imageVector = if (member.isCustom) {
                                                Icons.Rounded.CollectionsBookmark
                                            } else {
                                                Icons.Rounded.Folder
                                            },
                                            contentDescription = member.title,
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier
                                                .size(34.dp)
                                                .align(Alignment.Center),
                                        )
                                    }

                                    if (isSubGroupSelectMode) {
                                        Box(
                                            modifier = Modifier
                                                .align(Alignment.TopStart)
                                                .padding(7.dp)
                                                .size(24.dp)
                                                .clip(CircleShape)
                                                .background(
                                                    if (isSelected) {
                                                        MaterialTheme.colorScheme.primary
                                                    } else {
                                                        Color.Black.copy(alpha = 0.36f)
                                                    },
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
                                                    contentDescription = "Selected",
                                                    tint = Color.White,
                                                    modifier = Modifier.size(16.dp),
                                                )
                                            }
                                        }
                                    } else if (removingMode) {
                                        Surface(
                                            shape = CircleShape,
                                            color = MaterialTheme.colorScheme.error,
                                            modifier = Modifier
                                                .align(Alignment.TopEnd)
                                                .padding(6.dp)
                                                .size(24.dp),
                                        ) {
                                            Box(contentAlignment = Alignment.Center) {
                                                Icon(
                                                    imageVector = Icons.Rounded.Close,
                                                    contentDescription = "Remove from group",
                                                    tint = Color.White,
                                                    modifier = Modifier.size(15.dp),
                                                )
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
                                            text = member.title,
                                            fontSize = 13.sp,
                                            lineHeight = 16.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            color = Color.White,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            textAlign = TextAlign.Center,
                                        )
                                        Text(
                                            text = "${member.count}",
                                            fontSize = 11.sp,
                                            lineHeight = 13.sp,
                                            color = Color.White.copy(alpha = 0.85f),
                                            maxLines = 1,
                                        )
                                    }

                                    if (isDropTarget) {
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
                                                    text = if (draggedOption?.memberKey?.startsWith("group:") == true) {
                                                        "Add here"
                                                    } else {
                                                        "Sub-group"
                                                    },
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
                visible = isSubGroupSelectMode,
                enter = fadeIn(tween(180, easing = FastOutSlowInEasing)) +
                    slideInVertically(tween(200, easing = FastOutSlowInEasing)) { it / 2 },
                exit = fadeOut(tween(140, easing = FastOutSlowInEasing)) +
                    slideOutVertically(tween(160, easing = FastOutSlowInEasing)) { it / 2 },
                modifier = Modifier.align(Alignment.BottomCenter),
            ) {
                val chrome = LocalGalleryChromeColors.current
                Surface(
                    shape = RoundedCornerShape(32.dp),
                    color = chrome.pillBackground,
                    border = BorderStroke(1.dp, chrome.pillBorder),
                    shadowElevation = 12.dp,
                    modifier = Modifier
                        .padding(horizontal = 16.dp, vertical = 12.dp)
                        .widthIn(max = 360.dp)
                        .fillMaxWidth()
                        .height(64.dp),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 12.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Button(
                            onClick = { showNameSelectedSubGroupDialog = true },
                            enabled = selectedMemberKeys.isNotEmpty(),
                            shape = RoundedCornerShape(999.dp),
                            modifier = Modifier.weight(1f),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.FolderCopy,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                            )
                            Text(
                                text = "Create sub-group (${selectedMemberKeys.size})",
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.padding(start = 6.dp),
                            )
                        }
                        TextButton(
                            onClick = {
                                isSubGroupSelectMode = false
                                selectedMemberKeys = emptySet()
                            },
                        ) {
                            Text("Cancel")
                        }
                    }
                }
            }
        }
    }

    if (showAddSheet) {
        PickAlbumsForGroupSheet(
            groupName = group.name,
            candidateAlbums = availableCandidates,
            onDismiss = { showAddSheet = false },
            onAddSelected = { keys ->
                showAddSheet = false
                onAddMembers(keys)
            },
        )
    }

    if (showCreateSubGroupSheet) {
        CreateGroupSheet(
            availableAlbums = subGroupPickerCandidates,
            onDismiss = { showCreateSubGroupSheet = false },
            onCreateGroup = { name, chosenKeys ->
                showCreateSubGroupSheet = false
                onCreateSubGroup(name, chosenKeys)
            },
        )
    }

    if (showNameSelectedSubGroupDialog && selectedMemberKeys.isNotEmpty()) {
        val keys = selectedMemberKeys
        AlbumNameDialog(
            title = "Create sub-group",
            placeholder = "Sub-group name",
            subtitle = "Move ${keys.size} chosen ${if (keys.size == 1) "album" else "albums"} into a sub-group inside \"${group.name}\"",
            confirmLabel = "Create",
            isGroupDialog = true,
            onDismiss = { showNameSelectedSubGroupDialog = false },
            onConfirm = { subName ->
                showNameSelectedSubGroupDialog = false
                onCreateSubGroup(subName, keys)
                isSubGroupSelectMode = false
                selectedMemberKeys = emptySet()
            },
        )
    }

    pendingDropPair?.let { (firstOpt, secondOpt) ->
        AlbumNameDialog(
            title = "Create sub-group",
            placeholder = "Sub-group name",
            subtitle = "Group \"${firstOpt.title}\" & \"${secondOpt.title}\" inside \"${group.name}\"",
            confirmLabel = "Create",
            isGroupDialog = true,
            onDismiss = { pendingDropPair = null },
            onConfirm = { subName ->
                pendingDropPair = null
                onCreateSubGroup(subName, setOf(firstOpt.memberKey, secondOpt.memberKey))
            },
        )
    }

    if (showRenameDialog) {
        AlbumNameDialog(
            title = "Rename group",
            initialName = group.name,
            placeholder = "Group name",
            confirmLabel = "Save",
            isGroupDialog = true,
            onDismiss = { showRenameDialog = false },
            onConfirm = { newName ->
                showRenameDialog = false
                onRenameGroup(newName)
            },
        )
    }

    if (showUngroupConfirm) {
        AlertDialog(
            onDismissRequest = { showUngroupConfirm = false },
            title = { Text("Ungroup \"${group.name}\"?") },
            text = { Text("Albums and sub-groups inside will stay safe and move up one level.") },
            confirmButton = {
                TextButton(
                    onClick = {
                        showUngroupConfirm = false
                        onDeleteGroup()
                    },
                ) {
                    Text("Ungroup", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { showUngroupConfirm = false }) {
                    Text("Cancel")
                }
            },
        )
    }
}
