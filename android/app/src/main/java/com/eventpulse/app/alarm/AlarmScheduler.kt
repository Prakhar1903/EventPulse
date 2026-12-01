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

object AlarmScheduler {

    private const val TAG = "AlarmScheduler"
    const val CHANNEL_ID_ALARM = "eventpulse_alarm_channel"
    const val CHANNEL_ID_INFO = "eventpulse_info_channel"

    private fun uniqueAlarmWorkName(eventId: String, alarmId: String): String =
        "alarm_work_${eventId}_${alarmId}"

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

    private fun generateRequestCode(eventId: String, alarmId: String, stage: Int): Int {
        val rawHash = "$eventId|$alarmId|$stage".hashCode()
        return (rawHash and 0x7FFFFFFF) % 1_000_000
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
                        alarm.triggerTimestamp,
                        pendingIntent
                    )
                } else {
                    alarmManager.setExact(
                        AlarmManager.RTC_WAKEUP,
                        alarm.triggerTimestamp,
                        pendingIntent
                    )
                }
                Log.d(TAG, "Scheduled exact alarm for ${event.title} at ${alarm.triggerTimestamp}")
                return
            } catch (e: SecurityException) {
                Log.w(TAG, "Exact alarm permission was revoked at runtime, falling back to WorkManager", e)
            }
        }

        // Graceful WorkManager Fallback if exact alarm is denied
        Log.d(TAG, "Using WorkManager fallback for ${event.title}")
        val delayMillis = alarm.triggerTimestamp - now
        val inputData = Data.Builder()
            .putString("EVENT_ID", event.id)
            .putString("EVENT_TITLE", event.title)
            .putString("DEADLINE_FORMATTED", event.deadlineFormatted)
            .putInt("ALARM_STAGE", alarm.stage)
            .putString("STAGE_TITLE", alarm.label)
            .putString("APPLY_URL", event.applyUrl ?: "")
            .build()

        val workRequest = OneTimeWorkRequestBuilder<AlarmFallbackWorker>()
            .setInitialDelay(delayMillis, TimeUnit.MILLISECONDS)
            .setInputData(inputData)
            .addTag("alarm_${event.id}")
            .addTag("alarm_${event.id}_${alarm.id}")
            .build()

        WorkManager.getInstance(context).enqueueUniqueWork(
            uniqueAlarmWorkName(event.id, alarm.id),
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
        WorkManager.getInstance(context).cancelUniqueWork(uniqueAlarmWorkName(eventId, alarmId))
    }

    fun cancelCutoffAlarms(context: Context, eventId: String, alarms: List<CustomAlarmEntity>) {
        for (alarm in alarms) {
            cancelAlarm(context, eventId, alarm.id, alarm.stage)
        }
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
            .addTag("alarm_${event.id}")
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
