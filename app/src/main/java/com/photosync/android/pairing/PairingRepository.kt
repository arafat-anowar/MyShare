package com.photosync.android.pairing

import android.os.Build
import com.photosync.android.network.CertificateMismatchException
import com.photosync.android.network.MdnsDiscoveryManager
import com.photosync.android.network.PinnedHttpClientFactory
import com.photosync.android.security.DeviceCredentialStore
import com.photosync.android.security.PairedPcCredentials
import com.photosync.shared.protocol.ApiEndpoints
import com.photosync.shared.protocol.PairRequest
import com.photosync.shared.protocol.PairResponse
import com.photosync.shared.protocol.PairingQrPayload
import com.photosync.shared.protocol.PingResponse
import io.ktor.client.call.body
import io.ktor.client.request.get
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.http.ContentType
import io.ktor.http.contentType
import io.ktor.http.isSuccess
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import javax.net.ssl.SSLHandshakeException

/**
 * Coordinates QR pairing (`POST /pair`), mDNS rediscovery, and encrypted credential persistence.
 */
class PairingRepository(
    private val credentialStore: DeviceCredentialStore,
    private val mdnsDiscovery: MdnsDiscoveryManager = MdnsDiscoveryManager(),
    private val deviceNameProvider: () -> String = {
        "${Build.MANUFACTURER} ${Build.MODEL}".trim().ifBlank { "Android Device" }
    },
) {
    private val _credentials = MutableStateFlow(credentialStore.load())
    val credentials: StateFlow<PairedPcCredentials?> = _credentials.asStateFlow()

    suspend fun pairWithQr(payload: PairingQrPayload): Result<PairedPcCredentials> = withContext(Dispatchers.IO) {
        runCatching {
            val deviceId = credentialStore.getOrCreateDeviceId()
            val deviceName = deviceNameProvider()

            val pairResponse: PairResponse = PinnedHttpClientFactory.create(
                expectedFingerprint = payload.certFingerprint,
            ).use { client ->
                val response = client.post("https://${payload.ip}:${payload.port}${ApiEndpoints.PAIR}") {
                    contentType(ContentType.Application.Json)
                    setBody(
                        PairRequest(
                            deviceId = deviceId,
                            deviceName = deviceName,
                            pairingToken = payload.pairingToken,
                        ),
                    )
                }
                if (!response.status.isSuccess()) {
                    error("PC rejected pairing (${response.status.value}). Generate a new QR code and try again.")
                }
                response.body()
            }

            val saved = PairedPcCredentials(
                deviceId = deviceId,
                deviceKey = pairResponse.deviceKey,
                serverName = pairResponse.serverName,
                ip = payload.ip,
                port = payload.port,
                certFingerprint = payload.certFingerprint,
            )
            credentialStore.save(saved)
            _credentials.value = saved
            saved
        }.recoverCatching { throwable ->
            val message = when {
                throwable is CertificateMismatchException || throwable is SSLHandshakeException ->
                    "PC certificate verification failed. Scan the QR code again."
                else -> throwable.message ?: "Could not reach PC at ${payload.ip}:${payload.port}."
            }
            throw IllegalStateException(message, throwable)
        }
    }

    /**
     * Pings the currently paired PC, falling back to mDNS (`_photosync._tcp.`) if its IP changed.
     */
    suspend fun pingOrRediscover(): Boolean = withContext(Dispatchers.IO) {
        val current = _credentials.value ?: return@withContext false
        if (pingEndpoint(current)) return@withContext true

        val discovered = mdnsDiscovery.discoverFirst(preferredServiceName = current.serverName)
            ?: return@withContext false
        val candidate = current.copy(ip = discovered.ip, port = discovered.port)
        if (!pingEndpoint(candidate)) return@withContext false

        val updated = credentialStore.updateEndpoint(discovered.ip, discovered.port) ?: candidate
        _credentials.value = updated
        true
    }

    private suspend fun pingEndpoint(creds: PairedPcCredentials): Boolean = runCatching {
        PinnedHttpClientFactory.create(
            expectedFingerprint = creds.certFingerprint,
            deviceKeyProvider = { creds.deviceKey },
        ).use { client ->
            val response = client.get("https://${creds.ip}:${creds.port}${ApiEndpoints.PING}")
            response.status.isSuccess() && response.body<PingResponse>().ok
        }
    }.getOrDefault(false)

    /**
     * Reconnects an already-paired PC at a manually entered IP/port after verifying
     * its pinned certificate and device key via `GET /ping`.
     */
    suspend fun reconnectManual(rawHost: String, rawPort: String): Result<PairedPcCredentials> =
        withContext(Dispatchers.IO) {
            runCatching {
                val current = _credentials.value
                    ?: throw IllegalStateException("No paired PC found. Enter pairing details instead.")
                val host = ManualConnectionValidator.normalizeHost(rawHost)
                require(host.isNotBlank() && !host.any { it.isWhitespace() }) {
                    "Enter a valid PC IP address or hostname."
                }
                val port = ManualConnectionValidator.parsePort(rawPort)
                    ?: throw IllegalArgumentException("Port must be between 1 and 65535.")

                val candidate = current.copy(ip = host, port = port)
                check(pingEndpoint(candidate)) {
                    "Could not reach $host:$port or certificate/key was rejected."
                }

                val updated = credentialStore.updateEndpoint(host, port) ?: candidate
                _credentials.value = updated
                updated
            }
        }

    fun updateEndpoint(ip: String, port: Int) {
        val updated = credentialStore.updateEndpoint(ip, port)
        if (updated != null) {
            _credentials.value = updated
        }
    }

    fun unpair() {
        credentialStore.clear()
        _credentials.value = null
    }
}
