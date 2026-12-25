package app.reps.data.sync

import androidx.compose.runtime.Immutable
import app.reps.domain.model.NumberFormatters
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.time.LocalDate
import java.util.concurrent.TimeUnit

/** Hold the HTTP and Apps Script validation outcome of a webhook request. */
@Immutable
data class WebhookCallResult(
    val httpCode: Int,
    val isSuccessful: Boolean,
    val responseBody: String,
    val errorSummary: String,
)

/** Hold a daily weight row pulled from the user's common Google Sheet. */
@Immutable
data class SheetWeightEntry(
    val date: LocalDate,
    val weightKg: Double,
    val weightTimeHm: String? = null,
    val waistCm: Double? = null,
    val notes: String? = null,
)

/** Hold the outcome and parsed rows of a sheet weights pull request. */
@Immutable
data class SheetWeightsPullResult(
    val callResult: WebhookCallResult,
    val entries: List<SheetWeightEntry>,
    val remoteWorkoutsRowCount: Int? = null,
)

/**
 * Execute directional Google Apps Script webhook calls over OkHttp.
 *
 * Follows Apps Script `POST -> 302 Found -> GET` redirects explicitly, encodes
 * `JSONObject.NULL` for omitted fields, and treats HTTP-200 HTML walls, empty
 * bodies, plaintext script exceptions, and `{"ok":false}` JSON as failures.
 */
