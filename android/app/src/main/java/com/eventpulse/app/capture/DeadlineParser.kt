package com.eventpulse.app.capture

import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.regex.Pattern

data class ParsedEvent(
    val title: String,
    val organizer: String,
    val rawText: String,
    val deadlineMillis: Long,
    val deadlineFormatted: String,
    val category: String, // "Placement", "Hackathon", "Workshop", "Assignment", "Exam", "General"
    val packageInfo: String = "",
    val applyUrl: String? = null
)

object DeadlineParser {

    private val displayFormat = SimpleDateFormat("EEE, MMM dd yyyy 'at' hh:mm a", Locale.ENGLISH)

    fun parse(title: String, text: String): ParsedEvent? {
        // Defensive check: ignore internal app notification messages
        if (title.contains("Alarms Scheduled", ignoreCase = true) ||
            title.contains("Deadline Tracked", ignoreCase = true) ||
            title.contains("WARNING:", ignoreCase = true) ||
            title.contains("HOURS LEFT:", ignoreCase = true) ||
            text.contains("1st Alarm", ignoreCase = true) ||
            text.contains("2nd Alarm", ignoreCase = true)
        ) {
            return null
        }

        val deadlineMillis = extractDeadlineTimestamp(text) ?: extractDeadlineTimestamp(title)
        val packageInfo = extractPackage(text) ?: extractPackage(title) ?: ""
        val category = detectCategory(title, text)
        val organizer = extractOrganizer(title, text, category)
        val applyUrl = extractUrl(text) ?: extractUrl(title)

        if (deadlineMillis == null && packageInfo.isBlank() && !isOpportunityNotice(title, text)) {
            return null
        }

        val finalDeadlineMillis = deadlineMillis ?: (System.currentTimeMillis() + 24 * 60 * 60 * 1000L)
        val deadlineFormatted = displayFormat.format(Date(finalDeadlineMillis))

        return ParsedEvent(
            title = if (title.isNotBlank()) title.trim() else "$organizer $category",
            organizer = organizer,
            rawText = text,
            deadlineMillis = finalDeadlineMillis,
            deadlineFormatted = deadlineFormatted,
            category = category,
            packageInfo = packageInfo,
            applyUrl = applyUrl
        )
    }

    fun isOpportunityNotice(title: String, text: String): Boolean {
        val combined = "$title $text".lowercase(Locale.ENGLISH)
        val triggers = listOf(
            "placement", "drive", "internship", "recruitment", "hiring",
            "hackathon", "workshop", "competition", "contest", "webinar", "seminar",
            "job profile", "eligibility", "ctc", "package", "lpa", "stipend",
            "deadline", "last date", "submit", "submission", "register", "registration",
            "apply", "exam", "assignment", "assessment", "shortlist", "interview",
            "announcement", "circular", "notice", "scheduled", "quiz", "rescheduled",
            "mandatory", "career"
        )
        return triggers.any { combined.contains(it) }
    }

    fun extractUrl(content: String): String? {
        if (content.isBlank()) return null

        val explicitPattern = Pattern.compile("""(?i)\bhttps?://[^\s<>"{}|\\^`]+""")
        val explicitMatcher = explicitPattern.matcher(content)
        while (explicitMatcher.find()) {
            normalizeUrl(explicitMatcher.group(0))?.let { return it }
        }

        val domainPattern = Pattern.compile(
            """(?i)(?<![@.\w-])((?:www\.(?:[a-z0-9-]+\.)+[a-z]{2,}(?:/[^\s<>"{}|\\^`]*)?)|(?:[a-z0-9-]+\.)+(?:com|org|io|in|edu|gov|dev|ai|co|net|app|me|gle|ly|gg)/[^\s<>"{}|\\^`]*)"""
        )
        val domainMatcher = domainPattern.matcher(content)
        while (domainMatcher.find()) {
            normalizeUrl(domainMatcher.group(1))?.let { return it }
        }
        return null
    }

