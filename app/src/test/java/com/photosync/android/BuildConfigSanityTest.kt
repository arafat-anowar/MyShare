package com.photosync.android

import com.photosync.shared.protocol.ProtocolConstants
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class BuildConfigSanityTest {
    @Test
    fun `app version and shared protocol constants match v0_5`() {
        assertEquals("0.5", BuildConfig.VERSION_NAME)
        assertTrue(BuildConfig.VERSION_CODE >= 18)
        assertEquals(1, ProtocolConstants.PROTOCOL_VERSION)
    }
}
