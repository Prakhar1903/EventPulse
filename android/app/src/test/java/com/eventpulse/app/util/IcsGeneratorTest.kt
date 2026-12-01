package com.eventpulse.app.util

import com.eventpulse.app.data.local.EventEntity
import org.junit.Assert.assertTrue
import org.junit.Test

class IcsGeneratorTest {

    @Test
    fun `buildIcsContent produces valid VCALENDAR VEVENT with escaped fields`() {
        val event = EventEntity(
            id = "evt-42",
            title = "Infosys Drive, Phase 1",
            organizer = "Infosys Ltd",
            eventType = "placement",
            deadlineTimestamp = 1_796_000_000_000L,
            deadlineFormatted = "Mon, Nov 30 at 05:00 PM",
            venue = "Block A; Room 101",
            applyUrl = "https://careers.infosys.example/apply",
            packageInfo = "9.5 LPA"
        )

        val ics = IcsGenerator.buildIcsContent(event, nowMillis = 1_795_900_000_000L)
        assertTrue(ics.contains("BEGIN:VCALENDAR"))
        assertTrue(ics.contains("BEGIN:VEVENT"))
        assertTrue(ics.contains("UID:evt-42@eventpulse.app"))
        assertTrue(ics.contains("SUMMARY:Infosys Drive\\, Phase 1"))
        assertTrue(ics.contains("LOCATION:Block A\\; Room 101"))
        assertTrue(ics.contains("URL:https://careers.infosys.example/apply"))
        assertTrue(ics.contains("END:VEVENT"))
        assertTrue(ics.contains("END:VCALENDAR"))
    }
}
