package com.eventpulse.app.util

import com.eventpulse.app.data.local.EventEntity
import java.util.Locale
import java.util.regex.Pattern

enum class ScheduleSortOption(val label: String) {
    SOONEST("Soonest"),
    HIGHEST_CTC("Highest CTC"),
    RECENTLY_ADDED("Newest")
}

object ShareUtils {
    fun buildSummaryText(event: EventEntity): String {
        val lines = mutableListOf<String>()
        val header = if (event.organizer.isNotBlank() && !event.title.contains(event.organizer, ignoreCase = true)) {
            "${event.title} | ${event.organizer}"
        } else {
            event.title
        }
        lines.add(header)
        lines.add("Cutoff: ${DateTimeUtils.formatDeadlineDisplay(event.deadlineTimestamp)}")
        if (!event.packageInfo.isNullOrBlank()) {
            lines.add("Package: ${event.packageInfo}")
        }
        if (!event.eligibility.isNullOrBlank()) {
            lines.add("Eligibility: ${event.eligibility}")
        }
        if (!event.venue.isNullOrBlank()) {
            lines.add("Venue: ${event.venue}")
        }
        if (!event.applyUrl.isNullOrBlank()) {
            lines.add("Apply: ${event.applyUrl}")
        }
        return lines.joinToString("\n")
    }
}

object ScheduleSortUtils {
    private val NUMBER_PATTERN = Pattern.compile("""(\d+(?:\.\d+)?)""")
    private val PER_MONTH_WORD_PATTERN = Pattern.compile("""(?:/\s*month|\bper\s+month\b|\bpm\b)""")

    /**
     * Converts package strings (e.g. "₹32 LPA", "12.5 LPA", "₹45,000/month") into comparable
     * annual INR lakhs value for consistent sorting.
     */
    fun parseCtcNumeric(packageInfo: String?): Double {
        if (packageInfo.isNullOrBlank()) return -1.0
        val clean = packageInfo.replace(",", "").lowercase(Locale.ENGLISH)

        val isMonthly = PER_MONTH_WORD_PATTERN.matcher(clean).find()
        val hasIndianCompUnit = clean.contains("cr") ||
            clean.contains("lpa") ||
            clean.contains("l.p.a") ||
            clean.contains("lakh") ||
            clean.contains("lac") ||
            clean.contains("₹") ||
            clean.contains("rs") ||
            clean.contains("inr") ||
            clean.contains("ctc") ||
            isMonthly

        // Ignore non-compensation strings such as "$5,000 Prize Pool" or "Certificate"
        if (!hasIndianCompUnit) return -1.0

        val numbers = mutableListOf<Double>()
        val matcher = NUMBER_PATTERN.matcher(clean)
        while (matcher.find()) {
            matcher.group(1)?.toDoubleOrNull()?.let { numbers.add(it) }
        }
        val baseValue = numbers.maxOrNull() ?: return -1.0

        return when {
            clean.contains("cr") -> baseValue * 100.0
            clean.contains("lpa") || clean.contains("l.p.a") || clean.contains("lakh") || clean.contains("lac") -> baseValue
            clean.contains("k/month") || clean.contains("k /month") -> (baseValue * 12.0) / 100.0
            isMonthly -> (baseValue * 12.0) / 100_000.0
            baseValue >= 100_000 -> baseValue / 100_000.0
            else -> baseValue
        }
    }

    fun sortEvents(events: List<EventEntity>, option: ScheduleSortOption): List<EventEntity> {
        return when (option) {
            ScheduleSortOption.SOONEST -> events.sortedBy { it.deadlineTimestamp }
            ScheduleSortOption.HIGHEST_CTC -> events.sortedWith(
                compareByDescending<EventEntity> { parseCtcNumeric(it.packageInfo) }
                    .thenBy { it.deadlineTimestamp }
            )
            ScheduleSortOption.RECENTLY_ADDED -> events.sortedByDescending { it.createdAt }
        }
    }
}
