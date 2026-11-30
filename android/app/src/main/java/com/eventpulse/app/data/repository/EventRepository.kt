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
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.Flow
import java.time.Instant
import java.util.TimeZone
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class EventRepository @Inject constructor(
    @ApplicationContext private val context: Context,
    private val eventDao: EventDao,
    private val monitoredAppDao: MonitoredAppDao,
    private val apiService: EventPulseApiService
) {

    fun getScheduledEvents(): Flow<List<EventEntity>> {
        return eventDao.getScheduledEvents()
    }

    fun getUpcomingEvents(): Flow<List<EventEntity>> {
        return eventDao.getActiveUpcomingEvents(System.currentTimeMillis())
    }

    fun getConfiguredAlarmOffsets(): Pair<Int, Int> {
        val prefs = context.getSharedPreferences("eventpulse_settings", Context.MODE_PRIVATE)
        val stage1 = prefs.getInt("stage1_offset", 120)
        val stage2 = prefs.getInt("stage2_offset", 60)
        return stage1 to stage2
    }

    suspend fun rescheduleAllActiveAlarms(stage1Minutes: Int, stage2Minutes: Int) {
        val now = System.currentTimeMillis()
        val activeEvents = eventDao.getActiveUpcomingEventsList(now)
        for (event in activeEvents) {
            if (event.isApplied) continue
            val allAlarms = eventDao.getAlarmsForEvent(event.id)
            val stage1And2 = allAlarms.filter { it.stage == 1 || it.stage == 2 }
            for (old in stage1And2) {
                AlarmScheduler.cancelAlarm(context, event.id, old.id, old.stage)
            }
            // Remove only stage 1 & 2, preserve custom stage 3 alarms
            val customAlarms = allAlarms.filter { it.stage == 3 }
            eventDao.deleteAlarmsForEvent(event.id)
            for (custom in customAlarms) {
                eventDao.insertAlarm(custom)
            }
            scheduleDefaultStageAlarms(event, stage1Minutes, stage2Minutes)
        }
    }

    suspend fun dismissAllCutoffAlarmsForEvent(eventId: String) {
        val alarms = eventDao.getAlarmsForEvent(eventId)
        for (alarm in alarms) {
            AlarmScheduler.cancelAlarm(context, eventId, alarm.id, alarm.stage)
        }
        eventDao.dismissAlarmsForEvent(eventId)
    }

    suspend fun dismissSingleAlarm(eventId: String, alarmId: String, stage: Int) {
        AlarmScheduler.cancelAlarm(context, eventId, alarmId, stage)
        if (alarmId.isNotBlank()) {
            eventDao.dismissAlarm(alarmId)
        }
    }

    suspend fun deleteEvent(id: String) {
        val alarms = eventDao.getAlarmsForEvent(id)
        AlarmScheduler.cancelCutoffAlarms(context, id, alarms)
        eventDao.deleteAlarmsForEvent(id)
        eventDao.deleteEventById(id)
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

    suspend fun saveEventAndScheduleAlarms(
        event: EventEntity,
        stage1Minutes: Int? = null,
        stage2Minutes: Int? = null
    ): List<EventEntity> {
        val (configured1, configured2) = getConfiguredAlarmOffsets()
        val s1 = stage1Minutes ?: configured1
        val s2 = stage2Minutes ?: configured2
        val existing = eventDao.getEventById(event.id)
        val mergedEvent = if (existing != null) {
            event.copy(
                isApplied = existing.isApplied,
                appliedAtMillis = existing.appliedAtMillis,
                notes = existing.notes ?: event.notes,
                createdAt = existing.createdAt
            )
        } else {
            event
        }
        val clashes = checkClashes(mergedEvent.deadlineTimestamp, mergedEvent.id)
        eventDao.insertEvent(mergedEvent)
        if (!mergedEvent.isApplied) {
            scheduleDefaultStageAlarms(mergedEvent, s1, s2)
        }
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
                    timezone = TimeZone.getDefault().id,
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
