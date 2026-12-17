package com.photosync.desktop.server

import com.photosync.desktop.DesktopAppConfig
import com.photosync.desktop.model.PairedDevice
import com.photosync.desktop.model.PairedDeviceStore
import com.photosync.shared.protocol.ApiEndpoints
import com.photosync.shared.protocol.PingResponse
import com.photosync.shared.protocol.ProtocolConstants
import io.ktor.client.call.body
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.test.runTest
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import kotlin.test.assertEquals
import kotlin.test.assertFails
import kotlin.test.assertTrue

class PingEndpointTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun `GET ping returns server metadata for paired device over pinned HTTPS`() = runTest {
        val certManager = TlsCertificateManager(tempFolder.newFolder("tls").toPath())
        val deviceStore = PairedDeviceStore(tempFolder.newFolder("dev").toPath().resolve("devices.json"))
        deviceStore.upsert(
            PairedDevice(
                deviceId = "dev-1",
                deviceName = "Pixel 9",
                deviceKey = "dk_test_valid",
                pairedAtMillis = 1000L,
            ),
        )
        val server = PhotoSyncServer(
            host = "127.0.0.1",
            requestedPort = 0,
            serverName = "Test-PC",
            tlsCertificateManager = certManager,
            deviceStore = deviceStore,
        )
        val port = server.start()
        try {
            PinnedTestClient.create(server.tlsMaterial.certFingerprintFormatted).use { client ->
                val response = client.get("https://127.0.0.1:$port${ApiEndpoints.PING}") {
                    header(ProtocolConstants.HEADER_DEVICE_KEY, "dk_test_valid")
                }
                assertEquals(HttpStatusCode.OK, response.status)
                val body = response.body<PingResponse>()
                assertTrue(body.ok)
                assertEquals("Test-PC", body.serverName)
                assertEquals(DesktopAppConfig.APP_VERSION, body.serverVersion)
                assertEquals(ProtocolConstants.PROTOCOL_VERSION, body.protocolVersion)
            }
        } finally {
            server.close()
        }
    }

    @Test
    fun `HTTPS client rejects mismatched certificate fingerprint`() = runTest {
        val certManager = TlsCertificateManager(tempFolder.newFolder("tls-bad").toPath())
        val server = PhotoSyncServer(
            host = "127.0.0.1",
            requestedPort = 0,
            serverName = "Test-PC",
            tlsCertificateManager = certManager,
        )
        val port = server.start()
        try {
            PinnedTestClient.create("0".repeat(64)).use { client ->
                assertFails {
                    client.get("https://127.0.0.1:$port${ApiEndpoints.PING}")
                }
            }
        } finally {
            server.close()
        }
    }
}
