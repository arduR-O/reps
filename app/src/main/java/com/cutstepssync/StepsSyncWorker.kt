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
import com.cutstepssync.widget.RepsCutStatusWidgetProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.util.concurrent.TimeUnit

class StepsSyncWorker(
    appContext: Context,
    params: WorkerParameters,
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result = withContext(Dispatchers.IO) {
        val repo = WorkoutRepository(applicationContext)
        // Best-effort auto sleep capture (respects MANUAL overrides and Usage Access status).
        runCatching {
            repo.captureAutoSleepForDate(LocalDate.now())
        }
        // Opt-in bidirectional Sheet weight/macro pull (never clobbers local workouts or sleep).
        if (SyncPreferences(applicationContext).load().sheetWeightPullEnabled) {
            runCatching { repo.pullBodyMetricsFromSheet(daysBack = 30) }
        }
        val outcome = StepsSyncCoordinator.create(applicationContext).sync(isBackground = true)
        RepsCutStatusWidgetProvider.requestUpdate(applicationContext)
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
