package com.eventpulse.app.ui.capture

import com.eventpulse.app.data.local.EventEntity
import com.eventpulse.app.data.remote.ExtractedEventDto
import com.eventpulse.app.data.repository.CaptureRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.time.Instant
import java.time.ZoneId

@OptIn(ExperimentalCoroutinesApi::class)
class CaptureReviewTest {

    private val testDispatcher = StandardTestDispatcher()

    @Before
    fun setup() {
        Dispatchers.setMain(testDispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private fun sampleExtracted(
        deadlineIso: String = Instant.ofEpochMilli(System.currentTimeMillis() + 72 * 3600_000L).toString()
    ) = ExtractedEventDto(
        isEventOrDeadline = true,
        title = "AI Extracted Title",
        organizer = "AI Organizer",
        category = "placement",
        registrationDeadlineIso = deadlineIso,
        venue = "Online Portal",
        applyUrl = "https://original.example.com/apply",
        eligibility = "B.Tech CSE",
        packageInfo = "₹24 LPA",
        tags = listOf("Placement", "SDE"),
        confidence = 0.92f,
        extractedVia = "gemini"
    )

    @Test
    fun validator_rejectsBlankTitlePastDeadlineAndInvalidUrls() {
        val now = 2_000_000_000_000L
        val invalidDraft = ReviewDraft(
            title = "   ",
            organizer = "",
            category = "unknown_cat",
            deadlineMillis = now - 60_000L,
            registrationDeadlineIso = Instant.ofEpochMilli(now - 60_000L).toString(),
            applyUrl = "ftp://bad-url.com"
        )

        val errors = CaptureReviewValidator.validate(invalidDraft, nowMillis = now)
        assertTrue(errors.hasErrors)
        assertNotNull(errors.titleError)
        assertNotNull(errors.categoryError)
        assertNotNull(errors.deadlineError)
        assertNotNull(errors.applyUrlError)
    }

    @Test
    fun validator_acceptsBlankUrlOrHttpsUrlAndRejectsMalformedHosts() {
        assertNull(CaptureReviewValidator.validateApplyUrl(""))
        assertNull(CaptureReviewValidator.validateApplyUrl("https://careers.atlassian.com/apply?id=1"))
        assertNull(CaptureReviewValidator.validateApplyUrl("http://localhost:3000/test"))
        assertNotNull(CaptureReviewValidator.validateApplyUrl("careers.atlassian.com"))
        assertNotNull(CaptureReviewValidator.validateApplyUrl("https://has space.com"))
        assertNotNull(CaptureReviewValidator.validateApplyUrl("https://"))
    }

    @Test
    fun validator_buildsCorrectedEventAndTracksUserCorrections() {
        val originalDeadlineIso = "2026-12-20T12:00:00Z"
        val correctedDeadlineMillis = Instant.parse("2026-12-25T14:30:00Z").toEpochMilli()
        val original = sampleExtracted(originalDeadlineIso)

        val editedDraft = ReviewDraft(
            title = "Corrected SDE Drive",
            organizer = "Corrected Hiring Team",
            category = "hackathon",
            deadlineMillis = correctedDeadlineMillis,
            registrationDeadlineIso = "2026-12-25T14:30:00Z",
            applyUrl = "https://corrected.example.org/register"
        )

        val entity = CaptureReviewValidator.buildCorrectedEvent(
            original = original,
            draft = editedDraft,
            rawSnippet = "Original notice text here",
            eventId = "fixed-id",
            createdAt = 12345L
        )

        assertEquals("Corrected SDE Drive", entity.title)
        assertEquals("Corrected Hiring Team", entity.organizer)
        assertEquals("hackathon", entity.eventType)
        assertEquals(correctedDeadlineMillis, entity.deadlineTimestamp)
        assertEquals("2026-12-25T14:30:00Z", entity.registrationDeadlineIso)
        assertEquals("https://corrected.example.org/register", entity.applyUrl)
        // Original non-edited metadata and snippet preserved
        assertEquals("Online Portal", entity.venue)
        assertEquals("₹24 LPA", entity.packageInfo)
        assertEquals("Original notice text here", entity.rawSnippet)

        val corrections = CaptureReviewValidator.buildUserCorrections(original, editedDraft)
        assertNotNull(corrections)
        assertEquals("Corrected SDE Drive", corrections!!["title"])
        assertEquals("hackathon", corrections["category"])
        assertNull(CaptureReviewValidator.buildUserCorrections(original, CaptureReviewValidator.initialDraftFrom(original, ZoneId.of("UTC"))))
    }

    @Test
    fun viewModel_savesCorrectedValuesAndPreventsInvalidSave() = runTest(testDispatcher) {
        val fakeRepo = FakeCaptureRepository(sampleExtracted())
        val viewModel = CaptureViewModel(fakeRepo)

        viewModel.extractAi("Original poster snippet", sourceType = "paste")
        advanceUntilIdle()

        val initialReview = viewModel.uiState.value as CaptureUiState.Review
        assertEquals("AI Extracted Title", initialReview.draft.title)
        assertEquals("Original poster snippet", initialReview.rawSnippet)

        // Try saving with empty title -> blocked with inline error
        viewModel.updateReviewTitle(" ")
        viewModel.saveReviewedEvent()
        val errorReview = viewModel.uiState.value as CaptureUiState.Review
        assertNotNull(errorReview.validationErrors.titleError)
        assertEquals(0, fakeRepo.savedEvents.size)

        // Apply valid corrections including a future deadline
        val correctedDeadline = System.currentTimeMillis() + 96 * 3600_000L
        val correctedIso = Instant.ofEpochMilli(correctedDeadline).toString()
        viewModel.updateReviewTitle("Edited Atlassian Drive")
        viewModel.updateReviewOrganizer("Atlassian Campus")
        viewModel.updateReviewCategory("hackathon")
        viewModel.updateReviewDeadline(correctedDeadline, correctedIso)
        viewModel.updateReviewApplyUrl("https://edited.example.com/form")
        advanceUntilIdle()

        viewModel.saveReviewedEvent()
        advanceUntilIdle()

        val savedState = viewModel.uiState.value as CaptureUiState.Saved
        assertEquals("Edited Atlassian Drive", savedState.eventTitle)
        assertEquals(1, fakeRepo.savedEvents.size)
        val saved = fakeRepo.savedEvents.single()
        assertEquals("Edited Atlassian Drive", saved.title)
        assertEquals("Atlassian Campus", saved.organizer)
        assertEquals("hackathon", saved.eventType)
        assertEquals(correctedDeadline, saved.deadlineTimestamp)
        assertEquals(correctedIso, saved.registrationDeadlineIso)
        assertEquals("https://edited.example.com/form", saved.applyUrl)
    }

    @Test
    fun viewModel_saveFailurePreservesEditsAndSurfacesError() = runTest(testDispatcher) {
        val fakeRepo = FakeCaptureRepository(sampleExtracted(), shouldFailSave = true)
        val viewModel = CaptureViewModel(fakeRepo)

        viewModel.extractAi("Notice body", sourceType = "paste")
        advanceUntilIdle()

        viewModel.updateReviewTitle("Edited Before Failure")
        viewModel.saveReviewedEvent()
        advanceUntilIdle()

        val review = viewModel.uiState.value as CaptureUiState.Review
        assertFalse(review.isSaving)
        assertNotNull(review.saveError)
        assertEquals("Edited Before Failure", review.draft.title)
        assertEquals("AI Extracted Title", review.extracted.title)
    }

    @Test
    fun viewModel_reportAiIssueIncludesOriginalDataAndUserCorrections() = runTest(testDispatcher) {
        val original = sampleExtracted()
        val fakeRepo = FakeCaptureRepository(original)
        val viewModel = CaptureViewModel(fakeRepo)

        viewModel.extractAi("Raw notice", sourceType = "paste")
        advanceUntilIdle()

        viewModel.updateReviewTitle("Corrected Title")
        val review = viewModel.uiState.value as CaptureUiState.Review
        viewModel.reportAiIssue(
            rawSnippet = review.rawSnippet,
            issue = "wrong_deadline",
            comments = "Title was wrong too",
            extracted = review.extracted,
            editedDraft = review.draft
        )
        advanceUntilIdle()

        assertEquals(1, fakeRepo.feedbackCalls.size)
        val fb = fakeRepo.feedbackCalls.single()
        assertEquals("wrong_deadline", fb.issue)
        assertEquals("AI Extracted Title", fb.extractedData["title"])
        assertEquals("Corrected Title", fb.userCorrections?.get("title"))
    }

    @Test
    fun viewModel_fallsBackToTextOrQrUrlWhenAiOmitsLinkAndNormalizesScheme() = runTest(testDispatcher) {
        val extractedWithoutUrl = sampleExtracted().copy(applyUrl = null)
        val fakeRepo = FakeCaptureRepository(extractedWithoutUrl)
        val viewModel = CaptureViewModel(fakeRepo)

        viewModel.extractAi("Submit form via forms.gle/drive2026 before cutoff.", sourceType = "poster")
        advanceUntilIdle()

        val review = viewModel.uiState.value as CaptureUiState.Review
        assertEquals("https://forms.gle/drive2026", review.draft.applyUrl)
        assertEquals("https://forms.gle/drive2026", review.extracted.applyUrl)
    }

    private data class RecordedFeedback(
        val issue: String,
        val extractedData: Map<String, Any?>,
        val userCorrections: Map<String, Any?>?,
        val comments: String?
    )

    private class FakeCaptureRepository(
        private val extractedResponse: ExtractedEventDto,
        private val shouldFailSave: Boolean = false
    ) : CaptureRepository {
        val savedEvents = mutableListOf<EventEntity>()
        val feedbackCalls = mutableListOf<RecordedFeedback>()

        override fun isNetworkConnected(): Boolean = true

        override suspend fun extractFromText(
            rawText: String,
            sourceType: String,
            imageBase64: String?,
            imageMimeType: String?
        ): Result<ExtractedEventDto> = Result.success(extractedResponse)

        override suspend fun checkClashes(
            targetDeadlineMillis: Long,
            excludeEventId: String
        ): List<EventEntity> = emptyList()

        override suspend fun saveEventAndScheduleAlarms(
            event: EventEntity,
            stage1Minutes: Int,
            stage2Minutes: Int
        ): List<EventEntity> {
            if (shouldFailSave) {
                throw IllegalStateException("Alarm database write failed")
            }
            savedEvents.add(event)
            return emptyList()
        }

        override suspend fun queueOfflineScanDraft(
            rawText: String,
            sourceType: String,
            qrUrl: String?,
            imageBase64: String?
        ): EventEntity {
            throw UnsupportedOperationException("Not needed in review tests")
        }

        override suspend fun submitAiFeedback(
            eventId: String?,
            rawSnippet: String,
            reportedIssue: String,
            extractedData: Map<String, Any?>,
            userCorrections: Map<String, Any?>?,
            comments: String?
        ): Result<String> {
            feedbackCalls.add(RecordedFeedback(reportedIssue, extractedData, userCorrections, comments))
            return Result.success("ok")
        }
    }
}