    fun normalizeUrl(rawUrl: String?): String? {
        val cleaned = rawUrl?.trim()
            ?.trimEnd('.', ',', ';', ':', '!', '?', ')', ']', '>', '"', '\'')
            .orEmpty()
        if (cleaned.isBlank() || cleaned.any { it.isWhitespace() }) return null
        if (cleaned.contains("@") && !cleaned.startsWith("http", ignoreCase = true)) return null
        val lower = cleaned.lowercase(Locale.ENGLISH)
        if (lower.startsWith("mailto:") || lower.startsWith("tel:") || lower.startsWith("ftp:") ||
            lower.startsWith("wifi:") || lower.startsWith("smsto:")
        ) {
            return null
        }
        val withScheme = when {
            lower.startsWith("http://") || lower.startsWith("https://") -> cleaned
            cleaned.contains("://") -> return null
            else -> "https://$cleaned"
        }
        return runCatching {
            val uri = java.net.URI(withScheme)
            val host = uri.host.orEmpty()
            if (host.isNotBlank() && (host.contains('.') || host.equals("localhost", ignoreCase = true))) {
                withScheme
            } else {
                null
            }
        }.getOrNull()
    }

    fun extractPackage(content: String): String? {
        val p1 = Pattern.compile(
            """(?i)\b(?:CTC|Package|Salary|Stipend|Gross|Remuneration|Pay)\s*[:–\-=]?\s*(?:(?:Rs\.?|INR|₹)\s*)?([0-9]+(?:\.[0-9]+)?(?:\s*(?:-|to)\s*(?:(?:Rs\.?|INR|₹)\s*)?[0-9]+(?:\.[0-9]+)?)?\s*(?:LPA|L\.P\.A|Lakhs?|Lacs?|Cr|k|K(?:\/month)?|per annum|\/year|\/month|pm|PA))\b"""
        )
        val m1 = p1.matcher(content)
        if (m1.find()) return m1.group(1)?.trim()

        val p2 = Pattern.compile(
            """(?i)\b([0-9]+(?:\.[0-9]+)?(?:\s*(?:-|to)\s*[0-9]+(?:\.[0-9]+)?)?\s*(?:LPA|L\.P\.A|Lakhs?|Lacs?))\b"""
        )
        val m2 = p2.matcher(content)
        if (m2.find()) return m2.group(1)?.trim()

        val p3 = Pattern.compile(
            """(?i)(?:Rs\.?|INR|₹)\s*([0-9]{1,3}(?:,[0-9]{2,3})+(?:\s*(?:per annum|\/year|\/month|pm))?)"""
        )
        val m3 = p3.matcher(content)
        if (m3.find()) {
            val amt = m3.group(1)?.trim()
            if (!amt.isNullOrEmpty()) return "₹$amt"
        }
        return null
    }

    fun detectCategory(title: String, text: String): String {
        val combined = "$title $text".lowercase(Locale.ENGLISH)
        return when {
            combined.contains("hackathon") -> "Hackathon"
            combined.contains("workshop") || combined.contains("webinar") || combined.contains("bootcamp") || combined.contains("seminar") -> "Workshop"
            combined.contains("placement") || combined.contains("drive") || combined.contains("internship") || combined.contains("recruitment") || combined.contains("hiring") || combined.contains("ctc") || combined.contains("lpa") || combined.contains("shortlist") || combined.contains("interview") -> "Placement"
            combined.contains("assignment") || combined.contains("homework") || combined.contains("project") || combined.contains("submission") -> "Assignment"
            combined.contains("exam") || combined.contains("quiz") || combined.contains("test") || combined.contains("assessment") || combined.contains("viva") -> "Exam"
            else -> "General"
        }
    }

