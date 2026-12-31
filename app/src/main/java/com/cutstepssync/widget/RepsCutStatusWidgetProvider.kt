package com.cutstepssync.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.view.View
import android.widget.RemoteViews
import androidx.compose.ui.graphics.asAndroidBitmap
import com.cutstepssync.MainActivity
import com.cutstepssync.R
import com.cutstepssync.SyncPreferences
import com.cutstepssync.data.db.AppDatabase
import com.cutstepssync.ui.theme.GymCompanionId
import com.cutstepssync.ui.theme.PetSpritePose
import com.cutstepssync.ui.theme.PixelPetSprites
import com.cutstepssync.ui.theme.RepsPaletteId
import com.cutstepssync.ui.theme.RepsPalettes
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import java.text.NumberFormat
import java.time.LocalDate
import java.util.Locale

/**
 * Minimalist dark-OLED Android Home-Screen Cut-Status Widget (`AppWidgetProvider`, zero extra
 * dependencies) displaying Today's Steps, Last Night's Sleep, Trailing 7-day Workouts, Latest
 * Weigh-In, and the user's active `24×24` Pixel Companion scaled razor-crisp (`filter = false`).
 */
class RepsCutStatusWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray,
    ) {
        if (appWidgetIds.isEmpty()) return
        val pending = goAsync()
        val appCtx = context.applicationContext
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                val views = buildRemoteViews(appCtx)
                appWidgetIds.forEach { widgetId ->
                    appWidgetManager.updateAppWidget(widgetId, views)
                }
            } catch (_: Throwable) {
                // Keep home-screen widget updates crash-safe under IPC or Room failures.
            } finally {
                pending.finish()
            }
        }
    }

    companion object {
        fun requestUpdate(context: Context) {
            val appCtx = context.applicationContext
            runCatching {
                val mgr = AppWidgetManager.getInstance(appCtx)
                val ids = mgr.getAppWidgetIds(ComponentName(appCtx, RepsCutStatusWidgetProvider::class.java))
                if (ids.isEmpty()) return
                val intent = Intent(appCtx, RepsCutStatusWidgetProvider::class.java).apply {
                    action = AppWidgetManager.ACTION_APPWIDGET_UPDATE
                    putExtra(AppWidgetManager.EXTRA_APPWIDGET_IDS, ids)
                }
                appCtx.sendBroadcast(intent)
            }
        }

        internal fun formatWidgetSnapshot(
            stepsToday: Long?,
            sleepHours: Double?,
            workouts7d: Int,
            latestWeightKg: Double?,
        ): WidgetSnapshot {
            val intFmt = NumberFormat.getIntegerInstance(Locale.US)
            val stepsLabel = stepsToday?.let { intFmt.format(it) } ?: "—"
            val sleepLabel = sleepHours?.let { String.format(Locale.US, "%.1fh", it) } ?: "—"
            val workoutsLabel = "$workouts7d / 7d"
            val weightLabel = latestWeightKg?.let { String.format(Locale.US, "%.1f kg", it) } ?: "Cut Status"
            return WidgetSnapshot(stepsLabel, sleepLabel, workoutsLabel, weightLabel)
        }

        private suspend fun buildRemoteViews(context: Context): RemoteViews {
            val prefs = SyncPreferences(context).load()
            val db = AppDatabase.getInstance(context)
            val today = LocalDate.now()
            val cutoff7d = today.minusDays(6).toString()

            val allBody = runCatching { db.bodyMetricDao().getAllMetricsOnce() }.getOrDefault(emptyList())
            val latestSleep = allBody
                .filter { it.sleepHours != null && it.date >= today.minusDays(2).toString() }
                .maxByOrNull { it.date }
                ?.sleepHours
            val latestWeight = allBody
                .filter { it.weightKg != null }
                .maxByOrNull { it.date }
                ?.weightKg

            val workouts7d = runCatching {
                db.workoutSetDao().countWorkoutDaysInRange(cutoff7d, today.toString())
            }.getOrDefault(0)

            val todaySteps = if (prefs.lastTodayDate == today.toString()) prefs.lastTodaySteps else null
            val snap = formatWidgetSnapshot(todaySteps, latestSleep, workouts7d, latestWeight)

            val views = RemoteViews(context.packageName, R.layout.widget_cut_status)
            views.setTextViewText(R.id.widget_steps_value, snap.stepsLabel)
            views.setTextViewText(R.id.widget_sleep_value, snap.sleepLabel)
            views.setTextViewText(R.id.widget_workouts_value, snap.workoutsLabel)
            views.setTextViewText(R.id.widget_weight_subtitle, snap.weightLabel)

            val companionId = GymCompanionId.fromId(prefs.gymCompanionId)
            if (companionId != GymCompanionId.NONE) {
                val paletteId = RepsPaletteId.fromId(prefs.themePaletteId)
                val palette = RepsPalettes.forId(paletteId)
                val atlas = PixelPetSprites.bakeAtlas(companionId, palette, palette.id.ambientStyle)
                val rawBmp = atlas.frames[PetSpritePose.IDLE_A]?.asAndroidBitmap()
                if (rawBmp != null) {
                    val crisp = Bitmap.createScaledBitmap(rawBmp, 96, 96, false)
                    views.setImageViewBitmap(R.id.widget_pet_image, crisp)
                    views.setViewVisibility(R.id.widget_pet_image, View.VISIBLE)
                }
            } else {
                views.setViewVisibility(R.id.widget_pet_image, View.GONE)
            }

            val launchIntent = Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            }
            val pi = PendingIntent.getActivity(
                context,
                4201,
                launchIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
            views.setOnClickPendingIntent(R.id.widget_root, pi)
            return views
        }
    }
}

internal data class WidgetSnapshot(
    val stepsLabel: String,
    val sleepLabel: String,
    val workoutsLabel: String,
    val weightLabel: String,
)
