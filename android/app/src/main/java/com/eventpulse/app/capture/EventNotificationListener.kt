package com.eventpulse.app.capture

import android.Manifest
import android.app.Notification
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.eventpulse.app.alarm.AlarmScheduler
import com.eventpulse.app.data.local.EventEntity
import com.eventpulse.app.data.remote.ExtractedEventDto
import com.eventpulse.app.data.repository.EventRepository
import com.eventpulse.app.ui.MainActivity
import com.eventpulse.app.util.DateTimeUtils
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import java.security.MessageDigest
import java.time.Instant
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.regex.Pattern

@EntryPoint
@InstallIn(SingletonComponent::class)
interface NotificationListenerEntryPoint {
    fun eventRepository(): EventRepository
}

object NotificationTextHelper {
    private val GENERIC_SUMMARY_PATTERN = Pattern.compile("""^\d+\s+new\s+messages?$""", Pattern.CASE_INSENSITIVE)

    // Local regex exclusion filter for OTP, 2FA, and financial/banking/payment receipt messages
    val SENSITIVE_EXCLUSION_PATTERN: Pattern = Pattern.compile(
        """(?i)\b(?:otp|one[- ]time[- ]password|verification code|secret code|bank|debited|credited|account\s+no|acct|balance\s+is|atm\s+withdrawal|upi\s+ref|receipt\s+no|payment\s+(?:of|received|successful))\b"""
    )

    // Only trigger notification alarms for placement drives, registered drives, and internships
    // Avoids false positives on "Google Drive", "flash drive", etc.
    private val DRIVE_INTERNSHIP_PATTERN: Pattern = Pattern.compile(
        """(?i)(?:\b(?:registered|campus|placement|hiring|recruitment|pool|virtual|online|off[- ]?campus|on[- ]?campus)\s+drives?\b|\bdrive\s+(?:for|by|at|on|today|tomorrow|closes|registration|update|alert|notice|schedule|link|portal)\b|\b(?:internships?|interns?|placement|recruitment|hiring|career\s+fair)\b)"""
    )

    fun isSensitiveContent(combinedText: String): Boolean {
        return SENSITIVE_EXCLUSION_PATTERN.matcher(combinedText).find()
    }

    fun isDriveOrInternshipNotice(title: String, body: String): Boolean {
        val combined = "$title\n$body".trim()
        if (combined.isEmpty()) return false
        return DRIVE_INTERNSHIP_PATTERN.matcher(combined).find()
    }

    fun combineParts(
        title: String?,
        bigTitle: String?,
        text: String?,
        bigText: String?,
        subText: String?,
        textLines: List<String> = emptyList(),
        messageTexts: List<String> = emptyList()
    ): Pair<String, String> {
        val resolvedTitle = listOfNotNull(bigTitle?.trim(), title?.trim())
            .firstOrNull { it.isNotEmpty() } ?: ""

        val seen = LinkedHashSet<String>()
        fun addIfMeaningful(value: String?) {
            val cleaned = value
                ?.replace(Regex("<[^>]+>"), " ")
                ?.replace(Regex("\\s+"), " ")
                ?.trim()
                .orEmpty()
            if (cleaned.isNotEmpty() && !GENERIC_SUMMARY_PATTERN.matcher(cleaned).matches()) {
                seen.add(cleaned)
            }
        }

        addIfMeaningful(bigText)
        addIfMeaningful(text)
        textLines.forEach(::addIfMeaningful)
        messageTexts.forEach(::addIfMeaningful)
        addIfMeaningful(subText)

        return resolvedTitle to seen.joinToString("\n")
    }
}

class EventNotificationListener : NotificationListenerService() {

