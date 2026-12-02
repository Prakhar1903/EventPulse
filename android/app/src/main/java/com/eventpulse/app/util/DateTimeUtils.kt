package com.eventpulse.app.util

import java.text.SimpleDateFormat
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.OffsetDateTime
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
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

    /**
     * Parses an ISO-8601 deadline string (UTC instant, offset timestamp, local date-time, or yyyy-MM-dd)
     * into epoch milliseconds using [zoneId] for date-only or offsetless values.
     */
    fun parseDeadlineIsoToMillis(
        isoString: String?,
        zoneId: ZoneId = ZoneId.systemDefault()
    ): Long? {
        val raw = isoString?.trim().orEmpty()
        if (raw.isBlank()) return null

        runCatching { return Instant.parse(raw).toEpochMilli() }
        runCatching { return OffsetDateTime.parse(raw).toInstant().toEpochMilli() }
        runCatching { return LocalDateTime.parse(raw).atZone(zoneId).toInstant().toEpochMilli() }
        runCatching {
            if (raw.length >= 10) {
                return LocalDate.parse(raw.take(10))
                    .atTime(23, 59)
                    .atZone(zoneId)
                    .toInstant()
                    .toEpochMilli()
            }
        }
        return null
    }

    /**
     * Converts a timestamp in [zoneId] to midnight UTC epoch millis expected by Material 3 DatePicker.
     */
    fun toUtcDatePickerMillis(
        epochMillis: Long,
        zoneId: ZoneId = ZoneId.systemDefault()
    ): Long {
        val localDate = Instant.ofEpochMilli(epochMillis).atZone(zoneId).toLocalDate()
        return localDate.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
    }

    /**
     * Extracts local (hourOfDay, minute) in [zoneId] from an instant timestamp.
     */
    fun extractLocalHourMinute(
        epochMillis: Long,
        zoneId: ZoneId = ZoneId.systemDefault()
    ): Pair<Int, Int> {
        val zdt = Instant.ofEpochMilli(epochMillis).atZone(zoneId)
        return zdt.hour to zdt.minute
    }

    /**
     * Combines Material 3 DatePicker UTC midnight millis with a device-local time in [zoneId],
     * returning the resolved epoch millis and canonical ISO-8601 UTC string for persistence.
     */
    fun combineLocalDateAndTimeToIso(
        utcDatePickerMillis: Long,
        hour: Int,
        minute: Int,
        zoneId: ZoneId = ZoneId.systemDefault()
    ): Pair<Long, String> {
        val localDate = Instant.ofEpochMilli(utcDatePickerMillis)
            .atZone(ZoneOffset.UTC)
            .toLocalDate()
        val localTime = LocalTime.of(hour.coerceIn(0, 23), minute.coerceIn(0, 59))
        val instant = ZonedDateTime.of(localDate, localTime, zoneId).toInstant()
        return instant.toEpochMilli() to instant.toString()
    }

    /**
     * Formats an epoch timestamp with full local date, time, and timezone abbreviation
     * (e.g., "Thu, Dec 3, 2026 · 06:00 PM IST") without truncating critical cutoff details.
     */
    fun formatLocalDeadlineWithZone(
        epochMillis: Long,
        zoneId: ZoneId = ZoneId.systemDefault(),
        locale: Locale = Locale.getDefault()
    ): String {
        val formatter = DateTimeFormatter.ofPattern("EEE, MMM d, yyyy 'at' hh:mm a z", locale)
        return formatter.format(Instant.ofEpochMilli(epochMillis).atZone(zoneId))
    }

    fun formatLocalDateShort(
        epochMillis: Long,
        zoneId: ZoneId = ZoneId.systemDefault(),
        locale: Locale = Locale.getDefault()
    ): String {
        val formatter = DateTimeFormatter.ofPattern("EEE, MMM d, yyyy", locale)
        return formatter.format(Instant.ofEpochMilli(epochMillis).atZone(zoneId))
    }

    fun formatLocalTimeWithZone(
        epochMillis: Long,
        zoneId: ZoneId = ZoneId.systemDefault(),
        locale: Locale = Locale.getDefault()
    ): String {
        val formatter = DateTimeFormatter.ofPattern("hh:mm a z", locale)
        return formatter.format(Instant.ofEpochMilli(epochMillis).atZone(zoneId))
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
