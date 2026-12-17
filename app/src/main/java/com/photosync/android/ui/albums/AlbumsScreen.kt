package com.photosync.android.ui.albums

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.photosync.android.data.AlbumSelectionEntity
import com.photosync.android.data.SyncMediaEntity
import com.photosync.android.data.SyncStatus
import com.photosync.android.ui.theme.PhotoSyncTheme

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
 * Albums tab matching design-mobile.md Section 4.3:
 * two-column square covers, name and count below each cover, backup switch on each.
 */
@Composable
fun AlbumsScreen(
    albums: List<AlbumSummaryItem>,
    onAlbumClick: (String) -> Unit = {},
    onToggleAlbumBackup: (albumName: String, enabled: Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier.fillMaxSize(),
    ) {
        Text(
            text = "Albums",
            style = MaterialTheme.typography.headlineSmall,
            color = MaterialTheme.colorScheme.onBackground,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
        )

        if (albums.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(24.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = "Device albums will appear here after scanning.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        } else {
            LazyVerticalGrid(
                columns = GridCells.Fixed(2),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
                modifier = Modifier.fillMaxSize(),
            ) {
                items(albums, key = { it.albumName }) { album ->
                    AlbumGridCard(
                        album = album,
                        onOpenAlbum = { onAlbumClick(album.albumName) },
                        onToggleBackup = { enabled ->
                            onToggleAlbumBackup(album.albumName, enabled)
                        },
                    )
                }
            }
        }
    }
}

@Composable
private fun AlbumGridCard(
    album: AlbumSummaryItem,
    onOpenAlbum: () -> Unit,
    onToggleBackup: (Boolean) -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onOpenAlbum),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(1f)
                .clip(RoundedCornerShape(12.dp))
                .background(MaterialTheme.colorScheme.surface),
            contentAlignment = Alignment.Center,
        ) {
            if (album.coverUri != null) {
                AsyncImage(
                    model = album.coverUri,
                    contentDescription = album.albumName,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            } else {
                Icon(
                    imageVector = Icons.Rounded.Folder,
                    contentDescription = album.albumName,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(36.dp),
                )
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = album.albumName,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onBackground,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = "${album.totalCount} items",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Switch(
                checked = album.backupEnabled,
                onCheckedChange = onToggleBackup,
            )
        }
    }
}

@Preview(name = "Albums Dark")
@Composable
private fun AlbumsScreenDarkPreview() {
    PhotoSyncTheme(darkTheme = true) {
        AlbumsScreen(
            albums = listOf(
                AlbumSummaryItem("Camera", null, 128, 120, true),
                AlbumSummaryItem("Screenshots", null, 42, 0, false),
            ),
            onToggleAlbumBackup = { _, _ -> },
        )
    }
}
