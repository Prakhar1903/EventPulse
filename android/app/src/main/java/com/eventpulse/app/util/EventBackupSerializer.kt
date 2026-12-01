package com.eventpulse.app.util

import com.eventpulse.app.data.local.CustomAlarmEntity
import com.eventpulse.app.data.local.EventEntity
import com.eventpulse.app.data.local.MonitoredAppEntity
import com.eventpulse.app.data.local.PlacementStage
import com.eventpulse.app.data.local.StudentProfile
import com.google.gson.Gson
import com.google.gson.GsonBuilder

data class EventPulseBackup(
    val schemaVersion: Int = CURRENT_SCHEMA_VERSION,
    val exportedAtMillis: Long = System.currentTimeMillis(),
    val appVersion: String = "1.0.0",
    val events: List<EventEntity> = emptyList(),
    val customAlarms: List<CustomAlarmEntity> = emptyList(),
    val monitoredApps: List<MonitoredAppEntity> = emptyList(),
    val studentProfile: StudentProfile? = null
) {
    companion object {
        const val CURRENT_SCHEMA_VERSION = 1
    }
}

data class BackupRestoreSummary(
    val eventsRestored: Int,
    val alarmsRestored: Int,
    val monitoredAppsRestored: Int,
    val profileRestored: Boolean
)

object EventBackupSerializer {
    private val gson: Gson = GsonBuilder()
        .setPrettyPrinting()
        .serializeNulls()
        .create()

    fun toJson(backup: EventPulseBackup): String = gson.toJson(backup)

    fun fromJson(rawJson: String): EventPulseBackup {
        require(rawJson.isNotBlank()) { "Backup file is empty." }
        val parsed = gson.fromJson(rawJson, EventPulseBackup::class.java)
            ?: throw IllegalArgumentException("Invalid EventPulse backup JSON.")
        require(parsed.schemaVersion >= 1) { "Unsupported backup schema version." }
        val normalizedEvents = parsed.events.orEmpty().filter { it.id.isNotBlank() && it.title.isNotBlank() }.map { ev ->
            val resolvedStage = PlacementStage.fromKey(ev.pipelineStage, ev.isApplied)
            ev.copy(
                pipelineStage = resolvedStage.storageKey,
                isApplied = resolvedStage.isTrackedActiveSubmission,
                status = ev.status.ifBlank { "scheduled" },
                isPendingAi = false,
                pendingImagePath = null,
                pendingSourceType = null
            )
        }
        return parsed.copy(
            events = normalizedEvents,
            customAlarms = parsed.customAlarms.orEmpty().filter { it.id.isNotBlank() && it.eventId.isNotBlank() },
            monitoredApps = parsed.monitoredApps.orEmpty().filter { it.packageName.isNotBlank() }
        )
    }
}
