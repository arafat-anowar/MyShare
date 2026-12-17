package com.photosync.desktop.ui.screens

import androidx.compose.foundation.Image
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
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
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
import com.photosync.desktop.data.CustomAlbumRecord
import com.photosync.desktop.data.LibraryMediaItem
import com.photosync.desktop.ui.components.PhotoSyncIcons
import com.photosync.desktop.ui.components.ThumbnailBitmapLoader
import com.photosync.desktop.ui.theme.PhotoSyncSpacing
import com.photosync.shared.design.PhotoSyncRadiusTokens

data class AlbumSummary(
    val name: String,
    val coverItem: LibraryMediaItem,
    val items: List<LibraryMediaItem>,
)

enum class AlbumKind(val badge: String) {
    FAVORITES("Smart"),
    CUSTOM("Custom"),
    DEVICE("Device"),
}

data class AlbumCardModel(
    val key: String,
    val name: String,
    val kind: AlbumKind,
    val items: List<LibraryMediaItem>,
    val customAlbumId: String? = null,
) {
    val coverItem: LibraryMediaItem?
        get() = items.firstOrNull()
}

object AlbumGrouping {
    const val DEFAULT_ALBUM_NAME = LibraryMediaItem.DEFAULT_ALBUM_NAME
    const val FAVORITES_KEY = "smart:favorites"

    fun groupByAlbum(items: List<LibraryMediaItem>): List<AlbumSummary> {
        if (items.isEmpty()) return emptyList()
        return items
            .groupBy { item -> item.resolvedAlbumName(DEFAULT_ALBUM_NAME) }
            .entries
            .map { (name, groupItems) ->
                val sorted = groupItems.sortedByDescending { it.effectiveTimestampMillis }
                AlbumSummary(
                    name = name,
                    coverItem = sorted.first(),
                    items = sorted,
                )
            }
            .sortedWith(
                compareByDescending<AlbumSummary> { it.items.size }
                    .thenBy { it.name.lowercase() },
            )
    }

    fun buildAllAlbumCards(
        mediaItems: List<LibraryMediaItem>,
        customAlbums: List<CustomAlbumRecord>,
    ): List<AlbumCardModel> {
        val result = mutableListOf<AlbumCardModel>()
        val itemsById = mediaItems.associateBy { it.record.id }
        val favorites = mediaItems
            .filter { it.isFavorite }
            .sortedByDescending { it.effectiveTimestampMillis }

        if (mediaItems.isNotEmpty() || favorites.isNotEmpty()) {
            result.add(
                AlbumCardModel(
                    key = FAVORITES_KEY,
                    name = "Favorites",
                    kind = AlbumKind.FAVORITES,
                    items = favorites,
                ),
            )
        }

        customAlbums.forEach { album ->
            val resolved = album.mediaIds
                .mapNotNull { itemsById[it] }
                .sortedByDescending { it.effectiveTimestampMillis }
            result.add(
                AlbumCardModel(
                    key = "custom:${album.id}",
                    name = album.name,
                    kind = AlbumKind.CUSTOM,
                    items = resolved,
                    customAlbumId = album.id,
                ),
            )
        }

        groupByAlbum(mediaItems).forEach { deviceAlbum ->
            result.add(
                AlbumCardModel(
                    key = "device:${deviceAlbum.name}",
                    name = deviceAlbum.name,
                    kind = AlbumKind.DEVICE,
                    items = deviceAlbum.items,
                ),
            )
        }
        return result
    }
}

