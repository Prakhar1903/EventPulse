package com.eventpulse.app.ui.schedule

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.eventpulse.app.data.local.CustomAlarmEntity
import com.eventpulse.app.data.local.EventEntity
import com.eventpulse.app.data.local.PlacementStage
import com.eventpulse.app.data.local.StudentProfile
import com.eventpulse.app.data.local.StudentProfilePrefs
import com.eventpulse.app.data.repository.EventRepository
import com.eventpulse.app.util.ScheduleSortOption
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class ScheduleViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    private val repository: EventRepository
) : ViewModel() {

    private val prefs = context.getSharedPreferences("eventpulse_settings", Context.MODE_PRIVATE)
    private var lastDeletedSnapshot: EventRepository.DeletedEventSnapshot? = null

    init {
        viewModelScope.launch {
            repository.removeDuplicateEvents()
            repository.autoArchiveExpiredEvents()
        }
    }

    private val _stage1OffsetMinutes = MutableStateFlow(prefs.getInt("stage1_offset", 120))
    val stage1OffsetMinutes: StateFlow<Int> = _stage1OffsetMinutes.asStateFlow()

    private val _stage2OffsetMinutes = MutableStateFlow(prefs.getInt("stage2_offset", 60))
    val stage2OffsetMinutes: StateFlow<Int> = _stage2OffsetMinutes.asStateFlow()

    private val _studentProfile = MutableStateFlow(StudentProfilePrefs.load(context))
    val studentProfile: StateFlow<StudentProfile> = _studentProfile.asStateFlow()

    private val _sortOption = MutableStateFlow(
        try {
            ScheduleSortOption.valueOf(
                prefs.getString("schedule_sort_order", ScheduleSortOption.SOONEST.name) ?: ScheduleSortOption.SOONEST.name
            )
        } catch (_: Exception) {
            ScheduleSortOption.SOONEST
        }
    )
    val sortOption: StateFlow<ScheduleSortOption> = _sortOption.asStateFlow()

    fun setSortOption(option: ScheduleSortOption) {
        prefs.edit().putString("schedule_sort_order", option.name).apply()
        _sortOption.value = option
    }

    fun refreshOffsets() {
        _stage1OffsetMinutes.value = prefs.getInt("stage1_offset", 120)
        _stage2OffsetMinutes.value = prefs.getInt("stage2_offset", 60)
        _studentProfile.value = StudentProfilePrefs.load(context)
        autoArchiveExpired()
    }

    fun autoArchiveExpired() {
        viewModelScope.launch {
            repository.autoArchiveExpiredEvents()
        }
    }

    val upcomingEvents: StateFlow<List<EventEntity>> = repository.getUpcomingEvents()
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = emptyList()
        )

    val archivedEvents: StateFlow<List<EventEntity>> = repository.getArchivedEvents()
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = emptyList()
        )

    val customAlarmsByEvent: StateFlow<Map<String, CustomAlarmEntity>> = repository.getCustomAlarmsFlow()
        .map { alarms ->
            alarms.associateBy { it.eventId }
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = emptyMap()
        )

    fun markAsApplied(eventId: String, applied: Boolean) {
        viewModelScope.launch {
            repository.markAsApplied(
                eventId = eventId,
                applied = applied,
                stage1Minutes = _stage1OffsetMinutes.value,
                stage2Minutes = _stage2OffsetMinutes.value
            )
        }
    }

    fun updatePlacementStage(eventId: String, stage: PlacementStage) {
        viewModelScope.launch {
            repository.updatePlacementStage(
                eventId = eventId,
                stage = stage,
                stage1Minutes = _stage1OffsetMinutes.value,
                stage2Minutes = _stage2OffsetMinutes.value
            )
        }
    }

    fun cyclePlacementStage(event: EventEntity, isDrive: Boolean) {
        val current = PlacementStage.fromKey(event.pipelineStage, event.isApplied)
        val next = if (isDrive) {
            current.nextStage()
        } else {
            if (current.isTrackedActiveSubmission) PlacementStage.SAVED else PlacementStage.APPLIED
        }
        updatePlacementStage(event.id, next)
    }

    fun deleteEvent(eventId: String) {
        viewModelScope.launch {
            repository.deleteEventWithSnapshot(eventId)?.let { snapshot ->
                lastDeletedSnapshot = snapshot
            }
        }
    }

    fun deleteEventWithUndo(eventId: String, onDeleted: (String) -> Unit) {
        viewModelScope.launch {
            val snapshot = repository.deleteEventWithSnapshot(eventId) ?: return@launch
            lastDeletedSnapshot = snapshot
            onDeleted(snapshot.event.title)
        }
    }

    fun undoLastDelete() {
        val snapshot = lastDeletedSnapshot ?: return
        lastDeletedSnapshot = null
        viewModelScope.launch {
            repository.restoreDeletedEvent(
                snapshot = snapshot,
                stage1Minutes = _stage1OffsetMinutes.value,
                stage2Minutes = _stage2OffsetMinutes.value
            )
        }
    }

    fun archiveEventWithUndo(event: EventEntity, onArchived: (String) -> Unit) {
        viewModelScope.launch {
            if (repository.archiveEvent(event.id)) {
                onArchived(event.title)
            }
        }
    }

    fun unarchiveEvent(eventId: String) {
        viewModelScope.launch {
            repository.unarchiveEvent(
                eventId = eventId,
                stage1Minutes = _stage1OffsetMinutes.value,
                stage2Minutes = _stage2OffsetMinutes.value
            )
        }
    }

    fun updateNotes(eventId: String, notes: String?) {
        viewModelScope.launch {
            repository.updateEventNotes(eventId, notes)
        }
    }

    fun scheduleCustomAlarm(event: EventEntity, triggerTimestamp: Long, label: String = "CUSTOM REMINDER") {
        viewModelScope.launch {
            repository.scheduleCustomAlarm(event, triggerTimestamp, label)
        }
    }
}
