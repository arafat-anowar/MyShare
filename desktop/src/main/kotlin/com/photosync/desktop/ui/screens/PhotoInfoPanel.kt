package com.photosync.desktop.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.photosync.desktop.data.LibraryMediaItem
import com.photosync.desktop.data.SmartMediaIndexRecord
import com.photosync.desktop.ui.theme.PhotoSyncSpacing
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.Paths
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import javax.imageio.ImageIO

object PhotoInfoFormatter {

    fun formatByteSize(bytes: Long): String {
        if (bytes < 1024L) return "$bytes B"
        val kb = bytes / 1024.0
        if (kb < 1024.0) return String.format(Locale.US, "%.1f KB", kb)
        val mb = kb / 1024.0
        if (mb < 1024.0) return String.format(Locale.US, "%.2f MB", mb)
        val gb = mb / 1024.0
        return String.format(Locale.US, "%.2f GB", gb)
    }

    fun formatTimestamp(millis: Long): String {
        val formatter = SimpleDateFormat("dd MMM yyyy, HH:mm:ss", Locale.US)
        return formatter.format(Date(millis))
    }

    fun formatCoordinates(latitude: Double, longitude: Double): String {
        val latDir = if (latitude >= 0) "N" else "S"
        val lonDir = if (longitude >= 0) "E" else "W"
        return String.format(
            Locale.US,
            "%.4f° %s, %.4f° %s",
            kotlin.math.abs(latitude),
            latDir,
            kotlin.math.abs(longitude),
            lonDir,
        )
    }

    fun readImageDimensions(path: Path): Pair<Int, Int>? {
        if (!Files.isRegularFile(path)) return null
        return runCatching {
            ImageIO.createImageInputStream(path.toFile())?.use { iis ->
                val readers = ImageIO.getImageReaders(iis)
                if (!readers.hasNext()) return@runCatching null
                val reader = readers.next()
                try {
                    reader.input = iis
                    val w = reader.getWidth(0)
                    val h = reader.getHeight(0)
                    if (w > 0 && h > 0) w to h else null
                } finally {
                    reader.dispose()
                }
            }
        }.getOrNull()
    }
}

@Composable
fun PhotoInfoPanel(
    item: LibraryMediaItem,
    onShowInFolder: (LibraryMediaItem) -> Unit,
    onClosePanel: () -> Unit,
    smartIndex: SmartMediaIndexRecord? = null,
    modifier: Modifier = Modifier,
) {
    val dimensions by produceState<Pair<Int, Int>?>(
        initialValue = null,
        key1 = item.record.id,
        key2 = item.record.storedFilePath,
    ) {
        value = if (item.isVideo) {
            null
        } else {
            withContext(Dispatchers.IO) {
                PhotoInfoFormatter.readImageDimensions(Paths.get(item.record.storedFilePath))
            }
        }
    }

    Row(modifier = modifier.fillMaxHeight()) {
        Box(
            modifier = Modifier
                .width(1.dp)
                .fillMaxHeight()
                .background(Color(0x28FFFFFF)),
        )
        Surface(
            modifier = Modifier
                .width(300.dp)
                .fillMaxHeight(),
            color = Color(0xFF141A22),
            contentColor = Color(0xFFE8EDF4),
        ) {
            val scrollState = rememberScrollState()
            SelectionContainer {
                Column(
                    modifier = Modifier
                        .fillMaxHeight()
                        .verticalScroll(scrollState)
                        .padding(PhotoSyncSpacing.lg),
                    verticalArrangement = Arrangement.spacedBy(PhotoSyncSpacing.md),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = "Details",
                            style = MaterialTheme.typography.titleMedium,
                            color = Color(0xFFE8EDF4),
                        )
                        TextButton(onClick = onClosePanel) {
                            Text("Hide", color = Color(0xFF93A0B1))
                        }
                    }

                    InfoField("File name", item.record.fileName)
                    InfoField("Date", PhotoInfoFormatter.formatTimestamp(item.effectiveTimestampMillis))
                    dimensions?.let { (w, h) ->
                        InfoField("Resolution", "$w × $h px")
                    }
                    InfoField("Size", PhotoInfoFormatter.formatByteSize(item.record.sizeBytes))
                    InfoField("Type", item.record.mimeType)
                    item.albumName?.takeIf { it.isNotBlank() }?.let { album ->
                        InfoField("Album", album)
                    }
                    val lat = item.latitude
                    val lon = item.longitude
                    if (lat != null && lon != null) {
                        InfoField("GPS Location", PhotoInfoFormatter.formatCoordinates(lat, lon))
                    }
                    InfoField("Backup path", item.record.relativePath)
                    InfoField("Location on PC", item.record.storedFilePath)
                    InfoField("SHA-256", item.record.sha256)
                    if (smartIndex != null) {
                        InfoField("Smart Category", smartIndex.autoCategory)
                        if (smartIndex.tags.isNotEmpty()) {
                            InfoField("AI Tags", smartIndex.tags.joinToString(", "))
                        }
                        if (smartIndex.faceCount > 0) {
                            val faceLabel = smartIndex.faceClusterId ?: "Detected (${smartIndex.faceCount})"
                            InfoField("People / Faces", faceLabel)
                        }
                        val sharpLabel = String.format(
                            Locale.US,
                            "%.0f (%s)",
                            smartIndex.blurScore,
                            if (smartIndex.isBlurry) "Blurry" else "Sharp",
                        )
                        InfoField("Sharpness", sharpLabel)
                        if (smartIndex.ocrText.isNotBlank()) {
                            InfoField("Detected Text (OCR)", smartIndex.ocrText)
                        }
                    }

                    Spacer(modifier = Modifier.height(PhotoSyncSpacing.xs))
                    OutlinedButton(
                        onClick = { onShowInFolder(item) },
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text("Show in folder", color = Color(0xFFE8EDF4))
                    }
                }
            }
        }
    }
}

@Composable
private fun InfoField(label: String, value: String) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = Color(0xFF93A0B1),
            fontWeight = FontWeight.SemiBold,
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodyMedium,
            color = Color(0xFFE8EDF4),
        )
    }
}
