package com.eventpulse.app.data.local

import android.content.Context

data class StudentProfile(
    val branch: String = "",
    val cgpa: Float? = null,
    val graduationYear: Int? = null,
    val hasActiveBacklogs: Boolean = false
) {
    val isConfigured: Boolean
        get() = branch.isNotBlank() || cgpa != null || graduationYear != null || hasActiveBacklogs
}

object StudentProfilePrefs {
    private const val PREFS_NAME = "eventpulse_settings"
    private const val KEY_BRANCH = "profile_branch"
    private const val KEY_CGPA = "profile_cgpa"
    private const val KEY_GRAD_YEAR = "profile_grad_year"
    private const val KEY_BACKLOGS = "profile_backlogs"

    fun load(context: Context): StudentProfile {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val branch = prefs.getString(KEY_BRANCH, "")?.trim().orEmpty()
        val cgpaStr = prefs.getString(KEY_CGPA, "")?.trim().orEmpty()
        val gradYearRaw = prefs.getInt(KEY_GRAD_YEAR, 0)
        val backlogs = prefs.getBoolean(KEY_BACKLOGS, false)

        return StudentProfile(
            branch = branch,
            cgpa = cgpaStr.toFloatOrNull()?.takeIf { it in 0f..10f },
            graduationYear = gradYearRaw.takeIf { it in 2020..2035 },
            hasActiveBacklogs = backlogs
        )
    }

    fun save(context: Context, profile: StudentProfile) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit()
            .putString(KEY_BRANCH, profile.branch.trim())
            .putString(KEY_CGPA, profile.cgpa?.toString().orEmpty())
            .putInt(KEY_GRAD_YEAR, profile.graduationYear ?: 0)
            .putBoolean(KEY_BACKLOGS, profile.hasActiveBacklogs)
            .apply()
    }
}
