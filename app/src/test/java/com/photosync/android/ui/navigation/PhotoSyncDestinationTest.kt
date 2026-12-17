package com.photosync.android.ui.navigation

import org.junit.Assert.assertEquals
import org.junit.Test

class PhotoSyncDestinationTest {
    @Test
    fun `navigation destinations match gallery floating bar order and labels`() {
        val labels = PhotoSyncDestination.entries.map { it.label }
        assertEquals(listOf("Pictures", "Albums", "Collections", "Menu"), labels)
    }

    @Test
    fun `navigation routes are unique and non-blank`() {
        val routes = PhotoSyncDestination.entries.map { it.route }
        assertEquals(routes.size, routes.distinct().size)
        routes.forEach { route ->
            assert(route.isNotBlank())
        }
    }
}
