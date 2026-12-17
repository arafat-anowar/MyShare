package com.photosync.android.permissions

import android.Manifest
import android.os.Build
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MediaPermissionsTest {

    @Test
    fun `requiredPermissions adapts across Android versions`() {
        val legacy = MediaPermissions.requiredPermissions(Build.VERSION_CODES.P)
        assertEquals(listOf(Manifest.permission.READ_EXTERNAL_STORAGE), legacy)

        val api33 = MediaPermissions.requiredPermissions(Build.VERSION_CODES.TIRAMISU)
        assertTrue(Manifest.permission.READ_MEDIA_IMAGES in api33)
        assertTrue(Manifest.permission.POST_NOTIFICATIONS in api33)
        assertFalse(Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED in api33)

        val api34 = MediaPermissions.requiredPermissions(Build.VERSION_CODES.UPSIDE_DOWN_CAKE)
        assertTrue(Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED in api34)
        assertFalse(Manifest.permission.ACCESS_LOCAL_NETWORK in api34)

        val api37 = MediaPermissions.requiredPermissions(37)
        assertTrue(Manifest.permission.ACCESS_LOCAL_NETWORK in api37)
    }

    @Test
    fun `evaluateAccessLevel distinguishes Full, PartialSelected, and Denied`() {
        val partial = MediaPermissions.evaluateAccessLevel(Build.VERSION_CODES.UPSIDE_DOWN_CAKE) { perm ->
            perm == Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED
        }
        assertEquals(MediaAccessLevel.PartialSelected, partial)

        val full = MediaPermissions.evaluateAccessLevel(Build.VERSION_CODES.UPSIDE_DOWN_CAKE) { perm ->
            perm == Manifest.permission.READ_MEDIA_IMAGES
        }
        assertEquals(MediaAccessLevel.Full, full)

        val denied = MediaPermissions.evaluateAccessLevel(Build.VERSION_CODES.UPSIDE_DOWN_CAKE) { false }
        assertEquals(MediaAccessLevel.Denied, denied)
    }
}
