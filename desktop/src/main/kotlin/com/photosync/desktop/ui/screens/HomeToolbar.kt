package com.photosync.desktop.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.unit.dp
import com.photosync.desktop.data.DateRangePreset
import com.photosync.desktop.data.DeviceFilterOption
import com.photosync.desktop.data.MediaSearchFilter
import com.photosync.desktop.data.MediaTypeFilter
import com.photosync.desktop.ui.components.PhotoSyncIcons
import com.photosync.desktop.ui.theme.LocalSyncStatusColors
import com.photosync.desktop.ui.theme.PhotoSyncSpacing
import com.photosync.shared.design.PhotoSyncRadiusTokens

object GridSizeMetrics {
    const val MIN_DP = 120f
    const val MAX_DP = 280f
    const val DEFAULT_DP = 180f
    const val GAP_DP = 4
    const val WHEEL_STEP_DP = 16f

    fun clamp(sizeDp: Float): Float = sizeDp.coerceIn(MIN_DP, MAX_DP)

    fun adjustByWheel(currentSizeDp: Float, scrollDeltaY: Float): Float {
        // Negative scrollDeltaY typically means wheel up (zoom in / larger thumbnails).
        val step = if (scrollDeltaY < 0f) WHEEL_STEP_DP else -WHEEL_STEP_DP
        return clamp(currentSizeDp + step)
    }
}

enum class PhoneConnectionStatus(val label: String) {
    NO_PHONE("No phone paired"),
    OFFLINE("Phone offline"),
    ONLINE("Phone connected"),
    SYNCING("Syncing"),
    PAUSED("Sync paused"),
}

@Composable
fun HomeToolbar(
    searchFilter: MediaSearchFilter,
    onSearchFilterChange: (MediaSearchFilter) -> Unit,
    filtersExpanded: Boolean,
    onToggleFiltersExpanded: () -> Unit,
    availableAlbums: List<String>,
    availableDevices: List<DeviceFilterOption>,
    filteredCount: Int,
    totalCount: Int,
    thumbnailSizeDp: Float,
    onThumbnailSizeChange: (Float) -> Unit,
    connectionStatus: PhoneConnectionStatus,
    modifier: Modifier = Modifier,
) {
    val activeNonQueryCount = countNonQueryFilters(searchFilter)
    val showFilterBar = filtersExpanded || searchFilter.hasNonQueryFilters

    Surface(
        modifier = modifier.fillMaxWidth(),
        color = MaterialTheme.colorScheme.background,
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(60.dp)
                    .padding(horizontal = PhotoSyncSpacing.lg),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(PhotoSyncSpacing.md),
            ) {
                SearchField(
                    query = searchFilter.query,
                    onQueryChange = { onSearchFilterChange(searchFilter.copy(query = it)) },
                    modifier = Modifier.weight(1f).widthIn(max = 360.dp),
                )

                FilterChip(
                    selected = showFilterBar || activeNonQueryCount > 0,
                    onClick = onToggleFiltersExpanded,
                    label = {
                        Text(
                            if (activeNonQueryCount > 0) "Filters ($activeNonQueryCount)" else "Filters",
                        )
                    },
                )

                Spacer(modifier = Modifier.weight(0.2f))

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(PhotoSyncSpacing.sm),
                ) {
                    Text(
                        text = "${thumbnailSizeDp.toInt()} dp",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Slider(
                        value = thumbnailSizeDp,
                        onValueChange = { onThumbnailSizeChange(GridSizeMetrics.clamp(it)) },
                        valueRange = GridSizeMetrics.MIN_DP..GridSizeMetrics.MAX_DP,
                        modifier = Modifier.width(128.dp),
                    )
                }

                PhoneStatusPill(status = connectionStatus)
            }

            if (showFilterBar) {
                SearchFilterBar(
                    searchFilter = searchFilter,
                    onSearchFilterChange = onSearchFilterChange,
                    availableAlbums = availableAlbums,
                    availableDevices = availableDevices,
                    filteredCount = filteredCount,
                    totalCount = totalCount,
                )
            }
        }
    }
}

private fun countNonQueryFilters(filter: MediaSearchFilter): Int {
    var count = 0
    if (filter.mediaType != MediaTypeFilter.ALL) count++
    if (filter.datePreset != DateRangePreset.ANY_TIME) count++
    if (!filter.albumName.isNullOrBlank()) count++
    if (!filter.deviceId.isNullOrBlank()) count++
    if (!filter.smartCategory.isNullOrBlank()) count++
    if (!filter.faceClusterId.isNullOrBlank()) count++
    if (filter.onlyBlurry) count++
    return count
}

