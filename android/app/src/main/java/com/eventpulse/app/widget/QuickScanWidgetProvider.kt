package com.eventpulse.app.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import com.eventpulse.app.R
import com.eventpulse.app.ui.capture.QuickSnapActivity

class QuickScanWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        val snapIntent = createQuickSnapPendingIntent(context)
        for (widgetId in appWidgetIds) {
            val views = RemoteViews(context.packageName, R.layout.widget_quick_scan)
            views.setOnClickPendingIntent(R.id.quickScanWidgetRoot, snapIntent)
            appWidgetManager.updateAppWidget(widgetId, views)
        }
    }

    companion object {
        fun createQuickSnapPendingIntent(context: Context): PendingIntent {
            val intent = Intent(context, QuickSnapActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_NO_ANIMATION
            }
            return PendingIntent.getActivity(
                context,
                902,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
        }
    }
}
