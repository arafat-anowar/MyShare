package com.photosync.android.ai

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.util.Base64
import com.photosync.android.editor.DrawPoint
import com.photosync.shared.hashing.Sha256Hasher
import java.io.ByteArrayOutputStream
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * A single normalized freehand mask brush stroke (`0f..1f` along image axes).
 */
data class AiMaskStroke(
    val id: Long,
    val points: List<DrawPoint>,
    val brushRadiusFraction: Float = 0.04f,
)

/**
 * Encoded source image payload ready to submit to the PC AI Studio API.
 */
data class PreparedAiPayload(
    val width: Int,
    val height: Int,
    val imageBytes: ByteArray,
    val imageBase64: String,
    val imageSha256: String,
    val maskPngBase64: String?,
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is PreparedAiPayload) return false
        return width == other.width &&
            height == other.height &&
            imageSha256 == other.imageSha256 &&
            maskPngBase64 == other.maskPngBase64
    }

    override fun hashCode(): Int =
        listOf(width, height, imageSha256, maskPngBase64).hashCode()
}

/**
 * Encodes normalized AI mask brush strokes into a binary black/white PNG mask
 * matching the dimensions sent to the paired PC worker.
 */
object AiMaskEncoder {

    fun computeTargetDimensions(
        srcWidth: Int,
        srcHeight: Int,
        maxDimPx: Int = 2048,
    ): Pair<Int, Int> {
        val safeW = max(1, srcWidth)
        val safeH = max(1, srcHeight)
        val maxEdge = max(safeW, safeH)
        if (maxEdge <= maxDimPx) return safeW to safeH
        val scale = maxDimPx.toFloat() / maxEdge.toFloat()
        return max(1, (safeW * scale).roundToInt()) to max(1, (safeH * scale).roundToInt())
    }

    fun renderMaskBitmap(
        width: Int,
        height: Int,
        strokes: List<AiMaskStroke>,
    ): Bitmap {
        val safeW = max(1, width)
        val safeH = max(1, height)
        val bitmap = Bitmap.createBitmap(safeW, safeH, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        canvas.drawColor(0xFF000000.toInt())

        if (strokes.isEmpty()) return bitmap

        val minDim = min(safeW, safeH).toFloat()
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFFFFFFFF.toInt()
            style = Paint.Style.STROKE
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
        }
        val dotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFFFFFFFF.toInt()
            style = Paint.Style.FILL
        }

        for (stroke in strokes) {
            if (stroke.points.isEmpty()) continue
            val radiusPx = max(2f, stroke.brushRadiusFraction.coerceIn(0.005f, 0.2f) * minDim)
            paint.strokeWidth = radiusPx * 2f
            if (stroke.points.size == 1) {
                val pt = stroke.points.first()
                canvas.drawCircle(
                    pt.x.coerceIn(0f, 1f) * safeW,
                    pt.y.coerceIn(0f, 1f) * safeH,
                    radiusPx,
                    dotPaint,
                )
            } else {
                val path = Path().apply {
                    val first = stroke.points.first()
                    moveTo(first.x.coerceIn(0f, 1f) * safeW, first.y.coerceIn(0f, 1f) * safeH)
                    for (i in 1 until stroke.points.size) {
                        val pt = stroke.points[i]
                        lineTo(pt.x.coerceIn(0f, 1f) * safeW, pt.y.coerceIn(0f, 1f) * safeH)
                    }
                }
                canvas.drawPath(path, paint)
            }
        }
        return bitmap
    }

    fun encodeMaskPngBytes(
        width: Int,
        height: Int,
        strokes: List<AiMaskStroke>,
    ): ByteArray {
        val maskBitmap = renderMaskBitmap(width, height, strokes)
        return try {
            ByteArrayOutputStream().use { baos ->
                maskBitmap.compress(Bitmap.CompressFormat.PNG, 100, baos)
                baos.toByteArray()
            }
        } finally {
            if (!maskBitmap.isRecycled) {
                maskBitmap.recycle()
            }
        }
    }

    fun preparePayload(
        sourceBitmap: Bitmap,
        strokes: List<AiMaskStroke>,
        maxDimPx: Int = 2048,
    ): PreparedAiPayload {
        val (targetW, targetH) = computeTargetDimensions(
            srcWidth = sourceBitmap.width,
            srcHeight = sourceBitmap.height,
            maxDimPx = maxDimPx,
        )
        val scaled = if (targetW == sourceBitmap.width && targetH == sourceBitmap.height) {
            sourceBitmap
        } else {
            Bitmap.createScaledBitmap(sourceBitmap, targetW, targetH, true)
        }
        val imageBytes = try {
            ByteArrayOutputStream().use { baos ->
                scaled.compress(Bitmap.CompressFormat.JPEG, 92, baos)
                baos.toByteArray()
            }
        } finally {
            if (scaled !== sourceBitmap && !scaled.isRecycled) {
                scaled.recycle()
            }
        }
        val maskBase64 = if (strokes.isNotEmpty()) {
            val maskBytes = encodeMaskPngBytes(targetW, targetH, strokes)
            Base64.encodeToString(maskBytes, Base64.NO_WRAP)
        } else {
            null
        }
        return PreparedAiPayload(
            width = targetW,
            height = targetH,
            imageBytes = imageBytes,
            imageBase64 = Base64.encodeToString(imageBytes, Base64.NO_WRAP),
            imageSha256 = Sha256Hasher.hashBytes(imageBytes),
            maskPngBase64 = maskBase64,
        )
    }
}
