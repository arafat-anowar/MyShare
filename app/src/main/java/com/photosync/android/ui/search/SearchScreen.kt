package com.photosync.android.ui.search

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.photosync.android.data.SyncMediaEntity
import com.photosync.android.data.SyncStatus
import com.photosync.android.search.DateRangeFilter
import com.photosync.android.search.MediaSearchEngine
import com.photosync.android.search.MediaSearchQuery
import com.photosync.android.search.MediaTypeFilter
import com.photosync.android.search.SmartCategoryFilter
import com.photosync.android.ui.home.PhotoGridItemCell
import com.photosync.android.ui.theme.PhotoSyncTheme

/**
 * Full-library search screen with live semantic query filtering (scenes, OCR text, people,
 * filenames, dates), smart category chips, type/status/date chips, and album suggestions.
 */
@Composable
fun SearchScreen(
    allItems: List<SyncMediaEntity>,
    query: MediaSearchQuery,
    personLabelsByMediaId: Map<Long, List<String>> = emptyMap(),
    onQueryChange: (MediaSearchQuery) -> Unit,
    onBackClick: () -> Unit,
    onPhotoClick: (SyncMediaEntity) -> Unit,
    modifier: Modifier = Modifier,
) {
    val topAlbums = remember(allItems) { MediaSearchEngine.extractTopAlbums(allItems) }
    val results = remember(allItems, query, personLabelsByMediaId) {
        MediaSearchEngine.filter(
            items = allItems,
            query = query,
            personLabelsByMediaId = personLabelsByMediaId,
        )
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding()
            .navigationBarsPadding(),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.surface,
                modifier = Modifier
                    .size(44.dp)
                    .clip(CircleShape)
                    .clickable(onClick = onBackClick),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowLeft,
                        contentDescription = "Back",
                        tint = MaterialTheme.colorScheme.onBackground,
                    )
                }
            }

            OutlinedTextField(
                value = query.text,
                onValueChange = { onQueryChange(query.copy(text = it)) },
                placeholder = { Text("Search scenes, text, people, albums...") },
                singleLine = true,
                shape = RoundedCornerShape(26.dp),
                leadingIcon = {
                    Icon(
                        imageVector = Icons.Rounded.Search,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                },
                trailingIcon = {
                    if (query.text.isNotEmpty()) {
                        IconButton(onClick = { onQueryChange(query.copy(text = "")) }) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = "Clear search text",
                            )
                        }
                    }
                },
                colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = MaterialTheme.colorScheme.surface,
                    unfocusedContainerColor = MaterialTheme.colorScheme.surface,
                    focusedBorderColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.45f),
                    unfocusedBorderColor = MaterialTheme.colorScheme.surface,
                ),
                modifier = Modifier.weight(1f),
            )
        }

        // Row 1: Media type + sync status chips
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 14.dp, vertical = 2.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            MediaTypeFilter.entries.forEach { type ->
                SearchFilterChip(
                    selected = query.typeFilter == type,
                    label = type.label,
                    onClick = { onQueryChange(query.copy(typeFilter = type)) },
                )
            }
            SyncStatusFilterChip(
                selected = query.syncStatus == SyncStatus.SYNCED,
                label = "Synced",
                onClick = {
                    onQueryChange(
                        query.copy(
                            syncStatus = if (query.syncStatus == SyncStatus.SYNCED) null else SyncStatus.SYNCED,
                        ),
                    )
                },
            )
            SyncStatusFilterChip(
                selected = query.syncStatus == SyncStatus.PENDING,
                label = "Pending",
                onClick = {
                    onQueryChange(
                        query.copy(
                            syncStatus = if (query.syncStatus == SyncStatus.PENDING) null else SyncStatus.PENDING,
                        ),
                    )
                },
            )
            SyncStatusFilterChip(
                selected = query.syncStatus == SyncStatus.FAILED,
                label = "Failed",
                onClick = {
                    onQueryChange(
                        query.copy(
                            syncStatus = if (query.syncStatus == SyncStatus.FAILED) null else SyncStatus.FAILED,
                        ),
                    )
                },
            )
        }

        // Row 2: Smart category & scene pills
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 14.dp, vertical = 2.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            SmartCategoryFilter.entries
                .filter { it != SmartCategoryFilter.ALL }
                .forEach { category ->
                    val selected = query.smartCategory == category
                    SearchFilterChip(
                        selected = selected,
                        label = category.label,
                        onClick = {
                            onQueryChange(
                                query.copy(
                                    smartCategory = if (selected) SmartCategoryFilter.ALL else category,
                                ),
                            )
                        },
                    )
                }
        }

        // Row 3: Date ranges + top album suggestion chips
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 14.dp, vertical = 2.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            DateRangeFilter.entries
                .filter { it != DateRangeFilter.ANYTIME }
                .forEach { range ->
                    val selected = query.dateRange == range
                    SearchFilterChip(
                        selected = selected,
                        label = range.label,
                        onClick = {
                            onQueryChange(
                                query.copy(
                                    dateRange = if (selected) DateRangeFilter.ANYTIME else range,
                                ),
                            )
                        },
                    )
                }
            topAlbums.forEach { album ->
                val selected = query.albumName.equals(album, ignoreCase = true)
                SearchFilterChip(
                    selected = selected,
                    label = album,
                    onClick = {
                        onQueryChange(
                            query.copy(albumName = if (selected) null else album),
                        )
                    },
                )
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = if (query.hasActiveCriteria) {
                    "${results.size} results"
                } else {
                    "Recent media (${results.size})"
                },
                fontSize = 14.sp,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (query.hasActiveCriteria) {
                TextButton(onClick = { onQueryChange(MediaSearchQuery()) }) {
                    Text("Clear filters")
                }
            }
        }

        if (results.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(24.dp),
                contentAlignment = Alignment.Center,
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Search,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(36.dp),
                    )
                    Text(
                        text = "No matching photos or videos",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onBackground,
                        textAlign = TextAlign.Center,
                    )
                    Text(
                        text = "Try a different keyword, album name, or date filter.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                    )
                }
            }
        } else {
            LazyVerticalGrid(
                columns = GridCells.Fixed(4),
                contentPadding = PaddingValues(top = 2.dp, bottom = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(2.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp),
                modifier = Modifier.fillMaxSize(),
            ) {
                items(
                    items = results,
                    key = { it.mediaStoreId },
                    contentType = { if (it.isVideo) "video_cell" else "photo_cell" },
                ) { item ->
                    PhotoGridItemCell(
                        item = item,
                        isSelectionMode = false,
                        isSelected = false,
                        onClick = { onPhotoClick(item) },
                        onLongClick = {},
                    )
                }
            }
        }
    }
}

@Composable
private fun SearchFilterChip(
    selected: Boolean,
    label: String,
    onClick: () -> Unit,
) {
    FilterChip(
        selected = selected,
        onClick = onClick,
        label = {
            Text(
                text = label,
                fontSize = 12.sp,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
            )
        },
        shape = RoundedCornerShape(50),
        colors = FilterChipDefaults.filterChipColors(
            selectedContainerColor = MaterialTheme.colorScheme.onBackground,
            selectedLabelColor = MaterialTheme.colorScheme.background,
            containerColor = MaterialTheme.colorScheme.surface,
            labelColor = MaterialTheme.colorScheme.onBackground,
        ),
        border = null,
    )
}

@Composable
private fun SyncStatusFilterChip(
    selected: Boolean,
    label: String,
    onClick: () -> Unit,
) = SearchFilterChip(selected = selected, label = label, onClick = onClick)

@Preview(name = "Search Light")
@Composable
private fun SearchScreenPreview() {
    PhotoSyncTheme(darkTheme = false) {
        SearchScreen(
            allItems = emptyList(),
            query = MediaSearchQuery(text = "beach"),
            onQueryChange = {},
            onBackClick = {},
            onPhotoClick = {},
        )
    }
}
