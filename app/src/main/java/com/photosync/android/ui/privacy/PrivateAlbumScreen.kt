package com.photosync.android.ui.privacy

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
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
import androidx.compose.foundation.layout.heightIn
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
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Fingerprint
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.photosync.android.data.SyncMediaEntity
import com.photosync.android.media.MediaShareHelper
import com.photosync.android.ui.components.ThumbnailRequests
import com.photosync.android.ui.components.rememberThumbnailRequest

/**
 * Biometric-gated hidden folder keeping sensitive photos out of the main gallery.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun PrivateAlbumScreen(
    hiddenItems: List<SyncMediaEntity>,
    allLibraryItems: List<SyncMediaEntity>,
    isUnlocked: Boolean,
    biometricAvailable: Boolean,
    authError: String?,
    onRequestUnlock: () -> Unit,
    onFallbackUnlockWithoutDeviceLock: () -> Unit,
    onLockNow: () -> Unit,
    onPhotoClick: (SyncMediaEntity) -> Unit,
    onAddItemsToPrivate: (Set<Long>) -> Unit,
    onRemoveFromPrivate: (Set<Long>) -> Unit,
    onMoveToTrash: (Set<Long>) -> Unit,
    onBackClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    var selectedIds by rememberSaveable { mutableStateOf(emptySet<Long>()) }
    var showAddPicker by remember { mutableStateOf(false) }

    LaunchedEffect(isUnlocked, biometricAvailable) {
        if (!isUnlocked && biometricAvailable) {
            onRequestUnlock()
        }
    }

    Scaffold(
        modifier = modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding(),
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            if (isUnlocked && selectedIds.isNotEmpty()) {
                TopAppBar(
                    title = { Text("${selectedIds.size} selected") },
                    navigationIcon = {
                        IconButton(onClick = { selectedIds = emptySet() }) {
                            Icon(Icons.Rounded.Close, contentDescription = "Clear selection")
                        }
                    },
                    actions = {
                        IconButton(
                            onClick = {
                                val chosen = hiddenItems.filter { it.mediaStoreId in selectedIds }
                                if (chosen.isNotEmpty()) {
                                    MediaShareHelper.shareMediaItems(context, chosen)
                                }
                                selectedIds = emptySet()
                            },
                        ) {
                            Icon(Icons.Rounded.Share, contentDescription = "Share")
                        }
                        TextButton(
                            onClick = {
                                onRemoveFromPrivate(selectedIds)
                                selectedIds = emptySet()
                            },
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Visibility,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(modifier = Modifier.size(4.dp))
                            Text("Unhide")
                        }
                        IconButton(
                            onClick = {
                                onMoveToTrash(selectedIds)
                                selectedIds = emptySet()
                            },
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Delete,
                                contentDescription = "Move to Trash",
                                tint = MaterialTheme.colorScheme.error,
                            )
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.background,
                    ),
                )
            } else {
                TopAppBar(
                    title = { Text("Private album") },
                    navigationIcon = {
                        IconButton(onClick = onBackClick) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowLeft,
                                contentDescription = "Back",
                            )
                        }
                    },
                    actions = {
                        if (isUnlocked) {
                            IconButton(
                                onClick = { showAddPicker = true },
                                enabled = allLibraryItems.isNotEmpty(),
                            ) {
                                Icon(Icons.Rounded.Add, contentDescription = "Hide photos")
                            }
                            if (biometricAvailable) {
                                IconButton(onClick = onLockNow) {
                                    Icon(Icons.Rounded.Lock, contentDescription = "Lock Private album")
                                }
                            }
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.background,
                    ),
                )
            }
        },
    ) { innerPadding ->
        if (!isUnlocked) {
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
                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.primary.copy(alpha = 0.14f),
                        modifier = Modifier.size(80.dp),
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Rounded.Lock,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(36.dp),
                            )
                        }
                    }
                    Text(
                        text = "Private album locked",
                        style = MaterialTheme.typography.titleLarge,
                    )
                    Text(
                        text = authError ?: if (biometricAvailable) {
                            "Hidden photos and videos do not appear in Pictures, Albums, Search, or Favorites."
                        } else {
                            "Set a fingerprint, face unlock, or screen PIN in Android Settings to require authentication."
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = if (authError != null) {
                            MaterialTheme.colorScheme.error
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        textAlign = TextAlign.Center,
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    if (biometricAvailable) {
                        Button(onClick = onRequestUnlock) {
                            Icon(
                                imageVector = Icons.Rounded.Fingerprint,
                                contentDescription = null,
                                modifier = Modifier.size(20.dp),
                            )
                            Spacer(modifier = Modifier.size(8.dp))
                            Text("Unlock Private album")
                        }
                    } else {
                        OutlinedButton(onClick = onFallbackUnlockWithoutDeviceLock) {
                            Icon(
                                imageVector = Icons.Rounded.LockOpen,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(modifier = Modifier.size(8.dp))
                            Text("Open without lock")
                        }
                    }
                }
            }
            return@Scaffold
        }

        if (hiddenItems.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .padding(28.dp),
                contentAlignment = Alignment.Center,
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Lock,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(48.dp),
                    )
                    Text(
                        text = "No hidden items yet",
                        style = MaterialTheme.typography.titleMedium,
                    )
                    Text(
                        text = "Hide sensitive photos or videos here to keep them out of the main gallery while backups stay intact.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                    )
                    if (allLibraryItems.isNotEmpty()) {
                        Spacer(modifier = Modifier.height(4.dp))
                        Button(onClick = { showAddPicker = true }) {
                            Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.size(6.dp))
                            Text("Hide photos & videos")
                        }
                    }
                }
            }
        } else {
            LazyVerticalGrid(
                columns = GridCells.Fixed(4),
                contentPadding = PaddingValues(top = 4.dp, bottom = 24.dp),
                horizontalArrangement = Arrangement.spacedBy(2.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp),
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
            ) {
                items(
                    items = hiddenItems,
                    key = { it.mediaStoreId },
                    contentType = { if (it.isVideo) "video_private" else "photo_private" },
                ) { item ->
                    val isSelected = item.mediaStoreId in selectedIds
                    val request = rememberThumbnailRequest(
                        context = context,
                        contentUri = item.contentUri,
                        targetSizePx = ThumbnailRequests.GRID_THUMB_PX,
                    )
                    Box(
                        modifier = Modifier
                            .aspectRatio(1f)
                            .combinedClickable(
                                onClick = {
                                    if (selectedIds.isNotEmpty()) {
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
                            ),
                    ) {
                        AsyncImage(
                            model = request,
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
                            Icon(
                                imageVector = Icons.Rounded.CheckCircle,
                                contentDescription = "Selected",
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier
                                    .align(Alignment.TopEnd)
                                    .padding(4.dp)
                                    .size(20.dp),
                            )
                        }
                    }
                }
            }
        }
    }

    if (showAddPicker) {
        var pickedIds by remember { mutableStateOf(emptySet<Long>()) }
        AlertDialog(
            onDismissRequest = { showAddPicker = false },
            title = { Text("Hide in Private album") },
            text = {
                LazyVerticalGrid(
                    columns = GridCells.Fixed(3),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 320.dp),
                ) {
                    items(allLibraryItems, key = { it.mediaStoreId }) { item ->
                        val picked = item.mediaStoreId in pickedIds
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            border = if (picked) BorderStroke(2.dp, MaterialTheme.colorScheme.primary) else null,
                            modifier = Modifier
                                .aspectRatio(1f)
                                .combinedClickable(
                                    onClick = {
                                        pickedIds = if (picked) {
                                            pickedIds - item.mediaStoreId
                                        } else {
                                            pickedIds + item.mediaStoreId
                                        }
                                    },
                                ),
                        ) {
                            Box(modifier = Modifier.fillMaxSize()) {
                                AsyncImage(
                                    model = item.contentUri,
                                    contentDescription = item.displayName,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .clip(RoundedCornerShape(8.dp)),
                                )
                                if (picked) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .background(Color.Black.copy(alpha = 0.25f)),
                                    )
                                    Icon(
                                        imageVector = Icons.Rounded.CheckCircle,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier
                                            .align(Alignment.TopEnd)
                                            .padding(4.dp)
                                            .size(18.dp),
                                    )
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(
                    enabled = pickedIds.isNotEmpty(),
                    onClick = {
                        val toHide = pickedIds
                        showAddPicker = false
                        onAddItemsToPrivate(toHide)
                    },
                ) {
                    Text("Hide (${pickedIds.size})")
                }
            },
            dismissButton = {
                TextButton(onClick = { showAddPicker = false }) {
                    Text("Cancel")
                }
            },
        )
    }
}