    companion object {
        private const val TAG = "EventNotifListener"
        private val processedHashes = ConcurrentHashMap<String, Long>()
        val SENSITIVE_EXCLUSION_PATTERN: Pattern = NotificationTextHelper.SENSITIVE_EXCLUSION_PATTERN
    }

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onDestroy() {
        serviceScope.cancel()
        super.onDestroy()
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        if (sbn == null) return

        val pkg = sbn.packageName ?: return

        // 1. Never process notifications from our own application
        if (pkg.isEmpty() ||
            pkg.equals(packageName, ignoreCase = true) ||
            pkg.equals(applicationContext.packageName, ignoreCase = true) ||
            pkg.equals("com.eventpulse.app", ignoreCase = true)
        ) {
            return
        }

        // 2. Ignore ongoing / persistent system notifications
        if (sbn.isOngoing) return

        val extras = sbn.notification.extras ?: return
        val (title, fullText) = extractTitleAndBody(extras)

        val isGroupSummary = (sbn.notification.flags and Notification.FLAG_GROUP_SUMMARY) != 0
        if (title.isBlank() && fullText.isBlank()) return
        if (isGroupSummary && fullText.isBlank()) return

        // 3. Strict local privacy guard: Drop OTP & Banking messages immediately on-device
        val combinedContent = if (fullText.isNotBlank()) "$title\n$fullText".trim() else title
        if (NotificationTextHelper.isSensitiveContent(combinedContent)) {
            Log.d(TAG, "Dropping sensitive OTP/banking notification locally.")
            return
        }

        // 3b. Only create alarms for Drive / Internship / Registered Drive notices
        if (!NotificationTextHelper.isDriveOrInternshipNotice(title, fullText)) {
            Log.d(TAG, "Ignoring non-drive/non-internship notification: $title")
            return
        }

        // 4. Compute SHA-256 content key (deduplicated after package whitelist check)
        val contentHash = sha256("$pkg|$title|$fullText")
        val now = System.currentTimeMillis()
        val lastSeen = processedHashes[contentHash]
        if (lastSeen != null && (now - lastSeen) < 300_000L) {
            Log.d(TAG, "Debounced duplicate notification from $pkg")
            return
        }

        serviceScope.launch {
            try {
                val entryPoint = EntryPointAccessors.fromApplication(
                    applicationContext,
                    NotificationListenerEntryPoint::class.java
                )
                val repository = entryPoint.eventRepository()

                // 5. Strict user-selected app whitelist check via singleton Room DB
                val isMonitored = repository.isPackageMonitored(pkg)
                if (!isMonitored) {
                    Log.d(TAG, "Package $pkg is not in user-monitored list. Ignoring.")
                    return@launch
                }

                // 5b. Record deduplication hash only for monitored packages (persisted across service restarts)
                val hashPrefs = applicationContext.getSharedPreferences("eventpulse_notif_hashes", Context.MODE_PRIVATE)
                val persistedTs = hashPrefs.getLong(contentHash, 0L)
                if (persistedTs > 0L && (now - persistedTs) < 300_000L) {
                    processedHashes[contentHash] = persistedTs
                    Log.d(TAG, "Debounced persisted duplicate notification from $pkg")
                    return@launch
                }
                processedHashes[contentHash] = now
                val editor = hashPrefs.edit().putLong(contentHash, now)
                if (processedHashes.size > 200) {
                    val threshold = now - 300_000L
                    processedHashes.entries.removeIf { it.value < threshold }
                    hashPrefs.all.forEach { (k, v) ->
                        if (v is Long && v < threshold) editor.remove(k)
                    }
                }
                editor.apply()

                val prefs = applicationContext.getSharedPreferences("eventpulse_settings", Context.MODE_PRIVATE)
                val stage1Minutes = prefs.getInt("stage1_offset", 120)
                val stage2Minutes = prefs.getInt("stage2_offset", 60)

                // Stage-1: Instant Offline Parsing via DeadlineParser (Zero latency alarm setup)
                val parsed = DeadlineParser.parse(title, fullText)
                var savedEntity: EventEntity? = null

                if (parsed != null && parsed.deadlineMillis > now) {
                    val eventId = UUID.randomUUID().toString()
                    val entity = EventEntity(
                        id = eventId,
                        title = parsed.title,
                        organizer = parsed.organizer,
                        eventType = parsed.category.lowercase(),
                        deadlineTimestamp = parsed.deadlineMillis,
                        deadlineFormatted = DateTimeUtils.formatDeadlineDisplay(parsed.deadlineMillis),
                        registrationDeadlineIso = Instant.ofEpochMilli(parsed.deadlineMillis).toString(),
                        eventStartIso = null,
                        eventEndIso = null,
                        venue = null,
                        applyUrl = parsed.applyUrl,
                        eligibility = null,
                        packageInfo = parsed.packageInfo.ifEmpty { null },
                        description = parsed.rawText,
                        rawSnippet = combinedContent.take(500),
                        tags = parsed.category,
                        isEventOrDeadline = true,
                        status = "scheduled",
                        confidence = 0.80f,
                        extractedVia = "offline_regex"
                    )

                    when (val result = repository.saveOrMergeNotificationEvent(
                        incoming = entity,
                        stage1Minutes = stage1Minutes,
                        stage2Minutes = stage2Minutes
                    )) {
                        is EventRepository.NotificationSaveResult.Created -> {
                            savedEntity = result.entity
                            postTrackedConfirmation(result.entity)
                            Log.d(TAG, "Stage-1 offline parsed & alarms scheduled: ${result.entity.title}")
                        }
                        is EventRepository.NotificationSaveResult.Merged -> {
                            savedEntity = result.entity
                            Log.d(TAG, "Stage-1 deduplicated into existing event: ${result.entity.title}")
                        }
                        is EventRepository.NotificationSaveResult.SkippedApplied -> {
                            Log.d(TAG, "Stage-1 skipped duplicate for already-applied event: ${result.entity.title}")
                            return@launch
                        }
                    }
                }

                // Stage-2: Online / Backend Extraction Enhancement (and fallback if Stage-1 missed phrasing)
                val extractResult = repository.extractFromText(
                    rawText = combinedContent,
                    sourceType = "notification"
                )
                if (extractResult.isSuccess) {
                    val aiData = extractResult.getOrThrow()
                    if (!aiData.isEventOrDeadline) return@launch

                    val aiDeadlineMillis = parseIsoOrNull(aiData.registrationDeadlineIso)
                    if (savedEntity == null) {
                        val deadlineMillis = aiDeadlineMillis?.takeIf { it > now }
                            ?: (now + 24 * 60 * 60 * 1000L)
                        val newEntity = buildEntityFromAi(
                            id = UUID.randomUUID().toString(),
                            aiData = aiData,
                            deadlineMillis = deadlineMillis,
                            rawSnippet = combinedContent
                        )
                        when (val result = repository.saveOrMergeNotificationEvent(
                            incoming = newEntity,
                            stage1Minutes = stage1Minutes,
                            stage2Minutes = stage2Minutes
                        )) {
                            is EventRepository.NotificationSaveResult.Created -> {
                                postTrackedConfirmation(result.entity)
                                Log.d(TAG, "Stage-2 extracted & alarms scheduled: ${result.entity.title}")
                            }
                            is EventRepository.NotificationSaveResult.Merged -> {
                                Log.d(TAG, "Stage-2 deduplicated into existing event: ${result.entity.title}")
                            }
                            is EventRepository.NotificationSaveResult.SkippedApplied -> {
                                Log.d(TAG, "Stage-2 skipped duplicate for already-applied event: ${result.entity.title}")
                            }
                        }
                    } else if (aiData.confidence > 0.85f) {
                        val updatedDeadline = aiDeadlineMillis?.takeIf { it > now } ?: savedEntity.deadlineTimestamp
                        val deadlineChanged = updatedDeadline != savedEntity.deadlineTimestamp
                        val updatedEntity = savedEntity.copy(
                            title = aiData.title,
                            organizer = aiData.organizer,
                            eventType = aiData.category,
                            deadlineTimestamp = updatedDeadline,
                            deadlineFormatted = DateTimeUtils.formatDeadlineDisplay(updatedDeadline),
                            registrationDeadlineIso = aiData.registrationDeadlineIso,
                            eventStartIso = aiData.eventStartIso,
                            eventEndIso = aiData.eventEndIso,
                            venue = aiData.venue,
                            applyUrl = aiData.applyUrl ?: savedEntity.applyUrl,
                            eligibility = aiData.eligibility,
                            packageInfo = aiData.packageInfo ?: savedEntity.packageInfo,
                            tags = aiData.tags.joinToString(","),
                            confidence = aiData.confidence,
                            extractedVia = aiData.extractedVia
                        )
                        repository.updateEventAndReschedule(
                            updatedEvent = updatedEntity,
                            deadlineChanged = deadlineChanged,
                            stage1Minutes = stage1Minutes,
                            stage2Minutes = stage2Minutes
                        )
                        Log.d(TAG, "Stage-2 enhanced event: ${updatedEntity.title}")
                    }
                }
            } catch (e: Exception) {
                Log.e(TAG, "Error handling notification in listener", e)
            }
        }
    }

