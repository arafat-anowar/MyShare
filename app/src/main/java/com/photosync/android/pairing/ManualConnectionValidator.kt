package com.photosync.android.pairing

import com.photosync.android.network.CertificateFingerprint
import com.photosync.shared.protocol.PairingQrPayload

/**
 * Validates manual IP connection inputs before attempting TLS pairing or reconnection.
 */
object ManualConnectionValidator {

    fun parsePort(rawPort: String): Int? =
        rawPort.trim().toIntOrNull()?.takeIf { it in 1..65535 }

    fun normalizeHost(rawHost: String): String =
        rawHost.trim()
            .removePrefix("https://")
            .removePrefix("http://")
            .substringBefore('/')
            .trim()

    fun buildManualPairingPayload(
        rawHost: String,
        rawPort: String,
        rawFingerprint: String,
        rawToken: String,
    ): Result<PairingQrPayload> = runCatching {
        val host = normalizeHost(rawHost)
        require(host.isNotBlank() && !host.any { it.isWhitespace() }) {
            "Enter a valid PC IP address or hostname."
        }
        val port = parsePort(rawPort)
            ?: throw IllegalArgumentException("Port must be between 1 and 65535.")
        val normalizedFingerprint = CertificateFingerprint.normalize(rawFingerprint)
        val token = rawToken.trim()
        require(token.isNotBlank()) { "Enter the pairing token shown on your PC." }

        PairingQrPayload(
            ip = host,
            port = port,
            certFingerprint = normalizedFingerprint,
            pairingToken = token,
        )
    }
}
