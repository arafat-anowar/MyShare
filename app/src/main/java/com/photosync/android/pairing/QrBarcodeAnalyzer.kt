package com.photosync.android.pairing

import androidx.annotation.OptIn
import androidx.camera.core.ExperimentalGetImage
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import com.google.mlkit.vision.barcode.BarcodeScannerOptions
import com.google.mlkit.vision.barcode.BarcodeScanning
import com.google.mlkit.vision.barcode.common.Barcode
import com.google.mlkit.vision.common.InputImage

/**
 * CameraX analyzer that detects QR codes via ML Kit and forwards raw string payloads.
 */
class QrBarcodeAnalyzer(
    private val onQrDetected: (String) -> Unit,
) : ImageAnalysis.Analyzer {

    private val scanner = BarcodeScanning.getClient(
        BarcodeScannerOptions.Builder()
            .setBarcodeFormats(Barcode.FORMAT_QR_CODE)
            .build(),
    )

    @Volatile
    private var isProcessing = false

    @Volatile
    private var isClosed = false

    @OptIn(ExperimentalGetImage::class)
    override fun analyze(imageProxy: ImageProxy) {
        val mediaImage = imageProxy.image
        if (isClosed || mediaImage == null || isProcessing) {
            imageProxy.close()
            return
        }

        isProcessing = true
        try {
            val inputImage = InputImage.fromMediaImage(
                mediaImage,
                imageProxy.imageInfo.rotationDegrees,
            )

            scanner.process(inputImage)
                .addOnSuccessListener { barcodes ->
                    if (!isClosed) {
                        val rawValue = barcodes.firstNotNullOfOrNull { it.rawValue }
                        if (!rawValue.isNullOrBlank()) {
                            onQrDetected(rawValue)
                        }
                    }
                }
                .addOnCompleteListener {
                    isProcessing = false
                    imageProxy.close()
                }
        } catch (_: Throwable) {
            isProcessing = false
            runCatching { imageProxy.close() }
        }
    }

    fun close() {
        isClosed = true
        runCatching { scanner.close() }
    }
}
