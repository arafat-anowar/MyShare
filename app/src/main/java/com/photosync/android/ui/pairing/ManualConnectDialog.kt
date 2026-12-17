package com.photosync.android.ui.pairing

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.photosync.android.pairing.ManualConnectionValidator
import com.photosync.shared.protocol.PairingQrPayload

/**
 * Fallback manual IP entry dialog for pairing or updating a paired PC's IP/port.
 */
@Composable
fun ManualConnectDialog(
    isAlreadyPaired: Boolean,
    initialHost: String,
    initialPort: String,
    isConnecting: Boolean,
    onDismiss: () -> Unit,
    onPairManual: (PairingQrPayload) -> Unit,
    onReconnectManual: (host: String, port: String) -> Unit,
) {
    var host by remember(initialHost) { mutableStateOf(initialHost) }
    var port by remember(initialPort) { mutableStateOf(initialPort) }
    var fingerprint by remember { mutableStateOf("") }
    var token by remember { mutableStateOf("") }
    var localError by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = { if (!isConnecting) onDismiss() },
        containerColor = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(24.dp),
        title = {
            Text(
                text = if (isAlreadyPaired) "Update PC address" else "Enter IP manually",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    OutlinedTextField(
                        value = host,
                        onValueChange = {
                            host = it
                            localError = null
                        },
                        label = { Text("PC IP address") },
                        placeholder = { Text("192.168.1.42") },
                        singleLine = true,
                        modifier = Modifier.weight(2f),
                    )
                    OutlinedTextField(
                        value = port,
                        onValueChange = {
                            port = it
                            localError = null
                        },
                        label = { Text("Port") },
                        placeholder = { Text("8443") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.weight(1f),
                    )
                }

                if (!isAlreadyPaired) {
                    OutlinedTextField(
                        value = fingerprint,
                        onValueChange = {
                            fingerprint = it
                            localError = null
                        },
                        label = { Text("Certificate fingerprint") },
                        placeholder = { Text("SHA256:...") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedTextField(
                        value = token,
                        onValueChange = {
                            token = it
                            localError = null
                        },
                        label = { Text("Pairing token") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }

                if (!localError.isNullOrBlank()) {
                    Text(
                        text = localError.orEmpty(),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.padding(top = 4.dp),
                    )
                }
            }
        },
        confirmButton = {
            Button(
                enabled = !isConnecting,
                onClick = {
                    if (isAlreadyPaired) {
                        val normalizedHost = ManualConnectionValidator.normalizeHost(host)
                        val validPort = ManualConnectionValidator.parsePort(port)
                        when {
                            normalizedHost.isBlank() -> localError = "Enter a valid PC IP address."
                            validPort == null -> localError = "Port must be between 1 and 65535."
                            else -> onReconnectManual(normalizedHost, validPort.toString())
                        }
                    } else {
                        ManualConnectionValidator.buildManualPairingPayload(
                            rawHost = host,
                            rawPort = port,
                            rawFingerprint = fingerprint,
                            rawToken = token,
                        ).onSuccess { payload ->
                            onPairManual(payload)
                        }.onFailure { err ->
                            localError = err.message ?: "Check the connection details."
                        }
                    }
                },
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.defaultMinSize(minHeight = 48.dp),
            ) {
                Text(if (isConnecting) "Connecting..." else "Connect")
            }
        },
        dismissButton = {
            TextButton(
                enabled = !isConnecting,
                onClick = onDismiss,
                modifier = Modifier.defaultMinSize(minHeight = 48.dp),
            ) {
                Text("Cancel")
            }
        },
    )
}
