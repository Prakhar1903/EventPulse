package com.eventpulse.app.ui.schedule

import android.content.Intent
import android.net.Uri
import android.provider.CalendarContract
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AlarmAdd
import androidx.compose.material.icons.outlined.Archive
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.LocationOn
import androidx.compose.material.icons.outlined.OpenInBrowser
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.School
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.Unarchive
import androidx.compose.material.icons.outlined.VerifiedUser
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.eventpulse.app.data.local.CustomAlarmEntity
import com.eventpulse.app.data.local.EventEntity
import com.eventpulse.app.data.local.PlacementStage
import com.eventpulse.app.data.local.StudentProfile
import com.eventpulse.app.ui.theme.LocalDarkTheme
import com.eventpulse.app.ui.theme.SemanticPillColors
import com.eventpulse.app.util.DateTimeUtils
import com.eventpulse.app.util.EligibilityMatcher
import com.eventpulse.app.util.EligibilityVerdict
import com.eventpulse.app.util.IcsGenerator
import com.eventpulse.app.util.ShareUtils

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun EventDetailBottomSheet(
    item: EventEntity,
    isDrive: Boolean,
    nowMillis: Long,
    stage1OffsetMinutes: Int,
    stage2OffsetMinutes: Int,
    customAlarm: CustomAlarmEntity?,
    studentProfile: StudentProfile,
    onDismiss: () -> Unit,
    onToggleApplied: () -> Unit,
    onSelectStage: (PlacementStage) -> Unit,
    onOpenCustomAlarmPicker: () -> Unit,
    onSaveNotes: (String?) -> Unit,
    onArchiveOrRestore: () -> Unit,
    onDelete: () -> Unit
) {
    val context = LocalContext.current
    val isDark = LocalDarkTheme.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var notesInput by remember(item.id, item.notes) { mutableStateOf(item.notes.orEmpty()) }
    var noteSavedFeedback by remember { mutableStateOf(false) }

    val alarmSummary = remember(item.deadlineTimestamp, stage1OffsetMinutes, stage2OffsetMinutes, nowMillis) {
        DateTimeUtils.getAlarmSummary(item.deadlineTimestamp, stage1OffsetMinutes, stage2OffsetMinutes, nowMillis)
    }
    val eligibilityVerdict = remember(item, studentProfile) {
        EligibilityMatcher.evaluate(item, studentProfile)
    }
    val parsedTags = remember(item.tags) {
        item.tags?.split(",")?.map { it.trim() }?.filter { it.isNotBlank() }?.distinct().orEmpty()
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = if (isDrive) "PLACEMENT DRIVE" else item.eventType.uppercase(),
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = 0.6.sp,
                    color = MaterialTheme.colorScheme.primary
                )

                TextButton(
                    onClick = {
                        val shareIntent = Intent(Intent.ACTION_SEND).apply {
                            type = "text/plain"
                            putExtra(Intent.EXTRA_TEXT, ShareUtils.buildSummaryText(item))
                        }
                        context.startActivity(Intent.createChooser(shareIntent, "Share Deadline"))
                    },
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                ) {
                    Icon(Icons.Outlined.Share, contentDescription = null, modifier = Modifier.size(15.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Share", fontSize = 12.sp)
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = item.title,
                    fontSize = 19.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                    lineHeight = 25.sp
                )
                if (item.organizer.isNotBlank()) {
                    Text(
                        text = item.organizer,
                        fontSize = 14.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            // Package + Eligibility verdict pills
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                if (!item.packageInfo.isNullOrBlank()) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(7.dp))
                            .background(SemanticPillColors.ctcContainer(isDark))
                            .padding(horizontal = 10.dp, vertical = 4.dp)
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
                                .clip(RoundedCornerShape(7.dp))
                                .background(SemanticPillColors.appliedContainer(isDark))
                                .padding(horizontal = 9.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(Icons.Outlined.VerifiedUser, contentDescription = null, modifier = Modifier.size(13.dp), tint = SemanticPillColors.appliedContent(isDark))
                            Text(eligibilityVerdict.label, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = SemanticPillColors.appliedContent(isDark))
                        }
                    }
                    is EligibilityVerdict.CheckNeeded -> {
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(7.dp))
                                .background(SemanticPillColors.warningContainer(isDark))
                                .padding(horizontal = 9.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(Icons.Outlined.Info, contentDescription = null, modifier = Modifier.size(13.dp), tint = SemanticPillColors.warningContent(isDark))
                            Text(eligibilityVerdict.reason, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = SemanticPillColors.warningContent(isDark))
                        }
                    }
                    EligibilityVerdict.NotEvaluated -> {}
                }
            }

            // Metadata details
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Outlined.Schedule, contentDescription = null, modifier = Modifier.size(16.dp), tint = MaterialTheme.colorScheme.primary)
                        Text(
                            text = "Cutoff: ${DateTimeUtils.formatDeadlineDisplay(item.deadlineTimestamp)}",
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Medium
                        )
                    }
                    if (!item.venue.isNullOrBlank()) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Icon(Icons.Outlined.LocationOn, contentDescription = null, modifier = Modifier.size(16.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(item.venue, fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                    if (!item.eligibility.isNullOrBlank()) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Icon(Icons.Outlined.School, contentDescription = null, modifier = Modifier.size(16.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(item.eligibility, fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }

            // Alarms breakdown + Custom 3rd Alarm button
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(0.8.dp, MaterialTheme.colorScheme.outline),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        Text("Alarm Schedule", fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                        if (item.isApplied) {
                            Text(
                                text = "Applied — Cutoff & follow-up alarms silenced",
                                fontSize = 12.sp,
                                color = SemanticPillColors.appliedContent(isDark)
                            )
                        } else {
                            val s1 = if (alarmSummary.stage1.isPast) "Passed" else alarmSummary.stage1.formattedTime
                            val s2 = if (alarmSummary.stage2.isPast) "Passed" else alarmSummary.stage2.formattedTime
                            Text(
                                text = "Early (${alarmSummary.stage1.label}): $s1\nFinal (${alarmSummary.stage2.label}): $s2",
                                fontSize = 12.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                lineHeight = 17.sp
                            )
                        }
                        if (customAlarm != null) {
                            Text(
                                text = "Custom 3rd alarm: ${DateTimeUtils.formatDeadlineDisplay(customAlarm.triggerTimestamp)}",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Medium,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }

                    OutlinedButton(
                        onClick = onOpenCustomAlarmPicker,
                        shape = RoundedCornerShape(9.dp),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
                    ) {
                        Icon(Icons.Outlined.AlarmAdd, contentDescription = null, modifier = Modifier.size(15.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(if (customAlarm == null) "Add 3rd" else "Change", fontSize = 12.sp)
                    }
                }
            }

            // Tags
            if (parsedTags.isNotEmpty()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    parsedTags.forEach { tag ->
                        Text(
                            text = tag,
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .background(MaterialTheme.colorScheme.surfaceVariant)
                                .padding(horizontal = 8.dp, vertical = 3.dp)
                        )
                    }
                }
            }

            // Full description / announcement snippet
            val detailBody = item.description?.takeIf { it.isNotBlank() } ?: item.rawSnippet
            if (!detailBody.isNullOrBlank()) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("Details", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(
                        text = detailBody,
                        fontSize = 13.sp,
                        color = MaterialTheme.colorScheme.onSurface,
                        lineHeight = 19.sp
                    )
                }
            }

            HorizontalDivider(thickness = 0.6.dp, color = MaterialTheme.colorScheme.outline)

            // Personal Notes (persisted to Room v3)
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Personal Notes", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    if (noteSavedFeedback) {
                        Text("Saved", fontSize = 11.sp, color = SemanticPillColors.safeContent(isDark), fontWeight = FontWeight.Medium)
                    }
                }
                OutlinedTextField(
                    value = notesInput,
                    onValueChange = {
                        notesInput = it
                        noteSavedFeedback = false
                    },
                    placeholder = { Text("Add test links, prep topics, or referral notes...", fontSize = 12.sp) },
                    modifier = Modifier.fillMaxWidth(),
                    minLines = 2,
                    maxLines = 4,
                    shape = RoundedCornerShape(10.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = MaterialTheme.colorScheme.primary,
                        unfocusedBorderColor = MaterialTheme.colorScheme.outline
                    )
                )
                if (notesInput != item.notes.orEmpty()) {
                    OutlinedButton(
                        onClick = {
                            onSaveNotes(notesInput)
                            noteSavedFeedback = true
                        },
                        shape = RoundedCornerShape(9.dp),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp)
                    ) {
                        Text("Save Note", fontSize = 12.sp)
                    }
                }
            }

            // Sheet Action Buttons
            val currentStage = PlacementStage.fromKey(item.pipelineStage, item.isApplied)
            if (isDrive) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "Placement Stage",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        PlacementStage.values().forEach { stage ->
                            FilterChip(
                                selected = stage == currentStage,
                                onClick = { onSelectStage(stage) },
                                label = { Text(stage.displayLabel, fontSize = 12.sp) },
                                shape = RoundedCornerShape(9.dp)
                            )
                        }
                    }
                }
            }

            if (item.isPendingAi) {
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(SemanticPillColors.warningContainer(isDark))
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.CloudOff,
                        contentDescription = null,
                        tint = SemanticPillColors.warningContent(isDark),
                        modifier = Modifier.size(14.dp)
                    )
                    Text(
                        text = "Waiting for network — Gemini will refine details automatically",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Medium,
                        color = SemanticPillColors.warningContent(isDark)
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (!item.applyUrl.isNullOrBlank()) {
                    Button(
                        onClick = {
                            try {
                                context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(item.applyUrl)))
                            } catch (_: Exception) {}
                        },
                        modifier = Modifier.weight(1f).heightIn(min = 42.dp),
                        shape = RoundedCornerShape(10.dp),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp)
                    ) {
                        Icon(Icons.Outlined.OpenInBrowser, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = if (isDrive) "Apply" else "Open Link",
                            fontSize = 13.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                OutlinedButton(
                    onClick = onToggleApplied,
                    modifier = Modifier.weight(1f).heightIn(min = 42.dp),
                    shape = RoundedCornerShape(10.dp),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                    colors = if (currentStage.isTrackedActiveSubmission) {
                        ButtonDefaults.outlinedButtonColors(
                            containerColor = SemanticPillColors.appliedContainer(isDark),
                            contentColor = SemanticPillColors.appliedContent(isDark)
                        )
                    } else {
                        ButtonDefaults.outlinedButtonColors()
                    }
                ) {
                    Icon(Icons.Outlined.Check, contentDescription = null, modifier = Modifier.size(15.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = if (isDrive && currentStage != PlacementStage.SAVED) currentStage.displayLabel else if (item.isApplied) "Applied" else "Mark Applied",
                        fontSize = 13.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            val isArchived = item.status == "archived" || item.deadlineTimestamp <= nowMillis
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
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
                    modifier = Modifier.weight(1f).heightIn(min = 40.dp),
                    shape = RoundedCornerShape(10.dp),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp)
                ) {
                    Icon(Icons.Outlined.CalendarMonth, contentDescription = null, modifier = Modifier.size(15.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Calendar", fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }

                OutlinedButton(
                    onClick = {
                        onArchiveOrRestore()
                        onDismiss()
                    },
                    modifier = Modifier.weight(1f).heightIn(min = 40.dp),
                    shape = RoundedCornerShape(10.dp),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp)
                ) {
                    Icon(
                        imageVector = if (isArchived) Icons.Outlined.Unarchive else Icons.Outlined.Archive,
                        contentDescription = null,
                        modifier = Modifier.size(15.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = if (isArchived) "Restore" else "Archive",
                        fontSize = 12.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                OutlinedButton(
                    onClick = {
                        onDelete()
                        onDismiss()
                    },
                    modifier = Modifier.weight(0.95f).heightIn(min = 40.dp),
                    shape = RoundedCornerShape(10.dp),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                    colors = ButtonDefaults.outlinedButtonColors(
                        contentColor = SemanticPillColors.criticalContent(isDark)
                    )
                ) {
                    Icon(Icons.Outlined.DeleteOutline, contentDescription = null, modifier = Modifier.size(15.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Delete", fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }

            OutlinedButton(
                onClick = { IcsGenerator.shareIcsInvite(context, item) },
                modifier = Modifier.fillMaxWidth().heightIn(min = 38.dp),
                shape = RoundedCornerShape(10.dp),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
            ) {
                Icon(Icons.Outlined.Share, contentDescription = null, modifier = Modifier.size(15.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("Share .ics Calendar File", fontSize = 12.sp)
            }
        }
    }
}
