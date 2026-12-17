package com.photosync.desktop.storage

import com.photosync.shared.protocol.UploadInitRequest
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.file.Files
import java.time.ZoneOffset
import java.time.ZonedDateTime
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals

class MediaMetadataPreserverTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun `extracts JPEG EXIF DateTimeOriginal, preserves bytes, and sets file timestamps`() {
        val root = tempFolder.newFolder("exif").toPath()
        val tempFile = tempFolder.newFile("capture.jpg.part").toPath()
        val jpegWithExif = buildMinimalJpegWithExif("2024:07:04 18:30:15")
        Files.write(tempFile, jpegWithExif)

        val expectedMillis = ZonedDateTime.of(2024, 7, 4, 18, 30, 15, 0, ZoneOffset.UTC)
            .toInstant().toEpochMilli()

        val mover = YearMonthDestinationMover(zoneId = ZoneOffset.UTC)
        val (target, relative, effectiveTakenAt) = mover.finalizeToLibrary(
            tempFile = tempFile,
            backupRoot = root,
            init = UploadInitRequest(
                fileName = "capture.jpg",
                fileSize = jpegWithExif.size.toLong(),
                sha256 = "a".repeat(64),
                mimeType = "image/jpeg",
                takenAtMillis = null,
                modifiedAtMillis = 1_760_000_000_000L,
            ),
        )

        assertEquals("2024/07/capture.jpg", relative)
        assertEquals(expectedMillis, effectiveTakenAt)
        assertEquals(expectedMillis, Files.getLastModifiedTime(target).toMillis())
        assertContentEquals(jpegWithExif, Files.readAllBytes(target))
    }

    private fun buildMinimalJpegWithExif(dateTimeOriginal: String): ByteArray {
        val dateBytes = (dateTimeOriginal + "\u0000").toByteArray(Charsets.US_ASCII)
        // TIFF layout (little-endian):
        // 0..7: header ("II", 42, ifd0=8)
        // 8..21: IFD0 (1 entry: tag 0x8769 ExifIFDPointer -> offset 26)
        // 22..25: next IFD = 0
        // 26..39: ExifIFD (1 entry: tag 0x9003 DateTimeOriginal -> offset 44)
        // 40..43: next IFD = 0
        // 44..63: ASCII date bytes
        val tiffSize = 44 + dateBytes.size
        val tiff = ByteBuffer.allocate(tiffSize).order(ByteOrder.LITTLE_ENDIAN)
        tiff.put('I'.code.toByte())
        tiff.put('I'.code.toByte())
        tiff.putShort(42)
        tiff.putInt(8)

        // IFD0
        tiff.putShort(1)
        tiff.putShort(0x8769.toShort())
        tiff.putShort(4) // LONG
        tiff.putInt(1)
        tiff.putInt(26)
        tiff.putInt(0)

        // ExifIFD
        tiff.putShort(1)
        tiff.putShort(0x9003.toShort())
        tiff.putShort(2) // ASCII
        tiff.putInt(dateBytes.size)
        tiff.putInt(44)
        tiff.putInt(0)

        tiff.put(dateBytes)
        val tiffBytes = tiff.array()

        val app1PayloadSize = 2 + 6 + tiffBytes.size
        val out = ByteArrayOutputStream()
        out.write(0xFF)
        out.write(0xD8) // SOI
        out.write(0xFF)
        out.write(0xE1) // APP1
        out.write((app1PayloadSize shr 8) and 0xFF)
        out.write(app1PayloadSize and 0xFF)
        out.write("Exif\u0000\u0000".toByteArray(Charsets.US_ASCII))
        out.write(tiffBytes)
        out.write(0xFF)
        out.write(0xD9) // EOI
        return out.toByteArray()
    }
}
