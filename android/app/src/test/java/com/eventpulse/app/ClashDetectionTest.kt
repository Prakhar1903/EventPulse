package com.eventpulse.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ClashDetectionTest {

    data class MockEvent(val id: String, val title: String, val deadline: Long)

    private fun findClashes(targetTime: Long, existingEvents: List<MockEvent>, windowMillis: Long = 3600000L): List<MockEvent> {
        val start = targetTime - windowMillis
        val end = targetTime + windowMillis
        return existingEvents.filter { it.deadline in start..end }
    }

    @Test
    fun testClashDetection_within60Minutes() {
        val baseTime = 1700000000000L
        val event1 = MockEvent("1", "Hackathon A", baseTime)
        val event2 = MockEvent("2", "Placement Test B", baseTime + (30 * 60 * 1000L)) // +30 mins
        val event3 = MockEvent("3", "Workshop C", baseTime + (120 * 60 * 1000L)) // +120 mins

        val existing = listOf(event1, event3)
        val clashes = findClashes(event2.deadline, existing)

        assertEquals(1, clashes.size)
        assertEquals("Hackathon A", clashes[0].title)
    }

    @Test
    fun testNoClash_outsideWindow() {
        val baseTime = 1700000000000L
        val event1 = MockEvent("1", "Hackathon A", baseTime)
        val event2 = MockEvent("2", "Contest B", baseTime + (90 * 60 * 1000L)) // +90 mins

        val clashes = findClashes(event2.deadline, listOf(event1))
        assertTrue(clashes.isEmpty())
    }
}
