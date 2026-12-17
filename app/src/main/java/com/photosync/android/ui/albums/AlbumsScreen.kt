package com.photosync.android.ui.albums

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.material.icons.outlined.PhotoCamera
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CollectionsBookmark
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.FolderCopy
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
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
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.photosync.android.data.AlbumGroupSummary
import com.photosync.android.data.AlbumSelectionEntity
import com.photosync.android.data.CustomAlbumRepository
import com.photosync.android.data.CustomAlbumSummary
import com.photosync.android.data.SyncMediaEntity
import com.photosync.android.data.SyncStatus
import com.photosync.android.ui.components.ThumbnailRequests
import com.photosync.android.ui.components.rememberThumbnailRequest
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
 * Albums tab matching the One UI 3-column rounded album card grid.
 */
@Composable
fun AlbumsScreen(
    albums: List<AlbumSummaryItem>,
    customAlbums: List<CustomAlbumSummary> = emptyList(),
    albumGroups: List<AlbumGroupSummary> = emptyList(),
    favoritesCount: Int = 0,
    favoritesCoverUri: String? = null,
    onAlbumClick: (String) -> Unit = {},
    onCustomAlbumClick: (Long) -> Unit = {},
    onAlbumGroupClick: (Long) -> Unit = {},
    onFavoritesClick: () -> Unit = {},
    onCreateCustomAlbum: (String) -> Unit = {},
    onCreateAlbumGroup: (String, Set<String>) -> Unit = { _, _ -> },
    onToggleAlbumBackup: (albumName: String, enabled: Boolean) -> Unit,
    onPairPcClick: () -> Unit = {},
    onSyncNowClick: () -> Unit = {},
    onOpenSearchClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    var isSearchVisible by rememberSaveable { mutableStateOf(false) }
    var searchQuery by rememberSaveable { mutableStateOf("") }
    var isBackupSelectMode by rememberSaveable { mutableStateOf(false) }
    var showMoreMenu by remember { mutableStateOf(false) }
    var showCreateChoiceSheet by remember { mutableStateOf(false) }
    var showCreateAlbumDialog by remember { mutableStateOf(false) }
    var showCreateGroupSheet by remember { mutableStateOf(false) }

    val allGroupableOptions = remember(customAlbums, albums) {
        val customOptions = customAlbums.map { custom ->
            GroupableAlbumOption(
                memberKey = CustomAlbumRepository.customMemberKey(custom.albumId),
                title = custom.name,
                count = custom.itemCount,
                coverUri = custom.coverUri,
                isCustom = true,
            )
        }
        val deviceOptions = albums.map { album ->
            GroupableAlbumOption(
                memberKey = CustomAlbumRepository.deviceMemberKey(album.albumName),
                title = album.albumName,
                count = album.totalCount,
                coverUri = album.coverUri,
                isCustom = false,
            )
        }
        customOptions + deviceOptions
    }
    val optionByMemberKey = remember(allGroupableOptions) {
        allGroupableOptions.associateBy { it.memberKey }
    }
    val groupedMemberKeys = remember(albumGroups) {
        albumGroups.flatMap { it.memberKeys }.toSet()
    }
    val filteredGroups = remember(albumGroups, searchQuery) {
        val q = searchQuery.trim()
        if (q.isEmpty()) albumGroups else albumGroups.filter { it.name.contains(q, ignoreCase = true) }
    }
    val filteredAlbums = remember(albums, searchQuery, isBackupSelectMode, groupedMemberKeys) {
        val q = searchQuery.trim()
        if (q.isEmpty()) {
            if (isBackupSelectMode) {
                albums
            } else {
                albums.filterNot { CustomAlbumRepository.deviceMemberKey(it.albumName) in groupedMemberKeys }
            }
        } else {
            albums.filter { it.albumName.contains(q, ignoreCase = true) }
        }
    }
    val filteredCustomAlbums = remember(customAlbums, searchQuery, isBackupSelectMode, groupedMemberKeys) {
        val q = searchQuery.trim()
        if (q.isEmpty()) {
            if (isBackupSelectMode) {
                customAlbums
            } else {
                customAlbums.filterNot { CustomAlbumRepository.customMemberKey(it.albumId) in groupedMemberKeys }
            }
        } else {
            customAlbums.filter { it.name.contains(q, ignoreCase = true) }
        }
    }
    val bottomClearance = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding() + 96.dp

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding(),
    ) {
        when {
            isSearchVisible -> {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        placeholder = { Text("Search albums") },
                        singleLine = true,
                        shape = RoundedCornerShape(24.dp),
                        leadingIcon = {
                            Icon(imageVector = Icons.Rounded.Search, contentDescription = null)
                        },
                        trailingIcon = {
                            IconButton(
                                onClick = {
                                    searchQuery = ""
                                    isSearchVisible = false
                                },
                            ) {
                                Icon(imageVector = Icons.Rounded.Close, contentDescription = "Close")
                            }
                        },
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedContainerColor = MaterialTheme.colorScheme.surface,
                            unfocusedContainerColor = MaterialTheme.colorScheme.surface,
                            focusedBorderColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.5f),
                            unfocusedBorderColor = MaterialTheme.colorScheme.surface,
                        ),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
            isBackupSelectMode -> {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "Tap albums to toggle backup",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onBackground,
                        modifier = Modifier.padding(start = 4.dp),
                    )
                    TextButton(onClick = { isBackupSelectMode = false }) {
                        Text("Done")
                    }
                }
            }
            else -> {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    IconButton(onClick = { showCreateChoiceSheet = true }) {
                        Icon(
                            imageVector = Icons.Rounded.Add,
                            contentDescription = "Create album or group",
                            tint = MaterialTheme.colorScheme.onBackground,
                        )
                    }
                    IconButton(
                        onClick = {
                            if (onOpenSearchClick != null) {
                                onOpenSearchClick()
                            } else {
                                isSearchVisible = true
                            }
                        },
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Search,
                            contentDescription = "Search albums",
                            tint = MaterialTheme.colorScheme.onBackground,
                        )
                    }
                    Box {
                        IconButton(onClick = { showMoreMenu = true }) {
                            Icon(
                                imageVector = Icons.Rounded.MoreVert,
                                contentDescription = "More options",
                                tint = MaterialTheme.colorScheme.onBackground,
                            )
                        }
                        DropdownMenu(
                            expanded = showMoreMenu,
                            onDismissRequest = { showMoreMenu = false },
                        ) {
                            DropdownMenuItem(
                                text = { Text("Create album") },
                                onClick = {
                                    showMoreMenu = false
                                    showCreateAlbumDialog = true
                                },
                            )
                            DropdownMenuItem(
                                text = { Text("Create group") },
                                onClick = {
                                    showMoreMenu = false
                                    showCreateGroupSheet = true
                                },
                            )
                            DropdownMenuItem(
                                text = { Text("Choose backup albums") },
                                onClick = {
                                    showMoreMenu = false
                                    isBackupSelectMode = true
                                },
                            )
                            DropdownMenuItem(
                                text = { Text("Pair PC") },
                                onClick = {
                                    showMoreMenu = false
                                    onPairPcClick()
                                },
                            )
                            DropdownMenuItem(
                                text = { Text("Sync now") },
                                onClick = {
                                    showMoreMenu = false
                                    onSyncNowClick()
                                },
                            )
                        }
                    }
                }
            }
        }

        if (filteredGroups.isEmpty() && filteredAlbums.isEmpty() && filteredCustomAlbums.isEmpty() && favoritesCount == 0) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(24.dp)
                    .padding(bottom = bottomClearance),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = if (searchQuery.isNotBlank()) {
                        "No albums match \"$searchQuery\"."
                    } else {
                        "Device albums will appear here after scanning."
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                )
            }
        } else {
            LazyVerticalGrid(
                columns = GridCells.Fixed(3),
                contentPadding = PaddingValues(
                    start = 12.dp,
                    end = 12.dp,
                    top = 4.dp,
                    bottom = bottomClearance,
                ),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxSize(),
            ) {
                if (filteredGroups.isNotEmpty() && !isBackupSelectMode) {
                    item(
                        key = "header_album_groups",
                        span = { GridItemSpan(3) },
                        contentType = "section_header",
                    ) {
                        Text(
                            text = "Album groups",
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Medium,
                            color = MaterialTheme.colorScheme.onBackground,
                            modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp),
                        )
                    }
                    items(
                        items = filteredGroups,
                        key = { "group_${it.groupId}" },
                        contentType = { "album_group" },
                    ) { group ->
                        val resolvedMembers = remember(group.memberKeys, optionByMemberKey) {
                            group.memberKeys.mapNotNull { optionByMemberKey[it] }
                        }
                        AlbumGroupGridCard(
                            group = group,
                            memberOptions = resolvedMembers,
                            onClick = { onAlbumGroupClick(group.groupId) },
                        )
                    }
                }
                if (filteredCustomAlbums.isNotEmpty() || favoritesCount > 0) {
                    item(
                        key = "header_my_albums",
                        span = { GridItemSpan(3) },
                        contentType = "section_header",
                    ) {
                        Text(
                            text = "My albums",
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Medium,
                            color = MaterialTheme.colorScheme.onBackground,
                            modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp),
                        )
                    }
                    if (favoritesCount > 0) {
                        item(
                            key = "virtual_favorites",
                            contentType = "virtual_album",
                        ) {
                            VirtualAlbumGridCard(
                                title = "Favorites",
                                count = favoritesCount,
                                coverUri = favoritesCoverUri,
                                badgeIcon = Icons.Rounded.Favorite,
                                badgeTint = Color(0xFFFF5252),
                                onClick = onFavoritesClick,
                            )
                        }
                    }
                    items(
                        items = filteredCustomAlbums,
                        key = { "custom_${it.albumId}" },
                        contentType = { "virtual_album" },
                    ) { custom ->
                        VirtualAlbumGridCard(
                            title = custom.name,
                            count = custom.itemCount,
                            coverUri = custom.coverUri,
                            badgeIcon = Icons.Rounded.CollectionsBookmark,
                            badgeTint = Color.White.copy(alpha = 0.92f),
                            onClick = { onCustomAlbumClick(custom.albumId) },
                        )
                    }
                }

                if (filteredAlbums.isNotEmpty()) {
                    item(
                        key = "header_all_albums",
                        span = { GridItemSpan(3) },
                        contentType = "section_header",
                    ) {
                        Text(
                            text = "All albums",
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Medium,
                            color = MaterialTheme.colorScheme.onBackground,
                            modifier = Modifier.padding(horizontal = 4.dp, vertical = 6.dp),
                        )
                    }
                    items(
                        items = filteredAlbums,
                        key = { it.albumName },
                        contentType = { "device_album" },
                    ) { album ->
                        AlbumGridCard(
                            album = album,
                            isBackupSelectMode = isBackupSelectMode,
                            onClick = {
                                if (isBackupSelectMode) {
                                    onToggleAlbumBackup(album.albumName, !album.backupEnabled)
                                } else {
                                    onAlbumClick(album.albumName)
                                }
                            },
                        )
                    }
                }
            }
        }
    }

    if (showCreateChoiceSheet) {
        CreateAlbumOrGroupSheet(
            onDismiss = { showCreateChoiceSheet = false },
            onSelectCreateAlbum = {
                showCreateChoiceSheet = false
                showCreateAlbumDialog = true
            },
            onSelectCreateGroup = {
                showCreateChoiceSheet = false
                showCreateGroupSheet = true
            },
        )
    }

    if (showCreateAlbumDialog) {
        AlbumNameDialog(
            title = "Create album",
            placeholder = "Album name",
            subtitle = "Collect photos & videos in a custom album",
            confirmLabel = "Create",
            isGroupDialog = false,
            onDismiss = { showCreateAlbumDialog = false },
            onConfirm = { name ->
                showCreateAlbumDialog = false
                onCreateCustomAlbum(name)
            },
        )
    }

    if (showCreateGroupSheet) {
        CreateGroupSheet(
            availableAlbums = allGroupableOptions,
            onDismiss = { showCreateGroupSheet = false },
            onCreateGroup = { name, selectedKeys ->
                showCreateGroupSheet = false
                onCreateAlbumGroup(name, selectedKeys)
            },
        )
    }
}

