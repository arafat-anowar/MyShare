package com.photosync.android.editor

/**
 * Pure 4x5 RGBA ColorMatrix math shared between live Compose previews and bitmap exports
 * so adjustments and filter presets look identical on screen and in saved copies.
 */
object EditorColorMatrix {

    fun identity(): FloatArray = floatArrayOf(
        1f, 0f, 0f, 0f, 0f,
        0f, 1f, 0f, 0f, 0f,
        0f, 0f, 1f, 0f, 0f,
        0f, 0f, 0f, 1f, 0f,
    )

    fun buildCombinedMatrix(state: PhotoEditState): FloatArray =
        buildCombinedMatrix(state.adjustments, state.filter)

    fun buildCombinedMatrix(
        adjustments: EditorAdjustments,
        filter: EditorFilter,
    ): FloatArray {
        val filterMat = filterMatrix(filter)
        if (adjustments.isNeutral) return filterMat
        val adjMat = adjustmentMatrix(adjustments)
        return multiply(filterMat, adjMat)
    }

    fun adjustmentMatrix(adjustments: EditorAdjustments): FloatArray {
        val b = adjustments.brightness.coerceIn(-1f, 1f) * 85f
        val c = 1f + adjustments.contrast.coerceIn(-1f, 1f) * 0.75f
        val translateC = 128f * (1f - c)

        val sat = 1f + adjustments.saturation.coerceIn(-1f, 1f)
        val invSat = 1f - sat
        val rWeight = 0.213f * invSat
        val gWeight = 0.715f * invSat
        val bWeight = 0.072f * invSat

        val warmth = adjustments.warmth.coerceIn(-1f, 1f)
        val rWarm = 1f + warmth * 0.18f
        val bWarm = 1f - warmth * 0.18f

        val contrastBrightness = floatArrayOf(
            c, 0f, 0f, 0f, translateC + b,
            0f, c, 0f, 0f, translateC + b,
            0f, 0f, c, 0f, translateC + b,
            0f, 0f, 0f, 1f, 0f,
        )
        val saturationWarmth = floatArrayOf(
            (rWeight + sat) * rWarm, gWeight * rWarm, bWeight * rWarm, 0f, 0f,
            rWeight, gWeight + sat, bWeight, 0f, 0f,
            rWeight * bWarm, gWeight * bWarm, (bWeight + sat) * bWarm, 0f, 0f,
            0f, 0f, 0f, 1f, 0f,
        )
        return multiply(saturationWarmth, contrastBrightness)
    }

    fun filterMatrix(filter: EditorFilter): FloatArray = when (filter) {
        EditorFilter.Original -> identity()
        EditorFilter.Vivid -> adjustmentMatrix(
            EditorAdjustments(contrast = 0.18f, saturation = 0.36f, brightness = 0.05f),
        )
        EditorFilter.Mono -> floatArrayOf(
            0.299f, 0.587f, 0.114f, 0f, 0f,
            0.299f, 0.587f, 0.114f, 0f, 0f,
            0.299f, 0.587f, 0.114f, 0f, 0f,
            0f, 0f, 0f, 1f, 0f,
        )
        EditorFilter.WarmVintage -> floatArrayOf(
            1.12f, 0.06f, -0.04f, 0f, 10f,
            0.03f, 1.02f, 0f, 0f, 4f,
            -0.05f, 0.02f, 0.86f, 0f, -6f,
            0f, 0f, 0f, 1f, 0f,
        )
        EditorFilter.CoolClean -> floatArrayOf(
            0.94f, 0f, 0.04f, 0f, -4f,
            0f, 1.02f, 0.04f, 0f, 2f,
            0.03f, 0.04f, 1.12f, 0f, 8f,
            0f, 0f, 0f, 1f, 0f,
        )
        EditorFilter.HighContrast -> floatArrayOf(
            0.42f, 0.82f, 0.16f, 0f, -48f,
            0.42f, 0.82f, 0.16f, 0f, -48f,
            0.42f, 0.82f, 0.16f, 0f, -48f,
            0f, 0f, 0f, 1f, 0f,
        )
        EditorFilter.Fade -> floatArrayOf(
            0.86f, 0.06f, 0.06f, 0f, 18f,
            0.04f, 0.88f, 0.04f, 0f, 18f,
            0.05f, 0.05f, 0.90f, 0f, 22f,
            0f, 0f, 0f, 1f, 0f,
        )
    }

    /**
     * Matrix product `post * pre` for two 4x5 color matrices stored in row-major order.
     */
    fun multiply(post: FloatArray, pre: FloatArray): FloatArray {
        val out = FloatArray(20)
        for (row in 0 until 4) {
            val r = row * 5
            for (col in 0 until 4) {
                out[r + col] =
                    post[r] * pre[col] +
                    post[r + 1] * pre[col + 5] +
                    post[r + 2] * pre[col + 10] +
                    post[r + 3] * pre[col + 15]
            }
            out[r + 4] =
                post[r] * pre[4] +
                post[r + 1] * pre[9] +
                post[r + 2] * pre[14] +
                post[r + 3] * pre[19] +
                post[r + 4]
        }
        return out
    }
}
