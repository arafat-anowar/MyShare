package com.photosync.android

import com.photosync.shared.protocol.ProtocolConstants
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class BuildConfigSanityTest {
    @Test
    fun `app version and shared protocol constants matches release track`() {
        assertTrue(BuildConfig.VERSION_NAME.isNotBlank())
        assertTrue(BuildConfig.VERSION_CODE >= 42)
        assertEquals(1, ProtocolConstants.PROTOCOL_VERSION)
    }
}
