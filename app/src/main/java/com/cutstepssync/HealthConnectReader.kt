package com.cutstepssync

import android.content.Context
import androidx.health.connect.client.HealthConnectClient
import androidx.health.connect.client.HealthConnectFeatures
import androidx.health.connect.client.permission.HealthPermission
import androidx.health.connect.client.records.StepsRecord
import androidx.health.connect.client.request.AggregateRequest
import androidx.health.connect.client.time.TimeRangeFilter
import java.time.Clock
import java.time.LocalDate
import java.time.LocalDateTime

enum class SdkAvailability {
    AVAILABLE,
    UPDATE_REQUIRED,
    UNAVAILABLE,
}

data class HealthConnectStatus(
    val availability: SdkAvailability,
    val hasReadSteps: Boolean,
    val hasBackgroundRead: Boolean,
    val backgroundReadSupported: Boolean,
) {
    val allRequiredPermissionsGranted: Boolean
        get() = availability == SdkAvailability.AVAILABLE &&
            hasReadSteps &&
            (!backgroundReadSupported || hasBackgroundRead)

    /** Return the permission set to request via Health Connect's permission contract. */
    fun permissionsToRequest(): Set<String> = buildSet {
        add(HealthConnectReader.READ_STEPS_PERMISSION)
        if (backgroundReadSupported) {
            add(HealthConnectReader.READ_BACKGROUND_PERMISSION)
        }
    }
}

data class DailyStepsSnapshot(
    val yesterdayDate: LocalDate,
    val yesterdaySteps: Long,
    val todayDate: LocalDate,
    val todaySteps: Long,
)

class HealthConnectReader(
    private val context: Context,
    private val clock: Clock = Clock.systemDefaultZone(),
) {
    /** Inspect Health Connect SDK availability and currently granted step permissions. */
    suspend fun getStatus(): HealthConnectStatus {
        return when (HealthConnectClient.getSdkStatus(context, HEALTH_CONNECT_PACKAGE)) {
            HealthConnectClient.SDK_AVAILABLE -> {
                val client = HealthConnectClient.getOrCreate(context)
                val granted = client.permissionController.getGrantedPermissions()
                val backgroundSupported = client.features.getFeatureStatus(
                    HealthConnectFeatures.FEATURE_READ_HEALTH_DATA_IN_BACKGROUND,
                ) == HealthConnectFeatures.FEATURE_STATUS_AVAILABLE

                HealthConnectStatus(
                    availability = SdkAvailability.AVAILABLE,
                    hasReadSteps = READ_STEPS_PERMISSION in granted,
                    hasBackgroundRead = READ_BACKGROUND_PERMISSION in granted,
                    backgroundReadSupported = backgroundSupported,
                )
            }

            HealthConnectClient.SDK_UNAVAILABLE_PROVIDER_UPDATE_REQUIRED -> HealthConnectStatus(
                availability = SdkAvailability.UPDATE_REQUIRED,
                hasReadSteps = false,
                hasBackgroundRead = false,
                backgroundReadSupported = false,
            )

            else -> HealthConnectStatus(
                availability = SdkAvailability.UNAVAILABLE,
                hasReadSteps = false,
                hasBackgroundRead = false,
                backgroundReadSupported = false,
            )
        }
    }

    /** Aggregate total steps for yesterday and today in the device's local timezone. */
    suspend fun readYesterdayAndTodaySteps(): DailyStepsSnapshot {
        val client = HealthConnectClient.getOrCreate(context)
        val windows = StepRanges.buildWindows(LocalDateTime.now(clock))
        val yesterdaySteps = aggregateSteps(client, windows.yesterday)
        val todaySteps = aggregateSteps(client, windows.today)
        return DailyStepsSnapshot(
            yesterdayDate = windows.yesterday.date,
            yesterdaySteps = yesterdaySteps,
            todayDate = windows.today.date,
            todaySteps = todaySteps,
        )
    }

    private suspend fun aggregateSteps(
        client: HealthConnectClient,
        window: DayStepWindow,
    ): Long {
        // TimeRangeFilter.between rejects start >= end, which can happen at exact midnight.
        if (!window.end.isAfter(window.start)) {
            return 0L
        }

        val request = AggregateRequest(
            metrics = setOf(StepsRecord.COUNT_TOTAL),
            timeRangeFilter = TimeRangeFilter.between(window.start, window.end),
        )
        val result = client.aggregate(request)
        return result[StepsRecord.COUNT_TOTAL] ?: 0L
    }

    companion object {
        const val HEALTH_CONNECT_PACKAGE: String = "com.google.android.apps.healthdata"
        val READ_STEPS_PERMISSION: String = HealthPermission.getReadPermission(StepsRecord::class)
        val READ_BACKGROUND_PERMISSION: String =
            HealthPermission.PERMISSION_READ_HEALTH_DATA_IN_BACKGROUND
    }
}
