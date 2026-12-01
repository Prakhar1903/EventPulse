package com.eventpulse.app.capture

import android.content.Context
import android.util.Base64
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.eventpulse.app.data.repository.EventRepository
import dagger.hilt.android.EntryPointAccessors
import java.io.File
import java.util.concurrent.TimeUnit

class OfflineAiExtractionWorker(
    private val context: Context,
    workerParams: WorkerParameters
) : CoroutineWorker(context, workerParams) {

    override suspend fun doWork(): Result {
        val repository = EntryPointAccessors.fromApplication(
            context.applicationContext,
            NotificationListenerEntryPoint::class.java
        ).eventRepository()

        return when (repository.processPendingOfflineAiScans()) {
            EventRepository.OfflineQueueResult.COMPLETED -> Result.success()
            EventRepository.OfflineQueueResult.RETRY_LATER -> Result.retry()
        }
    }

    companion object {
        private const val UNIQUE_WORK_NAME = "offline_ai_extraction_queue"

        fun enqueue(context: Context) {
            val constraints = Constraints.Builder()
                .setRequiredNetworkType(NetworkType.CONNECTED)
                .build()

            val request = OneTimeWorkRequestBuilder<OfflineAiExtractionWorker>()
                .setConstraints(constraints)
                .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 15, TimeUnit.SECONDS)
                .build()

            WorkManager.getInstance(context.applicationContext).enqueueUniqueWork(
                UNIQUE_WORK_NAME,
                ExistingWorkPolicy.REPLACE,
                request
            )
        }

        fun encodeImageFileToBase64(path: String?): String? {
            if (path.isNullOrBlank()) return null
            val file = File(path)
            if (!file.exists() || !file.isFile) return null
            return runCatching {
                Base64.encodeToString(file.readBytes(), Base64.NO_WRAP)
            }.getOrNull()
        }
    }
}
