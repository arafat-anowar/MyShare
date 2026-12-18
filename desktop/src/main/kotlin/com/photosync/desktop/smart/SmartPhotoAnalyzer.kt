package com.photosync.desktop.smart

import com.photosync.desktop.data.LibraryMediaItem
import com.photosync.desktop.data.SmartMediaIndexRecord
import com.photosync.desktop.editor.PhotoEditEngine
import com.photosync.shared.protocol.AiModelLicenseRegistry
import java.awt.Color
import java.awt.Font
import java.awt.RenderingHints
import java.awt.image.BufferedImage
import java.nio.file.Files
import java.nio.file.Paths
import java.util.Locale
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sqrt

data class DuplicateGroup(
    val groupId: String,
    val keepMediaId: String,
    val memberIds: List<String>,
    val reason: String,
)

data class FaceClusterGroup(
    val clusterId: String,
    val label: String,
    val mediaIds: List<String>,
)

/**
 * 100% local, offline analyzer for Smart Gallery V6:
 * - Scene & color tags + auto category
 * - Perceptual 64-bit difference hash (dHash) for near-duplicate grouping
 * - Laplacian sharpness / blur score
 * - Offline document/screenshot & connected-component glyph OCR
 * - Local YCbCr skin-oval face region detection & signature clustering
 */
object SmartPhotoAnalyzer {

    const val BLUR_THRESHOLD: Float = 45f
    const val DEFAULT_DUPLICATE_HAMMING_MAX: Int = 8
    private const val FACE_CLUSTER_L1_MAX: Int = 34

    init {
        AiModelLicenseRegistry.BUILTIN_V6_COMPONENTS.forEach {
            AiModelLicenseRegistry.requirePermitted(it)
        }
    }

    private data class GlyphSample(
        val bitmap: BooleanArray, // 11x14 = 154
        val aspect: Float,
    )

    private data class GlyphTemplate(
        val ch: Char,
        val sample: GlyphSample,
    )

