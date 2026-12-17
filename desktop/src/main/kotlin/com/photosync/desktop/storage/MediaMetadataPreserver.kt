package com.photosync.desktop.storage

import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.attribute.BasicFileAttributeView
import java.nio.file.attribute.FileTime
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import kotlin.math.abs

data class GpsCoordinates(
    val latitude: Double,
    val longitude: Double,
)

/**
 * Preserves original photo/video timestamps on disk and extracts EXIF capture dates
 * and GPS coordinates from JPEG APP1 segments without modifying or re-encoding bytes.
 */
object MediaMetadataPreserver {

    private val EXIF_DATE_FORMAT = DateTimeFormatter.ofPattern("yyyy:MM:dd HH:mm:ss")

    fun applyFileTimestamps(path: Path, timestampMillis: Long) {
        if (timestampMillis <= 0L || !Files.exists(path)) return
        val fileTime = FileTime.fromMillis(timestampMillis)
        runCatching {
            val view = Files.getFileAttributeView(path, BasicFileAttributeView::class.java)
            view?.setTimes(fileTime, fileTime, fileTime)
        }.onFailure {
            runCatching { Files.setLastModifiedTime(path, fileTime) }
        }
    }

    fun extractExifTakenAtMillis(
        path: Path,
        zoneId: ZoneId = ZoneId.systemDefault(),
    ): Long? {
        val buf = readTiffBuffer(path) ?: return null
        val ifd0Tags = readIfd0Tags(buf) ?: return null

        val exifIfdPointer = ifd0Tags[0x8769]?.valueOrOffset
        if (exifIfdPointer != null) {
            val exifTags = readIfdTags(buf, exifIfdPointer)
            val original = exifTags[0x9003]?.let { readAsciiString(buf, it) }
            val digitized = exifTags[0x9004]?.let { readAsciiString(buf, it) }
            parseExifDateString(original ?: digitized, zoneId)?.let { return it }
        }

        val fallback = ifd0Tags[0x0132]?.let { readAsciiString(buf, it) }
        return parseExifDateString(fallback, zoneId)
    }

    fun extractExifLocation(path: Path): GpsCoordinates? {
        val buf = readTiffBuffer(path) ?: return null
        val ifd0Tags = readIfd0Tags(buf) ?: return null
        val gpsIfdPointer = ifd0Tags[0x8825]?.valueOrOffset ?: return null
        val gpsTags = readIfdTags(buf, gpsIfdPointer)

        val latEntry = gpsTags[0x0002] ?: return null
        val lonEntry = gpsTags[0x0004] ?: return null
        val rawLat = readGpsDegrees(buf, latEntry) ?: return null
        val rawLon = readGpsDegrees(buf, lonEntry) ?: return null

        val latRef = gpsTags[0x0001]?.let { readShortAsciiOrInline(buf, it) }.orEmpty()
        val lonRef = gpsTags[0x0003]?.let { readShortAsciiOrInline(buf, it) }.orEmpty()

        val lat = if (latRef.startsWith("S", ignoreCase = true)) -abs(rawLat) else abs(rawLat)
        val lon = if (lonRef.startsWith("W", ignoreCase = true)) -abs(rawLon) else abs(rawLon)

        if (!lat.isFinite() || !lon.isFinite() || abs(lat) > 90.0 || abs(lon) > 180.0) {
            return null
        }
        return GpsCoordinates(latitude = lat, longitude = lon)
    }

    private fun readTiffBuffer(path: Path): ByteBuffer? {
        if (!Files.isRegularFile(path)) return null
        return runCatching {
            Files.newInputStream(path).use { input ->
                // JPEG starts with SOI (FF D8)
                if (input.read() != 0xFF || input.read() != 0xD8) return@runCatching null
                while (true) {
                    val markerPrefix = input.read()
                    if (markerPrefix != 0xFF) break
                    var marker = input.read()
                    while (marker == 0xFF) {
                        marker = input.read()
                    }
                    if (marker == -1 || marker == 0xD9 || marker == 0xDA) break
                    val lenHi = input.read()
                    val lenLo = input.read()
                    if (lenHi == -1 || lenLo == -1) break
                    val segmentLength = ((lenHi shl 8) or lenLo) - 2
                    if (segmentLength < 0) break

                    if (marker == 0xE1 && segmentLength <= 2 * 1024 * 1024) {
                        val payload = input.readNBytes(segmentLength)
                        if (payload.size == segmentLength && isExifHeader(payload)) {
                            return@runCatching createTiffSlice(payload, offset = 6)
                        }
                    } else {
                        var remaining = segmentLength.toLong()
                        while (remaining > 0) {
                            val skipped = input.skip(remaining)
                            if (skipped <= 0) {
                                if (input.read() == -1) break
                                remaining--
                            } else {
                                remaining -= skipped
                            }
                        }
                    }
                }
                null
            }
        }.getOrNull()
    }

