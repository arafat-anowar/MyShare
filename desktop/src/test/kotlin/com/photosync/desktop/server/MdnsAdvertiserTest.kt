package com.photosync.desktop.server

import org.junit.Test
import java.net.InetAddress
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class MdnsAdvertiserTest {

    @Test
    fun `builds JmDNS service info matching Android NsdManager service type`() {
        assertEquals("_photosync._tcp.local.", MdnsAdvertiser.jmdnsServiceType())

        val info = MdnsAdvertiser.buildServiceInfo(serviceName = "Desk-PC", port = 8443)
        assertEquals("_photosync._tcp.local.", info.type)
        assertEquals("Desk-PC", info.name)
        assertEquals(8443, info.port)
        assertEquals("1", info.getPropertyString("protocol"))
    }

    @Test
    fun `advertiser starts and closes cleanly on loopback interface`() {
        val advertiser = MdnsAdvertiser()
        assertFalse(advertiser.isAdvertising)

        advertiser.start(
            port = 8443,
            serviceName = "Test-PC",
            bindAddress = InetAddress.getLoopbackAddress(),
        )
        assertTrue(advertiser.isAdvertising)

        advertiser.close()
        assertFalse(advertiser.isAdvertising)
    }
}
