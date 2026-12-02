package com.eventpulse.app.data.repository

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.util.Base64
import com.eventpulse.app.alarm.AlarmScheduler
import com.eventpulse.app.capture.DeadlineParser
import com.eventpulse.app.capture.OfflineAiExtractionWorker
import com.eventpulse.app.data.local.CustomAlarmEntity
import com.eventpulse.app.data.local.EventDao
import com.eventpulse.app.data.local.EventEntity
import com.eventpulse.app.data.local.MonitoredAppDao
import com.eventpulse.app.data.local.MonitoredAppEntity
import com.eventpulse.app.data.local.PlacementStage
import com.eventpulse.app.data.local.StudentProfilePrefs
import com.eventpulse.app.data.remote.DiscoverEventDto
import com.eventpulse.app.data.remote.EventPulseApiService
import com.eventpulse.app.data.remote.ExtractRequest
import com.eventpulse.app.data.remote.ExtractedEventDto
import com.eventpulse.app.data.remote.FeedbackRequest
import com.eventpulse.app.util.BackupRestoreSummary
import com.eventpulse.app.util.DateTimeUtils
import com.eventpulse.app.util.EventBackupSerializer
import com.eventpulse.app.util.EventDeduplicator
import com.eventpulse.app.util.EventPulseBackup
import com.eventpulse.app.widget.NextDeadlineWidgetProvider
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.io.File
import java.io.IOException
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
) : CaptureRepository {

    data class DeletedEventSnapshot(
        val event: EventEntity,
        val alarms: List<CustomAlarmEntity>
    )

    enum class OfflineQueueResult {
        COMPLETED,
        RETRY_LATER
    }

    private val upsertMutex = Mutex()

    fun getUpcomingEvents(): Flow<List<EventEntity>> {
        return eventDao.getActiveUpcomingEvents(System.currentTimeMillis())
    }

    fun getArchivedEvents(): Flow<List<EventEntity>> {
        return eventDao.getArchivedEvents(System.currentTimeMillis())
    }

    suspend fun autoArchiveExpiredEvents(now: Long = System.currentTimeMillis()): Int {
        val archivedCount = eventDao.archivePastDeadlineEvents(now)
        if (archivedCount > 0) {
            NextDeadlineWidgetProvider.refreshAll(context)
        }
        return archivedCount
    }

    suspend fun deleteEvent(id: String) {
        deleteEventWithSnapshot(id)
    }

    suspend fun deleteEventWithSnapshot(id: String): DeletedEventSnapshot? {
        val existing = eventDao.getEventById(id) ?: return null
        val alarms = eventDao.getAlarmsForEvent(id)
        AlarmScheduler.cancelCutoffAlarms(context, id, alarms)
        eventDao.deleteAlarmsForEvent(id)
        eventDao.deleteEventById(id)
        deletePendingScanFile(existing.pendingImagePath)
        NextDeadlineWidgetProvider.refreshAll(context)
        return DeletedEventSnapshot(existing, alarms)
    }

    suspend fun restoreDeletedEvent(
        snapshot: DeletedEventSnapshot,
        stage1Minutes: Int = 120,
        stage2Minutes: Int = 60
    ) {
        val now = System.currentTimeMillis()
        eventDao.insertEvent(snapshot.event)
        if (snapshot.event.status == "scheduled" && !snapshot.event.isApplied) {
            val futureAlarms = snapshot.alarms.filter { it.triggerTimestamp > now && !it.isDismissed }
            if (futureAlarms.isNotEmpty()) {
                eventDao.insertAlarms(futureAlarms)
                futureAlarms.forEach { alarm ->
                    AlarmScheduler.scheduleAlarm(context, snapshot.event, alarm)
                }
            } else if (snapshot.event.deadlineTimestamp > now) {
                scheduleDefaultStageAlarms(snapshot.event, stage1Minutes, stage2Minutes)
            }
        }
        NextDeadlineWidgetProvider.refreshAll(context)
    }

    suspend fun archiveEvent(eventId: String): Boolean {
        val existing = eventDao.getEventById(eventId) ?: return false
        if (existing.status == "archived") return false
        val alarms = eventDao.getAlarmsForEvent(eventId)
        AlarmScheduler.cancelCutoffAlarms(context, eventId, alarms)
        eventDao.deleteAlarmsForEvent(eventId)
        eventDao.updateEventStatus(eventId, "archived")
        NextDeadlineWidgetProvider.refreshAll(context)
        return true
    }

    suspend fun unarchiveEvent(
        eventId: String,
        stage1Minutes: Int = 120,
        stage2Minutes: Int = 60
    ) {
        val existing = eventDao.getEventById(eventId) ?: return
        eventDao.updateEventStatus(eventId, "scheduled")
        if (!existing.isApplied && existing.deadlineTimestamp > System.currentTimeMillis()) {
            scheduleDefaultStageAlarms(existing.copy(status = "scheduled"), stage1Minutes, stage2Minutes)
        }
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
        val targetStage = if (applied) PlacementStage.APPLIED else PlacementStage.SAVED
        updatePlacementStage(eventId, targetStage, stage1Minutes, stage2Minutes)
    }

    suspend fun updatePlacementStage(
        eventId: String,
        stage: PlacementStage,
        stage1Minutes: Int = 120,
        stage2Minutes: Int = 60
    ) {
        val existing = eventDao.getEventById(eventId) ?: return
        val shouldSilenceAlarms = stage.isTrackedActiveSubmission
        val appliedAt = if (shouldSilenceAlarms) {
            existing.appliedAtMillis ?: System.currentTimeMillis()
        } else {
            null
        }

        if (shouldSilenceAlarms) {
            val alarms = eventDao.getAlarmsForEvent(eventId)
            AlarmScheduler.cancelCutoffAlarms(context, eventId, alarms)
            eventDao.deleteAlarmsForEvent(eventId)
            eventDao.updatePipelineAndAppliedStatus(eventId, true, appliedAt, stage.storageKey)
        } else {
            eventDao.updatePipelineAndAppliedStatus(eventId, false, null, stage.storageKey)
            if (existing.status == "scheduled" && existing.deadlineTimestamp > System.currentTimeMillis()) {
                scheduleDefaultStageAlarms(
                    existing.copy(isApplied = false, pipelineStage = stage.storageKey),
                    stage1Minutes,
                    stage2Minutes
                )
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

    override suspend fun checkClashes(targetDeadlineMillis: Long, excludeEventId: String): List<EventEntity> {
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

    override suspend fun saveEventAndScheduleAlarms(
        event: EventEntity,
        stage1Minutes: Int,
        stage2Minutes: Int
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

    override suspend fun extractFromText(
        rawText: String,
        sourceType: String,
        imageBase64: String?,
        imageMimeType: String?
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

    override suspend fun submitAiFeedback(
        eventId: String?,
        rawSnippet: String,
        reportedIssue: String,
        extractedData: Map<String, Any?>,
        userCorrections: Map<String, Any?>?,
        comments: String?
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

    override fun isNetworkConnected(): Boolean {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            ?: return false
        val network = cm.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(network) ?: return false
        return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
            caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
    }

    override suspend fun queueOfflineScanDraft(
        rawText: String,
        sourceType: String,
        qrUrl: String?,
        imageBase64: String?
    ): EventEntity {
        val eventId = UUID.randomUUID().toString()
        val savedImagePath = persistPendingScanImage(eventId, imageBase64)
        val parsed = DeadlineParser.parse(rawText.take(80), rawText)
        val draftTitle = parsed?.title?.takeIf { it.isNotBlank() }
            ?: rawText.lineSequence().map { it.trim() }.firstOrNull { it.length >= 4 }?.take(72)
            ?: if (sourceType == "poster") "Scanned Notice (Pending AI)" else "Draft Notice (Pending AI)"
        val deadlineMillis = parsed?.deadlineMillis
            ?: (System.currentTimeMillis() + 48 * 3600_000L)

        val draft = EventEntity(
            id = eventId,
            title = draftTitle,
            organizer = parsed?.organizer ?: "Queued OCR Draft",
            eventType = parsed?.category?.lowercase() ?: "other",
            deadlineTimestamp = deadlineMillis,
            deadlineFormatted = DateTimeUtils.formatDeadlineDisplay(deadlineMillis),
            registrationDeadlineIso = Instant.ofEpochMilli(deadlineMillis).toString(),
            applyUrl = parsed?.applyUrl ?: qrUrl,
            packageInfo = parsed?.packageInfo?.ifEmpty { null },
            description = rawText.take(220).ifBlank { "Poster captured offline — awaiting Gemini extraction." },
            rawSnippet = rawText.ifBlank { qrUrl?.let { "Notice QR Code: $it" } ?: "Poster image" },
            tags = listOfNotNull(parsed?.category, "Offline Draft").joinToString(","),
            isEventOrDeadline = true,
            status = "scheduled",
            confidence = parsed?.let { 0.65f } ?: 0.35f,
            extractedVia = "offline_ocr_queued",
            isPendingAi = true,
            pendingImagePath = savedImagePath,
            pendingSourceType = sourceType
        )
        eventDao.insertEvent(draft)
        OfflineAiExtractionWorker.enqueue(context)
        NextDeadlineWidgetProvider.refreshAll(context)
        return draft
    }

    suspend fun processPendingOfflineAiScans(): OfflineQueueResult = upsertMutex.withLock {
        val pending = eventDao.getPendingAiEvents()
        if (pending.isEmpty()) return@withLock OfflineQueueResult.COMPLETED
        if (!isNetworkConnected()) return@withLock OfflineQueueResult.RETRY_LATER

        var shouldRetry = false
        for (draft in pending) {
            val imageBase64 = OfflineAiExtractionWorker.encodeImageFileToBase64(draft.pendingImagePath)
            val result = extractFromText(
                rawText = draft.rawSnippet.orEmpty(),
                sourceType = draft.pendingSourceType ?: "poster",
                imageBase64 = imageBase64,
                imageMimeType = if (imageBase64 != null) "image/jpeg" else null
            )

            if (result.isSuccess) {
                val extracted = result.getOrThrow()
                val newDeadlineMillis = runCatching {
                    Instant.parse(extracted.registrationDeadlineIso).toEpochMilli()
                }.getOrDefault(draft.deadlineTimestamp)

                val upgraded = draft.copy(
                    title = extracted.title.ifBlank { draft.title },
                    organizer = extracted.organizer.ifBlank { draft.organizer },
                    eventType = extracted.category.ifBlank { draft.eventType },
                    deadlineTimestamp = newDeadlineMillis,
                    deadlineFormatted = DateTimeUtils.formatDeadlineDisplay(newDeadlineMillis),
                    registrationDeadlineIso = extracted.registrationDeadlineIso,
                    eventStartIso = extracted.eventStartIso ?: draft.eventStartIso,
                    eventEndIso = extracted.eventEndIso ?: draft.eventEndIso,
                    venue = extracted.venue ?: draft.venue,
                    applyUrl = extracted.applyUrl ?: draft.applyUrl,
                    eligibility = extracted.eligibility ?: draft.eligibility,
                    packageInfo = extracted.packageInfo ?: draft.packageInfo,
                    tags = extracted.tags.takeIf { it.isNotEmpty() }?.joinToString(",") ?: draft.tags,
                    isEventOrDeadline = extracted.isEventOrDeadline,
                    confidence = maxOf(draft.confidence, extracted.confidence),
                    extractedVia = extracted.extractedVia,
                    isPendingAi = false,
                    pendingImagePath = null,
                    pendingSourceType = null
                )
                deletePendingScanFile(draft.pendingImagePath)
                updateEventAndReschedule(
                    updatedEvent = upgraded,
                    deadlineChanged = upgraded.deadlineTimestamp != draft.deadlineTimestamp
                )
            } else {
                val err = result.exceptionOrNull()
                if (err is IOException || !isNetworkConnected()) {
                    shouldRetry = true
                } else {
                    // Permanent API/parse rejection: clear pending spinner so user can review draft manually
                    deletePendingScanFile(draft.pendingImagePath)
                    eventDao.updateEvent(
                        draft.copy(
                            isPendingAi = false,
                            pendingImagePath = null,
                            pendingSourceType = null
                        )
                    )
                }
            }
        }
        NextDeadlineWidgetProvider.refreshAll(context)
        return@withLock if (shouldRetry) OfflineQueueResult.RETRY_LATER else OfflineQueueResult.COMPLETED
    }

    suspend fun exportBackupJson(): String {
        val events = eventDao.getAllEventsList()
        val alarms = eventDao.getAllAlarmsList()
        val apps = monitoredAppDao.getAllMonitoredAppsList()
        val profile = StudentProfilePrefs.load(context)
        val backup = EventPulseBackup(
            events = events,
            customAlarms = alarms,
            monitoredApps = apps,
            studentProfile = profile
        )
        return EventBackupSerializer.toJson(backup)
    }

    suspend fun importBackupJson(
        rawJson: String,
        stage1Minutes: Int = 120,
        stage2Minutes: Int = 60
    ): BackupRestoreSummary {
        val backup = EventBackupSerializer.fromJson(rawJson)
        val now = System.currentTimeMillis()
        var alarmsRestored = 0

        for (event in backup.events) {
            eventDao.insertEvent(event)
            val eventAlarms = backup.customAlarms.filter { it.eventId == event.id && !it.isDismissed && it.triggerTimestamp > now }
            if (event.status == "scheduled" && !event.isApplied) {
                if (eventAlarms.isNotEmpty()) {
                    eventDao.insertAlarms(eventAlarms)
                    eventAlarms.forEach { alarm ->
                        AlarmScheduler.scheduleAlarm(context, event, alarm)
                        alarmsRestored++
                    }
                } else if (event.deadlineTimestamp > now) {
                    scheduleDefaultStageAlarms(event, stage1Minutes, stage2Minutes)
                }
            }
        }

        for (app in backup.monitoredApps) {
            monitoredAppDao.insertApp(app)
        }

        val profileRestored = backup.studentProfile?.let { profile ->
            StudentProfilePrefs.save(context, profile)
            true
        } ?: false

        NextDeadlineWidgetProvider.refreshAll(context)
        return BackupRestoreSummary(
            eventsRestored = backup.events.size,
            alarmsRestored = alarmsRestored,
            monitoredAppsRestored = backup.monitoredApps.size,
            profileRestored = profileRestored
        )
    }

    private fun persistPendingScanImage(eventId: String, imageBase64: String?): String? {
        if (imageBase64.isNullOrBlank()) return null
        return runCatching {
            val dir = File(context.filesDir, "pending_scans").apply { mkdirs() }
            val outFile = File(dir, "$eventId.jpg")
            outFile.writeBytes(Base64.decode(imageBase64, Base64.DEFAULT))
            outFile.absolutePath
        }.getOrNull()
    }

    private fun deletePendingScanFile(path: String?) {
        if (path.isNullOrBlank()) return
        runCatching { File(path).delete() }
    }
}
