package com.photosync.android.ui.collections

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.outlined.AutoFixHigh
import androidx.compose.material.icons.outlined.CleaningServices
import androidx.compose.material.icons.outlined.CloudDone
import androidx.compose.material.icons.outlined.CloudDownload
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.GridView
import androidx.compose.material.icons.outlined.LocationOn
import androidx.compose.material.icons.outlined.PlayCircleOutline
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.Sync
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Face
import androidx.compose.material.icons.rounded.FilterNone
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.photosync.android.data.SyncMediaEntity
import com.photosync.android.data.SyncStatus
import com.photosync.android.data.SyncSummaryCounts
import com.photosync.android.smart.MemoriesGenerator
import com.photosync.android.sync.BackupProgressState
import com.photosync.android.ui.components.PcConnectionStatus
import com.photosync.android.ui.theme.LocalGalleryChromeColors

/**
 * Collections & Sync overview screen matching the Samsung One UI Collections layout.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CollectionsScreen(
    mediaItems: List<SyncMediaEntity>,
    summaryCounts: SyncSummaryCounts,
    pcStatus: PcConnectionStatus,
    pairedPcName: String?,
    progressState: BackupProgressState,
    trashCount: Int = 0,
    locatedCount: Int = 0,
    faceClustersCount: Int = 0,
    smartCleanupCount: Int = 0,
    onOpenSyncHub: () -> Unit,
    onSyncNowClick: () -> Unit,
    onPairClick: () -> Unit,
    onSearchClick: () -> Unit,
    onFilterClick: (String) -> Unit,
    onTrashClick: () -> Unit = {},
    onRestoreFromPcClick: () -> Unit = {},
    onFreeUpSpaceClick: () -> Unit = {},
    onLocationsClick: () -> Unit = {},
    onSmartCleanupClick: () -> Unit = {},
    onPeopleClick: () -> Unit = {},
    onAllPhotosClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val memories = remember(mediaItems) { MemoriesGenerator.generateMemories(mediaItems) }
    val autoAlbums = remember(mediaItems) { MemoriesGenerator.generateAutoAlbums(mediaItems) }
    val chrome = LocalGalleryChromeColors.current
    val videos = mediaItems.filter { it.isVideo }
    val favorites = mediaItems.filter { it.isFavorite }
    val pendingItems = mediaItems.filter { it.syncStatus == SyncStatus.PENDING || it.syncStatus == SyncStatus.UPLOADING }
    val failedItems = mediaItems.filter { it.syncStatus == SyncStatus.FAILED }
    val heroCover = mediaItems.firstOrNull()?.contentUri
    val videoCover = videos.firstOrNull()?.contentUri ?: heroCover
    val secondCardCover = favorites.firstOrNull()?.contentUri
        ?: pendingItems.firstOrNull()?.contentUri
        ?: mediaItems.getOrNull(1)?.contentUri

    val heroTitle = when {
        progressState.isSyncing -> "Backing up now"
        pcStatus == PcConnectionStatus.Online -> pairedPcName ?: "Connected to PC"
        pcStatus == PcConnectionStatus.NotPaired -> "Pair your PC"
        else -> pairedPcName ?: "PC offline"
    }
    val heroSubtitle = when {
        progressState.isSyncing -> "${progressState.completedCount} / ${progressState.totalCount} uploaded"
        pcStatus == PcConnectionStatus.NotPaired -> "Tap to scan QR and start backup"
        else -> "${summaryCounts.syncedCount} synced • ${pendingItems.size} pending"
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(
                        chrome.collectionsTintStart,
                        chrome.collectionsTintEnd,
                        MaterialTheme.colorScheme.background,
                    ),
                ),
            ),
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .statusBarsPadding()
                .padding(horizontal = 16.dp),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 6.dp, bottom = 4.dp),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = onSearchClick) {
                    Icon(
                        imageVector = Icons.Rounded.Search,
                        contentDescription = "Search photos",
                        tint = MaterialTheme.colorScheme.onBackground,
                    )
                }
            }

            SectionChevronHeader(
                title = "Backup & Highlights",
                onClick = onOpenSyncHub,
            )

            Spacer(modifier = Modifier.height(10.dp))

            // Large featured card modeled after Image 3's top card
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(220.dp)
                    .clip(RoundedCornerShape(22.dp))
                    .background(Color(0xFF426A7E))
                    .clickable(
                        onClick = if (pcStatus == PcConnectionStatus.NotPaired) onPairClick else onOpenSyncHub,
                    ),
            ) {
                if (heroCover != null) {
                    AsyncImage(
                        model = heroCover,
                        contentDescription = heroTitle,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    )
                }
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                colors = listOf(
                                    Color.Black.copy(alpha = 0.08f),
                                    Color.Black.copy(alpha = 0.56f),
                                ),
                            ),
                        ),
                )
                Column(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = heroTitle,
                            fontSize = 18.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = Color.White,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = heroSubtitle,
                            fontSize = 12.sp,
                            color = Color.White.copy(alpha = 0.88f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Surface(
                                shape = CircleShape,
                                color = Color.Black.copy(alpha = 0.36f),
                                modifier = Modifier
                                    .size(32.dp)
                                    .clickable(onClick = onOpenSyncHub),
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = if (pcStatus == PcConnectionStatus.Online || pcStatus == PcConnectionStatus.Syncing) {
                                            Icons.Outlined.CloudDone
                                        } else {
                                            Icons.Outlined.CloudOff
                                        },
                                        contentDescription = "Sync details",
                                        tint = Color.White,
                                        modifier = Modifier.size(17.dp),
                                    )
                                }
                            }
                            Surface(
                                shape = RoundedCornerShape(50),
                                color = Color.Black.copy(alpha = 0.36f),
                                modifier = Modifier.clickable(
                                    onClick = if (pcStatus == PcConnectionStatus.NotPaired) onPairClick else onSyncNowClick,
                                ),
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Sync,
                                        contentDescription = null,
                                        tint = Color.White,
                                        modifier = Modifier.size(14.dp),
                                    )
                                    Text(
                                        text = if (pcStatus == PcConnectionStatus.NotPaired) "Pair PC" else "Sync now",
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Medium,
                                        color = Color.White,
                                    )
                                }
                            }
                        }

                        Surface(
                            shape = RoundedCornerShape(50),
                            color = Color.Black.copy(alpha = 0.36f),
                        ) {
                            Text(
                                text = "${summaryCounts.syncedCount} / ${summaryCounts.totalCount}",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Medium,
                                color = Color.White,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            // Two portrait highlight cards matching Image 3
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                SmallHighlightCard(
                    title = "Videos",
                    subtitle = "${videos.size} clips",
                    coverUri = videoCover,
                    badgeLabel = if (videos.isNotEmpty()) "${videos.size}" else null,
                    topIcon = Icons.Outlined.PlayCircleOutline,
                    onClick = { onFilterClick("videos") },
                    modifier = Modifier.weight(1f),
                )
                SmallHighlightCard(
                    title = if (favorites.isNotEmpty()) {
                        "Favorites"
                    } else if (failedItems.isNotEmpty()) {
                        "Needs retry"
                    } else {
                        "Pending"
                    },
                    subtitle = if (favorites.isNotEmpty()) {
                        "${favorites.size} loved"
                    } else if (failedItems.isNotEmpty()) {
                        "${failedItems.size} failed"
                    } else {
                        "${pendingItems.size} waiting"
                    },
                    coverUri = secondCardCover,
                    badgeLabel = null,
                    topIcon = if (favorites.isNotEmpty()) {
                        Icons.Outlined.FavoriteBorder
                    } else if (failedItems.isNotEmpty()) {
                        Icons.Rounded.ErrorOutline
                    } else {
                        Icons.Outlined.Schedule
                    },
                    onClick = {
                        onFilterClick(
                            when {
                                favorites.isNotEmpty() -> "favorites"
                                failedItems.isNotEmpty() -> "failed"
                                else -> "pending"
                            },
                        )
                    },
                    modifier = Modifier.weight(1f),
                )
            }

            if (memories.isNotEmpty()) {
                Spacer(modifier = Modifier.height(22.dp))
                SectionChevronHeader(
                    title = "Memories & Stories",
                    onClick = { onFilterClick(memories.first().filterKey) },
                )
                Spacer(modifier = Modifier.height(10.dp))
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    items(memories, key = { it.id }) { memory ->
                        SmallHighlightCard(
                            title = memory.title,
                            subtitle = memory.subtitle,
                            coverUri = memory.coverUri,
                            badgeLabel = memory.badge,
                            topIcon = Icons.Outlined.AutoFixHigh,
                            onClick = { onFilterClick(memory.filterKey) },
                            modifier = Modifier.width(164.dp),
                        )
                    }
                }
            }

            if (autoAlbums.isNotEmpty()) {
                Spacer(modifier = Modifier.height(20.dp))
                SectionChevronHeader(
                    title = "Smart Auto Albums",
                    onClick = { onFilterClick(autoAlbums.first().filterKey) },
                )
                Spacer(modifier = Modifier.height(10.dp))
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    items(autoAlbums, key = { it.id }) { autoAlbum ->
                        SmallHighlightCard(
                            title = autoAlbum.title,
                            subtitle = autoAlbum.subtitle,
                            coverUri = autoAlbum.coverUri,
                            badgeLabel = "${autoAlbum.items.size}",
                            topIcon = Icons.Outlined.GridView,
                            onClick = { onFilterClick(autoAlbum.filterKey) },
                            modifier = Modifier.width(152.dp),
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(22.dp))

            SectionChevronHeader(
                title = "Categories",
                onClick = onAllPhotosClick,
            )

            Spacer(modifier = Modifier.height(10.dp))

            // Soft pastel rounded pill container matching Image 3's Screenshots box
            Surface(
                shape = RoundedCornerShape(24.dp),
                color = chrome.collectionsTintStart.copy(alpha = 0.72f),
                modifier = Modifier.fillMaxWidth(),
            ) {
                FlowRow(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    CollectionFilterPill(
                        icon = Icons.Outlined.GridView,
                        label = "All (${mediaItems.size})",
                        onClick = onAllPhotosClick,
                    )
                    CollectionFilterPill(
                        icon = Icons.Rounded.Face,
                        label = "People ($faceClustersCount)",
                        onClick = onPeopleClick,
                    )
                    CollectionFilterPill(
                        icon = Icons.Rounded.FilterNone,
                        label = "Duplicate detector ($smartCleanupCount)",
                        onClick = onSmartCleanupClick,
                    )
                    CollectionFilterPill(
                        icon = Icons.Outlined.FavoriteBorder,
                        label = "Favorites (${favorites.size})",
                        onClick = { onFilterClick("favorites") },
                    )
                    CollectionFilterPill(
                        icon = Icons.Outlined.PlayCircleOutline,
                        label = "Videos (${videos.size})",
                        onClick = { onFilterClick("videos") },
                    )
                    CollectionFilterPill(
                        icon = Icons.Outlined.Schedule,
                        label = "Pending (${pendingItems.size})",
                        onClick = { onFilterClick("pending") },
                    )
                    CollectionFilterPill(
                        icon = Icons.Rounded.Close,
                        label = "Failed (${failedItems.size})",
                        onClick = { onFilterClick("failed") },
                    )
                    CollectionFilterPill(
                        icon = Icons.Outlined.Delete,
                        label = "Trash ($trashCount)",
                        onClick = onTrashClick,
                    )
                    CollectionFilterPill(
                        icon = Icons.Outlined.Sync,
                        label = "Sync status",
                        onClick = onOpenSyncHub,
                    )
                    CollectionFilterPill(
                        icon = Icons.Outlined.CloudDownload,
                        label = "Restore",
                        onClick = onRestoreFromPcClick,
                    )
                    CollectionFilterPill(
                        icon = Icons.Outlined.CleaningServices,
                        label = "Free up space",
                        onClick = onFreeUpSpaceClick,
                    )
                    CollectionFilterPill(
                        icon = Icons.Outlined.LocationOn,
                        label = "Locations ($locatedCount)",
                        onClick = onLocationsClick,
                    )
                }
            }

            Spacer(
                modifier = Modifier
                    .navigationBarsPadding()
                    .height(104.dp),
            )
        }
    }
}

@Composable
private fun SectionChevronHeader(
    title: String,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(
            text = title,
            fontSize = 18.sp,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onBackground,
        )
        Icon(
            imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
            contentDescription = title,
            tint = MaterialTheme.colorScheme.onBackground,
            modifier = Modifier.size(22.dp),
        )
    }
}

@Composable
private fun SmallHighlightCard(
    title: String,
    subtitle: String,
    coverUri: String?,
    badgeLabel: String?,
    topIcon: ImageVector,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .height(164.dp)
            .clip(RoundedCornerShape(18.dp))
            .background(Color(0xFF566B7A))
            .clickable(onClick = onClick),
    ) {
        if (coverUri != null) {
            AsyncImage(
                model = coverUri,
                contentDescription = title,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        }
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        colors = listOf(
                            Color.Black.copy(alpha = 0.05f),
                            Color.Black.copy(alpha = 0.58f),
                        ),
                    ),
                ),
        )
        Row(
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(10.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (badgeLabel != null) {
                Surface(
                    shape = RoundedCornerShape(50),
                    color = Color(0xFFFF6D1F),
                ) {
                    Text(
                        text = badgeLabel,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = Color.White,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                    )
                }
            }
            Icon(
                imageVector = topIcon,
                contentDescription = null,
                tint = Color.White.copy(alpha = 0.92f),
                modifier = Modifier.size(20.dp),
            )
        }

        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(horizontal = 10.dp, vertical = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                text = title,
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold,
                color = Color.White,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = subtitle,
                fontSize = 11.sp,
                color = Color.White.copy(alpha = 0.85f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun CollectionFilterPill(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(50),
        color = MaterialTheme.colorScheme.background,
        shadowElevation = 1.dp,
        modifier = Modifier.clickable(onClick = onClick),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onBackground,
                modifier = Modifier.size(16.dp),
            )
            Text(
                text = label,
                fontSize = 13.sp,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.onBackground,
            )
        }
    }
}
