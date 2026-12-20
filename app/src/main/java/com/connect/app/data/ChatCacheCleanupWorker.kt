package com.connect.app.data

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import java.util.concurrent.TimeUnit

/**
 * Keeps the temporary chat cache aligned with the server's 48-hour retention,
 * including when the app is not currently open.
 */
class ChatCacheCleanupWorker(
    appContext: Context,
    workerParams: WorkerParameters
) : CoroutineWorker(appContext, workerParams) {

    override suspend fun doWork(): Result = try {
        ChatMessageCache(applicationContext).cleanupExpiredMessages()
        ChatMediaCache(applicationContext).cleanup()
        Result.success()
    } catch (_: Exception) {
        Result.retry()
    }

    companion object {
        private const val WORK_NAME = "connect-chat-cache-cleanup"

        fun schedule(context: Context) {
            val request = PeriodicWorkRequestBuilder<ChatCacheCleanupWorker>(12, TimeUnit.HOURS)
                .build()
            WorkManager.getInstance(context).enqueueUniquePeriodicWork(
                WORK_NAME,
                ExistingPeriodicWorkPolicy.KEEP,
                request
            )
        }
    }
}
