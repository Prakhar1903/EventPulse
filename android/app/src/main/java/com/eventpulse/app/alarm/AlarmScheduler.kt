package com.eventpulse.app.alarm

import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import android.util.Log
import androidx.work.Data
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import com.eventpulse.app.data.local.CustomAlarmEntity
import com.eventpulse.app.data.local.EventEntity
import java.util.concurrent.TimeUnit
import kotlin.math.abs

object AlarmScheduler {

    private const val TAG = "AlarmScheduler"
    const val CHANNEL_ID_ALARM = "eventpulse_alarm_channel"
    const val CHANNEL_ID_INFO = "eventpulse_info_channel"

    fun initNotificationChannels(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val notificationManager =
                context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

            val alarmChannel = NotificationChannel(
                CHANNEL_ID_ALARM,
                "Deadline Alarms",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "Urgent full-screen alarms before event and registration deadlines"
                enableVibration(true)
                vibrationPattern = longArrayOf(0, 500, 200, 500, 200, 500)
                setBypassDnd(true)
            }

            val infoChannel = NotificationChannel(
                CHANNEL_ID_INFO,
                "Event Updates",
                NotificationManager.IMPORTANCE_DEFAULT
            ).apply {
                description = "Status updates when new deadlines are detected"
            }

            notificationManager.createNotificationChannel(alarmChannel)
            notificationManager.createNotificationChannel(infoChannel)
        }
    }

    private fun safePositiveMod(hash: Int, mod: Int): Int = (hash and 0x7fffffff) % mod

    fun notificationIdForEvent(eventId: String): Int = safePositiveMod(eventId.hashCode(), 100000)

    private fun generateRequestCode(eventId: String, alarmId: String, stage: Int): Int {
        return safePositiveMod(eventId.hashCode() * 31 + alarmId.hashCode() * 17 + stage, 1000000)
    }

    fun scheduleAlarm(context: Context, event: EventEntity, alarm: CustomAlarmEntity) {
        initNotificationChannels(context)

        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val now = System.currentTimeMillis()

        if (alarm.triggerTimestamp <= now || alarm.isDismissed) {
            Log.d(TAG, "Skipping alarm in the past or dismissed: ${alarm.id}")
            return
        }

        val requestCode = generateRequestCode(event.id, alarm.id, alarm.stage)

        val intent = Intent(context, AlarmReceiver::class.java).apply {
            putExtra("EVENT_ID", event.id)
            putExtra("EVENT_TITLE", event.title)
            putExtra("DEADLINE_FORMATTED", event.deadlineFormatted)
            putExtra("PACKAGE_INFO", event.packageInfo ?: "")
            putExtra("RAW_TEXT", event.description ?: "")
            putExtra("ALARM_STAGE", alarm.stage)
            putExtra("STAGE_TITLE", alarm.label)
            putExtra("CUSTOM_ALARM_ID", alarm.id)
            putExtra("APPLY_URL", event.applyUrl ?: "")
        }

        scheduleExactOrFallback(
            context = context,
            alarmManager = alarmManager,
            triggerAtMillis = alarm.triggerTimestamp,
            now = now,
            requestCode = requestCode,
            uniqueWorkName = "fallback_${alarm.id}",
            workTag = "alarm_${event.id}",
            intent = intent,
            logLabel = "${event.title} (${alarm.id})"
        )
    }

    fun scheduleSnoozeAlarm(context: Context, sourceIntent: Intent, delayMinutes: Int = 10) {
        val eventId = sourceIntent.getStringExtra("EVENT_ID") ?: return
        if (eventId.isBlank()) return

        initNotificationChannels(context)
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val now = System.currentTimeMillis()
        val triggerAtMillis = now + (delayMinutes * 60 * 1000L)
        val stage = sourceIntent.getIntExtra("ALARM_STAGE", 1)
        val customAlarmId = sourceIntent.getStringExtra("CUSTOM_ALARM_ID") ?: ""
        val requestCode = safePositiveMod(eventId.hashCode() * 37 + 999, 1000000)

        val snoozeIntent = Intent(context, AlarmReceiver::class.java).apply {
            putExtra("EVENT_ID", eventId)
            putExtra("EVENT_TITLE", sourceIntent.getStringExtra("EVENT_TITLE") ?: "Event Deadline")
            putExtra("DEADLINE_FORMATTED", sourceIntent.getStringExtra("DEADLINE_FORMATTED") ?: "")
            putExtra("PACKAGE_INFO", sourceIntent.getStringExtra("PACKAGE_INFO") ?: "")
            putExtra("RAW_TEXT", sourceIntent.getStringExtra("RAW_TEXT") ?: "")
            putExtra("ALARM_STAGE", stage)
            putExtra("STAGE_TITLE", "SNOOZED REMINDER")
            putExtra("CUSTOM_ALARM_ID", customAlarmId)
            putExtra("APPLY_URL", sourceIntent.getStringExtra("APPLY_URL") ?: "")
        }

        scheduleExactOrFallback(
            context = context,
            alarmManager = alarmManager,
            triggerAtMillis = triggerAtMillis,
            now = now,
            requestCode = requestCode,
            uniqueWorkName = "snooze_$eventId",
            workTag = "alarm_$eventId",
            intent = snoozeIntent,
            logLabel = "Snooze $eventId (+${delayMinutes}m)"
        )
    }

    private fun scheduleExactOrFallback(
        context: Context,
        alarmManager: AlarmManager,
        triggerAtMillis: Long,
        now: Long,
        requestCode: Int,
        uniqueWorkName: String,
        workTag: String,
        intent: Intent,
        logLabel: String
    ) {
        val pendingIntent = PendingIntent.getBroadcast(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        // Android 12+ Exact Alarm Permission Check (Play Store audit compliant)
        val canScheduleExact = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            alarmManager.canScheduleExactAlarms()
        } else {
            true
        }

        if (canScheduleExact) {
            try {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                    alarmManager.setExactAndAllowWhileIdle(
                        AlarmManager.RTC_WAKEUP,
                        triggerAtMillis,
                        pendingIntent
                    )
                } else {
                    alarmManager.setExact(
                        AlarmManager.RTC_WAKEUP,
                        triggerAtMillis,
                        pendingIntent
                    )
                }
                Log.d(TAG, "Scheduled exact alarm for $logLabel at $triggerAtMillis")
                return
            } catch (e: SecurityException) {
                Log.w(TAG, "Exact alarm permission was revoked at runtime, falling back to WorkManager", e)
            }
        }

        // Graceful WorkManager Fallback if exact alarm is denied
        Log.d(TAG, "Using WorkManager fallback for $logLabel")
        val delayMillis = (triggerAtMillis - now).coerceAtLeast(0L)
        val inputData = Data.Builder()
            .putString("EVENT_ID", intent.getStringExtra("EVENT_ID") ?: "")
            .putString("EVENT_TITLE", intent.getStringExtra("EVENT_TITLE") ?: "Upcoming Event")
            .putString("DEADLINE_FORMATTED", intent.getStringExtra("DEADLINE_FORMATTED") ?: "")
            .putString("PACKAGE_INFO", intent.getStringExtra("PACKAGE_INFO") ?: "")
            .putString("RAW_TEXT", intent.getStringExtra("RAW_TEXT") ?: "")
            .putInt("ALARM_STAGE", intent.getIntExtra("ALARM_STAGE", 1))
            .putString("STAGE_TITLE", intent.getStringExtra("STAGE_TITLE") ?: "DEADLINE WARNING")
            .putString("CUSTOM_ALARM_ID", intent.getStringExtra("CUSTOM_ALARM_ID") ?: "")
            .putString("APPLY_URL", intent.getStringExtra("APPLY_URL") ?: "")
            .build()

        val workRequest = OneTimeWorkRequestBuilder<AlarmFallbackWorker>()
            .setInitialDelay(delayMillis, TimeUnit.MILLISECONDS)
            .setInputData(inputData)
            .addTag(workTag)
            .build()

        WorkManager.getInstance(context).enqueueUniqueWork(
            uniqueWorkName,
            ExistingWorkPolicy.REPLACE,
            workRequest
        )
    }

    fun cancelAlarm(context: Context, eventId: String, alarmId: String, stage: Int) {
        val requestCode = generateRequestCode(eventId, alarmId, stage)
        val intent = Intent(context, AlarmReceiver::class.java)
        val pendingIntent = PendingIntent.getBroadcast(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
        )
        if (pendingIntent != null) {
            val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
            alarmManager.cancel(pendingIntent)
            pendingIntent.cancel()
        }
        if (alarmId.isNotBlank()) {
            WorkManager.getInstance(context).cancelUniqueWork("fallback_$alarmId")
        }
    }

    fun cancelCutoffAlarms(context: Context, eventId: String, alarms: List<CustomAlarmEntity>) {
        for (alarm in alarms) {
            cancelAlarm(context, eventId, alarm.id, alarm.stage)
        }
        val snoozeRequestCode = safePositiveMod(eventId.hashCode() * 37 + 999, 1000000)
        val snoozePi = PendingIntent.getBroadcast(
            context,
            snoozeRequestCode,
            Intent(context, AlarmReceiver::class.java),
            PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
        )
        if (snoozePi != null) {
            val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
            alarmManager.cancel(snoozePi)
            snoozePi.cancel()
        }
        WorkManager.getInstance(context).cancelUniqueWork("snooze_$eventId")
        WorkManager.getInstance(context).cancelAllWorkByTag("alarm_$eventId")
        cancelPostDeadlineReminder(context, eventId)
    }

    fun schedulePostDeadlineReminder(context: Context, event: EventEntity) {
        if (event.isApplied) return
        val now = System.currentTimeMillis()
        val targetMillis = event.deadlineTimestamp + (5 * 60 * 1000L)
        if (targetMillis <= now) return

        initNotificationChannels(context)
        val delayMillis = targetMillis - now
        val workRequest = OneTimeWorkRequestBuilder<PostDeadlineReminderWorker>()
            .setInitialDelay(delayMillis, TimeUnit.MILLISECONDS)
            .setInputData(Data.Builder().putString("EVENT_ID", event.id).build())
            .addTag("post_deadline_${event.id}")
            .build()

        WorkManager.getInstance(context).enqueueUniqueWork(
            "post_deadline_${event.id}",
            ExistingWorkPolicy.REPLACE,
            workRequest
        )
    }

    fun cancelPostDeadlineReminder(context: Context, eventId: String) {
        WorkManager.getInstance(context).cancelUniqueWork("post_deadline_$eventId")
    }
}