    fun extractOrganizer(title: String, text: String, category: String): String {
        val genericWords = listOf(
            "placement cell", "placement", "drive", "internship", "recruitment",
            "hiring", "update", "notice", "announcement", "circular",
            "registration", "deadline", "event"
        )

        val separators = listOf(" - ", ": ", " | ", " – ")
        for (sep in separators) {
            if (title.contains(sep)) {
                val parts = title.split(sep)
                if (parts.size >= 2) {
                    val p0 = parts[0].trim()
                    val p1 = parts[1].trim()
                    val p1IsGeneric = genericWords.any { p1.contains(it, ignoreCase = true) }
                    val p0IsGeneric = genericWords.any { p0.contains(it, ignoreCase = true) }

                    if (p1IsGeneric && !p0IsGeneric && p0.length <= 40) return p0
                    if (!p1IsGeneric && p1.length <= 40) return p1
                    if (!p0IsGeneric && p0.length <= 40) return p0
                }
            }
        }

        val bodyRegexes = listOf(
            Pattern.compile("""(?:internship|recruitment|drive|placement|hiring|workshop|hackathon)\s+(?:of|for|from|by)\s+([A-Za-z0-9._\-]+(?:\s+[A-Za-z0-9._\-]+){0,2})""", Pattern.CASE_INSENSITIVE),
            Pattern.compile("""([A-Za-z0-9._\-]+)\s+(?:is\s+)?(?:hiring|recruiting|conducting|hosting|announced)""", Pattern.CASE_INSENSITIVE)
        )
        for (regex in bodyRegexes) {
            val matcher = regex.matcher(text)
            if (matcher.find()) {
                val candidate = matcher.group(1)?.trim()
                if (!candidate.isNullOrEmpty() && candidate.length <= 40 && !genericWords.any { candidate.equals(it, ignoreCase = true) }) {
                    return candidate
                }
            }
        }

        val cleanTitle = title.trim()
        if (cleanTitle.isNotBlank() && cleanTitle.length <= 35 && !genericWords.any { cleanTitle.contains(it, ignoreCase = true) }) {
            return cleanTitle
        }
        return "$category Organizer"
    }

