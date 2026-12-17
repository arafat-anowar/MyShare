package com.photosync.desktop.storage

import com.photosync.desktop.data.DesktopDatabaseFactory
import com.photosync.desktop.data.MediaRepository
import com.photosync.desktop.model.MediaItemRecord
import kotlinx.coroutines.test.runTest
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.file.Files
import kotlin.test.assertEquals
import kotlin.test.assertNotNull

class ExifLocationExtractorTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    /**
     * Builds a minimal JPEG with SOI + APP1 ("Exif\0\0" + TIFF IFD0 + ExifIFD + GPS IFD) + EOI.
     */
    private fun buildSyntheticJpegWithExif(
        order: ByteOrder,
        dateTimeOriginal: String,
        latRef: String,
        latDms: Triple<Int, Int, Int>,
        lonRef: String,
        lonDms: Triple<Int, Int, Int>,
    ): ByteArray {
        val tiffSize = 256
        val buf = ByteBuffer.allocate(tiffSize).order(order)
        if (order == ByteOrder.LITTLE_ENDIAN) {
            buf.put('I'.code.toByte()); buf.put('I'.code.toByte())
        } else {
            buf.put('M'.code.toByte()); buf.put('M'.code.toByte())
        }
        buf.putShort(42)
        buf.putInt(8) // IFD0 offset

        val exifIfdOffset = 40
        val gpsIfdOffset = 80
        val dateStringOffset = 150
        val latValuesOffset = 176
        val lonValuesOffset = 200

        // IFD0 at 8: 2 entries (ExifIFDPointer 0x8769, GPSInfoIFDPointer 0x8825)
        buf.position(8)
        buf.putShort(2)
        putIfdEntry(buf, 0x8769, 4, 1, exifIfdOffset)
        putIfdEntry(buf, 0x8825, 4, 1, gpsIfdOffset)
        buf.putInt(0)

        // Exif IFD at 40: DateTimeOriginal 0x9003
        buf.position(exifIfdOffset)
        buf.putShort(1)
        putIfdEntry(buf, 0x9003, 2, 20, dateStringOffset)
        buf.putInt(0)

        // GPS IFD at 80: 4 entries (LatRef 1, Lat 2, LonRef 3, Lon 4)
        buf.position(gpsIfdOffset)
        buf.putShort(4)
        putInlineAsciiEntry(buf, 0x0001, latRef)
        putIfdEntry(buf, 0x0002, 5, 3, latValuesOffset)
        putInlineAsciiEntry(buf, 0x0003, lonRef)
        putIfdEntry(buf, 0x0004, 5, 3, lonValuesOffset)
        buf.putInt(0)

        // Date ASCII at 150
        buf.position(dateStringOffset)
        buf.put("$dateTimeOriginal\u0000".toByteArray(Charsets.US_ASCII))

        // Lat/Lon rationals
        buf.position(latValuesOffset)
        putRational(buf, latDms.first, 1)
        putRational(buf, latDms.second, 1)
        putRational(buf, latDms.third * 100, 100)

        buf.position(lonValuesOffset)
        putRational(buf, lonDms.first, 1)
        putRational(buf, lonDms.second, 1)
        putRational(buf, lonDms.third * 100, 100)

        val tiffBytes = buf.array()
        val app1PayloadLen = 2 + 6 + tiffBytes.size
        val out = ByteArrayOutputStream()
        out.write(byteArrayOf(0xFF.toByte(), 0xD8.toByte())) // SOI
        out.write(byteArrayOf(0xFF.toByte(), 0xE1.toByte())) // APP1
        out.write((app1PayloadLen shr 8) and 0xFF)
        out.write(app1PayloadLen and 0xFF)
        out.write("Exif\u0000\u0000".toByteArray(Charsets.US_ASCII))
        out.write(tiffBytes)
        out.write(byteArrayOf(0xFF.toByte(), 0xD9.toByte())) // EOI
        return out.toByteArray()
    }

    private fun putIfdEntry(buf: ByteBuffer, tag: Int, type: Int, count: Int, valueOrOffset: Int) {
        buf.putShort(tag.toShort())
        buf.putShort(type.toShort())
        buf.putInt(count)
        buf.putInt(valueOrOffset)
    }

    private fun putInlineAsciiEntry(buf: ByteBuffer, tag: Int, value: String) {
        buf.putShort(tag.toShort())
        buf.putShort(2) // ASCII
        buf.putInt(2)
        val raw = "${value.first()}\u0000\u0000\u0000".toByteArray(Charsets.US_ASCII)
        buf.put(raw, 0, 4)
    }

    private fun putRational(buf: ByteBuffer, num: Int, den: Int) {
        buf.putInt(num)
        buf.putInt(den)
    }

    @Test
    fun `extracts EXIF GPS latitude and longitude in both little-endian N-E and big-endian S-W formats`() {
        val root = tempFolder.newFolder("exif-gps").toPath()

        val tokyoJpg = root.resolve("tokyo.jpg")
        Files.write(
            tokyoJpg,
            buildSyntheticJpegWithExif(
                order = ByteOrder.LITTLE_ENDIAN,
                dateTimeOriginal = "2026:06:15 09:30:00",
                latRef = "N",
                latDms = Triple(35, 40, 56),
                lonRef = "E",
                lonDms = Triple(139, 46, 1),
            ),
        )
        val tokyoGps = MediaMetadataPreserver.extractExifLocation(tokyoJpg)
        assertNotNull(tokyoGps)
        assertEquals(35.682222, tokyoGps.latitude, 0.001)
        assertEquals(139.766944, tokyoGps.longitude, 0.001)
        assertNotNull(MediaMetadataPreserver.extractExifTakenAtMillis(tokyoJpg))

        val sydneyJpg = root.resolve("sydney.jpg")
        Files.write(
            sydneyJpg,
            buildSyntheticJpegWithExif(
                order = ByteOrder.BIG_ENDIAN,
                dateTimeOriginal = "2026:06:16 14:15:00",
                latRef = "S",
                latDms = Triple(33, 52, 8),
                lonRef = "W",
                lonDms = Triple(151, 12, 33),
            ),
        )
        val sydneyGps = MediaMetadataPreserver.extractExifLocation(sydneyJpg)
        assertNotNull(sydneyGps)
        assertEquals(-33.868889, sydneyGps.latitude, 0.001)
        assertEquals(-151.209167, sydneyGps.longitude, 0.001)
    }

    @Test
    fun `persists extracted GPS coordinates in Room and preserves on upsert`() = runTest {
        val dbPath = tempFolder.newFolder("gps-db").toPath().resolve("photosync.db")
        val repo = MediaRepository(DesktopDatabaseFactory.open(dbPath))
        try {
            val rec = MediaItemRecord(
                id = "gps-1",
                fileName = "dhaka.jpg",
                relativePath = "2026/06/dhaka.jpg",
                mimeType = "image/jpeg",
                sizeBytes = 100L,
                sha256 = "e".repeat(64),
                takenAtMillis = 1_700_000_000_000L,
                modifiedAtMillis = 1_700_000_000_000L,
                deviceId = "pixel-9",
                storedFilePath = "C:/Backup/dhaka.jpg",
                createdAtMillis = 1_700_000_000_000L,
            )
            repo.saveMedia(rec, albumName = "Camera", latitude = 23.8103, longitude = 90.4125)
            val saved = repo.listLibraryMedia().single()
            assertEquals(23.8103, saved.latitude)
            assertEquals(90.4125, saved.longitude)

            // Re-upserting without coordinates preserves existing location
            repo.saveMedia(rec, albumName = "Camera")
            val reloaded = repo.listLibraryMedia().single()
            assertEquals(23.8103, reloaded.latitude)
            assertEquals(90.4125, reloaded.longitude)
        } finally {
            repo.close()
        }
    }
}
