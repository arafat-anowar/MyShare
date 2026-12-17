package com.photosync.desktop.data

import com.photosync.desktop.model.MediaItemRecord
import com.photosync.desktop.model.PairedDevice
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneOffset

class MediaSearchEngineTest {

    private val zone = ZoneOffset.UTC
    private val nowMillis = LocalDate.of(2026, 6, 15).atTime(12, 0).toInstant(zone).toEpochMilli()

    private fun sampleItem(
        id: String,
        fileName: String,
        mimeType: String = "image/jpeg",
        albumName: String? = "Camera",
        deviceId: String = "pixel-9",
        date: LocalDate = LocalDate.of(2026, 6, 15),
    ): LibraryMediaItem {
        val ts = date.atTime(10, 0).toInstant(zone).toEpochMilli()
        return LibraryMediaItem(
            record = MediaItemRecord(
                id = id,
                fileName = fileName,
                relativePath = "$albumName/$fileName",
                mimeType = mimeType,
                sizeBytes = 1024L,
                sha256 = "hash-$id",
                takenAtMillis = ts,
                modifiedAtMillis = ts,
                deviceId = deviceId,
                storedFilePath = "C:/Backup/$fileName",
                createdAtMillis = ts,
            ),
            albumName = albumName,
        )
    }

    private val sampleItems = listOf(
        sampleItem("1", "IMG_beach_01.jpg", "image/jpeg", "Camera", "pixel-9", LocalDate.of(2026, 6, 15)),
        sampleItem("2", "VID_sunset.mp4", "video/mp4", "Camera", "pixel-9", LocalDate.of(2026, 6, 10)),
        sampleItem("3", "Screenshot_receipt.png", "image/png", "Screenshots", "galaxy-s25", LocalDate.of(2026, 5, 25)),
        sampleItem("4", "IMG_winter_trip.jpg", "image/jpeg", "Trips", "galaxy-s25", LocalDate.of(2025, 12, 20)),
    )

    private val deviceNames = mapOf(
        "pixel-9" to "Pixel 9 Pro",
        "galaxy-s25" to "Galaxy S25",
    )

    @Test
    fun `query matches filename, album, and device display name with multiple tokens`() {
        val byFileAndAlbum = MediaSearchEngine.filter(
            items = sampleItems,
            filter = MediaSearchFilter(query = "receipt screenshots"),
            deviceNamesById = deviceNames,
            nowMillis = nowMillis,
            zoneId = zone,
        )
        assertEquals(listOf("3"), byFileAndAlbum.map { it.record.id })

        val byDeviceName = MediaSearchEngine.filter(
            items = sampleItems,
            filter = MediaSearchFilter(query = "pixel"),
            deviceNamesById = deviceNames,
            nowMillis = nowMillis,
            zoneId = zone,
        )
        assertEquals(listOf("1", "2"), byDeviceName.map { it.record.id })
    }

    @Test
    fun `media type filter separates photos and videos`() {
        val photos = MediaSearchEngine.filter(
            items = sampleItems,
            filter = MediaSearchFilter(mediaType = MediaTypeFilter.PHOTOS),
            nowMillis = nowMillis,
            zoneId = zone,
        )
        assertEquals(listOf("1", "3", "4"), photos.map { it.record.id })

        val videos = MediaSearchEngine.filter(
            items = sampleItems,
            filter = MediaSearchFilter(mediaType = MediaTypeFilter.VIDEOS),
            nowMillis = nowMillis,
            zoneId = zone,
        )
        assertEquals(listOf("2"), videos.map { it.record.id })
    }

    @Test
    fun `date presets and custom ISO date bounds filter accurately`() {
        val today = MediaSearchEngine.filter(
            items = sampleItems,
            filter = MediaSearchFilter(datePreset = DateRangePreset.TODAY),
            nowMillis = nowMillis,
            zoneId = zone,
        )
        assertEquals(listOf("1"), today.map { it.record.id })

        val last7Days = MediaSearchEngine.filter(
            items = sampleItems,
            filter = MediaSearchFilter(datePreset = DateRangePreset.LAST_7_DAYS),
            nowMillis = nowMillis,
            zoneId = zone,
        )
        assertEquals(listOf("1", "2"), last7Days.map { it.record.id })

        val customRange = MediaSearchEngine.filter(
            items = sampleItems,
            filter = MediaSearchFilter(
                datePreset = DateRangePreset.CUSTOM,
                customStartDateText = "2026-05-01",
                customEndDateText = "2026-06-12",
            ),
            nowMillis = nowMillis,
            zoneId = zone,
        )
        assertEquals(listOf("2", "3"), customRange.map { it.record.id })
    }

    @Test
    fun `album and device filters compose with active criteria tracking`() {
        val filter = MediaSearchFilter(albumName = "Screenshots", deviceId = "galaxy-s25")
        assertTrue(filter.hasActiveCriteria)
        assertTrue(filter.hasNonQueryFilters)

        val result = MediaSearchEngine.filter(
            items = sampleItems,
            filter = filter,
            deviceNamesById = deviceNames,
            nowMillis = nowMillis,
            zoneId = zone,
        )
        assertEquals(listOf("3"), result.map { it.record.id })
        assertFalse(MediaSearchFilter().hasActiveCriteria)
    }

    @Test
    fun `availableAlbums and availableDevices return sorted distinct options`() {
        val paired = listOf(
            PairedDevice("pixel-9", "Pixel 9 Pro", "k1", 100L),
            PairedDevice("galaxy-s25", "Galaxy S25", "k2", 200L),
        )
        assertEquals(listOf("Camera", "Screenshots", "Trips"), MediaSearchEngine.availableAlbums(sampleItems))
        assertEquals(
            listOf("Galaxy S25", "Pixel 9 Pro"),
            MediaSearchEngine.availableDevices(sampleItems, paired).map { it.displayName },
        )
    }
}
