package com.photosync.android

import com.photosync.shared.protocol.ProtocolConstants
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class BuildConfigSanityTest {
    @Test
    fun `app version and shared protocol constants match v0_2`() {
        assertEquals("0.2", BuildConfig.VERSION_NAME)
        assertTrue(BuildConfig.VERSION_CODE >= 2)
        assertEquals(1, ProtocolConstants.PROTOCOL_VERSION)
    }
}
