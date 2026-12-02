package com.eventpulse.app.ui.capture

import com.eventpulse.app.capture.DeadlineParser
import com.eventpulse.app.data.local.EventEntity
import com.eventpulse.app.data.remote.ExtractedEventDto
import com.eventpulse.app.util.DateTimeUtils
import java.net.URI
import java.time.Instant
import java.time.ZoneId
import java.util.UUID

data class ReviewCategoryOption(
    val key: String,
    val label: String
)

object CaptureCategories {
    val OPTIONS: List<ReviewCategoryOption> = listOf(
        ReviewCategoryOption("placement", "Placement"),
        ReviewCategoryOption("hackathon", "Hackathon"),
        ReviewCategoryOption("workshop", "Workshop"),
        ReviewCategoryOption("exam", "Exam"),
        ReviewCategoryOption("assignment", "Assignment"),
        ReviewCategoryOption("contest", "Contest"),
        ReviewCategoryOption("career_fair", "Career Fair"),
        ReviewCategoryOption("other", "Other")
    )

    private val KEYS = OPTIONS.map { it.key }.toSet()

    fun normalize(rawCategory: String?): String {
        val candidate = rawCategory?.trim()?.lowercase().orEmpty()
        return if (candidate in KEYS) candidate else "other"
    }

    fun labelFor(key: String?): String {
        val normalized = normalize(key)
        return OPTIONS.firstOrNull { it.key == normalized }?.label ?: "Other"
    }
}

data class ReviewDraft(
    val title: String,
    val organizer: String,
    val category: String,
    val deadlineMillis: Long?,
    val registrationDeadlineIso: String,
    val applyUrl: String
)

data class ReviewValidationErrors(
    val titleError: String? = null,
    val categoryError: String? = null,
    val deadlineError: String? = null,
    val applyUrlError: String? = null
) {
    val hasErrors: Boolean
        get() = titleError != null || categoryError != null || deadlineError != null || applyUrlError != null
}

object CaptureReviewValidator {

    fun resolveBestApplyUrl(
        aiUrl: String?,
        qrUrl: String?,
        rawText: String
    ): String? {
        return DeadlineParser.normalizeUrl(aiUrl)
            ?: DeadlineParser.normalizeUrl(qrUrl)
            ?: DeadlineParser.extractUrl(rawText)
    }

    fun initialDraftFrom(
        extracted: ExtractedEventDto,
        zoneId: ZoneId = ZoneId.systemDefault()
    ): ReviewDraft {
        val parsedMillis = DateTimeUtils.parseDeadlineIsoToMillis(extracted.registrationDeadlineIso, zoneId)
        val normalizedIso = parsedMillis?.let { Instant.ofEpochMilli(it).toString() }
            ?: extracted.registrationDeadlineIso.trim()
        return ReviewDraft(
            title = extracted.title.trim(),
            organizer = extracted.organizer.trim(),
            category = CaptureCategories.normalize(extracted.category),
            deadlineMillis = parsedMillis,
            registrationDeadlineIso = normalizedIso,
            applyUrl = extracted.applyUrl?.trim().orEmpty()
        )
    }

    fun validateTitle(title: String): String? =
        if (title.trim().isEmpty()) "Event title is required" else null

    fun validateCategory(category: String): String? {
        val normalized = category.trim().lowercase()
        val isValid = CaptureCategories.OPTIONS.any { it.key == normalized }
        return if (!isValid) "Select a valid category" else null
    }

    fun validateDeadline(deadlineMillis: Long?, nowMillis: Long = System.currentTimeMillis()): String? {
        if (deadlineMillis == null || deadlineMillis <= 0L) {
            return "Select a valid registration deadline date and time"
        }
        if (deadlineMillis <= nowMillis) {
            return "Registration deadline must be in the future"
        }
        return null
    }

