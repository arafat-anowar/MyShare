package com.photosync.desktop.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.photosync.desktop.data.CustomAlbumRecord
import com.photosync.desktop.data.LibraryMediaItem
import com.photosync.desktop.ui.components.PhotoSyncIcons
import com.photosync.desktop.ui.components.ThumbnailBitmapLoader
import com.photosync.desktop.ui.theme.PhotoSyncSpacing
import com.photosync.shared.design.PhotoSyncRadiusTokens
import java.awt.Desktop
import java.net.URI
import java.util.Locale
import kotlin.math.hypot
import kotlin.math.roundToLong

data class LocationCluster(
    val id: String,
    val latitude: Double,
    val longitude: Double,
    val label: String,
    val coverItem: LibraryMediaItem,
    val items: List<LibraryMediaItem>,
)

object PhotoLocationsOrganizer {

    fun clusterByLocation(
        items: List<LibraryMediaItem>,
        cellSizeDegrees: Double = 0.05,
    ): List<LocationCluster> {
        val geotagged = items.filter { it.hasLocation }
        if (geotagged.isEmpty()) return emptyList()
        val scale = (1.0 / cellSizeDegrees).coerceAtLeast(1.0)
        return geotagged
            .groupBy { item ->
                val latBucket = ((item.latitude ?: 0.0) * scale).roundToLong()
                val lonBucket = ((item.longitude ?: 0.0) * scale).roundToLong()
                "$latBucket:$lonBucket"
            }
            .entries
            .map { (bucketId, bucketItems) ->
                val sorted = bucketItems.sortedByDescending { it.effectiveTimestampMillis }
                val avgLat = sorted.mapNotNull { it.latitude }.average()
                val avgLon = sorted.mapNotNull { it.longitude }.average()
                LocationCluster(
                    id = bucketId,
                    latitude = avgLat,
                    longitude = avgLon,
                    label = PhotoInfoFormatter.formatCoordinates(avgLat, avgLon),
                    coverItem = sorted.first(),
                    items = sorted,
                )
            }
            .sortedWith(compareByDescending<LocationCluster> { it.items.size }.thenBy { it.label })
    }

    fun projectToCanvas(
        latitude: Double,
        longitude: Double,
        widthPx: Float,
        heightPx: Float,
    ): Offset {
        val x = (((longitude + 180.0) / 360.0).coerceIn(0.0, 1.0) * widthPx).toFloat()
        val y = (((90.0 - latitude) / 180.0).coerceIn(0.0, 1.0) * heightPx).toFloat()
        return Offset(x, y)
    }

    fun externalMapUrl(latitude: Double, longitude: Double): String = String.format(
        Locale.US,
        "https://www.openstreetmap.org/?mlat=%.5f&mlon=%.5f#map=13/%.5f/%.5f",
        latitude,
        longitude,
        latitude,
        longitude,
    )
}

