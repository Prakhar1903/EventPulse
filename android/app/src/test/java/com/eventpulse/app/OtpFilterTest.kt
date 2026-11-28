package com.eventpulse.app

import com.eventpulse.app.capture.EventNotificationListener
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class OtpFilterTest {

    private val pattern = EventNotificationListener.SENSITIVE_EXCLUSION_PATTERN

    @Test
    fun testSensitiveMessages_areMatchedAndFiltered() {
        val otpTexts = listOf(
            "Your HDFC Bank OTP is 482910. Do not share it with anyone.",
            "SBI: INR 2,450.00 debited from a/c **4321 on 23-Nov-26 via UPI ref 8472910.",
            "Your Google verification code is 849201",
            "One-time password for your college portal login is 9481.",
            "Available balance is Rs 14,200.00 in acct ending 1234."
        )

        otpTexts.forEach { text ->
            assertTrue("Expected text to be flagged as sensitive: $text", pattern.matcher(text).find())
        }
    }

    @Test
    fun testLegitimateEventNotifications_areNotFiltered() {
        val eventTexts = listOf(
            "Smart India Hackathon 2026: Registration deadline tomorrow at 5:00 PM.",
            "Google Campus Drive: Apply before 25 Nov 2026 for SWE roles (Package 32.5 LPA).",
            "AWS Cloud Workshop announced! Register by Friday 6 PM on the student portal.",
            "Codeforces Round #980 starts tonight at 8 PM. Closes on 10 mins before.",
            "Assignment submission due date extended to 28 Nov 2026."
        )

        eventTexts.forEach { text ->
            assertFalse("Expected text NOT to be flagged as sensitive: $text", pattern.matcher(text).find())
        }
    }
}