@Composable
fun AlbumsScreen(
    mediaItems: List<LibraryMediaItem>,
    customAlbums: List<CustomAlbumRecord> = emptyList(),
    thumbnailLoader: ThumbnailBitmapLoader,
    thumbnailSizeDp: Float,
    onOpenItem: (item: LibraryMediaItem, scopeItems: List<LibraryMediaItem>) -> Unit,
    onShowInFolder: (LibraryMediaItem) -> Unit,
    onShowInfo: (item: LibraryMediaItem, scopeItems: List<LibraryMediaItem>) -> Unit,
    onToggleFavorite: ((LibraryMediaItem) -> Unit)? = null,
    onSetSelectionFavorite: ((Set<String>, Boolean) -> Unit)? = null,
    onCreateCustomAlbum: ((String) -> Unit)? = null,
    onRenameCustomAlbum: ((albumId: String, newName: String) -> Unit)? = null,
    onDeleteCustomAlbum: ((albumId: String) -> Unit)? = null,
    onAddSelectionToAlbum: ((albumId: String, mediaIds: Set<String>) -> Unit)? = null,
    onCreateAlbumWithSelection: ((albumName: String, mediaIds: Set<String>) -> Unit)? = null,
    onRemoveSelectionFromAlbum: ((albumId: String, mediaIds: Set<String>) -> Unit)? = null,
    onCopySelection: ((List<LibraryMediaItem>) -> Unit)? = null,
    onExportSelection: ((List<LibraryMediaItem>) -> Unit)? = null,
    onMoveSelectionToTrash: ((Set<String>) -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val albumCards = remember(mediaItems, customAlbums) {
        AlbumGrouping.buildAllAlbumCards(mediaItems, customAlbums)
    }
    var selectedAlbumKey by remember { mutableStateOf<String?>(null) }
    var albumSelection by remember { mutableStateOf(SelectionState()) }
    var showNewAlbumDialog by remember { mutableStateOf(false) }
    var newAlbumName by remember { mutableStateOf("") }
    var renamingAlbum by remember { mutableStateOf<AlbumCardModel?>(null) }
    var renameText by remember { mutableStateOf("") }
    var deletingAlbum by remember { mutableStateOf<AlbumCardModel?>(null) }

    val selectedAlbum = selectedAlbumKey?.let { key -> albumCards.firstOrNull { it.key == key } }
    if (selectedAlbum != null) {
        Column(modifier = modifier.fillMaxSize()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = PhotoSyncSpacing.xl, vertical = PhotoSyncSpacing.lg),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(PhotoSyncSpacing.md),
                ) {
                    OutlinedButton(
                        onClick = {
                            selectedAlbumKey = null
                            albumSelection = SelectionState()
                        },
                    ) {
                        Text("Back")
                    }
                    Column {
                        Text(
                            text = selectedAlbum.name,
                            style = MaterialTheme.typography.headlineSmall,
                        )
                        Text(
                            text = "${selectedAlbum.kind.badge} - ${
                                if (selectedAlbum.items.size == 1) "1 item" else "${selectedAlbum.items.size} items"
                            }",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }

                val customId = selectedAlbum.customAlbumId
                if (selectedAlbum.kind == AlbumKind.CUSTOM && customId != null) {
                    Row(horizontalArrangement = Arrangement.spacedBy(PhotoSyncSpacing.sm)) {
                        if (onRenameCustomAlbum != null) {
                            OutlinedButton(
                                onClick = {
                                    renamingAlbum = selectedAlbum
                                    renameText = selectedAlbum.name
                                },
                            ) {
                                Text("Rename")
                            }
                        }
                        if (onDeleteCustomAlbum != null) {
                            OutlinedButton(onClick = { deletingAlbum = selectedAlbum }) {
                                Text("Delete album")
                            }
                        }
                    }
                }
            }

            if (selectedAlbum.items.isEmpty()) {
                Box(
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = if (selectedAlbum.kind == AlbumKind.FAVORITES) {
                            "No favorite photos yet. Mark photos with the heart action in the viewer or grid."
                        } else {
                            "This custom album is empty. Select photos in Photos and choose \"Add to album\"."
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            } else {
                val customId = selectedAlbum.customAlbumId
                DesktopPhotoGrid(
                    items = selectedAlbum.items,
                    thumbnailSizeDp = thumbnailSizeDp,
                    thumbnailLoader = thumbnailLoader,
                    selectionState = albumSelection,
                    onSelectionChange = { albumSelection = it },
                    onOpenItem = { item -> onOpenItem(item, selectedAlbum.items) },
                    onShowInFolder = onShowInFolder,
                    onShowInfo = { item -> onShowInfo(item, selectedAlbum.items) },
                    onToggleFavorite = onToggleFavorite,
                    onSetSelectionFavorite = onSetSelectionFavorite,
                    customAlbums = customAlbums,
                    onAddSelectionToAlbum = onAddSelectionToAlbum,
                    onCreateAlbumWithSelection = onCreateAlbumWithSelection,
                    onRemoveSelectionFromAlbum = if (customId != null && onRemoveSelectionFromAlbum != null) {
                        { ids ->
                            onRemoveSelectionFromAlbum(customId, ids)
                            albumSelection = SelectionState()
                        }
                    } else {
                        null
                    },
                    onCopySelection = onCopySelection,
                    onExportSelection = onExportSelection,
                    onMoveSelectionToTrash = onMoveSelectionToTrash?.let { callback ->
                        { ids ->
                            callback(ids)
                            albumSelection = SelectionState()
                        }
                    },
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                )
            }
        }
    } else if (albumCards.isEmpty()) {
        Column(
            modifier = modifier
                .fillMaxSize()
                .padding(PhotoSyncSpacing.xl),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Icon(
                imageVector = PhotoSyncIcons.Albums,
                contentDescription = "Albums",
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(32.dp),
            )
            Spacer(modifier = Modifier.height(PhotoSyncSpacing.md))
            Text(
                text = "Albums",
                style = MaterialTheme.typography.headlineSmall,
            )
            Spacer(modifier = Modifier.height(PhotoSyncSpacing.xs))
            Text(
                text = "Synced device albums, Favorites, and custom albums will appear here.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (onCreateCustomAlbum != null) {
                Spacer(modifier = Modifier.height(PhotoSyncSpacing.lg))
                Button(
                    onClick = {
                        newAlbumName = ""
                        showNewAlbumDialog = true
                    },
                ) {
                    Text("+ New album")
                }
            }
        }
    } else {
        Column(modifier = modifier.fillMaxSize()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(
                        start = PhotoSyncSpacing.xl,
                        end = PhotoSyncSpacing.xl,
                        top = PhotoSyncSpacing.xl,
                        bottom = PhotoSyncSpacing.md,
                    ),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = "Albums",
                    style = MaterialTheme.typography.headlineSmall,
                )
                if (onCreateCustomAlbum != null) {
                    OutlinedButton(
                        onClick = {
                            newAlbumName = ""
                            showNewAlbumDialog = true
                        },
                    ) {
                        Text("+ New album")
                    }
                }
            }

            LazyVerticalGrid(
                columns = GridCells.Adaptive(minSize = 180.dp),
                modifier = Modifier.weight(1f).fillMaxWidth(),
                contentPadding = PaddingValues(
                    start = PhotoSyncSpacing.xl,
                    end = PhotoSyncSpacing.xl,
                    bottom = PhotoSyncSpacing.xl,
                ),
                horizontalArrangement = Arrangement.spacedBy(PhotoSyncSpacing.lg),
                verticalArrangement = Arrangement.spacedBy(PhotoSyncSpacing.lg),
            ) {
                items(items = albumCards, key = { it.key }) { album ->
                    AlbumCoverCard(
                        album = album,
                        thumbnailLoader = thumbnailLoader,
                        onClick = {
                            selectedAlbumKey = album.key
                            albumSelection = SelectionState()
                        },
                    )
                }
            }
        }
    }

    if (showNewAlbumDialog && onCreateCustomAlbum != null) {
        AlertDialog(
            onDismissRequest = { showNewAlbumDialog = false },
            title = { Text("New custom album") },
            text = {
                OutlinedTextField(
                    value = newAlbumName,
                    onValueChange = { newAlbumName = it },
                    label = { Text("Album name") },
                    singleLine = true,
                )
            },
            confirmButton = {
                Button(
                    enabled = newAlbumName.trim().isNotEmpty(),
                    onClick = {
                        onCreateCustomAlbum(newAlbumName.trim())
                        showNewAlbumDialog = false
                    },
                ) {
                    Text("Create")
                }
            },
            dismissButton = {
                OutlinedButton(onClick = { showNewAlbumDialog = false }) {
                    Text("Cancel")
                }
            },
        )
    }

    val targetRename = renamingAlbum
    if (targetRename != null && targetRename.customAlbumId != null && onRenameCustomAlbum != null) {
        AlertDialog(
            onDismissRequest = { renamingAlbum = null },
            title = { Text("Rename album") },
            text = {
                OutlinedTextField(
                    value = renameText,
                    onValueChange = { renameText = it },
                    label = { Text("Album name") },
                    singleLine = true,
                )
            },
            confirmButton = {
                Button(
                    enabled = renameText.trim().isNotEmpty(),
                    onClick = {
                        onRenameCustomAlbum(targetRename.customAlbumId, renameText.trim())
                        renamingAlbum = null
                    },
                ) {
                    Text("Save")
                }
            },
            dismissButton = {
                OutlinedButton(onClick = { renamingAlbum = null }) {
                    Text("Cancel")
                }
            },
        )
    }

    val targetDelete = deletingAlbum
    if (targetDelete != null && targetDelete.customAlbumId != null && onDeleteCustomAlbum != null) {
        AlertDialog(
            onDismissRequest = { deletingAlbum = null },
            title = { Text("Delete \"${targetDelete.name}\"?") },
            text = {
                Text(
                    "Removing this custom album will not delete your backed-up photos from the library or disk.",
                    style = MaterialTheme.typography.bodyMedium,
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        onDeleteCustomAlbum(targetDelete.customAlbumId)
                        deletingAlbum = null
                        selectedAlbumKey = null
                        albumSelection = SelectionState()
                    },
                ) {
                    Text("Delete album")
                }
            },
            dismissButton = {
                OutlinedButton(onClick = { deletingAlbum = null }) {
                    Text("Cancel")
                }
            },
        )
    }
}

