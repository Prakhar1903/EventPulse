package com.eventpulse.app.ui.schedule

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.CalendarContract
import android.widget.Toast
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ListAlt
import androidx.compose.material.icons.outlined.AlarmAdd
import androidx.compose.material.icons.outlined.Archive
import androidx.compose.material.icons.outlined.BusinessCenter
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.EmojiEvents
import androidx.compose.material.icons.outlined.Event
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.Explore
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.LocationOn
import androidx.compose.material.icons.outlined.NotificationsOff
import androidx.compose.material.icons.outlined.OpenInBrowser
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.School
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.Today
import androidx.compose.material.icons.outlined.Unarchive
import androidx.compose.material.icons.outlined.VerifiedUser
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.eventpulse.app.data.local.CustomAlarmEntity
import com.eventpulse.app.data.local.EventEntity
import com.eventpulse.app.data.local.PlacementStage
import com.eventpulse.app.data.local.StudentProfile
import com.eventpulse.app.ui.components.ClockPickerDialog
import com.eventpulse.app.ui.theme.LocalDarkTheme
import com.eventpulse.app.ui.theme.SemanticPillColors
import com.eventpulse.app.ui.theme.UrgencyCritical
import com.eventpulse.app.ui.theme.UrgencySafe
import com.eventpulse.app.ui.theme.UrgencyWarning
import com.eventpulse.app.util.DateTimeUtils
import com.eventpulse.app.util.EligibilityMatcher
import com.eventpulse.app.util.EligibilityVerdict
import com.eventpulse.app.util.ScheduleSortOption
import com.eventpulse.app.util.ScheduleSortUtils
import com.eventpulse.app.util.ShareUtils
import kotlinx.coroutines.delay
import java.util.Calendar
import java.util.Locale
import java.util.concurrent.TimeUnit

enum class ScheduleSection(val label: String, val icon: ImageVector) {
    DRIVES("Drives", Icons.Outlined.BusinessCenter),
    EVENTS("Events", Icons.Outlined.EmojiEvents),
    ALL("All", Icons.AutoMirrored.Filled.ListAlt),
    ARCHIVED("Archived", Icons.Outlined.Archive)
}

enum class DateFilterMode {
    TODAY,
    TOMORROW,
    THIS_WEEK,
    SPECIFIC_DATE,
    ALL_DATES
}

fun isPlacementDrive(event: EventEntity): Boolean {
    val type = event.eventType.lowercase()
    val isExplicitTechEvent = type in listOf("workshop", "hackathon", "contest", "competition", "webinar", "meetup", "seminar", "club_activity")
    if (isExplicitTechEvent) return false

    val titleLower = event.title.lowercase()
    val hasDriveKeywordInTitle = Regex("""\b(?:registered\s+drive|campus\s+drive|placement\s+drive|drive|internships?|placement|recruitment|hiring)\b""")
        .containsMatchIn(titleLower)

    return type in listOf("placement", "career_fair", "job", "internship", "campus_drive") ||
        hasDriveKeywordInTitle ||
        event.tags?.contains("Placement", ignoreCase = true) == true ||
        event.tags?.contains("Drive", ignoreCase = true) == true ||
        event.tags?.contains("Internship", ignoreCase = true) == true ||
        event.tags?.contains("Recruitment", ignoreCase = true) == true ||
        !event.packageInfo.isNullOrBlank()
}

fun isSameDay(t1: Long, t2: Long): Boolean = DateTimeUtils.isSameDay(t1, t2)
fun isToday(timestamp: Long): Boolean = DateTimeUtils.isToday(timestamp)
fun isTomorrow(timestamp: Long): Boolean = DateTimeUtils.isTomorrow(timestamp)
fun isThisWeek(timestamp: Long): Boolean = DateTimeUtils.isThisWeek(timestamp)
fun getDayKey(timestamp: Long): String = DateTimeUtils.getDayKey(timestamp)
fun formatAlarmTime(deadlineTimestamp: Long, offsetMinutes: Int): String = DateTimeUtils.formatAlarmTime(deadlineTimestamp, offsetMinutes)

fun getConciseSubtitle(event: EventEntity?): String {
    if (event == null) return "All clear"
    if (event.organizer.isNotBlank()) {
        val org = event.organizer
            .replace("University Recruitment", "")
            .replace("Student Community", "")
            .replace("Campus / Community Organizer", "")
            .replace("Placement Organizer", "")
            .replace("Technologies", "")
            .replace("Systems", "")
            .trim()
        if (org.isNotBlank() && org.length <= 18) return org
    }
    val cleaned = event.title
        .replace(Regex("^(Placement Alert|Academic Notice|Urgent Notice|Update)\\s*:\\s*", RegexOption.IGNORE_CASE), "")
        .substringBefore(" - ")
        .substringBefore(" is ")
        .replace("Campus Drive", "")
        .replace("Technologies", "")
        .replace("2026", "")
        .trim()
    val candidate = cleaned.ifBlank { event.title }
    return if (candidate.length <= 18) candidate else candidate.take(18).substringBeforeLast(" ").ifBlank { candidate.take(18) }
}

private fun resolveCustomAlarmMillis(deadlineTimestamp: Long, hour: Int, minute: Int, now: Long): Long? {
    val calOnDeadline = Calendar.getInstance().apply {
        timeInMillis = deadlineTimestamp
        set(Calendar.HOUR_OF_DAY, hour)
        set(Calendar.MINUTE, minute)
        set(Calendar.SECOND, 0)
        set(Calendar.MILLISECOND, 0)
    }
    if (calOnDeadline.timeInMillis > now) return calOnDeadline.timeInMillis

    val calToday = Calendar.getInstance().apply {
        timeInMillis = now
        set(Calendar.HOUR_OF_DAY, hour)
        set(Calendar.MINUTE, minute)
        set(Calendar.SECOND, 0)
        set(Calendar.MILLISECOND, 0)
    }
    if (calToday.timeInMillis > now && calToday.timeInMillis < deadlineTimestamp) {
        return calToday.timeInMillis
    }
    calToday.add(Calendar.DAY_OF_YEAR, 1)
    return if (calToday.timeInMillis > now && calToday.timeInMillis <= deadlineTimestamp) {
        calToday.timeInMillis
    } else {
        null
    }
}

