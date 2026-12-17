package com.photosync.android.media

import com.photosync.android.data.FakeAlbumSelectionDao
import com.photosync.android.data.FakeSyncMediaDao
import com.photosync.android.data.SyncMediaEntity
import com.photosync.android.data.SyncRepository
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class GpsCoordinateExtractorTest {

    @Test
    fun `validates GPS bounds and rejects sentinel zero coordinates`() {
        assertTrue(GpsCoordinateExtractor.isValidCoordinate(23.8103, 90.4125))
        assertTrue(GpsCoordinateExtractor.isValidCoordinate(-33.8688, 151.2093))
        assertFalse(GpsCoordinateExtractor.isValidCoordinate(0.0, 0.0))
        assertFalse(GpsCoordinateExtractor.isValidCoordinate(91.0, 10.0))
        assertFalse(GpsCoordinateExtractor.isValidCoordinate(10.0, -181.0))
        assertFalse(GpsCoordinateExtractor.isValidCoordinate(Double.NaN, 10.0))
    }

    @Test
    fun `parses ISO-6709 video location metadata`() {
        val sf = GpsCoordinateExtractor.parseIso6709Location("+37.7749-122.4194/")
        assertEquals(37.7749, sf!!.first, 0.0001)
        assertEquals(-122.4194, sf.second, 0.0001)

        val dhaka = GpsCoordinateExtractor.parseIso6709Location("+23.8103+090.4125+14.2CRSWGS_84/")
        assertEquals(23.8103, dhaka!!.first, 0.0001)
        assertEquals(90.4125, dhaka.second, 0.0001)

        assertNull(GpsCoordinateExtractor.parseIso6709Location(null))
        assertNull(GpsCoordinateExtractor.parseIso6709Location("+0.0000+0.0000/"))
        assertNull(GpsCoordinateExtractor.parseIso6709Location("invalid"))
    }

    @Test
    fun `clusters geotagged photos by area while excluding hidden or trashed items`() {
        val dhaka1 = locatedEntity(id = 1L, lat = 23.8103, lon = 90.4125)
        val dhaka2 = locatedEntity(id = 2L, lat = 23.8150, lon = 90.4180)
        val london = locatedEntity(id = 3L, lat = 51.5072, lon = -0.1276)
        val hidden = locatedEntity(id = 4L, lat = 23.8103, lon = 90.4125, isHidden = true)
        val trashed = locatedEntity(id = 5L, lat = 23.8103, lon = 90.4125, trashedAtMillis = 123L)
        val noLocation = locatedEntity(id = 6L, lat = null, lon = null)

        val clusters = GpsCoordinateExtractor.clusterByArea(
            listOf(dhaka1, dhaka2, london, hidden, trashed, noLocation),
        )

        assertEquals(2, clusters.size)
        assertEquals(listOf(2L, 1L), clusters[0].items.map { it.mediaStoreId })
        assertEquals(listOf(3L), clusters[1].items.map { it.mediaStoreId })
        assertTrue(clusters[0].label.endsWith("E"))
    }

    @Test
    fun `repository stores indexed GPS coordinates and streams located media`() = runTest {
        val repo = SyncRepository(FakeSyncMediaDao(), FakeAlbumSelectionDao(), clockMillis = { 5_000L })
        repo.ingestDiscoveredMedia(
            listOf(
                localSample(10L, "IMG_GPS.jpg"),
                localSample(11L, "IMG_NO_GPS.jpg"),
            ),
        )

        assertEquals(listOf(11L, 10L), repo.getUnindexedLocationItems().map { it.mediaStoreId })

        repo.saveLocationResult(10L, latitude = 35.6762, longitude = 139.6503, locationIndexed = true)
        repo.saveLocationResult(11L, latitude = null, longitude = null, locationIndexed = true)

        assertTrue(repo.getUnindexedLocationItems().isEmpty())
        val located = repo.observeLocatedMedia().first()
        assertEquals(listOf(10L), located.map { it.mediaStoreId })
        assertEquals(35.6762, located.first().latitude!!, 0.0001)
    }

    private fun locatedEntity(
        id: Long,
        lat: Double?,
        lon: Double?,
        isHidden: Boolean = false,
        trashedAtMillis: Long? = null,
    ) = SyncMediaEntity(
        mediaStoreId = id,
        contentUri = "content://media/$id",
        displayName = "IMG_$id.jpg",
        albumName = "Camera",
        mimeType = "image/jpeg",
        sizeBytes = 2048L,
        takenAtMillis = 1_700_000_000_000L + id,
        modifiedAtMillis = 1_700_000_000_000L + id,
        latitude = lat,
        longitude = lon,
        locationIndexed = lat != null,
        isHidden = isHidden,
        trashedAtMillis = trashedAtMillis,
    )

    private fun localSample(id: Long, name: String) = LocalMediaItem(
        mediaStoreId = id,
        contentUri = "content://media/$id",
        displayName = name,
        albumName = "Camera",
        relativePath = "DCIM/Camera/",
        mimeType = "image/jpeg",
        sizeBytes = 4096L,
        dateTakenMillis = 1_700_000_000_000L + id,
        dateModifiedMillis = 1_700_000_000_000L + id,
        width = 1080,
        height = 1080,
    )
}
