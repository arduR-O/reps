package app.reps.data.health

import android.app.AppOpsManager
import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.Context
import android.content.Intent
import android.os.Process
import android.provider.Settings
import app.reps.domain.sleep.RawScreenEvent
import app.reps.domain.sleep.ScreenEventKind
import app.reps.domain.sleep.SleepInferenceEngine
import java.time.LocalDate
import java.time.ZoneId

/**
 * Query device screen, keyguard, and alarm events from `UsageStatsManager`.
 *
 * Supplies passive interaction intervals for zero-battery sleep inference.
 */
class UsageStatsGateway(private val context: Context) {

    /** Return whether `PACKAGE_USAGE_STATS` is granted in system Usage Access. */
    fun hasUsageStatsPermission(): Boolean {
        val appOps = context.getSystemService(Context.APP_OPS_SERVICE) as? AppOpsManager ?: return false
        val mode = appOps.checkOpNoThrow(
            AppOpsManager.OPSTR_GET_USAGE_STATS,
            Process.myUid(),
            context.packageName,
        )
        return mode == AppOpsManager.MODE_ALLOWED
    }

    /** Build an intent opening Android's Usage Access settings page. */
    fun createUsageAccessSettingsIntent(): Intent =
        Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

    /**
     * Read screen, keyguard, and alarm events for the night ending on [sleepDate].
     *
     * Queries 2 hours prior to `20:00` yesterday so initial screen state at `20:00` is known accurately.
     */
    fun readEventsForSleepDate(
        sleepDate: LocalDate,
        zoneId: ZoneId = ZoneId.systemDefault(),
    ): List<RawScreenEvent> {
        if (!hasUsageStatsPermission()) return emptyList()
        val manager = context.getSystemService(Context.USAGE_STATS_SERVICE) as? UsageStatsManager
            ?: return emptyList()

        val (windowStartMs, windowEndMs) = SleepInferenceEngine.scanWindowBoundsMillis(sleepDate, zoneId)
        val lookbackStartMs = windowStartMs - PRE_WINDOW_LOOKBACK_MS
        val usageEvents = runCatching { manager.queryEvents(lookbackStartMs, windowEndMs) }.getOrNull()
            ?: return emptyList()

        val collected = mutableListOf<RawScreenEvent>()
        val event = UsageEvents.Event()
        while (usageEvents.hasNextEvent()) {
            usageEvents.getNextEvent(event)
            val pkg = event.packageName.orEmpty()
            val ts = event.timeStamp
            when (event.eventType) {
                UsageEvents.Event.SCREEN_NON_INTERACTIVE -> {
                    collected += RawScreenEvent(ts, ScreenEventKind.SCREEN_OFF, pkg)
                }
                UsageEvents.Event.SCREEN_INTERACTIVE -> {
                    collected += RawScreenEvent(ts, ScreenEventKind.SCREEN_ON, pkg)
                }
                UsageEvents.Event.KEYGUARD_HIDDEN -> {
                    collected += RawScreenEvent(ts, ScreenEventKind.KEYGUARD_HIDDEN, pkg)
                }
                UsageEvents.Event.ACTIVITY_RESUMED -> {
                    if (SleepInferenceEngine.isClockOrAlarmPackage(pkg)) {
                        collected += RawScreenEvent(ts, ScreenEventKind.CLOCK_OR_ALARM_FOREGROUND, pkg)
                    }
                }
            }
        }
        return collected
    }

    companion object {
        private const val PRE_WINDOW_LOOKBACK_MS = 2L * 3_600_000L
    }
}
