package com.eventpulse.app.data.repository

import android.content.Context
import com.eventpulse.app.alarm.AlarmScheduler
import com.eventpulse.app.data.local.CustomAlarmEntity
import com.eventpulse.app.data.local.EventDao
import com.eventpulse.app.data.local.EventEntity
import com.eventpulse.app.data.local.MonitoredAppDao
import com.eventpulse.app.data.local.MonitoredAppEntity
import com.eventpulse.app.data.remote.DiscoverEventDto
import com.eventpulse.app.data.remote.EventPulseApiService
import com.eventpulse.app.data.remote.ExtractRequest
import com.eventpulse.app.data.remote.ExtractedEventDto
import com.eventpulse.app.data.remote.FeedbackRequest
import com.eventpulse.app.util.EventDeduplicator
import com.eventpulse.app.widget.NextDeadlineWidgetProvider
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.time.Instant
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class EventRepository @Inject constructor(
    @ApplicationContext private val context: Context,
    private val eventDao: EventDao,
    private val monitoredAppDao: MonitoredAppDao,
    private val apiService: EventPulseApiService
) {

    private val upsertMutex = Mutex()

    fun getUpcomingEvents(): Flow<List<EventEntity>> {
        return eventDao.getActiveUpcomingEvents(System.currentTimeMillis())
    }

    suspend fun deleteEvent(id: String) {
        val alarms = eventDao.getAlarmsForEvent(id)
        AlarmScheduler.cancelCutoffAlarms(context, id, alarms)
        eventDao.deleteAlarmsForEvent(id)
        eventDao.deleteEventById(id)
        NextDeadlineWidgetProvider.refreshAll(context)
    }

    suspend fun updateEventNotes(eventId: String, notes: String?) {
        eventDao.updateNotes(eventId, notes?.trim()?.takeIf { it.isNotEmpty() })
    }

    fun getCustomAlarmsFlow(): Flow<List<CustomAlarmEntity>> {
        return eventDao.getAllCustomAlarms()
    }

    suspend fun markAsApplied(
        eventId: String,
        applied: Boolean,
        stage1Minutes: Int = 120,
        stage2Minutes: Int = 60
    ) {
        if (applied) {
            val alarms = eventDao.getAlarmsForEvent(eventId)
            AlarmScheduler.cancelCutoffAlarms(context, eventId, alarms)
            eventDao.deleteAlarmsForEvent(eventId)
            eventDao.updateAppliedStatus(eventId, true, System.currentTimeMillis())
        } else {
            eventDao.updateAppliedStatus(eventId, false, null)
            val event = eventDao.getEventById(eventId)
            if (event != null && event.deadlineTimestamp > System.currentTimeMillis()) {
                scheduleDefaultStageAlarms(event, stage1Minutes, stage2Minutes)
            }
        }
        NextDeadlineWidgetProvider.refreshAll(context)
    }

    private suspend fun scheduleDefaultStageAlarms(
        event: EventEntity,
        stage1Minutes: Int,
        stage2Minutes: Int
    ) {
        val now = System.currentTimeMillis()
        val alarm1Millis = event.deadlineTimestamp - (stage1Minutes * 60 * 1000L)
        val alarm2Millis = event.deadlineTimestamp - (stage2Minutes * 60 * 1000L)

        if (alarm1Millis > now) {
            val alarm1 = CustomAlarmEntity(
                id = "${event.id}_stage1",
                eventId = event.id,
                triggerTimestamp = alarm1Millis,
                stage = 1,
                label = "${stage1Minutes / 60} HOURS BEFORE DEADLINE"
            )
            eventDao.insertAlarm(alarm1)
            AlarmScheduler.scheduleAlarm(context, event, alarm1)
        }

        if (alarm2Millis > now) {
            val alarm2 = CustomAlarmEntity(
                id = "${event.id}_stage2",
                eventId = event.id,
                triggerTimestamp = alarm2Millis,
                stage = 2,
                label = "FINAL WARNING (${stage2Minutes}m LEFT)"
            )
            eventDao.insertAlarm(alarm2)
            AlarmScheduler.scheduleAlarm(context, event, alarm2)
        }

        AlarmScheduler.schedulePostDeadlineReminder(context, event)
    }

    suspend fun scheduleCustomAlarm(event: EventEntity, triggerTimestamp: Long, label: String) {
        val existingAlarms = eventDao.getAlarmsForEvent(event.id).filter { it.stage == 3 }
        for (old in existingAlarms) {
            AlarmScheduler.cancelAlarm(context, event.id, old.id, old.stage)
        }
        eventDao.deleteCustomAlarmsForEvent(event.id)

        val alarm = CustomAlarmEntity(
            id = "${event.id}_custom_${System.currentTimeMillis()}",
            eventId = event.id,
            triggerTimestamp = triggerTimestamp,
            stage = 3,
            label = label
        )
        eventDao.insertAlarm(alarm)
        AlarmScheduler.scheduleAlarm(context, event, alarm)
    }

    fun getAllEvents(): Flow<List<EventEntity>> {
        return eventDao.getAllEvents()
    }

    suspend fun getEventById(id: String): EventEntity? {
        return eventDao.getEventById(id)
    }

    suspend fun checkClashes(targetDeadlineMillis: Long, excludeEventId: String = ""): List<EventEntity> {
        val window = 60 * 60 * 1000L // 1 hour overlap window
        return eventDao.findClashingEvents(
            windowStart = targetDeadlineMillis - window,
            windowEnd = targetDeadlineMillis + window,
            excludeId = excludeEventId
        )
    }

    sealed class NotificationSaveResult {
        data class Created(val entity: EventEntity) : NotificationSaveResult()
        data class Merged(val entity: EventEntity) : NotificationSaveResult()
        data class SkippedApplied(val entity: EventEntity) : NotificationSaveResult()
    }

    suspend fun saveOrMergeNotificationEvent(
        incoming: EventEntity,
        stage1Minutes: Int = 120,
        stage2Minutes: Int = 60
    ): NotificationSaveResult = upsertMutex.withLock {
        val existing = EventDeduplicator.findDuplicate(incoming, eventDao.getAllEventsList())
            ?: run {
                saveEventAndScheduleAlarms(incoming, stage1Minutes, stage2Minutes)
                return@withLock NotificationSaveResult.Created(incoming)
            }

        if (existing.isApplied) {
            return@withLock NotificationSaveResult.SkippedApplied(existing)
        }

        val upgradeMetadata = incoming.confidence > existing.confidence
        val updatedDeadline = if (upgradeMetadata && incoming.deadlineTimestamp > System.currentTimeMillis()) {
            incoming.deadlineTimestamp
        } else {
            existing.deadlineTimestamp
        }
        val deadlineChanged = updatedDeadline != existing.deadlineTimestamp

        val merged = existing.copy(
            title = if (upgradeMetadata) incoming.title else existing.title,
            organizer = if (upgradeMetadata) incoming.organizer else existing.organizer,
            eventType = if (upgradeMetadata) incoming.eventType else existing.eventType,
            deadlineTimestamp = updatedDeadline,
            deadlineFormatted = if (deadlineChanged) incoming.deadlineFormatted else existing.deadlineFormatted,
            registrationDeadlineIso = if (deadlineChanged) incoming.registrationDeadlineIso else existing.registrationDeadlineIso,
            eventStartIso = existing.eventStartIso ?: incoming.eventStartIso,
            eventEndIso = existing.eventEndIso ?: incoming.eventEndIso,
            venue = existing.venue ?: incoming.venue,
            applyUrl = existing.applyUrl ?: incoming.applyUrl,
            eligibility = existing.eligibility ?: incoming.eligibility,
            packageInfo = existing.packageInfo ?: incoming.packageInfo,
            tags = existing.tags?.takeIf { it.isNotBlank() } ?: incoming.tags,
            confidence = maxOf(existing.confidence, incoming.confidence),
            extractedVia = if (upgradeMetadata) incoming.extractedVia else existing.extractedVia
        )

        updateEventAndReschedule(
            updatedEvent = merged,
            deadlineChanged = deadlineChanged,
            stage1Minutes = stage1Minutes,
            stage2Minutes = stage2Minutes
        )
        return@withLock NotificationSaveResult.Merged(merged)
    }

    /**
     * Cleans up any duplicate events already persisted from earlier notifications/builds,
     * keeping the applied or highest-confidence earliest row and cancelling redundant alarms.
     */
    suspend fun removeDuplicateEvents() = upsertMutex.withLock {
        val all = eventDao.getAllEventsList()
            .sortedWith(
                compareByDescending<EventEntity> { it.isApplied }
                    .thenByDescending { it.confidence }
                    .thenBy { it.createdAt }
            )
        val kept = mutableListOf<EventEntity>()
        var removedCount = 0
        for (candidate in all) {
            val dup = EventDeduplicator.findDuplicate(candidate, kept)
            if (dup != null) {
                val alarms = eventDao.getAlarmsForEvent(candidate.id)
                AlarmScheduler.cancelCutoffAlarms(context, candidate.id, alarms)
                eventDao.deleteAlarmsForEvent(candidate.id)
                eventDao.deleteEventById(candidate.id)
                removedCount++
            } else {
                kept.add(candidate)
            }
        }
        if (removedCount > 0) {
            NextDeadlineWidgetProvider.refreshAll(context)
        }
    }

    suspend fun saveEventAndScheduleAlarms(
        event: EventEntity,
        stage1Minutes: Int = 120,
        stage2Minutes: Int = 60
    ): List<EventEntity> {
        val clashes = checkClashes(event.deadlineTimestamp, event.id)
        eventDao.insertEvent(event)
        scheduleDefaultStageAlarms(event, stage1Minutes, stage2Minutes)
        NextDeadlineWidgetProvider.refreshAll(context)
        return clashes
    }

    suspend fun updateEventAndReschedule(
        updatedEvent: EventEntity,
        deadlineChanged: Boolean,
        stage1Minutes: Int = 120,
        stage2Minutes: Int = 60
    ) {
        if (deadlineChanged) {
            val existingAlarms = eventDao.getAlarmsForEvent(updatedEvent.id)
            AlarmScheduler.cancelCutoffAlarms(context, updatedEvent.id, existingAlarms)
            eventDao.deleteAlarmsForEvent(updatedEvent.id)
            eventDao.updateEvent(updatedEvent)
            if (!updatedEvent.isApplied && updatedEvent.deadlineTimestamp > System.currentTimeMillis()) {
                scheduleDefaultStageAlarms(updatedEvent, stage1Minutes, stage2Minutes)
            }
        } else {
            eventDao.updateEvent(updatedEvent)
        }
        NextDeadlineWidgetProvider.refreshAll(context)
    }

    suspend fun extractFromText(
        rawText: String,
        sourceType: String = "paste",
        imageBase64: String? = null,
        imageMimeType: String? = null
    ): Result<ExtractedEventDto> {
        return try {
            val response = apiService.extractEvent(
                ExtractRequest(
                    rawText = rawText,
                    sourceType = sourceType,
                    currentIsoTime = Instant.now().toString(),
                    timezone = "Asia/Kolkata",
                    imageBase64 = imageBase64,
                    imageMimeType = imageMimeType
                )
            )
            if (response.isSuccessful && response.body()?.success == true) {
                Result.success(response.body()!!.data)
            } else {
                Result.failure(Exception(response.errorBody()?.string() ?: "Failed to extract event"))
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun fetchDiscoverEvents(tags: String? = null, category: String? = null): Result<List<DiscoverEventDto>> {
        return try {
            val response = apiService.getDiscoverEvents(tags = tags, category = category)
            if (response.isSuccessful && response.body()?.success == true) {
                Result.success(response.body()!!.events)
            } else {
                Result.failure(Exception("Failed to fetch discover opportunities"))
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun submitAiFeedback(
        eventId: String?,
        rawSnippet: String,
        reportedIssue: String,
        extractedData: Map<String, Any?>,
        userCorrections: Map<String, Any?>? = null,
        comments: String? = null
    ): Result<String> {
        return try {
            val response = apiService.sendFeedback(
                FeedbackRequest(
                    eventId = eventId,
                    rawContentSnippet = rawSnippet,
                    reportedIssue = reportedIssue,
                    extractedData = extractedData,
                    userCorrections = userCorrections,
                    comments = comments
                )
            )
            if (response.isSuccessful && response.body()?.success == true) {
                Result.success(response.body()!!.message)
            } else {
                Result.failure(Exception("Failed to submit feedback"))
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    fun getMonitoredApps(): Flow<List<MonitoredAppEntity>> = monitoredAppDao.getAllMonitoredApps()

    suspend fun isPackageMonitored(packageName: String): Boolean =
        monitoredAppDao.isPackageMonitored(packageName)

    suspend fun setAppMonitored(packageName: String, appName: String, isEnabled: Boolean) {
        monitoredAppDao.insertApp(MonitoredAppEntity(packageName, appName, isEnabled))
    }

    suspend fun removeMonitoredApp(packageName: String) {
        monitoredAppDao.deleteApp(packageName)
    }
}