    fun validateApplyUrl(applyUrl: String): String? {
        val trimmed = applyUrl.trim()
        if (trimmed.isEmpty()) return null
        if (trimmed.any { it.isWhitespace() }) {
            return "Apply URL must not contain spaces"
        }
        val uri = runCatching { URI(trimmed) }.getOrNull()
            ?: return "Enter a valid http:// or https:// URL"
        val scheme = uri.scheme?.lowercase().orEmpty()
        if (scheme != "http" && scheme != "https") {
            return "Apply URL must start with http:// or https://"
        }
        val host = uri.host.orEmpty()
        if (host.isBlank() || (!host.contains('.') && !host.equals("localhost", ignoreCase = true))) {
            return "Enter a valid website host (e.g. https://example.com)"
        }
        return null
    }

    fun validate(
        draft: ReviewDraft,
        nowMillis: Long = System.currentTimeMillis()
    ): ReviewValidationErrors {
        return ReviewValidationErrors(
            titleError = validateTitle(draft.title),
            categoryError = validateCategory(draft.category),
            deadlineError = validateDeadline(draft.deadlineMillis, nowMillis),
            applyUrlError = validateApplyUrl(draft.applyUrl)
        )
    }

    fun buildCorrectedEvent(
        original: ExtractedEventDto,
        draft: ReviewDraft,
        rawSnippet: String,
        eventId: String = UUID.randomUUID().toString(),
        createdAt: Long = System.currentTimeMillis()
    ): EventEntity {
        val resolvedMillis = requireNotNull(draft.deadlineMillis) {
            "Deadline timestamp must be validated before building EventEntity"
        }
        val resolvedIso = draft.registrationDeadlineIso.ifBlank {
            Instant.ofEpochMilli(resolvedMillis).toString()
        }
        val cleanTitle = draft.title.trim()
        val cleanOrganizer = draft.organizer.trim()
        val cleanCategory = CaptureCategories.normalize(draft.category)
        val cleanUrl = draft.applyUrl.trim().ifBlank { null }

        return EventEntity(
            id = eventId,
            title = cleanTitle,
            organizer = cleanOrganizer,
            eventType = cleanCategory,
            deadlineTimestamp = resolvedMillis,
            deadlineFormatted = DateTimeUtils.formatDeadlineDisplay(resolvedMillis),
            registrationDeadlineIso = resolvedIso,
            eventStartIso = original.eventStartIso,
            eventEndIso = original.eventEndIso,
            venue = original.venue,
            applyUrl = cleanUrl,
            eligibility = original.eligibility,
            packageInfo = original.packageInfo,
            description = rawSnippet.take(200),
            rawSnippet = rawSnippet,
            tags = original.tags.joinToString(","),
            isEventOrDeadline = original.isEventOrDeadline,
            status = "scheduled",
            confidence = original.confidence,
            extractedVia = original.extractedVia,
            createdAt = createdAt
        )
    }

    fun buildUserCorrections(
        original: ExtractedEventDto,
        draft: ReviewDraft
    ): Map<String, Any?>? {
        val corrections = mutableMapOf<String, Any?>()
        if (draft.title.trim() != original.title.trim()) {
            corrections["title"] = draft.title.trim()
        }
        if (draft.organizer.trim() != original.organizer.trim()) {
            corrections["organizer"] = draft.organizer.trim()
        }
        if (CaptureCategories.normalize(draft.category) != CaptureCategories.normalize(original.category)) {
            corrections["category"] = CaptureCategories.normalize(draft.category)
        }
        if (draft.registrationDeadlineIso != original.registrationDeadlineIso) {
            corrections["registrationDeadlineIso"] = draft.registrationDeadlineIso
        }
        val originalUrl = original.applyUrl?.trim().orEmpty()
        if (draft.applyUrl.trim() != originalUrl) {
            corrections["applyUrl"] = draft.applyUrl.trim().ifBlank { null }
        }
        return corrections.takeIf { it.isNotEmpty() }
    }
}
