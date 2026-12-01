package com.eventpulse.app.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

@Dao
interface EventDao {
    @Upsert
    suspend fun insertEvent(event: EventEntity)

    @Update
    suspend fun updateEvent(event: EventEntity)

    @Query("SELECT * FROM events ORDER BY deadlineTimestamp ASC")
    fun getAllEvents(): Flow<List<EventEntity>>

    @Query("SELECT * FROM events ORDER BY deadlineTimestamp ASC")
    suspend fun getAllEventsList(): List<EventEntity>

    @Query("SELECT * FROM events WHERE status = 'scheduled' AND (deadlineTimestamp > :now OR isPendingAi = 1) ORDER BY deadlineTimestamp ASC")
    fun getActiveUpcomingEvents(now: Long): Flow<List<EventEntity>>

    @Query("SELECT * FROM events WHERE status = 'scheduled' AND (deadlineTimestamp > :now OR isPendingAi = 1) ORDER BY deadlineTimestamp ASC")
    suspend fun getActiveUpcomingEventsList(now: Long): List<EventEntity>

    @Query("SELECT * FROM events WHERE status = 'archived' OR (status = 'scheduled' AND isPendingAi = 0 AND deadlineTimestamp <= :now) ORDER BY deadlineTimestamp DESC")
    fun getArchivedEvents(now: Long): Flow<List<EventEntity>>

    @Query("UPDATE events SET status = 'archived' WHERE status = 'scheduled' AND isPendingAi = 0 AND deadlineTimestamp <= :now")
    suspend fun archivePastDeadlineEvents(now: Long): Int

    @Query("UPDATE events SET status = :status WHERE id = :eventId")
    suspend fun updateEventStatus(eventId: String, status: String)

    @Query("SELECT * FROM events WHERE isPendingAi = 1 ORDER BY createdAt ASC")
    suspend fun getPendingAiEvents(): List<EventEntity>

    @Query("SELECT * FROM events WHERE id = :id LIMIT 1")
    suspend fun getEventById(id: String): EventEntity?

    @Query("UPDATE events SET isApplied = :applied, appliedAtMillis = :appliedAt, pipelineStage = :pipelineStage WHERE id = :eventId")
    suspend fun updatePipelineAndAppliedStatus(
        eventId: String,
        applied: Boolean,
        appliedAt: Long?,
        pipelineStage: String
    )

    @Query("UPDATE events SET notes = :notes WHERE id = :eventId")
    suspend fun updateNotes(eventId: String, notes: String?)

    @Query("DELETE FROM events WHERE id = :id")
    suspend fun deleteEventById(id: String)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAlarms(alarms: List<CustomAlarmEntity>)

    @Query("SELECT * FROM custom_alarms")
    suspend fun getAllAlarmsList(): List<CustomAlarmEntity>

    /**
     * Automatic schedule clash detection query:
     * Finds existing events that overlap within a time buffer window (e.g. within 60 minutes)
     */
    @Query("""
        SELECT * FROM events 
        WHERE id != :excludeId 
        AND status = 'scheduled' 
        AND deadlineTimestamp BETWEEN :windowStart AND :windowEnd
    """)
    suspend fun findClashingEvents(windowStart: Long, windowEnd: Long, excludeId: String = ""): List<EventEntity>

    // Alarms
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAlarm(alarm: CustomAlarmEntity)

    @Query("SELECT * FROM custom_alarms WHERE eventId = :eventId")
    suspend fun getAlarmsForEvent(eventId: String): List<CustomAlarmEntity>

    @Query("SELECT * FROM custom_alarms WHERE stage = 3 AND isDismissed = 0 ORDER BY triggerTimestamp ASC")
    fun getAllCustomAlarms(): Flow<List<CustomAlarmEntity>>

    @Query("DELETE FROM custom_alarms WHERE eventId = :eventId AND stage = 3")
    suspend fun deleteCustomAlarmsForEvent(eventId: String)

    @Query("DELETE FROM custom_alarms WHERE eventId = :eventId")
    suspend fun deleteAlarmsForEvent(eventId: String)

    @Query("UPDATE custom_alarms SET isDismissed = 1 WHERE id = :alarmId")
    suspend fun dismissAlarm(alarmId: String)
}

@Dao
interface MonitoredAppDao {
    @Query("SELECT * FROM monitored_apps")
    fun getAllMonitoredApps(): Flow<List<MonitoredAppEntity>>

    @Query("SELECT * FROM monitored_apps")
    suspend fun getAllMonitoredAppsList(): List<MonitoredAppEntity>

    @Query("SELECT * FROM monitored_apps WHERE isEnabled = 1")
    suspend fun getEnabledApps(): List<MonitoredAppEntity>

    @Query("SELECT COUNT(*) > 0 FROM monitored_apps WHERE packageName = :packageName AND isEnabled = 1")
    suspend fun isPackageMonitored(packageName: String): Boolean

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertApp(app: MonitoredAppEntity)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertAll(apps: List<MonitoredAppEntity>)

    @Query("DELETE FROM monitored_apps WHERE packageName = :packageName")
    suspend fun deleteApp(packageName: String)
}
