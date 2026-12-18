package com.photosync.android.ui.smart

import android.graphics.BitmapFactory
import android.net.Uri
import androidx.activity.compose.BackHandler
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
import androidx.compose.material.icons.outlined.AutoDelete
import androidx.compose.material.icons.outlined.CleaningServices
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.FilterNone
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.photosync.android.data.SyncMediaEntity
import com.photosync.android.smart.PhotoQualityInfo
import com.photosync.android.smart.SmartCleanupEngine
import com.photosync.android.ui.components.ThumbnailRequests
import com.photosync.android.ui.components.rememberThumbnailRequest
import com.photosync.android.ui.viewer.MediaInfoFormatter
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Duplicate Detector & Smart Cleanup screen:
 * - Indexes pending library photos automatically or on-demand
 * - Measures real pixel dimensions to rank the highest-quality copy as "Best"
 * - Lets users keep the highest-quality photo and delete or trash lower-quality alternatives.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SmartCleanupScreen(
    allItems: List<SyncMediaEntity>,
    onMoveToTrash: (Set<Long>) -> Unit,
    onDeleteForever: (List<SyncMediaEntity>) -> Unit = {},
    onScanForDuplicates: suspend () -> Int = { 0 },
    onOpenPhoto: (SyncMediaEntity) -> Unit,
    onBackClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var selectedTab by remember { mutableIntStateOf(0) } // 0 = Duplicates, 1 = Blurry
    var selectedIds by remember(allItems) { mutableStateOf<Set<Long>>(emptySet()) }
    var isScanning by remember { mutableStateOf(false) }
    var qualityByMediaId by remember { mutableStateOf<Map<Long, PhotoQualityInfo>>(emptyMap()) }
    var pendingCleanIds by remember { mutableStateOf<Set<Long>?>(null) }

    val unindexedPhotoCount = remember(allItems) {
        allItems.count { !it.isVideo && it.trashedAtMillis == null && !it.isHidden && !it.smartIndexed }
    }

    // Index pending photos automatically on first open so duplicate detection is up-to-date
    LaunchedEffect(Unit) {
        if (unindexedPhotoCount > 0 && !isScanning) {
            isScanning = true
            try {
                onScanForDuplicates()
            } finally {
                isScanning = false
            }
        }
    }

    // Initial clusters before pixel resolution inspection
    val rawDuplicateGroups = remember(allItems) {
        SmartCleanupEngine.findDuplicateGroups(allItems)
    }

    // Measure true pixel width/height for every candidate inside duplicate clusters on IO
    LaunchedEffect(rawDuplicateGroups) {
        val candidateItems = rawDuplicateGroups.flatMap { it.items }
        val missingItems = candidateItems.filter { it.mediaStoreId !in qualityByMediaId }
        if (missingItems.isEmpty()) return@LaunchedEffect

        val measured = withContext(Dispatchers.IO) {
            val map = HashMap<Long, PhotoQualityInfo>(missingItems.size)
            val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            for (item in missingItems) {
                runCatching {
                    val uri = Uri.parse(item.contentUri)
                    context.contentResolver.openInputStream(uri)?.use { stream ->
                        opts.outWidth = 0
                        opts.outHeight = 0
                        BitmapFactory.decodeStream(stream, null, opts)
                        if (opts.outWidth > 0 && opts.outHeight > 0) {
                            map[item.mediaStoreId] = PhotoQualityInfo(opts.outWidth, opts.outHeight)
                        }
                    }
                }
            }
            map
        }
        if (measured.isNotEmpty()) {
            qualityByMediaId = qualityByMediaId + measured
        }
    }

    val duplicateGroups = remember(allItems, qualityByMediaId) {
        SmartCleanupEngine.findDuplicateGroups(
            items = allItems,
            qualityByMediaId = qualityByMediaId,
        )
    }
    val blurryPhotos = remember(allItems) { SmartCleanupEngine.findBlurryPhotos(allItems) }

    val duplicateExtraIds = remember(duplicateGroups) {
        duplicateGroups.flatMap { group ->
            group.items.filter { it.mediaStoreId != group.suggestedKeepId }.map { it.mediaStoreId }
        }.toSet()
    }
    val duplicateExtrasBytes = remember(allItems, duplicateExtraIds) {
        allItems.filter { it.mediaStoreId in duplicateExtraIds }.sumOf { it.sizeBytes.coerceAtLeast(0L) }
    }
    val selectedBytes = remember(allItems, selectedIds) {
        allItems.filter { it.mediaStoreId in selectedIds }.sumOf { it.sizeBytes.coerceAtLeast(0L) }
    }

    BackHandler(enabled = selectedIds.isNotEmpty()) {
        selectedIds = emptySet()
    }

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
                        Text("Duplicate Detector")
                        if (duplicateGroups.isNotEmpty() && selectedTab == 0) {
                            Text(
                                text = "${duplicateGroups.size} sets • ${duplicateExtraIds.size} lower-quality copies",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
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
                    IconButton(
                        enabled = !isScanning,
                        onClick = {
                            scope.launch {
                                isScanning = true
                                try {
                                    onScanForDuplicates()
                                } finally {
                                    isScanning = false
                                }
                            }
                        },
                    ) {
                        Icon(Icons.Rounded.Refresh, contentDescription = "Scan for duplicates")
                    }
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
            val actionTargetIds = when {
                selectedIds.isNotEmpty() -> selectedIds
                selectedTab == 0 && duplicateExtraIds.isNotEmpty() -> duplicateExtraIds
                else -> emptySet()
            }
            if (actionTargetIds.isNotEmpty()) {
                val isAutoAllMode = selectedIds.isEmpty() && selectedTab == 0
                val targetBytes = if (isAutoAllMode) duplicateExtrasBytes else selectedBytes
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
                                text = if (isAutoAllMode) {
                                    "Keep best • ${actionTargetIds.size} duplicates"
                                } else {
                                    "${actionTargetIds.size} selected"
                                },
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                            )
                            Text(
                                text = "Frees ${MediaInfoFormatter.formatSize(targetBytes)} on device",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Button(
                            onClick = { pendingCleanIds = actionTargetIds },
                            shape = RoundedCornerShape(999.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.error,
                            ),
                        ) {
                            Icon(Icons.Outlined.Delete, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(if (isAutoAllMode) "Delete others" else "Delete (${actionTargetIds.size})")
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
            if (isScanning) {
                Surface(
                    color = MaterialTheme.colorScheme.primary.copy(alpha = 0.12f),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Text(
                            text = if (unindexedPhotoCount > 0) {
                                "Analyzing $unindexedPhotoCount photos for duplicates & quality..."
                            } else {
                                "Checking duplicate clusters..."
                            },
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary,
                        )
                        LinearProgressIndicator(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(3.dp)
                                .clip(RoundedCornerShape(4.dp)),
                        )
                    }
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                FilterChip(
                    selected = selectedTab == 0,
                    onClick = {
                        selectedTab = 0
                        selectedIds = emptySet()
                    },
                    label = { Text("Duplicates (${duplicateGroups.size})") },
                )
                FilterChip(
                    selected = selectedTab == 1,
                    onClick = {
                        selectedTab = 1
                        selectedIds = emptySet()
                    },
                    label = { Text("Blurry (${blurryPhotos.size})") },
                )
            }

            if (selectedTab == 0) {
                if (duplicateGroups.isEmpty()) {
                    CleanupEmptyState(
                        title = "No duplicate photos found",
                        subtitle = if (unindexedPhotoCount > 0) {
                            "$unindexedPhotoCount photos haven't been scanned yet. Tap Scan below to check for duplicates."
                        } else {
                            "Exact and visually similar shots will appear here, keeping your highest-quality photo safe."
                        },
                        actionLabel = if (!isScanning) "Scan for duplicates" else null,
                        onActionClick = {
                            scope.launch {
                                isScanning = true
                                try {
                                    onScanForDuplicates()
                                } finally {
                                    isScanning = false
                                }
                            }
                        },
                    )
                } else {
                    LazyColumn(
                        contentPadding = PaddingValues(14.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        items(duplicateGroups, key = { it.groupId }) { group ->
                            Surface(
                                shape = RoundedCornerShape(20.dp),
                                color = MaterialTheme.colorScheme.surface,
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
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.FilterNone,
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.primary,
                                                modifier = Modifier.size(18.dp),
                                            )
                                            Text(
                                                text = group.reason,
                                                style = MaterialTheme.typography.titleSmall,
                                                fontWeight = FontWeight.SemiBold,
                                            )
                                        }
                                        Text(
                                            text = "Save ${MediaInfoFormatter.formatSize(group.potentialSavingsBytes)}",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = MaterialTheme.colorScheme.primary,
                                            fontWeight = FontWeight.Medium,
                                        )
                                    }

                                    LazyRow(
                                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    ) {
                                        items(group.items, key = { it.mediaStoreId }) { item ->
                                            val isKeep = item.mediaStoreId == group.suggestedKeepId
                                            val isChecked = item.mediaStoreId in selectedIds ||
                                                (selectedIds.isEmpty() && !isKeep)
                                            val qInfo = qualityByMediaId[item.mediaStoreId]
                                            val resText = if (qInfo != null) {
                                                "${qInfo.width}×${qInfo.height}"
                                            } else {
                                                null
                                            }
                                            val metaText = listOfNotNull(
                                                resText,
                                                MediaInfoFormatter.formatSize(item.sizeBytes),
                                            ).joinToString(" • ")

                                            val thumbReq = rememberThumbnailRequest(
                                                context = context,
                                                contentUri = item.contentUri,
                                                targetSizePx = ThumbnailRequests.GRID_THUMB_PX,
                                            )
                                            Column(
                                                modifier = Modifier.width(116.dp),
                                                verticalArrangement = Arrangement.spacedBy(4.dp),
                                            ) {
                                                Box(
                                                    modifier = Modifier
                                                        .size(116.dp)
                                                        .clip(RoundedCornerShape(14.dp))
                                                        .clickable {
                                                            if (selectedIds.isEmpty()) {
                                                                selectedIds = duplicateExtraIds.let { extras ->
                                                                    if (isKeep) setOf(item.mediaStoreId)
                                                                    else extras - item.mediaStoreId
                                                                }
                                                            } else {
                                                                selectedIds = if (item.mediaStoreId in selectedIds) {
                                                                    selectedIds - item.mediaStoreId
                                                                } else {
                                                                    selectedIds + item.mediaStoreId
                                                                }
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
                                                                fontWeight = FontWeight.SemiBold,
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
                                                                if (isChecked) {
                                                                    MaterialTheme.colorScheme.error
                                                                } else {
                                                                    Color.Black.copy(alpha = 0.45f)
                                                                },
                                                            ),
                                                        contentAlignment = Alignment.Center,
                                                    ) {
                                                        if (isChecked) {
                                                            Icon(
                                                                imageVector = Icons.Rounded.CheckCircle,
                                                                contentDescription = "Selected to remove",
                                                                tint = Color.White,
                                                                modifier = Modifier.size(16.dp),
                                                            )
                                                        }
                                                    }
                                                    Surface(
                                                        onClick = { onOpenPhoto(item) },
                                                        shape = CircleShape,
                                                        color = Color.Black.copy(alpha = 0.55f),
                                                        modifier = Modifier
                                                            .align(Alignment.BottomEnd)
                                                            .padding(6.dp)
                                                            .size(26.dp),
                                                    ) {
                                                        Box(contentAlignment = Alignment.Center) {
                                                            Icon(
                                                                imageVector = Icons.Outlined.Visibility,
                                                                contentDescription = "Inspect photo",
                                                                tint = Color.White,
                                                                modifier = Modifier.size(14.dp),
                                                            )
                                                        }
                                                    }
                                                }
                                                Text(
                                                    text = metaText,
                                                    fontSize = 10.sp,
                                                    color = if (isKeep) Color(0xFF2E7D32) else MaterialTheme.colorScheme.onSurfaceVariant,
                                                    fontWeight = if (isKeep) FontWeight.SemiBold else FontWeight.Normal,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                )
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

    pendingCleanIds?.let { targetIds ->
        val itemsToRemove = remember(allItems, targetIds) {
            allItems.filter { it.mediaStoreId in targetIds }
        }
        val bytesToFree = remember(itemsToRemove) {
            itemsToRemove.sumOf { it.sizeBytes.coerceAtLeast(0L) }
        }
        AlertDialog(
            onDismissRequest = { pendingCleanIds = null },
            shape = RoundedCornerShape(24.dp),
            icon = {
                Icon(
                    imageVector = Icons.Outlined.AutoDelete,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.error,
                )
            },
            title = {
                Text(
                    text = if (selectedTab == 0) {
                        "Keep highest quality & delete ${itemsToRemove.size} duplicates?"
                    } else {
                        "Delete ${itemsToRemove.size} blurry photos?"
                    },
                )
            },
            text = {
                Text(
                    text = "The highest-resolution / sharpest copy in each set is preserved (${MediaInfoFormatter.formatSize(bytesToFree)} freed). Choose whether to delete alternatives permanently or move them to Trash.",
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        pendingCleanIds = null
                        selectedIds = emptySet()
                        onDeleteForever(itemsToRemove)
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                    ),
                ) {
                    Text("Delete forever")
                }
            },
            dismissButton = {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    TextButton(onClick = { pendingCleanIds = null }) {
                        Text("Cancel")
                    }
                    FilledTonalButton(
                        onClick = {
                            pendingCleanIds = null
                            selectedIds = emptySet()
                            onMoveToTrash(targetIds)
                        },
                    ) {
                        Text("Move to Trash")
                    }
                }
            },
        )
    }
}

@Composable
private fun CleanupEmptyState(
    title: String,
    subtitle: String,
    actionLabel: String? = null,
    onActionClick: (() -> Unit)? = null,
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(32.dp),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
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
            if (actionLabel != null && onActionClick != null) {
                Button(
                    onClick = onActionClick,
                    shape = RoundedCornerShape(999.dp),
                ) {
                    Icon(Icons.Rounded.AutoAwesome, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(actionLabel)
                }
            }
        }
    }
}
