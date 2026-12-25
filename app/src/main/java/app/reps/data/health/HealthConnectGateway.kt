package app.reps.data.health

import android.content.Context
import androidx.health.connect.client.HealthConnectClient
import androidx.health.connect.client.permission.HealthPermission
import androidx.health.connect.client.records.ExerciseSessionRecord
import androidx.health.connect.client.records.StepsRecord
import androidx.health.connect.client.records.WeightRecord
import androidx.health.connect.client.records.metadata.Metadata
import androidx.health.connect.client.request.AggregateRequest
import androidx.health.connect.client.request.ReadRecordsRequest
import androidx.health.connect.client.time.TimeRangeFilter
import androidx.health.connect.client.units.Mass
import app.reps.domain.model.NumberFormatters
import app.reps.domain.sleep.StepInterval
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId

/** Availability status of Android Health Connect on the current device. */
enum class HealthConnectAvailability {
    AVAILABLE,
    UPDATE_REQUIRED,
    UNAVAILABLE,
}

/**
 * Read Health Connect steps and optionally write workout and weight records.
 *
 * Aggregates local daily step totals and granular step intervals, and gates
 * [ExerciseSessionRecord] and [WeightRecord] writes behind user toggles.
 */
class HealthConnectGateway(private val context: Context) {

    /** Inspect whether Health Connect is installed and ready on this device. */
    fun checkAvailability(): HealthConnectAvailability {
        val status = runCatching {
            HealthConnectClient.getSdkStatus(context, PROVIDER_PACKAGE)
        }.getOrDefault(HealthConnectClient.SDK_UNAVAILABLE)
        return when (status) {
            HealthConnectClient.SDK_AVAILABLE -> HealthConnectAvailability.AVAILABLE
            HealthConnectClient.SDK_UNAVAILABLE_PROVIDER_UPDATE_REQUIRED -> HealthConnectAvailability.UPDATE_REQUIRED
            else -> HealthConnectAvailability.UNAVAILABLE
        }
    }

    private fun clientOrNull(): HealthConnectClient? {
        if (checkAvailability() != HealthConnectAvailability.AVAILABLE) return null
        return runCatching { HealthConnectClient.getOrCreate(context) }.getOrNull()
    }

    /** Return currently granted Health Connect permission strings. */
    suspend fun getGrantedPermissions(): Set<String> {
        val client = clientOrNull() ?: return emptySet()
        return runCatching { client.permissionController.getGrantedPermissions() }.getOrDefault(emptySet())
    }

    /** Return whether `READ_STEPS` is currently granted. */
    suspend fun hasReadStepsPermission(): Boolean =
        READ_STEPS_PERMISSION in getGrantedPermissions()

    /** Return whether `READ_HEALTH_DATA_IN_BACKGROUND` is currently granted. */
    suspend fun hasBackgroundReadPermission(): Boolean =
        READ_BACKGROUND_PERMISSION in getGrantedPermissions()

    /**
     * Aggregate total step count for [date] in [zoneId] via Health Connect.
     *
     * Uses exact zoned `[startOfDay, nextStartOfDay)` instants so DST transitions never fail.
     */
    suspend fun readDailyStepsTotal(
        date: LocalDate,
        zoneId: ZoneId = ZoneId.systemDefault(),
    ): Long? {
        val client = clientOrNull() ?: return null
        if (!hasReadStepsPermission()) return null

        val startInstant = date.atStartOfDay(zoneId).toInstant()
        val endInstant = date.plusDays(1).atStartOfDay(zoneId).toInstant()
        return runCatching {
            val response = client.aggregate(
                AggregateRequest(
                    metrics = setOf(StepsRecord.COUNT_TOTAL),
                    timeRangeFilter = TimeRangeFilter.between(startInstant, endInstant),
                ),
            )
            response[StepsRecord.COUNT_TOTAL] ?: 0L
        }.getOrNull()
    }