@Composable
private fun AlbumGroupGridCard(
    group: AlbumGroupSummary,
    memberOptions: List<GroupableAlbumOption>,
    onClick: () -> Unit,
) {
    val context = LocalContext.current
    val coverUris = remember(memberOptions) {
        memberOptions.mapNotNull { it.coverUri }.take(4)
    }
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .aspectRatio(0.84f)
            .clip(RoundedCornerShape(16.dp))
            .background(MaterialTheme.colorScheme.surface)
            .clickable(onClick = onClick),
    ) {
        if (coverUris.isNotEmpty()) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .drawWithCache {
                        val gradient = Brush.verticalGradient(
                            colors = listOf(
                                Color.Transparent,
                                Color.Black.copy(alpha = 0.10f),
                                Color.Black.copy(alpha = 0.70f),
                            ),
                        )
                        onDrawWithContent {
                            drawContent()
                            drawRect(gradient)
                        }
                    },
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    repeat(2) { col ->
                        val uri = coverUris.getOrNull(col)
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxSize()
                                .background(MaterialTheme.colorScheme.surfaceVariant),
                        ) {
                            if (uri != null) {
                                AsyncImage(
                                    model = rememberThumbnailRequest(
                                        context = context,
                                        contentUri = uri,
                                        targetSizePx = ThumbnailRequests.ALBUM_COVER_PX,
                                    ),
                                    contentDescription = null,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize(),
                                )
                            }
                        }
                    }
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    repeat(2) { col ->
                        val uri = coverUris.getOrNull(2 + col)
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxSize()
                                .background(MaterialTheme.colorScheme.surfaceVariant),
                        ) {
                            if (uri != null) {
                                AsyncImage(
                                    model = rememberThumbnailRequest(
                                        context = context,
                                        contentUri = uri,
                                        targetSizePx = ThumbnailRequests.ALBUM_COVER_PX,
                                    ),
                                    contentDescription = null,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize(),
                                )
                            }
                        }
                    }
                }
            }
        } else {
            Icon(
                imageVector = Icons.Rounded.FolderCopy,
                contentDescription = group.name,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier
                    .size(34.dp)
                    .align(Alignment.Center),
            )
        }

        Surface(
            shape = CircleShape,
            color = Color.Black.copy(alpha = 0.42f),
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(7.dp)
                .size(22.dp),
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = Icons.Rounded.FolderCopy,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(13.dp),
                )
            }
        }

        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            val subtitleColor = if (coverUris.isNotEmpty()) {
                Color.White
            } else {
                MaterialTheme.colorScheme.onSurface
            }
            val countColor = if (coverUris.isNotEmpty()) {
                Color.White.copy(alpha = 0.85f)
            } else {
                MaterialTheme.colorScheme.onSurfaceVariant
            }
            Text(
                text = group.name,
                fontSize = 13.sp,
                lineHeight = 16.sp,
                fontWeight = FontWeight.SemiBold,
                color = subtitleColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center,
            )
            val resolvedCount = memberOptions.size
            Text(
                text = "$resolvedCount ${if (resolvedCount == 1) "album" else "albums"}",
                fontSize = 11.sp,
                lineHeight = 13.sp,
                color = countColor,
                maxLines = 1,
                textAlign = TextAlign.Center,
            )
        }
    }
}

