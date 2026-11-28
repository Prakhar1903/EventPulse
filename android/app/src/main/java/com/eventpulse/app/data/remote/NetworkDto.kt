package com.eventpulse.app.data.remote

import com.google.gson.annotations.SerializedName

// POST /api/v1/events/extract
data class ExtractRequest(
    @SerializedName("rawText") val rawText: String,
    @SerializedName("sourceType") val sourceType: String = "paste", // "notification" | "poster" | "paste"
    @SerializedName("currentIsoTime") val currentIsoTime: String? = null,
    @SerializedName("timezone") val timezone: String = "Asia/Kolkata",
    @SerializedName("imageBase64") val imageBase64: String? = null,
    @SerializedName("imageMimeType") val imageMimeType: String? = null
)

data class ExtractResponse(
    @SerializedName("success") val success: Boolean,
    @SerializedName("data") val data: ExtractedEventDto
)

data class ExtractedEventDto(
    @SerializedName("isEventOrDeadline") val isEventOrDeadline: Boolean = true,
    @SerializedName("title") val title: String,
    @SerializedName("organizer") val organizer: String = "General Organizer",
    @SerializedName("category") val category: String = "other", // placement, hackathon, workshop, exam, assignment, contest, career_fair, other
    @SerializedName("eventStartIso") val eventStartIso: String? = null,
    @SerializedName("eventEndIso") val eventEndIso: String? = null,
    @SerializedName("registrationDeadlineIso") val registrationDeadlineIso: String,
    @SerializedName("venue") val venue: String? = null,
    @SerializedName("applyUrl") val applyUrl: String? = null,
    @SerializedName("eligibility") val eligibility: String? = null,
    @SerializedName("packageInfo") val packageInfo: String? = null,
    @SerializedName("tags") val tags: List<String> = emptyList(),
    @SerializedName("confidence") val confidence: Float = 1.0f,
    @SerializedName("extractedVia") val extractedVia: String = "gemini" // gemini | offline_regex
)

// GET /api/v1/events/discover
data class DiscoverResponse(
    @SerializedName("success") val success: Boolean,
    @SerializedName("events") val events: List<DiscoverEventDto>
)

data class DiscoverEventDto(
    @SerializedName("id") val id: String,
    @SerializedName("title") val title: String,
    @SerializedName("organizer") val organizer: String,
    @SerializedName("category") val category: String,
    @SerializedName("registrationDeadlineIso") val registrationDeadlineIso: String,
    @SerializedName("eventStartIso") val eventStartIso: String? = null,
    @SerializedName("venue") val venue: String? = null,
    @SerializedName("applyUrl") val applyUrl: String? = null,
    @SerializedName("tags") val tags: List<String> = emptyList(),
    @SerializedName("description") val description: String? = null,
    @SerializedName("source") val source: String? = null
)

// POST /api/v1/feedback
data class FeedbackRequest(
    @SerializedName("eventId") val eventId: String? = null,
    @SerializedName("rawContentSnippet") val rawContentSnippet: String,
    @SerializedName("reportedIssue") val reportedIssue: String, // wrong_deadline, wrong_company, missed_link, wrong_event_type, not_an_event, other
    @SerializedName("extractedData") val extractedData: Map<String, Any?>,
    @SerializedName("userCorrections") val userCorrections: Map<String, Any?>? = null,
    @SerializedName("comments") val comments: String? = null
)

data class FeedbackResponse(
    @SerializedName("success") val success: Boolean,
    @SerializedName("message") val message: String,
    @SerializedName("feedbackId") val feedbackId: String = ""
)
