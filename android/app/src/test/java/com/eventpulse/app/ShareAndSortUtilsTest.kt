package com.eventpulse.app

import com.eventpulse.app.data.local.EventEntity
import com.eventpulse.app.util.ScheduleSortOption
import com.eventpulse.app.util.ScheduleSortUtils
import com.eventpulse.app.util.ShareUtils
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ShareAndSortUtilsTest {

    @Test
    fun testShareUtils_buildsCleanConciseSummary() {
        val event = EventEntity(
            id = "s1",
            title = "NexaCloud Drive",
            organizer = "NexaCloud Technologies",
            eventType = "placement",
            deadlineTimestamp = System.currentTimeMillis() + 3600_000L,
            deadlineFormatted = "Today at 09:00 PM",
            packageInfo = "₹24 LPA",
            applyUrl = "https://careers.nexacloud.example"
        )
        val summary = ShareUtils.buildSummaryText(event)
        assertTrue(summary.contains("NexaCloud Drive"))
        assertTrue(summary.contains("Cutoff:"))
        assertTrue(summary.contains("Package: ₹24 LPA"))
        assertTrue(summary.contains("Apply: https://careers.nexacloud.example"))
    }

    @Test
    fun testSortUtils_highestCtcOrdersProperly() {
        val now = System.currentTimeMillis()
        val e1 = EventEntity("1", "Role A", "Org", "placement", now + 10000L, "Later", packageInfo = "₹12 LPA")
        val e2 = EventEntity("2", "Role B", "Org", "placement", now + 50000L, "Later", packageInfo = "₹32.5 LPA")
        val e3 = EventEntity("3", "Workshop", "Org", "workshop", now + 5000L, "Soonest", packageInfo = null)

        val sorted = ScheduleSortUtils.sortEvents(listOf(e1, e2, e3), ScheduleSortOption.HIGHEST_CTC)
        assertEquals(listOf("2", "1", "3"), sorted.map { it.id })
    }

    @Test
    fun testSortUtils_ignoresNonCtcPrizeStringsAndWordSubstrings() {
        val now = System.currentTimeMillis()
        val job = EventEntity("1", "Role A", "Org", "placement", now + 20000L, "Later", packageInfo = "₹32 LPA")
        val hackathon = EventEntity("2", "Hack", "Org", "hackathon", now + 10000L, "Soon", packageInfo = "$5,000 Prize Pool")
        val deploymentNote = EventEntity("3", "Workshop", "Org", "workshop", now + 30000L, "Later", packageInfo = "Deployment Certificate")

        val sorted = ScheduleSortUtils.sortEvents(listOf(hackathon, deploymentNote, job), ScheduleSortOption.HIGHEST_CTC)
        assertEquals(listOf("1", "2", "3"), sorted.map { it.id })
    }
}