@Composable
private fun SearchFilterBar(
    searchFilter: MediaSearchFilter,
    onSearchFilterChange: (MediaSearchFilter) -> Unit,
    availableAlbums: List<String>,
    availableDevices: List<DeviceFilterOption>,
    filteredCount: Int,
    totalCount: Int,
) {
    var dateMenuExpanded by remember { mutableStateOf(false) }
    var albumMenuExpanded by remember { mutableStateOf(false) }
    var deviceMenuExpanded by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(
                start = PhotoSyncSpacing.lg,
                end = PhotoSyncSpacing.lg,
                bottom = PhotoSyncSpacing.md,
            ),
        verticalArrangement = Arrangement.spacedBy(PhotoSyncSpacing.sm),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(PhotoSyncSpacing.sm),
        ) {
            MediaTypeFilter.entries.forEach { mediaType ->
                FilterChip(
                    selected = searchFilter.mediaType == mediaType,
                    onClick = { onSearchFilterChange(searchFilter.copy(mediaType = mediaType)) },
                    label = { Text(mediaType.label) },
                )
            }

            Box {
                FilterChip(
                    selected = searchFilter.datePreset != DateRangePreset.ANY_TIME,
                    onClick = { dateMenuExpanded = true },
                    label = { Text(searchFilter.datePreset.label) },
                )
                DropdownMenu(
                    expanded = dateMenuExpanded,
                    onDismissRequest = { dateMenuExpanded = false },
                ) {
                    DateRangePreset.entries.forEach { preset ->
                        DropdownMenuItem(
                            text = { Text(preset.label) },
                            onClick = {
                                dateMenuExpanded = false
                                onSearchFilterChange(searchFilter.copy(datePreset = preset))
                            },
                        )
                    }
                }
            }

            if (availableAlbums.isNotEmpty()) {
                Box {
                    FilterChip(
                        selected = !searchFilter.albumName.isNullOrBlank(),
                        onClick = { albumMenuExpanded = true },
                        label = { Text(searchFilter.albumName ?: "All albums") },
                    )
                    DropdownMenu(
                        expanded = albumMenuExpanded,
                        onDismissRequest = { albumMenuExpanded = false },
                    ) {
                        DropdownMenuItem(
                            text = { Text("All albums") },
                            onClick = {
                                albumMenuExpanded = false
                                onSearchFilterChange(searchFilter.copy(albumName = null))
                            },
                        )
                        availableAlbums.forEach { album ->
                            DropdownMenuItem(
                                text = { Text(album) },
                                onClick = {
                                    albumMenuExpanded = false
                                    onSearchFilterChange(searchFilter.copy(albumName = album))
                                },
                            )
                        }
                    }
                }
            }

            if (availableDevices.isNotEmpty()) {
                val activeDeviceLabel = availableDevices
                    .firstOrNull { it.deviceId == searchFilter.deviceId }
                    ?.displayName
                    ?: "All phones"
                Box {
                    FilterChip(
                        selected = !searchFilter.deviceId.isNullOrBlank(),
                        onClick = { deviceMenuExpanded = true },
                        label = { Text(activeDeviceLabel) },
                    )
                    DropdownMenu(
                        expanded = deviceMenuExpanded,
                        onDismissRequest = { deviceMenuExpanded = false },
                    ) {
                        DropdownMenuItem(
                            text = { Text("All phones") },
                            onClick = {
                                deviceMenuExpanded = false
                                onSearchFilterChange(searchFilter.copy(deviceId = null))
                            },
                        )
                        availableDevices.forEach { device ->
                            DropdownMenuItem(
                                text = { Text(device.displayName) },
                                onClick = {
                                    deviceMenuExpanded = false
                                    onSearchFilterChange(searchFilter.copy(deviceId = device.deviceId))
                                },
                            )
                        }
                    }
                }
            }

            FilterChip(
                selected = searchFilter.onlyBlurry,
                onClick = { onSearchFilterChange(searchFilter.copy(onlyBlurry = !searchFilter.onlyBlurry)) },
                label = { Text("Blurry") },
            )

            listOf("Portraits", "Nature", "Documents", "Screenshots").forEach { cat ->
                FilterChip(
                    selected = searchFilter.smartCategory == cat,
                    onClick = {
                        val next = if (searchFilter.smartCategory == cat) null else cat
                        onSearchFilterChange(searchFilter.copy(smartCategory = next))
                    },
                    label = { Text(cat) },
                )
            }

            if (searchFilter.hasActiveCriteria) {
                Text(
                    text = "$filteredCount of $totalCount",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = PhotoSyncSpacing.xs),
                )
                TextButton(
                    onClick = { onSearchFilterChange(MediaSearchFilter()) },
                ) {
                    Text("Reset")
                }
            }
        }

        if (searchFilter.datePreset == DateRangePreset.CUSTOM) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(PhotoSyncSpacing.sm),
            ) {
                CompactDateField(
                    placeholder = "From (YYYY-MM-DD)",
                    value = searchFilter.customStartDateText,
                    onValueChange = { onSearchFilterChange(searchFilter.copy(customStartDateText = it)) },
                    modifier = Modifier.width(172.dp),
                )
                Text(
                    text = "to",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                CompactDateField(
                    placeholder = "To (YYYY-MM-DD)",
                    value = searchFilter.customEndDateText,
                    onValueChange = { onSearchFilterChange(searchFilter.copy(customEndDateText = it)) },
                    modifier = Modifier.width(172.dp),
                )
            }
        }
    }
}

