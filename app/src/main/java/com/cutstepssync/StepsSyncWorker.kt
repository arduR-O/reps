package com.cutstepssync

import android.content.Context
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.cutstepssync.data.WorkoutRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.util.concurrent.TimeUnit

class StepsSyncWorker(
    appContext: Context,
    params: WorkerParameters,
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result = withContext(Dispatchers.IO) {
        // Best-effort auto sleep capture (respects MANUAL overrides and Usage Access status).
        runCatching {
            WorkoutRepository(applicationContext).captureAutoSleepForDate(LocalDate.now())
        }
        val outcome = StepsSyncCoordinator.create(applicationContext).sync(isBackground = true)
        when {
            outcome.succeeded -> Result.success()
            outcome.retryable -> Result.retry()
            else -> Result.failure()
        }
    }

    companion object {
        private const val UNIQUE_WORK_NAME = "cut_steps_periodic_sync"
        private const val SYNC_INTERVAL_HOURS = 4L

        /** Register the 4-hour network-connected periodic background sync once. */
        fun schedulePeriodicSync(context: Context) {
            val constraints = Constraints.Builder()
                .setRequiredNetworkType(NetworkType.CONNECTED)
                .build()

            val request = PeriodicWorkRequestBuilder<StepsSyncWorker>(
                SYNC_INTERVAL_HOURS,
                TimeUnit.HOURS,
            )
                .setConstraints(constraints)
                .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.SECONDS)
                .build()

            WorkManager.getInstance(context.applicationContext).enqueueUniquePeriodicWork(
                UNIQUE_WORK_NAME,
                ExistingPeriodicWorkPolicy.KEEP,
                request,
            )
        }
    }
}
