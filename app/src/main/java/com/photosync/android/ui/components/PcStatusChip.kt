package com.photosync.android.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CloudDone
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.LinkOff
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import com.photosync.android.ui.theme.LocalSyncStatusColors

enum class PcConnectionStatus {
    NotPaired,
    Online,
    Syncing,
    Offline,
}

/**
 * Status pill shown in the top bar with both icon and text for accessibility.
 */
@Composable
fun PcStatusChip(
    status: PcConnectionStatus,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val syncColors = LocalSyncStatusColors.current
    val (label, icon, tint) = when (status) {
        PcConnectionStatus.NotPaired -> Triple(
            "Not paired",
            Icons.Rounded.LinkOff,
            MaterialTheme.colorScheme.onSurfaceVariant,
        )
        PcConnectionStatus.Online -> Triple(
            "PC online",
            Icons.Rounded.CloudDone,
            syncColors.synced,
        )
        PcConnectionStatus.Syncing -> Triple(
            "Syncing",
            Icons.Rounded.Sync,
            MaterialTheme.colorScheme.primary,
        )
        PcConnectionStatus.Offline -> Triple(
            "PC offline",
            Icons.Rounded.CloudOff,
            syncColors.pending,
        )
    }

    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface,
        border = androidx.compose.foundation.BorderStroke(
            width = 1.dp,
            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f),
        ),
        modifier = modifier.defaultMinSize(minHeight = 36.dp),
    ) {
        StatusPillContent(label = label, icon = icon, tint = tint)
    }
}

@Composable
private fun StatusPillContent(
    label: String,
    icon: ImageVector,
    tint: Color,
) {
    Row(
        modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = tint,
            modifier = Modifier.size(16.dp),
        )
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurface,
        )
    }
}
