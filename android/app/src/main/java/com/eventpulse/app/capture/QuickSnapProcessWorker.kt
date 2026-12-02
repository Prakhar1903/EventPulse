package com.eventpulse.app.capture

import android.Manifest
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.widget.Toast
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import androidx.work.CoroutineWorker
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.eventpulse.app.R
import com.eventpulse.app.alarm.AlarmScheduler
import com.eventpulse.app.data.local.EventEntity
import com.eventpulse.app.data.repository.EventRepository
import com.eventpulse.app.ui.MainActivity
import com.eventpulse.app.ui.capture.CaptureReviewValidator
import com.eventpulse.app.util.DateTimeUtils
import dagger.hilt.android.EntryPointAccessors
import java.io.File
import java.io.IOException
import java.time.Instant
import java.util.UUID
import kotlin.math.abs

class QuickSnapProcessWorker(
    private val context: Context,
    workerParams: WorkerParameters
) : CoroutineWorker(context, workerParams) {

    override suspend fun doWork(): Result {
        val imagePath = inputData.getString(KEY_IMAGE_PATH) ?: return Result.failure()
        val imageFile = File(imagePath)
        if (!imageFile.exists() || imageFile.length() == 0L) {
            return Result.failure()
        }

        val repository = EntryPointAccessors.fromApplication(
            context.applicationContext,
            NotificationListenerEntryPoint::class.java
        ).eventRepository()

        val prefs = context.getSharedPreferences("eventpulse_settings", Context.MODE_PRIVATE)
        val stage1Minutes = prefs.getInt("stage1_offset", 120)
        val stage2Minutes = prefs.getInt("stage2_offset", 60)

        return try {
            val scanResult = OcrProcessor().use { processor ->
                processor.processImage(context, Uri.fromFile(imageFile))
            }

            val detectedQrUrl = scanResult.detectedUrls.firstOrNull()
            val rawText = scanResult.extractedText
            val imageBase64 = scanResult.imageBase64

            if (rawText.isBlank() && imageBase64.isNullOrBlank() && detectedQrUrl.isNullOrBlank()) {
                postOutcomeFeedback(
                    title = "No notice detected",
                    body = "Try holding the camera closer or with better lighting."
                )
                return Result.success()
            }

            val effectiveText = when {
                rawText.isNotBlank() -> rawText
                !detectedQrUrl.isNullOrBlank() -> "Notice QR Code: $detectedQrUrl"
                else -> ""
            }

            val aiResult = if (repository.isNetworkConnected()) {
                repository.extractFromText(
                    rawText = effectiveText,
                    sourceType = "poster",
                    imageBase64 = imageBase64,
                    imageMimeType = if (imageBase64 != null) "image/jpeg" else null
                )
            } else {
                kotlin.Result.failure(IOException("Device offline"))
            }

            if (aiResult.isSuccess) {
                val extracted = aiResult.getOrThrow()
                val deadlineMillis = runCatching {
                    Instant.parse(extracted.registrationDeadlineIso).toEpochMilli()
                }.getOrElse { System.currentTimeMillis() + 24 * 3600_000L }

                val entity = EventEntity(
                    id = UUID.randomUUID().toString(),
                    title = extracted.title.ifBlank { "Captured Event" },
                    organizer = extracted.organizer,
                    eventType = extracted.category.ifBlank { "other" },
                    deadlineTimestamp = deadlineMillis,
                    deadlineFormatted = DateTimeUtils.formatDeadlineDisplay(deadlineMillis),
                    registrationDeadlineIso = extracted.registrationDeadlineIso,
                    eventStartIso = extracted.eventStartIso,
                    eventEndIso = extracted.eventEndIso,
                    venue = extracted.venue,
                    applyUrl = CaptureReviewValidator.resolveBestApplyUrl(
                        aiUrl = extracted.applyUrl,
                        qrUrl = detectedQrUrl,
                        rawText = effectiveText
                    ),
                    eligibility = extracted.eligibility,
                    packageInfo = extracted.packageInfo,
                    description = effectiveText.take(220).ifBlank { "Captured via Quick Snap Camera" },
                    rawSnippet = effectiveText.ifBlank { "Poster photo" },
                    tags = extracted.tags.joinToString(","),
                    isEventOrDeadline = extracted.isEventOrDeadline,
                    status = "scheduled",
                    confidence = extracted.confidence,
                    extractedVia = extracted.extractedVia
                )

                val saveResult = repository.saveOrMergeNotificationEvent(
                    incoming = entity,
                    stage1Minutes = stage1Minutes,
                    stage2Minutes = stage2Minutes
                )
                val savedEntity = when (saveResult) {
                    is EventRepository.NotificationSaveResult.Created -> saveResult.entity
                    is EventRepository.NotificationSaveResult.Merged -> saveResult.entity
                    is EventRepository.NotificationSaveResult.SkippedApplied -> saveResult.entity
                }

                postOutcomeFeedback(
                    title = "Tracked: ${savedEntity.title}",
                    body = "Deadline ${savedEntity.deadlineFormatted} · Alarms armed"
                )
            } else {
                val err = aiResult.exceptionOrNull()
                if (!repository.isNetworkConnected() || err is IOException) {
                    val draft = repository.queueOfflineScanDraft(
                        rawText = effectiveText,
                        sourceType = "poster",
                        qrUrl = detectedQrUrl,
                        imageBase64 = imageBase64
                    )
                    postOutcomeFeedback(
                        title = "Saved offline draft",
                        body = "${draft.title} · Waiting for network to extract AI details"
                    )
                } else {
                    val parsed = DeadlineParser.parse(effectiveText.take(80), effectiveText)
                    val fallbackDeadline = parsed?.deadlineMillis
                        ?: (System.currentTimeMillis() + 48 * 3600_000L)
                    val fallbackEntity = EventEntity(
                        id = UUID.randomUUID().toString(),
                        title = parsed?.title?.takeIf { it.isNotBlank() }
                            ?: if (!detectedQrUrl.isNullOrBlank()) "Event from QR Poster" else "Scanned Notice",
                        organizer = parsed?.organizer ?: "Scanned Notice",
                        eventType = parsed?.category?.lowercase() ?: "other",
                        deadlineTimestamp = fallbackDeadline,
                        deadlineFormatted = DateTimeUtils.formatDeadlineDisplay(fallbackDeadline),
                        registrationDeadlineIso = Instant.ofEpochMilli(fallbackDeadline).toString(),
                        applyUrl = parsed?.applyUrl ?: detectedQrUrl,
                        packageInfo = parsed?.packageInfo?.ifEmpty { null },
                        description = effectiveText.take(220),
                        rawSnippet = effectiveText,
                        tags = parsed?.category ?: "Poster",
                        status = "scheduled",
                        confidence = if (parsed != null) 0.7f else 0.55f,
                        extractedVia = if (parsed != null) "offline_regex" else "qr_scanner"
                    )
                    repository.saveOrMergeNotificationEvent(
                        incoming = fallbackEntity,
                        stage1Minutes = stage1Minutes,
                        stage2Minutes = stage2Minutes
                    )
                    postOutcomeFeedback(
                        title = "Tracked: ${fallbackEntity.title}",
                        body = "Deadline ${fallbackEntity.deadlineFormatted} · Alarms armed"
                    )
                }
            }
            Result.success()
        } finally {
            runCatching { imageFile.delete() }
        }
    }

    private fun postOutcomeFeedback(title: String, body: String) {
        Handler(Looper.getMainLooper()).post {
            Toast.makeText(context.applicationContext, "$title — $body", Toast.LENGTH_LONG).show()
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            return
        }

        AlarmScheduler.initNotificationChannels(context)
        val openAppIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val notifId = 8000 + (abs(title.hashCode()) % 1000)
        val contentIntent = PendingIntent.getActivity(
            context,
            notifId,
            openAppIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(context, AlarmScheduler.CHANNEL_ID_INFO)
            .setSmallIcon(R.drawable.ic_shortcut_scan)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setContentIntent(contentIntent)
            .setAutoCancel(true)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .build()

        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        nm.notify(notifId, notification)
    }

    companion object {
        private const val KEY_IMAGE_PATH = "IMAGE_PATH"

        fun enqueue(context: Context, imagePath: String) {
            val request = OneTimeWorkRequestBuilder<QuickSnapProcessWorker>()
                .setInputData(workDataOf(KEY_IMAGE_PATH to imagePath))
                .build()
            WorkManager.getInstance(context.applicationContext).enqueue(request)
        }
    }
}
