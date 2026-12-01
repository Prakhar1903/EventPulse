package com.eventpulse.app.util

import android.content.Context
import android.content.Intent
import androidx.core.content.FileProvider
import com.eventpulse.app.data.local.EventEntity
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

/**
 * Generates RFC 5545 .ics calendar invites for one-tap sharing to batch groups or calendar apps.
 */
object IcsGenerator {

    private val icsUtcFormat: SimpleDateFormat
        get() = SimpleDateFormat("yyyyMMdd'T'HHmmss'Z'", Locale.US).apply {
            timeZone = TimeZone.getTimeZone("UTC")
        }

    fun buildIcsContent(event: EventEntity, nowMillis: Long = System.currentTimeMillis()): String {
        val startUtc = icsUtcFormat.format(Date(event.deadlineTimestamp))
        val endUtc = icsUtcFormat.format(Date(event.deadlineTimestamp + 30 * 60_000L))
        val stampUtc = icsUtcFormat.format(Date(nowMillis))

        val descriptionParts = buildList {
            if (event.organizer.isNotBlank()) add("Organizer: ${event.organizer}")
            if (!event.packageInfo.isNullOrBlank()) add("Package: ${event.packageInfo}")
            if (!event.eligibility.isNullOrBlank()) add("Eligibility: ${event.eligibility}")
            if (!event.applyUrl.isNullOrBlank()) add("Apply: ${event.applyUrl}")
            if (!event.description.isNullOrBlank()) add(event.description)
        }.joinToString("\\n")

        return buildString {
            appendLine("BEGIN:VCALENDAR")
            appendLine("VERSION:2.0")
            appendLine("PRODID:-//EventPulse//Student Deadlines//EN")
            appendLine("CALSCALE:GREGORIAN")
            appendLine("METHOD:PUBLISH")
            appendLine("BEGIN:VEVENT")
            appendLine("UID:${event.id}@eventpulse.app")
            appendLine("DTSTAMP:$stampUtc")
            appendLine("DTSTART:$startUtc")
            appendLine("DTEND:$endUtc")
            appendLine("SUMMARY:${escapeIcs(event.title)}")
            if (descriptionParts.isNotBlank()) {
                appendLine("DESCRIPTION:${escapeIcs(descriptionParts)}")
            }
            if (!event.venue.isNullOrBlank()) {
                appendLine("LOCATION:${escapeIcs(event.venue)}")
            }
            if (!event.applyUrl.isNullOrBlank()) {
                appendLine("URL:${event.applyUrl.trim()}")
            }
            appendLine("END:VEVENT")
            appendLine("END:VCALENDAR")
        }
    }

    private fun escapeIcs(raw: String): String {
        return raw
            .replace("\\", "\\\\")
            .replace(";", "\\;")
            .replace(",", "\\,")
            .replace("\r\n", "\\n")
            .replace("\n", "\\n")
    }

    fun shareIcsInvite(context: Context, event: EventEntity): Boolean {
        return try {
            val safeName = event.title
                .replace(Regex("""[^A-Za-z0-9_-]+"""), "_")
                .trim('_')
                .take(32)
                .ifBlank { "deadline" }
            val file = File(context.cacheDir, "${safeName}.ics")
            file.writeText(buildIcsContent(event))

            val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
            val shareIntent = Intent(Intent.ACTION_SEND).apply {
                type = "text/calendar"
                putExtra(Intent.EXTRA_STREAM, uri)
                putExtra(Intent.EXTRA_SUBJECT, event.title)
                putExtra(Intent.EXTRA_TEXT, ShareUtils.buildSummaryText(event))
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            context.startActivity(Intent.createChooser(shareIntent, "Share Calendar Invite (.ics)"))
            true
        } catch (_: Exception) {
            false
        }
    }
}
