package com.cutstepssync.data.sync

import android.content.Context
import androidx.health.connect.client.HealthConnectClient
import androidx.health.connect.client.permission.HealthPermission
import androidx.health.connect.client.records.ExerciseSessionRecord
import androidx.health.connect.client.records.WeightRecord
import androidx.health.connect.client.records.metadata.Metadata
import androidx.health.connect.client.units.Mass
import com.cutstepssync.HealthConnectReader
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime

data class WriteBackPermissionStatus(
    val hasWriteExercise: Boolean,
    val hasWriteWeight: Boolean,
) {
    val allGranted: Boolean get() = hasWriteExercise && hasWriteWeight
}

class HealthConnectWriter(private val context: Context) {

    /** Check whether optional Health Connect write permissions are granted. */
    suspend fun getWritePermissionStatus(): WriteBackPermissionStatus {
        val sdkStatus = HealthConnectClient.getSdkStatus(context, HealthConnectReader.HEALTH_CONNECT_PACKAGE)
        if (sdkStatus != HealthConnectClient.SDK_AVAILABLE) {
            return WriteBackPermissionStatus(false, false)
        }
        val granted = HealthConnectClient.getOrCreate(context)
            .permissionController
            .getGrantedPermissions()
        return WriteBackPermissionStatus(
            hasWriteExercise = WRITE_EXERCISE_PERMISSION in granted,
            hasWriteWeight = WRITE_WEIGHT_PERMISSION in granted,
        )
    }

    /** Insert or update a manual strength training ExerciseSessionRecord for [date]. */
    suspend fun writeWorkoutSession(
        date: String,
        title: String,
        notes: String?,
        startEpochMs: Long,
        endEpochMs: Long,
    ): Result<Unit> = runCatching {
        val status = getWritePermissionStatus()
        check(status.hasWriteExercise) { "WRITE_EXERCISE permission not granted." }

        val zone = ZoneId.systemDefault()
        val safeStart = Instant.ofEpochMilli(startEpochMs)
        val safeEnd = Instant.ofEpochMilli(maxOf(endEpochMs, startEpochMs + 60_000L))
        val record = ExerciseSessionRecord(
            startTime = safeStart,
            startZoneOffset = zone.rules.getOffset(safeStart),
            endTime = safeEnd,
            endZoneOffset = zone.rules.getOffset(safeEnd),
            exerciseType = ExerciseSessionRecord.EXERCISE_TYPE_STRENGTH_TRAINING,
            title = title,
            notes = notes,
            metadata = Metadata.manualEntry(
                clientRecordId = "cutstepssync-workout-$date",
                clientRecordVersion = System.currentTimeMillis(),
            ),
        )
        HealthConnectClient.getOrCreate(context).insertRecords(listOf(record))
    }

    /** Insert or update a manual WeightRecord in kilograms for [date]. */
    suspend fun writeBodyWeight(date: String, weightKg: Double): Result<Unit> = runCatching {
        val status = getWritePermissionStatus()
        check(status.hasWriteWeight) { "WRITE_WEIGHT permission not granted." }

        val zone = ZoneId.systemDefault()
        val localDate = LocalDate.parse(date)
        val recordTime = if (localDate == LocalDate.now(zone)) {
            ZonedDateTime.now(zone).withNano(0)
        } else {
            localDate.atTime(8, 0).atZone(zone)
        }

        val record = WeightRecord(
            time = recordTime.toInstant(),
            zoneOffset = recordTime.offset,
            weight = Mass.kilograms(weightKg),
            metadata = Metadata.manualEntry(
                clientRecordId = "cutstepssync-weight-$date",
                clientRecordVersion = System.currentTimeMillis(),
            ),
        )
        HealthConnectClient.getOrCreate(context).insertRecords(listOf(record))
    }

    companion object {
        val WRITE_EXERCISE_PERMISSION: String =
            HealthPermission.getWritePermission(ExerciseSessionRecord::class)
        val WRITE_WEIGHT_PERMISSION: String =
            HealthPermission.getWritePermission(WeightRecord::class)
        val WRITE_PERMISSIONS: Set<String> = setOf(
            WRITE_EXERCISE_PERMISSION,
            WRITE_WEIGHT_PERMISSION,
        )
    }
}
