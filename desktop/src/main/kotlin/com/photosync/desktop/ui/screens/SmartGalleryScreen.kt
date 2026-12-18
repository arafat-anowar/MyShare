package com.photosync.desktop.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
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
import com.photosync.desktop.data.CustomAlbumRecord
import com.photosync.desktop.data.LibraryMediaItem
import com.photosync.desktop.data.SmartMediaIndexRecord
import com.photosync.desktop.smart.SmartGallerySnapshot
import com.photosync.desktop.smart.SmartIndexProgress
import com.photosync.desktop.ui.components.PhotoSyncIcons
import com.photosync.desktop.ui.components.ThumbnailBitmapLoader
import com.photosync.desktop.ui.theme.PhotoSyncSpacing
import com.photosync.shared.design.PhotoSyncRadiusTokens
import com.photosync.shared.protocol.AiModelLicenseRegistry
import java.util.Locale

enum class SmartGallerySection(val label: String) {
    MEMORIES("Memories"),
    AUTO_ALBUMS("Auto Albums"),
    FACES("People & Faces"),
    DUPLICATES("Duplicates"),
    BLURRY("Blurry Shots"),
    OCR("Text & OCR"),
}

@Composable
fun SmartGalleryScreen(
    mediaItems: List<LibraryMediaItem>,
    smartIndexesById: Map<String, SmartMediaIndexRecord>,
    snapshot: SmartGallerySnapshot,
    indexProgress: SmartIndexProgress,
    thumbnailLoader: ThumbnailBitmapLoader,
    thumbnailSizeDp: Float,
    customAlbums: List<CustomAlbumRecord> = emptyList(),
    onReindexLibrary: () -> Unit,
    onOpenItem: (item: LibraryMediaItem, scopeItems: List<LibraryMediaItem>) -> Unit,
    onEditItem: ((LibraryMediaItem) -> Unit)? = null,
    onShowInFolder: (LibraryMediaItem) -> Unit,
    onShowInfo: (item: LibraryMediaItem, scopeItems: List<LibraryMediaItem>) -> Unit,
    onToggleFavorite: ((LibraryMediaItem) -> Unit)? = null,
    onSetSelectionFavorite: ((Set<String>, Boolean) -> Unit)? = null,
    onAddSelectionToAlbum: ((albumId: String, mediaIds: Set<String>) -> Unit)? = null,
    onCreateAlbumWithSelection: ((albumName: String, mediaIds: Set<String>) -> Unit)? = null,
    onCopySelection: ((List<LibraryMediaItem>) -> Unit)? = null,
    onExportSelection: ((List<LibraryMediaItem>) -> Unit)? = null,
    onSetSelectionPrivate: ((Set<String>, Boolean) -> Unit)? = null,
    onMoveSelectionToTrash: (Set<String>) -> Unit,
    initialSection: SmartGallerySection = SmartGallerySection.MEMORIES,
    modifier: Modifier = Modifier,
) {
    var activeSection by remember(initialSection) { mutableStateOf(initialSection) }
    var drilldownTitle by remember { mutableStateOf<String?>(null) }
    var drilldownItems by remember { mutableStateOf<List<LibraryMediaItem>>(emptyList()) }
    var drilldownSelection by remember { mutableStateOf(SelectionState()) }
    var ocrQuery by remember { mutableStateOf("") }

    val itemsById = remember(mediaItems) { mediaItems.associateBy { it.record.id } }

    if (drilldownTitle != null) {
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
                        drilldownTitle = null
                        drilldownItems = emptyList()
                        drilldownSelection = SelectionState()
                    },
                ) {
                    Text("Back")
                }
                Column {
                    Text(
                        text = drilldownTitle.orEmpty(),
                        style = MaterialTheme.typography.headlineSmall,
                    )
                    Text(
                        text = "${drilldownItems.size} item(s)",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(1.dp)
                    .background(MaterialTheme.colorScheme.outline),
            )
            DesktopPhotoGrid(
                items = drilldownItems,
                thumbnailSizeDp = thumbnailSizeDp,
                thumbnailLoader = thumbnailLoader,
                selectionState = drilldownSelection,
                onSelectionChange = { drilldownSelection = it },
                onOpenItem = { item -> onOpenItem(item, drilldownItems) },
                onEditItem = onEditItem,
                onShowInFolder = onShowInFolder,
                onShowInfo = { item -> onShowInfo(item, drilldownItems) },
                onToggleFavorite = onToggleFavorite,
                onSetSelectionFavorite = onSetSelectionFavorite,
                customAlbums = customAlbums,
                onAddSelectionToAlbum = onAddSelectionToAlbum,
                onCreateAlbumWithSelection = onCreateAlbumWithSelection,
                onCopySelection = onCopySelection,
                onExportSelection = onExportSelection,
                onSetSelectionPrivate = { ids -> onSetSelectionPrivate?.invoke(ids, true) },
                onMoveSelectionToTrash = onMoveSelectionToTrash,
                modifier = Modifier.weight(1f).fillMaxWidth(),
            )
        }
        return
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(PhotoSyncSpacing.xl),
        verticalArrangement = Arrangement.spacedBy(PhotoSyncSpacing.md),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Column {
                Text(
                    text = "Smart Gallery",
                    style = MaterialTheme.typography.headlineSmall,
                )
                val photoTotal = mediaItems.count { !it.isVideo }
                Text(
                    text = "${snapshot.indexedCount} / $photoTotal photos indexed locally · " +
                        "${AiModelLicenseRegistry.BUILTIN_V6_COMPONENTS.size} Apache-2.0 analyzers",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            OutlinedButton(
                enabled = !indexProgress.isRunning && mediaItems.any { !it.isVideo },
                onClick = onReindexLibrary,
            ) {
                Text(if (indexProgress.isRunning) "Indexing..." else "Re-index library")
            }
        }

        if (indexProgress.isRunning && indexProgress.totalCount > 0) {
            LinearProgressIndicator(
                progress = {
                    (indexProgress.indexedCount.toFloat() / indexProgress.totalCount.toFloat()).coerceIn(0f, 1f)
                },
                modifier = Modifier.fillMaxWidth(),
            )
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(PhotoSyncSpacing.sm),
        ) {
            SmartGallerySection.entries.forEach { section ->
                val countSuffix = when (section) {
                    SmartGallerySection.MEMORIES -> snapshot.memories.size
                    SmartGallerySection.AUTO_ALBUMS -> snapshot.autoAlbums.size
                    SmartGallerySection.FACES -> snapshot.faceGroups.size
                    SmartGallerySection.DUPLICATES -> snapshot.duplicateGroups.size
                    SmartGallerySection.BLURRY -> snapshot.blurryItems.size
                    SmartGallerySection.OCR -> snapshot.ocrItems.size
                }
                FilterChip(
                    selected = activeSection == section,
                    onClick = { activeSection = section },
                    label = { Text("${section.label} ($countSuffix)") },
                )
            }
        }

        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
            when (activeSection) {
                SmartGallerySection.MEMORIES -> {
                    if (snapshot.memories.isEmpty()) {
                        SmartEmptyNote("Add more photos over multiple dates to unlock Memories & Rewind highlights.")
                    } else {
                        LazyVerticalGrid(
                            columns = GridCells.Adaptive(minSize = 230.dp),
                            contentPadding = PaddingValues(vertical = PhotoSyncSpacing.sm),
                            horizontalArrangement = Arrangement.spacedBy(PhotoSyncSpacing.lg),
                            verticalArrangement = Arrangement.spacedBy(PhotoSyncSpacing.lg),
                        ) {
                            items(snapshot.memories, key = { it.id }) { memory ->
                                SmartCollectionCard(
                                    badge = memory.badge,
                                    title = memory.title,
                                    subtitle = memory.subtitle,
                                    countLabel = "${memory.items.size} photos",
                                    coverItem = memory.items.firstOrNull(),
                                    thumbnailLoader = thumbnailLoader,
                                    onClick = {
                                        drilldownTitle = memory.title
                                        drilldownItems = memory.items
                                    },
                                )
                            }
                        }
                    }
                }
                SmartGallerySection.AUTO_ALBUMS -> {
                    if (snapshot.autoAlbums.isEmpty()) {
                        SmartEmptyNote("Photos will be grouped automatically into Nature, Portraits, Documents, and Night albums after indexing.")
                    } else {
                        LazyVerticalGrid(
                            columns = GridCells.Adaptive(minSize = 220.dp),
                            contentPadding = PaddingValues(vertical = PhotoSyncSpacing.sm),
                            horizontalArrangement = Arrangement.spacedBy(PhotoSyncSpacing.lg),
                            verticalArrangement = Arrangement.spacedBy(PhotoSyncSpacing.lg),
                        ) {
                            items(snapshot.autoAlbums, key = { it.category }) { album ->
                                SmartCollectionCard(
                                    badge = "Auto Album",
                                    title = album.title,
                                    subtitle = album.subtitle,
                                    countLabel = "${album.items.size} photos",
                                    coverItem = album.items.firstOrNull(),
                                    thumbnailLoader = thumbnailLoader,
                                    onClick = {
                                        drilldownTitle = album.title
                                        drilldownItems = album.items
                                    },
                                )
                            }
                        }
                    }
                }
                SmartGallerySection.FACES -> {
                    if (snapshot.faceGroups.isEmpty()) {
                        SmartEmptyNote("No face clusters detected yet. Portraits with clear faces appear grouped here.")
                    } else {
                        LazyVerticalGrid(
                            columns = GridCells.Adaptive(minSize = 200.dp),
                            contentPadding = PaddingValues(vertical = PhotoSyncSpacing.sm),
                            horizontalArrangement = Arrangement.spacedBy(PhotoSyncSpacing.lg),
                            verticalArrangement = Arrangement.spacedBy(PhotoSyncSpacing.lg),
                        ) {
                            items(snapshot.faceGroups, key = { it.clusterId }) { group ->
                                val members = group.mediaIds.mapNotNull { itemsById[it] }
                                SmartCollectionCard(
                                    badge = "Person",
                                    title = group.label,
                                    subtitle = "${members.size} photo(s)",
                                    countLabel = "${members.size}",
                                    coverItem = members.firstOrNull(),
                                    thumbnailLoader = thumbnailLoader,
                                    onClick = {
                                        drilldownTitle = group.label
                                        drilldownItems = members
                                    },
                                )
                            }
                        }
                    }
                }
                SmartGallerySection.DUPLICATES -> {
                    if (snapshot.duplicateGroups.isEmpty()) {
                        SmartEmptyNote("No exact or near-duplicate photos found. Your library looks clean!")
                    } else {
                        LazyColumn(
                            verticalArrangement = Arrangement.spacedBy(PhotoSyncSpacing.md),
                            modifier = Modifier.fillMaxSize(),
                        ) {
                            items(snapshot.duplicateGroups, key = { it.groupId }) { group ->
                                val members = group.memberIds.mapNotNull { itemsById[it] }
                                val trashCandidateIds = group.memberIds.filter { it != group.keepMediaId }.toSet()
                                Surface(
                                    modifier = Modifier.fillMaxWidth(),
                                    shape = RoundedCornerShape(PhotoSyncRadiusTokens.CARD.dp),
                                    color = MaterialTheme.colorScheme.surface,
                                ) {
                                    Column(
                                        modifier = Modifier.padding(PhotoSyncSpacing.lg),
                                        verticalArrangement = Arrangement.spacedBy(PhotoSyncSpacing.md),
                                    ) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically,
                                        ) {
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(
                                                    text = "${group.reason} (${members.size} files)",
                                                    style = MaterialTheme.typography.titleSmall,
                                                    fontWeight = FontWeight.SemiBold,
                                                )
                                                Text(
                                                    text = "Keeping sharpest file; duplicate(s) move safely to 30-day Trash.",
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                )
                                            }
                                            if (trashCandidateIds.isNotEmpty()) {
                                                Button(onClick = { onMoveSelectionToTrash(trashCandidateIds) }) {
                                                    Text("Trash ${trashCandidateIds.size} duplicate(s)")
                                                }
                                            }
                                        }
                                        Row(
                                            horizontalArrangement = Arrangement.spacedBy(PhotoSyncSpacing.md),
                                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                                        ) {
                                            members.forEach { member ->
                                                val isKeeper = member.record.id == group.keepMediaId
                                                Column(
                                                    modifier = Modifier
                                                        .width(140.dp)
                                                        .clip(RoundedCornerShape(8.dp))
                                                        .border(
                                                            width = if (isKeeper) 2.dp else 1.dp,
                                                            color = if (isKeeper) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline,
                                                            shape = RoundedCornerShape(8.dp),
                                                        )
                                                        .clickable { onOpenItem(member, members) }
                                                        .padding(6.dp),
                                                    verticalArrangement = Arrangement.spacedBy(4.dp),
                                                ) {
                                                    SmartThumbBox(
                                                        item = member,
                                                        thumbnailLoader = thumbnailLoader,
                                                        modifier = Modifier.fillMaxWidth().aspectRatio(1f),
                                                    )
                                                    Text(
                                                        text = if (isKeeper) "Keep · ${member.record.fileName}" else "Duplicate · ${member.record.fileName}",
                                                        style = MaterialTheme.typography.bodySmall,
                                                        fontWeight = if (isKeeper) FontWeight.SemiBold else FontWeight.Normal,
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
                }
                SmartGallerySection.BLURRY -> {
                    if (snapshot.blurryItems.isEmpty()) {
                        SmartEmptyNote("No blurry photos flagged in your library.")
                    } else {
                        Column(
                            verticalArrangement = Arrangement.spacedBy(PhotoSyncSpacing.md),
                            modifier = Modifier.fillMaxSize(),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = "${snapshot.blurryItems.size} low-sharpness photo(s) detected",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                Button(
                                    onClick = {
                                        onMoveSelectionToTrash(snapshot.blurryItems.map { it.record.id }.toSet())
                                    },
                                ) {
                                    Text("Move all to Trash")
                                }
                            }
                            LazyVerticalGrid(
                                columns = GridCells.Adaptive(minSize = 180.dp),
                                contentPadding = PaddingValues(vertical = PhotoSyncSpacing.sm),
                                horizontalArrangement = Arrangement.spacedBy(PhotoSyncSpacing.md),
                                verticalArrangement = Arrangement.spacedBy(PhotoSyncSpacing.md),
                                modifier = Modifier.weight(1f).fillMaxWidth(),
                            ) {
                                items(snapshot.blurryItems, key = { it.record.id }) { blurry ->
                                    val score = smartIndexesById[blurry.record.id]?.blurScore ?: 0f
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(PhotoSyncRadiusTokens.CARD.dp))
                                            .background(MaterialTheme.colorScheme.surface)
                                            .clickable { onOpenItem(blurry, snapshot.blurryItems) }
                                            .padding(PhotoSyncSpacing.sm),
                                        verticalArrangement = Arrangement.spacedBy(4.dp),
                                    ) {
                                        SmartThumbBox(
                                            item = blurry,
                                            thumbnailLoader = thumbnailLoader,
                                            modifier = Modifier.fillMaxWidth().aspectRatio(1f),
                                        )
                                        Text(
                                            text = blurry.record.fileName,
                                            style = MaterialTheme.typography.bodySmall,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically,
                                        ) {
                                            Text(
                                                text = String.format(Locale.US, "Sharpness %.0f", score),
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.error,
                                            )
                                            OutlinedButton(
                                                onClick = { onMoveSelectionToTrash(setOf(blurry.record.id)) },
                                            ) {
                                                Text("Trash")
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
                SmartGallerySection.OCR -> {
                    val filteredOcr = remember(snapshot.ocrItems, ocrQuery, smartIndexesById) {
                        val q = ocrQuery.trim()
                        if (q.isEmpty()) snapshot.ocrItems
                        else snapshot.ocrItems.filter { item ->
                            val text = smartIndexesById[item.record.id]?.ocrText.orEmpty()
                            text.contains(q, ignoreCase = true) ||
                                item.record.fileName.contains(q, ignoreCase = true)
                        }
                    }
                    Column(
                        verticalArrangement = Arrangement.spacedBy(PhotoSyncSpacing.md),
                        modifier = Modifier.fillMaxSize(),
                    ) {
                        OutlinedTextField(
                            value = ocrQuery,
                            onValueChange = { ocrQuery = it },
                            modifier = Modifier.fillMaxWidth(),
                            label = { Text("Search text recognized in photos & documents") },
                            singleLine = true,
                        )
                        if (filteredOcr.isEmpty()) {
                            SmartEmptyNote("No photos with matching recognized text yet.")
                        } else {
                            LazyColumn(
                                verticalArrangement = Arrangement.spacedBy(PhotoSyncSpacing.sm),
                                modifier = Modifier.weight(1f).fillMaxWidth(),
                            ) {
                                items(filteredOcr, key = { it.record.id }) { doc ->
                                    val ocr = smartIndexesById[doc.record.id]?.ocrText.orEmpty()
                                    Surface(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(PhotoSyncRadiusTokens.CARD.dp))
                                            .clickable { onOpenItem(doc, filteredOcr) },
                                        color = MaterialTheme.colorScheme.surface,
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(PhotoSyncSpacing.md),
                                            horizontalArrangement = Arrangement.spacedBy(PhotoSyncSpacing.md),
                                            verticalAlignment = Alignment.CenterVertically,
                                        ) {
                                            SmartThumbBox(
                                                item = doc,
                                                thumbnailLoader = thumbnailLoader,
                                                modifier = Modifier.size(72.dp),
                                            )
                                            Column(
                                                modifier = Modifier.weight(1f),
                                                verticalArrangement = Arrangement.spacedBy(4.dp),
                                            ) {
                                                Text(
                                                    text = doc.record.fileName,
                                                    style = MaterialTheme.typography.titleSmall,
                                                    fontWeight = FontWeight.SemiBold,
                                                )
                                                Text(
                                                    text = ocr,
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                    maxLines = 2,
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
            }
        }
    }
}

@Composable
private fun SmartCollectionCard(
    badge: String,
    title: String,
    subtitle: String,
    countLabel: String,
    coverItem: LibraryMediaItem?,
    thumbnailLoader: ThumbnailBitmapLoader,
    onClick: () -> Unit,
) {
    val cardShape = RoundedCornerShape(PhotoSyncRadiusTokens.CARD.dp)
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(cardShape)
            .clickable(onClick = onClick),
        shape = cardShape,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
    ) {
        Column(modifier = Modifier.padding(PhotoSyncSpacing.sm)) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(1.3f)
                    .clip(RoundedCornerShape(8.dp)),
            ) {
                SmartThumbBox(
                    item = coverItem,
                    thumbnailLoader = thumbnailLoader,
                    modifier = Modifier.fillMaxSize(),
                )
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(6.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(MaterialTheme.colorScheme.background.copy(alpha = 0.8f))
                        .padding(horizontal = 7.dp, vertical = 2.dp),
                ) {
                    Text(
                        text = countLabel,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onBackground,
                    )
                }
            }
            Spacer(modifier = Modifier.height(PhotoSyncSpacing.sm))
            Text(
                text = badge.uppercase(Locale.US),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.primary,
                fontWeight = FontWeight.SemiBold,
            )
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun SmartThumbBox(
    item: LibraryMediaItem?,
    thumbnailLoader: ThumbnailBitmapLoader,
    modifier: Modifier = Modifier,
) {
    val bmp by produceState<ImageBitmap?>(
        initialValue = null,
        key1 = item?.record?.id,
        key2 = item?.record?.storedFilePath,
    ) {
        value = if (item != null) {
            thumbnailLoader.loadThumbnail(
                mediaId = item.record.id,
                storedFilePath = item.record.storedFilePath,
                mimeType = item.record.mimeType,
            )
        } else {
            null
        }
    }

    Box(
        modifier = modifier.background(MaterialTheme.colorScheme.background),
        contentAlignment = Alignment.Center,
    ) {
        val loaded = bmp
        if (loaded != null) {
            Image(
                bitmap = loaded,
                contentDescription = item?.record?.fileName ?: "Smart collection item",
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        } else {
            Icon(
                imageVector = PhotoSyncIcons.Smart,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(28.dp),
            )
        }
    }
}

@Composable
private fun SmartEmptyNote(message: String) {
    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = message,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}