    /** Read granular [StepsRecord] intervals in `[startEpochMs, endEpochMs]`. */
    suspend fun readStepIntervals(startEpochMs: Long, endEpochMs: Long): List<StepInterval> {
        val client = clientOrNull() ?: return emptyList()
        if (!hasReadStepsPermission()) return emptyList()

        return runCatching {
            val collected = mutableListOf<StepInterval>()
            var nextToken: String? = null
            var pages = 0
            do {
                val response = client.readRecords(
                    ReadRecordsRequest(
                        recordType = StepsRecord::class,
                        timeRangeFilter = TimeRangeFilter.between(
                            Instant.ofEpochMilli(startEpochMs),
                            Instant.ofEpochMilli(endEpochMs),
                        ),
                        pageToken = nextToken,
                    ),
                )
                for (record in response.records) {
                    collected += StepInterval(
                        startEpochMillis = record.startTime.toEpochMilli(),
                        endEpochMillis = record.endTime.toEpochMilli(),
                        count = record.count,
                    )
                }
                nextToken = response.pageToken
                pages++
            } while (!nextToken.isNullOrEmpty() && pages < 20)
            collected
        }.getOrDefault(emptyList())
    }

    /** Write an [ExerciseSessionRecord] when workout write-back is permitted. */
    suspend fun writeExerciseSessionIfPermitted(
        date: LocalDate,
        title: String,
        notes: String,
        durationMinutes: Long = 60L,
        zoneId: ZoneId = ZoneId.systemDefault(),
    ): Boolean {
        val client = clientOrNull() ?: return false
        if (WRITE_EXERCISE_PERMISSION !in getGrantedPermissions()) return false

        val nowZoned = Instant.now().atZone(zoneId)
        val endZdt = if (date == nowZoned.toLocalDate()) {
            nowZoned
        } else {
            date.atTime(18, 0).atZone(zoneId)
        }
        val startZdt = endZdt.minusMinutes(durationMinutes.coerceIn(10L, 240L))

        val record = ExerciseSessionRecord(
            startTime = startZdt.toInstant(),
            startZoneOffset = startZdt.offset,
            endTime = endZdt.toInstant(),
            endZoneOffset = endZdt.offset,
            metadata = Metadata.manualEntry(clientRecordId = "reps_workout_$date"),
            exerciseType = ExerciseSessionRecord.EXERCISE_TYPE_STRENGTH_TRAINING,
            title = title,
            notes = notes.takeIf { it.isNotBlank() },
        )
        return runCatching {
            client.insertRecords(listOf(record))
            true
        }.getOrDefault(false)
    }

    /** Write a [WeightRecord] when weight write-back is enabled and permitted. */
    suspend fun writeWeightIfPermitted(
        date: LocalDate,
        timeHm: String?,
        weightKg: Double,
        zoneId: ZoneId = ZoneId.systemDefault(),
    ): Boolean {
        if (weightKg <= 0.0) return false
        val client = clientOrNull() ?: return false
        if (WRITE_WEIGHT_PERMISSION !in getGrantedPermissions()) return false

        val localTime = NumberFormatters.parseLocalTimeFlexible(timeHm) ?: LocalTime.of(8, 0)
        val zdt = date.atTime(localTime).atZone(zoneId)
        val record = WeightRecord(
            time = zdt.toInstant(),
            zoneOffset = zdt.offset,
            weight = Mass.kilograms(weightKg),
            metadata = Metadata.manualEntry(clientRecordId = "reps_weight_$date"),
        )
        return runCatching {
            client.insertRecords(listOf(record))
            true
        }.getOrDefault(false)
    }

    companion object {
        const val PROVIDER_PACKAGE = "com.google.android.apps.healthdata"

        val READ_STEPS_PERMISSION: String = HealthPermission.getReadPermission(StepsRecord::class)
        const val READ_BACKGROUND_PERMISSION: String = HealthPermission.PERMISSION_READ_HEALTH_DATA_IN_BACKGROUND
        val WRITE_EXERCISE_PERMISSION: String = HealthPermission.getWritePermission(ExerciseSessionRecord::class)
        val WRITE_WEIGHT_PERMISSION: String = HealthPermission.getWritePermission(WeightRecord::class)

        /** Core step-sync permissions requested when enabling Health Connect Steps. */
        val STEP_READ_PERMISSIONS: Set<String> = setOf(
            READ_STEPS_PERMISSION,
            READ_BACKGROUND_PERMISSION,
        )

        /** Return write-back permissions required for the active write toggles. */
        fun writePermissionsFor(writeExercise: Boolean, writeWeight: Boolean): Set<String> = buildSet {
            if (writeExercise) add(WRITE_EXERCISE_PERMISSION)
            if (writeWeight) add(WRITE_WEIGHT_PERMISSION)
        }
    }
}
