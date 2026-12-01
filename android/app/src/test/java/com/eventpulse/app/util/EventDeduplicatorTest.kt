package com.eventpulse.app.util

import com.eventpulse.app.data.local.EventEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class EventDeduplicatorTest {

    private fun sampleEvent(
        id: String = "1",
        title: String = "Infosys Campus Placement Drive",
        organizer: String = "Infosys",
        eventType: String = "placement",
        deadlineTimestamp: Long = 1_800_000_000_000L,
        applyUrl: String? = null,
        isApplied: Boolean = false
    ) = EventEntity(
        id = id,
        title = title,
        organizer = organizer,
        eventType = eventType,
        deadlineTimestamp = deadlineTimestamp,
        deadlineFormatted = "Mon, Nov 30 at 05:00 PM",
        applyUrl = applyUrl,
        isApplied = isApplied
    )

    @Test
    fun `matches duplicate notification for same company with reminder phrasing`() {
        val existing = sampleEvent(
            id = "e1",
            title = "Infosys Placement Drive - Register Now",
            organizer = "Infosys Limited"
        )
        val incoming = sampleEvent(
            id = "e2",
            title = "Reminder: Last chance for Infosys Hiring",
            organizer = "Infosys",
            deadlineTimestamp = existing.deadlineTimestamp + 3_600_000L
        )

        val match = EventDeduplicator.findDuplicate(incoming, listOf(existing))
        assertNotNull(match)
        assertEquals("e1", match?.id)
    }

    @Test
    fun `matches duplicate when already applied so alarms are not recreated`() {
        val existing = sampleEvent(
            id = "applied-1",
            title = "TCS Ninja Drive",
            organizer = "TCS",
            isApplied = true
        )
        val incoming = sampleEvent(
            id = "new-2",
            title = "Urgent Update: TCS Ninja Drive closes today",
            organizer = "TCS"
        )

        val match = EventDeduplicator.findDuplicate(incoming, listOf(existing))
        assertNotNull(match)
        assertEquals("applied-1", match?.id)
    }

    @Test
    fun `matches duplicate by identical apply url even with different title`() {
        val existing = sampleEvent(
            id = "e1",
            title = "Campus Opportunity",
            organizer = "Placement Organizer",
            applyUrl = "https://portal.example.com/drives/123/"
        )
        val incoming = sampleEvent(
            id = "e2",
            title = "Reminder: Register before 5 PM",
            organizer = "General Organizer",
            applyUrl = "https://portal.example.com/drives/123"
        )

        val match = EventDeduplicator.findDuplicate(incoming, listOf(existing))
        assertNotNull(match)
        assertEquals("e1", match?.id)
    }

    @Test
    fun `does not treat different companies as duplicates`() {
        val existing = sampleEvent(
            id = "e1",
            title = "Google SWE Internship",
            organizer = "Google"
        )
        val incoming = sampleEvent(
            id = "e2",
            title = "Microsoft SWE Internship",
            organizer = "Microsoft"
        )

        val match = EventDeduplicator.findDuplicate(incoming, listOf(existing))
        assertNull(match)
    }

    @Test
    fun `does not treat same company drive next month as duplicate`() {
        val existing = sampleEvent(
            id = "e1",
            title = "Amazon Placement Drive",
            organizer = "Amazon",
            deadlineTimestamp = 1_800_000_000_000L
        )
        val incoming = sampleEvent(
            id = "e2",
            title = "Amazon Placement Drive",
            organizer = "Amazon",
            deadlineTimestamp = 1_800_000_000_000L + 15L * 24 * 3600 * 1000
        )

        val match = EventDeduplicator.findDuplicate(incoming, listOf(existing))
        assertNull(match)
    }

    @Test
    fun `matches repeated campus portal COMPETETIVE EVENT IBM notifications`() {
        val existing = sampleEvent(
            id = "ibm-1",
            title = "COMPETETIVE EVENT - IBM",
            organizer = "IBM",
            eventType = "general",
            deadlineTimestamp = 1_796_283_000_000L
        )
        val incoming = sampleEvent(
            id = "ibm-2",
            title = "COMPETETIVE EVENT - IBM",
            organizer = "IBM",
            eventType = "general",
            deadlineTimestamp = 1_796_283_000_000L
        )

        val match = EventDeduplicator.findDuplicate(incoming, listOf(existing))
        assertNotNull(match)
        assertEquals("ibm-1", match?.id)
    }
}
