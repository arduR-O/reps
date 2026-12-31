package com.cutstepssync.data.sleep

import android.Manifest
import android.app.AppOpsManager
import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.os.Process
import androidx.health.connect.client.HealthConnectClient
import androidx.health.connect.client.records.StepsRecord
import androidx.health.connect.client.request.ReadRecordsRequest
import androidx.health.connect.client.time.TimeRangeFilter
import com.cutstepssync.HealthConnectReader
import com.cutstepssync.domain.sleep.InferredSleep
import com.cutstepssync.domain.sleep.SleepInferenceEngine
import com.cutstepssync.domain.sleep.StepPulse
import com.cutstepssync.domain.sleep.UsageSignal
import com.cutstepssync.domain.sleep.UsageSignalType
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

class AndroidSleepDataSource(private val context: Context) {

    /** Return true when Android Usage Access (`PACKAGE_USAGE_STATS`) is granted to this app. */
    fun hasUsageAccess(): Boolean {
        val appOps = context.getSystemService(Context.APP_OPS_SERVICE) as? AppOpsManager ?: return false
        val mode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            @Suppress("DEPRECATION")
            appOps.unsafeCheckOpNoThrow(
                AppOpsManager.OPSTR_GET_USAGE_STATS,
                Process.myUid(),
                context.packageName,
            )
        } else {
            @Suppress("DEPRECATION")
            appOps.checkOpNoThrow(
                AppOpsManager.OPSTR_GET_USAGE_STATS,
                Process.myUid(),
                context.packageName,
            )
        }
        return when (mode) {
            AppOpsManager.MODE_ALLOWED -> true
            AppOpsManager.MODE_DEFAULT ->
                context.checkCallingOrSelfPermission(Manifest.permission.PACKAGE_USAGE_STATS) ==
                    PackageManager.PERMISSION_GRANTED
            else -> false
        }
    }

    /** Read UsageEvents + granular Health Connect StepsRecord pulses and infer last night's sleep. */
    suspend fun inferSleepForDate(
        wakeDate: LocalDate,
        fallAsleepOffsetMinutes: Int,
        zoneId: ZoneId = ZoneId.systemDefault(),
    ): InferredSleep? {
        if (!hasUsageAccess()) return null

        val windowStartMs = wakeDate.minusDays(1).atTime(20, 0).atZone(zoneId).toInstant().toEpochMilli()
        val windowEndMs = minOf(
            wakeDate.atTime(14, 0).atZone(zoneId).toInstant().toEpochMilli(),
            System.currentTimeMillis(),
        )
        if (windowEndMs <= windowStartMs) return null

        val signals = readUsageSignals(windowStartMs, windowEndMs)
        if (signals.isEmpty()) return null
        val stepPulses = readStepPulses(windowStartMs, windowEndMs)

        return SleepInferenceEngine.infer(
            wakeDate = wakeDate,
            events = signals,
            stepPulses = stepPulses,
            zoneId = zoneId,
            fallAsleepOffsetMinutes = fallAsleepOffsetMinutes,
            windowEndOverrideMs = windowEndMs,
        )
    }

    private fun readUsageSignals(startMs: Long, endMs: Long): List<UsageSignal> {
        val usageStats = context.getSystemService(Context.USAGE_STATS_SERVICE) as? UsageStatsManager
            ?: return emptyList()
        val usageEvents = usageStats.queryEvents(startMs, endMs) ?: return emptyList()
        val event = UsageEvents.Event()
        val signals = mutableListOf<UsageSignal>()
        val lastClockSignalByPkg = mutableMapOf<String, Long>()

        while (usageEvents.hasNextEvent()) {
            usageEvents.getNextEvent(event)
            val pkg = event.packageName
            val signalType = when (event.eventType) {
                UsageEvents.Event.SCREEN_NON_INTERACTIVE -> UsageSignalType.SCREEN_NON_INTERACTIVE
                UsageEvents.Event.SCREEN_INTERACTIVE -> UsageSignalType.SCREEN_INTERACTIVE
                UsageEvents.Event.KEYGUARD_HIDDEN -> UsageSignalType.KEYGUARD_HIDDEN
                UsageEvents.Event.ACTIVITY_RESUMED -> {
                    if (SleepInferenceEngine.isAlarmOrClockPackage(pkg)) {
                        if (pkg != null) lastClockSignalByPkg[pkg] = event.timeStamp
                        UsageSignalType.CLOCK_OR_ALARM_FOREGROUND
                    } else {
                        UsageSignalType.OTHER_FOREGROUND
                    }
                }
                UsageEvents.Event.USER_INTERACTION -> {
                    if (SleepInferenceEngine.isAlarmOrClockPackage(pkg)) {
                        val prevTs = if (pkg != null) lastClockSignalByPkg[pkg] else null
                        if (prevTs == null || event.timeStamp - prevTs > 60_000L) {
                            if (pkg != null) lastClockSignalByPkg[pkg] = event.timeStamp
                            UsageSignalType.CLOCK_OR_ALARM_FOREGROUND
                        } else {
                            null
                        }
                    } else {
                        null
                    }
                }
                else -> null
            }
            if (signalType != null) {
                signals.add(UsageSignal(event.timeStamp, signalType, pkg))
            }
        }
        return signals
    }

    /**
     * Read granular step pulses from Health Connect. Returns `null` when Health Connect is
     * unavailable or `READ_STEPS` is not granted so [SleepInferenceEngine] can distinguish
     * "permission missing" from "genuinely zero steps".
     */
    private suspend fun readStepPulses(startMs: Long, endMs: Long): List<StepPulse>? {
        val sdkStatus = HealthConnectClient.getSdkStatus(context, HealthConnectReader.HEALTH_CONNECT_PACKAGE)
        if (sdkStatus != HealthConnectClient.SDK_AVAILABLE) return null
        return runCatching {
            val client = HealthConnectClient.getOrCreate(context)
            val granted = client.permissionController.getGrantedPermissions()
            if (HealthConnectReader.READ_STEPS_PERMISSION !in granted) return@runCatching null

            val response = client.readRecords(
                ReadRecordsRequest(
                    recordType = StepsRecord::class,
                    timeRangeFilter = TimeRangeFilter.between(
                        Instant.ofEpochMilli(startMs),
                        Instant.ofEpochMilli(endMs),
                    ),
                ),
            )
            response.records.map { rec ->
                StepPulse(
                    startMs = rec.startTime.toEpochMilli(),
                    endMs = rec.endTime.toEpochMilli(),
                    count = rec.count,
                )
            }
        }.getOrNull()
    }
}
