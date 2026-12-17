package com.photosync.android.ui.albums

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CollectionsBookmark
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.FolderCopy
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.photosync.android.data.AlbumGroupSummary
import com.photosync.android.ui.components.ThumbnailRequests
import com.photosync.android.ui.components.rememberThumbnailRequest

/**
 * Detail screen for an [AlbumGroupSummary] displaying grouped albums with
 * Add albums, Remove from group, Rename group, and Ungroup controls.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun AlbumGroupDetailScreen(
    group: AlbumGroupSummary,
    memberAlbums: List<GroupableAlbumOption>,
    availableCandidates: List<GroupableAlbumOption>,
    onBackClick: () -> Unit,
    onOpenMemberAlbum: (GroupableAlbumOption) -> Unit,
    onAddMembers: (Set<String>) -> Unit,
    onRemoveMembers: (Set<String>) -> Unit,
    onRenameGroup: (String) -> Unit,
    onDeleteGroup: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var showMenu by remember { mutableStateOf(false) }
    var showAddSheet by remember { mutableStateOf(false) }
    var showRenameDialog by remember { mutableStateOf(false) }
    var showUngroupConfirm by remember { mutableStateOf(false) }
    var removingMode by remember { mutableStateOf(false) }

    Scaffold(
        modifier = modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding(),
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(group.name, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(
                            text = if (removingMode) {
                                "Tap - on any album to remove from group"
                            } else {
                                "${memberAlbums.size} albums"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBackClick) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowLeft,
                            contentDescription = "Back",
                        )
                    }
                },
                actions = {
                    if (removingMode) {
                        TextButton(onClick = { removingMode = false }) {
                            Text("Done")
                        }
                    } else {
                        IconButton(onClick = { showAddSheet = true }) {
                            Icon(Icons.Rounded.Add, contentDescription = "Add albums")
                        }
                        Box {
                            IconButton(onClick = { showMenu = true }) {
                                Icon(Icons.Rounded.MoreVert, contentDescription = "Group options")
                            }
                            DropdownMenu(
                                expanded = showMenu,
                                onDismissRequest = { showMenu = false },
                            ) {
                                DropdownMenuItem(
                                    text = { Text("Add albums") },
                                    onClick = {
                                        showMenu = false
                                        showAddSheet = true
                                    },
                                )
                                if (memberAlbums.isNotEmpty()) {
                                    DropdownMenuItem(
                                        text = { Text("Remove albums from group") },
                                        onClick = {
                                            showMenu = false
                                            removingMode = true
                                        },
                                    )
                                }
                                DropdownMenuItem(
                                    text = { Text("Rename group") },
                                    onClick = {
                                        showMenu = false
                                        showRenameDialog = true
                                    },
                                )
                                DropdownMenuItem(
                                    text = { Text("Ungroup albums", color = MaterialTheme.colorScheme.error) },
                                    onClick = {
                                        showMenu = false
                                        showUngroupConfirm = true
                                    },
                                )
                            }
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background,
                ),
            )
        },
    ) { innerPadding ->
        if (memberAlbums.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .padding(28.dp),
                contentAlignment = Alignment.Center,
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.FolderCopy,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(48.dp),
                    )
                    Text("No albums in \"${group.name}\"", style = MaterialTheme.typography.titleMedium)
                    Text(
                        text = "Add device or custom albums here to keep your Albums grid tidy.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                    )
                    Button(
                        onClick = { showAddSheet = true },
                        shape = RoundedCornerShape(999.dp),
                    ) {
                        Text("Add albums")
                    }
                }
            }
        } else {
            val context = LocalContext.current
            LazyVerticalGrid(
                columns = GridCells.Fixed(3),
                contentPadding = PaddingValues(12.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
            ) {
                items(memberAlbums, key = { it.memberKey }) { member ->
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .aspectRatio(0.84f)
                            .clip(RoundedCornerShape(16.dp))
                            .background(MaterialTheme.colorScheme.surface)
                            .combinedClickable(
                                onClick = {
                                    if (removingMode) {
                                        onRemoveMembers(setOf(member.memberKey))
                                    } else {
                                        onOpenMemberAlbum(member)
                                    }
                                },
                                onLongClick = { removingMode = !removingMode },
                            ),
                    ) {
                        if (member.coverUri != null) {
                            val req = rememberThumbnailRequest(
                                context = context,
                                contentUri = member.coverUri,
                                targetSizePx = ThumbnailRequests.ALBUM_COVER_PX,
                            )
                            AsyncImage(
                                model = req,
                                contentDescription = member.title,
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
                                imageVector = if (member.isCustom) Icons.Rounded.CollectionsBookmark else Icons.Rounded.Folder,
                                contentDescription = member.title,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier
                                    .size(34.dp)
                                    .align(Alignment.Center),
                            )
                        }

                        if (removingMode) {
                            Surface(
                                shape = CircleShape,
                                color = MaterialTheme.colorScheme.error,
                                modifier = Modifier
                                    .align(Alignment.TopEnd)
                                    .padding(6.dp)
                                    .size(24.dp),
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = Icons.Rounded.Close,
                                        contentDescription = "Remove from group",
                                        tint = Color.White,
                                        modifier = Modifier.size(15.dp),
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
                                text = member.title,
                                fontSize = 13.sp,
                                lineHeight = 16.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = Color.White,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                textAlign = TextAlign.Center,
                            )
                            Text(
                                text = "${member.count}",
                                fontSize = 11.sp,
                                lineHeight = 13.sp,
                                color = Color.White.copy(alpha = 0.85f),
                                maxLines = 1,
                            )
                        }
                    }
                }
            }
        }
    }

    if (showAddSheet) {
        PickAlbumsForGroupSheet(
            groupName = group.name,
            candidateAlbums = availableCandidates,
            onDismiss = { showAddSheet = false },
            onAddSelected = { keys ->
                showAddSheet = false
                onAddMembers(keys)
            },
        )
    }

    if (showRenameDialog) {
        AlbumNameDialog(
            title = "Rename group",
            initialName = group.name,
            placeholder = "Group name",
            confirmLabel = "Save",
            isGroupDialog = true,
            onDismiss = { showRenameDialog = false },
            onConfirm = { newName ->
                showRenameDialog = false
                onRenameGroup(newName)
            },
        )
    }

    if (showUngroupConfirm) {
        AlertDialog(
            onDismissRequest = { showUngroupConfirm = false },
            title = { Text("Ungroup \"${group.name}\"?") },
            text = { Text("All albums and photos inside this group will stay safe and appear back in All albums.") },
            confirmButton = {
                TextButton(
                    onClick = {
                        showUngroupConfirm = false
                        onDeleteGroup()
                    },
                ) {
                    Text("Ungroup", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { showUngroupConfirm = false }) {
                    Text("Cancel")
                }
            },
        )
    }
}
