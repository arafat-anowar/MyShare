package com.photosync.android.ui.albums

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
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
import com.photosync.android.data.SyncMediaEntity
import com.photosync.android.media.MediaShareHelper
import com.photosync.android.ui.home.PhotoGridConfig
import com.photosync.android.ui.home.PhotoGridItemCell
import com.photosync.android.ui.home.lazyGridDragToSelect
import com.photosync.android.ui.home.pinchToResizeColumns

/**
 * Detail view displaying media inside a single device album with a backup toggle
 * and multi-select / drag-to-select support.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AlbumDetailScreen(
    albumName: String,
    items: List<SyncMediaEntity>,
    backupEnabled: Boolean,
    showBackupToggle: Boolean = true,
    onBackClick: () -> Unit,
    onToggleBackup: (Boolean) -> Unit,
    onPhotoClick: (SyncMediaEntity) -> Unit,
    modifier: Modifier = Modifier,
) {
    var columnCount by rememberSaveable { mutableIntStateOf(PhotoGridConfig.DEFAULT_COLUMNS) }
    var selectedIds by rememberSaveable { mutableStateOf(emptySet<Long>()) }
    val isSelectionMode = selectedIds.isNotEmpty()
    val context = LocalContext.current

    BackHandler(enabled = isSelectionMode) {
        selectedIds = emptySet()
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            if (isSelectionMode) {
                val allSelected = items.isNotEmpty() && items.all { it.mediaStoreId in selectedIds }
                TopAppBar(
                    title = { Text("${selectedIds.size} selected") },
                    navigationIcon = {
                        IconButton(onClick = { selectedIds = emptySet() }) {
                            Icon(Icons.Rounded.Close, contentDescription = "Clear selection")
                        }
                    },
                    actions = {
                        TextButton(
                            onClick = {
                                selectedIds = if (allSelected) {
                                    emptySet()
                                } else {
                                    items.mapTo(HashSet(items.size)) { it.mediaStoreId }
                                }
                            },
                        ) {
                            Text(if (allSelected) "Deselect all" else "Select all")
                        }
                        IconButton(
                            onClick = {
                                val chosen = items.filter { it.mediaStoreId in selectedIds }
                                if (chosen.isNotEmpty()) {
                                    MediaShareHelper.shareMediaItems(context, chosen)
                                }
                                selectedIds = emptySet()
                            },
                        ) {
                            Icon(Icons.Rounded.Share, contentDescription = "Share selected")
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.background,
                        titleContentColor = MaterialTheme.colorScheme.onBackground,
                        navigationIconContentColor = MaterialTheme.colorScheme.onBackground,
                    ),
                )
            } else {
                TopAppBar(
                    title = {
                        Column {
                            Text(
                                text = albumName,
                                style = MaterialTheme.typography.titleMedium,
                            )
                            Text(
                                text = "${items.size} items",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    },
                    navigationIcon = {
                        IconButton(onClick = onBackClick) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                                contentDescription = "Back",
                            )
                        }
                    },
                    actions = {
                        if (showBackupToggle) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.padding(end = 12.dp),
                            ) {
                                Switch(
                                    checked = backupEnabled,
                                    onCheckedChange = onToggleBackup,
                                )
                            }
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.background,
                        titleContentColor = MaterialTheme.colorScheme.onBackground,
                        navigationIconContentColor = MaterialTheme.colorScheme.onBackground,
                    ),
                )
            }
        },
    ) { innerPadding ->
        if (items.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .padding(24.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = "No items in $albumName.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        } else {
            val gridState = rememberLazyGridState()
            val orderedKeys = remember(items) { items.map { it.mediaStoreId } }
            LazyVerticalGrid(
                state = gridState,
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
                        gridState = gridState,
                        orderedSelectableKeys = orderedKeys,
                        selectedKeys = selectedIds,
                        isSelectionMode = isSelectionMode,
                        enableHorizontalQuickSwipe = true,
                        startContentPadding = 2.dp,
                        onSelectedKeysChange = { selectedIds = it },
                    ),
            ) {
                items(
                    items = items,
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
}