@Composable
fun LocationsScreen(
    mediaItems: List<LibraryMediaItem>,
    customAlbums: List<CustomAlbumRecord> = emptyList(),
    thumbnailLoader: ThumbnailBitmapLoader,
    thumbnailSizeDp: Float,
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
    onMoveSelectionToTrash: ((Set<String>) -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val clusters = remember(mediaItems) { PhotoLocationsOrganizer.clusterByLocation(mediaItems) }
    var highlightedClusterId by remember(clusters) { mutableStateOf(clusters.firstOrNull()?.id) }
    var openClusterId by remember { mutableStateOf<String?>(null) }
    var selectionState by remember { mutableStateOf(SelectionState()) }

    val openCluster = openClusterId?.let { id -> clusters.firstOrNull { it.id == id } }
    if (openCluster != null) {
        Column(modifier = modifier.fillMaxSize()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = PhotoSyncSpacing.xl, vertical = PhotoSyncSpacing.lg),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(PhotoSyncSpacing.md),
                ) {
                    OutlinedButton(
                        onClick = {
                            openClusterId = null
                            selectionState = SelectionState()
                        },
                    ) {
                        Text("Back")
                    }
                    Column {
                        Text(
                            text = openCluster.label,
                            style = MaterialTheme.typography.headlineSmall,
                        )
                        Text(
                            text = if (openCluster.items.size == 1) "1 photo" else "${openCluster.items.size} photos",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                OutlinedButton(
                    onClick = {
                        runCatching {
                            if (Desktop.isDesktopSupported()) {
                                Desktop.getDesktop().browse(URI(PhotoLocationsOrganizer.externalMapUrl(openCluster.latitude, openCluster.longitude)))
                            }
                        }
                    },
                ) {
                    Text("Open on OpenStreetMap")
                }
            }

            DesktopPhotoGrid(
                items = openCluster.items,
                thumbnailSizeDp = thumbnailSizeDp,
                thumbnailLoader = thumbnailLoader,
                selectionState = selectionState,
                onSelectionChange = { selectionState = it },
                onOpenItem = { item -> onOpenItem(item, openCluster.items) },
                onEditItem = onEditItem,
                onShowInFolder = onShowInFolder,
                onShowInfo = { item -> onShowInfo(item, openCluster.items) },
                onToggleFavorite = onToggleFavorite,
                onSetSelectionFavorite = onSetSelectionFavorite,
                customAlbums = customAlbums,
                onAddSelectionToAlbum = onAddSelectionToAlbum,
                onCreateAlbumWithSelection = onCreateAlbumWithSelection,
                onCopySelection = onCopySelection,
                onExportSelection = onExportSelection,
                onMoveSelectionToTrash = onMoveSelectionToTrash,
                modifier = Modifier.weight(1f).fillMaxWidth(),
            )
        }
        return
    }

    if (clusters.isEmpty()) {
        Column(
            modifier = modifier.fillMaxSize().padding(PhotoSyncSpacing.xl),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Icon(
                imageVector = PhotoSyncIcons.Location,
                contentDescription = "Locations",
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(32.dp),
            )
            Spacer(modifier = Modifier.height(PhotoSyncSpacing.md))
            Text(
                text = "Photo Locations",
                style = MaterialTheme.typography.headlineSmall,
            )
            Spacer(modifier = Modifier.height(PhotoSyncSpacing.xs))
            Text(
                text = "Photos with EXIF GPS coordinates will be clustered on the map here.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        return
    }

    val totalGeotagged = remember(clusters) { clusters.sumOf { it.items.size } }
    val selectedCluster = clusters.firstOrNull { it.id == highlightedClusterId } ?: clusters.first()

    Column(
        modifier = modifier.fillMaxSize().padding(PhotoSyncSpacing.xl),
        verticalArrangement = Arrangement.spacedBy(PhotoSyncSpacing.lg),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Column {
                Text(
                    text = "Photo Locations",
                    style = MaterialTheme.typography.headlineSmall,
                )
                Text(
                    text = "$totalGeotagged geotagged items across ${clusters.size} places (rendered locally)",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Button(onClick = { openClusterId = selectedCluster.id }) {
                Text("Open selected place (${selectedCluster.items.size})")
            }
        }

        Row(
            modifier = Modifier.weight(1f).fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(PhotoSyncSpacing.lg),
        ) {
            OfflineLocationMapCanvas(
                clusters = clusters,
                highlightedClusterId = selectedCluster.id,
                onSelectCluster = { cluster -> highlightedClusterId = cluster.id },
                onOpenCluster = { cluster -> openClusterId = cluster.id },
                modifier = Modifier.weight(1.4f).fillMaxHeight(),
            )

            LazyColumn(
                modifier = Modifier.weight(1f).fillMaxHeight(),
                contentPadding = PaddingValues(vertical = PhotoSyncSpacing.xs),
                verticalArrangement = Arrangement.spacedBy(PhotoSyncSpacing.sm),
            ) {
                items(items = clusters, key = { it.id }) { cluster ->
                    LocationClusterCard(
                        cluster = cluster,
                        selected = cluster.id == selectedCluster.id,
                        thumbnailLoader = thumbnailLoader,
                        onSelect = { highlightedClusterId = cluster.id },
                        onOpen = { openClusterId = cluster.id },
                    )
                }
            }
        }
    }
}

@Composable
private fun OfflineLocationMapCanvas(
    clusters: List<LocationCluster>,
    highlightedClusterId: String?,
    onSelectCluster: (LocationCluster) -> Unit,
    onOpenCluster: (LocationCluster) -> Unit,
    modifier: Modifier = Modifier,
) {
    var canvasSize by remember { mutableStateOf(IntSize.Zero) }
    val shape = RoundedCornerShape(PhotoSyncRadiusTokens.CARD.dp)
    val primaryColor = MaterialTheme.colorScheme.primary

    Box(
        modifier = modifier
            .clip(shape)
            .background(Color(0xFF0F1722))
            .border(1.dp, MaterialTheme.colorScheme.outline, shape)
            .onSizeChanged { canvasSize = it }
            .pointerInput(clusters, canvasSize) {
                detectTapGestures { tapOffset ->
                    if (canvasSize.width <= 0 || canvasSize.height <= 0) return@detectTapGestures
                    val nearest = clusters.minByOrNull { cluster ->
                        val p = PhotoLocationsOrganizer.projectToCanvas(
                            cluster.latitude,
                            cluster.longitude,
                            canvasSize.width.toFloat(),
                            canvasSize.height.toFloat(),
                        )
                        hypot((p.x - tapOffset.x).toDouble(), (p.y - tapOffset.y).toDouble())
                    }
                    if (nearest != null) {
                        val p = PhotoLocationsOrganizer.projectToCanvas(
                            nearest.latitude,
                            nearest.longitude,
                            canvasSize.width.toFloat(),
                            canvasSize.height.toFloat(),
                        )
                        val dist = hypot((p.x - tapOffset.x).toDouble(), (p.y - tapOffset.y).toDouble())
                        if (dist <= 36.0) {
                            if (nearest.id == highlightedClusterId) {
                                onOpenCluster(nearest)
                            } else {
                                onSelectCluster(nearest)
                            }
                        }
                    }
                }
            },
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            val gridLine = Color(0xFF1E293B)
            val axisLine = Color(0xFF334155)

            // Latitude lines every 30 deg
            for (lat in -60..60 step 30) {
                val y = ((90.0 - lat) / 180.0 * h).toFloat()
                drawLine(
                    color = if (lat == 0) axisLine else gridLine,
                    start = Offset(0f, y),
                    end = Offset(w, y),
                    strokeWidth = if (lat == 0) 1.5f else 1f,
                )
            }
            // Longitude lines every 30 deg
            for (lon in -150..150 step 30) {
                val x = ((lon + 180.0) / 360.0 * w).toFloat()
                drawLine(
                    color = if (lon == 0) axisLine else gridLine,
                    start = Offset(x, 0f),
                    end = Offset(x, h),
                    strokeWidth = if (lon == 0) 1.5f else 1f,
                )
            }

            clusters.forEach { cluster ->
                val center = PhotoLocationsOrganizer.projectToCanvas(cluster.latitude, cluster.longitude, w, h)
                val radius = (8f + cluster.items.size.coerceAtMost(24) * 0.7f)
                val isHighlighted = cluster.id == highlightedClusterId
                if (isHighlighted) {
                    drawCircle(
                        color = primaryColor.copy(alpha = 0.28f),
                        radius = radius + 9f,
                        center = center,
                    )
                }
                drawCircle(
                    color = if (isHighlighted) primaryColor else Color(0xFF60A5FA),
                    radius = radius,
                    center = center,
                )
                drawCircle(
                    color = Color.White,
                    radius = 3.5f,
                    center = center,
                )
            }
        }

        val active = clusters.firstOrNull { it.id == highlightedClusterId }
        if (active != null) {
            Surface(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(PhotoSyncSpacing.md),
                shape = RoundedCornerShape(8.dp),
                color = Color(0xCC0A0E14),
            ) {
                Text(
                    text = "${active.label}  ·  ${if (active.items.size == 1) "1 photo" else "${active.items.size} photos"} (click pin again to open)",
                    style = MaterialTheme.typography.bodySmall,
                    color = Color(0xFFE8EDF4),
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                )
            }
        }
    }
}

@Composable
private fun LocationClusterCard(
    cluster: LocationCluster,
    selected: Boolean,
    thumbnailLoader: ThumbnailBitmapLoader,
    onSelect: () -> Unit,
    onOpen: () -> Unit,
) {
    val coverBitmap by produceState<ImageBitmap?>(
        initialValue = null,
        key1 = cluster.coverItem.record.id,
        key2 = cluster.coverItem.record.storedFilePath,
    ) {
        value = thumbnailLoader.loadThumbnail(
            mediaId = cluster.coverItem.record.id,
            storedFilePath = cluster.coverItem.record.storedFilePath,
            mimeType = cluster.coverItem.record.mimeType,
        )
    }

    val shape = RoundedCornerShape(PhotoSyncRadiusTokens.CARD.dp)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(MaterialTheme.colorScheme.surface)
            .border(
                width = if (selected) 1.5.dp else 1.dp,
                color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline,
                shape = shape,
            )
            .clickable { onSelect() }
            .padding(PhotoSyncSpacing.sm),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(PhotoSyncSpacing.md),
    ) {
        Box(
            modifier = Modifier
                .size(56.dp)
                .clip(RoundedCornerShape(PhotoSyncRadiusTokens.THUMBNAIL.dp))
                .background(MaterialTheme.colorScheme.background),
            contentAlignment = Alignment.Center,
        ) {
            val loaded = coverBitmap
            if (loaded != null) {
                Image(
                    bitmap = loaded,
                    contentDescription = cluster.label,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            } else {
                Icon(
                    imageVector = PhotoSyncIcons.Location,
                    contentDescription = cluster.label,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(22.dp),
                )
            }
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = cluster.label,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = if (cluster.items.size == 1) "1 photo" else "${cluster.items.size} photos",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        OutlinedButton(onClick = onOpen) {
            Text("View")
        }
    }
}
