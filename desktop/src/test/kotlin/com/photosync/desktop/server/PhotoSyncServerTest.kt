package com.photosync.desktop.server

import org.junit.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class PhotoSyncServerTest {
    @Test
    fun `server starts on ephemeral port and stops cleanly`() {
        val server = PhotoSyncServer(
            host = "127.0.0.1",
            requestedPort = 0,
            serverName = "Test-PC",
        )

        assertFalse(server.status.value.running)
        val port = server.start()
        assertTrue(port in 1..65535)
        assertTrue(server.status.value.running)
        assertTrue(server.actualPort == port)

        server.close()
        assertFalse(server.status.value.running)
        assertTrue(server.actualPort == 0)
    }
}
