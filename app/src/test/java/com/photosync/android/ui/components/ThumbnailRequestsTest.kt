package com.photosync.android.ui.components

import org.junit.Assert.assertTrue
import org.junit.Test

class ThumbnailRequestsTest {

    @Test
    fun `bounded thumbnail tiers preserve strictly ascending decode sizes`() {
        assertTrue(ThumbnailRequests.FILMSTRIP_THUMB_PX in 64..160)
        assertTrue(ThumbnailRequests.GRID_THUMB_PX > ThumbnailRequests.FILMSTRIP_THUMB_PX)
        assertTrue(ThumbnailRequests.ALBUM_COVER_PX > ThumbnailRequests.GRID_THUMB_PX)
        assertTrue(ThumbnailRequests.VIEWER_PREVIEW_PX > ThumbnailRequests.ALBUM_COVER_PX)
    }
}