    fun extractDeadlineTimestamp(content: String, nowMillis: Long = System.currentTimeMillis()): Long? {
        val nowCalendar = Calendar.getInstance().apply { timeInMillis = nowMillis }
        val currentYear = nowCalendar.get(Calendar.YEAR)

        val triggerPrefixes = "(?:register by|register before|registration by|registration|deadline|last date|submit by|submit before|submission|due date|due by|due on|apply by|apply before|valid till|valid until|closes on|closes at|closes|ends on|ends at|till|before|on|at)"

        // Pattern 1: Month Day [Year] [Time] (e.g. "Nov 28 2026 05:00 PM" or "Nov 28, 5 PM")
        val p1 = Pattern.compile(
            "$triggerPrefixes[^.\\n]{0,60}?\\b(Jan(?:uary)?|Feb(?:ruary)?|Mar(?:ch)?|Apr(?:il)?|May|Jun(?:e)?|Jul(?:y)?|Aug(?:ust)?|Sep(?:t|tember)?|Oct(?:ober)?|Nov(?:ember)?|Dec(?:ember)?)\\s+(\\d{1,2})(?:st|nd|rd|th)?(?:[\\s,]+(\\d{4}))?(?:[\\s,@]+(?:at\\s+)?(\\d{1,2})(?::(\\d{2}))?\\s*([APMapm]{2}))?",
            Pattern.CASE_INSENSITIVE
        )
        val m1 = p1.matcher(content)
        if (m1.find()) {
            val monthStr = m1.group(1)
            val day = m1.group(2)?.toIntOrNull() ?: 1
            val explicitYear = m1.group(3)?.toIntOrNull()
            val hour = m1.group(4)?.toIntOrNull() ?: 11
            val min = m1.group(5)?.toIntOrNull() ?: if (m1.group(4) == null) 59 else 0
            val ampm = m1.group(6)?.uppercase(Locale.ENGLISH) ?: "PM"
            return buildTimestamp(explicitYear ?: currentYear, monthStr, day, hour, min, ampm, rollYearIfPast = explicitYear == null, nowCalendar = nowCalendar)
        }

        // Pattern 2: Day Month [Year] [Time] (e.g. "28 Nov 2026 5:00 PM" or "28 Nov at 5 PM")
        val p2 = Pattern.compile(
            "$triggerPrefixes[^.\\n]{0,60}?\\b(\\d{1,2})(?:st|nd|rd|th)?[\\s\\-\\/]+(Jan(?:uary)?|Feb(?:ruary)?|Mar(?:ch)?|Apr(?:il)?|May|Jun(?:e)?|Jul(?:y)?|Aug(?:ust)?|Sep(?:t|tember)?|Oct(?:ober)?|Nov(?:ember)?|Dec(?:ember)?)(?:[\\s\\-\\/,]+(\\d{4}))?(?:[\\s,@]+(?:at\\s+)?(\\d{1,2})(?::(\\d{2}))?\\s*([APMapm]{2}))?",
            Pattern.CASE_INSENSITIVE
        )
        val m2 = p2.matcher(content)
        if (m2.find()) {
            val day = m2.group(1)?.toIntOrNull() ?: 1
            val monthStr = m2.group(2)
            val explicitYear = m2.group(3)?.toIntOrNull()
            val hour = m2.group(4)?.toIntOrNull() ?: 11
            val min = m2.group(5)?.toIntOrNull() ?: if (m2.group(4) == null) 59 else 0
            val ampm = m2.group(6)?.uppercase(Locale.ENGLISH) ?: "PM"
            return buildTimestamp(explicitYear ?: currentYear, monthStr, day, hour, min, ampm, rollYearIfPast = explicitYear == null, nowCalendar = nowCalendar)
        }

        // Pattern 3: Relative days (today / tomorrow) [optional "at"] + time
        val pRel = Pattern.compile(
            """\b(today|tomorrow)\b[^.\n]{0,30}?\b(\d{1,2})(?::(\d{2}))?\s*([APMapm]{2})""",
            Pattern.CASE_INSENSITIVE
        )
        val mRel = pRel.matcher(content)
        if (mRel.find()) {
            val whichDay = mRel.group(1)?.lowercase(Locale.ENGLISH) ?: "today"
            val hour = mRel.group(2)?.toIntOrNull() ?: 11
            val min = mRel.group(3)?.toIntOrNull() ?: 0
            val ampm = mRel.group(4)?.uppercase(Locale.ENGLISH) ?: "PM"

            val cal = (nowCalendar.clone() as Calendar).apply {
                if (whichDay == "tomorrow") add(Calendar.DAY_OF_YEAR, 1)
            }
            return applyHourMinuteAmPm(cal, hour, min, ampm)
        }

        // Pattern 4: Numeric DD/MM/YYYY or DD-MM-YYYY or DD/MM with optional time
        val pNum = Pattern.compile(
            """\b(\d{1,2})[\/\-](\d{1,2})(?:[\/\-](\d{2,4}))?(?:[,\s]+(?:at\s+)?(\d{1,2})(?::(\d{2}))?\s*([APMapm]{2}))?""",
            Pattern.CASE_INSENSITIVE
        )
        val mNum = pNum.matcher(content)
        while (mNum.find()) {
            val d = mNum.group(1)?.toIntOrNull() ?: continue
            val monthNum = mNum.group(2)?.toIntOrNull() ?: continue
            if (d !in 1..31 || monthNum !in 1..12) continue

            val rawYear = mNum.group(3)?.toIntOrNull()
            val y = when {
                rawYear == null -> currentYear
                rawYear < 100 -> 2000 + rawYear
                else -> rawYear
            }
            val hour = mNum.group(4)?.toIntOrNull() ?: 11
            val min = mNum.group(5)?.toIntOrNull() ?: if (mNum.group(4) == null) 59 else 0
            val ampm = mNum.group(6)?.uppercase(Locale.ENGLISH) ?: "PM"

            return buildCalendarNumeric(y, monthNum - 1, d, hour, min, ampm, rollYearIfPast = rawYear == null, nowCalendar = nowCalendar)
        }

        // Pattern 5: Time-only with deadline/cutoff cue (e.g. "closes at 5:00 PM", "before 11:59 PM")
        val pTimeOnly = Pattern.compile(
            """\b(?:deadline|last date|closes?|ends?|submit|register|apply|before|till|until|by|due)\b[^.\n]{0,25}?\b(\d{1,2})(?::(\d{2}))?\s*([APMapm]{2})\b""",
            Pattern.CASE_INSENSITIVE
        )
        val mTime = pTimeOnly.matcher(content)
        if (mTime.find()) {
            val hour = mTime.group(1)?.toIntOrNull() ?: return null
            val min = mTime.group(2)?.toIntOrNull() ?: 0
            val ampm = mTime.group(3)?.uppercase(Locale.ENGLISH) ?: return null
            val cal = nowCalendar.clone() as Calendar
            val targetMillis = applyHourMinuteAmPm(cal, hour, min, ampm)
            return if (targetMillis <= nowMillis) {
                cal.add(Calendar.DAY_OF_YEAR, 1)
                cal.timeInMillis
            } else {
                targetMillis
            }
        }

        return null
    }

