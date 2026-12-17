package com.photosync.android.ui.components

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import coil3.request.ImageRequest
import coil3.size.Precision

/**
 * Builds bounded-pixel Coil [ImageRequest] instances so fast-scrolling grids decode
 * lightweight thumbnails instead of full camera bitmaps.
 */
object ThumbnailRequests {
    const val GRID_THUMB_PX = 280
    const val ALBUM_COVER_PX = 360
    const val FILMSTRIP_THUMB_PX = 128
    const val VIEWER_PREVIEW_PX = 2048

    fun gridThumbnail(
        context: Context,
        contentUri: String,
        targetSizePx: Int = GRID_THUMB_PX,
    ): ImageRequest = ImageRequest.Builder(context)
        .data(contentUri)
        .size(targetSizePx)
        .precision(Precision.INEXACT)
        .build()
}

@Composable
fun rememberThumbnailRequest(
    context: Context,
    contentUri: String,
    targetSizePx: Int = ThumbnailRequests.GRID_THUMB_PX,
): ImageRequest = remember(context, contentUri, targetSizePx) {
    ThumbnailRequests.gridThumbnail(
        context = context,
        contentUri = contentUri,
        targetSizePx = targetSizePx,
    )
}
