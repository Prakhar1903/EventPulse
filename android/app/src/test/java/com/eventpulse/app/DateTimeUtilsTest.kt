package com.eventpulse.app

import com.eventpulse.app.util.DateTimeUtils
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.text.SimpleDateFormat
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
    fun testParseIsoToEpochMillis_handlesOffsetsAndLocalDateTime() {
        val utc = DateTimeUtils.parseIsoToEpochMillis("2026-12-03T18:00:00Z")
        val ist = DateTimeUtils.parseIsoToEpochMillis("2026-12-03T23:30:00+05:30")
        assertEquals(utc, ist)

        val localDt = DateTimeUtils.parseIsoToEpochMillis("2026-12-03T18:00:00")
        assertTrue(localDt != null && localDt > 0L)
    }

    @Test
    fun testFormatIsoDeadlineDisplay_includesTime() {
        val formatted = DateTimeUtils.formatIsoDeadlineDisplay("2026-12-03T18:00:00Z")
        assertTrue("Expected formatted display to include time ('at')", formatted.contains(" at "))
    }
}
