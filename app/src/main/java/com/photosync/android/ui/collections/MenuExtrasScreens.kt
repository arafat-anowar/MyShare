package com.photosync.android.ui.collections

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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.outlined.Collections
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.PhotoCamera
import androidx.compose.material.icons.outlined.PlayCircleOutline
import androidx.compose.material.icons.outlined.Screenshot
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.photosync.android.data.SyncMediaEntity
import com.photosync.android.data.SyncStatus

object MediaLibraryFilters {
    private const val RECENT_LIMIT = 120

    fun isCameraShot(item: SyncMediaEntity): Boolean =
        !item.isVideo && (
            item.albumName.equals("Camera", ignoreCase = true) ||
                item.relativePath?.contains("DCIM", ignoreCase = true) == true
            )

    fun isScreenshot(item: SyncMediaEntity): Boolean =
        item.albumName.contains("Screenshot", ignoreCase = true) ||
            item.relativePath?.contains("Screenshot", ignoreCase = true) == true

    fun filter(
        items: List<SyncMediaEntity>,
        filterType: String,
    ): Pair<String, List<SyncMediaEntity>> = when (filterType.lowercase()) {
        "videos" -> "Videos" to items.filter { it.isVideo }
        "favorites" -> "Favorites" to items.filter { it.isFavorite }
        "recent" -> "Recent" to items
            .sortedByDescending { maxOf(it.modifiedAtMillis, it.takenAtMillis ?: 0L) }
            .take(RECENT_LIMIT)
        "camera" -> "Camera" to items.filter(::isCameraShot)
        "screenshots" -> "Screenshots" to items.filter(::isScreenshot)
        "other_shots" -> "Downloads & Other" to items.filter {
            !it.isVideo && !isCameraShot(it) && !isScreenshot(it)
        }
        "pending" -> "Pending Backup" to items.filter {
            it.syncStatus == SyncStatus.PENDING || it.syncStatus == SyncStatus.UPLOADING
        }
        "failed" -> "Failed Items" to items.filter { it.syncStatus == SyncStatus.FAILED }
        else -> "All Media" to items
    }
}

private data class ShotTypeBucket(
    val filterKey: String,
    val title: String,
    val icon: ImageVector,
    val items: List<SyncMediaEntity>,
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ShotTypesScreen(
    allItems: List<SyncMediaEntity>,
    onBackClick: () -> Unit,
    onSelectType: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val buckets = remember(allItems) {
        listOf(
            ShotTypeBucket(
                filterKey = "camera",
                title = "Camera shots",
                icon = Icons.Outlined.PhotoCamera,
                items = allItems.filter(MediaLibraryFilters::isCameraShot),
            ),
            ShotTypeBucket(
                filterKey = "videos",
                title = "Videos",
                icon = Icons.Outlined.PlayCircleOutline,
                items = allItems.filter { it.isVideo },
            ),
            ShotTypeBucket(
                filterKey = "screenshots",
                title = "Screenshots",
                icon = Icons.Outlined.Screenshot,
                items = allItems.filter(MediaLibraryFilters::isScreenshot),
            ),
            ShotTypeBucket(
                filterKey = "other_shots",
                title = "Downloads & Social",
                icon = Icons.Outlined.Collections,
                items = allItems.filter {
                    !it.isVideo &&
                        !MediaLibraryFilters::isCameraShot.invoke(it) &&
                        !MediaLibraryFilters::isScreenshot.invoke(it)
                },
            ),
        )
    }

    Scaffold(
        modifier = modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding(),
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = { Text("Shot types") },
                navigationIcon = {
                    IconButton(onClick = onBackClick) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowLeft,
                            contentDescription = "Back",
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background,
                ),
            )
        },
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            items(buckets, key = { it.filterKey }) { bucket ->
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onSelectType(bucket.filterKey) },
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        val cover = bucket.items.firstOrNull()
                        if (cover != null) {
                            AsyncImage(
                                model = cover.contentUri,
                                contentDescription = bucket.title,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .size(56.dp)
                                    .clip(RoundedCornerShape(14.dp)),
                            )
                        } else {
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = MaterialTheme.colorScheme.primary.copy(alpha = 0.12f),
                                modifier = Modifier.size(56.dp),
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = bucket.icon,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                    )
                                }
                            }
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = bucket.title,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Medium,
                            )
                            Text(
                                text = "${bucket.items.size} item(s)",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StudioScreen(
    photoCount: Int,
    videoCount: Int,
    recentPhotos: List<SyncMediaEntity> = emptyList(),
    onEditPhotoClick: (SyncMediaEntity) -> Unit = {},
    onBrowseVideosClick: () -> Unit,
    onBrowseRecentClick: () -> Unit,
    onBackClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Scaffold(
        modifier = modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding(),
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = { Text("Studio") },
                navigationIcon = {
                    IconButton(onClick = onBackClick) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowLeft,
                            contentDescription = "Back",
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background,
                ),
            )
        },
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(horizontal = 24.dp, vertical = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Spacer(modifier = Modifier.height(12.dp))
            Surface(
                shape = RoundedCornerShape(24.dp),
                color = MaterialTheme.colorScheme.primary.copy(alpha = 0.14f),
                modifier = Modifier.size(72.dp),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Outlined.Edit,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(34.dp),
                    )
                }
            }
            Text(
                text = "PhotoSync Studio",
                style = MaterialTheme.typography.headlineSmall,
            )
            Text(
                text = "$photoCount photos and $videoCount videos in your library.\nCrop, rotate, adjust colors, add filters or markup, and save a safe copy without touching originals.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )

            if (recentPhotos.isNotEmpty()) {
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "Quick edit a recent photo",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.fillMaxWidth(),
                )
                LazyRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    items(
                        items = recentPhotos,
                        key = { it.mediaStoreId },
                    ) { photo ->
                        AsyncImage(
                            model = photo.contentUri,
                            contentDescription = photo.displayName,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .size(92.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .clickable { onEditPhotoClick(photo) },
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(4.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Button(onClick = onBrowseVideosClick) {
                    Text("Videos ($videoCount)")
                }
                OutlinedButton(onClick = onBrowseRecentClick) {
                    Text("Recent media")
                }
            }
        }
    }
}