    private val glyphTemplates: List<GlyphTemplate> by lazy {
        val chars = ('A'..'Z') + ('0'..'9')
        val canvas = BufferedImage(32, 32, BufferedImage.TYPE_INT_RGB)
        val g = canvas.createGraphics()
        try {
            g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_OFF)
            g.font = Font(Font.SANS_SERIF, Font.BOLD, 20)
            val fm = g.fontMetrics
            chars.map { c ->
                g.color = Color.WHITE
                g.fillRect(0, 0, 32, 32)
                g.color = Color.BLACK
                g.drawString(c.toString(), 4, 4 + fm.ascent)
                val mask = extractNormalizedGlyph(canvas, 0, 0, 32, 32, invert = false)
                GlyphTemplate(c, mask)
            }
        } finally {
            g.dispose()
        }
    }

    fun analyzeFile(
        item: LibraryMediaItem,
        nowMillis: Long = System.currentTimeMillis(),
    ): SmartMediaIndexRecord? {
        if (item.isVideo) return null
        val path = Paths.get(item.record.storedFilePath)
        if (!Files.isRegularFile(path)) return null
        val img = PhotoEditEngine.loadSourceImage(path) ?: return null
        return analyzeImage(
            mediaId = item.record.id,
            fileName = item.record.fileName,
            relativePath = item.record.relativePath,
            contentSha256 = item.record.sha256,
            image = img,
            nowMillis = nowMillis,
        )
    }

    fun analyzeImage(
        mediaId: String,
        fileName: String,
        relativePath: String,
        contentSha256: String,
        image: BufferedImage,
        nowMillis: Long = System.currentTimeMillis(),
    ): SmartMediaIndexRecord {
        val pHash = computeDifferenceHash(image)
        val blurScore = computeSharpnessScore(image)
        val isBlurry = blurScore < BLUR_THRESHOLD
        val faceDetection = detectFaceRegion(image)
        val ocrResult = extractOfflineOcr(image)
        val sceneAnalysis = analyzeSceneTags(
            image = image,
            fileName = fileName,
            relativePath = relativePath,
            isBlurry = isBlurry,
            blurScore = blurScore,
            faceCount = faceDetection.faceCount,
            ocrText = ocrResult.text,
            isDocumentLike = ocrResult.isDocumentLike,
        )

        return SmartMediaIndexRecord(
            mediaId = mediaId,
            contentSha256 = contentSha256.lowercase(Locale.US),
            width = image.width,
            height = image.height,
            tags = sceneAnalysis.tags,
            ocrText = ocrResult.text,
            perceptualHash = pHash,
            blurScore = blurScore,
            isBlurry = isBlurry,
            faceCount = faceDetection.faceCount,
            faceClusterId = null,
            faceSignatureHex = faceDetection.signatureHex,
            autoCategory = sceneAnalysis.autoCategory,
            indexedAtMillis = nowMillis,
        )
    }

    /**
     * Computes a 64-bit difference hash (dHash) over a 9x9 normalized grayscale thumbnail
     * combining horizontal (32 bits) and vertical (32 bits) brightness gradients.
     */
    fun computeDifferenceHash(image: BufferedImage): String {
        val gray = resizeGrayscale(image, 9, 9)
        var hash = 0UL
        var bit = 0
        for (y in 0 until 4) {
            for (x in 0 until 8) {
                if (gray[y * 9 + x] > gray[y * 9 + x + 1]) {
                    hash = hash or (1UL shl bit)
                }
                bit++
            }
        }
        for (y in 0 until 4) {
            val gy = y * 2
            for (x in 0 until 8) {
                if (gray[gy * 9 + x] > gray[(gy + 1) * 9 + x]) {
                    hash = hash or (1UL shl bit)
                }
                bit++
            }
        }
        return hash.toString(16).padStart(16, '0')
    }

    fun hammingDistance(hashA: String, hashB: String): Int {
        val a = hashA.trim().toULongOrNull(16) ?: return 64
        val b = hashB.trim().toULongOrNull(16) ?: return 64
        return java.lang.Long.bitCount((a xor b).toLong())
    }

    /**
     * Variance of discrete 4-neighbor Laplacian on a normalized max-160px grayscale canvas.
     */
    fun computeSharpnessScore(image: BufferedImage): Float {
        val maxDim = 160
        val scale = min(1.0, maxDim.toDouble() / max(image.width, image.height).toDouble())
        val w = max(8, (image.width * scale).roundToInt())
        val h = max(8, (image.height * scale).roundToInt())
        val gray = resizeGrayscale(image, w, h)

        var sum = 0.0
        var sumSq = 0.0
        var count = 0
        for (y in 1 until h - 1) {
            for (x in 1 until w - 1) {
                val idx = y * w + x
                val lap = 4 * gray[idx] - gray[idx - 1] - gray[idx + 1] - gray[idx - w] - gray[idx + w]
                val d = lap.toDouble()
                sum += d
                sumSq += d * d
                count++
            }
        }
        if (count == 0) return 0f
        val mean = sum / count
        val variance = (sumSq / count) - (mean * mean)
        return variance.coerceAtLeast(0.0).toFloat()
    }

    fun findNearDuplicates(
        items: List<LibraryMediaItem>,
        indexesById: Map<String, SmartMediaIndexRecord>,
        maxHammingDistance: Int = DEFAULT_DUPLICATE_HAMMING_MAX,
    ): List<DuplicateGroup> {
        val indexedItems = items.mapNotNull { item ->
            indexesById[item.record.id]?.let { idx -> item to idx }
        }
        if (indexedItems.size < 2) return emptyList()

        val visited = HashSet<String>()
        val groups = mutableListOf<DuplicateGroup>()

        for (i in indexedItems.indices) {
            val (anchorItem, anchorIdx) = indexedItems[i]
            if (!visited.add(anchorItem.record.id)) continue

            val cluster = mutableListOf(anchorItem to anchorIdx)
            for (j in i + 1 until indexedItems.size) {
                val (candItem, candIdx) = indexedItems[j]
                if (candItem.record.id in visited) continue
                val sameSha = anchorItem.record.sha256.equals(candItem.record.sha256, ignoreCase = true)
                val anchorAr = anchorIdx.width.toFloat() / max(1, anchorIdx.height).toFloat()
                val candAr = candIdx.width.toFloat() / max(1, candIdx.height).toFloat()
                val compatibleShape = abs(anchorAr - candAr) <= 0.25f
                val dist = hammingDistance(anchorIdx.perceptualHash, candIdx.perceptualHash)
                if (sameSha || (compatibleShape && dist <= maxHammingDistance)) {
                    visited.add(candItem.record.id)
                    cluster.add(candItem to candIdx)
                }
            }

            if (cluster.size >= 2) {
                val keeper = cluster.maxWith(
                    compareBy<Pair<LibraryMediaItem, SmartMediaIndexRecord>>(
                        { !it.second.isBlurry },
                        { it.second.blurScore },
                        { it.first.record.sizeBytes },
                    ),
                ).first.record.id
                val allExact = cluster.all {
                    it.first.record.sha256.equals(anchorItem.record.sha256, ignoreCase = true)
                }
                groups.add(
                    DuplicateGroup(
                        groupId = "dup_${anchorIdx.perceptualHash.take(8)}_${groups.size + 1}",
                        keepMediaId = keeper,
                        memberIds = cluster.map { it.first.record.id },
                        reason = if (allExact) "Exact duplicate files" else "Visually similar photos",
                    ),
                )
            }
        }
        return groups
    }

    fun assignFaceClusters(records: List<SmartMediaIndexRecord>): List<SmartMediaIndexRecord> {
        val signatures = mutableListOf<Pair<String, String>>() // clusterId -> representative hex
        var nextIndex = 1

        // Preserve stable cluster IDs if already assigned where possible
        records.forEach { rec ->
            val existing = rec.faceClusterId
            val sig = rec.faceSignatureHex
            if (!existing.isNullOrBlank() && !sig.isNullOrBlank() && signatures.none { it.first == existing }) {
                signatures.add(existing to sig)
                val suffixNum = existing.removePrefix("person_").toIntOrNull()
                if (suffixNum != null && suffixNum >= nextIndex) {
                    nextIndex = suffixNum + 1
                }
            }
        }

        return records.map { rec ->
            if (rec.faceCount <= 0 || rec.faceSignatureHex.isNullOrBlank()) {
                rec.copy(faceClusterId = null)
            } else {
                val sig = rec.faceSignatureHex
                val matched = signatures.minByOrNull { signatureDistance(it.second, sig) }
                    ?.takeIf { signatureDistance(it.second, sig) <= FACE_CLUSTER_L1_MAX }
                val clusterId = if (matched != null) {
                    matched.first
                } else {
                    val created = "person_${nextIndex++}"
                    signatures.add(created to sig)
                    created
                }
                rec.copy(faceClusterId = clusterId)
            }
        }
    }

    fun buildFaceGroups(records: List<SmartMediaIndexRecord>): List<FaceClusterGroup> {
        val clustered = assignFaceClusters(records)
        return clustered
            .filter { !it.faceClusterId.isNullOrBlank() }
            .groupBy { it.faceClusterId!! }
            .entries
            .sortedByDescending { it.value.size }
            .mapIndexed { idx, (clusterId, members) ->
                FaceClusterGroup(
                    clusterId = clusterId,
                    label = "Person ${idx + 1}",
                    mediaIds = members.map { it.mediaId },
                )
            }
    }

    private data class FaceDetectionResult(
        val faceCount: Int,
        val signatureHex: String?,
    )

    private fun detectFaceRegion(image: BufferedImage): FaceDetectionResult {
        val size = 72
        val scaled = scaleImage(image, size, size)
        val skinMask = BooleanArray(size * size)
        var skinPixels = 0

        for (y in 0 until size) {
            for (x in 0 until size) {
                val rgb = scaled.getRGB(x, y)
                val r = (rgb ushr 16) and 0xFF
                val g = (rgb ushr 8) and 0xFF
                val b = rgb and 0xFF

                val yLuma = 0.299 * r + 0.587 * g + 0.114 * b
                val cb = 128.0 - 0.168736 * r - 0.331264 * g + 0.5 * b
                val cr = 128.0 + 0.5 * r - 0.418688 * g - 0.081312 * b
                val isSkin = yLuma > 55.0 &&
                    cb in 77.0..127.0 &&
                    cr in 133.0..174.0 &&
                    r > b &&
                    abs(r - g) > 8
                if (isSkin) {
                    skinMask[y * size + x] = true
                    skinPixels++
                }
            }
        }

        if (skinPixels < (size * size) * 0.025) {
            return FaceDetectionResult(0, null)
        }

        // Connected components on skin mask to find compact face-shaped regions
        val visited = BooleanArray(size * size)
        val faceBoxes = mutableListOf<IntArray>() // minX, minY, maxX, maxY, area
        val queueX = IntArray(size * size)
        val queueY = IntArray(size * size)

        for (sy in 2 until size - 2) {
            for (sx in 2 until size - 2) {
                val startIdx = sy * size + sx
                if (!skinMask[startIdx] || visited[startIdx]) continue

                var head = 0
                var tail = 0
                queueX[tail] = sx
                queueY[tail] = sy
                tail++
                visited[startIdx] = true

                var minX = sx
                var maxX = sx
                var minY = sy
                var maxY = sy
                var area = 0

                while (head < tail) {
                    val cx = queueX[head]
                    val cy = queueY[head]
                    head++
                    area++
                    if (cx < minX) minX = cx
                    if (cx > maxX) maxX = cx
                    if (cy < minY) minY = cy
                    if (cy > maxY) maxY = cy

                    for (dy in -1..1) {
                        for (dx in -1..1) {
                            val nx = cx + dx
                            val ny = cy + dy
                            if (nx in 0 until size && ny in 0 until size) {
                                val nIdx = ny * size + nx
                                if (skinMask[nIdx] && !visited[nIdx]) {
                                    visited[nIdx] = true
                                    queueX[tail] = nx
                                    queueY[tail] = ny
                                    tail++
                                }
                            }
                        }
                    }
                }

                val boxW = maxX - minX + 1
                val boxH = maxY - minY + 1
                val aspect = boxW.toFloat() / boxH.toFloat()
                val fill = area.toFloat() / (boxW * boxH).toFloat()
                if (area in 45..(size * size / 2) && aspect in 0.45f..1.55f && fill >= 0.42f) {
                    faceBoxes.add(intArrayOf(minX, minY, maxX, maxY, area))
                }
            }
        }

        if (faceBoxes.isEmpty()) return FaceDetectionResult(0, null)

        val primary = faceBoxes.maxBy { it[4] }
        val px0 = primary[0]
        val py0 = primary[1]
        val px1 = primary[2]
        val py1 = primary[3]
        // Compute a compact 8-byte quantized tone+color signature inside the primary face box
        val sig = StringBuilder()
        val bw = max(1, px1 - px0 + 1)
        val bh = max(1, py1 - py0 + 1)
        for (gridY in 0 until 2) {
            for (gridX in 0 until 2) {
                var sumL = 0
                var sumCr = 0
                var n = 0
                val xStart = px0 + (bw * gridX) / 2
                val xEnd = min(size, px0 + (bw * (gridX + 1)) / 2 + 1)
                val yStart = py0 + (bh * gridY) / 2
                val yEnd = min(size, py0 + (bh * (gridY + 1)) / 2 + 1)
                for (yy in yStart until yEnd) {
                    for (xx in xStart until xEnd) {
                        val rgb = scaled.getRGB(xx, yy)
                        val r = (rgb ushr 16) and 0xFF
                        val g = (rgb ushr 8) and 0xFF
                        val b = rgb and 0xFF
                        sumL += (0.299 * r + 0.587 * g + 0.114 * b).roundToInt()
                        sumCr += (128.0 + 0.5 * r - 0.418688 * g - 0.081312 * b).roundToInt()
                        n++
                    }
                }
                val lByte = (sumL / max(1, n)).coerceIn(0, 255)
                val crByte = (sumCr / max(1, n)).coerceIn(0, 255)
                sig.append(lByte.toString(16).padStart(2, '0'))
                sig.append(crByte.toString(16).padStart(2, '0'))
            }
        }
        return FaceDetectionResult(faceBoxes.size, sig.toString())
    }

    private fun signatureDistance(hexA: String, hexB: String): Int {
        if (hexA.length != hexB.length || hexA.length < 4) return Int.MAX_VALUE
        var dist = 0
        var i = 0
        while (i + 1 < hexA.length) {
            val a = hexA.substring(i, i + 2).toIntOrNull(16) ?: return Int.MAX_VALUE
            val b = hexB.substring(i, i + 2).toIntOrNull(16) ?: return Int.MAX_VALUE
            dist += abs(a - b)
            i += 2
        }
        return dist
    }

    private data class OcrResult(
        val text: String,
        val isDocumentLike: Boolean,
    )

    private fun extractOfflineOcr(image: BufferedImage): OcrResult {
        val maxDim = 320
        val scale = min(1.0, maxDim.toDouble() / max(image.width, image.height).toDouble())
        val w = max(32, (image.width * scale).roundToInt())
        val h = max(32, (image.height * scale).roundToInt())
        val scaled = scaleImage(image, w, h)

        val luma = IntArray(w * h)
        var darkCount = 0
        var lightCount = 0
        var colorfulCount = 0
        for (i in luma.indices) {
            val y = i / w
            val x = i % w
            val rgb = scaled.getRGB(x, y)
            val r = (rgb ushr 16) and 0xFF
            val g = (rgb ushr 8) and 0xFF
            val b = rgb and 0xFF
            val lum = (0.299 * r + 0.587 * g + 0.114 * b).roundToInt()
            luma[i] = lum
            if (lum < 95) darkCount++ else if (lum > 185) lightCount++
            if (max(r, max(g, b)) - min(r, min(g, b)) > 48) colorfulCount++
        }

        val total = (w * h).toFloat()
        val bimodalRatio = (darkCount + lightCount) / total
        val colorfulRatio = colorfulCount / total
        val isDocumentLike = (lightCount / total > 0.55f && darkCount / total > 0.02f && bimodalRatio > 0.72f && colorfulRatio < 0.25f)

        if (darkCount == 0 || lightCount == 0) {
            return OcrResult("", isDocumentLike)
        }

        // Segment horizontal text lines of dark ink on light paper (or inverted if dark mode screenshot)
        val invert = darkCount > lightCount
        val foreground = BooleanArray(w * h) { idx ->
            if (invert) luma[idx] > 180 else luma[idx] < 115
        }

        val rowCounts = IntArray(h)
        for (y in 0 until h) {
            var count = 0
            for (x in 0 until w) {
                if (foreground[y * w + x]) count++
            }
            rowCounts[y] = count
        }

        val lines = mutableListOf<String>()
        var y = 0
        while (y < h) {
            if (rowCounts[y] >= 2) {
                val yStart = y
                while (y < h && rowCounts[y] >= 1) y++
                val yEnd = y - 1
                val lineHeight = yEnd - yStart + 1
                if (lineHeight in 5..max(12, h / 3)) {
                    val decoded = recognizeTextRow(scaled, foreground, w, yStart, yEnd, invert)
                    if (decoded.isNotEmpty()) lines.add(decoded)
                }
            }
            y++
        }

        return OcrResult(
            text = lines.joinToString(" ").trim().take(240),
            isDocumentLike = isDocumentLike || lines.any { it.length >= 4 },
        )
    }

    private fun recognizeTextRow(
        canvas: BufferedImage,
        foreground: BooleanArray,
        width: Int,
        yStart: Int,
        yEnd: Int,
        invert: Boolean,
    ): String {
        val rowH = yEnd - yStart + 1
        val colCounts = IntArray(width)
        for (x in 0 until width) {
            var c = 0
            for (yy in yStart..yEnd) {
                if (foreground[yy * width + x]) c++
            }
            colCounts[x] = c
        }

        val word = StringBuilder()
        var lastColEnd = -1
        var x = 0
        while (x < width) {
            if (colCounts[x] > 0) {
                val xStart = x
                while (x < width && colCounts[x] > 0) x++
                val xEnd = x - 1
                val charW = xEnd - xStart + 1
                if (charW in 2..(rowH * 2).coerceAtLeast(10)) {
                    if (lastColEnd >= 0 && (xStart - lastColEnd) > max(2, rowH / 2)) {
                        word.append(' ')
                    }
                    // Tighten vertical bounds to actual ink
                    var tightY0 = yEnd
                    var tightY1 = yStart
                    for (yy in yStart..yEnd) {
                        for (xx in xStart..xEnd) {
                            if (foreground[yy * width + xx]) {
                                if (yy < tightY0) tightY0 = yy
                                if (yy > tightY1) tightY1 = yy
                            }
                        }
                    }
                    val tightH = tightY1 - tightY0 + 1
                    if (tightH >= 5) {
                        val glyph = extractNormalizedGlyph(canvas, xStart, tightY0, charW, tightH, invert)
                        val best = matchGlyph(glyph)
                        if (best != null) word.append(best)
                    }
                    lastColEnd = xEnd
                }
            }
            x++
        }
        val cleaned = word.toString().trim()
        // Require at least 2 adjacent non-space chars to avoid random noise
        return if (cleaned.count { !it.isWhitespace() } >= 2) cleaned else ""
    }

    private fun extractNormalizedGlyph(
        img: BufferedImage,
        x0: Int,
        y0: Int,
        w: Int,
        h: Int,
        invert: Boolean,
    ): GlyphSample {
        // Find tightest ink bounds inside the box first
        var minX = w
        var minY = h
        var maxX = -1
        var maxY = -1
        for (dy in 0 until h) {
            for (dx in 0 until w) {
                val rgb = img.getRGB(x0 + dx, y0 + dy)
                val lum = (((rgb ushr 16) and 0xFF) * 30 + ((rgb ushr 8) and 0xFF) * 59 + (rgb and 0xFF) * 11) / 100
                val isInk = if (invert) lum > 165 else lum < 130
                if (isInk) {
                    if (dx < minX) minX = dx
                    if (dx > maxX) maxX = dx
                    if (dy < minY) minY = dy
                    if (dy > maxY) maxY = dy
                }
            }
        }
        val gw = 11
        val gh = 14
        val out = BooleanArray(gw * gh)
        if (maxX < minX || maxY < minY) return GlyphSample(out, 1f)

        val tw = max(1, maxX - minX + 1)
        val th = max(1, maxY - minY + 1)
        for (gy in 0 until gh) {
            val sy = y0 + minY + (gy * th) / gh
            for (gx in 0 until gw) {
                val sx = x0 + minX + (gx * tw) / gw
                val rgb = img.getRGB(sx.coerceIn(0, img.width - 1), sy.coerceIn(0, img.height - 1))
                val lum = (((rgb ushr 16) and 0xFF) * 30 + ((rgb ushr 8) and 0xFF) * 59 + (rgb and 0xFF) * 11) / 100
                out[gy * gw + gx] = if (invert) lum > 165 else lum < 130
            }
        }
        return GlyphSample(out, tw.toFloat() / th.toFloat())
    }

    private fun matchGlyph(sample: GlyphSample): Char? {
        val sampleInk = sample.bitmap.count { it }
        if (sampleInk < 4) return null

        var bestChar: Char? = null
        var bestScore = -1.0
        for (tpl in glyphTemplates) {
            var intersection = 0
            var union = 0
            for (i in sample.bitmap.indices) {
                if (sample.bitmap[i] && tpl.sample.bitmap[i]) intersection++
                if (sample.bitmap[i] || tpl.sample.bitmap[i]) union++
            }
            val iou = if (union > 0) intersection.toDouble() / union.toDouble() else 0.0
            val aspectPenalty = abs(sample.aspect - tpl.sample.aspect) * 0.45
            val score = iou - aspectPenalty
            if (score > bestScore) {
                bestScore = score
                bestChar = tpl.ch
            }
        }
        return if (bestScore >= 0.35) bestChar else null
    }

    private data class SceneAnalysisResult(
        val tags: List<String>,
        val autoCategory: String,
    )

    private fun analyzeSceneTags(
        image: BufferedImage,
        fileName: String,
        relativePath: String,
        isBlurry: Boolean,
        blurScore: Float,
        faceCount: Int,
        ocrText: String,
        isDocumentLike: Boolean,
    ): SceneAnalysisResult {
        val small = scaleImage(image, 48, 48)
        var topBlue = 0
        var topWarm = 0
        var greenNature = 0
        var darkPixels = 0
        var warmPixels = 0
        var sumSat = 0.0
        val total = 48 * 48

        for (y in 0 until 48) {
            for (x in 0 until 48) {
                val rgb = small.getRGB(x, y)
                val r = (rgb ushr 16) and 0xFF
                val g = (rgb ushr 8) and 0xFF
                val b = rgb and 0xFF
                val luma = (0.299 * r + 0.587 * g + 0.114 * b)
                val mx = max(r, max(g, b))
                val mn = min(r, min(g, b))
                val sat = if (mx > 0) (mx - mn).toDouble() / mx.toDouble() else 0.0
                sumSat += sat

                if (luma < 45.0) darkPixels++
                if (y < 22 && b > r + 18 && b > 110) topBlue++
                if (y < 24 && r > 155 && b < 130 && r > b + 35) topWarm++
                if (g > r + 14 && g > b + 14 && g > 65) greenNature++
                if (r > b + 28 && r > 120) warmPixels++
            }
        }

        val tags = linkedSetOf<String>()
        val lowerName = (fileName + " " + relativePath).lowercase(Locale.US)

        val isScreenshot = lowerName.contains("screenshot") || lowerName.contains("screen_")
        if (isScreenshot) tags.add("screenshot")

        if (isDocumentLike || ocrText.isNotBlank() || lowerName.contains("receipt") || lowerName.contains("doc")) {
            tags.add("text")
            if (isDocumentLike) tags.add("document")
        }
        if (faceCount > 0) {
            tags.add("portrait")
            tags.add(if (faceCount > 1) "group" else "person")
        }
        if (topBlue / (total * 0.45f) > 0.35f) {
            tags.add("sky")
            tags.add("outdoor")
        }
        if (topWarm / (total * 0.5f) > 0.30f) {
            tags.add("sunset")
            tags.add("outdoor")
        }
        if (greenNature / total.toFloat() > 0.22f) {
            tags.add("nature")
            tags.add("outdoor")
        }
        if (darkPixels / total.toFloat() > 0.62f) {
            tags.add("night")
            tags.add("low-light")
        }
        if (warmPixels / total.toFloat() > 0.40f && topWarm / (total * 0.5f) <= 0.30f) {
            tags.add("warm")
        }
        if (sumSat / total < 0.08) {
            tags.add("monochrome")
        }
        if (image.width > image.height * 1.45) tags.add("panoramic")
        if (isBlurry) {
            tags.add("blurry")
        } else if (blurScore >= 140f) {
            tags.add("sharp")
        }
        if (tags.isEmpty()) tags.add("photo")

        val category = when {
            isScreenshot -> "Screenshots"
            isDocumentLike || (ocrText.length >= 6 && faceCount == 0) -> "Documents"
            faceCount > 0 -> "Portraits"
            "night" in tags -> "Night"
            "nature" in tags || "sky" in tags || "sunset" in tags -> "Nature"
            else -> "General"
        }

        return SceneAnalysisResult(tags = tags.toList(), autoCategory = category)
    }

    private fun scaleImage(source: BufferedImage, targetW: Int, targetH: Int): BufferedImage {
        val out = BufferedImage(targetW, targetH, BufferedImage.TYPE_INT_RGB)
        val g = out.createGraphics()
        try {
            g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR)
            g.drawImage(source, 0, 0, targetW, targetH, null)
        } finally {
            g.dispose()
        }
        return out
    }

    private fun resizeGrayscale(source: BufferedImage, targetW: Int, targetH: Int): IntArray {
        val scaled = scaleImage(source, targetW, targetH)
        val out = IntArray(targetW * targetH)
        for (y in 0 until targetH) {
            for (x in 0 until targetW) {
                val rgb = scaled.getRGB(x, y)
                val r = (rgb ushr 16) and 0xFF
                val g = (rgb ushr 8) and 0xFF
                val b = rgb and 0xFF
                out[y * targetW + x] = (0.299 * r + 0.587 * g + 0.114 * b).roundToInt()
            }
        }
        return out
    }
}
