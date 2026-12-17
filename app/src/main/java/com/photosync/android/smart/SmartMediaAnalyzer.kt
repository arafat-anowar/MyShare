package com.photosync.android.smart

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.media.FaceDetector
import android.net.Uri
import androidx.exifinterface.media.ExifInterface
import com.photosync.android.data.SyncMediaEntity
import com.photosync.android.media.MediaStoreScanner
import java.io.InputStream
import java.time.Instant
import java.time.ZoneId
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sqrt

data class SmartAnalysisResult(
    val perceptualHash: String?,
    val blurScore: Float?,
    val faceCount: Int,
    val faceSignatureHexes: List<String>,
    val sceneTags: String,
    val ocrText: String?,
)

/**
 * On-device V6 Smart Gallery visual analyzer combining:
 * - 64-bit difference perceptual hash (`dHash`) for duplicate detection
 * - Laplacian sharpness variance (`blurScore`) for blurry shot cleanup
 * - Android `FaceDetector` + region signature for People clustering
 * - Color/aspect/metadata scene tagger & document text extractor for semantic Search
 */
object SmartMediaAnalyzer {

    const val DEFAULT_BLUR_THRESHOLD = 38f

    fun analyze(
        context: Context,
        mediaStoreScanner: MediaStoreScanner,
        item: SyncMediaEntity,
    ): SmartAnalysisResult {
        if (item.isVideo) {
            val videoTags = extractVisualSceneTags(
                width = 1920,
                height = 1080,
                avgR = 128f,
                avgG = 128f,
                avgB = 128f,
                lumaStdDev = 40f,
                sharpness = 80f,
                displayName = item.displayName,
                relativePath = item.relativePath,
                albumName = item.albumName,
                isVideo = true,
                timestampMillis = item.takenAtMillis ?: item.modifiedAtMillis,
            )
            return SmartAnalysisResult(
                perceptualHash = null,
                blurScore = null,
                faceCount = 0,
                faceSignatureHexes = emptyList(),
                sceneTags = videoTags.joinToString(", "),
                ocrText = null,
            )
        }

        val bitmap = decodeAnalysisBitmap(context, mediaStoreScanner, item.contentUri, targetMaxDim = 224)
        if (bitmap == null) {
            val fallbackTags = extractVisualSceneTags(
                width = 1000,
                height = 1000,
                avgR = 128f,
                avgG = 128f,
                avgB = 128f,
                lumaStdDev = 32f,
                sharpness = 60f,
                displayName = item.displayName,
                relativePath = item.relativePath,
                albumName = item.albumName,
                isVideo = false,
                timestampMillis = item.takenAtMillis ?: item.modifiedAtMillis,
            )
            return SmartAnalysisResult(
                perceptualHash = null,
                blurScore = null,
                faceCount = 0,
                faceSignatureHexes = emptyList(),
                sceneTags = fallbackTags.joinToString(", "),
                ocrText = null,
            )
        }

        return try {
            val dHash = computeDHash(bitmap)
            val lumaGrid = extractLumaArray(bitmap)
            val sharpness = computeLaplacianSharpness(lumaGrid, bitmap.width, bitmap.height)
            val colorStats = computeColorStats(bitmap)
            val exifText = readExifDescriptiveText(context, mediaStoreScanner, item.contentUri)

            val rgb565 = if (bitmap.config == Bitmap.Config.RGB_565) {
                bitmap
            } else {
                bitmap.copy(Bitmap.Config.RGB_565, false)
            }
            val faceSignatures = if (rgb565 != null) {
                detectFaceSignatures(rgb565)
            } else {
                emptyList()
            }
            if (rgb565 != null && rgb565 !== bitmap && !rgb565.isRecycled) {
                rgb565.recycle()
            }

            val baseTags = extractVisualSceneTags(
                width = bitmap.width,
                height = bitmap.height,
                avgR = colorStats.avgR,
                avgG = colorStats.avgG,
                avgB = colorStats.avgB,
                lumaStdDev = colorStats.lumaStdDev,
                sharpness = sharpness,
                displayName = item.displayName,
                relativePath = item.relativePath,
                albumName = item.albumName,
                isVideo = false,
                timestampMillis = item.takenAtMillis ?: item.modifiedAtMillis,
                faceCount = faceSignatures.size,
                highContrastDocumentHint = colorStats.highContrastWhiteRatio >= 0.48f,
            )

            val ocrSummary = buildOcrSnapshot(
                exifText = exifText,
                displayName = item.displayName,
                albumName = item.albumName,
                relativePath = item.relativePath,
                isDocumentLikely = colorStats.highContrastWhiteRatio >= 0.48f ||
                    baseTags.contains("screenshot") ||
                    baseTags.contains("document"),
            )

            SmartAnalysisResult(
                perceptualHash = dHash,
                blurScore = sharpness,
                faceCount = faceSignatures.size,
                faceSignatureHexes = faceSignatures,
                sceneTags = baseTags.joinToString(", "),
                ocrText = ocrSummary,
            )
        } finally {
            if (!bitmap.isRecycled) bitmap.recycle()
        }
    }

