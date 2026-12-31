package com.cutstepssync.notifications

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.SystemClock
import com.cutstepssync.BackgroundSyncWorker
import com.cutstepssync.SyncPreferences
import com.cutstepssync.data.WorkoutRepository
import com.cutstepssync.data.db.AppDatabase
import com.cutstepssync.ui.theme.RepsHaptics
import com.cutstepssync.widget.RepsCutStatusWidgetProvider
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong

/**
 * Handles lockscreen live workout notification actions (`+ Repeat Set` and `End Card`) directly
 * against Room without launching an Activity or unlocking the device.
 */
class WorkoutNotificationReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        val action = intent?.action ?: return
        when (action) {
            WorkoutLiveNotification.ACTION_DISMISS_CARD -> {
                WorkoutLiveNotification.dismiss(context)
            }
            WorkoutLiveNotification.ACTION_REPEAT_SET -> {
                val date = intent.getStringExtra(WorkoutLiveNotification.EXTRA_DATE) ?: return
                val exerciseId = intent.getLongExtra(WorkoutLiveNotification.EXTRA_EXERCISE_ID, -1L)
                if (exerciseId <= 0L) return
                val exerciseName = intent.getStringExtra(WorkoutLiveNotification.EXTRA_EXERCISE_NAME).orEmpty()
                val targetScheme = intent.getStringExtra(WorkoutLiveNotification.EXTRA_TARGET_SCHEME)?.ifBlank { null }
                val rawWeight = intent.getDoubleExtra(WorkoutLiveNotification.EXTRA_WEIGHT_KG, -1.0)
                val rawReps = intent.getIntExtra(WorkoutLiveNotification.EXTRA_REPS, -1)
                val reps = rawReps.takeIf { it > 0 }
                if (rawWeight < 0.0 && reps == null) return

                val nowElapsed = SystemClock.elapsedRealtime()
                val prevElapsed = lastRepeatElapsedMs.get()
                if (nowElapsed - prevElapsed < REPEAT_DEBOUNCE_MS) return
                if (!repeatInFlight.compareAndSet(false, true)) return
                lastRepeatElapsedMs.set(nowElapsed)

                val appCtx = context.applicationContext
                val pendingResult = goAsync()
                CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
                    try {
                        val db = AppDatabase.getInstance(appCtx)
                        val exercise = db.exerciseDao().findById(exerciseId)
                        if (exercise == null || exercise.isArchived) {
                            WorkoutLiveNotification.dismiss(appCtx)
                            return@launch
                        }
                        val weightKg = if (exercise.type == com.cutstepssync.data.db.ExerciseType.BODYWEIGHT_REPS) {
                            rawWeight.takeIf { it >= 0.0 } ?: 0.0
                        } else {
                            rawWeight.takeIf { it > 0.0 }
                        }
                        if (weightKg == null && reps == null) return@launch
                        val repo = WorkoutRepository(appCtx)
                        val saved = repo.logSet(
                            date = date,
                            exerciseId = exerciseId,
                            weightKg = weightKg,
                            reps = reps,
                        )
                        BackgroundSyncWorker.enqueueWorkoutSync(appCtx, delaySeconds = 45L)
                        RepsCutStatusWidgetProvider.requestUpdate(appCtx)
                        val isPr = saved.isWeightPr || saved.isRepPr || saved.isE1rmPr
                        if (isPr) {
                            RepsHaptics.performPrCelebration(appCtx)
                        } else {
                            RepsHaptics.performSetSaved(appCtx)
                        }
                        val exactTodaySets = db.workoutSetDao()
                            .getSetsForDateOnce(date)
                            .size
                        val liveEnabled = SyncPreferences(appCtx).load().liveWorkoutNotificationEnabled
                        WorkoutLiveNotification.syncOngoingWorkout(
                            context = appCtx,
                            enabled = liveEnabled,
                            date = date,
                            exerciseId = exerciseId,
                            exerciseName = exercise.name.ifBlank { exerciseName.ifBlank { "Workout" } },
                            targetScheme = targetScheme,
                            lastWeightKg = weightKg,
                            lastReps = reps,
                            completedSetsToday = exactTodaySets,
                            justHitPr = isPr,
                        )
                    } catch (_: Throwable) {
                        // Never allow uncaught BroadcastReceiver coroutine exceptions to crash the process.
                    } finally {
                        repeatInFlight.set(false)
                        pendingResult.finish()
                    }
                }
            }
        }
    }

    companion object {
        private const val REPEAT_DEBOUNCE_MS = 1500L
        private val repeatInFlight = AtomicBoolean(false)
        private val lastRepeatElapsedMs = AtomicLong(0L)
    }
}
