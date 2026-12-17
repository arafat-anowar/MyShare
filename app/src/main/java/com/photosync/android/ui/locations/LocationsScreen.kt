package com.photosync.android.ui.locations

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.outlined.Explore
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.Map
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.photosync.android.data.SyncMediaEntity
import com.photosync.android.media.GeoLocationCluster
import com.photosync.android.media.GpsCoordinateExtractor
import com.photosync.android.ui.components.ThumbnailRequests
import com.photosync.android.ui.components.rememberThumbnailRequest

/**
 * Displays geotagged library photos grouped by spatial area with an offline coordinate overview
 * and drill-down grid plus optional external map intent.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LocationsScreen(
    locatedMedia: List<SyncMediaEntity>,
    onBackClick: () -> Unit,
    onPhotoClick: (item: SyncMediaEntity, clusterKey: String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val clusters = remember(locatedMedia) {
        GpsCoordinateExtractor.clusterByArea(locatedMedia)
    }
    var selectedClusterKey by remember { mutableStateOf<String?>(null) }
    val selectedCluster = remember(clusters, selectedClusterKey) {
        clusters.firstOrNull { it.key == selectedClusterKey }
    }
    val context = LocalContext.current

    Scaffold(
        modifier = modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding(),
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = {
                    Text(selectedCluster?.label ?: "Locations")
                },
                navigationIcon = {
                    IconButton(
                        onClick = {
                            if (selectedCluster != null) {
                                selectedClusterKey = null
                            } else {
                                onBackClick()
                            }
                        },
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowLeft,
                            contentDescription = "Back",
                        )
                    }
                },
                actions = {
                    if (selectedCluster != null) {
                        IconButton(
                            onClick = {
                                openInMaps(
                                    context = context,
                                    lat = selectedCluster.centerLatitude,
                                    lon = selectedCluster.centerLongitude,
                                    label = selectedCluster.label,
                                )
                            },
                        ) {
                            Icon(Icons.Rounded.Map, contentDescription = "Open in Maps")
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background,
                ),
            )
        },
    ) { innerPadding ->
        if (clusters.isEmpty()) {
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
                        imageVector = Icons.Outlined.Explore,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(48.dp),
                    )
                    Text(
                        text = "No photo locations yet",
                        style = MaterialTheme.typography.titleMedium,
                    )
                    Text(
                        text = "Photos with GPS EXIF data are indexed locally as your library scans and will appear clustered here.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                    )
                }
            }
            return@Scaffold
        }

        if (selectedCluster != null) {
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
                    items = selectedCluster.items,
                    key = { it.mediaStoreId },
                    contentType = { if (it.isVideo) "video_location" else "photo_location" },
                ) { item ->
                    val request = rememberThumbnailRequest(
                        context = context,
                        contentUri = item.contentUri,
                        targetSizePx = ThumbnailRequests.GRID_THUMB_PX,
                    )
                    AsyncImage(
                        model = request,
                        contentDescription = item.displayName,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .aspectRatio(1f)
                            .clickable { onPhotoClick(item, selectedCluster.key) },
                    )
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                item(key = "overview_map") {
                    LocationScatterOverview(
                        clusters = clusters,
                        totalGeotagged = locatedMedia.size,
                    )
                }
                items(clusters, key = { it.key }) { cluster ->
                    LocationClusterCard(
                        cluster = cluster,
                        onClick = { selectedClusterKey = cluster.key },
                        onOpenMaps = {
                            openInMaps(
                                context = context,
                                lat = cluster.centerLatitude,
                                lon = cluster.centerLongitude,
                                label = cluster.label,
                            )
                        },
                    )
                }
            }
        }
    }
}

@Composable
private fun LocationScatterOverview(
    clusters: List<GeoLocationCluster>,
    totalGeotagged: Int,
) {
    val primary = MaterialTheme.colorScheme.primary
    val secondary = MaterialTheme.colorScheme.secondary
    val gridColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f)

    Surface(
        shape = RoundedCornerShape(22.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(150.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(
                        Brush.linearGradient(
                            colors = listOf(
                                primary.copy(alpha = 0.14f),
                                secondary.copy(alpha = 0.12f),
                            ),
                        ),
                    ),
            ) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val cols = 5
                    val rows = 3
                    for (c in 1 until cols) {
                        val x = size.width * (c / cols.toFloat())
                        drawLine(gridColor, Offset(x, 0f), Offset(x, size.height), strokeWidth = 1.5f)
                    }
                    for (r in 1 until rows) {
                        val y = size.height * (r / rows.toFloat())
                        drawLine(gridColor, Offset(0f, y), Offset(size.width, y), strokeWidth = 1.5f)
                    }

                    val minLat = clusters.minOf { it.centerLatitude }
                    val maxLat = clusters.maxOf { it.centerLatitude }
                    val minLon = clusters.minOf { it.centerLongitude }
                    val maxLon = clusters.maxOf { it.centerLongitude }
                    val latSpan = (maxLat - minLat).takeIf { it > 0.001 } ?: 1.0
                    val lonSpan = (maxLon - minLon).takeIf { it > 0.001 } ?: 1.0
                    val pad = 32f

                    clusters.forEach { cluster ->
                        val nx = if (clusters.size == 1) 0.5f else ((cluster.centerLongitude - minLon) / lonSpan).toFloat()
                        val ny = if (clusters.size == 1) 0.5f else 1f - ((cluster.centerLatitude - minLat) / latSpan).toFloat()
                        val cx = pad + nx * (size.width - pad * 2f)
                        val cy = pad + ny * (size.height - pad * 2f)
                        val radius = (10f + cluster.items.size.coerceAtMost(20) * 1.1f)
                        drawCircle(primary.copy(alpha = 0.25f), radius = radius * 1.6f, center = Offset(cx, cy))
                        drawCircle(primary, radius = radius, center = Offset(cx, cy))
                    }
                }
            }
            Spacer(modifier = Modifier.height(10.dp))
            Text(
                text = "$totalGeotagged geotagged items across ${clusters.size} area(s)",
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
                text = "Tap a location below to browse its photos",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun LocationClusterCard(
    cluster: GeoLocationCluster,
    onClick: () -> Unit,
    onOpenMaps: () -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            AsyncImage(
                model = cluster.coverItem.contentUri,
                contentDescription = cluster.label,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .size(58.dp)
                    .clip(RoundedCornerShape(14.dp)),
            )
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.LocationOn,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(16.dp),
                    )
                    Text(
                        text = cluster.label,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Text(
                    text = "${cluster.items.size} item(s) • ${cluster.coverItem.albumName}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            IconButton(onClick = onOpenMaps) {
                Icon(
                    imageVector = Icons.Rounded.Map,
                    contentDescription = "Open in Maps",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

private fun openInMaps(
    context: android.content.Context,
    lat: Double,
    lon: Double,
    label: String,
) {
    val encoded = Uri.encode(label)
    val uri = Uri.parse("geo:$lat,$lon?q=$lat,$lon($encoded)")
    val intent = Intent(Intent.ACTION_VIEW, uri).apply {
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    runCatching { context.startActivity(intent) }
}