    @Suppress("DEPRECATION")
    private fun extractTitleAndBody(extras: Bundle): Pair<String, String> {
        val title = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString()
        val bigTitle = extras.getCharSequence(Notification.EXTRA_TITLE_BIG)?.toString()
        val text = extras.getCharSequence(Notification.EXTRA_TEXT)?.toString()
        val bigText = extras.getCharSequence(Notification.EXTRA_BIG_TEXT)?.toString()
        val subText = extras.getCharSequence(Notification.EXTRA_SUB_TEXT)?.toString()

        val textLines = extras.getCharSequenceArray(Notification.EXTRA_TEXT_LINES)
            ?.mapNotNull { it?.toString() }
            ?: emptyList()

        val messageTexts = extras.getParcelableArray(Notification.EXTRA_MESSAGES)
            ?.mapNotNull { item ->
                (item as? Bundle)?.getCharSequence("text")?.toString()
            }
            ?: emptyList()

        return NotificationTextHelper.combineParts(
            title = title,
            bigTitle = bigTitle,
            text = text,
            bigText = bigText,
            subText = subText,
            textLines = textLines,
            messageTexts = messageTexts
        )
    }

    private fun sha256(input: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(input.toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { "%02x".format(it) }
    }

    private fun parseIsoOrNull(iso: String): Long? {
        return try {
            Instant.parse(iso).toEpochMilli()
        } catch (e: Exception) {
            null
        }
    }

    private fun buildEntityFromAi(
        id: String,
        aiData: ExtractedEventDto,
        deadlineMillis: Long,
        rawSnippet: String
    ): EventEntity {
        return EventEntity(
            id = id,
            title = aiData.title,
            organizer = aiData.organizer,
            eventType = aiData.category,
            deadlineTimestamp = deadlineMillis,
            deadlineFormatted = DateTimeUtils.formatDeadlineDisplay(deadlineMillis),
            registrationDeadlineIso = aiData.registrationDeadlineIso,
            eventStartIso = aiData.eventStartIso,
            eventEndIso = aiData.eventEndIso,
            venue = aiData.venue,
            applyUrl = aiData.applyUrl,
            eligibility = aiData.eligibility,
            packageInfo = aiData.packageInfo,
            description = rawSnippet.take(200),
            rawSnippet = rawSnippet.take(500),
            tags = aiData.tags.joinToString(","),
            isEventOrDeadline = true,
            status = "scheduled",
            confidence = aiData.confidence,
            extractedVia = aiData.extractedVia
        )
    }

    private fun postTrackedConfirmation(event: EventEntity) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(applicationContext, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            return
        }
        AlarmScheduler.initNotificationChannels(applicationContext)
        val openIntent = PendingIntent.getActivity(
            applicationContext,
            event.id.hashCode(),
            Intent(applicationContext, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(applicationContext, AlarmScheduler.CHANNEL_ID_INFO)
            .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
            .setContentTitle("Deadline Tracked: ${event.title}")
            .setContentText("Cutoff: ${event.deadlineFormatted}")
            .setContentIntent(openIntent)
            .setAutoCancel(true)
            .build()

        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        nm.notify(event.id.hashCode(), notification)
    }
}
