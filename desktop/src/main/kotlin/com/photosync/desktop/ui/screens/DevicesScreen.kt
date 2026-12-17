package com.photosync.desktop.ui.screens

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.photosync.desktop.model.PairedDevice
import com.photosync.desktop.server.PairingQrSession
import com.photosync.desktop.server.ServerStatus
import com.photosync.desktop.ui.components.PhotoSyncIcons
import com.photosync.desktop.ui.components.QrCodeGenerator
import com.photosync.desktop.ui.theme.LocalSyncStatusColors
import com.photosync.desktop.ui.theme.PhotoSyncSpacing
import com.photosync.shared.design.PhotoSyncRadiusTokens
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun DevicesScreen(
    serverStatus: ServerStatus,
    serverName: String,
    qrSession: PairingQrSession?,
    pairedDevices: List<PairedDevice>,
    devicePhotoCounts: Map<String, Int> = emptyMap(),
    onFilterPhotosByDevice: ((String) -> Unit)? = null,
    onRegenerateQr: () -> Unit,
    onUnpairDevice: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    var nowMillis by remember { mutableLongStateOf(System.currentTimeMillis()) }
    var devicePendingUnpair by remember { mutableStateOf<PairedDevice?>(null) }
    LaunchedEffect(qrSession) {
        while (true) {
            nowMillis = System.currentTimeMillis()
            delay(1_000L)
        }
    }

    val scrollState = rememberScrollState()
    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(scrollState)
            .padding(PhotoSyncSpacing.xl),
        verticalArrangement = Arrangement.spacedBy(PhotoSyncSpacing.lg),
    ) {
        Text(
            text = "Devices",
            style = MaterialTheme.typography.headlineSmall,
        )

        PairingQrCard(
            serverStatus = serverStatus,
            serverName = serverName,
            qrSession = qrSession,
            nowMillis = nowMillis,
            onRegenerateQr = onRegenerateQr,
        )

        PairedDevicesCard(
            pairedDevices = pairedDevices,
            devicePhotoCounts = devicePhotoCounts,
            onFilterPhotosByDevice = onFilterPhotosByDevice,
            onUnpairDevice = { device -> devicePendingUnpair = device },
        )
    }

    devicePendingUnpair?.let { target ->
        AlertDialog(
            onDismissRequest = { devicePendingUnpair = null },
            title = { Text("Unpair ${target.deviceName}?") },
            text = {
                Text(
                    "Backed-up photos on this PC will remain safe. This phone will no longer be able to sync unless you pair it again.",
                    style = MaterialTheme.typography.bodyMedium,
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        devicePendingUnpair = null
                        onUnpairDevice(target.deviceId)
                    },
                ) {
                    Text("Unpair")
                }
            },
            dismissButton = {
                OutlinedButton(onClick = { devicePendingUnpair = null }) {
                    Text("Cancel")
                }
            },
        )
    }
}

@Composable
private fun PairingQrCard(
    serverStatus: ServerStatus,
    serverName: String,
    qrSession: PairingQrSession?,
    nowMillis: Long,
    onRegenerateQr: () -> Unit,
) {
    val statusColors = LocalSyncStatusColors.current
    val cardShape = RoundedCornerShape(PhotoSyncRadiusTokens.CARD.dp)

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = cardShape,
        color = MaterialTheme.colorScheme.surface,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(PhotoSyncSpacing.xl),
            horizontalArrangement = Arrangement.spacedBy(PhotoSyncSpacing.xl),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            // High-contrast white frame so Android scanner reads QR in both dark & light themes
            Box(
                modifier = Modifier
                    .size(220.dp)
                    .clip(cardShape)
                    .background(Color.White)
                    .border(1.dp, MaterialTheme.colorScheme.outline, cardShape)
                    .padding(PhotoSyncSpacing.md),
                contentAlignment = Alignment.Center,
            ) {
                if (qrSession != null && serverStatus.running) {
                    val qrBitmap = remember(qrSession.jsonPayload) {
                        QrCodeGenerator.toImageBitmap(qrSession.jsonPayload, sizePx = 280)
                    }
                    Image(
                        bitmap = qrBitmap,
                        contentDescription = "Pairing QR code",
                        modifier = Modifier.fillMaxSize(),
                    )
                } else {
                    Text(
                        text = if (serverStatus.running) "Generating QR..." else "Server stopped",
                        style = MaterialTheme.typography.bodySmall,
                        color = Color.DarkGray,
                    )
                }
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(PhotoSyncSpacing.sm),
            ) {
                Text(
                    text = "Pair a phone",
                    style = MaterialTheme.typography.titleMedium,
                )
                Text(
                    text = "Open PhotoSync on your Android phone and scan this QR code on the same Wi-Fi network.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )

                if (qrSession != null) {
                    val remaining = qrSession.remainingSeconds(nowMillis)
                    val expired = qrSession.isExpired(nowMillis)
                    val minutes = remaining / 60
                    val seconds = remaining % 60
                    Text(
                        text = if (expired) {
                            "QR token expired. Generate a new QR code."
                        } else {
                            String.format(Locale.US, "Expires in %d:%02d (single use)", minutes, seconds)
                        },
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.SemiBold,
                        color = if (expired) statusColors.failed else statusColors.pending,
                    )

                    Spacer(modifier = Modifier.height(PhotoSyncSpacing.xs))
                    SelectionContainer {
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                text = "PC: $serverName  ·  ${qrSession.payload.ip}:${qrSession.payload.port}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            Text(
                                text = qrSession.payload.certFingerprint,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(PhotoSyncSpacing.xs))
                Button(onClick = onRegenerateQr, enabled = serverStatus.running) {
                    Text("Regenerate QR")
                }
            }
        }
    }
}

