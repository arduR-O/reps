package app.reps.data.sync

import android.content.Context
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import app.reps.data.RepsRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.concurrent.TimeUnit

/**
 * 4-hour periodic and on-demand background sync worker.
 *
 * Captures automatic overnight sleep (`UsageStatsManager` + Health Connect steps), pulls
 * LLM-logged daily weights from the common Google Sheet, and pushes Health Connect steps
 * (`yesterday` + `today`), app-owned sleep, and FitNotes-format workouts CSV.
 */
class RepsSyncWorker(
    appContext: Context,
    params: WorkerParameters,
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result = withContext(Dispatchers.IO) {
        val repository = RepsRepository.getInstance(applicationContext)
        repository.captureAutomaticSleepIfPermitted()
        val allSucceeded = repository.syncAllStreams()
        if (allSucceeded || runAttemptCount >= MAX_RETRIES) {
            Result.success()
        } else {
            Result.retry()
        }
    }

    companion object {
        const val PERIODIC_WORK_NAME = "reps_periodic_4h_sync"
        private const val IMMEDIATE_WORK_NAME = "reps_immediate_sync"
        private const val MAX_RETRIES = 3

        private fun connectedConstraints(): Constraints = Constraints.Builder()
            .setRequiredNetworkType(NetworkType.CONNECTED)
            .build()

        /** Schedule the 4-hour periodic sync when a network connection is available. */
        fun schedulePeriodic(context: Context) {
            runCatching {
                val request = PeriodicWorkRequestBuilder<RepsSyncWorker>(4, TimeUnit.HOURS)
                    .setInitialDelay(15, TimeUnit.MINUTES)
                    .setConstraints(connectedConstraints())
                    .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.SECONDS)
                    .build()
                WorkManager.getInstance(context.applicationContext).enqueueUniquePeriodicWork(
                    PERIODIC_WORK_NAME,
                    ExistingPeriodicWorkPolicy.KEEP,
                    request,
                )
            }
        }

        /** Enqueue a coalesced one-time background sync after local workout or sleep edits. */
        fun enqueueSoon(context: Context, delaySeconds: Long = 10L) {
            runCatching {
                val builder = OneTimeWorkRequestBuilder<RepsSyncWorker>()
                    .setConstraints(connectedConstraints())
                    .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.SECONDS)
                if (delaySeconds > 0L) {
                    builder.setInitialDelay(delaySeconds, TimeUnit.SECONDS)
                }
                WorkManager.getInstance(context.applicationContext).enqueueUniqueWork(
                    IMMEDIATE_WORK_NAME,
                    ExistingWorkPolicy.REPLACE,
                    builder.build(),
                )
            }
        }
    }
}