private fun shareDeadlineSummary(context: Context, item: EventEntity) {
    val shareIntent = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_TEXT, ShareUtils.buildSummaryText(item))
    }
    context.startActivity(Intent.createChooser(shareIntent, "Share Deadline"))
}

@Composable
fun ScheduleScreen(
    viewModel: ScheduleViewModel,
    modifier: Modifier = Modifier,
    initialDetailEventId: String? = null,
    onConsumeInitialDetailEvent: () -> Unit = {},
    onNavigateToCapture: () -> Unit = {},
    onNavigateToDiscover: () -> Unit = {},
    onShowActionSnackbar: (message: String, actionLabel: String, onAction: () -> Unit) -> Unit = { _, _, _ -> }
) {
    val context = LocalContext.current
    LaunchedEffect(Unit) {
        viewModel.refreshOffsets()
    }

    // Live animated countdown ticker updating every 30s + auto-archiving expired cutoffs
    var nowMillis by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(30_000L)
            nowMillis = System.currentTimeMillis()
            viewModel.autoArchiveExpired()
        }
    }

    val events by viewModel.upcomingEvents.collectAsState()
    val archivedEvents by viewModel.archivedEvents.collectAsState()
    val stage1OffsetMinutes by viewModel.stage1OffsetMinutes.collectAsState()
    val stage2OffsetMinutes by viewModel.stage2OffsetMinutes.collectAsState()
    val studentProfile by viewModel.studentProfile.collectAsState()
    val sortOption by viewModel.sortOption.collectAsState()
    val customAlarmsByEvent by viewModel.customAlarmsByEvent.collectAsState()

    val drivesList = remember(events) { events.filter { isPlacementDrive(it) } }
    val eventsList = remember(events) { events.filter { !isPlacementDrive(it) } }

    var selectedSection by remember { mutableStateOf(ScheduleSection.DRIVES) }
    var selectedDateFilter by remember { mutableStateOf(DateFilterMode.TODAY) }
    var selectedSpecificDateKey by remember { mutableStateOf<String?>(null) }

    var selectedDetailEventId by remember { mutableStateOf<String?>(null) }
    var clockPickerTargetItem by remember { mutableStateOf<EventEntity?>(null) }

    LaunchedEffect(initialDetailEventId) {
        if (initialDetailEventId != null) {
            selectedDetailEventId = initialDetailEventId
            onConsumeInitialDetailEvent()
        }
    }

    val sectionPool = when (selectedSection) {
        ScheduleSection.DRIVES -> drivesList
        ScheduleSection.EVENTS -> eventsList
        ScheduleSection.ALL -> events
        ScheduleSection.ARCHIVED -> archivedEvents
    }

    val distinctDays = remember(sectionPool) {
        sectionPool.map { getDayKey(it.deadlineTimestamp) }.distinct()
    }

    val filteredAndSortedItems = remember(selectedSection, sectionPool, selectedDateFilter, selectedSpecificDateKey, sortOption) {
        if (selectedSection == ScheduleSection.ARCHIVED) {
            sectionPool.sortedByDescending { it.deadlineTimestamp }
        } else {
            val filtered = when (selectedDateFilter) {
                DateFilterMode.TODAY -> sectionPool.filter { isToday(it.deadlineTimestamp) }
                DateFilterMode.TOMORROW -> sectionPool.filter { isTomorrow(it.deadlineTimestamp) }
                DateFilterMode.THIS_WEEK -> sectionPool.filter { isThisWeek(it.deadlineTimestamp) }
                DateFilterMode.SPECIFIC_DATE -> {
                    if (selectedSpecificDateKey != null) {
                        sectionPool.filter { getDayKey(it.deadlineTimestamp) == selectedSpecificDateKey }
                    } else {
                        sectionPool
                    }
                }
                DateFilterMode.ALL_DATES -> sectionPool
            }
            ScheduleSortUtils.sortEvents(filtered, sortOption)
        }
    }

    fun triggerDeleteWithUndo(item: EventEntity) {
        viewModel.deleteEventWithUndo(item.id) { deletedTitle ->
            onShowActionSnackbar("Deleted \"$deletedTitle\"", "Undo") {
                viewModel.undoLastDelete()
            }
        }
    }

    fun triggerArchiveWithUndo(item: EventEntity) {
        viewModel.archiveEventWithUndo(item) { archivedTitle ->
            onShowActionSnackbar("Archived \"$archivedTitle\"", "Undo") {
                viewModel.unarchiveEvent(item.id)
            }
        }
    }

    Surface(
        modifier = modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            SectionSegmentedBar(
                selectedSection = selectedSection,
                drivesCount = drivesList.size,
                eventsCount = eventsList.size,
                allCount = events.size,
                archivedCount = archivedEvents.size,
                onSectionSelected = { selectedSection = it }
            )

            if (events.isEmpty() && archivedEvents.isEmpty()) {
                EmptyScheduleState(
                    onNavigateToCapture = onNavigateToCapture,
                    onNavigateToDiscover = onNavigateToDiscover
                )
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 16.dp),
                    contentPadding = PaddingValues(top = 4.dp, bottom = 84.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    if (selectedSection != ScheduleSection.ARCHIVED) {
                        item {
                            SectionStatusStrip(
                                sectionPool = sectionPool,
                                nowMillis = nowMillis,
                                sortOption = sortOption,
                                onSelectSort = { viewModel.setSortOption(it) }
                            )
                        }

                        item {
                            DayFilterRibbon(
                                sectionPool = sectionPool,
                                selectedMode = selectedDateFilter,
                                selectedSpecificKey = selectedSpecificDateKey,
                                distinctDays = distinctDays,
                                onModeSelected = { mode, specificKey ->
                                    selectedDateFilter = mode
                                    selectedSpecificDateKey = specificKey
                                }
                            )
                        }
                    } else {
                        item {
                            Surface(
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(10.dp),
                                color = MaterialTheme.colorScheme.surface,
                                border = BorderStroke(0.8.dp, MaterialTheme.colorScheme.outline)
                            ) {
                                Text(
                                    text = "${archivedEvents.size} archived or past-deadline items · Swipe left to delete",
                                    fontSize = 12.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp)
                                )
                            }
                        }
                    }

                    if (filteredAndSortedItems.isEmpty()) {
                        item {
                            if (selectedSection == ScheduleSection.ARCHIVED) {
                                Surface(
                                    shape = RoundedCornerShape(14.dp),
                                    color = MaterialTheme.colorScheme.surface,
                                    border = BorderStroke(0.8.dp, MaterialTheme.colorScheme.outline),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(top = 12.dp)
                                ) {
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 24.dp, vertical = 28.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Outlined.Archive,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.size(28.dp)
                                        )
                                        Text(
                                            text = "No archived deadlines",
                                            fontSize = 16.sp,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                        Text(
                                            text = "Events whose cutoff has passed move here automatically.",
                                            fontSize = 13.sp,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            textAlign = TextAlign.Center
                                        )
                                    }
                                }
                            } else {
                                NoDrivesForDayCard(
                                    section = selectedSection,
                                    currentFilter = selectedDateFilter,
                                    tomorrowCount = sectionPool.count { isTomorrow(it.deadlineTimestamp) },
                                    totalUpcoming = sectionPool.size,
                                    onSelectTomorrow = {
                                        selectedDateFilter = DateFilterMode.TOMORROW
                                        selectedSpecificDateKey = null
                                    },
                                    onSelectAllDates = {
                                        selectedDateFilter = DateFilterMode.ALL_DATES
                                        selectedSpecificDateKey = null
                                    }
                                )
                            }
                        }
                    } else {
                        items(filteredAndSortedItems, key = { it.id }) { item ->
                            val isDriveItem = isPlacementDrive(item)
                            SwipeableDeadlineCard(
                                item = item,
                                isDrive = isDriveItem,
                                isArchivedView = selectedSection == ScheduleSection.ARCHIVED,
                                nowMillis = nowMillis,
                                stage1OffsetMinutes = stage1OffsetMinutes,
                                stage2OffsetMinutes = stage2OffsetMinutes,
                                customAlarm = customAlarmsByEvent[item.id],
                                studentProfile = studentProfile,
                                onClick = { selectedDetailEventId = item.id },
                                onDelete = { triggerDeleteWithUndo(item) },
                                onArchiveOrRestore = {
                                    if (selectedSection == ScheduleSection.ARCHIVED || item.status == "archived") {
                                        viewModel.unarchiveEvent(item.id)
                                    } else {
                                        triggerArchiveWithUndo(item)
                                    }
                                },
                                onToggleApplied = { viewModel.cyclePlacementStage(item, isDriveItem) },
                                onOpenCustomAlarm = { clockPickerTargetItem = item }
                            )
                        }
                    }
                }
            }
        }
    }

    // Bottom Sheet Event Detail View
    val activeDetailEvent = (events + archivedEvents).find { it.id == selectedDetailEventId }
    if (activeDetailEvent != null) {
        val isDriveDetail = isPlacementDrive(activeDetailEvent)
        EventDetailBottomSheet(
            item = activeDetailEvent,
            isDrive = isDriveDetail,
            nowMillis = nowMillis,
            stage1OffsetMinutes = stage1OffsetMinutes,
            stage2OffsetMinutes = stage2OffsetMinutes,
            customAlarm = customAlarmsByEvent[activeDetailEvent.id],
            studentProfile = studentProfile,
            onDismiss = { selectedDetailEventId = null },
            onToggleApplied = { viewModel.cyclePlacementStage(activeDetailEvent, isDriveDetail) },
            onSelectStage = { stage -> viewModel.updatePlacementStage(activeDetailEvent.id, stage) },
            onOpenCustomAlarmPicker = { clockPickerTargetItem = activeDetailEvent },
            onSaveNotes = { notes -> viewModel.updateNotes(activeDetailEvent.id, notes) },
            onArchiveOrRestore = {
                if (activeDetailEvent.status == "archived" || activeDetailEvent.deadlineTimestamp <= nowMillis) {
                    viewModel.unarchiveEvent(activeDetailEvent.id)
                } else {
                    triggerArchiveWithUndo(activeDetailEvent)
                }
            },
            onDelete = { triggerDeleteWithUndo(activeDetailEvent) }
        )
    }

    // Custom 3rd Alarm Time Picker
    clockPickerTargetItem?.let { target ->
        ClockPickerDialog(
            onDismiss = { clockPickerTargetItem = null },
            onTimeSelected = { hour, minute ->
                clockPickerTargetItem = null
                val triggerMillis = resolveCustomAlarmMillis(
                    deadlineTimestamp = target.deadlineTimestamp,
                    hour = hour,
                    minute = minute,
                    now = System.currentTimeMillis()
                )
                if (triggerMillis != null) {
                    viewModel.scheduleCustomAlarm(target, triggerMillis, "CUSTOM REMINDER")
                    Toast.makeText(
                        context,
                        "Reminder set for ${DateTimeUtils.formatDeadlineDisplay(triggerMillis)}",
                        Toast.LENGTH_SHORT
                    ).show()
                } else {
                    Toast.makeText(context, "Select a future time before cutoff", Toast.LENGTH_SHORT).show()
                }
            }
        )
    }
}

