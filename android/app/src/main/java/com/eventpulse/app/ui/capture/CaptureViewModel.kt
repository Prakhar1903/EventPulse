package com.eventpulse.app.ui.capture

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.eventpulse.app.capture.DeadlineParser
import com.eventpulse.app.capture.OcrProcessor
import com.eventpulse.app.capture.ScanResult
import com.eventpulse.app.data.local.EventEntity
import com.eventpulse.app.data.remote.ExtractedEventDto
import com.eventpulse.app.data.repository.CaptureRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.IOException
import java.time.Instant
import javax.inject.Inject

sealed class CaptureUiState {
    object Idle : CaptureUiState()
    object ProcessingOcr : CaptureUiState()
    object ExtractingAi : CaptureUiState()
    data class Review(
        val extracted: ExtractedEventDto,
        val rawSnippet: String,
        val clashes: List<EventEntity>,
        val detectedQrUrl: String? = null,
        val draft: ReviewDraft = CaptureReviewValidator.initialDraftFrom(extracted),
        val validationErrors: ReviewValidationErrors = ReviewValidationErrors(),
        val isSaving: Boolean = false,
        val saveError: String? = null
    ) : CaptureUiState()
    data class Saved(val eventTitle: String) : CaptureUiState()
    data class SavedQueuedOffline(val draftTitle: String) : CaptureUiState()
    data class Error(val message: String) : CaptureUiState()
}

