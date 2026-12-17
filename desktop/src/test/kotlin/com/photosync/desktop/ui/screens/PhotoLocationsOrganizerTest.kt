package com.photosync.desktop.ui.screens

import com.photosync.desktop.data.LibraryMediaItem
import com.photosync.desktop.model.MediaItemRecord
import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class PhotoLocationsOrganizerTest {

    private fun itemWithLocation(
        id: String,
        lat: Double?,
        lon: Double?,
        ts: Long,
    ): LibraryMediaItem = LibraryMediaItem(
        record = MediaItemRecord(
            id = id,
            fileName = "$id.jpg",
            relativePath = "2026/06/$id.jpg",
            mimeType = "image/jpeg",
            sizeBytes = 100L,
            sha256 = "f".repeat(64),
            takenAtMillis = ts,
            modifiedAtMillis = ts,
            deviceId = "dev-1",
            storedFilePath = "C:/Backup/$id.jpg",
            createdAtMillis = ts,
        ),
        latitude = lat,
        longitude = lon,
    )

    @Test
    fun `clusters nearby coordinates, skips non-geotagged photos, and projects equirectangular canvas points`() {
        val items = listOf(
            itemWithLocation("d1", 23.8103, 90.4125, 1000L),
            itemWithLocation("d2", 23.8150, 90.4180, 2000L),
            itemWithLocation("t1", 35.6822, 139.7669, 3000L),
            itemWithLocation("none", null, null, 4000L),
        )

        val clusters = PhotoLocationsOrganizer.clusterByLocation(items)
        assertEquals(2, clusters.size)
        assertEquals(2, clusters[0].items.size)
        assertEquals("d2", clusters[0].coverItem.record.id)
        assertEquals(1, clusters[1].items.size)
        assertEquals("t1", clusters[1].coverItem.record.id)

        val center = PhotoLocationsOrganizer.projectToCanvas(0.0, 0.0, 360f, 180f)
        assertEquals(180f, center.x, 0.01f)
        assertEquals(90f, center.y, 0.01f)

        val url = PhotoLocationsOrganizer.externalMapUrl(23.8103, 90.4125)
        assertTrue(url.startsWith("https://www.openstreetmap.org/"))
    }
}
