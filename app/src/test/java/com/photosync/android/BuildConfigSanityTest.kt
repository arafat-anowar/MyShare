package com.photosync.android

import com.photosync.shared.protocol.ProtocolConstants
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class BuildConfigSanityTest {
    @Test
    fun `app version and shared protocol constants matches release track`() {
        assertTrue(BuildConfig.VERSION_NAME in setOf("0.10", "1.0"))
        assertTrue(BuildConfig.VERSION_CODE >= 40)
        assertEquals(1, ProtocolConstants.PROTOCOL_VERSION)
    }
}
