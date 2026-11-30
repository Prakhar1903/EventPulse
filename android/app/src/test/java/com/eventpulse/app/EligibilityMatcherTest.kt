package com.eventpulse.app

import com.eventpulse.app.data.local.EventEntity
import com.eventpulse.app.data.local.StudentProfile
import com.eventpulse.app.util.EligibilityMatcher
import com.eventpulse.app.util.EligibilityVerdict
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class EligibilityMatcherTest {

    private fun sampleDrive(eligibility: String?): EventEntity {
        return EventEntity(
            id = "e1",
            title = "NexaCloud Campus Drive",
            organizer = "NexaCloud",
            eventType = "placement",
            deadlineTimestamp = System.currentTimeMillis() + 86400000L,
            deadlineFormatted = "Tomorrow",
            eligibility = eligibility
        )
    }

    @Test
    fun testUnconfiguredProfile_returnsNotEvaluated() {
        val verdict = EligibilityMatcher.evaluate(
            sampleDrive("B.Tech CSE/IT 2026 • 7.5+ CGPA • Zero Backlogs"),
            StudentProfile()
        )
        assertEquals(EligibilityVerdict.NotEvaluated, verdict)
    }

    @Test
    fun testMatchingProfile_returnsEligible() {
        val profile = StudentProfile(
            branch = "CSE",
            cgpa = 8.2f,
            graduationYear = 2026,
            hasActiveBacklogs = false
        )
        val verdict = EligibilityMatcher.evaluate(
            sampleDrive("B.Tech CSE/IT/ECE 2026 • 7.5+ CGPA • Zero Backlogs"),
            profile
        )
        assertTrue(verdict is EligibilityVerdict.Eligible)
    }

    @Test
    fun testLowCgpa_returnsCheckNeeded() {
        val profile = StudentProfile(
            branch = "CSE",
            cgpa = 6.9f,
            graduationYear = 2026,
            hasActiveBacklogs = false
        )
        val verdict = EligibilityMatcher.evaluate(
            sampleDrive("B.Tech CSE/IT 2026 • 7.5+ CGPA • Zero Backlogs"),
            profile
        )
        assertTrue(verdict is EligibilityVerdict.CheckNeeded)
        assertTrue((verdict as EligibilityVerdict.CheckNeeded).reason.contains("7.5"))
    }

    @Test
    fun testActiveBacklogs_returnsCheckNeeded() {
        val profile = StudentProfile(
            branch = "CSE",
            cgpa = 8.5f,
            graduationYear = 2026,
            hasActiveBacklogs = true
        )
        val verdict = EligibilityMatcher.evaluate(
            sampleDrive("B.Tech CSE 2026 • Zero Backlogs"),
            profile
        )
        assertTrue(verdict is EligibilityVerdict.CheckNeeded)
        assertTrue((verdict as EligibilityVerdict.CheckNeeded).reason.contains("backlog", ignoreCase = true))
    }

    @Test
    fun testWrongBranch_returnsCheckNeeded() {
        val profile = StudentProfile(
            branch = "MECH",
            cgpa = 8.5f,
            graduationYear = 2026,
            hasActiveBacklogs = false
        )
        val verdict = EligibilityMatcher.evaluate(
            sampleDrive("B.Tech CSE/IT 2026 • 7.0+ CGPA"),
            profile
        )
        assertTrue(verdict is EligibilityVerdict.CheckNeeded)
    }

    @Test
    fun testMissingCgpaAgainstCgpaRule_returnsCheckNeeded() {
        val profile = StudentProfile(branch = "CSE", cgpa = null, graduationYear = 2026)
        val verdict = EligibilityMatcher.evaluate(
            sampleDrive("B.Tech CSE 2026 • 8.0+ CGPA"),
            profile
        )
        assertTrue(verdict is EligibilityVerdict.CheckNeeded)
    }

    @Test
    fun testAiDsOnlyDrive_rejectsMechBranch() {
        val profile = StudentProfile(branch = "MECH", cgpa = 8.5f, graduationYear = 2026)
        val verdict = EligibilityMatcher.evaluate(
            sampleDrive("B.Tech AI/DS 2026"),
            profile
        )
        assertTrue(verdict is EligibilityVerdict.CheckNeeded)
    }
}
