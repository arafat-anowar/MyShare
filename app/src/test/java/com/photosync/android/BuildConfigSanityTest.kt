package com.photosync.android

import com.photosync.shared.protocol.ProtocolConstants
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class BuildConfigSanityTest {
    @Test
    fun `app version and shared protocol constants match v0_3`() {
        assertEquals("0.3", BuildConfig.VERSION_NAME)
        assertTrue(BuildConfig.VERSION_CODE >= 5)
        assertEquals(1, ProtocolConstants.PROTOCOL_VERSION)
    }
}
