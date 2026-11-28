package com.eventpulse.app.capture

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.Base64
import com.google.mlkit.vision.barcode.BarcodeScannerOptions
import com.google.mlkit.vision.barcode.BarcodeScanning
import com.google.mlkit.vision.barcode.common.Barcode
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import kotlin.coroutines.resume

data class ScanResult(
    val extractedText: String = "",
    val detectedUrls: List<String> = emptyList(),
    val imageBase64: String? = null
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
            val base64 = encodeUriToBase64Jpeg(context, imageUri)
            processInputImage(inputImage, base64)
        } catch (e: Exception) {
            ScanResult(extractedText = "", detectedUrls = emptyList(), imageBase64 = null)
        }
    }

    suspend fun processBitmap(bitmap: Bitmap): ScanResult {
        return try {
            val inputImage = InputImage.fromBitmap(bitmap, 0)
            val base64 = encodeBitmapToBase64Jpeg(bitmap)
            processInputImage(inputImage, base64)
        } catch (e: Exception) {
            ScanResult(extractedText = "", detectedUrls = emptyList(), imageBase64 = null)
        }
    }

    private suspend fun processInputImage(inputImage: InputImage, imageBase64: String?): ScanResult {
        val ocrText = extractTextSafe(inputImage)
        val qrUrls = extractQrUrlsSafe(inputImage)
        return ScanResult(extractedText = ocrText, detectedUrls = qrUrls, imageBase64 = imageBase64)
    }

    private suspend fun encodeUriToBase64Jpeg(context: Context, uri: Uri): String? = withContext(Dispatchers.IO) {
        try {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
            val maxDim = 1280
            var sampleSize = 1
            while (bounds.outWidth / sampleSize > maxDim || bounds.outHeight / sampleSize > maxDim) {
                sampleSize *= 2
            }
            val opts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
            val bitmap = context.contentResolver.openInputStream(uri)?.use {
                BitmapFactory.decodeStream(it, null, opts)
            } ?: return@withContext null
            val encoded = encodeBitmapToBase64Jpeg(bitmap)
            bitmap.recycle()
            encoded
        } catch (_: Exception) {
            null
        }
    }

    private suspend fun encodeBitmapToBase64Jpeg(bitmap: Bitmap): String? = withContext(Dispatchers.IO) {
        try {
            val maxDim = 1280
            val scale = minOf(maxDim.toFloat() / bitmap.width, maxDim.toFloat() / bitmap.height, 1f)
            val scaled = if (scale < 1f) {
                Bitmap.createScaledBitmap(
                    bitmap,
                    (bitmap.width * scale).toInt().coerceAtLeast(1),
                    (bitmap.height * scale).toInt().coerceAtLeast(1),
                    true
                )
            } else {
                bitmap
            }
            val out = ByteArrayOutputStream()
            scaled.compress(Bitmap.CompressFormat.JPEG, 80, out)
            if (scaled !== bitmap) scaled.recycle()
            Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP)
        } catch (_: Exception) {
            null
        }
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
