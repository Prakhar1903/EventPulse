package com.eventpulse.app

import com.eventpulse.app.util.DateTimeUtils
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.text.SimpleDateFormat
import java.time.Instant
import java.time.ZoneId
import java.util.Date
import java.util.Locale

class DateTimeUtilsTest {

    @Test
    fun testFormatDiscoverDate_dateOnly() {
        val iso = "2026-12-03"
        val formatted = DateTimeUtils.formatDiscoverDate(iso)
        assertEquals("Dec 3, 2026", formatted)
    }

    @Test
    fun testFormatDiscoverDate_fullIso() {
        val iso = "2026-12-03T18:00:00Z"
        val formatted = DateTimeUtils.formatDiscoverDate(iso)
        assertTrue(formatted.startsWith("Dec 3, 2026") || formatted.startsWith("Dec 4, 2026"))
    }

    @Test
    fun testSingleSourceOfTruth_deadlinesAndAlarms() {
        // Assume a deadline exactly 2 hours from now
        val now = System.currentTimeMillis()
        val deadlineMillis = now + 2 * 3600 * 1000L

        // Registration cutoff string
        val cutoffDisplay = DateTimeUtils.formatDeadlineDisplay(deadlineMillis)
        assertTrue("Cutoff must start with Today at", cutoffDisplay.startsWith("Today at"))

        // Alarms: 2h before (Stage 1) and 1h before (Stage 2)
        val stage1AlarmTime = DateTimeUtils.formatAlarmTime(deadlineMillis, 120)
        val stage2AlarmTime = DateTimeUtils.formatAlarmTime(deadlineMillis, 60)

        val expectedStage1 = SimpleDateFormat("hh:mm a", Locale.getDefault()).format(Date(now))
        val expectedStage2 = SimpleDateFormat("hh:mm a", Locale.getDefault()).format(Date(now + 3600 * 1000L))

        assertEquals("Stage 1 alarm must match 2 hours prior", expectedStage1, stage1AlarmTime)
        assertEquals("Stage 2 alarm must match 1 hour prior", expectedStage2, stage2AlarmTime)
    }

    @Test
    fun testIsTodayAndTomorrow() {
        val now = System.currentTimeMillis()
        assertTrue(DateTimeUtils.isToday(now))
        assertTrue(DateTimeUtils.isTomorrow(now + 86400000L))
    }

    @Test
    fun testGetAlarmSummary_dynamicOffsetsAndPastChecking() {
        val now = 1000000000000L
        // Deadline is 90 minutes in the future
        val deadline = now + (90 * 60 * 1000L)

        // Stage 1 configured for 120 minutes (which is 30 minutes in the past!)
        // Stage 2 configured for 30 minutes (which is 60 minutes in the future!)
        val summary = DateTimeUtils.getAlarmSummary(
            deadlineTimestamp = deadline,
            stage1OffsetMinutes = 120,
            stage2OffsetMinutes = 30,
            now = now
        )

        // Stage 1 should be marked isPast = true
        assertTrue("Stage 1 (120m before 90m deadline) must be in the past", summary.stage1.isPast)
        assertEquals("2h before", summary.stage1.label)

        // Stage 2 should be marked isPast = false
        assertTrue("Stage 2 (30m before 90m deadline) must be in the future", !summary.stage2.isPast)
        assertEquals("30m before", summary.stage2.label)
    }

    @Test
    fun testParseDeadlineIsoToMillis_handlesFormatsAndInvalidInputs() {
        val ist = ZoneId.of("Asia/Kolkata")
        assertEquals(
            Instant.parse("2026-12-03T12:30:00Z").toEpochMilli(),
            DateTimeUtils.parseDeadlineIsoToMillis("2026-12-03T18:00:00+05:30", ist)
        )
        assertEquals(
            Instant.parse("2026-12-03T12:30:00Z").toEpochMilli(),
            DateTimeUtils.parseDeadlineIsoToMillis("2026-12-03T12:30:00Z", ist)
        )
        assertEquals(
            Instant.parse("2026-12-03T18:29:00Z").toEpochMilli(),
            DateTimeUtils.parseDeadlineIsoToMillis("2026-12-03", ist)
        )
        assertEquals(null, DateTimeUtils.parseDeadlineIsoToMillis("invalid-date", ist))
        assertEquals(null, DateTimeUtils.parseDeadlineIsoToMillis("  ", ist))
    }

    @Test
    fun testCombineLocalDateAndTimeToIso_preservesLocalCalendarDayAcrossTimezones() {
        val ist = ZoneId.of("Asia/Kolkata")
        // Dec 15, 2026 01:15 AM IST = Dec 14, 2026 19:45 UTC (crosses UTC date boundary)
        val initialMillis = Instant.parse("2026-12-14T19:45:00Z").toEpochMilli()

        val utcDateMillis = DateTimeUtils.toUtcDatePickerMillis(initialMillis, ist)
        val (hour, minute) = DateTimeUtils.extractLocalHourMinute(initialMillis, ist)
        assertEquals(1, hour)
        assertEquals(15, minute)

        val (combinedMillis, iso) = DateTimeUtils.combineLocalDateAndTimeToIso(
            utcDatePickerMillis = utcDateMillis,
            hour = 18,
            minute = 30,
            zoneId = ist
        )

        // Dec 15, 2026 18:30 IST = Dec 15, 2026 13:00 UTC
        assertEquals("2026-12-15T13:00:00Z", iso)
        assertEquals(Instant.parse("2026-12-15T13:00:00Z").toEpochMilli(), combinedMillis)

        // Also check negative offset timezone (America/New_York EST = -05:00)
        val ny = ZoneId.of("America/New_York")
        val nyUtcDate = DateTimeUtils.toUtcDatePickerMillis(
            Instant.parse("2026-12-15T04:00:00Z").toEpochMilli(), // Dec 14 23:00 EST
            ny
        )
        val (_, nyIso) = DateTimeUtils.combineLocalDateAndTimeToIso(nyUtcDate, 21, 0, ny)
        assertEquals("2026-12-15T02:00:00Z", nyIso) // Dec 14 21:00 EST
    }

    @Test
    fun testFormatLocalDeadlineWithZone_includesLocalDateAndZone() {
        val ist = ZoneId.of("Asia/Kolkata")
        val millis = Instant.parse("2026-12-03T12:30:00Z").toEpochMilli()
        val formatted = DateTimeUtils.formatLocalDeadlineWithZone(millis, ist, Locale.US)
        assertTrue(formatted.contains("Dec 3, 2026"))
        assertTrue(formatted.contains("06:00 PM"))
        assertTrue(formatted.contains("IST"))
    }
}