@HiltViewModel
class CaptureViewModel @Inject constructor(
    private val repository: CaptureRepository
) : ViewModel() {

    private val _uiState = MutableStateFlow<CaptureUiState>(CaptureUiState.Idle)
    val uiState: StateFlow<CaptureUiState> = _uiState.asStateFlow()

    private var ocrProcessor: OcrProcessor? = null

    private fun getOrCreateOcrProcessor(): OcrProcessor =
        ocrProcessor ?: OcrProcessor().also { ocrProcessor = it }

    override fun onCleared() {
        ocrProcessor?.close()
        super.onCleared()
    }

    fun processSharedText(text: String) {
        extractAi(text = text, sourceType = "paste")
    }

    fun processImageUri(context: Context, uri: Uri) {
        viewModelScope.launch {
            _uiState.value = CaptureUiState.ProcessingOcr
            try {
                val scanResult = getOrCreateOcrProcessor().processImage(context, uri)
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
                val scanResult = getOrCreateOcrProcessor().processBitmap(bitmap)
                handleScanResult(scanResult)
            } catch (e: Exception) {
                _uiState.value = CaptureUiState.Error("Camera scan failed: ${e.localizedMessage}")
            }
        }
    }

    private fun handleScanResult(scanResult: ScanResult) {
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
                val resolvedUrl = CaptureReviewValidator.resolveBestApplyUrl(
                    aiUrl = extracted.applyUrl,
                    qrUrl = qrUrl,
                    rawText = text
                )
                if (resolvedUrl != extracted.applyUrl) {
                    extracted = extracted.copy(applyUrl = resolvedUrl)
                }
                val draft = CaptureReviewValidator.initialDraftFrom(extracted)
                val deadlineMillis = draft.deadlineMillis ?: (System.currentTimeMillis() + 24 * 3600 * 1000L)
                val clashes = repository.checkClashes(deadlineMillis)
                _uiState.value = CaptureUiState.Review(
                    extracted = extracted,
                    rawSnippet = text.ifBlank { "Poster image" },
                    clashes = clashes,
                    detectedQrUrl = qrUrl,
                    draft = draft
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
                        detectedQrUrl = qrUrl,
                        draft = CaptureReviewValidator.initialDraftFrom(fallbackDto)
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
                        detectedQrUrl = qrUrl,
                        draft = CaptureReviewValidator.initialDraftFrom(qrDto)
                    )
                } else {
                    _uiState.value = CaptureUiState.Error("Could not extract event: ${result.exceptionOrNull()?.localizedMessage}")
                }
            }
        }
    }

    fun updateReviewTitle(title: String) {
        updateReviewState { current ->
            val updatedDraft = current.draft.copy(title = title)
            current.copy(
                draft = updatedDraft,
                validationErrors = current.validationErrors.copy(
                    titleError = CaptureReviewValidator.validateTitle(title)
                ),
                saveError = null
            )
        }
    }

    fun updateReviewOrganizer(organizer: String) {
        updateReviewState { current ->
            current.copy(
                draft = current.draft.copy(organizer = organizer),
                saveError = null
            )
        }
    }

    fun updateReviewCategory(category: String) {
        updateReviewState { current ->
            current.copy(
                draft = current.draft.copy(category = category),
                validationErrors = current.validationErrors.copy(
                    categoryError = CaptureReviewValidator.validateCategory(category)
                ),
                saveError = null
            )
        }
    }

    fun updateReviewApplyUrl(url: String) {
        updateReviewState { current ->
            current.copy(
                draft = current.draft.copy(applyUrl = url),
                validationErrors = current.validationErrors.copy(
                    applyUrlError = CaptureReviewValidator.validateApplyUrl(url)
                ),
                saveError = null
            )
        }
    }

    fun updateReviewDeadline(deadlineMillis: Long, registrationDeadlineIso: String) {
        updateReviewState { current ->
            val updatedDraft = current.draft.copy(
                deadlineMillis = deadlineMillis,
                registrationDeadlineIso = registrationDeadlineIso
            )
            current.copy(
                draft = updatedDraft,
                validationErrors = current.validationErrors.copy(
                    deadlineError = CaptureReviewValidator.validateDeadline(deadlineMillis)
                ),
                saveError = null
            )
        }
        viewModelScope.launch {
            val clashes = runCatching { repository.checkClashes(deadlineMillis) }.getOrDefault(emptyList())
            updateReviewState { current -> current.copy(clashes = clashes) }
        }
    }

    fun resetReviewDraftToExtracted() {
        updateReviewState { current ->
            val resetDraft = CaptureReviewValidator.initialDraftFrom(current.extracted)
            current.copy(
                draft = resetDraft,
                validationErrors = ReviewValidationErrors(),
                saveError = null
            )
        }
    }

    fun saveReviewedEvent(nowMillis: Long = System.currentTimeMillis()) {
        val current = _uiState.value as? CaptureUiState.Review ?: return
        if (current.isSaving) return

        val errors = CaptureReviewValidator.validate(current.draft, nowMillis)
        if (errors.hasErrors) {
            _uiState.value = current.copy(
                validationErrors = errors,
                saveError = "Please fix the highlighted fields before saving."
            )
            return
        }

        _uiState.value = current.copy(
            validationErrors = ReviewValidationErrors(),
            isSaving = true,
            saveError = null
        )

        viewModelScope.launch {
            try {
                val event = CaptureReviewValidator.buildCorrectedEvent(
                    original = current.extracted,
                    draft = current.draft,
                    rawSnippet = current.rawSnippet
                )
                repository.saveEventAndScheduleAlarms(event)
                _uiState.value = CaptureUiState.Saved(event.title)
            } catch (e: Exception) {
                updateReviewState { latest ->
                    latest.copy(
                        isSaving = false,
                        saveError = "Could not save deadline or schedule alarms: ${e.localizedMessage ?: "Unknown error"}"
                    )
                }
            }
        }
    }

    fun reportAiIssue(
        rawSnippet: String,
        issue: String,
        comments: String,
        extracted: ExtractedEventDto,
        editedDraft: ReviewDraft? = null
    ) {
        viewModelScope.launch {
            repository.submitAiFeedback(
                eventId = null,
                rawSnippet = rawSnippet,
                reportedIssue = issue,
                extractedData = mapOf(
                    "title" to extracted.title,
                    "organizer" to extracted.organizer,
                    "category" to extracted.category,
                    "deadline" to extracted.registrationDeadlineIso,
                    "applyUrl" to extracted.applyUrl
                ),
                userCorrections = editedDraft?.let { CaptureReviewValidator.buildUserCorrections(extracted, it) },
                comments = comments
            )
        }
    }

    fun resetState() {
        _uiState.value = CaptureUiState.Idle
    }

    private inline fun updateReviewState(transform: (CaptureUiState.Review) -> CaptureUiState.Review) {
        _uiState.update { state ->
            if (state is CaptureUiState.Review) transform(state) else state
        }
    }
}
