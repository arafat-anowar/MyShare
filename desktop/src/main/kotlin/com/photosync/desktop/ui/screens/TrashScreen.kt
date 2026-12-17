package com.photosync.desktop.ui.screens

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.photosync.desktop.data.SafeTrashManager
import com.photosync.desktop.data.TrashedMediaItem
import com.photosync.desktop.ui.components.PhotoSyncIcons
import com.photosync.desktop.ui.components.ThumbnailBitmapLoader
import com.photosync.desktop.ui.theme.PhotoSyncSpacing
import com.photosync.shared.design.PhotoSyncRadiusTokens

@Composable
fun TrashScreen(
    trashedItems: List<TrashedMediaItem>,
    thumbnailLoader: ThumbnailBitmapLoader,
    onRestoreItems: (Set<String>) -> Unit,
    onDeleteForever: (Set<String>) -> Unit,
    onEmptyTrash: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var pendingPermanentDeleteIds by remember { mutableStateOf<Set<String>?>(null) }
    var confirmEmptyTrash by remember { mutableStateOf(false) }

    Column(modifier = modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = PhotoSyncSpacing.xl, vertical = PhotoSyncSpacing.lg),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Column {
                Text(
                    text = "Trash",
                    style = MaterialTheme.typography.headlineSmall,
                )
                Text(
                    text = if (trashedItems.size == 1) "1 item" else "${trashedItems.size} items",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            if (trashedItems.isNotEmpty()) {
                Row(horizontalArrangement = Arrangement.spacedBy(PhotoSyncSpacing.sm)) {
                    OutlinedButton(
                        onClick = { onRestoreItems(trashedItems.map { it.item.record.id }.toSet()) },
                    ) {
                        Text("Restore all")
                    }
                    OutlinedButton(
                        onClick = { confirmEmptyTrash = true },
                    ) {
                        Text("Empty Trash", color = MaterialTheme.colorScheme.error)
                    }
                }
            }
        }

        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = PhotoSyncSpacing.xl)
                .clip(RoundedCornerShape(PhotoSyncRadiusTokens.CARD.dp))
                .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(PhotoSyncRadiusTokens.CARD.dp)),
            color = MaterialTheme.colorScheme.surface,
        ) {
            Text(
                text = "Safe PC Trash: photos stay here for ${SafeTrashManager.RETENTION_DAYS} days before permanent removal on this PC. Deleting on PC never deletes originals on your phone.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(PhotoSyncSpacing.md),
            )
        }

        if (trashedItems.isEmpty()) {
            Column(
                modifier = Modifier.weight(1f).fillMaxWidth().padding(PhotoSyncSpacing.xl),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Icon(
                    imageVector = PhotoSyncIcons.Trash,
                    contentDescription = "Trash",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(32.dp),
                )
                Spacer(modifier = Modifier.height(PhotoSyncSpacing.md))
                Text(
                    text = "Trash is empty",
                    style = MaterialTheme.typography.titleMedium,
                )
                Spacer(modifier = Modifier.height(PhotoSyncSpacing.xs))
                Text(
                    text = "Moved photos appear here for 30 days before permanent PC removal.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        } else {
            LazyVerticalGrid(
                columns = GridCells.Adaptive(minSize = 200.dp),
                modifier = Modifier.weight(1f).fillMaxWidth(),
                contentPadding = PaddingValues(PhotoSyncSpacing.xl),
                horizontalArrangement = Arrangement.spacedBy(PhotoSyncSpacing.lg),
                verticalArrangement = Arrangement.spacedBy(PhotoSyncSpacing.lg),
            ) {
                items(items = trashedItems, key = { it.item.record.id }) { trashed ->
                    TrashItemCard(
                        trashed = trashed,
                        thumbnailLoader = thumbnailLoader,
                        onRestore = { onRestoreItems(setOf(trashed.item.record.id)) },
                        onDeleteForever = { pendingPermanentDeleteIds = setOf(trashed.item.record.id) },
                    )
                }
            }
        }
    }

    val confirmIds = pendingPermanentDeleteIds
    if (confirmIds != null) {
        AlertDialog(
            onDismissRequest = { pendingPermanentDeleteIds = null },
            title = { Text("Delete permanently from PC?") },
            text = {
                Text(
                    "This removes the backed-up file from this PC immediately. Files on your phone are never touched.",
                    style = MaterialTheme.typography.bodyMedium,
                )
            },
            confirmButton = {
                Button(
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                    onClick = {
                        onDeleteForever(confirmIds)
                        pendingPermanentDeleteIds = null
                    },
                ) {
                    Text("Delete forever")
                }
            },
            dismissButton = {
                OutlinedButton(onClick = { pendingPermanentDeleteIds = null }) {
                    Text("Cancel")
                }
            },
        )
    }

    if (confirmEmptyTrash) {
        AlertDialog(
            onDismissRequest = { confirmEmptyTrash = false },
            title = { Text("Empty PC Trash?") },
            text = {
                Text(
                    "All ${trashedItems.size} trashed items will be permanently removed from this PC. Your phones will not be affected.",
                    style = MaterialTheme.typography.bodyMedium,
                )
            },
            confirmButton = {
                Button(
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                    onClick = {
                        onEmptyTrash()
                        confirmEmptyTrash = false
                    },
                ) {
                    Text("Empty Trash")
                }
            },
            dismissButton = {
                OutlinedButton(onClick = { confirmEmptyTrash = false }) {
                    Text("Cancel")
                }
            },
        )
    }
}

@Composable
private fun TrashItemCard(
    trashed: TrashedMediaItem,
    thumbnailLoader: ThumbnailBitmapLoader,
    onRestore: () -> Unit,
    onDeleteForever: () -> Unit,
) {
    val item = trashed.item
    val daysLeft = SafeTrashManager.daysRemaining(trashed.trashedAtMillis)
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

    val shape = RoundedCornerShape(PhotoSyncRadiusTokens.CARD.dp)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(MaterialTheme.colorScheme.surface)
            .border(1.dp, MaterialTheme.colorScheme.outline, shape)
            .padding(PhotoSyncSpacing.sm),
        verticalArrangement = Arrangement.spacedBy(PhotoSyncSpacing.xs),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(1.2f)
                .clip(RoundedCornerShape(PhotoSyncRadiusTokens.THUMBNAIL.dp))
                .background(MaterialTheme.colorScheme.background),
            contentAlignment = Alignment.Center,
        ) {
            val loaded = bitmap
            if (loaded != null) {
                Image(
                    bitmap = loaded,
                    contentDescription = item.record.fileName,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            } else {
                Icon(
                    imageVector = PhotoSyncIcons.Photos,
                    contentDescription = item.record.fileName,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(32.dp),
                )
            }
        }

        Text(
            text = item.record.fileName,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            text = if (daysLeft == 1) "1 day left" else "$daysLeft days left",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            TextButton(onClick = onRestore) {
                Text("Restore")
            }
            TextButton(onClick = onDeleteForever) {
                Text("Delete", color = MaterialTheme.colorScheme.error)
            }
        }
    }
}