@Composable
private fun CompactDateField(
    placeholder: String,
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val shape = RoundedCornerShape(PhotoSyncRadiusTokens.CARD.dp)
    Box(
        modifier = modifier
            .height(32.dp)
            .clip(shape)
            .background(MaterialTheme.colorScheme.surface)
            .border(1.dp, MaterialTheme.colorScheme.outline, shape)
            .padding(horizontal = PhotoSyncSpacing.sm),
        contentAlignment = Alignment.CenterStart,
    ) {
        if (value.isEmpty()) {
            Text(
                text = placeholder,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        BasicTextField(
            value = value,
            onValueChange = onValueChange,
            singleLine = true,
            textStyle = MaterialTheme.typography.bodySmall.copy(
                color = MaterialTheme.colorScheme.onSurface,
            ),
            cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

@Composable
private fun SearchField(
    query: String,
    onQueryChange: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    var focused by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(20.dp)
    val borderColor = if (focused || query.isNotEmpty()) {
        MaterialTheme.colorScheme.primary.copy(alpha = 0.75f)
    } else {
        MaterialTheme.colorScheme.outline
    }
    Row(
        modifier = modifier
            .height(38.dp)
            .clip(shape)
            .background(MaterialTheme.colorScheme.surface)
            .border(if (focused) 1.5.dp else 1.dp, borderColor, shape)
            .padding(horizontal = PhotoSyncSpacing.md),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(PhotoSyncSpacing.sm),
    ) {
        Icon(
            imageVector = PhotoSyncIcons.Search,
            contentDescription = "Search",
            tint = if (focused) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(16.dp),
        )
        Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
            if (query.isEmpty()) {
                Text(
                    text = "Search photos, OCR text, tags, albums...",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            BasicTextField(
                value = query,
                onValueChange = onQueryChange,
                singleLine = true,
                textStyle = MaterialTheme.typography.bodyMedium.copy(
                    color = MaterialTheme.colorScheme.onSurface,
                ),
                cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                modifier = Modifier
                    .fillMaxWidth()
                    .onFocusChanged { focused = it.isFocused },
            )
        }
        if (query.isNotEmpty()) {
            Text(
                text = "Clear",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier
                    .clip(RoundedCornerShape(4.dp))
                    .clickable { onQueryChange("") }
                    .padding(horizontal = 4.dp, vertical = 2.dp),
            )
        }
    }
}

@Composable
private fun PhoneStatusPill(status: PhoneConnectionStatus) {
    val statusColors = LocalSyncStatusColors.current
    val dotColor = when (status) {
        PhoneConnectionStatus.ONLINE -> statusColors.synced
        PhoneConnectionStatus.SYNCING -> MaterialTheme.colorScheme.primary
        PhoneConnectionStatus.OFFLINE -> statusColors.pending
        PhoneConnectionStatus.PAUSED -> statusColors.pending
        PhoneConnectionStatus.NO_PHONE -> MaterialTheme.colorScheme.onSurfaceVariant
    }

    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(PhotoSyncRadiusTokens.CARD.dp))
            .background(MaterialTheme.colorScheme.surface)
            .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(PhotoSyncRadiusTokens.CARD.dp))
            .padding(horizontal = PhotoSyncSpacing.md, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(PhotoSyncSpacing.sm),
    ) {
        Box(
            modifier = Modifier
                .size(8.dp)
                .clip(CircleShape)
                .background(dotColor),
        )
        Text(
            text = status.label,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurface,
        )
    }
}
