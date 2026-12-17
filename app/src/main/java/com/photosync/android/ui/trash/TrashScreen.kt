package com.photosync.android.ui.trash

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.RestoreFromTrash
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.photosync.android.data.SyncMediaEntity
import com.photosync.android.data.TrashRetentionPolicy
import com.photosync.android.ui.theme.LocalGalleryChromeColors
import com.photosync.android.ui.theme.PhotoSyncTheme

/**
 * Local Trash view with 30-day retention badges, multi-select restore,
 * and permanent local-only deletion.
 */
@Composable
fun TrashScreen(
    trashedItems: List<SyncMediaEntity>,
    onBackClick: () -> Unit,
    onRestoreItems: (Set<Long>) -> Unit,
    onDeleteForeverItems: (List<SyncMediaEntity>) -> Unit,
    modifier: Modifier = Modifier,
) {
    var selectedIds by rememberSaveable { mutableStateOf(emptySet<Long>()) }
    var pendingDeleteTargets by remember { mutableStateOf<List<SyncMediaEntity>?>(null) }
    val nowMillis = remember(trashedItems.size) { System.currentTimeMillis() }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(
                        onClick = {
                            if (selectedIds.isNotEmpty()) {
                                selectedIds = emptySet()
                            } else {
                                onBackClick()
                            }
                        },
                    ) {
                        Icon(
                            imageVector = if (selectedIds.isNotEmpty()) {
                                Icons.Rounded.Close
                            } else {
                                Icons.AutoMirrored.Rounded.KeyboardArrowLeft
                            },
                            contentDescription = "Back",
                        )
                    }
                    Column {
                        Text(
                            text = if (selectedIds.isNotEmpty()) {
                                "${selectedIds.size} selected"
                            } else {
                                "Trash"
                            },
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onBackground,
                        )
                        if (selectedIds.isEmpty()) {
                            Text(
                                text = "${trashedItems.size} items",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }

                if (trashedItems.isNotEmpty() && selectedIds.isEmpty()) {
                    TextButton(
                        onClick = { pendingDeleteTargets = trashedItems },
                    ) {
                        Text("Empty", color = MaterialTheme.colorScheme.error)
                    }
                }
            }
        },
        bottomBar = {
            if (selectedIds.isNotEmpty()) {
                val chrome = LocalGalleryChromeColors.current
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .padding(horizontal = 28.dp, vertical = 12.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Surface(
                        shape = RoundedCornerShape(28.dp),
                        color = chrome.pillBackground,
                        border = BorderStroke(1.dp, chrome.pillBorder),
                        shadowElevation = 10.dp,
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 20.dp, vertical = 6.dp),
                            horizontalArrangement = Arrangement.spacedBy(24.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            TextButton(
                                onClick = {
                                    onRestoreItems(selectedIds)
                                    selectedIds = emptySet()
                                },
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.RestoreFromTrash,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp),
                                )
                                Text("Restore", modifier = Modifier.padding(start = 6.dp))
                            }
                            TextButton(
                                onClick = {
                                    pendingDeleteTargets = trashedItems.filter { it.mediaStoreId in selectedIds }
                                },
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Delete,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.error,
                                    modifier = Modifier.size(18.dp),
                                )
                                Text(
                                    text = "Delete",
                                    color = MaterialTheme.colorScheme.error,
                                    modifier = Modifier.padding(start = 6.dp),
                                )
                            }
                        }
                    }
                }
            }
        },
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
        ) {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surface,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 6.dp),
            ) {
                Text(
                    text = "Items stay in Trash for 30 days. Deleting from your phone never deletes copies backed up to your PC.",
                    fontSize = 12.sp,
                    lineHeight = 16.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                )
            }

            if (trashedItems.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(24.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.DeleteOutline,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(40.dp),
                        )
                        Text(
                            text = "Trash is empty",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onBackground,
                        )
                        Text(
                            text = "Deleted photos appear here for 30 days before permanent removal.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                        )
                    }
                }
            } else {
                LazyVerticalGrid(
                    columns = GridCells.Fixed(4),
                    contentPadding = PaddingValues(2.dp),
                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                    modifier = Modifier.fillMaxSize(),
                ) {
                    items(
                        items = trashedItems,
                        key = { it.mediaStoreId },
                        contentType = { if (it.isVideo) "video_trash" else "photo_trash" },
                    ) { item ->
                        val isSelected = item.mediaStoreId in selectedIds
                        val daysLeft = item.trashedAtMillis?.let {
                            TrashRetentionPolicy.daysRemaining(it, nowMillis)
                        } ?: TrashRetentionPolicy.RETENTION_DAYS.toInt()

                        TrashedThumbCell(
                            item = item,
                            daysLeft = daysLeft,
                            isSelected = isSelected,
                            onClick = {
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

    pendingDeleteTargets?.let { targets ->
        AlertDialog(
            onDismissRequest = { pendingDeleteTargets = null },
            title = { Text("Delete ${targets.size} item(s) permanently?") },
            text = {
                Text("This permanently deletes the local file from your phone. Any copy backed up to your PC stays untouched.")
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        pendingDeleteTargets = null
                        selectedIds = emptySet()
                        onDeleteForeverItems(targets)
                    },
                ) {
                    Text("Delete forever", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingDeleteTargets = null }) {
                    Text("Cancel")
                }
            },
        )
    }
}

@Composable
private fun TrashedThumbCell(
    item: SyncMediaEntity,
    daysLeft: Int,
    isSelected: Boolean,
    onClick: () -> Unit,
) {
    Box(
        modifier = Modifier
            .aspectRatio(1f)
            .background(MaterialTheme.colorScheme.surface)
            .clickable(onClick = onClick),
    ) {
        AsyncImage(
            model = item.contentUri,
            contentDescription = item.displayName,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize(),
        )
        if (isSelected) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.28f)),
            )
            Box(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(4.dp)
                    .size(22.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primary),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Rounded.CheckCircle,
                    contentDescription = "Selected",
                    tint = Color.White,
                    modifier = Modifier.size(16.dp),
                )
            }
        }

        Surface(
            shape = RoundedCornerShape(6.dp),
            color = Color.Black.copy(alpha = 0.62f),
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(4.dp),
        ) {
            Text(
                text = "${daysLeft}d",
                fontSize = 10.sp,
                fontWeight = FontWeight.SemiBold,
                color = Color.White,
                modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp),
            )
        }
    }
}

@Preview(name = "Trash Empty Light")
@Composable
private fun TrashScreenEmptyPreview() {
    PhotoSyncTheme(darkTheme = false) {
        TrashScreen(
            trashedItems = emptyList(),
            onBackClick = {},
            onRestoreItems = {},
            onDeleteForeverItems = {},
        )
    }
}