@Composable
fun SectionSegmentedBar(
    selectedSection: ScheduleSection,
    drivesCount: Int,
    eventsCount: Int,
    allCount: Int,
    archivedCount: Int,
    onSectionSelected: (ScheduleSection) -> Unit
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 10.dp),
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceVariant
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(4.dp),
            horizontalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            ScheduleSection.values().forEach { section ->
                val count = when (section) {
                    ScheduleSection.DRIVES -> drivesCount
                    ScheduleSection.EVENTS -> eventsCount
                    ScheduleSection.ALL -> allCount
                    ScheduleSection.ARCHIVED -> archivedCount
                }
                val isSelected = selectedSection == section
                Surface(
                    modifier = Modifier
                        .weight(if (section == ScheduleSection.ARCHIVED) 1.15f else 1f)
                        .clip(RoundedCornerShape(9.dp))
                        .clickable { onSectionSelected(section) },
                    shape = RoundedCornerShape(9.dp),
                    color = if (isSelected) MaterialTheme.colorScheme.surface else Color.Transparent,
                    shadowElevation = if (isSelected) 1.dp else 0.dp
                ) {
                    Row(
                        modifier = Modifier.padding(vertical = 8.dp, horizontal = 3.dp),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "${section.label} ($count)",
                            fontSize = 11.5.sp,
                            fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                            color = if (isSelected) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun SectionStatusStrip(
    sectionPool: List<EventEntity>,
    nowMillis: Long,
    sortOption: ScheduleSortOption,
    onSelectSort: (ScheduleSortOption) -> Unit
) {
    val isDark = LocalDarkTheme.current
    var sortMenuExpanded by remember { mutableStateOf(false) }

    val todayEndingCount = sectionPool.count { isToday(it.deadlineTimestamp) && !it.isApplied }
    val nearestItem = sectionPool.filter { !it.isApplied && it.deadlineTimestamp > nowMillis }.minByOrNull { it.deadlineTimestamp }
        ?: sectionPool.filter { !it.isApplied }.minByOrNull { it.deadlineTimestamp }

    val nearestDiff = nearestItem?.let { (it.deadlineTimestamp - nowMillis).coerceAtLeast(0) } ?: 0L
    val nearestHours = TimeUnit.MILLISECONDS.toHours(nearestDiff)
    val nearestMins = TimeUnit.MILLISECONDS.toMinutes(nearestDiff) % 60
    val countdownText = when {
        nearestItem == null -> null
        nearestHours >= 24 -> "${nearestHours / 24}d ${nearestHours % 24}h"
        nearestHours > 0 -> "${nearestHours}h ${nearestMins}m"
        else -> "${nearestMins}m"
    }

    val hasClashes = remember(sectionPool) {
        var clashFound = false
        for (i in sectionPool.indices) {
            for (j in i + 1 until sectionPool.size) {
                if (kotlin.math.abs(sectionPool[i].deadlineTimestamp - sectionPool[j].deadlineTimestamp) <= 3600_000L) {
                    clashFound = true
                    break
                }
            }
            if (clashFound) break
        }
        clashFound
    }

    val statusDotColor = if (todayEndingCount > 0) UrgencyCritical else UrgencySafe

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(10.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(0.8.dp, MaterialTheme.colorScheme.outline)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.weight(1f)
            ) {
                Box(
                    modifier = Modifier
                        .size(7.dp)
                        .clip(CircleShape)
                        .background(statusDotColor)
                )
                val summaryLine = when {
                    todayEndingCount > 0 && countdownText != null ->
                        "$todayEndingCount ending today · Next: ${getConciseSubtitle(nearestItem)} ($countdownText)"
                    countdownText != null ->
                        "Clear today · Next: ${getConciseSubtitle(nearestItem)} ($countdownText)"
                    else ->
                        "All deadlines clear"
                }
                AnimatedContent(
                    targetState = summaryLine,
                    transitionSpec = { fadeIn() togetherWith fadeOut() },
                    label = "StatusTicker"
                ) { text ->
                    Text(
                        text = text,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                if (hasClashes) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(SemanticPillColors.criticalContainer(isDark))
                            .padding(horizontal = 6.dp, vertical = 2.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.WarningAmber,
                            contentDescription = "Deadline overlap",
                            tint = SemanticPillColors.criticalContent(isDark),
                            modifier = Modifier.size(13.dp)
                        )
                    }
                }

                Box {
                    Surface(
                        onClick = { sortMenuExpanded = true },
                        shape = RoundedCornerShape(7.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Text(
                                text = sortOption.label,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Medium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Icon(
                                imageVector = Icons.Outlined.ExpandMore,
                                contentDescription = "Sort order",
                                modifier = Modifier.size(14.dp),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    DropdownMenu(
                        expanded = sortMenuExpanded,
                        onDismissRequest = { sortMenuExpanded = false }
                    ) {
                        ScheduleSortOption.values().forEach { option ->
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        text = option.label,
                                        fontSize = 13.sp,
                                        fontWeight = if (option == sortOption) FontWeight.SemiBold else FontWeight.Normal
                                    )
                                },
                                onClick = {
                                    onSelectSort(option)
                                    sortMenuExpanded = false
                                }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun DayFilterRibbon(
    sectionPool: List<EventEntity>,
    selectedMode: DateFilterMode,
    selectedSpecificKey: String?,
    distinctDays: List<String>,
    onModeSelected: (DateFilterMode, String?) -> Unit
) {
    val todayCount = sectionPool.count { isToday(it.deadlineTimestamp) }
    val tomorrowCount = sectionPool.count { isTomorrow(it.deadlineTimestamp) }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        val chipColors = FilterChipDefaults.filterChipColors(
            selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
            selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer
        )

        val isTodaySelected = (selectedMode == DateFilterMode.TODAY)
        FilterChip(
            selected = isTodaySelected,
            onClick = { onModeSelected(DateFilterMode.TODAY, null) },
            label = {
                Text(
                    text = "Today ($todayCount)",
                    fontSize = 12.sp,
                    fontWeight = if (isTodaySelected) FontWeight.SemiBold else FontWeight.Normal
                )
            },
            colors = chipColors,
            shape = RoundedCornerShape(10.dp)
        )

        val isTomorrowSelected = (selectedMode == DateFilterMode.TOMORROW)
        FilterChip(
            selected = isTomorrowSelected,
            onClick = { onModeSelected(DateFilterMode.TOMORROW, null) },
            label = {
                Text(
                    text = "Tomorrow ($tomorrowCount)",
                    fontSize = 12.sp,
                    fontWeight = if (isTomorrowSelected) FontWeight.SemiBold else FontWeight.Normal
                )
            },
            colors = chipColors,
            shape = RoundedCornerShape(10.dp)
        )

        val isThisWeekSelected = (selectedMode == DateFilterMode.THIS_WEEK)
        FilterChip(
            selected = isThisWeekSelected,
            onClick = { onModeSelected(DateFilterMode.THIS_WEEK, null) },
            label = {
                Text(
                    text = "This Week",
                    fontSize = 12.sp,
                    fontWeight = if (isThisWeekSelected) FontWeight.SemiBold else FontWeight.Normal
                )
            },
            colors = chipColors,
            shape = RoundedCornerShape(10.dp)
        )

        val isAllSelected = (selectedMode == DateFilterMode.ALL_DATES)
        FilterChip(
            selected = isAllSelected,
            onClick = { onModeSelected(DateFilterMode.ALL_DATES, null) },
            label = {
                Text(
                    text = "All (${sectionPool.size})",
                    fontSize = 12.sp,
                    fontWeight = if (isAllSelected) FontWeight.SemiBold else FontWeight.Normal
                )
            },
            colors = chipColors,
            shape = RoundedCornerShape(10.dp)
        )

        distinctDays.forEach { dayKey ->
            val isDaySelected = (selectedMode == DateFilterMode.SPECIFIC_DATE && selectedSpecificKey == dayKey)
            val count = sectionPool.count { getDayKey(it.deadlineTimestamp) == dayKey }
            FilterChip(
                selected = isDaySelected,
                onClick = { onModeSelected(DateFilterMode.SPECIFIC_DATE, dayKey) },
                label = {
                    Text(
                        text = "$dayKey ($count)",
                        fontSize = 12.sp,
                        fontWeight = if (isDaySelected) FontWeight.SemiBold else FontWeight.Normal
                    )
                },
                colors = chipColors,
                shape = RoundedCornerShape(10.dp)
            )
        }
    }
}

@Composable
fun SwipeableDeadlineCard(
    item: EventEntity,
    isDrive: Boolean,
    isArchivedView: Boolean = false,
    nowMillis: Long,
    stage1OffsetMinutes: Int,
    stage2OffsetMinutes: Int,
    customAlarm: CustomAlarmEntity?,
    studentProfile: StudentProfile,
    onClick: () -> Unit,
    onDelete: () -> Unit,
    onArchiveOrRestore: () -> Unit,
    onToggleApplied: () -> Unit,
    onOpenCustomAlarm: () -> Unit
) {
    val isDark = LocalDarkTheme.current
    val currentOnDelete by rememberUpdatedState(onDelete)
    val currentOnToggleApplied by rememberUpdatedState(onToggleApplied)
    val currentOnArchiveOrRestore by rememberUpdatedState(onArchiveOrRestore)
    val stage = PlacementStage.fromKey(item.pipelineStage, item.isApplied)

    val dismissState = rememberSwipeToDismissBoxState(
        confirmValueChange = { value ->
            when (value) {
                SwipeToDismissBoxValue.EndToStart -> {
                    currentOnDelete()
                    true
                }
                SwipeToDismissBoxValue.StartToEnd -> {
                    if (isArchivedView) {
                        currentOnArchiveOrRestore()
                        true
                    } else {
                        currentOnToggleApplied()
                        false // Snap cleanly back while cycling stage
                    }
                }
                SwipeToDismissBoxValue.Settled -> false
            }
        }
    )

    SwipeToDismissBox(
        state = dismissState,
        backgroundContent = {
            val direction = dismissState.dismissDirection
            val bgColor by animateColorAsState(
                targetValue = when (direction) {
                    SwipeToDismissBoxValue.StartToEnd -> SemanticPillColors.appliedContainer(isDark)
                    SwipeToDismissBoxValue.EndToStart -> SemanticPillColors.criticalContainer(isDark)
                    SwipeToDismissBoxValue.Settled -> Color.Transparent
                },
                label = "SwipeBg"
            )
            val alignment = when (direction) {
                SwipeToDismissBoxValue.StartToEnd -> Alignment.CenterStart
                else -> Alignment.CenterEnd
            }

            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .clip(RoundedCornerShape(14.dp))
                    .background(bgColor)
                    .padding(horizontal = 20.dp),
                contentAlignment = alignment
            ) {
                if (direction == SwipeToDismissBoxValue.StartToEnd) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = if (isArchivedView) Icons.Outlined.Unarchive else Icons.Outlined.Check,
                            contentDescription = null,
                            tint = SemanticPillColors.appliedContent(isDark)
                        )
                        val swipeLabel = when {
                            isArchivedView -> "Restore"
                            isDrive -> "Stage: ${stage.nextStage().displayLabel}"
                            stage.isTrackedActiveSubmission -> "Unmark Applied"
                            else -> "Mark Applied"
                        }
                        Text(
                            text = swipeLabel,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = SemanticPillColors.appliedContent(isDark)
                        )
                    }
                } else if (direction == SwipeToDismissBoxValue.EndToStart) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = "Delete",
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = SemanticPillColors.criticalContent(isDark)
                        )
                        Icon(Icons.Outlined.DeleteOutline, contentDescription = null, tint = SemanticPillColors.criticalContent(isDark))
                    }
                }
            }
        }
    ) {
        DeadlineCard(
            item = item,
            isDrive = isDrive,
            isArchivedView = isArchivedView,
            nowMillis = nowMillis,
            stage1OffsetMinutes = stage1OffsetMinutes,
            stage2OffsetMinutes = stage2OffsetMinutes,
            customAlarm = customAlarm,
            studentProfile = studentProfile,
            onClick = onClick,
            onToggleApplied = onToggleApplied,
            onArchiveOrRestore = onArchiveOrRestore,
            onOpenCustomAlarm = onOpenCustomAlarm
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DeadlineCard(
    item: EventEntity,
    isDrive: Boolean,
    isArchivedView: Boolean = false,
    nowMillis: Long,
    stage1OffsetMinutes: Int,
    stage2OffsetMinutes: Int,
    customAlarm: CustomAlarmEntity?,
    studentProfile: StudentProfile,
    onClick: () -> Unit,
    onToggleApplied: () -> Unit,
    onArchiveOrRestore: () -> Unit,
    onOpenCustomAlarm: () -> Unit
) {
    val context = LocalContext.current
    val isDark = LocalDarkTheme.current
    val diffMillis = (item.deadlineTimestamp - nowMillis).coerceAtLeast(0)
    val hoursRemaining = TimeUnit.MILLISECONDS.toHours(diffMillis)
    val minutesRemaining = TimeUnit.MILLISECONDS.toMinutes(diffMillis) % 60
    val stage = PlacementStage.fromKey(item.pipelineStage, item.isApplied)
    val isStageActive = stage.isTrackedActiveSubmission

    val endsToday = isToday(item.deadlineTimestamp)
    val isUrgent = !isStageActive && !isArchivedView && !item.isPendingAi && (endsToday || hoursRemaining < 12)
    val isWarning = !isStageActive && !isArchivedView && (item.isPendingAi || (!isUrgent && hoursRemaining < 48))

    val badgeTextColor by animateColorAsState(
        targetValue = when {
            item.isPendingAi -> SemanticPillColors.warningContent(isDark)
            stage == PlacementStage.INTERVIEW -> SemanticPillColors.warningContent(isDark)
            stage == PlacementStage.OA_TEST -> MaterialTheme.colorScheme.onPrimaryContainer
            isStageActive -> SemanticPillColors.appliedContent(isDark)
            isArchivedView || item.deadlineTimestamp <= nowMillis -> MaterialTheme.colorScheme.onSurfaceVariant
            isUrgent -> SemanticPillColors.criticalContent(isDark)
            isWarning -> SemanticPillColors.warningContent(isDark)
            else -> SemanticPillColors.safeContent(isDark)
        },
        label = "BadgeTextColor"
    )
    val badgeBgColor by animateColorAsState(
        targetValue = when {
            item.isPendingAi -> SemanticPillColors.warningContainer(isDark)
            stage == PlacementStage.INTERVIEW -> SemanticPillColors.warningContainer(isDark)
            stage == PlacementStage.OA_TEST -> MaterialTheme.colorScheme.primaryContainer
            isStageActive -> SemanticPillColors.appliedContainer(isDark)
            isArchivedView || item.deadlineTimestamp <= nowMillis -> MaterialTheme.colorScheme.surfaceVariant
            isUrgent -> SemanticPillColors.criticalContainer(isDark)
            isWarning -> SemanticPillColors.warningContainer(isDark)
            else -> SemanticPillColors.safeContainer(isDark)
        },
        label = "BadgeBgColor"
    )
    val dotColor = when {
        item.isPendingAi -> UrgencyWarning
        isStageActive -> UrgencySafe
        isArchivedView -> MaterialTheme.colorScheme.onSurfaceVariant
        isUrgent -> UrgencyCritical
        isWarning -> UrgencyWarning
        else -> UrgencySafe
    }

    // Subtle celebratory scale pop when advancing pipeline stage
    var pulseTrigger by remember { mutableStateOf(false) }
    LaunchedEffect(stage) {
        if (stage != PlacementStage.SAVED) {
            pulseTrigger = true
            delay(180L)
            pulseTrigger = false
        }
    }
    val badgeScale by animateFloatAsState(
        targetValue = if (pulseTrigger) 1.1f else 1f,
        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy),
        label = "AppliedScale"
    )

    val alarmSummary = remember(item.deadlineTimestamp, stage1OffsetMinutes, stage2OffsetMinutes, nowMillis) {
        DateTimeUtils.getAlarmSummary(item.deadlineTimestamp, stage1OffsetMinutes, stage2OffsetMinutes, nowMillis)
    }

    val eligibilityVerdict = remember(item, studentProfile) {
        EligibilityMatcher.evaluate(item, studentProfile)
    }

    val cardTags = remember(item.tags) {
        item.tags?.split(",")?.map { it.trim() }?.filter { it.isNotBlank() }?.distinct()?.take(3).orEmpty()
    }

    val categoryLabel = if (isDrive) "Placement" else item.eventType.replaceFirstChar {
        if (it.isLowerCase()) it.titlecase(Locale.getDefault()) else it.toString()
    }

    val statusText = when {
        item.isPendingAi -> "Waiting for network"
        isStageActive -> stage.displayLabel
        isArchivedView || item.deadlineTimestamp <= nowMillis -> "Ended"
        endsToday && hoursRemaining > 0 -> "${hoursRemaining}h ${minutesRemaining}m left"
        endsToday -> "${minutesRemaining}m left"
        hoursRemaining >= 24 -> "${hoursRemaining / 24}d left"
        else -> "${hoursRemaining}h ${minutesRemaining}m left"
    }

    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(0.8.dp, MaterialTheme.colorScheme.outline),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(9.dp)
        ) {
            // Top metadata row: category + animated countdown / Applied badge
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(6.dp)
                            .clip(CircleShape)
                            .background(dotColor)
                    )
                    Text(
                        text = categoryLabel.uppercase(),
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        letterSpacing = 0.6.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                Box(
                    modifier = Modifier
                        .scale(badgeScale)
                        .clip(RoundedCornerShape(6.dp))
                        .background(badgeBgColor)
                        .padding(horizontal = 8.dp, vertical = 3.dp)
                ) {
                    AnimatedContent(
                        targetState = statusText,
                        transitionSpec = { fadeIn() togetherWith fadeOut() },
                        label = "CardCountdown"
                    ) { label ->
                        Text(
                            text = label,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = badgeTextColor
                        )
                    }
                }
            }

            // Title & Organizer
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = item.title,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                    lineHeight = 22.sp,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )

                if (item.organizer.isNotBlank()) {
                    Text(
                        text = item.organizer,
                        fontSize = 13.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            // Package, Venue, Eligibility Verdict
            val hasDetails = !item.packageInfo.isNullOrBlank() ||
                !item.venue.isNullOrBlank() ||
                !item.eligibility.isNullOrBlank() ||
                eligibilityVerdict !is EligibilityVerdict.NotEvaluated

            if (hasDetails) {
                Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        if (!item.packageInfo.isNullOrBlank()) {
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(SemanticPillColors.ctcContainer(isDark))
                                    .padding(horizontal = 8.dp, vertical = 3.dp)
                            ) {
                                Text(
                                    text = item.packageInfo,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = SemanticPillColors.ctcContent(isDark)
                                )
                            }
                        }

                        when (eligibilityVerdict) {
                            is EligibilityVerdict.Eligible -> {
                                Row(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(6.dp))
                                        .background(SemanticPillColors.appliedContainer(isDark))
                                        .padding(horizontal = 7.dp, vertical = 3.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Icon(Icons.Outlined.VerifiedUser, contentDescription = null, modifier = Modifier.size(12.dp), tint = SemanticPillColors.appliedContent(isDark))
                                    Text(eligibilityVerdict.label, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = SemanticPillColors.appliedContent(isDark))
                                }
                            }
                            is EligibilityVerdict.CheckNeeded -> {
                                Row(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(6.dp))
                                        .background(SemanticPillColors.warningContainer(isDark))
                                        .padding(horizontal = 7.dp, vertical = 3.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Icon(Icons.Outlined.Info, contentDescription = null, modifier = Modifier.size(12.dp), tint = SemanticPillColors.warningContent(isDark))
                                    Text(eligibilityVerdict.reason, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = SemanticPillColors.warningContent(isDark))
                                }
                            }
                            EligibilityVerdict.NotEvaluated -> {}
                        }

                        if (!item.venue.isNullOrBlank()) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.LocationOn,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(14.dp)
                                )
                                Text(
                                    text = item.venue,
                                    fontSize = 12.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1
                                )
                            }
                        }
                    }

                    if (!item.eligibility.isNullOrBlank()) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.School,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(14.dp)
                            )
                            Text(
                                text = item.eligibility,
                                fontSize = 12.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }

            // Subtle Tag Chips (max 3)
            if (cardTags.isNotEmpty()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    cardTags.forEach { tag ->
                        Text(
                            text = tag,
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .background(MaterialTheme.colorScheme.surfaceVariant)
                                .padding(horizontal = 7.dp, vertical = 2.dp)
                        )
                    }
                }
            }

            HorizontalDivider(
                thickness = 0.6.dp,
                color = MaterialTheme.colorScheme.outline.copy(alpha = 0.8f)
            )

            // Cutoff & Alarm Status Strip (including custom 3rd alarm if set)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Schedule,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(14.dp)
                        )
                        Text(
                            text = DateTimeUtils.formatDeadlineDisplay(item.deadlineTimestamp),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        if (item.isPendingAi) {
                            Icon(
                                imageVector = Icons.Outlined.CloudOff,
                                contentDescription = null,
                                tint = SemanticPillColors.warningContent(isDark),
                                modifier = Modifier.size(13.dp)
                            )
                            Text(
                                text = "Queued for AI extraction when online",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Medium,
                                color = SemanticPillColors.warningContent(isDark)
                            )
                        } else if (item.isApplied) {
                            Icon(
                                imageVector = Icons.Outlined.NotificationsOff,
                                contentDescription = null,
                                tint = SemanticPillColors.appliedContent(isDark),
                                modifier = Modifier.size(13.dp)
                            )
                            Text(
                                text = "Cutoff alarms silenced",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Medium,
                                color = SemanticPillColors.appliedContent(isDark)
                            )
                        } else {
                            val stage1Text = if (alarmSummary.stage1.isPast) "Passed" else alarmSummary.stage1.formattedTime
                            val stage2Text = if (alarmSummary.stage2.isPast) "Passed" else alarmSummary.stage2.formattedTime
                            val customText = customAlarm?.let { " · Custom ${DateTimeUtils.formatTime(it.triggerTimestamp)}" }.orEmpty()
                            Text(
                                text = "Alarms: $stage1Text · $stage2Text$customText",
                                fontSize = 11.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }

                if (!item.isApplied && !isArchivedView) {
                    IconButton(
                        onClick = onOpenCustomAlarm,
                        modifier = Modifier.size(32.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.AlarmAdd,
                            contentDescription = "Set custom alarm",
                            modifier = Modifier.size(18.dp),
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }

            // Single clean action row (Swipe-to-Delete keeps row spacious for Share + Calendar + Archive!)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (!item.applyUrl.isNullOrBlank()) {
                    Button(
                        onClick = {
                            try {
                                context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(item.applyUrl)))
                            } catch (_: Exception) {
                            }
                        },
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 38.dp),
                        shape = RoundedCornerShape(9.dp),
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp)
                    ) {
                        Icon(Icons.Outlined.OpenInBrowser, contentDescription = null, modifier = Modifier.size(14.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = if (isDrive) "Apply" else "Open",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                OutlinedButton(
                    onClick = if (isArchivedView) onArchiveOrRestore else onToggleApplied,
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 38.dp),
                    shape = RoundedCornerShape(9.dp),
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
                    border = BorderStroke(
                        0.8.dp,
                        if (!isArchivedView && isStageActive) SemanticPillColors.appliedContent(isDark).copy(alpha = 0.5f)
                        else MaterialTheme.colorScheme.outline
                    ),
                    colors = if (!isArchivedView && isStageActive) {
                        ButtonDefaults.outlinedButtonColors(
                            containerColor = SemanticPillColors.appliedContainer(isDark),
                            contentColor = SemanticPillColors.appliedContent(isDark)
                        )
                    } else {
                        ButtonDefaults.outlinedButtonColors(
                            contentColor = MaterialTheme.colorScheme.onSurface
                        )
                    }
                ) {
                    Icon(
                        imageVector = if (isArchivedView) Icons.Outlined.Unarchive else Icons.Outlined.Check,
                        contentDescription = null,
                        modifier = Modifier.size(14.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    val actionButtonText = when {
                        isArchivedView -> "Restore"
                        isDrive && stage != PlacementStage.SAVED -> stage.displayLabel
                        item.isApplied -> "Applied"
                        else -> "Mark Applied"
                    }
                    Text(
                        text = actionButtonText,
                        fontSize = 11.5.sp,
                        fontWeight = if (!isArchivedView && isStageActive) FontWeight.SemiBold else FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Surface(
                    onClick = { shareDeadlineSummary(context, item) },
                    modifier = Modifier.size(36.dp),
                    shape = RoundedCornerShape(9.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Outlined.Share,
                            contentDescription = "Share summary",
                            modifier = Modifier.size(15.dp),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                Surface(
                    onClick = {
                        val calendarIntent = Intent(Intent.ACTION_INSERT).apply {
                            data = CalendarContract.Events.CONTENT_URI
                            putExtra(CalendarContract.Events.TITLE, item.title)
                            putExtra(CalendarContract.EXTRA_EVENT_BEGIN_TIME, item.deadlineTimestamp)
                            putExtra(CalendarContract.Events.DESCRIPTION, item.description ?: "Tracked via EventPulse")
                            if (!item.venue.isNullOrBlank()) {
                                putExtra(CalendarContract.Events.EVENT_LOCATION, item.venue)
                            }
                        }
                        context.startActivity(calendarIntent)
                    },
                    modifier = Modifier.size(36.dp),
                    shape = RoundedCornerShape(9.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Outlined.CalendarMonth,
                            contentDescription = "Add to Calendar",
                            modifier = Modifier.size(15.dp),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                if (!isArchivedView) {
                    Surface(
                        onClick = onArchiveOrRestore,
                        modifier = Modifier.size(36.dp),
                        shape = RoundedCornerShape(9.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Outlined.Archive,
                                contentDescription = "Archive event",
                                modifier = Modifier.size(15.dp),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun NoDrivesForDayCard(
    section: ScheduleSection,
    currentFilter: DateFilterMode,
    tomorrowCount: Int,
    totalUpcoming: Int,
    onSelectTomorrow: () -> Unit,
    onSelectAllDates: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(0.8.dp, MaterialTheme.colorScheme.outline),
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 12.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp, vertical = 28.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(CircleShape)
                    .background(SemanticPillColors.safeContainer(LocalDarkTheme.current)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Outlined.Check,
                    contentDescription = null,
                    tint = SemanticPillColors.safeContent(LocalDarkTheme.current),
                    modifier = Modifier.size(22.dp)
                )
            }

            Text(
                text = when (currentFilter) {
                    DateFilterMode.TODAY -> "Nothing ending today"
                    DateFilterMode.TOMORROW -> "Nothing ending tomorrow"
                    else -> "No ${section.label.lowercase()} for this filter"
                },
                fontSize = 16.sp,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface
            )

            Text(
                text = when {
                    currentFilter == DateFilterMode.TODAY && tomorrowCount > 0 ->
                        "$tomorrowCount scheduled for tomorrow."
                    currentFilter == DateFilterMode.TODAY && totalUpcoming > 0 ->
                        "$totalUpcoming upcoming scheduled later."
                    else -> "Capture a notice or check Discover to add deadlines."
                },
                fontSize = 13.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )

            if (totalUpcoming > 0) {
                Row(
                    modifier = Modifier.padding(top = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (tomorrowCount > 0 && currentFilter == DateFilterMode.TODAY) {
                        Button(
                            onClick = onSelectTomorrow,
                            shape = RoundedCornerShape(9.dp),
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp)
                        ) {
                            Text("Tomorrow ($tomorrowCount)", fontSize = 12.sp)
                        }
                    }

                    OutlinedButton(
                        onClick = onSelectAllDates,
                        shape = RoundedCornerShape(9.dp),
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp)
                    ) {
                        Text("View All ($totalUpcoming)", fontSize = 12.sp)
                    }
                }
            }
        }
    }
}

@Composable
fun EmptyScheduleState(
    onNavigateToCapture: () -> Unit,
    onNavigateToDiscover: () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(56.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primaryContainer),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Outlined.Event,
                    contentDescription = null,
                    modifier = Modifier.size(28.dp),
                    tint = MaterialTheme.colorScheme.primary
                )
            }

            Text(
                text = "No deadlines yet",
                fontSize = 19.sp,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onBackground
            )

            Text(
                text = "Scan a notice poster, paste text, or track an opportunity from Discover.",
                fontSize = 13.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                lineHeight = 19.sp
            )

            Spacer(modifier = Modifier.height(6.dp))

            Button(
                onClick = onNavigateToCapture,
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier
                    .fillMaxWidth(0.75f)
                    .heightIn(min = 44.dp),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp)
            ) {
                Icon(Icons.Outlined.Today, contentDescription = null, modifier = Modifier.size(17.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text("Add Deadline", fontSize = 13.sp, fontWeight = FontWeight.Medium)
            }

            TextButton(onClick = onNavigateToDiscover) {
                Icon(Icons.Outlined.Explore, contentDescription = null, modifier = Modifier.size(17.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("Browse Discover", fontSize = 13.sp)
            }
        }
    }
}
