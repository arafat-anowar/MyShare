package com.photosync.android.ui.albums

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CreateNewFolder
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.photosync.android.data.CustomAlbumSummary
import com.photosync.android.data.SyncMediaEntity
import com.photosync.android.media.MediaShareHelper
import com.photosync.android.ui.home.PhotoGridConfig
import com.photosync.android.ui.home.PhotoGridItemCell
import com.photosync.android.ui.home.lazyGridDragToSelect
import com.photosync.android.ui.home.pinchToResizeColumns

/**
 * Detail view for a user-created virtual album with add, remove, rename, and delete actions.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CustomAlbumDetailScreen(
    album: CustomAlbumSummary,
    albumItems: List<SyncMediaEntity>,
    allLibraryItems: List<SyncMediaEntity>,
    onBackClick: () -> Unit,
    onPhotoClick: (SyncMediaEntity) -> Unit,
    onRenameAlbum: (String) -> Unit,
    onDeleteAlbum: () -> Unit,
    onAddItems: (Set<Long>) -> Unit,
    onRemoveItems: (Set<Long>) -> Unit,
    modifier: Modifier = Modifier,
) {
    var columnCount by rememberSaveable { mutableIntStateOf(PhotoGridConfig.DEFAULT_COLUMNS) }
    var selectedIds by rememberSaveable { mutableStateOf(emptySet<Long>()) }
    var showOverflowMenu by remember { mutableStateOf(false) }
    var showRenameDialog by remember { mutableStateOf(false) }
    var showDeleteConfirm by remember { mutableStateOf(false) }
    var showAddPhotosDialog by remember { mutableStateOf(false) }
    val context = LocalContext.current

    val isSelectionMode = selectedIds.isNotEmpty()
    val candidatesToAdd = remember(allLibraryItems, album.mediaIds) {
        allLibraryItems.filterNot { it.mediaStoreId in album.mediaIds }
    }

    BackHandler(enabled = isSelectionMode) {
        selectedIds = emptySet()
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            if (isSelectionMode) {
                TopAppBar(
                    title = { Text("${selectedIds.size} selected") },
                    navigationIcon = {
                        IconButton(onClick = { selectedIds = emptySet() }) {
                            Icon(Icons.Rounded.Close, contentDescription = "Clear selection")
                        }
                    },
                    actions = {
                        IconButton(
                            onClick = {
                                val chosen = albumItems.filter { it.mediaStoreId in selectedIds }
                                if (chosen.isNotEmpty()) {
                                    MediaShareHelper.shareMediaItems(context, chosen)
                                }
                                selectedIds = emptySet()
                            },
                        ) {
                            Icon(Icons.Rounded.Share, contentDescription = "Share selected")
                        }
                        TextButton(
                            onClick = {
                                onRemoveItems(selectedIds)
                                selectedIds = emptySet()
                            },
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.DeleteOutline,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                            )
                            Text("Remove", modifier = Modifier.padding(start = 4.dp))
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
                            Text(album.name, style = MaterialTheme.typography.titleMedium)
                            Text(
                                text = "${albumItems.size} items",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    },
                    navigationIcon = {
                        IconButton(onClick = onBackClick) {
                            Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                        }
                    },
                    actions = {
                        IconButton(onClick = { showAddPhotosDialog = true }) {
                            Icon(Icons.Rounded.Add, contentDescription = "Add photos")
                        }
                        Box {
                            IconButton(onClick = { showOverflowMenu = true }) {
                                Icon(Icons.Rounded.MoreVert, contentDescription = "Album options")
                            }
                            DropdownMenu(
                                expanded = showOverflowMenu,
                                onDismissRequest = { showOverflowMenu = false },
                            ) {
                                DropdownMenuItem(
                                    text = { Text("Rename album") },
                                    onClick = {
                                        showOverflowMenu = false
                                        showRenameDialog = true
                                    },
                                )
                                DropdownMenuItem(
                                    text = { Text("Delete album") },
                                    onClick = {
                                        showOverflowMenu = false
                                        showDeleteConfirm = true
                                    },
                                )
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
        if (albumItems.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .padding(24.dp),
                contentAlignment = Alignment.Center,
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.PhotoLibrary,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(36.dp),
                    )
                    Text(
                        text = "No photos in \"${album.name}\" yet.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Button(onClick = { showAddPhotosDialog = true }) {
                        Icon(Icons.Rounded.Add, contentDescription = null)
                        Text("Add photos", modifier = Modifier.padding(start = 6.dp))
                    }
                }
            }
        } else {
            val albumGridState = rememberLazyGridState()
            val orderedAlbumMediaKeys = remember(albumItems) {
                albumItems.map { it.mediaStoreId }
            }
            LazyVerticalGrid(
                state = albumGridState,
                columns = GridCells.Fixed(columnCount),
                contentPadding = PaddingValues(2.dp),
                horizontalArrangement = Arrangement.spacedBy(2.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp),
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .pinchToResizeColumns(
                        currentColumns = columnCount,
                        onColumnsChange = { columnCount = it },
                    )
                    .lazyGridDragToSelect(
                        gridState = albumGridState,
                        orderedSelectableKeys = orderedAlbumMediaKeys,
                        selectedKeys = selectedIds,
                        isSelectionMode = isSelectionMode,
                        enableHorizontalQuickSwipe = true,
                        startContentPadding = 2.dp,
                        onSelectedKeysChange = { selectedIds = it },
                    ),
            ) {
                items(
                    items = albumItems,
                    key = { it.mediaStoreId },
                    contentType = { if (it.isVideo) "video_cell" else "photo_cell" },
                ) { item ->
                    PhotoGridItemCell(
                        item = item,
                        isSelectionMode = isSelectionMode,
                        isSelectedProvider = { item.mediaStoreId in selectedIds },
                        onClick = {
                            if (isSelectionMode) {
                                selectedIds = if (item.mediaStoreId in selectedIds) {
                                    selectedIds - item.mediaStoreId
                                } else {
                                    selectedIds + item.mediaStoreId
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
    }

    if (showRenameDialog) {
        AlbumNameDialog(
            title = "Rename album",
            initialName = album.name,
            confirmLabel = "Save",
            onDismiss = { showRenameDialog = false },
            onConfirm = { newName ->
                showRenameDialog = false
                onRenameAlbum(newName)
            },
        )
    }

    if (showDeleteConfirm) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            title = { Text("Delete \"${album.name}\"?") },
            text = { Text("Your original photos and PC backups will not be deleted.") },
            confirmButton = {
                TextButton(
                    onClick = {
                        showDeleteConfirm = false
                        onDeleteAlbum()
                    },
                ) {
                    Text("Delete", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteConfirm = false }) {
                    Text("Cancel")
                }
            },
        )
    }

    if (showAddPhotosDialog) {
        PickPhotosToAddDialog(
            candidates = candidatesToAdd,
            onDismiss = { showAddPhotosDialog = false },
            onConfirm = { picked ->
                showAddPhotosDialog = false
                if (picked.isNotEmpty()) {
                    onAddItems(picked)
                }
            },
        )
    }
}

@Composable
fun AlbumNameDialog(
    title: String,
    initialName: String = "",
    confirmLabel: String = "Create",
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit,
) {
    var name by remember { mutableStateOf(initialName) }
    val valid = name.trim().isNotEmpty()
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                placeholder = { Text("Album name") },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth(),
            )
        },
        confirmButton = {
            TextButton(
                enabled = valid,
                onClick = { onConfirm(name.trim()) },
            ) {
                Text(confirmLabel)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        },
    )
}

@Composable
fun AddToAlbumPickerDialog(
    customAlbums: List<CustomAlbumSummary>,
    onDismiss: () -> Unit,
    onSelectExisting: (Long) -> Unit,
    onCreateNewAlbum: (String) -> Unit,
) {
    var showCreateInput by remember { mutableStateOf(false) }

    if (showCreateInput) {
        AlbumNameDialog(
            title = "New album",
            confirmLabel = "Create & Add",
            onDismiss = { showCreateInput = false },
            onConfirm = onCreateNewAlbum,
        )
        return
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Add to album") },
        text = {
            LazyColumn(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                item {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { showCreateInput = true }
                            .padding(vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.CreateNewFolder,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                        )
                        Text(
                            text = "Create new album",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                    if (customAlbums.isNotEmpty()) {
                        HorizontalDivider()
                    }
                }
                items(customAlbums, key = { it.albumId }) { album ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onSelectExisting(album.albumId) }
                            .padding(vertical = 12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = album.name,
                            style = MaterialTheme.typography.bodyLarge,
                        )
                        Text(
                            text = "${album.itemCount}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        },
    )
}

@Composable
private fun PickPhotosToAddDialog(
    candidates: List<SyncMediaEntity>,
    onDismiss: () -> Unit,
    onConfirm: (Set<Long>) -> Unit,
) {
    var picked by remember { mutableStateOf(emptySet<Long>()) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Select photos (${picked.size})") },
        text = {
            if (candidates.isEmpty()) {
                Text("All photos are already in this album.")
            } else {
                val pickerGridState = rememberLazyGridState()
                val orderedCandidateKeys = remember(candidates) {
                    candidates.map { it.mediaStoreId }
                }
                LazyVerticalGrid(
                    state = pickerGridState,
                    columns = GridCells.Fixed(3),
                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(340.dp)
                        .lazyGridDragToSelect(
                            gridState = pickerGridState,
                            orderedSelectableKeys = orderedCandidateKeys,
                            selectedKeys = picked,
                            isSelectionMode = true,
                            enableHorizontalQuickSwipe = true,
                            onSelectedKeysChange = { picked = it },
                        ),
                ) {
                    items(candidates, key = { it.mediaStoreId }) { item ->
                        val isSelected = item.mediaStoreId in picked
                        PhotoGridItemCell(
                            item = item,
                            isSelectionMode = true,
                            isSelected = isSelected,
                            onClick = {
                                picked = if (isSelected) {
                                    picked - item.mediaStoreId
                                } else {
                                    picked + item.mediaStoreId
                                }
                            },
                            onLongClick = {},
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = picked.isNotEmpty(),
                onClick = { onConfirm(picked) },
            ) {
                Text("Add (${picked.size})")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        },
    )
}
