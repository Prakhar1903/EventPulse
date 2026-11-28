package com.eventpulse.app.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "events")
data class EventEntity(
    @PrimaryKey
    val id: String,
    val title: String,
    val organizer: String,
    val eventType: String, // placement, hackathon, workshop, exam, assignment, contest, career_fair, other
    val deadlineTimestamp: Long,
    val deadlineFormatted: String,
    val registrationDeadlineIso: String? = null,
    val eventStartIso: String? = null,
    val eventEndIso: String? = null,
    val venue: String? = null,
    val applyUrl: String? = null,
    val eligibility: String? = null,
    val packageInfo: String? = null,
    val description: String? = null,
    val rawSnippet: String? = null,
    val tags: String? = null, // Comma-separated list of tags
    val isEventOrDeadline: Boolean = true,
    val status: String = "scheduled", // "scheduled", "dismissed", "completed"
    val confidence: Float = 1.0f,
    val extractedVia: String = "gemini", // "gemini", "offline_regex", "manual", "simulator"
    val isApplied: Boolean = false,
    val appliedAtMillis: Long? = null,
    val notes: String? = null,
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "custom_alarms")
data class CustomAlarmEntity(
    @PrimaryKey
    val id: String,
    val eventId: String,
    val triggerTimestamp: Long,
    val stage: Int, // 1 = 2h before, 2 = 1h before, 3 = custom
    val label: String,
    val isDismissed: Boolean = false
)

@Entity(tableName = "monitored_apps")
data class MonitoredAppEntity(
    @PrimaryKey
    val packageName: String,
    val appName: String,
    val isEnabled: Boolean = true
)
