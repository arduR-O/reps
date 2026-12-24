package com.cutstepssync

import android.content.Context
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.cutstepssync.data.WorkoutRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.concurrent.TimeUnit

/**
 * Reliable, non-blocking background webhook sync worker triggered after instant local Room saves.
 * Runs asynchronously once connected and retries transient failures with exponential backoff.
 * On-device Health Connect write-back runs locally without waiting for network connectivity.
 */
class BackgroundSyncWorker(
    appContext: Context,
    params: WorkerParameters,
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result = withContext(Dispatchers.IO) {
        val repository = WorkoutRepository(applicationContext)
        val outcome = when (inputData.getString(KEY_ACTION)) {
            ACTION_BODY -> {
                val date = inputData.getString(KEY_DATE)?.takeIf { it.isNotBlank() }
                    ?: return@withContext Result.failure()
                repository.syncBodyMetricByDate(date, writeWeightToHealthConnect = false)
            }
            ACTION_WORKOUT -> repository.syncWorkoutsWebhook()
            else -> return@withContext Result.failure()
        }

        when {
            outcome.succeeded -> Result.success()
            outcome.retryable && runAttemptCount < MAX_RETRY_ATTEMPTS -> Result.retry()
            else -> Result.failure()
        }
    }

    companion object {
        private const val KEY_ACTION = "action"
        private const val KEY_DATE = "date"
        private const val ACTION_BODY = "body"
        private const val ACTION_WORKOUT = "workout"
        private const val MAX_RETRY_ATTEMPTS = 4

        /** Enqueue coalesced background webhook sync for a single body/sleep date after local save. */
        fun enqueueBodySync(context: Context, date: String) {
            if (SyncPreferences(context).load().webhookUrl.isBlank()) return
            runCatching {
                val request = OneTimeWorkRequestBuilder<BackgroundSyncWorker>()
                    .setConstraints(networkConnectedConstraints())
                    .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.SECONDS)
                    .setInputData(
                        workDataOf(
                            KEY_ACTION to ACTION_BODY,
                            KEY_DATE to date.take(16),
                        ),
                    )
                    .build()

                WorkManager.getInstance(context.applicationContext).enqueueUniqueWork(
                    "sync_body_${date.take(16)}",
                    ExistingWorkPolicy.REPLACE,
                    request,
                )
            }
        }

        /** Enqueue coalesced background workouts CSV webhook sync (optional debounce delay for per-set saves). */
        fun enqueueWorkoutSync(context: Context, delaySeconds: Long = 0L) {
            if (SyncPreferences(context).load().webhookUrl.isBlank()) return
            runCatching {
                val builder = OneTimeWorkRequestBuilder<BackgroundSyncWorker>()
                    .setConstraints(networkConnectedConstraints())
                    .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.SECONDS)
                    .setInputData(workDataOf(KEY_ACTION to ACTION_WORKOUT))
                if (delaySeconds > 0L) {
                    builder.setInitialDelay(delaySeconds, TimeUnit.SECONDS)
                }
                val request = builder.build()

                WorkManager.getInstance(context.applicationContext).enqueueUniqueWork(
                    "sync_workouts",
                    ExistingWorkPolicy.REPLACE,
                    request,
                )
            }
        }

        private fun networkConnectedConstraints(): Constraints = Constraints.Builder()
            .setRequiredNetworkType(NetworkType.CONNECTED)
            .build()
    }
}
