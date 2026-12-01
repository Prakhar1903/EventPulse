package com.eventpulse.app

import com.eventpulse.app.capture.NotificationTextHelper
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class NotificationExtractionTest {

    @Test
    fun testCombineParts_mergesInboxAndBigTextWithoutGenericPlaceholder() {
        val (title, body) = NotificationTextHelper.combineParts(
            title = "Campus Announcements",
            bigTitle = "Placement Cell Update",
            text = "2 new messages",
            bigText = null,
            subText = "Student Portal",
            textLines = listOf(
                "NexaCloud online assessment closes Nov 28 at 5:00 PM",
                "Apply link: https://careers.nexacloud.example"
            )
        )

        assertEquals("Placement Cell Update", title)
        assertTrue(body.contains("NexaCloud online assessment"))
        assertTrue(body.contains("https://careers.nexacloud.example"))
        assertFalse(body.contains("2 new messages"))
    }

    @Test
    fun testCombineParts_deduplicatesIdenticalTextAndBigText() {
        val (_, body) = NotificationTextHelper.combineParts(
            title = "Circular",
            bigTitle = null,
            text = "Submit assignment before Dec 2 at 6:00 PM",
            bigText = "Submit assignment before Dec 2 at 6:00 PM",
            subText = null
        )

        assertEquals("Submit assignment before Dec 2 at 6:00 PM", body)
    }

    @Test
    fun testSensitiveContentFilter_blocksOtpAndBanking() {
        assertTrue(NotificationTextHelper.isSensitiveContent("Your OTP for login is 481920"))
        assertTrue(NotificationTextHelper.isSensitiveContent("INR 2,500 debited from acct XX1234"))
        assertFalse(NotificationTextHelper.isSensitiveContent("Placement drive registration closes Nov 28 at 5:00 PM"))
    }

    @Test
    fun testDriveOrInternshipFilter_allowsDrivesAndRejectsGeneralNotices() {
        assertTrue(NotificationTextHelper.isDriveOrInternshipNotice("Registered Drive: Infosys", "Closes today at 5 PM"))
        assertTrue(NotificationTextHelper.isDriveOrInternshipNotice("Summer Internship 2026", "Apply before Dec 5"))
        assertTrue(NotificationTextHelper.isDriveOrInternshipNotice("Campus Update", "TCS placement drive registration open"))
        assertFalse(NotificationTextHelper.isDriveOrInternshipNotice("Google Drive", "Rahul shared a file with you on Google Drive"))
        assertFalse(NotificationTextHelper.isDriveOrInternshipNotice("Attendance Alert", "Your attendance is below 75%"))
        assertFalse(NotificationTextHelper.isDriveOrInternshipNotice("Semester Fee Reminder", "Last date to pay fee is Dec 2"))
        assertFalse(NotificationTextHelper.isDriveOrInternshipNotice("Timetable Updated", "Morning lecture rescheduled to 10 AM"))
    }
}
