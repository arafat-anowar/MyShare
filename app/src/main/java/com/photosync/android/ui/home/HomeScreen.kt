package com.photosync.android.ui.home

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.QrCodeScanner
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.photosync.android.data.SyncMediaEntity
import com.photosync.android.permissions.MediaAccessLevel
import com.photosync.android.ui.components.PcConnectionStatus
import com.photosync.android.ui.components.PcStatusChip
import com.photosync.android.ui.components.SyncThreadBar
import com.photosync.android.ui.theme.LocalSyncStatusColors
import com.photosync.android.ui.theme.PhotoSyncTheme

/**
 * Photos home screen featuring the top bar, signature sync thread, status banners,
 * and 2-5 column pinchable photo grid with long-press multi-select.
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
    modifier: Modifier = Modifier,
) {
    var columnCount by rememberSaveable { mutableIntStateOf(PhotoGridConfig.DEFAULT_COLUMNS) }
    var selectedIds by rememberSaveable { mutableStateOf(emptySet<Long>()) }
    val isSelectionMode = selectedIds.isNotEmpty()

    Column(
        modifier = modifier.fillMaxSize(),
    ) {
        if (isSelectionMode) {
            SelectionTopBar(
                selectedCount = selectedIds.size,
                onClearSelection = { selectedIds = emptySet() },
                onSyncSelected = {
                    onSyncSelectedClick(selectedIds)
                    selectedIds = emptySet()
                },
            )
        } else {
            HomeTopBar(
                pcStatus = state.pcStatus,
                onStatusClick = onStatusClick,
            )
        }

        SyncThreadBar(
            visible = state.isSyncThreadVisible,
            progress = state.syncThreadProgress,
        )

        if (state.mediaAccessLevel == MediaAccessLevel.PartialSelected) {
            NoticeBanner(
                icon = Icons.Rounded.WarningAmber,
                tint = LocalSyncStatusColors.current.pending,
                message = "Only selected photos are accessible. Allow full access to back up all photos.",
                actionLabel = "Allow all",
                onAction = onOpenSettingsClick,
            )
        }

        if (state.mediaItems.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 16.dp),
                contentAlignment = Alignment.Center,
            ) {
                when (state.bodyState) {
                    HomeBodyState.NoPermission -> HomeStateCard(
                        icon = Icons.Rounded.Lock,
                        message = "Allow photo access to back up.",
                        actionLabel = "Open settings",
                        onAction = onRequestMediaPermissionClick,
                    )
                    HomeBodyState.NotPaired -> HomeStateCard(
                        icon = Icons.Rounded.QrCodeScanner,
                        message = "Pair your PC to start backing up.",
                        actionLabel = "Scan QR",
                        onAction = onScanQrClick,
                    )
                    HomeBodyState.PcOffline -> HomeStateCard(
                        icon = Icons.Rounded.CloudOff,
                        message = "Can't find your PC. Check that both are on the same Wi-Fi.",
                        actionLabel = "Retry",
                        onAction = onRetryClick,
                    )
                    HomeBodyState.Empty, HomeBodyState.Ready -> HomeStateCard(
                        icon = Icons.Rounded.PhotoLibrary,
                        message = "Photos you take will appear here.",
                        actionLabel = null,
                        onAction = null,
                    )
                }
            }
        } else {
            when (state.bodyState) {
                HomeBodyState.NotPaired -> NoticeBanner(
                    icon = Icons.Rounded.QrCodeScanner,
                    tint = MaterialTheme.colorScheme.primary,
                    message = "Pair your PC to start backing up.",
                    actionLabel = "Scan QR",
                    onAction = onScanQrClick,
                )
                HomeBodyState.PcOffline -> NoticeBanner(
                    icon = Icons.Rounded.CloudOff,
                    tint = LocalSyncStatusColors.current.pending,
                    message = "Can't find your PC. Check that both are on the same Wi-Fi.",
                    actionLabel = "Retry",
                    onAction = onRetryClick,
                )
                else -> Unit
            }

            val dateGroups = remember(state.mediaItems) {
                DateGrouping.groupByDate(state.mediaItems)
            }

            LazyVerticalGrid(
                columns = GridCells.Fixed(columnCount),
                contentPadding = PaddingValues(2.dp),
                horizontalArrangement = Arrangement.spacedBy(2.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp),
                modifier = Modifier
                    .fillMaxSize()
                    .pinchToResizeColumns(
                        currentColumns = columnCount,
                        onColumnsChange = { columnCount = it },
                    ),
            ) {
                dateGroups.forEach { group ->
                    stickyHeader(key = "date_${group.date}") {
                        DateSectionHeader(
                            title = group.title,
                            syncedCount = group.syncedCount,
                            totalCount = group.totalCount,
                        )
                    }
                    items(
                        items = group.items,
                        key = { it.mediaStoreId },
                    ) { item ->
                        val isSelected = item.mediaStoreId in selectedIds
                        PhotoGridItemCell(
                            item = item,
                            isSelectionMode = isSelectionMode,
                            isSelected = isSelected,
                            onClick = {
                                if (isSelectionMode) {
                                    selectedIds = if (isSelected) {
                                        selectedIds - item.mediaStoreId
                                    } else {
                                        selectedIds + item.mediaStoreId
                                    }
                                } else {
                                    onPhotoClick(item)
                                }
                            },
                            onLongClick = {
                                selectedIds = if (isSelected) {
                                    selectedIds - item.mediaStoreId
                                } else {
                                    selectedIds + item.mediaStoreId
                                }
                            },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun DateSectionHeader(
    title: String,
    syncedCount: Int,
    totalCount: Int,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.background.copy(alpha = 0.94f))
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onBackground,
        )
        Text(
            text = if (syncedCount > 0) "$syncedCount synced" else "$totalCount items",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun SelectionTopBar(
    selectedCount: Int,
    onClearSelection: () -> Unit,
    onSyncSelected: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 8.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onClearSelection) {
                Icon(
                    imageVector = Icons.Rounded.Close,
                    contentDescription = "Clear selection",
                )
            }
            Text(
                text = "$selectedCount selected",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onBackground,
            )
        }
        TextButton(
            onClick = onSyncSelected,
            modifier = Modifier.defaultMinSize(minHeight = 48.dp),
        ) {
            Icon(
                imageVector = Icons.Rounded.Sync,
                contentDescription = null,
                modifier = Modifier.size(18.dp),
            )
            Text(
                text = "Sync now",
                modifier = Modifier.padding(start = 6.dp),
            )
        }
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
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surface,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 6.dp),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = tint,
                modifier = Modifier.size(20.dp),
            )
            Text(
                text = message,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.weight(1f),
            )
            TextButton(
                onClick = onAction,
                modifier = Modifier.defaultMinSize(minHeight = 48.dp),
            ) {
                Text(actionLabel)
            }
        }
    }
}

@Composable
private fun HomeTopBar(
    pcStatus: PcConnectionStatus,
    onStatusClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(
            text = "PhotoSync",
            style = MaterialTheme.typography.headlineSmall,
            color = MaterialTheme.colorScheme.onBackground,
        )
        PcStatusChip(
            status = pcStatus,
            onClick = onStatusClick,
        )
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
        shape = RoundedCornerShape(12.dp),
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
                    shape = RoundedCornerShape(12.dp),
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

@Preview(name = "Home Not Paired Dark")
@Composable
private fun HomeScreenNotPairedDarkPreview() {
    PhotoSyncTheme(darkTheme = true) {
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
