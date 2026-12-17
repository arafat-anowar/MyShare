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

/**
 * Preserves original photo/video timestamps on disk and extracts EXIF capture dates
 * from JPEG APP1 segments without modifying or re-encoding image bytes.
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
                            val parsed = parseTiffExifDate(payload, offset = 6, zoneId = zoneId)
                            if (parsed != null) return@runCatching parsed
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

    private fun isExifHeader(payload: ByteArray): Boolean =
        payload.size >= 14 &&
            payload[0] == 'E'.code.toByte() &&
            payload[1] == 'x'.code.toByte() &&
            payload[2] == 'i'.code.toByte() &&
            payload[3] == 'f'.code.toByte() &&
            payload[4] == 0.toByte() &&
            payload[5] == 0.toByte()

    private fun parseTiffExifDate(
        data: ByteArray,
        offset: Int,
        zoneId: ZoneId,
    ): Long? {
        if (offset + 8 > data.size) return null
        val order = when {
            data[offset] == 'I'.code.toByte() && data[offset + 1] == 'I'.code.toByte() -> ByteOrder.LITTLE_ENDIAN
            data[offset] == 'M'.code.toByte() && data[offset + 1] == 'M'.code.toByte() -> ByteOrder.BIG_ENDIAN
            else -> return null
        }
        val buf = ByteBuffer.wrap(data, offset, data.size - offset).slice().order(order)
        if (buf.getShort(2).toInt() and 0xFFFF != 42) return null
        val ifd0Offset = buf.getInt(4)
        val ifd0Tags = readIfdTags(buf, ifd0Offset)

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

    private data class IfdEntry(val type: Int, val count: Int, val valueOrOffset: Int)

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
            result[tag] = IfdEntry(type, valCount, valueOrOffset)
        }
        return result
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
