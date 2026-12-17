package com.photosync.android.editor

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Rect
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.exifinterface.media.ExifInterface
import com.photosync.android.data.SyncMediaEntity
import com.photosync.android.media.MediaStoreScanner
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.IOException
import java.io.InputStream
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Non-destructive preview decoder and MediaStore copy exporter for the V3 photo editor.
 * Originals are never modified or overwritten; edits are always saved as a new JPEG copy.
 */
class EditorImageExporter(
    private val context: Context,
    private val mediaStoreScanner: MediaStoreScanner,
) {
    suspend fun loadPreviewBitmap(
        contentUri: String,
        maxDimPx: Int = 1440,
    ): Result<Bitmap> = withContext(Dispatchers.IO) {
        runCatching {
            decodeOrientedBitmap(contentUri = contentUri, maxDimPx = maxDimPx)
        }
    }

    suspend fun saveEditedCopy(
        item: SyncMediaEntity,
        editState: PhotoEditState,
        nowMillis: Long = System.currentTimeMillis(),
    ): Result<Uri> = withContext(Dispatchers.IO) {
        runCatching {
            val baseBitmap = decodeOrientedBitmap(
                contentUri = item.contentUri,
                maxDimPx = MAX_EXPORT_DIMENSION_PX,
            )
            var transformedBitmap: Bitmap? = null
            var exportedBitmap: Bitmap? = null
            try {
                transformedBitmap = applyOrientationTransform(
                    source = baseBitmap,
                    rotationDegrees = editState.rotationDegrees,
                    flipHorizontal = editState.flipHorizontal,
                    flipVertical = editState.flipVertical,
                )
                if (transformedBitmap !== baseBitmap) {
                    baseBitmap.recycle()
                }
                exportedBitmap = renderEditedBitmap(
                    source = transformedBitmap,
                    editState = editState,
                )
                if (exportedBitmap !== transformedBitmap) {
                    transformedBitmap.recycle()
                    transformedBitmap = null
                }

                val displayName = buildEditedDisplayName(item.displayName, nowMillis)
                writeJpegCopyToMediaStore(
                    bitmap = exportedBitmap,
                    displayName = displayName,
                    nowMillis = nowMillis,
                )
            } finally {
                if (!baseBitmap.isRecycled && baseBitmap !== exportedBitmap && baseBitmap !== transformedBitmap) {
                    baseBitmap.recycle()
                }
                if (transformedBitmap != null && !transformedBitmap.isRecycled && transformedBitmap !== exportedBitmap) {
                    transformedBitmap.recycle()
                }
                if (exportedBitmap != null && !exportedBitmap.isRecycled) {
                    exportedBitmap.recycle()
                }
            }
        }
    }

    private fun openStream(contentUri: String): InputStream {
        mediaStoreScanner.openOriginalInputStream(contentUri)?.let { return it }
        return context.contentResolver.openInputStream(Uri.parse(contentUri))
            ?: throw IOException("Unable to open input stream for $contentUri")
    }

    private fun decodeOrientedBitmap(
        contentUri: String,
        maxDimPx: Int,
    ): Bitmap {
        val orientation = runCatching {
            openStream(contentUri).use { stream ->
                ExifInterface(stream).getAttributeInt(
                    ExifInterface.TAG_ORIENTATION,
                    ExifInterface.ORIENTATION_NORMAL,
                )
            }
        }.getOrDefault(ExifInterface.ORIENTATION_NORMAL)

        val boundsOptions = BitmapFactory.Options().apply {
            inJustDecodeBounds = true
        }
        openStream(contentUri).use { stream ->
            BitmapFactory.decodeStream(stream, null, boundsOptions)
        }
        if (boundsOptions.outWidth <= 0 || boundsOptions.outHeight <= 0) {
            throw IOException("Failed to decode image dimensions for $contentUri")
        }

        val decodeOptions = BitmapFactory.Options().apply {
            inSampleSize = computeInSampleSize(
                srcWidth = boundsOptions.outWidth,
                srcHeight = boundsOptions.outHeight,
                maxDim = maxDimPx,
            )
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }

        val decoded = openStream(contentUri).use { stream ->
            BitmapFactory.decodeStream(stream, null, decodeOptions)
        } ?: throw IOException("Failed to decode bitmap for $contentUri")

        val oriented = applyExifOrientation(decoded, orientation)
        if (oriented !== decoded) {
            decoded.recycle()
        }
        return oriented
    }

    private fun applyExifOrientation(
        bitmap: Bitmap,
        orientation: Int,
    ): Bitmap {
        val matrix = Matrix()
        when (orientation) {
            ExifInterface.ORIENTATION_ROTATE_90 -> matrix.postRotate(90f)
            ExifInterface.ORIENTATION_ROTATE_180 -> matrix.postRotate(180f)
            ExifInterface.ORIENTATION_ROTATE_270 -> matrix.postRotate(270f)
            ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> matrix.postScale(-1f, 1f)
            ExifInterface.ORIENTATION_FLIP_VERTICAL -> matrix.postScale(1f, -1f)
            ExifInterface.ORIENTATION_TRANSPOSE -> {
                matrix.postRotate(90f)
                matrix.postScale(-1f, 1f)
            }
            ExifInterface.ORIENTATION_TRANSVERSE -> {
                matrix.postRotate(270f)
                matrix.postScale(-1f, 1f)
            }
            else -> return bitmap
        }
        return Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
    }

    private fun applyOrientationTransform(
        source: Bitmap,
        rotationDegrees: Int,
        flipHorizontal: Boolean,
        flipVertical: Boolean,
    ): Bitmap {
        val normalizedRotation = ((rotationDegrees % 360) + 360) % 360
        if (normalizedRotation == 0 && !flipHorizontal && !flipVertical) {
            return source
        }
        val matrix = Matrix()
        if (normalizedRotation != 0) {
            matrix.postRotate(normalizedRotation.toFloat())
        }
        if (flipHorizontal || flipVertical) {
            matrix.postScale(
                if (flipHorizontal) -1f else 1f,
                if (flipVertical) -1f else 1f,
            )
        }
        return Bitmap.createBitmap(source, 0, 0, source.width, source.height, matrix, true)
    }

    private fun renderEditedBitmap(
        source: Bitmap,
        editState: PhotoEditState,
    ): Bitmap {
        val clampedCrop = EditorTransformMath.clampCropRect(editState.cropRect)
        val srcLeft = (clampedCrop.left * source.width).roundToInt().coerceIn(0, source.width - 1)
        val srcTop = (clampedCrop.top * source.height).roundToInt().coerceIn(0, source.height - 1)
        val srcRight = (clampedCrop.right * source.width).roundToInt().coerceIn(srcLeft + 1, source.width)
        val srcBottom = (clampedCrop.bottom * source.height).roundToInt().coerceIn(srcTop + 1, source.height)

        val outWidth = max(1, srcRight - srcLeft)
        val outHeight = max(1, srcBottom - srcTop)

        val output = Bitmap.createBitmap(outWidth, outHeight, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(output)

        val matrixArray = EditorColorMatrix.buildCombinedMatrix(
            adjustments = editState.adjustments,
            filter = editState.filter,
        )
        val bitmapPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply {
            colorFilter = ColorMatrixColorFilter(ColorMatrix(matrixArray))
        }
        canvas.drawBitmap(
            source,
            Rect(srcLeft, srcTop, srcRight, srcBottom),
            Rect(0, 0, outWidth, outHeight),
            bitmapPaint,
        )

        val minDim = min(outWidth, outHeight).toFloat()

        if (editState.strokes.isNotEmpty()) {
            val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeCap = Paint.Cap.ROUND
                strokeJoin = Paint.Join.ROUND
            }
            for (stroke in editState.strokes) {
                if (stroke.points.isEmpty()) continue
                strokePaint.color = stroke.colorArgb.toInt()
                strokePaint.strokeWidth = max(2f, stroke.widthFraction * minDim)
                if (stroke.points.size == 1) {
                    val pt = stroke.points.first()
                    val dotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                        color = stroke.colorArgb.toInt()
                        style = Paint.Style.FILL
                    }
                    canvas.drawCircle(
                        pt.x * outWidth,
                        pt.y * outHeight,
                        strokePaint.strokeWidth / 2f,
                        dotPaint,
                    )
                } else {
                    val path = Path().apply {
                        val first = stroke.points.first()
                        moveTo(first.x * outWidth, first.y * outHeight)
                        for (i in 1 until stroke.points.size) {
                            val pt = stroke.points[i]
                            lineTo(pt.x * outWidth, pt.y * outHeight)
                        }
                    }
                    canvas.drawPath(path, strokePaint)
                }
            }
        }

        if (editState.texts.isNotEmpty()) {
            val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                textAlign = Paint.Align.CENTER
                isFakeBoldText = true
            }
            for (overlay in editState.texts) {
                if (overlay.text.isBlank()) continue
                textPaint.color = overlay.colorArgb.toInt()
                textPaint.textSize = max(20f, minDim * 0.06f * overlay.scale)
                textPaint.setShadowLayer(
                    textPaint.textSize * 0.14f,
                    0f,
                    textPaint.textSize * 0.06f,
                    0x99000000.toInt(),
                )
                val cx = overlay.x * outWidth
                val cy = overlay.y * outHeight - (textPaint.descent() + textPaint.ascent()) / 2f
                canvas.drawText(overlay.text, cx, cy, textPaint)
            }
        }

        if (editState.stickers.isNotEmpty()) {
            val stickerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                textAlign = Paint.Align.CENTER
            }
            for (sticker in editState.stickers) {
                stickerPaint.textSize = max(32f, minDim * 0.13f * sticker.scale)
                val cx = sticker.x * outWidth
                val cy = sticker.y * outHeight - (stickerPaint.descent() + stickerPaint.ascent()) / 2f
                canvas.drawText(sticker.emoji, cx, cy, stickerPaint)
            }
        }

        return output
    }

    private fun writeJpegCopyToMediaStore(
        bitmap: Bitmap,
        displayName: String,
        nowMillis: Long,
    ): Uri {
        val resolver = context.contentResolver
        val values = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, displayName)
            put(MediaStore.MediaColumns.MIME_TYPE, "image/jpeg")
            put(MediaStore.MediaColumns.DATE_TAKEN, nowMillis)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                put(MediaStore.MediaColumns.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/PhotoSync Edits")
                put(MediaStore.MediaColumns.IS_PENDING, 1)
            }
        }

        val insertedUri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
            ?: throw IOException("Failed to create MediaStore entry for $displayName")

        return try {
            resolver.openOutputStream(insertedUri)?.use { output ->
                val compressed = bitmap.compress(Bitmap.CompressFormat.JPEG, 95, output)
                if (!compressed) {
                    throw IOException("JPEG compression failed for $displayName")
                }
                output.flush()
            } ?: throw IOException("Failed to open output stream for $insertedUri")

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val ready = ContentValues().apply {
                    put(MediaStore.MediaColumns.IS_PENDING, 0)
                }
                resolver.update(insertedUri, ready, null, null)
            }
            insertedUri
        } catch (t: Throwable) {
            runCatching { resolver.delete(insertedUri, null, null) }
            throw t
        }
    }

    suspend fun saveJpegBytesAsCopy(
        originalDisplayName: String,
        imageBytes: ByteArray,
        prefixTag: String = "ai",
        nowMillis: Long = System.currentTimeMillis(),
    ): Result<Uri> = withContext(Dispatchers.IO) {
        runCatching {
            val baseName = buildEditedDisplayName(originalDisplayName, nowMillis)
                .replace("_edit_", "_${prefixTag}_")
            val resolver = context.contentResolver
            val values = ContentValues().apply {
                put(MediaStore.MediaColumns.DISPLAY_NAME, baseName)
                put(MediaStore.MediaColumns.MIME_TYPE, "image/jpeg")
                put(MediaStore.MediaColumns.DATE_TAKEN, nowMillis)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    put(MediaStore.MediaColumns.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/PhotoSync Edits")
                    put(MediaStore.MediaColumns.IS_PENDING, 1)
                }
            }
            val insertedUri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
                ?: throw IOException("Failed to create MediaStore entry for $baseName")
            try {
                resolver.openOutputStream(insertedUri)?.use { output ->
                    output.write(imageBytes)
                    output.flush()
                } ?: throw IOException("Failed to open output stream for $insertedUri")

                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    resolver.update(
                        insertedUri,
                        ContentValues().apply { put(MediaStore.MediaColumns.IS_PENDING, 0) },
                        null,
                        null,
                    )
                }
                insertedUri
            } catch (t: Throwable) {
                runCatching { resolver.delete(insertedUri, null, null) }
                throw t
            }
        }
    }

    companion object {
        const val MAX_EXPORT_DIMENSION_PX = 4096

        /**
         * Builds a non-destructive copy filename ending with `.jpg` that never collides with the original.
         */
        fun buildEditedDisplayName(
            originalName: String,
            suffixMillis: Long,
        ): String {
            val sanitized = originalName.trim().ifEmpty { "photo" }
            val dotIndex = sanitized.lastIndexOf('.')
            val baseName = if (dotIndex > 0) sanitized.substring(0, dotIndex) else sanitized
            val cleanedBase = baseName
                .replace(Regex("""_edit_\d+$"""), "")
                .ifEmpty { "photo" }
            return "${cleanedBase}_edit_${suffixMillis}.jpg"
        }

        /**
         * Computes a power-of-two `BitmapFactory.Options.inSampleSize` so the longest decoded edge
         * stays close to or below [maxDim].
         */
        fun computeInSampleSize(
            srcWidth: Int,
            srcHeight: Int,
            maxDim: Int,
        ): Int {
            if (srcWidth <= 0 || srcHeight <= 0 || maxDim <= 0) return 1
            var inSampleSize = 1
            val largestDim = max(srcWidth, srcHeight)
            while ((largestDim / inSampleSize) > maxDim * 2) {
                inSampleSize *= 2
            }
            if ((largestDim / inSampleSize) > maxDim && (largestDim / (inSampleSize * 2)) >= maxDim) {
                inSampleSize *= 2
            }
            return max(1, inSampleSize)
        }
    }
}
