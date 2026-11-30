package com.telefam.company.app.data.sync

import android.content.Context
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.telefam.company.app.TelefamApplication
import java.util.concurrent.TimeUnit

/**
 * Persistent background worker that silently retries queued offline messages, receipts,
 * view-once shred notifications, and chat settings once network connectivity returns,
 * even if the user closed the app or restarted the device.
 */
class TelefamOutboxSyncWorker(
    appContext: Context,
    workerParams: WorkerParameters
) : CoroutineWorker(appContext, workerParams) {

    override suspend fun doWork(): Result {
        val app = applicationContext as? TelefamApplication ?: return Result.success()
        val session = app.authRepository.restoreSession() ?: return Result.success()
        if (session.accessToken.isBlank()) return Result.success()

        app.chatRepository.drainOutboxSilently(forceReady = true)
        val remaining = app.chatRepository.hasPendingOutboxMutations()
        return if (remaining) {
            Result.retry()
        } else {
            app.chatRepository.refreshConversations()
            Result.success()
        }
    }
}

object TelefamOutboxSyncScheduler {
    private const val UNIQUE_WORK_NAME = "telefam_chat_outbox_sync"

    fun enqueue(context: Context) {
        val constraints = Constraints.Builder()
            .setRequiredNetworkType(NetworkType.CONNECTED)
            .build()

        val request = OneTimeWorkRequestBuilder<TelefamOutboxSyncWorker>()
            .setConstraints(constraints)
            .setBackoffCriteria(
                BackoffPolicy.EXPONENTIAL,
                15L,
                TimeUnit.SECONDS
            )
            .build()

        runCatching {
            WorkManager.getInstance(context.applicationContext).enqueueUniqueWork(
                UNIQUE_WORK_NAME,
                ExistingWorkPolicy.REPLACE,
                request
            )
        }
    }
}
