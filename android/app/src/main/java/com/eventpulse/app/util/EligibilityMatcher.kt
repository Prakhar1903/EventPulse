package com.eventpulse.app.util

import com.eventpulse.app.data.local.EventEntity
import com.eventpulse.app.data.local.StudentProfile
import java.util.Locale
import java.util.regex.Pattern

sealed class EligibilityVerdict {
    object NotEvaluated : EligibilityVerdict()
    data class Eligible(val label: String = "Eligible") : EligibilityVerdict()
    data class CheckNeeded(val reason: String) : EligibilityVerdict()
}

object EligibilityMatcher {

    private val CGPA_PATTERN = Pattern.compile(
        """(?i)(?:cgpa|gpa)\s*(?:>=|>|:|of|above|min(?:imum)?)?\s*(10(?:\.0{1,2})?|\d(?:\.\d{1,2})?)|(10(?:\.0{1,2})?|\d(?:\.\d{1,2})?)\s*\+?\s*(?:cgpa|gpa)"""
    )
    private val YEAR_PATTERN = Pattern.compile("""\b(202[4-9]|203[0-5])\b""")
    private val KNOWN_BRANCHES = listOf("CSE", "IT", "ECE", "EEE", "MECH", "CIVIL", "AI/DS", "AIML", "MCA", "BCA", "B.TECH", "M.TECH")

    fun evaluate(event: EventEntity, profile: StudentProfile): EligibilityVerdict {
        val rawEligibility = event.eligibility?.trim().orEmpty()
        if (!profile.isConfigured || rawEligibility.isEmpty()) {
            return EligibilityVerdict.NotEvaluated
        }

        val lower = rawEligibility.lowercase(Locale.ENGLISH)

        // 1. Backlog check
        val requiresZeroBacklogs = lower.contains("zero backlog") ||
            lower.contains("no backlog") ||
            lower.contains("no active backlog") ||
            lower.contains("0 backlog")
        if (requiresZeroBacklogs && profile.hasActiveBacklogs) {
            return EligibilityVerdict.CheckNeeded("Check: 0 backlogs required")
        }

        // 2. CGPA check
        val cgpaMatcher = CGPA_PATTERN.matcher(rawEligibility)
        val hasCgpaRequirement = cgpaMatcher.find()
        if (hasCgpaRequirement) {
            val reqCgpa = (cgpaMatcher.group(1) ?: cgpaMatcher.group(2))?.toFloatOrNull()
            if (reqCgpa != null) {
                if (profile.cgpa == null) {
                    return EligibilityVerdict.CheckNeeded("Check CGPA ($reqCgpa+)")
                }
                if (profile.cgpa < reqCgpa) {
                    return EligibilityVerdict.CheckNeeded("Check CGPA ($reqCgpa+)")
                }
            }
        }

        // 3. Graduation year check
        val yearsFound = mutableListOf<Int>()
        val yearMatcher = YEAR_PATTERN.matcher(rawEligibility)
        while (yearMatcher.find()) {
            yearMatcher.group(1)?.toIntOrNull()?.let { yearsFound.add(it) }
        }
        if (yearsFound.isNotEmpty()) {
            val batchList = yearsFound.distinct().joinToString("/")
            if (profile.graduationYear == null || !yearsFound.contains(profile.graduationYear)) {
                return EligibilityVerdict.CheckNeeded("Batch $batchList")
            }
        }

        // 4. Branch check (skipped if open to all branches/students)
        val openToAll = lower.contains("all branch") || lower.contains("all student") || lower.contains("open to all") || lower.contains("any branch")
        if (!openToAll) {
            val specificBranches = listOf("CSE", "IT", "ECE", "EEE", "MECH", "CIVIL", "AI/DS", "AIML", "MCA", "BCA")
            val mentionedBranches = specificBranches.filter { branch ->
                Pattern.compile("""\b${Pattern.quote(branch)}\b""", Pattern.CASE_INSENSITIVE).matcher(rawEligibility).find()
            }
            if (mentionedBranches.isNotEmpty()) {
                if (profile.branch.isBlank()) {
                    return EligibilityVerdict.CheckNeeded("Branch ${mentionedBranches.joinToString("/")}")
                }
                val userBranch = profile.branch.uppercase(Locale.ENGLISH)
                val userMatched = mentionedBranches.any { it.equals(userBranch, ignoreCase = true) } ||
                    (userBranch == "AI/DS" && mentionedBranches.any { it == "CSE" || it == "IT" || it == "AIML" })
                if (!userMatched) {
                    return EligibilityVerdict.CheckNeeded("Check branch (${mentionedBranches.joinToString("/")})")
                }
            }
        }

        // Only return explicit Eligible when at least one profile field matched a rule
        val hasRuleSignal = hasCgpaRequirement ||
            requiresZeroBacklogs ||
            yearsFound.isNotEmpty() ||
            KNOWN_BRANCHES.any { lower.contains(it.lowercase(Locale.ENGLISH)) } ||
            lower.contains("all student")

        return if (hasRuleSignal) EligibilityVerdict.Eligible("Eligible") else EligibilityVerdict.NotEvaluated
    }
}
