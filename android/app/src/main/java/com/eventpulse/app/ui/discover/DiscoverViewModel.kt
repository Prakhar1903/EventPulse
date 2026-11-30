package com.eventpulse.app.ui.discover

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.eventpulse.app.data.local.EventEntity
import com.eventpulse.app.data.remote.DiscoverEventDto
import com.eventpulse.app.data.repository.EventRepository
import com.eventpulse.app.util.DateTimeUtils
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.util.UUID
import javax.inject.Inject

sealed class DiscoverUiState {
    object Loading : DiscoverUiState()
    data class Success(val events: List<DiscoverEventDto>) : DiscoverUiState()
    data class Error(val message: String) : DiscoverUiState()
}

@HiltViewModel
class DiscoverViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    private val repository: EventRepository
) : ViewModel() {

    private val prefs = context.getSharedPreferences("eventpulse_discover", Context.MODE_PRIVATE)

    private val _uiState = MutableStateFlow<DiscoverUiState>(DiscoverUiState.Loading)
    val uiState: StateFlow<DiscoverUiState> = _uiState.asStateFlow()

    private val _selectedTags = MutableStateFlow<Set<String>>(
        prefs.getStringSet("selected_interest_tags", setOf("AI/ML", "Web Dev", "Cloud")) ?: emptySet()
    )
    val selectedTags: StateFlow<Set<String>> = _selectedTags.asStateFlow()

    private val _selectedCategory = MutableStateFlow<String?>(null)

    val trackedEventIds: StateFlow<Set<String>> = repository.getAllEvents()
        .map { events -> events.map { it.id }.toSet() }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = emptySet()
        )

    init {
        loadEvents()
    }

    fun toggleTag(tag: String) {
        val current = _selectedTags.value.toMutableSet()
        if (current.contains(tag)) {
            current.remove(tag)
        } else {
            current.add(tag)
        }
        _selectedTags.value = current
        prefs.edit().putStringSet("selected_interest_tags", current).apply()
        loadEvents(_selectedCategory.value)
    }

    fun loadEvents(category: String? = _selectedCategory.value) {
        _selectedCategory.value = category
        viewModelScope.launch {
            _uiState.value = DiscoverUiState.Loading
            val tagsParam = if (_selectedTags.value.isNotEmpty()) _selectedTags.value.joinToString(",") else null
            val result = repository.fetchDiscoverEvents(tags = tagsParam, category = category)
            if (result.isSuccess) {
                _uiState.value = DiscoverUiState.Success(result.getOrThrow())
            } else {
                _uiState.value = DiscoverUiState.Error(result.exceptionOrNull()?.localizedMessage ?: "Failed to load events")
            }
        }
    }

    fun addDiscoverEventToSchedule(item: DiscoverEventDto) {
        viewModelScope.launch {
            val deadlineMillis = DateTimeUtils.parseIsoToEpochMillis(item.registrationDeadlineIso)
                ?: (System.currentTimeMillis() + 7 * 24 * 3600 * 1000L)

            val entity = EventEntity(
                id = item.id.ifEmpty { UUID.randomUUID().toString() },
                title = item.title,
                organizer = item.organizer,
                eventType = item.category,
                deadlineTimestamp = deadlineMillis,
                deadlineFormatted = DateTimeUtils.formatDeadlineDisplay(deadlineMillis),
                registrationDeadlineIso = item.registrationDeadlineIso,
                eventStartIso = item.eventStartIso,
                eventEndIso = null,
                venue = item.venue,
                applyUrl = item.applyUrl,
                eligibility = null,
                packageInfo = null,
                description = item.description,
                rawSnippet = item.description,
                tags = item.tags.joinToString(","),
                isEventOrDeadline = true,
                status = "scheduled",
                confidence = 1.0f,
                extractedVia = "discover_curated"
            )
            repository.saveEventAndScheduleAlarms(entity)
        }
    }
}
