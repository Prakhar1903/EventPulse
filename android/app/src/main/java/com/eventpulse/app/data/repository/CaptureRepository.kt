package com.eventpulse.app.data.repository

import com.eventpulse.app.data.local.EventEntity
import com.eventpulse.app.data.remote.ExtractedEventDto

interface CaptureRepository {
    fun isNetworkConnected(): Boolean

    suspend fun extractFromText(
        rawText: String,
        sourceType: String = "paste",
        imageBase64: String? = null,
        imageMimeType: String? = null
    ): Result<ExtractedEventDto>

    suspend fun checkClashes(
        targetDeadlineMillis: Long,
        excludeEventId: String = ""
    ): List<EventEntity>

    suspend fun saveEventAndScheduleAlarms(
        event: EventEntity,
        stage1Minutes: Int = 120,
        stage2Minutes: Int = 60
    ): List<EventEntity>

    suspend fun queueOfflineScanDraft(
        rawText: String,
        sourceType: String,
        qrUrl: String? = null,
        imageBase64: String? = null
    ): EventEntity

    suspend fun submitAiFeedback(
        eventId: String?,
        rawSnippet: String,
        reportedIssue: String,
        extractedData: Map<String, Any?>,
        userCorrections: Map<String, Any?>? = null,
        comments: String? = null
    ): Result<String>
}