class WebhookClient(
    private val httpClient: OkHttpClient = buildHttpClient(),
) {

    /**
     * Pull LLM-logged daily weights from the common Google Sheet (`Sheet -> App`).
     *
     * Tries `POST {"type":"pull_weights"}` first and falls back to `GET` query
     * parameters when `doGet(e)` serves `pull_weights`.
     */
    fun pullSheetWeights(endpointUrl: String, token: String): SheetWeightsPullResult {
        val postPayload = JSONObject()
            .put("token", token)
            .put("type", "pull_weights")
            .toString()

        val postAttempt = executeWithRedirects(
            initialRequest = buildJsonPostRequest(endpointUrl, postPayload)
                ?: return SheetWeightsPullResult(unconfiguredResult(), emptyList()),
            expectJsonObject = true,
        )

        if (postAttempt.isSuccessful) {
            val parsed = parsePulledWeightsPayload(postAttempt.responseBody)
            if (parsed != null) {
                return SheetWeightsPullResult(postAttempt, parsed.first, parsed.second)
            }
        }

        val getUrl = endpointUrl.trim().toHttpUrlOrNull()?.newBuilder()
            ?.addQueryParameter("token", token)
            ?.addQueryParameter("type", "pull_weights")
            ?.build()

        if (getUrl != null && postAttempt.errorSummary.contains("unknown payload", ignoreCase = true)) {
            val getAttempt = executeWithRedirects(
                initialRequest = Request.Builder().url(getUrl).get().build(),
                expectJsonObject = true,
            )
            if (getAttempt.isSuccessful) {
                val parsed = parsePulledWeightsPayload(getAttempt.responseBody)
                if (parsed != null) {
                    return SheetWeightsPullResult(getAttempt, parsed.first, parsed.second)
                }
            }
        }

        val hintError = if (postAttempt.errorSummary.contains("unknown payload", ignoreCase = true)) {
            "Apps Script missing 'pull_weights' route — tap 'Copy Code.gs' in Sync & Backup to update your sheet script."
        } else {
            postAttempt.errorSummary.ifBlank { "Could not parse weights JSON from webhook response." }
        }

        return SheetWeightsPullResult(
            callResult = postAttempt.copy(isSuccessful = false, errorSummary = hintError),
            entries = emptyList(),
        )
    }

    /** Push one day's Health Connect step total to the Apps Script webhook. */
    fun postSteps(endpointUrl: String, token: String, date: LocalDate, steps: Long): WebhookCallResult {
        val payload = JSONObject()
            .put("token", token)
            .put("date", date.toString())
            .put("steps", steps)
            .toString()
        val req = buildJsonPostRequest(endpointUrl, payload) ?: return unconfiguredResult()
        return executeWithRedirects(req)
    }

    /** Push the 10-column FitNotes Workouts CSV to the Apps Script webhook. */
    fun postWorkoutsCsv(endpointUrl: String, token: String, fitNotesCsv: String): WebhookCallResult {
        val payload = JSONObject()
            .put("token", token)
            .put("type", "workouts")
            .put("csv", fitNotesCsv)
            .toString()
        val req = buildJsonPostRequest(endpointUrl, payload) ?: return unconfiguredResult()
        return executeWithRedirects(req)
    }

    /**
     * Push app-owned Sleep and optional Waist for [date] to the webhook.
     *
     * Sends `"weight": null` by default so LLM-logged weights on the common
     * Google Sheet remain untouched.
     */
    fun postBodyAndSleep(
        endpointUrl: String,
        token: String,
        date: LocalDate,
        weightKg: Double? = null,
        waistCm: Double? = null,
        sleepHours: Double? = null,
        weightTimeHm: String? = null,
        sleepStartHm: String? = null,
        sleepEndHm: String? = null,
        sleepSource: String? = null,
        clearWaist: Boolean = false,
    ): WebhookCallResult {
        val payloadObj = JSONObject()
            .put("token", token)
            .put("type", "body")
            .put("date", date.toString())
            .put("weight", weightKg ?: JSONObject.NULL)
            .put("waist", waistCm ?: JSONObject.NULL)
            .put("sleep", sleepHours ?: JSONObject.NULL)
            .put("weightTime", weightTimeHm ?: JSONObject.NULL)
            .put("sleepStart", sleepStartHm ?: JSONObject.NULL)
            .put("sleepEnd", sleepEndHm ?: JSONObject.NULL)
            .put("sleepSource", sleepSource ?: JSONObject.NULL)
        if (clearWaist) {
            payloadObj.put("clearWaist", true)
        }
        val payload = payloadObj.toString()
        val req = buildJsonPostRequest(endpointUrl, payload) ?: return unconfiguredResult()
        return executeWithRedirects(req)
    }

    private fun buildJsonPostRequest(endpointUrl: String, jsonPayload: String): Request? {
        val cleaned = endpointUrl.trim()
        if (cleaned.isEmpty()) return null
        val parsedUrl = cleaned.toHttpUrlOrNull() ?: return null
        return Request.Builder()
            .url(parsedUrl)
            .post(jsonPayload.toRequestBody(JSON_MEDIA_TYPE))
            .header("Accept", "application/json")
            .build()
    }

    private fun executeWithRedirects(
        initialRequest: Request,
        expectJsonObject: Boolean = false,
    ): WebhookCallResult {
        var currentRequest = initialRequest
        return try {
            var hops = 0
            while (true) {
                httpClient.newCall(currentRequest).execute().use { response ->
                    val code = response.code
                    if (code in REDIRECT_CODES && hops < MAX_REDIRECT_HOPS) {
                        val location = response.header("Location")?.trim()
                        val resolvedUrl = location?.let { currentRequest.url.resolve(it) }
                        if (resolvedUrl != null) {
                            currentRequest = if (code == 307 || code == 308) {
                                currentRequest.newBuilder().url(resolvedUrl).build()
                            } else {
                                Request.Builder()
                                    .url(resolvedUrl)
                                    .get()
                                    .header("Accept", "application/json")
                                    .build()
                            }
                            hops++
                            return@use Unit
                        }
                    }

                    val rawBody = response.body?.string().orEmpty().trim()
                    val contentType = response.header("Content-Type").orEmpty()
                    val bodyError = inspectAppsScriptResponseError(
                        httpCode = code,
                        contentType = contentType,
                        rawBody = rawBody,
                        requireJsonObject = expectJsonObject,
                    )
                    val ok = response.isSuccessful && bodyError == null
                    return WebhookCallResult(
                        httpCode = code,
                        isSuccessful = ok,
                        responseBody = rawBody.take(MAX_STORED_RESPONSE_CHARS).ifEmpty { "(empty body)" },
                        errorSummary = bodyError.orEmpty(),
                    )
                }
            }
            @Suppress("UNREACHABLE_CODE")
            unconfiguredResult()
        } catch (ioe: IOException) {
            val friendly = when (ioe) {
                is java.net.UnknownHostException, is java.net.ConnectException ->
                    "Offline — could not reach Google Apps Script"
                is java.net.SocketTimeoutException ->
                    "Connection timed out waiting for Google Apps Script"
                else -> "Network error: ${ioe.message ?: "connection failed"}"
            }
            WebhookCallResult(
                httpCode = 0,
                isSuccessful = false,
                responseBody = "${ioe.javaClass.simpleName}: ${ioe.message.orEmpty()}",
                errorSummary = friendly,
            )
        }
    }

    private fun unconfiguredResult(): WebhookCallResult = WebhookCallResult(
        httpCode = 0,
        isSuccessful = false,
        responseBody = "Webhook URL is empty or invalid.",
        errorSummary = "Configure a valid HTTPS/HTTP webhook URL in Sync & Backup.",
    )

    companion object {
        private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()
        private val REDIRECT_CODES = setOf(301, 302, 303, 307, 308)
        private const val MAX_REDIRECT_HOPS = 5
        private const val MAX_STORED_RESPONSE_CHARS = 2500

        /**
         * Build an [OkHttpClient] with automatic redirects disabled.
         *
         * Disabling automatic redirects lets [WebhookClient] convert Apps Script
         * `302 Found` responses from `POST` to `GET` across domains and protocols.
         */
        fun buildHttpClient(): OkHttpClient = OkHttpClient.Builder()
            .followRedirects(false)
            .followSslRedirects(false)
            .connectTimeout(25, TimeUnit.SECONDS)
            .readTimeout(25, TimeUnit.SECONDS)
            .writeTimeout(25, TimeUnit.SECONDS)
            .build()

        internal fun inspectAppsScriptResponseError(
            httpCode: Int,
            contentType: String,
            rawBody: String,
            requireJsonObject: Boolean = false,
        ): String? {
            if (httpCode !in 200..299) {
                return "HTTP $httpCode failure"
            }
            val trimmed = rawBody.trim()
            if (trimmed.isEmpty()) {
                return "Apps Script returned empty response"
            }
            val lower = trimmed.lowercase()

            if (lower.startsWith("<!doctype html") ||
                lower.startsWith("<html") ||
                lower.startsWith("<?xml") ||
                (contentType.contains("text/html", ignoreCase = true) && !trimmed.startsWith("{"))
            ) {
                val titleSnippet = Regex("<title>(.*?)</title>", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
                    .find(trimmed)
                    ?.groupValues
                    ?.getOrNull(1)
                    ?.replace(Regex("\\s+"), " ")
                    ?.trim()
                    ?.takeIf { it.isNotEmpty() }
                return if (titleSnippet != null) {
                    "Apps Script returned HTML error page ($titleSnippet)"
                } else {
                    "Apps Script returned HTML error page instead of JSON"
                }
            }

            if (trimmed.startsWith("{")) {
                val json = runCatching { JSONObject(trimmed) }.getOrElse {
                    return "Malformed JSON response from webhook"
                }
                if (json.has("ok") && !json.optBoolean("ok", true)) {
                    val reason = json.optString("error", "").ifBlank {
                        json.optString("message", "ok=false")
                    }
                    return "Webhook error: $reason"
                }
                if (json.optString("status", "").equals("error", ignoreCase = true)) {
                    val reason = json.optString("error", "").ifBlank {
                        json.optString("message", "status=error")
                    }
                    return "Webhook error: $reason"
                }
                val errObj = json.opt("error")
                if (errObj != null && errObj != JSONObject.NULL) {
                    val errText = errObj.toString().trim()
                    if (errText.isNotEmpty() && errText != "false" && errText != "null") {
                        return "Webhook error: $errText"
                    }
                }
                return null
            }

            if (requireJsonObject) {
                return "Expected JSON object from webhook, got: ${trimmed.take(80)}"
            }

            if (lower.startsWith("error:") ||
                lower.startsWith("typeerror:") ||
                lower.startsWith("referenceerror:") ||
                lower.startsWith("syntaxerror:") ||
                lower.startsWith("exception:") ||
                lower.contains("script function not found") ||
                lower.startsWith("unauthorized")
            ) {
                return "Apps Script runtime error: ${trimmed.take(100)}"
            }
            return null
        }

        internal fun parsePulledWeightsPayload(rawBody: String): Pair<List<SheetWeightEntry>, Int?>? {
            val trimmed = rawBody.trim()
            if (!trimmed.startsWith("{") && !trimmed.startsWith("[")) return null
            var remoteWorkoutsRows: Int? = null
            val array: JSONArray = if (trimmed.startsWith("[")) {
                runCatching { JSONArray(trimmed) }.getOrNull() ?: return null
            } else {
                val root = runCatching { JSONObject(trimmed) }.getOrNull() ?: return null
                if (root.has("workoutsRowCount") && !root.isNull("workoutsRowCount")) {
                    remoteWorkoutsRows = root.optInt("workoutsRowCount", -1).takeIf { it >= 0 }
                }
                root.optJSONArray("entries")
                    ?: root.optJSONArray("weights")
                    ?: root.optJSONArray("rows")
                    ?: root.optJSONArray("data")
                    ?: return null
            }

            val parsed = mutableListOf<SheetWeightEntry>()
            for (i in 0 until array.length()) {
                val item = array.optJSONObject(i) ?: continue
                val dateStr = item.optString("date", item.optString("Date", "")).trim().take(10)
                val date = runCatching { LocalDate.parse(dateStr) }.getOrNull() ?: continue

                val weightVal = item.optNullableDouble("weight")
                    ?: item.optNullableDouble("weightKg")
                    ?: item.optNullableDouble("weight_kg")
                    ?: item.optNullableDouble("Weight (kg)")
                    ?: continue
                if (weightVal <= 0.0) continue

                val waistVal = item.optNullableDouble("waist")
                    ?: item.optNullableDouble("waistCm")
                    ?: item.optNullableDouble("waist_cm")
                    ?: item.optNullableDouble("Waist (cm)")

                val rawTime = item.optNullableString("weightTime")
                    ?: item.optNullableString("time")
                    ?: item.optNullableString("weight_time")

                val notes = item.optNullableString("notes")
                    ?: item.optNullableString("comment")
                    ?: item.optNullableString("Notes")

                parsed += SheetWeightEntry(
                    date = date,
                    weightKg = weightVal,
                    weightTimeHm = NumberFormatters.normalizeHm(rawTime),
                    waistCm = waistVal?.takeIf { it > 0.0 },
                    notes = notes,
                )
            }
            return parsed.sortedBy { it.date } to remoteWorkoutsRows
        }

        private fun JSONObject.optNullableDouble(key: String): Double? {
            if (!has(key) || isNull(key)) return null
            val raw = opt(key) ?: return null
            return when (raw) {
                is Number -> raw.toDouble().takeIf { it.isFinite() }
                is String -> raw.trim().replace(",", "").toDoubleOrNull()
                else -> null
            }
        }

        private fun JSONObject.optNullableString(key: String): String? {
            if (!has(key) || isNull(key)) return null
            return optString(key, "").trim().takeIf { it.isNotEmpty() && it != "null" }
        }
    }
}
