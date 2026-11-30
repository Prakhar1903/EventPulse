package com.eventpulse.app.alarm

import android.content.Context
import android.content.Intent
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters

class AlarmFallbackWorker(
    private val context: Context,
    workerParams: WorkerParameters
) : CoroutineWorker(context, workerParams) {

    override suspend fun doWork(): Result {
        val eventId = inputData.getString("EVENT_ID") ?: return Result.failure()
        val title = inputData.getString("EVENT_TITLE") ?: "Upcoming Event"
        val deadlineFormatted = inputData.getString("DEADLINE_FORMATTED") ?: ""
        val packageInfo = inputData.getString("PACKAGE_INFO") ?: ""
        val rawText = inputData.getString("RAW_TEXT") ?: ""
        val stage = inputData.getInt("ALARM_STAGE", 1)
        val stageTitle = inputData.getString("STAGE_TITLE") ?: "DEADLINE WARNING"
        val customAlarmId = inputData.getString("CUSTOM_ALARM_ID") ?: ""
        val applyUrl = inputData.getString("APPLY_URL") ?: ""

        val intent = Intent(context, AlarmReceiver::class.java).apply {
            putExtra("EVENT_ID", eventId)
            putExtra("EVENT_TITLE", title)
            putExtra("DEADLINE_FORMATTED", deadlineFormatted)
            putExtra("PACKAGE_INFO", packageInfo)
            putExtra("RAW_TEXT", rawText)
            putExtra("ALARM_STAGE", stage)
            putExtra("STAGE_TITLE", stageTitle)
            putExtra("CUSTOM_ALARM_ID", customAlarmId)
            putExtra("APPLY_URL", applyUrl)
        }

        context.sendBroadcast(intent)
        return Result.success()
    }
}
