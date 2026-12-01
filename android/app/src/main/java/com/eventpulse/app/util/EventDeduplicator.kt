package com.eventpulse.app.util

import com.eventpulse.app.data.local.EventEntity
import java.util.Locale
import kotlin.math.abs

/**
 * Pure deduplication helper for incoming notifications and extracted events.
 * Prevents campus apps (which resend reminders/updates for the same company drive)
 * from creating duplicate event cards or duplicate alarms.
 */
object EventDeduplicator {

    private const val DEADLINE_MATCH_WINDOW_MS = 72L * 60L * 60L * 1000L // 72 hours

    private val GENERIC_ORGANIZERS = setOf(
        "general",
        "general organizer",
        "campus community organizer",
        "campus / community organizer",
        "campus placement",
        "placement",
        "placement organizer",
        "hackathon",
        "hackathon organizer",
        "workshop",
        "workshop organizer",
        "exam",
        "exam organizer",
        "assignment",
        "assignment organizer",
        "contest",
        "event",
        "organizer",
        "notification",
        "unknown"
    )

    private val COMPANY_NOISE_WORDS = setOf(
        "pvt", "ltd", "limited", "inc", "corp", "corporation", "llc", "llp",
        "technologies", "technology", "solutions", "services", "india",
        "private", "global", "systems", "labs", "organizer", "campus",
        "placement", "cell", "drive", "recruitment", "hiring", "team"
    )

    private val TITLE_NOISE_WORDS = setOf(
        "reminder", "urgent", "last", "chance", "update", "updated", "important",
        "notice", "alert", "circular", "announcement", "fwd", "re", "final", "call",
        "apply", "now", "today", "tomorrow", "for", "the", "a", "an", "of", "in", "at"
    )

    fun findDuplicate(incoming: EventEntity, existingEvents: List<EventEntity>): EventEntity? {
        val incomingUrl = normalizeUrl(incoming.applyUrl)
        val incomingCompany = normalizeCompanyName(incoming.organizer)
        val incomingTitleTokens = tokenizeTitle(incoming.title)
        val incomingType = normalizeEventType(incoming.eventType)

        for (existing in existingEvents) {
            if (existing.id == incoming.id) continue
            if (existing.status != "scheduled") continue

            // 1. Exact normalized apply URL match
            val existingUrl = normalizeUrl(existing.applyUrl)
            if (incomingUrl != null && existingUrl != null && incomingUrl == existingUrl) {
                return existing
            }

            val timeDiff = abs(existing.deadlineTimestamp - incoming.deadlineTimestamp)
            if (timeDiff > DEADLINE_MATCH_WINDOW_MS) continue

            val existingType = normalizeEventType(existing.eventType)
            val compatibleType = incomingType == existingType ||
                incomingType == "other" ||
                existingType == "other"

            // 2. Meaningful company / organizer match within 72h window
            val existingCompany = normalizeCompanyName(existing.organizer)
            if (compatibleType && incomingCompany != null && existingCompany != null) {
                if (companiesMatch(incomingCompany, existingCompany)) {
                    return existing
                }
            }

            // 3. Title token overlap match within 72h window (fallback when organizer is generic)
            val existingTitleTokens = tokenizeTitle(existing.title)
            if (compatibleType && titlesMatch(incomingTitleTokens, existingTitleTokens)) {
                return existing
            }
        }
        return null
    }

    internal fun normalizeCompanyName(raw: String?): String? {
        if (raw.isNullOrBlank()) return null
        val lower = raw.trim().lowercase(Locale.ENGLISH)
        if (lower in GENERIC_ORGANIZERS) return null

        val tokens = lower
            .replace(Regex("""[^a-z0-9\s]"""), " ")
            .split(Regex("""\s+"""))
            .filter { it.isNotBlank() && it !in COMPANY_NOISE_WORDS }

        if (tokens.isEmpty()) return null
        val joined = tokens.joinToString(" ")
        return if (joined in GENERIC_ORGANIZERS || joined.length < 2) null else joined
    }

    internal fun companiesMatch(a: String, b: String): Boolean {
        if (a == b) return true
        val minLen = minOf(a.length, b.length)
        if (minLen >= 4 && (a.contains(b) || b.contains(a))) return true
        val tokensA = a.split(" ").toSet()
        val tokensB = b.split(" ").toSet()
        val intersection = tokensA.intersect(tokensB)
        return intersection.isNotEmpty() && intersection.any { it.length >= 4 }
    }

    internal fun tokenizeTitle(raw: String?): Set<String> {
        if (raw.isNullOrBlank()) return emptySet()
        return raw.lowercase(Locale.ENGLISH)
            .replace(Regex("""[^a-z0-9\s]"""), " ")
            .split(Regex("""\s+"""))
            .filter { it.length >= 2 && it !in TITLE_NOISE_WORDS }
            .toSet()
    }

    internal fun titlesMatch(a: Set<String>, b: Set<String>): Boolean {
        if (a.isEmpty() || b.isEmpty()) return false
        if (a == b) return true
        val intersection = a.intersect(b).size
        val minSize = minOf(a.size, b.size)
        return minSize >= 2 && intersection.toFloat() / minSize.toFloat() >= 0.75f
    }

    internal fun normalizeUrl(raw: String?): String? {
        if (raw.isNullOrBlank()) return null
        val trimmed = raw.trim().lowercase(Locale.ENGLISH)
        if (!trimmed.startsWith("http://") && !trimmed.startsWith("https://")) return null
        return trimmed
            .substringBefore("#")
            .trimEnd('/')
    }

    private fun normalizeEventType(raw: String?): String {
        val lower = raw?.trim()?.lowercase(Locale.ENGLISH).orEmpty()
        return if (lower == "general" || lower.isBlank()) "other" else lower
    }
}
