package com.eventpulse.app

import com.eventpulse.app.capture.DeadlineParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar

class DeadlineParserTest {

    @Test
    fun testParse_hackathonWithDateAndUrl() {
        val title = "Smart India Hackathon 2026"
        val body = "Register by Nov 28 2026 05:00 PM. Apply at https://sih.gov.in"

        val result = DeadlineParser.parse(title, body)
        assertNotNull(result)
        assertEquals("Hackathon", result?.category)
        assertEquals("https://sih.gov.in", result?.applyUrl)
        assertTrue(result!!.deadlineMillis > 0)
    }

    @Test
    fun testParse_placementWithLpaPackage() {
        val title = "Google - Placement Drive"
        val body = "Eligibility: 7.0 CGPA. Package: 32.5 LPA. Last date Dec 05 2026 11:59 PM."

        val result = DeadlineParser.parse(title, body)
        assertNotNull(result)
        assertEquals("Placement", result?.category)
        assertEquals("32.5 LPA", result?.packageInfo)
        assertTrue(result!!.deadlineMillis > 0)
    }

    @Test
    fun testExtractPackage_variousFormats() {
        assertEquals("14 LPA", DeadlineParser.extractPackage("CTC: 14 LPA for shortlisted candidates"))
        assertEquals("12.5 LPA", DeadlineParser.extractPackage("Package of 12.5 LPA announced"))
        assertEquals("₹45,000", DeadlineParser.extractPackage("Stipend: ₹ 45,000 per month"))
    }

    @Test
    fun testParse_dateWithoutYearAndWithRelativeCue() {
        val fixedNow = Calendar.getInstance().apply {
            set(2026, Calendar.NOVEMBER, 25, 10, 0, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis

        val tsDayMonth = DeadlineParser.extractDeadlineTimestamp("Registration closes on 28 Nov at 5:30 PM", fixedNow)
        assertNotNull(tsDayMonth)
        val cal1 = Calendar.getInstance().apply { timeInMillis = tsDayMonth!! }
        assertEquals(2026, cal1.get(Calendar.YEAR))
        assertEquals(Calendar.NOVEMBER, cal1.get(Calendar.MONTH))
        assertEquals(28, cal1.get(Calendar.DAY_OF_MONTH))
        assertEquals(17, cal1.get(Calendar.HOUR_OF_DAY))
        assertEquals(30, cal1.get(Calendar.MINUTE))

        val tsNumericTime = DeadlineParser.extractDeadlineTimestamp("Last date 29/11/2026, 04:15 PM", fixedNow)
        assertNotNull(tsNumericTime)
        val cal2 = Calendar.getInstance().apply { timeInMillis = tsNumericTime!! }
        assertEquals(29, cal2.get(Calendar.DAY_OF_MONTH))
        assertEquals(16, cal2.get(Calendar.HOUR_OF_DAY))
        assertEquals(15, cal2.get(Calendar.MINUTE))
    }

    @Test
    fun testParse_campusCircularWithoutCtc() {
        val result = DeadlineParser.parse(
            title = "Circular Notice",
            text = "Shortlisted students must complete online assessment before tomorrow 10:00 AM"
        )
        assertNotNull(result)
        assertTrue(result!!.deadlineMillis > 0)
    }

    @Test
    fun testParse_ignoresOwnConfirmationNotification() {
        val result = DeadlineParser.parse(
            title = "Deadline Tracked: NexaCloud Drive",
            text = "Cutoff: Nov 28, 2026"
        )
        assertNull(result)
    }

    @Test
    fun testExtractUrl_normalizesShortlinksStripsPunctuationAndSkipsEmails() {
        assertEquals(
            "https://forms.gle/abc123",
            DeadlineParser.extractUrl("Register at forms.gle/abc123. Contact hr@company.com")
        )
        assertEquals(
            "https://www.atlassian.com/students",
            DeadlineParser.extractUrl("Apply via www.atlassian.com/students, before 5 PM")
        )
        assertEquals(
            "https://unstop.com/hackathons/hack2026",
            DeadlineParser.extractUrl("Link: (https://unstop.com/hackathons/hack2026).")
        )
        assertNull(DeadlineParser.extractUrl("Reach out to careers@example.com or tel:+919999999999"))
    }
}
