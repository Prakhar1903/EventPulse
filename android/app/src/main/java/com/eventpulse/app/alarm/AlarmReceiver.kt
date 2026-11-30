package com.eventpulse.app.alarm

import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.PowerManager
import androidx.core.app.NotificationCompat
import com.eventpulse.app.capture.NotificationListenerEntryPoint
import dagger.hilt.android.EntryPointAccessors
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlin.math.abs

class AlarmReceiver : BroadcastReceiver() {

    companion object {
        const val ACTION_DISMISS = "com.eventpulse.app.ACTION_DISMISS_ALARM"
        const val ACTION_SNOOZE = "com.eventpulse.app.ACTION_SNOOZE_ALARM"
        const val ACTION_MARK_APPLIED = "com.eventpulse.app.ACTION_MARK_APPLIED_FROM_NOTIF"
    }

    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action
        val eventId = intent.getStringExtra("EVENT_ID") ?: ""

        val notificationManager =
            context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

        if (action == ACTION_MARK_APPLIED && eventId.isNotBlank()) {
            val notifId = intent.getIntExtra("NOTIF_ID", AlarmScheduler.notificationIdForEvent(eventId) + 5000)
            notificationManager.cancel(notifId)
            val pendingResult = goAsync()
            CoroutineScope(Dispatchers.IO).launch {
                try {
                    val entryPoint = EntryPointAccessors.fromApplication(
                        context.applicationContext,
                        NotificationListenerEntryPoint::class.java
                    )
                    entryPoint.eventRepository().markAsApplied(eventId, applied = true)
                } finally {
                    pendingResult.finish()
                }
            }
            return
        }

        // Handle inline actions
        if (action == ACTION_DISMISS) {
            notificationManager.cancel(AlarmScheduler.notificationIdForEvent(eventId))
            val customAlarmId = intent.getStringExtra("CUSTOM_ALARM_ID") ?: ""
            val stage = intent.getIntExtra("ALARM_STAGE", 1)
            if (eventId.isNotBlank()) {
                val pendingResult = goAsync()
                CoroutineScope(Dispatchers.IO).launch {
                    try {
                        val entryPoint = EntryPointAccessors.fromApplication(
                            context.applicationContext,
                            NotificationListenerEntryPoint::class.java
                        )
                        entryPoint.eventRepository().dismissSingleAlarm(eventId, customAlarmId, stage)
                    } finally {
                        pendingResult.finish()
                    }
                }
            }
            return
        }

        if (action == ACTION_SNOOZE) {
            notificationManager.cancel(AlarmScheduler.notificationIdForEvent(eventId))
            if (eventId.isNotBlank()) {
                AlarmScheduler.scheduleSnoozeAlarm(context.applicationContext, intent, delayMinutes = 10)
            }
            return
        }

        val eventTitle = intent.getStringExtra("EVENT_TITLE") ?: "Event Deadline"
        val deadlineFormatted = intent.getStringExtra("DEADLINE_FORMATTED") ?: ""
        val packageInfo = intent.getStringExtra("PACKAGE_INFO") ?: ""
        val rawText = intent.getStringExtra("RAW_TEXT") ?: ""
        val stage = intent.getIntExtra("ALARM_STAGE", 1)
        val stageTitle = intent.getStringExtra("STAGE_TITLE") ?: "UPCOMING DEADLINE"
        val customAlarmId = intent.getStringExtra("CUSTOM_ALARM_ID") ?: ""
        val applyUrl = intent.getStringExtra("APPLY_URL") ?: ""

        // 1. Acquire WakeLock
        val powerManager = context.getSystemService(Context.POWER_SERVICE) as PowerManager
        val wakeLock = powerManager.newWakeLock(
            PowerManager.FULL_WAKE_LOCK or PowerManager.ACQUIRE_CAUSES_WAKEUP or PowerManager.ON_AFTER_RELEASE,
            "EventPulse:AlarmWakeLock"
        )
        wakeLock.acquire(30000L) // 30 seconds max

        // 2. Intent to launch full-screen AlarmActivity
        val alarmIntent = Intent(context, AlarmActivity::class.java).apply {
            putExtra("EVENT_ID", eventId)
            putExtra("EVENT_TITLE", eventTitle)
            putExtra("DEADLINE_FORMATTED", deadlineFormatted)
            putExtra("PACKAGE_INFO", packageInfo)
            putExtra("RAW_TEXT", rawText)
            putExtra("ALARM_STAGE", stage)
            putExtra("STAGE_TITLE", stageTitle)
            putExtra("CUSTOM_ALARM_ID", customAlarmId)
            putExtra("APPLY_URL", applyUrl)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        }

        val notifId = AlarmScheduler.notificationIdForEvent(eventId)
        val fullScreenPendingIntent = PendingIntent.getActivity(
            context,
            notifId + stage * 10,
            alarmIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        // Dismiss Action PendingIntent
        val dismissIntent = Intent(context, AlarmReceiver::class.java).apply {
            this.action = ACTION_DISMISS
            putExtra("EVENT_ID", eventId)
            putExtra("ALARM_STAGE", stage)
            putExtra("CUSTOM_ALARM_ID", customAlarmId)
        }
        val dismissPendingIntent = PendingIntent.getBroadcast(
            context,
            notifId + 101,
            dismissIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        // Snooze Action PendingIntent
        val snoozeIntent = Intent(context, AlarmReceiver::class.java).apply {
            this.action = ACTION_SNOOZE
            putExtra("EVENT_ID", eventId)
            putExtra("EVENT_TITLE", eventTitle)
            putExtra("DEADLINE_FORMATTED", deadlineFormatted)
            putExtra("PACKAGE_INFO", packageInfo)
            putExtra("RAW_TEXT", rawText)
            putExtra("ALARM_STAGE", stage)
            putExtra("CUSTOM_ALARM_ID", customAlarmId)
            putExtra("APPLY_URL", applyUrl)
        }
        val snoozePendingIntent = PendingIntent.getBroadcast(
            context,
            notifId + 102,
            snoozeIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        AlarmScheduler.initNotificationChannels(context)

        // Android 14+ (API 34+) canUseFullScreenIntent check
        val canUseFsi = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            notificationManager.canUseFullScreenIntent()
        } else {
            true
        }

        val notificationTitle = "🚨 $stageTitle: $eventTitle"
        val notificationBuilder = NotificationCompat.Builder(context, AlarmScheduler.CHANNEL_ID_ALARM)
            .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
            .setContentTitle(notificationTitle)
            .setContentText("Deadline is $deadlineFormatted")
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setAutoCancel(false)
            .setOngoing(true)
            .addAction(android.R.drawable.ic_menu_close_clear_cancel, "Dismiss", dismissPendingIntent)
            .addAction(android.R.drawable.ic_lock_idle_alarm, "Snooze 10m", snoozePendingIntent)

        if (canUseFsi) {
            notificationBuilder.setFullScreenIntent(fullScreenPendingIntent, true)
        }

        val notification = notificationBuilder.build()
        notificationManager.notify(notifId, notification)

        // If full screen intent is allowed, also launch activity directly
        if (canUseFsi) {
            try {
                context.startActivity(alarmIntent)
            } catch (e: Exception) {
                e.printStackTrace()
            }
        }
    }
}
