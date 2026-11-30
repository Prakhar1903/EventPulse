package com.eventpulse.app.util

import java.text.SimpleDateFormat
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.OffsetDateTime
import java.time.ZoneId
import java.time.ZonedDateTime
import java.util.Calendar
import java.util.Date
import java.util.Locale

object DateTimeUtils {

    fun parseIsoToEpochMillis(isoString: String?): Long? {
        val raw = isoString?.trim().orEmpty()
        if (raw.isEmpty()) return null

        return try {
            Instant.parse(raw).toEpochMilli()
        } catch (_: Exception) {
            try {
                OffsetDateTime.parse(raw).toInstant().toEpochMilli()
            } catch (_: Exception) {
                try {
                    ZonedDateTime.parse(raw).toInstant().toEpochMilli()
                } catch (_: Exception) {
                    try {
                        LocalDateTime.parse(raw).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
                    } catch (_: Exception) {
                        try {
                            LocalDate.parse(raw.take(10)).atTime(23, 59).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
                        } catch (_: Exception) {
                            null
                        }
                    }
                }
            }
        }
    }

    fun isSameDay(t1: Long, t2: Long): Boolean {
        val c1 = Calendar.getInstance().apply { timeInMillis = t1 }
        val c2 = Calendar.getInstance().apply { timeInMillis = t2 }
        return c1.get(Calendar.YEAR) == c2.get(Calendar.YEAR) &&
                c1.get(Calendar.DAY_OF_YEAR) == c2.get(Calendar.DAY_OF_YEAR)
    }

    fun isToday(timestamp: Long): Boolean = isSameDay(timestamp, System.currentTimeMillis())

    fun isTomorrow(timestamp: Long): Boolean = isSameDay(timestamp, System.currentTimeMillis() + 86400000L)

    fun isThisWeek(timestamp: Long, now: Long = System.currentTimeMillis()): Boolean {
        val startOfToday = Calendar.getInstance().apply {
            timeInMillis = now
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
        val endOfWindow = now + (7 * 86400000L)
        return timestamp in startOfToday..endOfWindow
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
     * Formats an ISO string (e.g. "2026-12-03" or "2026-12-03T18:00:00Z" or "+05:30")
     * into a clean human-readable date e.g. "Dec 3, 2026".
     */
    fun formatDiscoverDate(isoString: String): String {
        return try {
            val date = if (isoString.contains("T")) {
                val millis = parseIsoToEpochMillis(isoString) ?: return isoString.take(10)
                Date(millis)
            } else {
                val sdf = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault())
                sdf.parse(isoString.take(10)) ?: Date()
            }
            SimpleDateFormat("MMM d, yyyy", Locale.getDefault()).format(date)
        } catch (e: Exception) {
            isoString.take(10)
        }
    }

    /**
     * Formats an ISO deadline timestamp including both date and time for review cards.
     */
    fun formatIsoDeadlineDisplay(isoString: String?): String {
        val millis = parseIsoToEpochMillis(isoString)
        return if (millis != null) {
            formatDeadlineDisplay(millis)
        } else {
            isoString?.let { formatDiscoverDate(it) } ?: "Pending"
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
