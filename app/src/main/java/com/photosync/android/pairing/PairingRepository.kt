package com.photosync.android.pairing

import android.os.Build
import com.photosync.android.network.CertificateMismatchException
import com.photosync.android.network.PinnedHttpClientFactory
import com.photosync.android.security.DeviceCredentialStore
import com.photosync.android.security.PairedPcCredentials
import com.photosync.shared.protocol.ApiEndpoints
import com.photosync.shared.protocol.PairRequest
import com.photosync.shared.protocol.PairResponse
import com.photosync.shared.protocol.PairingQrPayload
import io.ktor.client.call.body
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.http.ContentType
import io.ktor.http.contentType
import io.ktor.http.isSuccess
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import javax.net.ssl.SSLHandshakeException

/**
 * Coordinates QR pairing (`POST /pair`) and encrypted credential persistence.
 */
class PairingRepository(
    private val credentialStore: DeviceCredentialStore,
    private val deviceNameProvider: () -> String = {
        "${Build.MANUFACTURER} ${Build.MODEL}".trim().ifBlank { "Android Device" }
    },
) {
    private val _credentials = MutableStateFlow(credentialStore.load())
    val credentials: StateFlow<PairedPcCredentials?> = _credentials.asStateFlow()

    suspend fun pairWithQr(payload: PairingQrPayload): Result<PairedPcCredentials> = runCatching {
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
