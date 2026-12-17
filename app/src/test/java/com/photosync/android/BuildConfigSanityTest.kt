package com.photosync.android

import com.photosync.shared.protocol.ProtocolConstants
import org.junit.Assert.assertEquals
import org.junit.Test

class BuildConfigSanityTest {
    @Test
    fun `app version and shared protocol constants match v0_2`() {
        assertEquals("0.2", BuildConfig.VERSION_NAME)
        assertEquals(2, BuildConfig.VERSION_CODE)
        assertEquals(1, ProtocolConstants.PROTOCOL_VERSION)
    }
}
