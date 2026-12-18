package com.photosync.desktop.data

import com.photosync.desktop.model.PairedDevice
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeParseException

enum class MediaTypeFilter(val label: String) {
    ALL("All"),
    PHOTOS("Photos"),
    VIDEOS("Videos"),
}

enum class DateRangePreset(val label: String) {
    ANY_TIME("Any date"),
    TODAY("Today"),
    LAST_7_DAYS("Last 7 days"),
    LAST_30_DAYS("Last 30 days"),
    THIS_YEAR("This year"),
    CUSTOM("Custom"),
}

data class DeviceFilterOption(
    val deviceId: String,
    val displayName: String,
)

data class MediaSearchFilter(
    val query: String = "",
    val mediaType: MediaTypeFilter = MediaTypeFilter.ALL,
    val datePreset: DateRangePreset = DateRangePreset.ANY_TIME,
    val customStartDateText: String = "",
    val customEndDateText: String = "",
    val albumName: String? = null,
    val deviceId: String? = null,
    val smartCategory: String? = null,
    val faceClusterId: String? = null,
    val onlyBlurry: Boolean = false,
) {
    val hasActiveCriteria: Boolean
        get() = query.isNotBlank() ||
            mediaType != MediaTypeFilter.ALL ||
            datePreset != DateRangePreset.ANY_TIME ||
            !albumName.isNullOrBlank() ||
            !deviceId.isNullOrBlank() ||
            !smartCategory.isNullOrBlank() ||
            !faceClusterId.isNullOrBlank() ||
            onlyBlurry

    val hasNonQueryFilters: Boolean
        get() = mediaType != MediaTypeFilter.ALL ||
            datePreset != DateRangePreset.ANY_TIME ||
            !albumName.isNullOrBlank() ||
            !deviceId.isNullOrBlank() ||
            !smartCategory.isNullOrBlank() ||
            !faceClusterId.isNullOrBlank() ||
            onlyBlurry
}

/**
 * Full-library desktop search engine filtering by multi-token text query,
 * media type, date range preset or custom ISO dates, album, and source phone.
 */
object MediaSearchEngine {

    fun filter(
        items: List<LibraryMediaItem>,
        filter: MediaSearchFilter,
        deviceNamesById: Map<String, String> = emptyMap(),
        nowMillis: Long = System.currentTimeMillis(),
        zoneId: ZoneId = ZoneId.systemDefault(),
        smartIndexesById: Map<String, SmartMediaIndexRecord> = emptyMap(),
    ): List<LibraryMediaItem> {
        if (items.isEmpty()) return emptyList()
        val tokens = filter.query
            .trim()
            .split(Regex("\\s+"))
            .filter { it.isNotEmpty() }
        val dateBounds = resolveDateBounds(filter, nowMillis, zoneId)
        val targetAlbum = filter.albumName?.trim()?.takeIf { it.isNotEmpty() }
        val targetDeviceId = filter.deviceId?.trim()?.takeIf { it.isNotEmpty() }
        val targetCategory = filter.smartCategory?.trim()?.takeIf { it.isNotEmpty() }
        val targetFaceCluster = filter.faceClusterId?.trim()?.takeIf { it.isNotEmpty() }

        return items.filter { item ->
            val smartIdx = smartIndexesById[item.record.id]
            matchesMediaType(item, filter.mediaType) &&
                matchesDateBounds(item.effectiveTimestampMillis, dateBounds) &&
                matchesAlbum(item, targetAlbum) &&
                matchesDevice(item, targetDeviceId) &&
                (targetCategory == null || smartIdx?.autoCategory.equals(targetCategory, ignoreCase = true)) &&
                (targetFaceCluster == null || smartIdx?.faceClusterId == targetFaceCluster) &&
                (!filter.onlyBlurry || smartIdx?.isBlurry == true) &&
                matchesQueryTokens(item, tokens, deviceNamesById, smartIdx)
        }
    }

    fun availableAlbums(items: List<LibraryMediaItem>): List<String> =
        items.asSequence()
            .map { it.resolvedAlbumName() }
            .distinct()
            .sortedBy { it.lowercase() }
            .toList()

    fun countItemsByDevice(items: List<LibraryMediaItem>): Map<String, Int> =
        items.groupingBy { it.record.deviceId }.eachCount()

