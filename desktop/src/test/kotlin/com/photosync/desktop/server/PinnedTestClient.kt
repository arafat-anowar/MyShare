package com.photosync.desktop.server

import com.photosync.shared.hashing.Sha256Hasher
import io.ktor.client.HttpClient
import io.ktor.client.engine.cio.CIO
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.serialization.kotlinx.json.json
import kotlinx.serialization.json.Json
import java.security.cert.CertificateException
import java.security.cert.X509Certificate
import javax.net.ssl.X509TrustManager

object PinnedTestClient {
    fun normalizeFingerprint(fingerprint: String): String =
        fingerprint
            .trim()
            .removePrefix("SHA256:")
            .removePrefix("sha256:")
            .replace(":", "")
            .replace(" ", "")
            .lowercase()

    fun create(expectedFingerprint: String): HttpClient {
        val expectedHex = normalizeFingerprint(expectedFingerprint)
        val trustManager = object : X509TrustManager {
            override fun checkClientTrusted(chain: Array<out X509Certificate>?, authType: String?) = Unit

            override fun checkServerTrusted(chain: Array<out X509Certificate>?, authType: String?) {
                val leaf = chain?.firstOrNull()
                    ?: throw CertificateException("Empty server certificate chain")
                val actualHex = Sha256Hasher.hashBytes(leaf.encoded)
                if (!actualHex.equals(expectedHex, ignoreCase = true)) {
                    throw CertificateException("Certificate fingerprint mismatch: expected=$expectedHex actual=$actualHex")
                }
            }

            override fun getAcceptedIssuers(): Array<X509Certificate> = emptyArray()
        }

        return HttpClient(CIO) {
            install(ContentNegotiation) {
                json(Json { ignoreUnknownKeys = true })
            }
            engine {
                https {
                    this.trustManager = trustManager
                }
            }
        }
    }
}
