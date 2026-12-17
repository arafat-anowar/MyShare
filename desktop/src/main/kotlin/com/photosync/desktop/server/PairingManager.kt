package com.photosync.desktop.server

import com.photosync.shared.protocol.PairingQrPayload
import kotlinx.serialization.json.Json
import java.net.Inet4Address
import java.net.NetworkInterface
import java.security.SecureRandom
import java.util.Base64
import java.util.concurrent.ConcurrentHashMap

data class PairingQrSession(
    val payload: PairingQrPayload,
    val jsonPayload: String,
    val createdAtMillis: Long,
    val expiresAtMillis: Long,
) {
    fun remainingSeconds(nowMillis: Long): Long =
        ((expiresAtMillis - nowMillis).coerceAtLeast(0L) + 999L) / 1000L

    fun isExpired(nowMillis: Long): Boolean = nowMillis > expiresAtMillis
}

/**
 * Issues single-use 2-minute pairing tokens and QR payloads compatible with Android PairingQrParser.
 */
class PairingManager(
    private val tokenTtlMillis: Long = DEFAULT_TOKEN_TTL_MILLIS,
    private val clockMillis: () -> Long = { System.currentTimeMillis() },
) {
    private val json = Json { encodeDefaults = true }
    private val random = SecureRandom()
    private val activeTokens = ConcurrentHashMap<String, Long>()

    fun issueSession(
        port: Int,
        certFingerprint: String,
        ipAddress: String = findPreferredLanIp(),
    ): PairingQrSession {
        purgeExpired()
        val now = clockMillis()
        val expiresAt = now + tokenTtlMillis
        val tokenBytes = ByteArray(18).also { random.nextBytes(it) }
        val token = Base64.getUrlEncoder().withoutPadding().encodeToString(tokenBytes)
        activeTokens[token] = expiresAt

        val payload = PairingQrPayload(
            ip = ipAddress,
            port = port,
            certFingerprint = certFingerprint,
            pairingToken = token,
        )
        return PairingQrSession(
            payload = payload,
            jsonPayload = json.encodeToString(payload),
            createdAtMillis = now,
            expiresAtMillis = expiresAt,
        )
    }

    fun consumeToken(token: String): Boolean {
        if (token.isBlank()) return false
        val expiresAt = activeTokens.remove(token.trim()) ?: return false
        return clockMillis() <= expiresAt
    }

    private fun purgeExpired() {
        val now = clockMillis()
        activeTokens.entries.removeIf { it.value < now }
    }

    companion object {
        const val DEFAULT_TOKEN_TTL_MILLIS = 120_000L

        fun findPreferredLanIp(): String {
            val candidates = runCatching {
                NetworkInterface.getNetworkInterfaces()
                    .toList()
                    .filter { iface ->
                        iface.isUp &&
                            !iface.isLoopback &&
                            !iface.isVirtual &&
                            !iface.displayName.contains("Loopback", ignoreCase = true) &&
                            !iface.displayName.contains("vEthernet", ignoreCase = true) &&
                            !iface.displayName.contains("WSL", ignoreCase = true)
                    }
                    .flatMap { it.inetAddresses.toList() }
                    .filterIsInstance<Inet4Address>()
                    .filter { !it.isLoopbackAddress && !it.isLinkLocalAddress }
                    .mapNotNull { it.hostAddress }
            }.getOrDefault(emptyList())

            return candidates.firstOrNull { it.startsWith("192.168.") || it.startsWith("10.") }
                ?: candidates.firstOrNull()
                ?: "127.0.0.1"
        }
    }
}
