package com.eventpulse.app.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.view.View
import android.widget.RemoteViews
import com.eventpulse.app.R
import com.eventpulse.app.alarm.BootReceiverEntryPoint
import com.eventpulse.app.ui.MainActivity
import com.eventpulse.app.util.DateTimeUtils
import dagger.hilt.android.EntryPointAccessors
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.util.concurrent.TimeUnit

class NextDeadlineWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        val pendingResult = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                updateWidgets(context.applicationContext, appWidgetManager, appWidgetIds)
            } finally {
                pendingResult.finish()
            }
        }
    }

    companion object {
        fun refreshAll(context: Context) {
            try {
                val appContext = context.applicationContext
                val manager = AppWidgetManager.getInstance(appContext)
                val ids = manager.getAppWidgetIds(
                    ComponentName(appContext, NextDeadlineWidgetProvider::class.java)
                )
                if (ids.isEmpty()) return
                CoroutineScope(Dispatchers.IO).launch {
                    updateWidgets(appContext, manager, ids)
                }
            } catch (_: Exception) {
            }
        }

        private suspend fun updateWidgets(
            context: Context,
            appWidgetManager: AppWidgetManager,
            appWidgetIds: IntArray
        ) {
            val now = System.currentTimeMillis()
            val nextEvent = try {
                val db = EntryPointAccessors.fromApplication(
                    context,
                    BootReceiverEntryPoint::class.java
                ).database()
                db.eventDao()
                    .getActiveUpcomingEventsList(now)
                    .filter { !it.isApplied }
                    .minByOrNull { it.deadlineTimestamp }
            } catch (_: Exception) {
                null
            }

            val launchIntent = Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            }
            val launchPendingIntent = PendingIntent.getActivity(
                context,
                901,
                launchIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )

            val quickSnapPendingIntent = QuickScanWidgetProvider.createQuickSnapPendingIntent(context)

            for (widgetId in appWidgetIds) {
                val views = RemoteViews(context.packageName, R.layout.widget_next_deadline)
                views.setOnClickPendingIntent(R.id.widgetRoot, launchPendingIntent)
                views.setOnClickPendingIntent(R.id.btnWidgetQuickCamera, quickSnapPendingIntent)

                if (nextEvent != null) {
                    views.setTextViewText(R.id.tvWidgetTitle, nextEvent.title)
                    val subtitle = buildString {
                        if (nextEvent.organizer.isNotBlank()) append(nextEvent.organizer)
                        if (!nextEvent.packageInfo.isNullOrBlank()) {
                            if (isNotEmpty()) append(" · ")
                            append(nextEvent.packageInfo)
                        }
                    }.ifBlank { "Upcoming Deadline" }
                    views.setTextViewText(R.id.tvWidgetSubtitle, subtitle)
                    val diff = (nextEvent.deadlineTimestamp - now).coerceAtLeast(0L)
                    val totalHours = TimeUnit.MILLISECONDS.toHours(diff)
                    val mins = TimeUnit.MILLISECONDS.toMinutes(diff) % 60
                    val countdown = when {
                        totalHours >= 24 -> "${totalHours / 24}d ${totalHours % 24}h left"
                        totalHours > 0 -> "${totalHours}h ${mins}m left"
                        else -> "${mins}m left"
                    }
                    views.setTextViewText(
                        R.id.tvWidgetCountdown,
                        "$countdown · ${DateTimeUtils.getDayKey(nextEvent.deadlineTimestamp)}, ${DateTimeUtils.formatTime(nextEvent.deadlineTimestamp)}"
                    )
                    views.setViewVisibility(R.id.tvWidgetSubtitle, View.VISIBLE)
                } else {
                    views.setTextViewText(R.id.tvWidgetTitle, "All deadlines clear")
                    views.setTextViewText(R.id.tvWidgetSubtitle, "Tap to scan a poster or browse Discover")
                    views.setTextViewText(R.id.tvWidgetCountdown, "No pending cutoffs")
                }

                appWidgetManager.updateAppWidget(widgetId, views)
            }
        }
    }
}