@Composable
private fun PairedDevicesCard(
    pairedDevices: List<PairedDevice>,
    devicePhotoCounts: Map<String, Int>,
    onFilterPhotosByDevice: ((String) -> Unit)?,
    onUnpairDevice: (PairedDevice) -> Unit,
) {
    val cardShape = RoundedCornerShape(PhotoSyncRadiusTokens.CARD.dp)

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = cardShape,
        color = MaterialTheme.colorScheme.surface,
    ) {
        Column(
            modifier = Modifier.padding(PhotoSyncSpacing.xl),
            verticalArrangement = Arrangement.spacedBy(PhotoSyncSpacing.md),
        ) {
            Text(
                text = "Paired phones",
                style = MaterialTheme.typography.titleMedium,
            )

            if (pairedDevices.isEmpty()) {
                Text(
                    text = "No phones paired yet. Scan the QR code above to connect.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            } else {
                pairedDevices.forEach { device ->
                    PairedDeviceRow(
                        device = device,
                        photoCount = devicePhotoCounts[device.deviceId] ?: 0,
                        onViewPhotos = onFilterPhotosByDevice?.let { callback -> { callback(device.deviceId) } },
                        onUnpair = { onUnpairDevice(device) },
                    )
                }
            }
        }
    }
}

@Composable
private fun PairedDeviceRow(
    device: PairedDevice,
    photoCount: Int,
    onViewPhotos: (() -> Unit)?,
    onUnpair: () -> Unit,
) {
    val rowShape = RoundedCornerShape(PhotoSyncRadiusTokens.CARD.dp)
    val dateFormat = remember { SimpleDateFormat("dd MMM yyyy, HH:mm", Locale.US) }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(rowShape)
            .background(MaterialTheme.colorScheme.background.copy(alpha = 0.6f))
            .border(1.dp, MaterialTheme.colorScheme.outline, rowShape)
            .padding(horizontal = PhotoSyncSpacing.lg, vertical = PhotoSyncSpacing.md),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(PhotoSyncSpacing.md),
        ) {
            Icon(
                imageVector = PhotoSyncIcons.Devices,
                contentDescription = device.deviceName,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(22.dp),
            )
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = device.deviceName,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                )
                val lastSeenText = device.lastSeenMillis?.let {
                    "Last seen ${dateFormat.format(Date(it))}"
                } ?: "Paired ${dateFormat.format(Date(device.pairedAtMillis))}"
                val countLabel = if (photoCount == 1) "1 backed-up item" else "$photoCount backed-up items"
                Text(
                    text = "$lastSeenText · $countLabel",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        Spacer(modifier = Modifier.width(PhotoSyncSpacing.md))
        Row(horizontalArrangement = Arrangement.spacedBy(PhotoSyncSpacing.sm)) {
            if (onViewPhotos != null && photoCount > 0) {
                OutlinedButton(onClick = onViewPhotos) {
                    Text("View photos")
                }
            }
            OutlinedButton(onClick = onUnpair) {
                Text("Unpair")
            }
        }
    }
}