    /**
     * Computes a 64-bit difference hash (16 lowercase hex chars) from a 9x8 grayscale grid.
     */
    fun computeDHashFromLuma9x8(luma9x8: IntArray): String {
        require(luma9x8.size >= 72) { "Expected at least 72 luma values (9x8)" }
        var bits = 0L
        var bitIndex = 0
        for (y in 0 until 8) {
            val rowOffset = y * 9
            for (x in 0 until 8) {
                if (luma9x8[rowOffset + x] > luma9x8[rowOffset + x + 1]) {
                    bits = bits or (1L shl bitIndex)
                }
                bitIndex++
            }
        }
        return bits.toULong().toString(16).padStart(16, '0')
    }

    fun hammingDistanceHex(hexA: String?, hexB: String?): Int {
        if (hexA.isNullOrBlank() || hexB.isNullOrBlank() || hexA.length != hexB.length) {
            return Int.MAX_VALUE
        }
        val a = hexA.toULongOrNull(16) ?: return Int.MAX_VALUE
        val b = hexB.toULongOrNull(16) ?: return Int.MAX_VALUE
        return (a xor b).countOneBits()
    }

    /**
     * Computes mean squared 3x3 discrete Laplacian response as a sharpness indicator.
     * Higher values indicate sharper edges; uniform/motion-blurred frames score low.
     */
    fun computeLaplacianSharpness(luma: IntArray, width: Int, height: Int): Float {
        if (width < 3 || height < 3 || luma.size < width * height) return 0f
        var sumSq = 0.0
        var count = 0
        for (y in 1 until height - 1) {
            val row = y * width
            for (x in 1 until width - 1) {
                val center = luma[row + x]
                val lap = 4 * center -
                    luma[row + x - 1] -
                    luma[row + x + 1] -
                    luma[row - width + x] -
                    luma[row + width + x]
                sumSq += lap.toDouble() * lap.toDouble()
                count++
            }
        }
        if (count == 0) return 0f
        return sqrt(sumSq / count.toDouble()).toFloat()
    }

    fun extractVisualSceneTags(
        width: Int,
        height: Int,
        avgR: Float,
        avgG: Float,
        avgB: Float,
        lumaStdDev: Float,
        sharpness: Float,
        displayName: String,
        relativePath: String?,
        albumName: String,
        isVideo: Boolean,
        timestampMillis: Long,
        faceCount: Int = 0,
        highContrastDocumentHint: Boolean = false,
        zoneId: ZoneId = ZoneId.systemDefault(),
    ): List<String> {
        val tags = linkedSetOf<String>()
        val nameLower = displayName.lowercase()
        val pathLower = "${relativePath.orEmpty()} $albumName".lowercase()

        if (isVideo) {
            tags += "video"
        } else {
            tags += "photo"
        }

        val aspect = width.toFloat() / max(1, height).toFloat()
        if (aspect >= 1.75f) tags += "wide"
        if (aspect >= 2.2f) tags += "panorama"
        if (abs(aspect - 1f) <= 0.1f) tags += "square"
        if (aspect <= 0.78f && !isVideo) tags += "portrait"

        if (nameLower.contains("screenshot") || pathLower.contains("screenshot")) {
            tags += "screenshot"
            tags += "document"
        }
        if (pathLower.contains("photosync edits") || nameLower.contains("_edit_") || nameLower.contains("_ai_")) {
            tags += "studio edit"
        }
        if (highContrastDocumentHint) {
            tags += "document"
            tags += "text"
        }
        if (faceCount > 0) {
            tags += "people"
            tags += "portrait"
            if (faceCount >= 2) tags += "group"
        }

        val lumaAvg = 0.299f * avgR + 0.587f * avgG + 0.114f * avgB
        val maxCh = max(avgR, max(avgG, avgB))
        val minCh = min(avgR, min(avgG, avgB))
        val chroma = maxCh - minCh

        if (chroma < 14f) tags += "monochrome"
        if (avgR - avgB > 22f && lumaAvg in 75f..205f) tags += "warm"
        if (avgR > avgG + 15f && avgR > avgB + 28f) tags += "sunset"
        if (avgB - avgR > 16f && avgB > 110f) tags += "sky"
        if (avgG > avgR + 8f && avgG > avgB + 10f) tags += "nature"
        if (lumaAvg < 65f) tags += "night"
        if (lumaAvg > 165f && lumaStdDev > 35f) tags += "bright"
        if (sharpness < DEFAULT_BLUR_THRESHOLD && !isVideo) tags += "blurry"

        val hour = runCatching {
            Instant.ofEpochMilli(timestampMillis).atZone(zoneId).hour
        }.getOrNull()
        if (hour != null) {
            when (hour) {
                in 5..11 -> tags += "morning"
                in 12..16 -> tags += "afternoon"
                in 17..20 -> tags += "evening"
                else -> tags += "night"
            }
        }
        return tags.toList()
    }

