package com.photosync.desktop.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.photosync.desktop.model.SyncSessionRecord
import com.photosync.desktop.model.SyncSessionStatus
import com.photosync.desktop.ui.theme.LocalSyncStatusColors
import com.photosync.desktop.ui.theme.PhotoSyncSpacing
import com.photosync.shared.design.PhotoSyncRadiusTokens

object SyncHistoryFormatter {
    fun formatFileCount(count: Int): String = if (count == 1) "1 file" else "$count files"

    fun statusLabel(status: SyncSessionStatus): String = when (status) {
        SyncSessionStatus.RUNNING -> "Syncing"
        SyncSessionStatus.COMPLETED -> "Completed"
        SyncSessionStatus.FAILED -> "Failed"
    }
}

@Composable
fun HistoryScreen(
    sessions: List<SyncSessionRecord>,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(PhotoSyncSpacing.xl),
        verticalArrangement = Arrangement.spacedBy(PhotoSyncSpacing.lg),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = "History",
                style = MaterialTheme.typography.headlineSmall,
            )
            if (sessions.isNotEmpty()) {
                Text(
                    text = if (sessions.size == 1) "1 session" else "${sessions.size} sessions",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        Surface(
            modifier = Modifier.fillMaxWidth().weight(1f, fill = false),
            shape = RoundedCornerShape(PhotoSyncRadiusTokens.CARD.dp),
            color = MaterialTheme.colorScheme.surface,
        ) {
            Column(modifier = Modifier.padding(PhotoSyncSpacing.lg)) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = PhotoSyncSpacing.sm),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    HistoryHeaderCell("Date", Modifier.weight(1.4f))
                    HistoryHeaderCell("Device", Modifier.weight(1.2f))
                    HistoryHeaderCell("Files", Modifier.weight(0.7f))
                    HistoryHeaderCell("Size", Modifier.weight(0.8f))
                    HistoryHeaderCell("Status", Modifier.weight(0.8f))
                }

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(1.dp)
                        .background(MaterialTheme.colorScheme.outline),
                )

                if (sessions.isEmpty()) {
                    Spacer(modifier = Modifier.height(PhotoSyncSpacing.lg))
                    Text(
                        text = "No backup sessions recorded yet.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                } else {
                    LazyColumn(modifier = Modifier.fillMaxWidth()) {
                        items(items = sessions, key = { it.id }) { session ->
                            HistorySessionRow(session = session)
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(1.dp)
                                    .background(MaterialTheme.colorScheme.outline.copy(alpha = 0.4f)),
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun HistoryHeaderCell(text: String, modifier: Modifier = Modifier) {
    Text(
        text = text,
        style = MaterialTheme.typography.bodySmall,
        fontWeight = FontWeight.SemiBold,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = modifier,
    )
}

@Composable
private fun HistorySessionRow(session: SyncSessionRecord) {
    val statusColors = LocalSyncStatusColors.current
    val statusColor = when (session.status) {
        SyncSessionStatus.COMPLETED -> statusColors.synced
        SyncSessionStatus.RUNNING -> MaterialTheme.colorScheme.primary
        SyncSessionStatus.FAILED -> statusColors.failed
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = PhotoSyncSpacing.md),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = PhotoInfoFormatter.formatTimestamp(session.finishedAtMillis ?: session.startedAtMillis),
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.weight(1.4f),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            text = session.deviceName,
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.weight(1.2f),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            text = SyncHistoryFormatter.formatFileCount(session.fileCount),
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.weight(0.7f),
        )
        Text(
            text = PhotoInfoFormatter.formatByteSize(session.totalBytes),
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.weight(0.8f),
        )
        Box(modifier = Modifier.weight(0.8f)) {
            Text(
                text = SyncHistoryFormatter.statusLabel(session.status),
                style = MaterialTheme.typography.bodySmall,
                fontWeight = FontWeight.SemiBold,
                color = statusColor,
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .background(statusColor.copy(alpha = 0.14f))
                    .padding(horizontal = 8.dp, vertical = 3.dp),
            )
        }
    }
}
