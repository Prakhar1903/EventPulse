package com.eventpulse.app.alarm

import android.Manifest
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.eventpulse.app.capture.NotificationListenerEntryPoint
import com.eventpulse.app.ui.MainActivity
import dagger.hilt.android.EntryPointAccessors
import kotlin.math.abs

class PostDeadlineReminderWorker(
    private val context: Context,
    workerParams: WorkerParameters
) : CoroutineWorker(context, workerParams) {

    override suspend fun doWork(): Result {
        val eventId = inputData.getString("EVENT_ID") ?: return Result.failure()

        val entryPoint = EntryPointAccessors.fromApplication(
            context.applicationContext,
            NotificationListenerEntryPoint::class.java
        )
        val repository = entryPoint.eventRepository()
        val event = repository.getEventById(eventId) ?: return Result.success()

        if (event.status != "scheduled" || event.isApplied) {
            return Result.success()
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            return Result.success()
        }

        AlarmScheduler.initNotificationChannels(context)
        val notifId = AlarmScheduler.notificationIdForEvent(event.id) + 5000

        val openIntent = PendingIntent.getActivity(
            context,
            notifId,
            Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val markAppliedIntent = Intent(context, AlarmReceiver::class.java).apply {
            action = AlarmReceiver.ACTION_MARK_APPLIED
            putExtra("EVENT_ID", event.id)
            putExtra("NOTIF_ID", notifId)
        }
        val markAppliedPendingIntent = PendingIntent.getBroadcast(
            context,
            notifId + 1,
            markAppliedIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(context, AlarmScheduler.CHANNEL_ID_INFO)
            .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
            .setContentTitle("Did you apply to ${event.title}?")
            .setContentText("Registration cutoff just passed. Mark applied to silence follow-ups.")
            .setContentIntent(openIntent)
            .addAction(android.R.drawable.ic_menu_save, "Mark Applied", markAppliedPendingIntent)
            .setAutoCancel(true)
            .build()

        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        nm.notify(notifId, notification)

        return Result.success()
    }
}