    private fun createTiffSlice(data: ByteArray, offset: Int): ByteBuffer? {
        if (offset + 8 > data.size) return null
        val order = when {
            data[offset] == 'I'.code.toByte() && data[offset + 1] == 'I'.code.toByte() -> ByteOrder.LITTLE_ENDIAN
            data[offset] == 'M'.code.toByte() && data[offset + 1] == 'M'.code.toByte() -> ByteOrder.BIG_ENDIAN
            else -> return null
        }
        val buf = ByteBuffer.wrap(data, offset, data.size - offset).slice().order(order)
        if (buf.getShort(2).toInt() and 0xFFFF != 42) return null
        return buf
    }

    private fun readIfd0Tags(buf: ByteBuffer): Map<Int, IfdEntry>? {
        val ifd0Offset = buf.getInt(4)
        return readIfdTags(buf, ifd0Offset).takeIf { it.isNotEmpty() }
    }

    private fun isExifHeader(payload: ByteArray): Boolean =
        payload.size >= 14 &&
            payload[0] == 'E'.code.toByte() &&
            payload[1] == 'x'.code.toByte() &&
            payload[2] == 'i'.code.toByte() &&
            payload[3] == 'f'.code.toByte() &&
            payload[4] == 0.toByte() &&
            payload[5] == 0.toByte()

    private data class IfdEntry(
        val type: Int,
        val count: Int,
        val valueOrOffset: Int,
        val rawValueBytes: ByteArray,
    )

    private fun readIfdTags(buf: ByteBuffer, ifdOffset: Int): Map<Int, IfdEntry> {
        if (ifdOffset < 0 || ifdOffset + 2 > buf.limit()) return emptyMap()
        val count = buf.getShort(ifdOffset).toInt() and 0xFFFF
        val result = HashMap<Int, IfdEntry>(count)
        for (i in 0 until count) {
            val entryOffset = ifdOffset + 2 + i * 12
            if (entryOffset + 12 > buf.limit()) break
            val tag = buf.getShort(entryOffset).toInt() and 0xFFFF
            val type = buf.getShort(entryOffset + 2).toInt() and 0xFFFF
            val valCount = buf.getInt(entryOffset + 4)
            val valueOrOffset = buf.getInt(entryOffset + 8)
            val inlineBytes = ByteArray(4) { b -> buf.get(entryOffset + 8 + b) }
            result[tag] = IfdEntry(type, valCount, valueOrOffset, inlineBytes)
        }
        return result
    }

    private fun readShortAsciiOrInline(buf: ByteBuffer, entry: IfdEntry): String? {
        if (entry.type != 2 || entry.count <= 0) return null
        return if (entry.count <= 4) {
            String(entry.rawValueBytes, 0, entry.count, Charsets.US_ASCII).trimEnd('\u0000', ' ')
        } else {
            readAsciiString(buf, entry)
        }
    }

    private fun readGpsDegrees(buf: ByteBuffer, entry: IfdEntry): Double? {
        // GPS latitude/longitude are 3 RATIONALs (type == 5, count == 3, 24 bytes total)
        if (entry.type != 5 || entry.count < 3) return null
        val start = entry.valueOrOffset
        if (start < 0 || start + 24 > buf.limit()) return null
        val deg = readUnsignedRational(buf, start) ?: return null
        val min = readUnsignedRational(buf, start + 8) ?: return null
        val sec = readUnsignedRational(buf, start + 16) ?: return null
        return deg + (min / 60.0) + (sec / 3600.0)
    }

    private fun readUnsignedRational(buf: ByteBuffer, offset: Int): Double? {
        val numerator = buf.getInt(offset).toLong() and 0xFFFFFFFFL
        val denominator = buf.getInt(offset + 4).toLong() and 0xFFFFFFFFL
        if (denominator == 0L) return null
        return numerator.toDouble() / denominator.toDouble()
    }

    private fun readAsciiString(buf: ByteBuffer, entry: IfdEntry): String? {
        if (entry.type != 2 || entry.count <= 0 || entry.count > 64) return null
        val start = entry.valueOrOffset
        if (start < 0 || start + entry.count > buf.limit()) return null
        val bytes = ByteArray(entry.count)
        for (i in 0 until entry.count) {
            bytes[i] = buf.get(start + i)
        }
        return String(bytes, Charsets.US_ASCII).trimEnd('\u0000', ' ')
    }

    private fun parseExifDateString(raw: String?, zoneId: ZoneId): Long? {
        if (raw.isNullOrBlank()) return null
        return runCatching {
            val localDateTime = LocalDateTime.parse(raw.trim(), EXIF_DATE_FORMAT)
            localDateTime.atZone(zoneId).toInstant().toEpochMilli()
        }.getOrNull()
    }
}
