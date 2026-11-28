package com.eventpulse.app

import com.eventpulse.app.data.local.CustomAlarmEntity
import com.eventpulse.app.data.local.EventEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AppliedStateTest {

    @Test
    fun testEventEntity_defaultAppliedStateIsFalse() {
        val event = EventEntity(
            id = "drive_101",
            title = "NexaCloud Cloud Engineer Drive",
            organizer = "NexaCloud Technologies",
            eventType = "placement",
            deadlineTimestamp = System.currentTimeMillis() + 86400000L,
            deadlineFormatted = "Tomorrow at 11:59 PM",
            packageInfo = "₹24 LPA",
            eligibility = "B.Tech CSE / IT 2026",
            applyUrl = "https://careers.nexacloud.example"
        )

        assertFalse("New events must have isApplied = false by default", event.isApplied)
        assertNull("New events must have appliedAtMillis = null", event.appliedAtMillis)
    }

    @Test
    fun testMarkAsApplied_preservesEventDetailsWhileChangingStatus() {
        val originalEvent = EventEntity(
            id = "drive_102",
            title = "NexaCloud Cloud Engineer Drive",
            organizer = "NexaCloud Technologies",
            eventType = "placement",
            deadlineTimestamp = System.currentTimeMillis() + 86400000L,
            deadlineFormatted = "Tomorrow at 11:59 PM",
            packageInfo = "₹24 LPA",
            eligibility = "B.Tech CSE / IT 2026",
            applyUrl = "https://careers.nexacloud.example",
            isApplied = false,
            appliedAtMillis = null
        )

        val appliedTimestamp = System.currentTimeMillis()
        val appliedEvent = originalEvent.copy(
            isApplied = true,
            appliedAtMillis = appliedTimestamp
        )

        assertTrue(appliedEvent.isApplied)
        assertEquals(appliedTimestamp, appliedEvent.appliedAtMillis)

        // Event core details MUST remain completely intact
        assertEquals(originalEvent.id, appliedEvent.id)
        assertEquals(originalEvent.title, appliedEvent.title)
        assertEquals(originalEvent.packageInfo, appliedEvent.packageInfo)
        assertEquals(originalEvent.eligibility, appliedEvent.eligibility)
        assertEquals(originalEvent.applyUrl, appliedEvent.applyUrl)
        assertEquals(originalEvent.deadlineTimestamp, appliedEvent.deadlineTimestamp)
    }

    @Test
    fun testUnmarkAsApplied_restoresUnappliedState() {
        val appliedEvent = EventEntity(
            id = "drive_103",
            title = "HackIndia 2026",
            organizer = "HackIndia",
            eventType = "hackathon",
            deadlineTimestamp = System.currentTimeMillis() + 86400000L,
            deadlineFormatted = "Tomorrow at 06:00 PM",
            isApplied = true,
            appliedAtMillis = System.currentTimeMillis()
        )

        val unappliedEvent = appliedEvent.copy(
            isApplied = false,
            appliedAtMillis = null
        )

        assertFalse(unappliedEvent.isApplied)
        assertNull(unappliedEvent.appliedAtMillis)
        assertEquals(appliedEvent.id, unappliedEvent.id)
    }
}