    fun availableDevices(
        items: List<LibraryMediaItem>,
        pairedDevices: List<PairedDevice>,
    ): List<DeviceFilterOption> {
        val namesById = pairedDevices.associate { it.deviceId to it.deviceName }
        val ids = linkedSetOf<String>()
        pairedDevices.forEach { ids.add(it.deviceId) }
        items.forEach { ids.add(it.record.deviceId) }
        return ids.map { id ->
            DeviceFilterOption(
                deviceId = id,
                displayName = namesById[id]?.takeIf { it.isNotBlank() } ?: id,
            )
        }.sortedBy { it.displayName.lowercase() }
    }

    fun parseIsoDateOrNull(text: String): LocalDate? {
        val trimmed = text.trim()
        if (trimmed.isEmpty()) return null
        return try {
            LocalDate.parse(trimmed)
        } catch (_: DateTimeParseException) {
            null
        }
    }

    internal fun resolveDateBounds(
        filter: MediaSearchFilter,
        nowMillis: Long,
        zoneId: ZoneId,
    ): Pair<Long?, Long?> {
        val today = Instant.ofEpochMilli(nowMillis).atZone(zoneId).toLocalDate()
        return when (filter.datePreset) {
            DateRangePreset.ANY_TIME -> null to null
            DateRangePreset.TODAY -> startOfDayMillis(today, zoneId) to endOfDayMillis(today, zoneId)
            DateRangePreset.LAST_7_DAYS -> startOfDayMillis(today.minusDays(6), zoneId) to endOfDayMillis(today, zoneId)
            DateRangePreset.LAST_30_DAYS -> startOfDayMillis(today.minusDays(29), zoneId) to endOfDayMillis(today, zoneId)
            DateRangePreset.THIS_YEAR -> {
                val jan1 = LocalDate.of(today.year, 1, 1)
                startOfDayMillis(jan1, zoneId) to endOfDayMillis(today, zoneId)
            }
            DateRangePreset.CUSTOM -> {
                val start = parseIsoDateOrNull(filter.customStartDateText)?.let { startOfDayMillis(it, zoneId) }
                val end = parseIsoDateOrNull(filter.customEndDateText)?.let { endOfDayMillis(it, zoneId) }
                if (start != null && end != null && start > end) end to start else start to end
            }
        }
    }

    private fun startOfDayMillis(date: LocalDate, zoneId: ZoneId): Long =
        date.atStartOfDay(zoneId).toInstant().toEpochMilli()

    private fun endOfDayMillis(date: LocalDate, zoneId: ZoneId): Long =
        date.plusDays(1).atStartOfDay(zoneId).toInstant().toEpochMilli() - 1L

    private fun matchesMediaType(item: LibraryMediaItem, mediaType: MediaTypeFilter): Boolean = when (mediaType) {
        MediaTypeFilter.ALL -> true
        MediaTypeFilter.PHOTOS -> !item.isVideo
        MediaTypeFilter.VIDEOS -> item.isVideo
    }

    private fun matchesDateBounds(timestampMillis: Long, bounds: Pair<Long?, Long?>): Boolean {
        val (startMillis, endMillis) = bounds
        if (startMillis != null && timestampMillis < startMillis) return false
        if (endMillis != null && timestampMillis > endMillis) return false
        return true
    }

    private fun matchesAlbum(item: LibraryMediaItem, targetAlbum: String?): Boolean {
        if (targetAlbum == null) return true
        return item.resolvedAlbumName().equals(targetAlbum, ignoreCase = true)
    }

    private fun matchesDevice(item: LibraryMediaItem, targetDeviceId: String?): Boolean {
        if (targetDeviceId == null) return true
        return item.record.deviceId == targetDeviceId
    }

    private fun matchesQueryTokens(
        item: LibraryMediaItem,
        tokens: List<String>,
        deviceNamesById: Map<String, String>,
        smartIdx: SmartMediaIndexRecord?,
    ): Boolean {
        if (tokens.isEmpty()) return true
        val deviceName = deviceNamesById[item.record.deviceId].orEmpty()
        val album = item.resolvedAlbumName()
        val searchable = buildString {
            append(item.record.fileName).append(' ')
            append(item.record.relativePath).append(' ')
            append(album).append(' ')
            append(item.record.deviceId).append(' ')
            append(deviceName)
            if (smartIdx != null) {
                append(' ').append(smartIdx.autoCategory)
                if (smartIdx.tags.isNotEmpty()) {
                    append(' ').append(smartIdx.tags.joinToString(" "))
                }
                if (smartIdx.ocrText.isNotBlank()) {
                    append(' ').append(smartIdx.ocrText)
                }
                if (smartIdx.faceCount > 0) {
                    append(" face people")
                }
            }
        }
        return tokens.all { token -> searchable.contains(token, ignoreCase = true) }
    }
}
