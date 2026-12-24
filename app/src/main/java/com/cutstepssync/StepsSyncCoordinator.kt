package com.cutstepssync

import android.content.Context
import kotlinx.coroutines.CancellationException
import java.io.IOException
import java.text.NumberFormat
import java.util.Locale

data class SyncOutcome(
    val succeeded: Boolean,
    val retryable: Boolean,
    val snapshot: DailyStepsSnapshot?,
    val responseSummary: String,
    val timestampMs: Long,
)

class StepsSyncCoordinator(
    private val healthConnectReader: HealthConnectReader,
    private val webhookClient: WebhookClient,
    private val syncPreferences: SyncPreferences,
    private val nowMillis: () -> Long = { System.currentTimeMillis() },
) {
    /** Read yesterday and today's steps from Health Connect, POST both days, and persist the result. */
    suspend fun sync(isBackground: Boolean): SyncOutcome {
        val timestampMs = nowMillis()
        val status = healthConnectReader.getStatus()
        if (status.availability != SdkAvailability.AVAILABLE) {
            return recordFailure(
                timestampMs = timestampMs,
                message = "Health Connect unavailable (${status.availability}).",
                retryable = false,
            )
        }
        if (!status.hasReadSteps) {
            return recordFailure(
                timestampMs = timestampMs,
                message = "Missing Health Connect READ_STEPS permission.",
                retryable = false,
            )
        }
        if (isBackground && status.backgroundReadSupported && !status.hasBackgroundRead) {
            return recordFailure(
                timestampMs = timestampMs,
                message = "Missing Health Connect READ_HEALTH_DATA_IN_BACKGROUND permission.",
                retryable = false,
            )
        }

        val snapshot = try {
            healthConnectReader.readYesterdayAndTodaySteps()
        } catch (e: CancellationException) {
            throw e
        } catch (e: SecurityException) {
            return recordFailure(
                timestampMs = timestampMs,
                message = "Health Connect permission denied: ${e.message ?: e.javaClass.simpleName}",
                retryable = false,
            )
        } catch (e: Exception) {
            return recordFailure(
                timestampMs = timestampMs,
                message = "Failed reading steps: ${e.message ?: e.javaClass.simpleName}",
                retryable = true,
            )
        }

        if (syncPreferences.load().webhookUrl.isBlank()) {
            syncPreferences.saveStepCounts(snapshot)
            return SyncOutcome(
                succeeded = true,
                retryable = false,
                snapshot = snapshot,
                responseSummary = "Steps read from Health Connect (no webhook configured).",
                timestampMs = nowMillis(),
            )
        }

        return try {
            val yesterdayResult = webhookClient.postDailySteps(
                date = snapshot.yesterdayDate,
                steps = snapshot.yesterdaySteps,
            )
            val todayResult = webhookClient.postDailySteps(
                date = snapshot.todayDate,
                steps = snapshot.todaySteps,
            )

            val succeeded = yesterdayResult.isSuccessful && todayResult.isSuccessful
            val summary = listOf(yesterdayResult, todayResult).joinToString("\n") { result ->
                val formattedSteps = NumberFormat.getIntegerInstance(Locale.US).format(result.steps)
                "${result.date} ($formattedSteps steps): HTTP ${result.httpCode} — ${result.responseBody}"
            }
            val finishedMs = nowMillis()
            syncPreferences.saveSyncResult(
                timestampMs = finishedMs,
                responseText = summary,
                succeeded = succeeded,
                snapshot = snapshot,
            )
            SyncOutcome(
                succeeded = succeeded,
                retryable = !succeeded && (yesterdayResult.httpCode >= 500 || todayResult.httpCode >= 500),
                snapshot = snapshot,
                responseSummary = summary,
                timestampMs = finishedMs,
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: IOException) {
            recordFailure(
                timestampMs = nowMillis(),
                message = "Network error: ${e.message ?: e.javaClass.simpleName}",
                retryable = true,
                snapshot = snapshot,
            )
        } catch (e: Exception) {
            recordFailure(
                timestampMs = nowMillis(),
                message = "Sync error: ${e.message ?: e.javaClass.simpleName}",
                retryable = false,
                snapshot = snapshot,
            )
        }
    }

    private fun recordFailure(
        timestampMs: Long,
        message: String,
        retryable: Boolean,
        snapshot: DailyStepsSnapshot? = null,
    ): SyncOutcome {
        syncPreferences.saveSyncResult(
            timestampMs = timestampMs,
            responseText = message,
            succeeded = false,
            snapshot = snapshot,
        )
        return SyncOutcome(
            succeeded = false,
            retryable = retryable,
            snapshot = snapshot,
            responseSummary = message,
            timestampMs = timestampMs,
        )
    }

    companion object {
        fun create(context: Context): StepsSyncCoordinator {
            val prefs = SyncPreferences(context)
            return StepsSyncCoordinator(
                healthConnectReader = HealthConnectReader(context),
                webhookClient = WebhookClient(
                    endpointUrlProvider = { prefs.load().webhookUrl },
                    tokenProvider = { prefs.load().webhookToken },
                ),
                syncPreferences = prefs,
            )
        }
    }
}