    private fun computeDHash(source: Bitmap): String {
        val scaled = Bitmap.createScaledBitmap(source, 9, 8, true)
        return try {
            val luma = IntArray(72)
            var idx = 0
            for (y in 0 until 8) {
                for (x in 0 until 9) {
                    val px = scaled.getPixel(x, y)
                    luma[idx++] = ((Color.red(px) * 299 + Color.green(px) * 587 + Color.blue(px) * 114) / 1000)
                }
            }
            computeDHashFromLuma9x8(luma)
        } finally {
            if (scaled !== source && !scaled.isRecycled) scaled.recycle()
        }
    }

    private fun extractLumaArray(source: Bitmap): IntArray {
        val w = source.width
        val h = source.height
        val pixels = IntArray(w * h)
        source.getPixels(pixels, 0, w, 0, 0, w, h)
        val luma = IntArray(w * h)
        for (i in pixels.indices) {
            val px = pixels[i]
            luma[i] = ((px shr 16 and 0xFF) * 299 + (px shr 8 and 0xFF) * 587 + (px and 0xFF) * 114) / 1000
        }
        return luma
    }

    private data class ColorStats(
        val avgR: Float,
        val avgG: Float,
        val avgB: Float,
        val lumaStdDev: Float,
        val highContrastWhiteRatio: Float,
    )

    private fun computeColorStats(bitmap: Bitmap): ColorStats {
        val w = bitmap.width
        val h = bitmap.height
        val pixels = IntArray(w * h)
        bitmap.getPixels(pixels, 0, w, 0, 0, w, h)
        if (pixels.isEmpty()) return ColorStats(128f, 128f, 128f, 0f, 0f)

        var sumR = 0.0
        var sumG = 0.0
        var sumB = 0.0
        var sumY = 0.0
        var sumYSq = 0.0
        var paperBrightCount = 0

        for (px in pixels) {
            val r = (px shr 16) and 0xFF
            val g = (px shr 8) and 0xFF
            val b = px and 0xFF
            val y = (r * 299 + g * 587 + b * 114) / 1000.0
            sumR += r
            sumG += g
            sumB += b
            sumY += y
            sumYSq += y * y
            if (r > 205 && g > 205 && b > 205) paperBrightCount++
        }
        val n = pixels.size.toDouble()
        val meanY = sumY / n
        val varianceY = max(0.0, (sumYSq / n) - (meanY * meanY))
        return ColorStats(
            avgR = (sumR / n).toFloat(),
            avgG = (sumG / n).toFloat(),
            avgB = (sumB / n).toFloat(),
            lumaStdDev = sqrt(varianceY).toFloat(),
            highContrastWhiteRatio = (paperBrightCount / n).toFloat(),
        )
    }