@Composable
private fun VirtualAlbumGridCard(
    title: String,
    count: Int,
    coverUri: String?,
    badgeIcon: androidx.compose.ui.graphics.vector.ImageVector,
    badgeTint: Color,
    onClick: () -> Unit,
) {
    val context = LocalContext.current
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .aspectRatio(0.84f)
            .clip(RoundedCornerShape(16.dp))
            .background(MaterialTheme.colorScheme.surface)
            .clickable(onClick = onClick),
    ) {
        if (coverUri != null) {
            val coverRequest = rememberThumbnailRequest(
                context = context,
                contentUri = coverUri,
                targetSizePx = ThumbnailRequests.ALBUM_COVER_PX,
            )
            AsyncImage(
                model = coverRequest,
                contentDescription = title,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxSize()
                    .drawWithCache {
                        val gradient = Brush.verticalGradient(
                            colors = listOf(
                                Color.Transparent,
                                Color.Black.copy(alpha = 0.08f),
                                Color.Black.copy(alpha = 0.65f),
                            ),
                        )
                        onDrawWithContent {
                            drawContent()
                            drawRect(gradient)
                        }
                    },
            )
        } else {
            Icon(
                imageVector = badgeIcon,
                contentDescription = title,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier
                    .size(34.dp)
                    .align(Alignment.Center),
            )
        }
        Icon(
            imageVector = badgeIcon,
            contentDescription = null,
            tint = badgeTint,
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(8.dp)
                .size(16.dp),
        )
        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                text = title,
                fontSize = 13.sp,
                lineHeight = 16.sp,
                fontWeight = FontWeight.SemiBold,
                color = Color.White,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center,
            )
            Text(
                text = "$count",
                fontSize = 11.sp,
                lineHeight = 13.sp,
                color = Color.White.copy(alpha = 0.85f),
                maxLines = 1,
                textAlign = TextAlign.Center,
            )
        }
    }
}

