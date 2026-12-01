package com.eventpulse.app.ui.capture

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.eventpulse.app.capture.DeadlineParser
import com.eventpulse.app.capture.OcrProcessor
import com.eventpulse.app.data.local.EventEntity
import com.eventpulse.app.data.remote.ExtractedEventDto
import com.eventpulse.app.data.repository.EventRepository
import com.eventpulse.app.util.DateTimeUtils
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.io.IOException
import java.time.Instant
import java.util.UUID
import javax.inject.Inject

sealed class CaptureUiState {
    object Idle : CaptureUiState()
    object ProcessingOcr : CaptureUiState()
    object ExtractingAi : CaptureUiState()
    data class Review(
        val extracted: ExtractedEventDto,
        val rawSnippet: String,
        val clashes: List<EventEntity>,
        val detectedQrUrl: String? = null
    ) : CaptureUiState()
    data class Saved(val eventTitle: String) : CaptureUiState()
    data class SavedQueuedOffline(val draftTitle: String) : CaptureUiState()
    data class Error(val message: String) : CaptureUiState()
}

@HiltViewModel
class CaptureViewModel @Inject constructor(
    private val repository: EventRepository
) : ViewModel() {

    private val _uiState = MutableStateFlow<CaptureUiState>(CaptureUiState.Idle)
    val uiState: StateFlow<CaptureUiState> = _uiState.asStateFlow()

    private val ocrProcessor = OcrProcessor()

    override fun onCleared() {
        ocrProcessor.close()
        super.onCleared()
    }

    fun processSharedText(text: String) {
        extractAi(text = text, sourceType = "paste")
    }

    fun processImageUri(context: Context, uri: Uri) {
        viewModelScope.launch {
            _uiState.value = CaptureUiState.ProcessingOcr
            try {
                val scanResult = ocrProcessor.processImage(context, uri)
                handleScanResult(scanResult)
            } catch (e: Exception) {
                _uiState.value = CaptureUiState.Error("Visual scan failed: ${e.localizedMessage}")
            }
        }
    }

    fun processBitmap(bitmap: Bitmap) {
        viewModelScope.launch {
            _uiState.value = CaptureUiState.ProcessingOcr
            try {
                val scanResult = ocrProcessor.processBitmap(bitmap)
                handleScanResult(scanResult)
            } catch (e: Exception) {
                _uiState.value = CaptureUiState.Error("Camera scan failed: ${e.localizedMessage}")
            }
        }
    }

    private fun handleScanResult(scanResult: com.eventpulse.app.capture.ScanResult) {
        val detectedQrUrl = scanResult.detectedUrls.firstOrNull()
        val text = scanResult.extractedText
        val imageBase64 = scanResult.imageBase64
        if (text.isNotBlank() || !imageBase64.isNullOrBlank()) {
            val effectiveText = if (text.isNotBlank()) text else detectedQrUrl?.let { "Notice QR Code: $it" } ?: ""
            extractAi(text = effectiveText, sourceType = "poster", qrUrl = detectedQrUrl, imageBase64 = imageBase64)
        } else if (!detectedQrUrl.isNullOrBlank()) {
            extractAi(text = "Notice QR Code: $detectedQrUrl", sourceType = "poster", qrUrl = detectedQrUrl)
        } else {
            _uiState.value = CaptureUiState.Error("No readable text or QR code found in notice")
        }
    }

    fun extractAi(
        text: String,
        sourceType: String = "paste",
        qrUrl: String? = null,
        imageBase64: String? = null
    ) {
        viewModelScope.launch {
            _uiState.value = CaptureUiState.ExtractingAi
            val result = repository.extractFromText(
                rawText = text,
                sourceType = sourceType,
                imageBase64 = imageBase64,
                imageMimeType = if (imageBase64 != null) "image/jpeg" else null
            )
            if (result.isSuccess) {
                var extracted = result.getOrThrow()
                if (extracted.applyUrl.isNullOrBlank() && !qrUrl.isNullOrBlank()) {
                    extracted = extracted.copy(applyUrl = qrUrl)
                }
                val deadlineMillis = try {
                    Instant.parse(extracted.registrationDeadlineIso).toEpochMilli()
                } catch (e: Exception) {
                    System.currentTimeMillis() + 24 * 3600 * 1000L
                }
                val clashes = repository.checkClashes(deadlineMillis)
                _uiState.value = CaptureUiState.Review(
                    extracted = extracted,
                    rawSnippet = text.ifBlank { "Poster image" },
                    clashes = clashes,
                    detectedQrUrl = qrUrl
                )
            } else {
                val err = result.exceptionOrNull()
                if (!repository.isNetworkConnected() || err is IOException) {
                    val draft = repository.queueOfflineScanDraft(
                        rawText = text,
                        sourceType = sourceType,
                        qrUrl = qrUrl,
                        imageBase64 = imageBase64
                    )
                    _uiState.value = CaptureUiState.SavedQueuedOffline(draft.title)
                    return@launch
                }
                // Non-network failure fallback via local DeadlineParser
                val parsed = DeadlineParser.parse(text.take(60), text)
                if (parsed != null) {
                    val fallbackDto = ExtractedEventDto(
                        isEventOrDeadline = true,
                        title = parsed.title,
                        organizer = parsed.organizer,
                        category = parsed.category.lowercase(),
                        eventStartIso = null,
                        eventEndIso = null,
                        registrationDeadlineIso = Instant.ofEpochMilli(parsed.deadlineMillis).toString(),
                        venue = null,
                        applyUrl = parsed.applyUrl ?: qrUrl,
                        eligibility = null,
                        packageInfo = parsed.packageInfo.ifEmpty { null },
                        tags = listOf(parsed.category),
                        confidence = 0.7f,
                        extractedVia = "offline_regex"
                    )
                    val clashes = repository.checkClashes(parsed.deadlineMillis)
                    _uiState.value = CaptureUiState.Review(
                        extracted = fallbackDto,
                        rawSnippet = text,
                        clashes = clashes,
                        detectedQrUrl = qrUrl
                    )
                } else if (!qrUrl.isNullOrBlank()) {
                    val qrDto = ExtractedEventDto(
                        isEventOrDeadline = true,
                        title = "Event from QR Code",
                        organizer = "Campus Notice",
                        category = "other",
                        registrationDeadlineIso = Instant.ofEpochMilli(System.currentTimeMillis() + 48 * 3600 * 1000L).toString(),
                        applyUrl = qrUrl,
                        confidence = 0.6f,
                        extractedVia = "qr_scanner"
                    )
                    _uiState.value = CaptureUiState.Review(
                        extracted = qrDto,
                        rawSnippet = text,
                        clashes = emptyList(),
                        detectedQrUrl = qrUrl
                    )
                } else {
                    _uiState.value = CaptureUiState.Error("Could not extract event: ${result.exceptionOrNull()?.localizedMessage}")
                }
            }
        }
    }

    fun saveEvent(extracted: ExtractedEventDto, rawSnippet: String) {
        viewModelScope.launch {
            val deadlineMillis = try {
                Instant.parse(extracted.registrationDeadlineIso).toEpochMilli()
            } catch (e: Exception) {
                System.currentTimeMillis() + 24 * 3600 * 1000L
            }

            val event = EventEntity(
                id = UUID.randomUUID().toString(),
                title = extracted.title,
                organizer = extracted.organizer,
                eventType = extracted.category,
                deadlineTimestamp = deadlineMillis,
                deadlineFormatted = DateTimeUtils.formatDeadlineDisplay(deadlineMillis),
                registrationDeadlineIso = extracted.registrationDeadlineIso,
                eventStartIso = extracted.eventStartIso,
                eventEndIso = extracted.eventEndIso,
                venue = extracted.venue,
                applyUrl = extracted.applyUrl,
                eligibility = extracted.eligibility,
                packageInfo = extracted.packageInfo,
                description = rawSnippet.take(200),
                rawSnippet = rawSnippet,
                tags = extracted.tags.joinToString(","),
                isEventOrDeadline = extracted.isEventOrDeadline,
                status = "scheduled",
                confidence = extracted.confidence,
                extractedVia = extracted.extractedVia
            )
            repository.saveEventAndScheduleAlarms(event)
            _uiState.value = CaptureUiState.Saved(event.title)
        }
    }

    fun reportAiIssue(rawSnippet: String, issue: String, comments: String, extracted: ExtractedEventDto) {
        viewModelScope.launch {
            repository.submitAiFeedback(
                eventId = null,
                rawSnippet = rawSnippet,
                reportedIssue = issue,
                extractedData = mapOf(
                    "title" to extracted.title,
                    "deadline" to extracted.registrationDeadlineIso,
                    "applyUrl" to extracted.applyUrl
                ),
                userCorrections = null,
                comments = comments
            )
        }
    }

    fun resetState() {
        _uiState.value = CaptureUiState.Idle
    }
}
