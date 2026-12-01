package com.eventpulse.app.util

import com.eventpulse.app.data.local.CustomAlarmEntity
import com.eventpulse.app.data.local.EventEntity
import com.eventpulse.app.data.local.MonitoredAppEntity
import com.eventpulse.app.data.local.PlacementStage
import com.eventpulse.app.data.local.StudentProfile
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PlacementStageAndBackupTest {

    @Test
    fun placementStage_cyclesFullPipelineOrder() {
        assertEquals(PlacementStage.APPLIED, PlacementStage.SAVED.nextStage())
        assertEquals(PlacementStage.OA_TEST, PlacementStage.APPLIED.nextStage())
        assertEquals(PlacementStage.INTERVIEW, PlacementStage.OA_TEST.nextStage())
        assertEquals(PlacementStage.RESULT, PlacementStage.INTERVIEW.nextStage())
        assertEquals(PlacementStage.SAVED, PlacementStage.RESULT.nextStage())

        assertFalse(PlacementStage.SAVED.isTrackedActiveSubmission)
        assertTrue(PlacementStage.APPLIED.isTrackedActiveSubmission)
        assertTrue(PlacementStage.OA_TEST.isTrackedActiveSubmission)
        assertTrue(PlacementStage.INTERVIEW.isTrackedActiveSubmission)
        assertTrue(PlacementStage.RESULT.isTrackedActiveSubmission)
    }

    @Test
    fun placementStage_fromKeyFallsBackUsingLegacyAppliedFlag() {
        assertEquals(PlacementStage.INTERVIEW, PlacementStage.fromKey("interview", false))
        assertEquals(PlacementStage.APPLIED, PlacementStage.fromKey(null, true))
        assertEquals(PlacementStage.SAVED, PlacementStage.fromKey("unknown", false))
    }

    @Test
    fun backupSerializer_roundTripsEventsStagesNotesAndProfile() {
        val sampleEvent = EventEntity(
            id = "evt_1",
            title = "Atlassian Software Engineer Drive",
            organizer = "Atlassian",
            eventType = "placement",
            deadlineTimestamp = 1800000000000L,
            deadlineFormatted = "Dec 5 at 6:00 pm",
            packageInfo = "₹28 LPA",
            isApplied = true,
            pipelineStage = PlacementStage.INTERVIEW.storageKey,
            notes = "Prepare system design round",
            isPendingAi = true,
            pendingImagePath = "/tmp/draft.jpg"
        )
        val alarm = CustomAlarmEntity(
            id = "alarm_1",
            eventId = "evt_1",
            triggerTimestamp = 1800000000000L - 3600_000L,
            stage = 3,
            label = "INTERVIEW REMINDER"
        )
        val app = MonitoredAppEntity("com.whatsapp", "WhatsApp", true)
        val profile = StudentProfile(branch = "CSE", cgpa = 8.4f, graduationYear = 2027)

        val backup = EventPulseBackup(
            events = listOf(sampleEvent),
            customAlarms = listOf(alarm),
            monitoredApps = listOf(app),
            studentProfile = profile
        )

        val json = EventBackupSerializer.toJson(backup)
        val restored = EventBackupSerializer.fromJson(json)

        assertEquals(1, restored.events.size)
        val restoredEvent = restored.events.first()
        assertEquals(PlacementStage.INTERVIEW.storageKey, restoredEvent.pipelineStage)
        assertTrue(restoredEvent.isApplied)
        assertEquals("Prepare system design round", restoredEvent.notes)
        assertFalse(restoredEvent.isPendingAi)
        assertEquals(1, restored.customAlarms.size)
        assertEquals(1, restored.monitoredApps.size)
        assertNotNull(restored.studentProfile)
        assertEquals("CSE", restored.studentProfile?.branch)
        assertEquals(8.4f, restored.studentProfile?.cgpa)
    }

    @Test(expected = IllegalArgumentException::class)
    fun backupSerializer_rejectsEmptyOrInvalidInput() {
        EventBackupSerializer.fromJson("   ")
    }
}
