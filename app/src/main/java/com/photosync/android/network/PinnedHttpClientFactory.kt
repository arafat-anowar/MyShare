package com.photosync.android.network

import com.photosync.shared.protocol.ProtocolConstants
import io.ktor.client.HttpClient
import io.ktor.client.engine.okhttp.OkHttp
import io.ktor.client.plugins.DefaultRequest
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.client.request.header
import io.ktor.serialization.kotlinx.json.json
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import java.security.SecureRandom
import java.util.concurrent.TimeUnit
import javax.net.ssl.HostnameVerifier
import javax.net.ssl.SSLContext

/**
 * Creates Ktor HTTP clients pinned to the paired PC's self-signed certificate fingerprint.
 */
object PinnedHttpClientFactory {

    fun create(
        expectedFingerprint: String,
        deviceKeyProvider: () -> String? = { null },
    ): HttpClient {
        val trustManager = PinnedX509TrustManager(expectedFingerprint)
        val sslContext = SSLContext.getInstance("TLS").apply {
            init(null, arrayOf(trustManager), SecureRandom())
        }

        val okHttpClient = OkHttpClient.Builder()
            .sslSocketFactory(sslContext.socketFactory, trustManager)
            // Self-signed LAN certs are authenticated strictly by pinned cert SHA-256 above.
            .hostnameVerifier(HostnameVerifier { _, _ -> true })
            .connectTimeout(10, TimeUnit.SECONDS)
            .readTimeout(30, TimeUnit.SECONDS)
            .writeTimeout(60, TimeUnit.SECONDS)
            .build()

        return HttpClient(OkHttp) {
            engine {
                preconfigured = okHttpClient
            }
            install(ContentNegotiation) {
                json(Json { ignoreUnknownKeys = true })
            }
            install(DefaultRequest) {
                deviceKeyProvider()?.takeIf { it.isNotBlank() }?.let { key ->
                    header(ProtocolConstants.HEADER_DEVICE_KEY, key)
                }
            }
        }
    }
}