    private fun buildTimestamp(
        year: Int,
        monthStr: String?,
        day: Int,
        hour: Int,
        min: Int,
        ampm: String,
        rollYearIfPast: Boolean,
        nowCalendar: Calendar
    ): Long? {
        val month = parseMonth(monthStr ?: "") ?: return null
        return buildCalendarNumeric(year, month, day, hour, min, ampm, rollYearIfPast, nowCalendar)
    }

    private fun buildCalendarNumeric(
        year: Int,
        monthZeroBased: Int,
        day: Int,
        hour: Int,
        min: Int,
        ampm: String,
        rollYearIfPast: Boolean,
        nowCalendar: Calendar
    ): Long {
        val cal = Calendar.getInstance().apply {
            set(Calendar.YEAR, year)
            set(Calendar.MONTH, monthZeroBased)
            set(Calendar.DAY_OF_MONTH, day)
        }
        val ts = applyHourMinuteAmPm(cal, hour, min, ampm)
        if (rollYearIfPast && ts < nowCalendar.timeInMillis - (30L * 24 * 60 * 60 * 1000L)) {
            cal.add(Calendar.YEAR, 1)
            return cal.timeInMillis
        }
        return ts
    }

    private fun applyHourMinuteAmPm(cal: Calendar, hour: Int, min: Int, ampm: String): Long {
        var hour24 = hour.coerceIn(0, 23)
        if (ampm == "PM" && hour < 12) hour24 += 12
        if (ampm == "AM" && hour == 12) hour24 = 0
        cal.set(Calendar.HOUR_OF_DAY, hour24)
        cal.set(Calendar.MINUTE, min.coerceIn(0, 59))
        cal.set(Calendar.SECOND, 0)
        cal.set(Calendar.MILLISECOND, 0)
        return cal.timeInMillis
    }

    private fun parseMonth(monthStr: String): Int? {
        val m = monthStr.lowercase(Locale.ENGLISH).take(3)
        return when (m) {
            "jan" -> Calendar.JANUARY
            "feb" -> Calendar.FEBRUARY
            "mar" -> Calendar.MARCH
            "apr" -> Calendar.APRIL
            "may" -> Calendar.MAY
            "jun" -> Calendar.JUNE
            "jul" -> Calendar.JULY
            "aug" -> Calendar.AUGUST
            "sep" -> Calendar.SEPTEMBER
            "oct" -> Calendar.OCTOBER
            "nov" -> Calendar.NOVEMBER
            "dec" -> Calendar.DECEMBER
            else -> null
        }
    }
}
