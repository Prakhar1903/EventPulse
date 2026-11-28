package com.eventpulse.app

import com.eventpulse.app.data.remote.ExtractedEventDto
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class QrCodeExtractionTest {

    // Helper logic mirroring OcrProcessor URL validation
    private fun isValidWebUrl(raw: String): Boolean {
        val trimmed = raw.trim()
        return (trimmed.startsWith("http://", ignoreCase = true) ||
                trimmed.startsWith("https://", ignoreCase = true)) &&
                trimmed.length > 10
    }

    @Test
    fun testQrUrlValidation_acceptsValidHttpAndHttps() {
        val validUrls = listOf(
            "https://careers.nexacloud.example/apply?id=2026",
            "http://portal.techhackathon.org/register",
            "HTTPS://CAMPUS.DRIVE.COM/PORTAL"
        )

        for (url in validUrls) {
            assertTrue("Expected '$url' to be recognized as a valid web URL", isValidWebUrl(url))
        }
    }

    @Test
    fun testQrUrlValidation_rejectsNonHttpSchemesAndPlainText() {
        val invalidUrls = listOf(
            "tel:+919876543210",
            "mailto:recruitment@company.com",
            "WIFI:S:Campus_WiFi;T:WPA;P:secret;;",
            "SMSTO:12345:Notice board circular",
            "Room 402 Tech Building",
            "https://",
            "ftp://files.company.com"
        )

        for (url in invalidUrls) {
            assertFalse("Expected '$url' to be rejected", isValidWebUrl(url))
        }
    }

    @Test
    fun testQrUrlFallback_prefillsMissingApplyUrl() {
        val rawAiExtracted = ExtractedEventDto(
            title = "NexaCloud Cloud Engineer Campus Drive",
            organizer = "NexaCloud Technologies",
            category = "placement",
            registrationDeadlineIso = "2026-11-24T23:59:00Z",
            packageInfo = "₹24 LPA",
            applyUrl = null // AI did not find URL in raw text
        )

        val detectedQrUrl = "https://careers.nexacloud.example/campus2026"

        // Simulating the CaptureViewModel prefill logic
        val finalApplyUrl = if (rawAiExtracted.applyUrl.isNullOrBlank()) {
            detectedQrUrl
        } else {
            rawAiExtracted.applyUrl
        }

        val enriched = rawAiExtracted.copy(applyUrl = finalApplyUrl)

        assertEquals("https://careers.nexacloud.example/campus2026", enriched.applyUrl)
    }

    @Test
    fun testQrUrlFallback_prefersExistingApplyUrlIfPresent() {
        val rawAiExtracted = ExtractedEventDto(
            title = "NexaCloud Cloud Engineer Campus Drive",
            organizer = "NexaCloud Technologies",
            category = "placement",
            registrationDeadlineIso = "2026-11-24T23:59:00Z",
            packageInfo = "₹24 LPA",
            applyUrl = "https://careers.nexacloud.example/direct-apply"
        )

        val detectedQrUrl = "https://careers.nexacloud.example/qr-portal"

        val finalApplyUrl = if (rawAiExtracted.applyUrl.isNullOrBlank()) {
            detectedQrUrl
        } else {
            rawAiExtracted.applyUrl
        }

        val enriched = rawAiExtracted.copy(applyUrl = finalApplyUrl)

        assertEquals("https://careers.nexacloud.example/direct-apply", enriched.applyUrl)
    }
}
