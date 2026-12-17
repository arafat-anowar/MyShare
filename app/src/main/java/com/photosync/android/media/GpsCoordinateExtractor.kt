package com.photosync.android.media

import android.content.Context
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import androidx.exifinterface.media.ExifInterface
import com.photosync.android.data.SyncMediaEntity
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToLong

sealed interface GpsExtractionOutcome {
    data class Indexed(val latitude: Double?, val longitude: Double?) : GpsExtractionOutcome
    data object DeferredPermissionRequired : GpsExtractionOutcome
}

data class GeoLocationCluster(
    val key: String,
    val centerLatitude: Double,
    val centerLongitude: Double,
    val label: String,
    val items: List<SyncMediaEntity>,
) {
    val coverItem: SyncMediaEntity
        get() = items.first()
}

/**
 * Extracts and validates GPS coordinates from local images/videos and clusters photos by proximity.
 */
object GpsCoordinateExtractor {
    private val iso6709Regex = Regex("""^([+-]\d+(?:\.\d+)?)([+-]\d+(?:\.\d+)?)""")

    fun isValidCoordinate(latitude: Double, longitude: Double): Boolean {
        if (latitude.isNaN() || longitude.isNaN()) return false
        if (latitude.isInfinite() || longitude.isInfinite()) return false
        if (latitude < -90.0 || latitude > 90.0) return false
        if (longitude < -180.0 || longitude > 180.0) return false
        if (abs(latitude) < 1e-6 && abs(longitude) < 1e-6) return false
        return true
    }

    fun parseIso6709Location(raw: String?): Pair<Double, Double>? {
        val trimmed = raw?.trim().orEmpty()
        if (trimmed.isEmpty()) return null
        val match = iso6709Regex.find(trimmed) ?: return null
        val lat = match.groupValues[1].toDoubleOrNull() ?: return null
        val lon = match.groupValues[2].toDoubleOrNull() ?: return null
        return if (isValidCoordinate(lat, lon)) lat to lon else null
    }

    fun formatCoordinates(latitude: Double, longitude: Double): String {
        val latHem = if (latitude >= 0.0) "N" else "S"
        val lonHem = if (longitude >= 0.0) "E" else "W"
        return String.format(
            Locale.US,
            "%.4f° %s, %.4f° %s",
            abs(latitude),
            latHem,
            abs(longitude),
            lonHem,
        )
    }

    /**
     * Groups geotagged library items into coarse spatial buckets (~5.5 km at the equator for 0.05°).
     */
    fun clusterByArea(
        items: List<SyncMediaEntity>,
        bucketDegrees: Double = 0.05,
    ): List<GeoLocationCluster> {
        val safeStep = bucketDegrees.coerceAtLeast(0.005)
        val grouped = LinkedHashMap<Pair<Long, Long>, MutableList<SyncMediaEntity>>()

        items.forEach { item ->
            val lat = item.latitude ?: return@forEach
            val lon = item.longitude ?: return@forEach
            if (item.trashedAtMillis != null || item.isHidden) return@forEach
            if (!isValidCoordinate(lat, lon)) return@forEach

            val bucket = Pair(
                (lat / safeStep).roundToLong(),
                (lon / safeStep).roundToLong(),
            )
            grouped.getOrPut(bucket) { mutableListOf() }.add(item)
        }

        return grouped.entries.map { (bucket, groupItems) ->
            val avgLat = groupItems.mapNotNull { it.latitude }.average()
            val avgLon = groupItems.mapNotNull { it.longitude }.average()
            GeoLocationCluster(
                key = "${bucket.first}_${bucket.second}",
                centerLatitude = avgLat,
                centerLongitude = avgLon,
                label = formatCoordinates(avgLat, avgLon),
                items = groupItems.sortedByDescending { it.takenAtMillis ?: it.modifiedAtMillis },
            )
        }.sortedByDescending { it.items.size }
    }

    fun extractFromMedia(
        context: Context,
        scanner: MediaStoreScanner,
        item: SyncMediaEntity,
    ): GpsExtractionOutcome {
        val coords = if (item.isVideo) {
            extractVideoCoordinates(context, scanner, item.contentUri)
        } else {
            extractImageCoordinates(scanner, item.contentUri)
        }
        if (coords != null) {
            return GpsExtractionOutcome.Indexed(coords.first, coords.second)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && !scanner.hasMediaLocationPermission()) {
            return GpsExtractionOutcome.DeferredPermissionRequired
        }
        return GpsExtractionOutcome.Indexed(latitude = null, longitude = null)
    }

    private fun extractImageCoordinates(
        scanner: MediaStoreScanner,
        contentUri: String,
    ): Pair<Double, Double>? = runCatching {
        scanner.openOriginalInputStream(contentUri)?.use { input ->
            val latLong = ExifInterface(input).latLong ?: return@use null
            val lat = latLong[0]
            val lon = latLong[1]
            if (isValidCoordinate(lat, lon)) lat to lon else null
        }
    }.getOrNull()

    private fun extractVideoCoordinates(
        context: Context,
        scanner: MediaStoreScanner,
        contentUri: String,
    ): Pair<Double, Double>? {
        val uri = Uri.parse(contentUri)
        val targetUri = if (
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q &&
            scanner.hasMediaLocationPermission()
        ) {
            runCatching { MediaStore.setRequireOriginal(uri) }.getOrDefault(uri)
        } else {
            uri
        }
        val retriever = MediaMetadataRetriever()
        return try {
            retriever.setDataSource(context, targetUri)
            val raw = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_LOCATION)
            parseIso6709Location(raw)
        } catch (_: Throwable) {
            null
        } finally {
            runCatching { retriever.release() }
        }
    }
}
