package com.photosync.android.ui.smart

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
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.outlined.CleaningServices
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.FilterNone
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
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
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.photosync.android.data.SyncMediaEntity
import com.photosync.android.smart.SmartCleanupEngine
import com.photosync.android.ui.components.ThumbnailRequests
import com.photosync.android.ui.components.rememberThumbnailRequest
import com.photosync.android.ui.viewer.MediaInfoFormatter
import kotlin.math.roundToInt

/**
 * V6 Smart Cleanup screen helping users review duplicate clusters and blurry photos
 * and safely move unwanted local copies to Trash (PC backups remain intact).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SmartCleanupScreen(
    allItems: List<SyncMediaEntity>,
    onMoveToTrash: (Set<Long>) -> Unit,
    onOpenPhoto: (SyncMediaEntity) -> Unit,
    onBackClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val duplicateGroups = remember(allItems) { SmartCleanupEngine.findDuplicateGroups(allItems) }
    val blurryPhotos = remember(allItems) { SmartCleanupEngine.findBlurryPhotos(allItems) }
    var selectedTab by remember { mutableIntStateOf(0) } // 0 = Duplicates, 1 = Blurry
    var selectedIds by remember(allItems) { mutableStateOf<Set<Long>>(emptySet()) }
    val context = LocalContext.current

    val duplicateExtraIds = remember(duplicateGroups) {
        duplicateGroups.flatMap { group ->
            group.items.filter { it.mediaStoreId != group.suggestedKeepId }.map { it.mediaStoreId }
        }.toSet()
    }
    val selectedBytes = remember(allItems, selectedIds) {
        allItems.filter { it.mediaStoreId in selectedIds }.sumOf { it.sizeBytes.coerceAtLeast(0L) }
    }

    Scaffold(
        modifier = modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding(),
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = { Text("Smart Cleanup") },
                navigationIcon = {
                    IconButton(onClick = onBackClick) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowLeft,
                            contentDescription = "Back",
                        )
                    }
                },
                actions = {
                    if (selectedTab == 0 && duplicateExtraIds.isNotEmpty()) {
                        TextButton(
                            onClick = {
                                selectedIds = if (duplicateExtraIds.all { it in selectedIds }) {
                                    selectedIds - duplicateExtraIds
                                } else {
                                    selectedIds + duplicateExtraIds
                                }
                            },
                        ) {
                            Text(if (duplicateExtraIds.all { it in selectedIds }) "Clear" else "Select extras")
                        }
                    } else if (selectedTab == 1 && blurryPhotos.isNotEmpty()) {
                        val blurryIds = blurryPhotos.map { it.mediaStoreId }.toSet()
                        TextButton(
                            onClick = {
                                selectedIds = if (blurryIds.all { it in selectedIds }) {
                                    selectedIds - blurryIds
                                } else {
                                    selectedIds + blurryIds
                                }
                            },
                        ) {
                            Text(if (blurryIds.all { it in selectedIds }) "Clear" else "Select all")
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background,
                ),
            )
        },
        bottomBar = {
            if (selectedIds.isNotEmpty()) {
                Surface(
                    tonalElevation = 6.dp,
                    color = MaterialTheme.colorScheme.surface,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "${selectedIds.size} selected",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                            )
                            Text(
                                text = "Frees ${MediaInfoFormatter.formatSize(selectedBytes)} locally",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Button(
                            onClick = {
                                onMoveToTrash(selectedIds)
                                selectedIds = emptySet()
                            },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.error,
                            ),
                        ) {
                            Icon(Icons.Outlined.Delete, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Move to Trash")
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
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                FilterChip(
                    selected = selectedTab == 0,
                    onClick = { selectedTab = 0 },
                    label = { Text("Duplicates (${duplicateGroups.size})") },
                )
                FilterChip(
                    selected = selectedTab == 1,
                    onClick = { selectedTab = 1 },
                    label = { Text("Blurry (${blurryPhotos.size})") },
                )
            }

            if (selectedTab == 0) {
                if (duplicateGroups.isEmpty()) {
                    CleanupEmptyState(
                        title = "No duplicate clusters found",
                        subtitle = "PhotoSync checks both exact SHA-256 hashes and perceptual similarity.",
                    )
                } else {
                    LazyColumn(
                        contentPadding = PaddingValues(16.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        items(duplicateGroups, key = { it.groupId }) { group ->
                            Surface(
                                shape = RoundedCornerShape(20.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Column(
                                    modifier = Modifier.padding(14.dp),
                                    verticalArrangement = Arrangement.spacedBy(10.dp),
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Text(
                                            text = group.reason,
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.SemiBold,
                                        )
                                        Text(
                                            text = "Save up to ${MediaInfoFormatter.formatSize(group.potentialSavingsBytes)}",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = MaterialTheme.colorScheme.primary,
                                        )
                                    }

                                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        items(group.items, key = { it.mediaStoreId }) { item ->
                                            val isKeep = item.mediaStoreId == group.suggestedKeepId
                                            val isChecked = item.mediaStoreId in selectedIds
                                            val thumbReq = rememberThumbnailRequest(
                                                context = context,
                                                contentUri = item.contentUri,
                                                targetSizePx = ThumbnailRequests.GRID_THUMB_PX,
                                            )
                                            Box(
                                                modifier = Modifier
                                                    .size(104.dp)
                                                    .clip(RoundedCornerShape(14.dp))
                                                    .clickable {
                                                        selectedIds = if (isChecked) {
                                                            selectedIds - item.mediaStoreId
                                                        } else {
                                                            selectedIds + item.mediaStoreId
                                                        }
                                                    },
                                            ) {
                                                AsyncImage(
                                                    model = thumbReq,
                                                    contentDescription = item.displayName,
                                                    contentScale = ContentScale.Crop,
                                                    modifier = Modifier.fillMaxSize(),
                                                )
                                                if (isKeep) {
                                                    Surface(
                                                        shape = RoundedCornerShape(999.dp),
                                                        color = Color(0xFF1E7E34),
                                                        modifier = Modifier
                                                            .align(Alignment.TopStart)
                                                            .padding(6.dp),
                                                    ) {
                                                        Text(
                                                            text = "Best",
                                                            color = Color.White,
                                                            style = MaterialTheme.typography.labelSmall,
                                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                                                        )
                                                    }
                                                }
                                                Box(
                                                    modifier = Modifier
                                                        .align(Alignment.TopEnd)
                                                        .padding(6.dp)
                                                        .size(22.dp)
                                                        .clip(CircleShape)
                                                        .background(
                                                            if (isChecked) MaterialTheme.colorScheme.error else Color.Black.copy(alpha = 0.45f),
                                                        ),
                                                    contentAlignment = Alignment.Center,
                                                ) {
                                                    if (isChecked) {
                                                        Icon(
                                                            imageVector = Icons.Rounded.CheckCircle,
                                                            contentDescription = "Selected",
                                                            tint = Color.White,
                                                            modifier = Modifier.size(18.dp),
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            } else {
                if (blurryPhotos.isEmpty()) {
                    CleanupEmptyState(
                        title = "No blurry photos detected",
                        subtitle = "Your indexed library looks sharp!",
                    )
                } else {
                    LazyVerticalGrid(
                        columns = GridCells.Fixed(3),
                        contentPadding = PaddingValues(12.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        items(blurryPhotos, key = { it.mediaStoreId }) { item ->
                            val isChecked = item.mediaStoreId in selectedIds
                            val thumbReq = rememberThumbnailRequest(
                                context = context,
                                contentUri = item.contentUri,
                                targetSizePx = ThumbnailRequests.GRID_THUMB_PX,
                            )
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                border = if (isChecked) BorderStroke(2.dp, MaterialTheme.colorScheme.error) else null,
                                modifier = Modifier
                                    .aspectRatio(1f)
                                    .clickable {
                                        selectedIds = if (isChecked) {
                                            selectedIds - item.mediaStoreId
                                        } else {
                                            selectedIds + item.mediaStoreId
                                        }
                                    },
                            ) {
                                Box(modifier = Modifier.fillMaxSize()) {
                                    AsyncImage(
                                        model = thumbReq,
                                        contentDescription = item.displayName,
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier.fillMaxSize(),
                                    )
                                    Surface(
                                        shape = RoundedCornerShape(999.dp),
                                        color = Color.Black.copy(alpha = 0.6f),
                                        modifier = Modifier
                                            .align(Alignment.BottomStart)
                                            .padding(6.dp)
                                            .clickable { onOpenPhoto(item) },
                                    ) {
                                        Text(
                                            text = "Sharpness ${(item.blurScore ?: 0f).roundToInt()}",
                                            color = Color.White,
                                            style = MaterialTheme.typography.labelSmall,
                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                        )
                                    }
                                    if (isChecked) {
                                        Icon(
                                            imageVector = Icons.Rounded.CheckCircle,
                                            contentDescription = "Selected",
                                            tint = MaterialTheme.colorScheme.error,
                                            modifier = Modifier
                                                .align(Alignment.TopEnd)
                                                .padding(6.dp)
                                                .size(22.dp)
                                                .background(Color.White, CircleShape),
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CleanupEmptyState(
    title: String,
    subtitle: String,
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(32.dp),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Icon(
                imageVector = Icons.Outlined.CleaningServices,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(48.dp),
            )
            Text(title, style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
        }
    }
}
