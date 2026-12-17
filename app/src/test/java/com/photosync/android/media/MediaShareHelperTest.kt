package com.photosync.android.media

import com.photosync.android.data.SyncMediaEntity
import org.junit.Assert.assertEquals
import org.junit.Test

class MediaShareHelperTest {

    @Test
    fun `resolveShareMimeType handles single, homogeneous multi, and mixed batches`() {
        val photo1 = sample(1L, mime = "image/jpeg", isVideo = false)
        val photo2 = sample(2L, mime = "image/png", isVideo = false)
        val video1 = sample(3L, mime = "video/mp4", isVideo = true)
        val blankVideo = sample(4L, mime = "", isVideo = true)

        assertEquals("*/*", MediaShareHelper.resolveShareMimeType(emptyList()))
        assertEquals("image/jpeg", MediaShareHelper.resolveShareMimeType(listOf(photo1)))
        assertEquals("video/*", MediaShareHelper.resolveShareMimeType(listOf(blankVideo)))
        assertEquals("image/*", MediaShareHelper.resolveShareMimeType(listOf(photo1, photo2)))
        assertEquals("video/*", MediaShareHelper.resolveShareMimeType(listOf(video1, blankVideo)))
        assertEquals("*/*", MediaShareHelper.resolveShareMimeType(listOf(photo1, video1)))
    }

    private fun sample(id: Long, mime: String, isVideo: Boolean) = SyncMediaEntity(
        mediaStoreId = id,
        contentUri = "content://media/$id",
        displayName = "ITEM_$id",
        albumName = "Camera",
        mimeType = mime,
        sizeBytes = 1024L,
        modifiedAtMillis = 1000L,
        isVideo = isVideo,
    )
}