@Composable
private fun AlbumCoverCard(
    album: AlbumCardModel,
    thumbnailLoader: ThumbnailBitmapLoader,
    onClick: () -> Unit,
) {
    val cover = album.coverItem
    val coverBitmap by produceState<ImageBitmap?>(
        initialValue = null,
        key1 = cover?.record?.id,
        key2 = cover?.record?.storedFilePath,
    ) {
        value = if (cover != null) {
            thumbnailLoader.loadThumbnail(
                mediaId = cover.record.id,
                storedFilePath = cover.record.storedFilePath,
                mimeType = cover.record.mimeType,
            )
        } else {
            null
        }
    }

    val cardShape = RoundedCornerShape(PhotoSyncRadiusTokens.CARD.dp)

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(cardShape)
            .clickable(onClick = onClick),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(1f)
                .clip(cardShape)
                .background(MaterialTheme.colorScheme.surface),
            contentAlignment = Alignment.Center,
        ) {
            val loaded = coverBitmap
            if (loaded != null) {
                Image(
                    bitmap = loaded,
                    contentDescription = album.name,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            } else {
                Icon(
                    imageVector = if (album.kind == AlbumKind.FAVORITES) {
                        PhotoSyncIcons.HeartFilled
                    } else {
                        PhotoSyncIcons.Albums
                    },
                    contentDescription = album.name,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(36.dp),
                )
            }
        }
        Spacer(modifier = Modifier.height(PhotoSyncSpacing.sm))
        Text(
            text = album.name,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onBackground,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            text = "${album.kind.badge} - ${if (album.items.size == 1) "1 item" else "${album.items.size} items"}",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}
