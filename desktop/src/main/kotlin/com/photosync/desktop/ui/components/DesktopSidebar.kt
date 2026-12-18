package com.photosync.desktop.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.onPointerEvent
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.photosync.desktop.DesktopAppConfig
import com.photosync.desktop.ui.theme.LocalSyncStatusColors
import com.photosync.desktop.ui.theme.PhotoSyncSpacing
import com.photosync.shared.design.PhotoSyncRadiusTokens

enum class DesktopDestination(
    val label: String,
    val icon: ImageVector,
) {
    PHOTOS("Photos", PhotoSyncIcons.Photos),
    ALBUMS("Albums", PhotoSyncIcons.Albums),
    LOCATIONS("Locations", PhotoSyncIcons.Location),
    SMART("Smart Gallery", PhotoSyncIcons.Smart),
    TRASH("Trash", PhotoSyncIcons.Trash),
    DEVICES("Devices", PhotoSyncIcons.Devices),
    HISTORY("History", PhotoSyncIcons.History),
    SETTINGS("Settings", PhotoSyncIcons.Settings),
}

data class SidebarStorageState(
    val usedBytes: Long = 0L,
    val totalBytes: Long = 0L,
    val lowSpaceWarning: Boolean = false,
) {
    val usedFraction: Float
        get() = if (totalBytes <= 0L) 0f else (usedBytes.toDouble() / totalBytes.toDouble()).toFloat().coerceIn(0f, 1f)

    fun summaryLabel(): String {
        if (totalBytes <= 0L) return "Backup drive not set"
        return "${formatGigabytes(usedBytes)} / ${formatGigabytes(totalBytes)}"
    }

    private fun formatGigabytes(bytes: Long): String {
        val gb = bytes.toDouble() / (1024.0 * 1024.0 * 1024.0)
        return String.format(java.util.Locale.US, "%.1f GB", gb)
    }
}

object SidebarLayoutMetrics {
    val EXPANDED_WIDTH: Dp = 220.dp
    val COLLAPSED_WIDTH: Dp = 64.dp
    val COLLAPSE_BREAKPOINT: Dp = 900.dp

    fun isCollapsed(windowWidth: Dp): Boolean = windowWidth < COLLAPSE_BREAKPOINT

    fun widthForWindow(windowWidth: Dp): Dp =
        if (isCollapsed(windowWidth)) COLLAPSED_WIDTH else EXPANDED_WIDTH
}

@Composable
fun DesktopSidebar(
    selectedDestination: DesktopDestination,
    onSelectDestination: (DesktopDestination) -> Unit,
    storageState: SidebarStorageState,
    collapsed: Boolean,
    modifier: Modifier = Modifier,
) {
    val sidebarWidth = if (collapsed) SidebarLayoutMetrics.COLLAPSED_WIDTH else SidebarLayoutMetrics.EXPANDED_WIDTH

    Surface(
        modifier = modifier
            .width(sidebarWidth)
            .fillMaxHeight(),
        color = MaterialTheme.colorScheme.surface,
        contentColor = MaterialTheme.colorScheme.onSurface,
        tonalElevation = 0.dp,
    ) {
        Column(
            modifier = Modifier
                .fillMaxHeight()
                .padding(
                    horizontal = if (collapsed) PhotoSyncSpacing.sm else PhotoSyncSpacing.md,
                    vertical = PhotoSyncSpacing.lg,
                ),
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(PhotoSyncSpacing.xs)) {
                SidebarBrandHeader(collapsed = collapsed)
                Spacer(modifier = Modifier.height(PhotoSyncSpacing.md))

                DesktopDestination.entries.forEachIndexed { index, destination ->
                    if (index == 4) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = PhotoSyncSpacing.xs, horizontal = PhotoSyncSpacing.xs)
                                .height(1.dp)
                                .background(MaterialTheme.colorScheme.outline),
                        )
                    }
                    SidebarNavItem(
                        destination = destination,
                        selected = destination == selectedDestination,
                        collapsed = collapsed,
                        onClick = { onSelectDestination(destination) },
                    )
                }
            }

            SidebarStorageBar(
                storageState = storageState,
                collapsed = collapsed,
                onClick = { onSelectDestination(DesktopDestination.SETTINGS) },
            )
        }
    }
}

