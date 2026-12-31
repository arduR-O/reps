package com.cutstepssync.notifications

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.cutstepssync.MainActivity
import com.cutstepssync.R
import com.cutstepssync.ui.components.formatKgCompact

/**
 * Opt-in lockscreen / shade ongoing workout card showing the active exercise, target scheme,
 * last logged set, and a 1-tap `+ Repeat Set` action button that logs directly into Room
 * without unlocking the phone. Strictly disabled by default until opted in via Settings.
 */
object WorkoutLiveNotification {
    const val CHANNEL_ID = "reps_live_workout"
    const val NOTIFICATION_ID = 4107

    const val ACTION_REPEAT_SET = "com.cutstepssync.action.REPEAT_SET"
    const val ACTION_DISMISS_CARD = "com.cutstepssync.action.DISMISS_LIVE_CARD"

    const val EXTRA_DATE = "extra_date"
    const val EXTRA_EXERCISE_ID = "extra_exercise_id"
    const val EXTRA_EXERCISE_NAME = "extra_exercise_name"
    const val EXTRA_TARGET_SCHEME = "extra_target_scheme"
    const val EXTRA_WEIGHT_KG = "extra_weight_kg"
    const val EXTRA_REPS = "extra_reps"
    const val EXTRA_SETS_TODAY = "extra_sets_today"

    fun hasPostPermission(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return true
        return ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.POST_NOTIFICATIONS,
        ) == PackageManager.PERMISSION_GRANTED
    }

    fun formatSummaryLine(
        lastWeightKg: Double?,
        lastReps: Int?,
        completedSetsToday: Int,
        justHitPr: Boolean = false,
    ): String {
        val setWord = if (completedSetsToday == 1) "1 set" else "$completedSetsToday sets"
        val lastDesc = when {
            lastWeightKg != null && lastWeightKg > 0.0 && lastReps != null && lastReps > 0 ->
                "${formatKgCompact(lastWeightKg)} kg × $lastReps"
            lastReps != null && lastReps > 0 -> "BW × $lastReps"
            else -> null
        }
        return when {
            justHitPr && lastDesc != null -> "PR! $lastDesc · $setWord today"
            lastDesc != null -> "Last $lastDesc · $setWord today"
            completedSetsToday > 0 -> "$setWord logged today"
            else -> "Ready for Set 1"
        }
    }

    fun formatRepeatActionLabel(lastWeightKg: Double?, lastReps: Int?): String? = when {
        lastWeightKg != null && lastWeightKg > 0.0 && lastReps != null && lastReps > 0 ->
            "+ Repeat ${formatKgCompact(lastWeightKg)}×$lastReps"
        lastReps != null && lastReps > 0 -> "+ Repeat BW×$lastReps"
        else -> null
    }

    fun syncOngoingWorkout(
        context: Context,
        enabled: Boolean,
        date: String,
        exerciseId: Long,
        exerciseName: String,
        targetScheme: String?,
        lastWeightKg: Double?,
        lastReps: Int?,
        completedSetsToday: Int,
        justHitPr: Boolean = false,
    ) {
        if (!enabled) {
            dismiss(context)
            return
        }
        if (!hasPostPermission(context)) return

        ensureChannel(context)

        val openAppIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val contentPi = PendingIntent.getActivity(
            context,
            101,
            openAppIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val title = if (!targetScheme.isNullOrBlank()) {
            "$exerciseName · $targetScheme"
        } else {
            exerciseName
        }
        val body = formatSummaryLine(
            lastWeightKg = lastWeightKg,
            lastReps = lastReps,
            completedSetsToday = completedSetsToday,
            justHitPr = justHitPr,
        )

        val builder = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_launcher_monochrome)
            .setContentTitle(title)
            .setContentText(body)
            .setContentIntent(contentPi)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setCategory(NotificationCompat.CATEGORY_WORKOUT)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setPriority(NotificationCompat.PRIORITY_LOW)

        val repeatLabel = formatRepeatActionLabel(lastWeightKg, lastReps)
        if (repeatLabel != null && exerciseId > 0L) {
            val repeatIntent = Intent(context, WorkoutNotificationReceiver::class.java).apply {
                action = ACTION_REPEAT_SET
                putExtra(EXTRA_DATE, date)
                putExtra(EXTRA_EXERCISE_ID, exerciseId)
                putExtra(EXTRA_EXERCISE_NAME, exerciseName)
                putExtra(EXTRA_TARGET_SCHEME, targetScheme.orEmpty())
                putExtra(EXTRA_WEIGHT_KG, lastWeightKg ?: -1.0)
                putExtra(EXTRA_REPS, lastReps ?: -1)
                putExtra(EXTRA_SETS_TODAY, completedSetsToday)
            }
            val repeatPi = PendingIntent.getBroadcast(
                context,
                102,
                repeatIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
            builder.addAction(0, repeatLabel, repeatPi)
        }

        val dismissIntent = Intent(context, WorkoutNotificationReceiver::class.java).apply {
            action = ACTION_DISMISS_CARD
        }
        val dismissPi = PendingIntent.getBroadcast(
            context,
            103,
            dismissIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        builder.addAction(0, "End Card", dismissPi)

        runCatching {
            NotificationManagerCompat.from(context).notify(NOTIFICATION_ID, builder.build())
        }
    }

    fun dismiss(context: Context) {
        runCatching {
            NotificationManagerCompat.from(context).cancel(NOTIFICATION_ID)
        }
    }

    private fun ensureChannel(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val mgr = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        if (mgr.getNotificationChannel(CHANNEL_ID) != null) return
        val channel = NotificationChannel(
            CHANNEL_ID,
            "Live Workout Card",
            NotificationManager.IMPORTANCE_LOW,
        ).apply {
            description = "Opt-in lockscreen card with active exercise and 1-tap repeat set."
            setShowBadge(false)
            lockscreenVisibility = android.app.Notification.VISIBILITY_PUBLIC
        }
        mgr.createNotificationChannel(channel)
    }
}
