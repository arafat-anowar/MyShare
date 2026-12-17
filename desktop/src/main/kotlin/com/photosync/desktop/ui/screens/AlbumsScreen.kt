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
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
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

object AlbumGrouping {
    const val DEFAULT_ALBUM_NAME = "Other"

    fun groupByAlbum(items: List<LibraryMediaItem>): List<AlbumSummary> {
        if (items.isEmpty()) return emptyList()
        return items
            .groupBy { item -> item.albumName?.trim()?.takeIf { it.isNotEmpty() } ?: DEFAULT_ALBUM_NAME }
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
}

@Composable
fun AlbumsScreen(
    mediaItems: List<LibraryMediaItem>,
    thumbnailLoader: ThumbnailBitmapLoader,
    thumbnailSizeDp: Float,
    onOpenItem: (item: LibraryMediaItem, scopeItems: List<LibraryMediaItem>) -> Unit,
    onShowInFolder: (LibraryMediaItem) -> Unit,
    onShowInfo: (item: LibraryMediaItem, scopeItems: List<LibraryMediaItem>) -> Unit,
    modifier: Modifier = Modifier,
) {
    val albums = remember(mediaItems) { AlbumGrouping.groupByAlbum(mediaItems) }
    var selectedAlbumName by remember { mutableStateOf<String?>(null) }
    var albumSelection by remember { mutableStateOf(SelectionState()) }

    val selectedAlbum = selectedAlbumName?.let { name -> albums.firstOrNull { it.name == name } }
    if (selectedAlbum != null) {
        Column(modifier = modifier.fillMaxSize()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = PhotoSyncSpacing.xl, vertical = PhotoSyncSpacing.lg),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(PhotoSyncSpacing.md),
            ) {
                OutlinedButton(
                    onClick = {
                        selectedAlbumName = null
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
                        text = if (selectedAlbum.items.size == 1) "1 item" else "${selectedAlbum.items.size} items",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            DesktopPhotoGrid(
                items = selectedAlbum.items,
                thumbnailSizeDp = thumbnailSizeDp,
                thumbnailLoader = thumbnailLoader,
                selectionState = albumSelection,
                onSelectionChange = { albumSelection = it },
                onOpenItem = { item -> onOpenItem(item, selectedAlbum.items) },
                onShowInFolder = onShowInFolder,
                onShowInfo = { item -> onShowInfo(item, selectedAlbum.items) },
                modifier = Modifier.weight(1f).fillMaxWidth(),
            )
        }
        return
    }

    if (albums.isEmpty()) {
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
                text = "Synced device albums will appear here.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        return
    }

    Column(modifier = modifier.fillMaxSize()) {
        Text(
            text = "Albums",
            style = MaterialTheme.typography.headlineSmall,
            modifier = Modifier.padding(
                start = PhotoSyncSpacing.xl,
                end = PhotoSyncSpacing.xl,
                top = PhotoSyncSpacing.xl,
                bottom = PhotoSyncSpacing.md,
            ),
        )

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
            items(items = albums, key = { it.name }) { album ->
                AlbumCoverCard(
                    album = album,
                    thumbnailLoader = thumbnailLoader,
                    onClick = {
                        selectedAlbumName = album.name
                        albumSelection = SelectionState()
                    },
                )
            }
        }
    }
}

@Composable
private fun AlbumCoverCard(
    album: AlbumSummary,
    thumbnailLoader: ThumbnailBitmapLoader,
    onClick: () -> Unit,
) {
    val coverBitmap by produceState<ImageBitmap?>(
        initialValue = null,
        key1 = album.coverItem.record.id,
        key2 = album.coverItem.record.storedFilePath,
    ) {
        value = thumbnailLoader.loadThumbnail(
            mediaId = album.coverItem.record.id,
            storedFilePath = album.coverItem.record.storedFilePath,
            mimeType = album.coverItem.record.mimeType,
        )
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
                    imageVector = PhotoSyncIcons.Albums,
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
            text = if (album.items.size == 1) "1 item" else "${album.items.size} items",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}
