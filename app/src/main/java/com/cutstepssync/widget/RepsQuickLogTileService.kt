package com.cutstepssync.widget

import android.app.PendingIntent
import android.content.Intent
import android.graphics.drawable.Icon
import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import com.cutstepssync.MainActivity
import com.cutstepssync.R
import com.cutstepssync.SyncPreferences
import com.cutstepssync.data.db.AppDatabase
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.NumberFormat
import java.time.LocalDate
import java.util.Locale

/**
 * Zero-drain Android Quick Settings Tile showing today's live training & step status right in
 * the notification shade, and launching directly into Reps' Log tab with 1 tap.
 */
class RepsQuickLogTileService : TileService() {
    private var tileScope: CoroutineScope? = null

    override fun onStartListening() {
        super.onStartListening()
        val tile = qsTile ?: return
        tile.label = "Reps"
        tile.icon = Icon.createWithResource(this, R.drawable.ic_launcher_monochrome)
        tile.state = Tile.STATE_ACTIVE
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            tile.subtitle = "Log Workout"
        }
        tile.updateTile()

        tileScope?.cancel()
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        tileScope = scope
        val appCtx = applicationContext
        scope.launch {
            val subtitle = runCatching {
                val today = LocalDate.now().toString()
                val prefs = SyncPreferences(appCtx).load()
                val setsToday = AppDatabase.getInstance(appCtx)
                    .workoutSetDao()
                    .getSetsForDateOnce(today)
                    .size
                val stepsToday = if (prefs.lastTodayDate == today) prefs.lastTodaySteps else null
                formatTileSubtitle(stepsToday, setsToday)
            }.getOrDefault("Log Workout")
            withContext(Dispatchers.Main) {
                val liveTile = qsTile ?: return@withContext
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    liveTile.subtitle = subtitle
                }
                liveTile.state = Tile.STATE_ACTIVE
                liveTile.updateTile()
            }
        }
    }

    override fun onStopListening() {
        tileScope?.cancel()
        tileScope = null
        super.onStopListening()
    }

    override fun onClick() {
        super.onClick()
        val launchIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            val pi = PendingIntent.getActivity(
                this,
                4301,
                launchIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
            startActivityAndCollapse(pi)
        } else {
            @Suppress("DEPRECATION")
            startActivityAndCollapse(launchIntent)
        }
    }

    companion object {
        internal fun formatTileSubtitle(stepsToday: Long?, setsToday: Int): String {
            val parts = mutableListOf<String>()
            if (setsToday > 0) {
                parts.add(if (setsToday == 1) "1 set" else "$setsToday sets")
            }
            if (stepsToday != null && stepsToday > 0L) {
                val fmt = NumberFormat.getIntegerInstance(Locale.US).format(stepsToday)
                parts.add("$fmt steps")
            }
            return if (parts.isEmpty()) "Log Workout" else parts.joinToString(" · ")
        }
    }
}
