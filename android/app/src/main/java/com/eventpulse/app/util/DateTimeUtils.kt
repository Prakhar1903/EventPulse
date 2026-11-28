package com.eventpulse.app.util

import java.text.SimpleDateFormat
import java.time.Instant
import java.util.Calendar
import java.util.Date
import java.util.Locale

object DateTimeUtils {

    fun isSameDay(t1: Long, t2: Long): Boolean {
        val c1 = Calendar.getInstance().apply { timeInMillis = t1 }
        val c2 = Calendar.getInstance().apply { timeInMillis = t2 }
        return c1.get(Calendar.YEAR) == c2.get(Calendar.YEAR) &&
                c1.get(Calendar.DAY_OF_YEAR) == c2.get(Calendar.DAY_OF_YEAR)
    }

    fun isToday(timestamp: Long): Boolean = isSameDay(timestamp, System.currentTimeMillis())

    fun isTomorrow(timestamp: Long): Boolean = isSameDay(timestamp, System.currentTimeMillis() + 86400000L)

    fun isThisWeek(timestamp: Long): Boolean {
        val diff = timestamp - System.currentTimeMillis()
        return diff in 0..(7 * 86400000L)
    }

    fun getDayKey(timestamp: Long): String {
        val sdf = SimpleDateFormat("EEE, MMM dd", Locale.getDefault())
        return sdf.format(Date(timestamp))
    }

    fun formatTime(timestamp: Long): String {
        val sdf = SimpleDateFormat("hh:mm a", Locale.getDefault())
        return sdf.format(Date(timestamp))
    }

    fun formatAlarmTime(deadlineTimestamp: Long, offsetMinutes: Int): String {
        val alarmTime = deadlineTimestamp - (offsetMinutes * 60 * 1000L)
        return formatTime(alarmTime)
    }

    fun getAlarmSummary(
        deadlineTimestamp: Long,
        stage1OffsetMinutes: Int,
        stage2OffsetMinutes: Int,
        now: Long = System.currentTimeMillis()
    ): EventAlarmSummary {
        val stage1Trigger = deadlineTimestamp - (stage1OffsetMinutes * 60 * 1000L)
        val stage2Trigger = deadlineTimestamp - (stage2OffsetMinutes * 60 * 1000L)

        val stage1Label = if (stage1OffsetMinutes >= 60 && stage1OffsetMinutes % 60 == 0) {
            "${stage1OffsetMinutes / 60}h before"
        } else {
            "${stage1OffsetMinutes}m before"
        }

        val stage2Label = if (stage2OffsetMinutes >= 60 && stage2OffsetMinutes % 60 == 0) {
            "${stage2OffsetMinutes / 60}h before"
        } else {
            "${stage2OffsetMinutes}m before"
        }

        return EventAlarmSummary(
            stage1 = AlarmStatus(
                stage = 1,
                offsetMinutes = stage1OffsetMinutes,
                triggerTimeMillis = stage1Trigger,
                formattedTime = formatTime(stage1Trigger),
                isPast = stage1Trigger <= now,
                label = stage1Label
            ),
            stage2 = AlarmStatus(
                stage = 2,
                offsetMinutes = stage2OffsetMinutes,
                triggerTimeMillis = stage2Trigger,
                formattedTime = formatTime(stage2Trigger),
                isPast = stage2Trigger <= now,
                label = stage2Label
            )
        )
    }

    /**
     * Formats deadline timestamp into a user-friendly single source of truth string:
     * - "Today at 06:47 PM"
     * - "Tomorrow at 11:59 PM"
     * - "Dec 3, 2026 at 06:00 PM"
     */
    fun formatDeadlineDisplay(timestamp: Long): String {
        val timeStr = formatTime(timestamp)
        return when {
            isToday(timestamp) -> "Today at $timeStr"
            isTomorrow(timestamp) -> "Tomorrow at $timeStr"
            else -> {
                val dateStr = SimpleDateFormat("MMM d, yyyy", Locale.getDefault()).format(Date(timestamp))
                "$dateStr at $timeStr"
            }
        }
    }

    /**
     * Formats an ISO string (e.g. "2026-12-03" or "2026-12-03T18:00:00Z")
     * into a clean human-readable date e.g. "Dec 3, 2026".
     */
    fun formatDiscoverDate(isoString: String): String {
        return try {
            val date = if (isoString.contains("T")) {
                Instant.parse(isoString).let { Date(it.toEpochMilli()) }
            } else {
                val sdf = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault())
                sdf.parse(isoString.take(10)) ?: Date()
            }
            SimpleDateFormat("MMM d, yyyy", Locale.getDefault()).format(date)
        } catch (e: Exception) {
            isoString.take(10)
        }
    }
}

data class AlarmStatus(
    val stage: Int,
    val offsetMinutes: Int,
    val triggerTimeMillis: Long,
    val formattedTime: String,
    val isPast: Boolean,
    val label: String
)

data class EventAlarmSummary(
    val stage1: AlarmStatus,
    val stage2: AlarmStatus
)