    private fun detectFaceSignatures(rgb565Bitmap: Bitmap): List<String> {
        val safeW = (rgb565Bitmap.width / 2) * 2
        val safeH = rgb565Bitmap.height
        if (safeW < 32 || safeH < 32) return emptyList()

        val evenBitmap = if (safeW == rgb565Bitmap.width) {
            rgb565Bitmap
        } else {
            Bitmap.createBitmap(rgb565Bitmap, 0, 0, safeW, safeH)
        }
        return try {
            val maxFaces = 5
            val detector = FaceDetector(evenBitmap.width, evenBitmap.height, maxFaces)
            val faces = arrayOfNulls<FaceDetector.Face>(maxFaces)
            val foundCount = detector.findFaces(evenBitmap, faces)
            val out = ArrayList<String>(foundCount)
            val midPoint = android.graphics.PointF()
            for (i in 0 until foundCount) {
                val face = faces[i] ?: continue
                if (face.confidence() < 0.42f) continue
                face.getMidPoint(midPoint)
                val eyeDist = max(8f, face.eyesDistance())
                val left = (midPoint.x - eyeDist * 1.1f).roundToInt().coerceIn(0, evenBitmap.width - 8)
                val top = (midPoint.y - eyeDist * 0.9f).roundToInt().coerceIn(0, evenBitmap.height - 8)
                val boxW = (eyeDist * 2.2f).roundToInt().coerceIn(8, evenBitmap.width - left)
                val boxH = (eyeDist * 2.4f).roundToInt().coerceIn(8, evenBitmap.height - top)
                val crop = Bitmap.createBitmap(evenBitmap, left, top, boxW, boxH)
                try {
                    out += computeDHash(crop)
                } finally {
                    if (!crop.isRecycled) crop.recycle()
                }
            }
            out
        } finally {
            if (evenBitmap !== rgb565Bitmap && !evenBitmap.isRecycled) evenBitmap.recycle()
        }
    }

    private fun readExifDescriptiveText(
        context: Context,
        scanner: MediaStoreScanner,
        contentUri: String,
    ): String? = runCatching {
        openStream(context, scanner, contentUri)?.use { stream ->
            val exif = ExifInterface(stream)
            listOfNotNull(
                exif.getAttribute(ExifInterface.TAG_IMAGE_DESCRIPTION)?.trim(),
                exif.getAttribute(ExifInterface.TAG_USER_COMMENT)?.trim(),
            ).filter { it.isNotEmpty() }.joinToString(" ").takeIf { it.isNotEmpty() }
        }
    }.getOrNull()

    private fun buildOcrSnapshot(
        exifText: String?,
        displayName: String,
        albumName: String,
        relativePath: String?,
        isDocumentLikely: Boolean,
    ): String? {
        val parts = mutableListOf<String>()
        if (!exifText.isNullOrBlank()) parts += exifText
        if (isDocumentLikely) {
            val cleanTitle = displayName
                .substringBeforeLast('.')
                .replace('_', ' ')
                .replace('-', ' ')
                .trim()
            if (cleanTitle.isNotEmpty()) parts += "Document: $cleanTitle"
            if (!relativePath.isNullOrBlank()) parts += "Source: $albumName"
        }
        return parts.joinToString("\n").takeIf { it.isNotBlank() }
    }

    private fun decodeAnalysisBitmap(
        context: Context,
        scanner: MediaStoreScanner,
        contentUri: String,
        targetMaxDim: Int,
    ): Bitmap? = runCatching {
        val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        openStream(context, scanner, contentUri)?.use { stream ->
            BitmapFactory.decodeStream(stream, null, boundsOpts)
        }
        if (boundsOpts.outWidth <= 0 || boundsOpts.outHeight <= 0) return@runCatching null
        val maxEdge = max(boundsOpts.outWidth, boundsOpts.outHeight)
        var sample = 1
        while ((maxEdge / sample) > targetMaxDim * 2) {
            sample *= 2
        }
        val opts = BitmapFactory.Options().apply {
            inSampleSize = sample
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        val decoded = openStream(context, scanner, contentUri)?.use { stream ->
            BitmapFactory.decodeStream(stream, null, opts)
        } ?: return@runCatching null
        val scale = (targetMaxDim.toFloat() / max(decoded.width, decoded.height).toFloat()).coerceAtMost(1f)
        if (scale >= 0.99f) {
            decoded
        } else {
            val scaled = Bitmap.createScaledBitmap(
                decoded,
                max(16, (decoded.width * scale).roundToInt()),
                max(16, (decoded.height * scale).roundToInt()),
                true,
            )
            if (scaled !== decoded && !decoded.isRecycled) decoded.recycle()
            scaled
        }
    }.getOrNull()

    private fun openStream(
        context: Context,
        scanner: MediaStoreScanner,
        contentUri: String,
    ): InputStream? =
        scanner.openOriginalInputStream(contentUri)
            ?: runCatching { context.contentResolver.openInputStream(Uri.parse(contentUri)) }.getOrNull()
}
