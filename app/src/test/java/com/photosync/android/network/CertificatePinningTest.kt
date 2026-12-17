package com.photosync.android.network

import com.photosync.shared.mock.MockPhotoSyncServer
import com.photosync.shared.protocol.ApiEndpoints
import com.photosync.shared.protocol.PairRequest
import com.photosync.shared.protocol.PairResponse
import com.photosync.shared.protocol.PingResponse
import io.ktor.client.call.body
import io.ktor.client.request.get
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.http.ContentType
import io.ktor.http.HttpStatusCode
import io.ktor.http.contentType
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import javax.net.ssl.SSLHandshakeException

class CertificatePinningTest {

    @Test
    fun `pinned client pairs and pings mock server with matching fingerprint`() = runTest {
        MockPhotoSyncServer().use { server ->
            val port = server.start()
            val qr = server.issuePairingPayload()

            var storedKey: String? = null
            PinnedHttpClientFactory.create(
                expectedFingerprint = qr.certFingerprint,
                deviceKeyProvider = { storedKey },
            ).use { client ->
                val baseUrl = "https://${qr.ip}:$port"

                val unauthPing = client.get("$baseUrl${ApiEndpoints.PING}")
                assertEquals(HttpStatusCode.Unauthorized, unauthPing.status)

                val pairResponse = client.post("$baseUrl${ApiEndpoints.PAIR}") {
                    contentType(ContentType.Application.Json)
                    setBody(
                        PairRequest(
                            deviceId = "pixel-test",
                            deviceName = "Test Phone",
                            pairingToken = qr.pairingToken,
                        ),
                    )
                }
                assertEquals(HttpStatusCode.OK, pairResponse.status)
                val paired = pairResponse.body<PairResponse>()
                storedKey = paired.deviceKey

                val pingResponse = client.get("$baseUrl${ApiEndpoints.PING}")
                assertEquals(HttpStatusCode.OK, pingResponse.status)
                assertTrue(pingResponse.body<PingResponse>().ok)
            }
        }
    }

    @Test
    fun `pinned client rejects mismatched certificate fingerprint`() = runTest {
        MockPhotoSyncServer().use { server ->
            val port = server.start()
            val wrongFingerprint = "SHA256:" + "00:".repeat(31) + "00"

            PinnedHttpClientFactory.create(expectedFingerprint = wrongFingerprint).use { client ->
                var rejected = false
                try {
                    client.get("https://127.0.0.1:$port${ApiEndpoints.PING}")
                } catch (e: SSLHandshakeException) {
                    rejected = true
                } catch (e: CertificateMismatchException) {
                    rejected = true
                }
                assertTrue("Expected certificate mismatch rejection", rejected)
            }
        }
    }
}
