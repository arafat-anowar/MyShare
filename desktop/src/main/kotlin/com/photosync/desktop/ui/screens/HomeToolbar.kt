package com.photosync.desktop.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.unit.dp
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
    searchQuery: String,
    onSearchQueryChange: (String) -> Unit,
    thumbnailSizeDp: Float,
    onThumbnailSizeChange: (Float) -> Unit,
    connectionStatus: PhoneConnectionStatus,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        color = MaterialTheme.colorScheme.background,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(60.dp)
                .padding(horizontal = PhotoSyncSpacing.lg),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(PhotoSyncSpacing.md),
        ) {
            SearchField(
                query = searchQuery,
                onQueryChange = onSearchQueryChange,
                modifier = Modifier.weight(1f).widthIn(max = 360.dp),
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
    }
}

@Composable
private fun SearchField(
    query: String,
    onQueryChange: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val shape = RoundedCornerShape(PhotoSyncRadiusTokens.CARD.dp)
    Row(
        modifier = modifier
            .height(36.dp)
            .clip(shape)
            .background(MaterialTheme.colorScheme.surface)
            .border(1.dp, MaterialTheme.colorScheme.outline, shape)
            .padding(horizontal = PhotoSyncSpacing.md),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(PhotoSyncSpacing.sm),
    ) {
        Icon(
            imageVector = PhotoSyncIcons.Search,
            contentDescription = "Search",
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(16.dp),
        )
        Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
            if (query.isEmpty()) {
                Text(
                    text = "Search by file name",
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
                modifier = Modifier.fillMaxWidth(),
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
