package com.photosync.android.ui.viewer

import android.content.Context
import android.graphics.BitmapFactory
import android.media.ExifInterface
import android.media.MediaMetadataRetriever
import android.net.Uri
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CalendarToday
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.CloudDone
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.PhotoSizeSelectLarge
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material.icons.rounded.TextFields
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.photosync.android.data.SyncMediaEntity
import com.photosync.android.data.SyncStatus
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

data class MediaDetails(
    val dateText: String,
    val sizeText: String,
    val resolutionText: String,
    val cameraText: String,
    val backupPathText: String,
)

object MediaInfoFormatter {
    private val fullDateFormatter =
        DateTimeFormatter.ofPattern("d MMMM yyyy, h:mm a", Locale.getDefault())

    fun formatDate(millis: Long, zoneId: ZoneId = ZoneId.systemDefault()): String =
        Instant.ofEpochMilli(millis).atZone(zoneId).format(fullDateFormatter)

    fun formatSize(sizeBytes: Long): String {
        if (sizeBytes < 1024L) return "$sizeBytes B"
        val kb = sizeBytes / 1024.0
        if (kb < 1024.0) return "%.1f KB".format(kb)
        val mb = kb / 1024.0
        if (mb < 1024.0) return "%.1f MB".format(mb)
        val gb = mb / 1024.0
        return "%.2f GB".format(gb)
    }

    fun formatResolution(width: Int, height: Int): String =
        if (width > 0 && height > 0) "$width × $height" else "Unavailable"

    fun formatCamera(make: String?, model: String?): String {
        val cleanMake = make?.trim().orEmpty()
        val cleanModel = model?.trim().orEmpty()
        return when {
            cleanModel.isEmpty() && cleanMake.isEmpty() -> "Unavailable"
            cleanModel.startsWith(cleanMake, ignoreCase = true) -> cleanModel
            cleanMake.isEmpty() -> cleanModel
            else -> "$cleanMake $cleanModel"
        }
    }

    fun formatBackupPath(item: SyncMediaEntity): String {
        val path = item.relativePath
            ?.trimEnd('/')
            ?.let { rel -> if (rel.endsWith(item.displayName)) rel else "$rel/${item.displayName}" }
            ?: "${item.albumName}/${item.displayName}"
        return when (item.syncStatus) {
            SyncStatus.SYNCED -> "$path (Backed up)"
            SyncStatus.UPLOADING -> "$path (Uploading)"
            SyncStatus.PENDING -> "$path (Pending)"
            SyncStatus.FAILED -> "$path (Failed)"
        }
    }
}

object MediaInfoExtractor {
    suspend fun extract(context: Context, item: SyncMediaEntity): MediaDetails =
        withContext(Dispatchers.IO) {
            val timestamp = item.takenAtMillis?.takeIf { it > 0L } ?: item.modifiedAtMillis
            var width = 0
            var height = 0
            var cameraMake: String? = null
            var cameraModel: String? = null

            val uri = Uri.parse(item.contentUri)
            if (item.isVideo) {
                val retriever = MediaMetadataRetriever()
                runCatching {
                    retriever.setDataSource(context, uri)
                    width = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)
                        ?.toIntOrNull() ?: 0
                    height = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)
                        ?.toIntOrNull() ?: 0
                }
                runCatching { retriever.release() }
            } else {
                runCatching {
                    context.contentResolver.openInputStream(uri)?.use { stream ->
                        val exif = ExifInterface(stream)
                        cameraMake = exif.getAttribute(ExifInterface.TAG_MAKE)
                        cameraModel = exif.getAttribute(ExifInterface.TAG_MODEL)
                        width = exif.getAttributeInt(ExifInterface.TAG_IMAGE_WIDTH, 0)
                        height = exif.getAttributeInt(ExifInterface.TAG_IMAGE_LENGTH, 0)
                    }
                }
                if (width <= 0 || height <= 0) {
                    runCatching {
                        context.contentResolver.openInputStream(uri)?.use { stream ->
                            val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                            BitmapFactory.decodeStream(stream, null, opts)
                            width = opts.outWidth
                            height = opts.outHeight
                        }
                    }
                }
            }

            MediaDetails(
                dateText = MediaInfoFormatter.formatDate(timestamp),
                sizeText = MediaInfoFormatter.formatSize(item.sizeBytes),
                resolutionText = MediaInfoFormatter.formatResolution(width, height),
                cameraText = MediaInfoFormatter.formatCamera(cameraMake, cameraModel),
                backupPathText = MediaInfoFormatter.formatBackupPath(item),
            )
        }
}

/**
 * Modal bottom sheet showing date, size, resolution, camera, and backup path
 * (design-mobile.md Section 4.4, 24dp sheet corner radius).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PhotoInfoBottomSheet(
    item: SyncMediaEntity,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    var details by remember(item.mediaStoreId) {
        mutableStateOf(
            MediaDetails(
                dateText = MediaInfoFormatter.formatDate(
                    item.takenAtMillis?.takeIf { it > 0L } ?: item.modifiedAtMillis,
                ),
                sizeText = MediaInfoFormatter.formatSize(item.sizeBytes),
                resolutionText = "Loading...",
                cameraText = "Loading...",
                backupPathText = MediaInfoFormatter.formatBackupPath(item),
            ),
        )
    }

    LaunchedEffect(item.mediaStoreId) {
        details = MediaInfoExtractor.extract(context, item)
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Text(
                text = item.displayName,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
            )

            InfoDetailRow(Icons.Rounded.CalendarToday, "Date", details.dateText)
            InfoDetailRow(Icons.Rounded.Storage, "Size", details.sizeText)
            InfoDetailRow(Icons.Rounded.PhotoSizeSelectLarge, "Resolution", details.resolutionText)
            InfoDetailRow(Icons.Rounded.CameraAlt, "Camera", details.cameraText)
            InfoDetailRow(
                if (item.syncStatus == SyncStatus.SYNCED) Icons.Rounded.CloudDone else Icons.Rounded.Folder,
                "Backup path",
                details.backupPathText,
            )
            if (!item.sceneTags.isNullOrBlank()) {
                InfoDetailRow(Icons.Rounded.AutoAwesome, "Smart tags", item.sceneTags)
            }
            if (!item.ocrText.isNullOrBlank()) {
                var copied by remember(item.mediaStoreId) { mutableStateOf(false) }
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Icon(Icons.Rounded.TextFields, contentDescription = null, modifier = Modifier.size(18.dp))
                                Text("Detected text", style = MaterialTheme.typography.labelLarge)
                            }
                            TextButton(
                                onClick = {
                                    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE)
                                        as? android.content.ClipboardManager
                                    clipboard?.setPrimaryClip(
                                        android.content.ClipData.newPlainText("Detected Text", item.ocrText),
                                    )
                                    copied = true
                                },
                            ) {
                                Icon(Icons.Rounded.ContentCopy, contentDescription = null, modifier = Modifier.size(14.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(if (copied) "Copied" else "Copy")
                            }
                        }
                        Text(
                            text = item.ocrText,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun InfoDetailRow(
    icon: ImageVector,
    label: String,
    value: String,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(20.dp),
        )
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = label,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                text = value,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface,
            )
        }
    }
}
