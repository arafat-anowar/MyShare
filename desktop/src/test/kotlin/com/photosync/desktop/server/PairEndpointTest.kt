package com.photosync.desktop.server

import com.photosync.desktop.DesktopAppConfig
import com.photosync.desktop.model.PairedDeviceStore
import com.photosync.shared.protocol.ApiEndpoints
import com.photosync.shared.protocol.PairRequest
import com.photosync.shared.protocol.PairResponse
import com.photosync.shared.protocol.ProtocolConstants
import io.ktor.client.call.body
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.http.ContentType
import io.ktor.http.HttpStatusCode
import io.ktor.http.contentType
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class PairEndpointTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun `POST pair issues device key after user allows and rejects token reuse`() = runTest {
        val certManager = TlsCertificateManager(tempFolder.newFolder("tls").toPath())
        val deviceStore = PairedDeviceStore(tempFolder.newFolder("dev").toPath().resolve("devices.json"))
        val pairingManager = PairingManager()
        val server = PhotoSyncServer(
            host = "127.0.0.1",
            requestedPort = 0,
            serverName = "Test-PC",
            tlsCertificateManager = certManager,
            deviceStore = deviceStore,
            pairingManager = pairingManager,
        )
        val port = server.start()
        try {
            val session = pairingManager.issueSession(
                port = port,
                certFingerprint = server.tlsMaterial.certFingerprintFormatted,
                ipAddress = "127.0.0.1",
            )

            val approvalJob = launch {
                val pending = pairingManager.pendingApproval.filterNotNull().first()
                assertEquals("Pixel 9", pending.deviceName)
                pairingManager.resolvePendingApproval(pending.requestId, allowed = true)
            }

            PinnedTestClient.create(server.tlsMaterial.certFingerprintFormatted).use { client ->
                val response = client.post("https://127.0.0.1:$port${ApiEndpoints.PAIR}") {
                    contentType(ContentType.Application.Json)
                    setBody(
                        PairRequest(
                            deviceId = "dev-1",
                            deviceName = "Pixel 9",
                            pairingToken = session.payload.pairingToken,
                        ),
                    )
                }
                assertEquals(HttpStatusCode.OK, response.status)
                val body = response.body<PairResponse>()
                assertTrue(body.deviceKey.startsWith("dk_"))
                assertEquals("Test-PC", body.serverName)
                assertEquals(DesktopAppConfig.APP_VERSION, body.serverVersion)
                assertEquals(ProtocolConstants.PROTOCOL_VERSION, body.protocolVersion)

                approvalJob.join()
                assertEquals(1, deviceStore.listAll().size)
                assertEquals(body.deviceKey, deviceStore.listAll().first().deviceKey)

                // Reusing the same single-use token must fail with 401
                val reuseResponse = client.post("https://127.0.0.1:$port${ApiEndpoints.PAIR}") {
                    contentType(ContentType.Application.Json)
                    setBody(
                        PairRequest(
                            deviceId = "dev-1",
                            deviceName = "Pixel 9",
                            pairingToken = session.payload.pairingToken,
                        ),
                    )
                }
                assertEquals(HttpStatusCode.Unauthorized, reuseResponse.status)
            }
        } finally {
            server.close()
        }
    }

    @Test
    fun `POST pair returns 403 when user denies and 401 when token expired`() = runTest {
        var now = 1_000_000L
        val certManager = TlsCertificateManager(tempFolder.newFolder("tls2").toPath())
        val deviceStore = PairedDeviceStore(tempFolder.newFolder("dev2").toPath().resolve("devices.json"))
        val pairingManager = PairingManager(tokenTtlMillis = 120_000L, clockMillis = { now })
        val server = PhotoSyncServer(
            host = "127.0.0.1",
            requestedPort = 0,
            serverName = "Test-PC",
            tlsCertificateManager = certManager,
            deviceStore = deviceStore,
            pairingManager = pairingManager,
        )
        val port = server.start()
        try {
            val denySession = pairingManager.issueSession(port, server.tlsMaterial.certFingerprintFormatted, "127.0.0.1")
            val denyJob = launch {
                val pending = pairingManager.pendingApproval.filterNotNull().first()
                pairingManager.resolvePendingApproval(pending.requestId, allowed = false)
            }

            PinnedTestClient.create(server.tlsMaterial.certFingerprintFormatted).use { client ->
                val denyResponse = client.post("https://127.0.0.1:$port${ApiEndpoints.PAIR}") {
                    contentType(ContentType.Application.Json)
                    setBody(
                        PairRequest(
                            deviceId = "dev-2",
                            deviceName = "Galaxy S25",
                            pairingToken = denySession.payload.pairingToken,
                        ),
                    )
                }
                assertEquals(HttpStatusCode.Forbidden, denyResponse.status)
                denyJob.join()
                assertTrue(deviceStore.listAll().isEmpty())

                val expiredSession = pairingManager.issueSession(port, server.tlsMaterial.certFingerprintFormatted, "127.0.0.1")
                now += 120_001L
                delay(10)
                val expiredResponse = client.post("https://127.0.0.1:$port${ApiEndpoints.PAIR}") {
                    contentType(ContentType.Application.Json)
                    setBody(
                        PairRequest(
                            deviceId = "dev-3",
                            deviceName = "Pixel 8",
                            pairingToken = expiredSession.payload.pairingToken,
                        ),
                    )
                }
                assertEquals(HttpStatusCode.Unauthorized, expiredResponse.status)
            }
        } finally {
            server.close()
        }
    }
}