@Composable
private fun AlbumGridCard(
    album: AlbumSummaryItem,
    isBackupSelectMode: Boolean,
    onClick: () -> Unit,
) {
    val cardBorder = if (isBackupSelectMode && album.backupEnabled) {
        Modifier.border(
            width = 2.dp,
            color = MaterialTheme.colorScheme.primary,
            shape = RoundedCornerShape(16.dp),
        )
    } else {
        Modifier
    }

    val context = LocalContext.current
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .aspectRatio(0.84f)
            .clip(RoundedCornerShape(16.dp))
            .then(cardBorder)
            .background(MaterialTheme.colorScheme.surface)
            .clickable(onClick = onClick),
    ) {
        if (album.coverUri != null) {
            val coverRequest = rememberThumbnailRequest(
                context = context,
                contentUri = album.coverUri,
                targetSizePx = ThumbnailRequests.ALBUM_COVER_PX,
            )
            AsyncImage(
                model = coverRequest,
                contentDescription = album.albumName,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxSize()
                    .drawWithCache {
                        val gradient = Brush.verticalGradient(
                            colors = listOf(
                                Color.Transparent,
                                Color.Black.copy(alpha = 0.08f),
                                Color.Black.copy(alpha = 0.65f),
                            ),
                        )
                        onDrawWithContent {
                            drawContent()
                            drawRect(gradient)
                        }
                    },
            )
        } else {
            Icon(
                imageVector = Icons.Rounded.Folder,
                contentDescription = album.albumName,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier
                    .size(36.dp)
                    .align(Alignment.Center),
            )
        }

        if (album.albumName.equals("Camera", ignoreCase = true)) {
            Icon(
                imageVector = Icons.Outlined.PhotoCamera,
                contentDescription = null,
                tint = Color.White.copy(alpha = 0.92f),
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(8.dp)
                    .size(16.dp),
            )
        }

        if (isBackupSelectMode) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(7.dp)
                    .size(22.dp)
                    .clip(CircleShape)
                    .background(
                        if (album.backupEnabled) MaterialTheme.colorScheme.primary else Color.Black.copy(alpha = 0.45f),
                    ),
                contentAlignment = Alignment.Center,
            ) {
                if (album.backupEnabled) {
                    Icon(
                        imageVector = Icons.Rounded.CheckCircle,
                        contentDescription = "Backup enabled",
                        tint = Color.White,
                        modifier = Modifier.size(16.dp),
                    )
                }
            }
        } else if (!album.backupEnabled) {
            Surface(
                shape = CircleShape,
                color = Color.Black.copy(alpha = 0.48f),
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(7.dp)
                    .size(22.dp),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Outlined.CloudOff,
                        contentDescription = "Backup paused for album",
                        tint = Color.White.copy(alpha = 0.88f),
                        modifier = Modifier.size(13.dp),
                    )
                }
            }
        }

        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                text = album.albumName,
                fontSize = 13.sp,
                lineHeight = 16.sp,
                fontWeight = FontWeight.SemiBold,
                color = Color.White,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center,
            )
            Text(
                text = "${album.totalCount}",
                fontSize = 11.sp,
                lineHeight = 13.sp,
                color = Color.White.copy(alpha = 0.85f),
                maxLines = 1,
                textAlign = TextAlign.Center,
            )
        }
    }
}

@Preview(name = "Albums Light")
@Composable
private fun AlbumsScreenLightPreview() {
    PhotoSyncTheme(darkTheme = false) {
        AlbumsScreen(
            albums = listOf(
                AlbumSummaryItem("Camera", null, 128, 120, true),
                AlbumSummaryItem("Downloads", null, 23, 0, false),
                AlbumSummaryItem("Travel", null, 100, 92, true),
            ),
            onToggleAlbumBackup = { _, _ -> },
        )
    }
}
