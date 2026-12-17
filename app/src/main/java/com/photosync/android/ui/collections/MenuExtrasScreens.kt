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
import androidx.compose.material.icons.outlined.AutoFixHigh
import androidx.compose.material.icons.outlined.Collections
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.PhotoCamera
import androidx.compose.material.icons.outlined.PlayCircleOutline
import androidx.compose.material.icons.outlined.Screenshot
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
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
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.photosync.android.data.AiJobEntity
import com.photosync.android.data.SyncMediaEntity
import com.photosync.android.smart.MemoriesGenerator
import com.photosync.shared.protocol.AiCapabilitiesResponse
import com.photosync.shared.protocol.AiRemoteJobStatus
import kotlin.math.roundToInt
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
        else -> {
            val memories = MemoriesGenerator.generateMemories(items)
            val matchedMemory = memories.firstOrNull { it.filterKey.equals(filterType, ignoreCase = true) }
            if (matchedMemory != null) {
                matchedMemory.title to matchedMemory.items
            } else {
                val autoAlbum = MemoriesGenerator.generateAutoAlbums(items)
                    .firstOrNull { it.filterKey.equals(filterType, ignoreCase = true) }
                if (autoAlbum != null) {
                    autoAlbum.title to autoAlbum.items
                } else {
                    "All Media" to items
                }
            }
        }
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
    aiJobs: List<AiJobEntity> = emptyList(),
    gpuCapabilities: AiCapabilitiesResponse? = null,
    isCheckingGpu: Boolean = false,
    isPairedAndOnline: Boolean = false,
    onRefreshGpuClick: () -> Unit = {},
    onEditPhotoClick: (SyncMediaEntity) -> Unit = {},
    onAiEditPhotoClick: (SyncMediaEntity) -> Unit = {},
    onOpenAiJobMediaClick: (Long) -> Unit = {},
    onCancelAiJob: (Long) -> Unit = {},
    onRetryAiJob: (Long) -> Unit = {},
    onClearFinishedAiJobs: () -> Unit = {},
    onBrowseVideosClick: () -> Unit,
    onBrowseRecentClick: () -> Unit,
    onBackClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    LaunchedEffect(isPairedAndOnline) {
        if (isPairedAndOnline && gpuCapabilities == null && !isCheckingGpu) {
            onRefreshGpuClick()
        }
    }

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
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            item {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Surface(
                            shape = RoundedCornerShape(20.dp),
                            color = MaterialTheme.colorScheme.primary.copy(alpha = 0.14f),
                            modifier = Modifier.size(60.dp),
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Outlined.Edit,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(28.dp),
                                )
                            }
                        }
                        Surface(
                            shape = RoundedCornerShape(20.dp),
                            color = MaterialTheme.colorScheme.secondaryContainer,
                            modifier = Modifier.size(60.dp),
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Outlined.AutoFixHigh,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSecondaryContainer,
                                    modifier = Modifier.size(28.dp),
                                )
                            }
                        }
                    }
                    Text(
                        text = "PhotoSync Studio & AI",
                        style = MaterialTheme.typography.headlineSmall,
                    )
                    Text(
                        text = "$photoCount photos and $videoCount videos.\nBasic Editor runs on phone; V4 & V5 AI runs on your PC GPU (Add, Replace, Expand, Sky, Style, Prompt, Erase & Enhance).",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                    )
                }
            }

            item {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Memory,
                            contentDescription = null,
                            tint = when {
                                gpuCapabilities?.gpuAvailable == true -> MaterialTheme.colorScheme.primary
                                gpuCapabilities != null -> MaterialTheme.colorScheme.error
                                else -> MaterialTheme.colorScheme.onSurfaceVariant
                            },
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = when {
                                    isCheckingGpu -> "Checking PC GPU capabilities..."
                                    gpuCapabilities?.gpuAvailable == true -> {
                                        val vram = gpuCapabilities.vramGb.takeIf { it > 0f }?.let { " · ${it.roundToInt()} GB VRAM" }.orEmpty()
                                        "${gpuCapabilities.gpuName}$vram (${gpuCapabilities.backendName})"
                                    }
                                    gpuCapabilities != null -> gpuCapabilities.unavailableReason ?: "Compatible PC GPU not detected"
                                    isPairedAndOnline -> "Tap refresh to check PC GPU for V5 AI"
                                    else -> "Connect PC to check GPU acceleration for V5 AI"
                                },
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.SemiBold,
                            )
                            Text(
                                text = if (gpuCapabilities?.gpuAvailable == true) {
                                    "V5 Generative AI ready (${gpuCapabilities.supportedOperations.size} tools)"
                                } else {
                                    "Required for Add, Replace, Expand, Sky, Style & Prompt editing"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        if (isPairedAndOnline) {
                            IconButton(onClick = onRefreshGpuClick) {
                                Icon(
                                    imageVector = Icons.Rounded.Refresh,
                                    contentDescription = "Check PC GPU",
                                )
                            }
                        }
                    }
                }
            }

            if (recentPhotos.isNotEmpty()) {
                item {
                    Text(
                        text = "Basic Editor · Crop, Filters & Markup",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        items(items = recentPhotos, key = { "edit_${it.mediaStoreId}" }) { photo ->
                            AsyncImage(
                                model = photo.contentUri,
                                contentDescription = photo.displayName,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .size(88.dp)
                                    .clip(RoundedCornerShape(14.dp))
                                    .clickable { onEditPhotoClick(photo) },
                            )
                        }
                    }
                }

                item {
                    Text(
                        text = "AI Studio · Erase, Upscale & Restore on PC",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        items(items = recentPhotos, key = { "ai_${it.mediaStoreId}" }) { photo ->
                            AsyncImage(
                                model = photo.contentUri,
                                contentDescription = photo.displayName,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .size(88.dp)
                                    .clip(RoundedCornerShape(14.dp))
                                    .clickable { onAiEditPhotoClick(photo) },
                            )
                        }
                    }
                }
            }

            if (aiJobs.isNotEmpty()) {
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = "AI Job Queue (${aiJobs.size})",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                        )
                        if (aiJobs.any { it.status.isTerminal }) {
                            TextButton(onClick = onClearFinishedAiJobs) {
                                Text("Clear finished")
                            }
                        }
                    }
                }
                items(items = aiJobs, key = { "job_${it.id}" }) { job ->
                    Surface(
                        onClick = { onOpenAiJobMediaClick(job.mediaStoreId) },
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Text(
                                    text = "${job.operation.displayName} · ${job.displayName}",
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f),
                                )
                                Text(
                                    text = job.status.name,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = when (job.status) {
                                        AiRemoteJobStatus.COMPLETED -> MaterialTheme.colorScheme.primary
                                        AiRemoteJobStatus.FAILED -> MaterialTheme.colorScheme.error
                                        else -> MaterialTheme.colorScheme.onSurfaceVariant
                                    },
                                )
                            }
                            if (!job.status.isTerminal) {
                                LinearProgressIndicator(
                                    progress = { (job.progressPercent / 100f).coerceIn(0.05f, 1f) },
                                    modifier = Modifier.fillMaxWidth(),
                                )
                                Row(horizontalArrangement = Arrangement.End, modifier = Modifier.fillMaxWidth()) {
                                    TextButton(onClick = { onCancelAiJob(job.id) }) {
                                        Text("Cancel")
                                    }
                                }
                            } else {
                                val detail = job.errorMessage ?: job.statusMessage
                                if (!detail.isNullOrBlank()) {
                                    Text(
                                        text = detail,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                                if (job.status == AiRemoteJobStatus.FAILED) {
                                    Row(horizontalArrangement = Arrangement.End, modifier = Modifier.fillMaxWidth()) {
                                        TextButton(onClick = { onRetryAiJob(job.id) }) {
                                            Text("Retry")
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.Center,
                ) {
                    Button(onClick = onBrowseVideosClick) {
                        Text("Videos ($videoCount)")
                    }
                    Spacer(modifier = Modifier.size(10.dp))
                    OutlinedButton(onClick = onBrowseRecentClick) {
                        Text("Recent media")
                    }
                }
            }
        }
    }
}
