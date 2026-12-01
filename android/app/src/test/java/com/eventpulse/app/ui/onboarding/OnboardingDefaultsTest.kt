package com.eventpulse.app.ui.onboarding

import com.eventpulse.app.ui.NavigationTab
import com.eventpulse.app.ui.resolveInitialMainTab
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class OnboardingDefaultsTest {

    @Test
    fun parseValidCgpa_acceptsInRangeValuesAndRejectsOutOfBounds() {
        assertEquals(8.4f, OnboardingDefaults.parseValidCgpa("8.4")!!, 0.001f)
        assertEquals(0.0f, OnboardingDefaults.parseValidCgpa("0")!!, 0.001f)
        assertEquals(10.0f, OnboardingDefaults.parseValidCgpa("10.0")!!, 0.001f)
        assertNull(OnboardingDefaults.parseValidCgpa("10.5"))
        assertNull(OnboardingDefaults.parseValidCgpa("-1"))
        assertNull(OnboardingDefaults.parseValidCgpa("abc"))
        assertNull(OnboardingDefaults.parseValidCgpa(""))
    }

    @Test
    fun resolveInitialMainTab_preservesShareIntentDestination() {
        assertEquals(NavigationTab.CAPTURE, resolveInitialMainTab(hasShareIntent = true))
        assertEquals(NavigationTab.SCHEDULE, resolveInitialMainTab(hasShareIntent = false))
    }

    @Test
    fun branchOptions_startsWithUnsetAndIncludesStandardEngineeringBranches() {
        assertEquals("", OnboardingDefaults.BRANCH_OPTIONS.first())
        assertTrue(OnboardingDefaults.BRANCH_OPTIONS.containsAll(listOf("CSE", "IT", "ECE", "AI/DS")))
    }
}