@Composable
private fun SidebarBrandHeader(collapsed: Boolean) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = if (collapsed) 0.dp else PhotoSyncSpacing.sm),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = if (collapsed) Arrangement.Center else Arrangement.Start,
    ) {
        Box(
            modifier = Modifier
                .size(28.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.16f)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = PhotoSyncIcons.Photos,
                contentDescription = DesktopAppConfig.APP_NAME,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(16.dp),
            )
        }
        if (!collapsed) {
            Spacer(modifier = Modifier.width(PhotoSyncSpacing.sm))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(PhotoSyncSpacing.xs),
                modifier = Modifier.weight(1f),
            ) {
                Text(
                    text = DesktopAppConfig.APP_NAME,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.14f))
                        .padding(horizontal = 5.dp, vertical = 1.dp),
                ) {
                    Text(
                        text = "v${DesktopAppConfig.APP_VERSION}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalComposeUiApi::class)
@Composable
private fun SidebarNavItem(
    destination: DesktopDestination,
    selected: Boolean,
    collapsed: Boolean,
    onClick: () -> Unit,
) {
    var hovered by remember { mutableStateOf(false) }
    val backgroundColor by animateColorAsState(
        targetValue = when {
            selected -> MaterialTheme.colorScheme.primary.copy(alpha = 0.15f)
            hovered -> MaterialTheme.colorScheme.onSurface.copy(alpha = 0.06f)
            else -> Color.Transparent
        },
        label = "sidebarItemBg",
    )
    val contentColor by animateColorAsState(
        targetValue = when {
            selected -> MaterialTheme.colorScheme.primary
            hovered -> MaterialTheme.colorScheme.onSurface
            else -> MaterialTheme.colorScheme.onSurfaceVariant
        },
        label = "sidebarItemFg",
    )

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(40.dp)
            .clip(RoundedCornerShape(PhotoSyncRadiusTokens.CARD.dp))
            .background(backgroundColor)
            .onPointerEvent(PointerEventType.Enter) { hovered = true }
            .onPointerEvent(PointerEventType.Exit) { hovered = false }
            .clickable(onClick = onClick)
            .padding(horizontal = if (collapsed) 0.dp else PhotoSyncSpacing.sm)
            .semantics { contentDescription = destination.label },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = if (collapsed) Arrangement.Center else Arrangement.Start,
    ) {
        if (!collapsed) {
            Box(
                modifier = Modifier
                    .width(3.dp)
                    .height(18.dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(if (selected) MaterialTheme.colorScheme.primary else Color.Transparent),
            )
            Spacer(modifier = Modifier.width(PhotoSyncSpacing.sm))
        }
        Icon(
            imageVector = destination.icon,
            contentDescription = destination.label,
            tint = contentColor,
            modifier = Modifier.size(19.dp),
        )
        if (!collapsed) {
            Spacer(modifier = Modifier.width(PhotoSyncSpacing.md))
            Text(
                text = destination.label,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                color = if (selected) MaterialTheme.colorScheme.onSurface else contentColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun SidebarStorageBar(
    storageState: SidebarStorageState,
    collapsed: Boolean,
    onClick: () -> Unit,
) {
    val statusColors = LocalSyncStatusColors.current
    val barColor = if (storageState.lowSpaceWarning) {
        statusColors.pending
    } else {
        MaterialTheme.colorScheme.primary
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(PhotoSyncRadiusTokens.CARD.dp))
            .background(MaterialTheme.colorScheme.background.copy(alpha = 0.78f))
            .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(PhotoSyncRadiusTokens.CARD.dp))
            .clickable(onClick = onClick)
            .padding(if (collapsed) PhotoSyncSpacing.sm else PhotoSyncSpacing.md),
        horizontalAlignment = if (collapsed) Alignment.CenterHorizontally else Alignment.Start,
        verticalArrangement = Arrangement.spacedBy(PhotoSyncSpacing.xs),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = if (collapsed) Arrangement.Center else Arrangement.SpaceBetween,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(PhotoSyncSpacing.xs),
            ) {
                Icon(
                    imageVector = PhotoSyncIcons.Storage,
                    contentDescription = "Storage",
                    tint = if (storageState.lowSpaceWarning) statusColors.pending else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(16.dp),
                )
                if (!collapsed) {
                    Text(
                        text = "Storage",
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                }
            }
            if (!collapsed && storageState.totalBytes > 0L) {
                Text(
                    text = "${(storageState.usedFraction * 100).toInt()}%",
                    style = MaterialTheme.typography.labelSmall,
                    color = if (storageState.lowSpaceWarning) statusColors.pending else MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        LinearProgressIndicator(
            progress = { storageState.usedFraction },
            modifier = Modifier
                .fillMaxWidth()
                .height(4.dp)
                .clip(RoundedCornerShape(2.dp)),
            color = barColor,
            trackColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.12f),
            strokeCap = StrokeCap.Round,
        )

        if (!collapsed) {
            Text(
                text = storageState.summaryLabel(),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}
