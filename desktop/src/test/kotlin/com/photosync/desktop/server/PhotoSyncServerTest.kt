package com.photosync.desktop.server

import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class PhotoSyncServerTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun `HTTPS server starts on ephemeral port and stops cleanly`() {
        val certManager = TlsCertificateManager(tempFolder.newFolder("tls").toPath())
        val server = PhotoSyncServer(
            host = "127.0.0.1",
            requestedPort = 0,
            serverName = "Test-PC",
            tlsCertificateManager = certManager,
        )

        assertFalse(server.status.value.running)
        val port = server.start()
        assertTrue(port in 1..65535)
        assertTrue(server.status.value.running)
        assertTrue(server.status.value.certFingerprintFormatted.startsWith("SHA256:"))
        assertTrue(server.actualPort == port)

        server.close()
        assertFalse(server.status.value.running)
        assertTrue(server.actualPort == 0)
    }
}
