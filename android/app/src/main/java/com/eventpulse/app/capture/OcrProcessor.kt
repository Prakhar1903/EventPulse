package com.eventpulse.app.capture

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import com.google.mlkit.vision.barcode.BarcodeScannerOptions
import com.google.mlkit.vision.barcode.BarcodeScanning
import com.google.mlkit.vision.barcode.common.Barcode
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume

data class ScanResult(
    val extractedText: String = "",
    val detectedUrls: List<String> = emptyList()
)

class OcrProcessor {

    private val textRecognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
    private val barcodeScanner = BarcodeScanning.getClient(
        BarcodeScannerOptions.Builder()
            .setBarcodeFormats(Barcode.FORMAT_QR_CODE)
            .build()
    )

    suspend fun processImage(context: Context, imageUri: Uri): ScanResult {
        return try {
            val inputImage = InputImage.fromFilePath(context, imageUri)
            processInputImage(inputImage)
        } catch (e: Exception) {
            ScanResult(extractedText = "", detectedUrls = emptyList())
        }
    }

    suspend fun processBitmap(bitmap: Bitmap): ScanResult {
        return try {
            val inputImage = InputImage.fromBitmap(bitmap, 0)
            processInputImage(inputImage)
        } catch (e: Exception) {
            ScanResult(extractedText = "", detectedUrls = emptyList())
        }
    }

    private suspend fun processInputImage(inputImage: InputImage): ScanResult {
        val ocrText = extractTextSafe(inputImage)
        val qrUrls = extractQrUrlsSafe(inputImage)
        return ScanResult(extractedText = ocrText, detectedUrls = qrUrls)
    }

    private suspend fun extractTextSafe(inputImage: InputImage): String = suspendCancellableCoroutine { cont ->
        try {
            textRecognizer.process(inputImage)
                .addOnSuccessListener { visionText ->
                    cont.resume(visionText.text)
                }
                .addOnFailureListener {
                    cont.resume("") // Independent fallback: text failure never crashes barcode scan
                }
        } catch (e: Exception) {
            cont.resume("")
        }
    }

    private suspend fun extractQrUrlsSafe(inputImage: InputImage): List<String> = suspendCancellableCoroutine { cont ->
        try {
            barcodeScanner.process(inputImage)
                .addOnSuccessListener { barcodes ->
                    val urls = mutableListOf<String>()
                    for (barcode in barcodes) {
                        val rawUrl = when {
                            barcode.valueType == Barcode.TYPE_URL -> barcode.url?.url
                            !barcode.rawValue.isNullOrBlank() -> barcode.rawValue
                            else -> null
                        }
                        if (rawUrl != null) {
                            val trimmed = rawUrl.trim()
                            if (trimmed.startsWith("http://", ignoreCase = true) ||
                                trimmed.startsWith("https://", ignoreCase = true)
                            ) {
                                urls.add(trimmed)
                            }
                        }
                    }
                    cont.resume(urls.distinct())
                }
                .addOnFailureListener {
                    cont.resume(emptyList()) // Independent fallback: barcode failure never blocks OCR
                }
        } catch (e: Exception) {
            cont.resume(emptyList())
        }
    }
}
