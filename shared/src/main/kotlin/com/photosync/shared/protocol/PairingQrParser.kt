package com.photosync.shared.protocol

import kotlinx.serialization.json.Json

/**
 * Parses and validates QR payloads scanned from the PhotoSync PC app.
 */
object PairingQrParser {
    private val json = Json { ignoreUnknownKeys = true }

    fun parse(rawValue: String): Result<PairingQrPayload> = runCatching {
        val trimmed = rawValue.trim()
        require(trimmed.isNotEmpty()) { "QR payload is empty" }
        val payload = json.decodeFromString<PairingQrPayload>(trimmed)
        require(payload.ip.isNotBlank()) { "QR payload missing PC IP address" }
        require(payload.port in 1..65535) { "QR payload has invalid port: ${payload.port}" }
        require(payload.certFingerprint.isNotBlank()) { "QR payload missing certificate fingerprint" }
        require(payload.pairingToken.isNotBlank()) { "QR payload missing pairing token" }
        payload.copy(
            ip = payload.ip.trim(),
            certFingerprint = payload.certFingerprint.trim(),
            pairingToken = payload.pairingToken.trim(),
        )
    }
}
