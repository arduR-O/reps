package com.cutstepssync

import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.io.IOException
import java.time.LocalDate
import java.util.concurrent.TimeUnit

data class WebhookPostResult(
    val date: LocalDate,
    val steps: Long,
    val httpCode: Int,
    val isSuccessful: Boolean,
    val responseBody: String,
    val isRetryable: Boolean = !isSuccessful && (httpCode == 0 || httpCode == 429 || httpCode >= 500),
)

data class WebhookGenericResult(
    val httpCode: Int,
    val isSuccessful: Boolean,
    val responseBody: String,
    val isRetryable: Boolean = !isSuccessful && (httpCode == 0 || httpCode == 429 || httpCode >= 500),
)

data class PulledSheetBodyRow(
    val date: String,
    val weightKg: Double?,
    val waistCm: Double?,
    val caloriesKcal: Int?,
    val proteinGrams: Double?,
)

data class WebhookBodyPullResult(
    val httpCode: Int,
    val isSuccessful: Boolean,
    val rows: List<PulledSheetBodyRow>,
    val responseSummary: String,
    val isRetryable: Boolean = !isSuccessful && (httpCode == 0 || httpCode == 429 || httpCode >= 500),
)

private data class RawWebhookResponse(
    val httpCode: Int,
    val isSuccessful: Boolean,
    val rawBody: String,
    val summary: String,
    val isRetryable: Boolean,
)

class WebhookClient(
    private val endpointUrlProvider: () -> String = { DEFAULT_ENDPOINT_URL },
    private val tokenProvider: () -> String = { DEFAULT_TOKEN },
    private val httpClient: OkHttpClient = defaultHttpClient(),
    private val retryDelaysMs: List<Long> = DEFAULT_RETRY_DELAYS_MS,
    private val sleepFn: (Long) -> Unit = { Thread.sleep(it) },
) {
    constructor(
        endpointUrl: String,
        token: String = DEFAULT_TOKEN,
        httpClient: OkHttpClient = defaultHttpClient(),
        retryDelaysMs: List<Long> = DEFAULT_RETRY_DELAYS_MS,
        sleepFn: (Long) -> Unit = { Thread.sleep(it) },
    ) : this(
        endpointUrlProvider = { endpointUrl },
        tokenProvider = { token },
        httpClient = httpClient,
        retryDelaysMs = retryDelaysMs,
        sleepFn = sleepFn,
    )

    /** POST one day's step total to the Apps Script webhook and return the final HTTP response. */
    fun postDailySteps(date: LocalDate, steps: Long): WebhookPostResult {
        val payload = StepRanges.buildWebhookPayloadJson(tokenProvider(), date, steps)
        val result = postJson(payload)
        return WebhookPostResult(
            date = date,
            steps = steps,
            httpCode = result.httpCode,
            isSuccessful = result.isSuccessful,
            responseBody = result.responseBody,
            isRetryable = result.isRetryable,
        )
    }

    /** POST the FitNotes-format workouts CSV payload to the Apps Script webhook. */
    fun postWorkoutsCsv(csvContent: String): WebhookGenericResult {
        val json = JSONObject()
            .put("token", tokenProvider())
            .put("type", "workouts")
            .put("csv", csvContent)
            .toString()
        return postJson(json)
    }

    /** POST a daily body metric entry (weight, waist, sleep, and optional timestamps) to the Apps Script webhook. */
    fun postBodyMetric(
        date: String,
        weightKg: Double?,
        waistCm: Double?,
        sleepHours: Double?,
        weightTime: String? = null,
        sleepStart: String? = null,
        sleepEnd: String? = null,
        sleepSource: String? = null,
        includeWeight: Boolean = true,
    ): WebhookGenericResult {
        val json = JSONObject()
            .put("token", tokenProvider())
            .put("type", "body")
            .put("date", date)
            .put("waist", waistCm ?: JSONObject.NULL)
            .put("sleep", sleepHours ?: JSONObject.NULL)
        if (includeWeight) {
            json.put("weight", weightKg ?: JSONObject.NULL)
            if (!weightTime.isNullOrBlank()) json.put("weightTime", weightTime)
        }
        if (!sleepStart.isNullOrBlank()) json.put("sleepStart", sleepStart)
        if (!sleepEnd.isNullOrBlank()) json.put("sleepEnd", sleepEnd)
        if (!sleepSource.isNullOrBlank()) json.put("sleepSource", sleepSource)
        return postJson(json.toString())
    }

    /**
     * Pull recent daily weight, waist, and optional kcal/protein rows from the configured Sheet
     * webhook (`type = "pull_body"`). Preserves full JSON body before summarizing for UI display.
     */
    fun pullBodyMetrics(daysBack: Int = 60): WebhookBodyPullResult {
        val json = JSONObject()
            .put("token", tokenProvider())
            .put("type", "pull_body")
            .put("days", daysBack.coerceIn(7, 365))
            .toString()
        val raw = postJsonRaw(json)
        if (!raw.isSuccessful) {
            return WebhookBodyPullResult(
                httpCode = raw.httpCode,
                isSuccessful = false,
                rows = emptyList(),
                responseSummary = raw.summary,
                isRetryable = raw.isRetryable,
            )
        }
        val parsed = parsePulledBodyRows(raw.rawBody)
        if (parsed == null) {
            return WebhookBodyPullResult(
                httpCode = raw.httpCode,
                isSuccessful = false,
                rows = emptyList(),
                responseSummary = "Webhook did not return rows (update Apps Script with pull_body handler).",
                isRetryable = false,
            )
        }
        return WebhookBodyPullResult(
            httpCode = raw.httpCode,
            isSuccessful = true,
            rows = parsed,
            responseSummary = "Pulled ${parsed.size} day(s) from Sheet",
            isRetryable = false,
        )
    }

    private fun postJson(payload: String): WebhookGenericResult {
        val raw = postJsonRaw(payload)
        return WebhookGenericResult(
            httpCode = raw.httpCode,
            isSuccessful = raw.isSuccessful,
            responseBody = raw.summary,
            isRetryable = raw.isRetryable,
        )
    }

    private fun postJsonRaw(payload: String): RawWebhookResponse {
        val url = endpointUrlProvider().trim()
        if (url.isEmpty()) {
            val msg = "Webhook not configured. Set URL and token in Settings -> Sync Webhook."
            return RawWebhookResponse(0, false, "", msg, false)
        }
        val parsedUrl = url.toHttpUrlOrNull() ?: return RawWebhookResponse(
            httpCode = 0,
            isSuccessful = false,
            rawBody = "",
            summary = "Invalid webhook URL.",
            isRetryable = false,
        )

        val maxAttempts = retryDelaysMs.size + 1
        var lastResult: RawWebhookResponse? = null
        var lastIoException: IOException? = null

        for (attempt in 0 until maxAttempts) {
            try {
                val result = executeWithAppsScriptRedirects(parsedUrl, payload)
                if (result.isSuccessful || !result.isRetryable || attempt == maxAttempts - 1) {
                    return result
                }
                lastResult = result
            } catch (e: IOException) {
                lastIoException = e
                if (attempt == maxAttempts - 1) {
                    throw e
                }
            }
            val delayMs = retryDelaysMs[attempt]
            if (delayMs > 0L) {
                sleepFn(delayMs)
            }
        }

        if (lastResult != null) return lastResult
        throw lastIoException ?: IOException("Webhook request failed")
    }

    /**
     * Follow Apps Script redirects explicitly so frontend router bounces back to `script.google.com/.../exec`
     * preserve POST (preventing `Script function not found: doGet`), while `/macros/echo` responses follow GET.
     */
    private fun executeWithAppsScriptRedirects(initialUrl: HttpUrl, payload: String): RawWebhookResponse {
        var currentUrl = initialUrl
        var sendAsPost = true

        for (hop in 0..MAX_REDIRECT_HOPS) {
            val builder = Request.Builder().url(currentUrl)
            if (sendAsPost) {
                builder.post(payload.toRequestBody(JSON_MEDIA_TYPE))
            } else {
                builder.get()
            }

            httpClient.newCall(builder.build()).execute().use { response ->
                val code = response.code
                val location = response.header("Location")?.trim()
                if (code in REDIRECT_CODES && !location.isNullOrEmpty() && hop < MAX_REDIRECT_HOPS) {
                    val nextUrl = currentUrl.resolve(location)
                    if (nextUrl != null && !(currentUrl.isHttps && !nextUrl.isHttps)) {
                        sendAsPost = shouldPreservePostOnRedirect(code, nextUrl, sourceUrl = currentUrl)
                        currentUrl = nextUrl
                        return@use
                    }
                }

                val rawBody = readBoundedBody(response.body, MAX_RESPONSE_BYTES).trim()
                val accepted = response.isSuccessful && isResponseBodyAccepted(rawBody)
                val summary = summarizeResponseBody(rawBody)
                val retryable = !accepted && isRetryableFailure(code, rawBody)
                return RawWebhookResponse(
                    httpCode = code,
                    isSuccessful = accepted,
                    rawBody = rawBody,
                    summary = summary,
                    isRetryable = retryable,
                )
            }
        }

        return RawWebhookResponse(
            httpCode = 0,
            isSuccessful = false,
            rawBody = "",
            summary = "Too many redirects from webhook endpoint.",
            isRetryable = true,
        )
    }

    companion object {
        val DEFAULT_ENDPOINT_URL: String = BuildConfig.DEFAULT_WEBHOOK_URL
        val DEFAULT_TOKEN: String = BuildConfig.DEFAULT_WEBHOOK_TOKEN
        private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()
        private val REDIRECT_CODES = setOf(301, 302, 303, 307, 308)
        private const val MAX_REDIRECT_HOPS = 5
        private const val MAX_DISPLAY_BODY_CHARS = 240
        private const val MAX_RESPONSE_BYTES = 2L * 1024L * 1024L
        val DEFAULT_RETRY_DELAYS_MS: List<Long> = listOf(1200L, 2800L)

        internal fun readBoundedBody(body: okhttp3.ResponseBody?, maxBytes: Long): String {
            if (body == null) return ""
            val source = body.source()
            val out = okio.Buffer()
            var remaining = maxBytes
            while (remaining > 0L) {
                val read = source.read(out, minOf(8192L, remaining))
                if (read == -1L) break
                remaining -= read
            }
            return out.readUtf8()
        }

        internal fun shouldPreservePostOnRedirect(
            statusCode: Int,
            targetUrl: HttpUrl,
            sourceUrl: HttpUrl? = null,
        ): Boolean {
            if (statusCode == 307 || statusCode == 308) {
                return sourceUrl == null || targetUrl.host.equals(sourceUrl.host, ignoreCase = true)
            }
            val host = targetUrl.host.lowercase()
            val path = targetUrl.encodedPath.lowercase()
            if (host == "script.googleusercontent.com" || path.contains("/macros/echo")) {
                return false
            }
            if (host == "script.google.com" && path.endsWith("/exec")) {
                return true
            }
            return false
        }

        /**
         * Apps Script web apps return HTTP 200 even on auth failures, runtime exceptions, or HTML error pages.
         * Reject HTML error pages, truncated/malformed JSON, or JSON bodies with `ok == false`,
         * `status == "error"`, or a non-empty `error`.
         */
        internal fun isResponseBodyAccepted(rawBody: String): Boolean {
            val trimmed = rawBody.trim()
            if (trimmed.isEmpty()) return true
            if (looksLikeHtml(trimmed)) return false
            if (trimmed.startsWith("{")) {
                val obj = runCatching { JSONObject(trimmed) }.getOrNull() ?: return false
                if (obj.has("ok") && !obj.optBoolean("ok", true)) return false
                if (obj.optString("status", "").equals("error", ignoreCase = true)) return false
                val err = obj.opt("error")
                if (err != null && err != JSONObject.NULL && err.toString().isNotBlank() && err.toString() != "false") {
                    return false
                }
            }
            return true
        }

        internal fun isRetryableFailure(httpCode: Int, rawBody: String): Boolean {
            if (httpCode == 0 || httpCode == 408 || httpCode == 429 || httpCode >= 500) return true
            val trimmed = rawBody.trim()
            val lower = trimmed.lowercase()
            if (lower.contains("unauthorized") || lower.contains("invalid token")) return false
            if (looksLikeHtml(trimmed)) return true
            if (trimmed.startsWith("{") && runCatching { JSONObject(trimmed) }.isFailure) return true
            if (lower.contains("lock") && lower.contains("timeout")) return true
            if (lower.contains("service invoked too many times") || lower.contains("temporarily unavailable")) return true
            return false
        }

        /**
         * Sanitize either a raw response body or a persisted `"HTTP 200 — <!DOCTYPE html>..."` status line
         * so even pre-upgrade persisted HTML errors never flood the Steps & Sync UI.
         */
        fun summarizeDisplayMessage(rawMessage: String): String {
            val trimmed = rawMessage.trim()
            if (trimmed.isEmpty()) return ""
            val htmlIdx = Regex("(?i)<!doctype\\s+html|<html\\b").find(trimmed)?.range?.first
            if (htmlIdx != null) {
                val prefix = trimmed.substring(0, htmlIdx).trim()
                val summary = summarizeResponseBody(trimmed.substring(htmlIdx))
                return if (prefix.isNotEmpty()) "$prefix $summary" else summary
            }
            return if (trimmed.length <= MAX_DISPLAY_BODY_CHARS) {
                trimmed
            } else {
                trimmed.take(MAX_DISPLAY_BODY_CHARS - 1) + "…"
            }
        }

        /** Condense verbose Google Apps Script HTML error pages into a single readable line. */
        internal fun summarizeResponseBody(rawBody: String): String {
            val trimmed = rawBody.trim()
            if (trimmed.isEmpty()) return "(empty response)"
            if (!looksLikeHtml(trimmed)) {
                return if (trimmed.length <= MAX_DISPLAY_BODY_CHARS) {
                    trimmed
                } else {
                    trimmed.take(MAX_DISPLAY_BODY_CHARS - 1) + "…"
                }
            }
            val withoutScriptsAndStyles = trimmed
                .replace(Regex("(?is)<script\\b[^>]*>.*?</script>"), " ")
                .replace(Regex("(?is)<style\\b[^>]*>.*?</style>"), " ")
            val errorDiv = Regex("(?is)<div[^>]*class=\"[^\"]*errorMessage[^\"]*\"[^>]*>(.*?)</div>")
                .find(withoutScriptsAndStyles)?.groupValues?.getOrNull(1)
            val monospaceDiv = Regex("(?is)<div[^>]*monospace[^>]*>(.*?)</div>")
                .find(withoutScriptsAndStyles)?.groupValues?.getOrNull(1)
            val titleText = Regex("(?is)<title[^>]*>(.*?)</title>")
                .find(withoutScriptsAndStyles)?.groupValues?.getOrNull(1)
            val bodyFallback = Regex("(?is)<body[^>]*>(.*?)</body>")
                .find(withoutScriptsAndStyles)?.groupValues?.getOrNull(1)
                ?: withoutScriptsAndStyles

            val picked = listOfNotNull(errorDiv, monospaceDiv, bodyFallback, titleText)
                .map { stripHtmlTags(it) }
                .firstOrNull { it.isNotBlank() }
                ?: "Unexpected HTML error response"
            val prefixed = if (picked.startsWith("Apps Script", ignoreCase = true)) picked else "Apps Script error: $picked"
            return if (prefixed.length <= MAX_DISPLAY_BODY_CHARS) {
                prefixed
            } else {
                prefixed.take(MAX_DISPLAY_BODY_CHARS - 1) + "…"
            }
        }

        private fun looksLikeHtml(text: String): Boolean {
            val lower = text.trimStart().lowercase()
            return lower.startsWith("<!doctype html") || lower.startsWith("<html")
        }

        private fun stripHtmlTags(html: String): String = html
            .replace(Regex("(?is)<[^>]+>"), " ")
            .replace("&quot;", "\"")
            .replace("&apos;", "'")
            .replace("&#39;", "'")
            .replace("&amp;", "&")
            .replace("&lt;", "<")
            .replace("&gt;", ">")
            .replace(Regex("\\s+"), " ")
            .trim()

        /** Parse `pull_body` JSON payload `{ ok: true, rows: [...] }` tolerating Sheet header variants. */
        internal fun parsePulledBodyRows(rawBody: String): List<PulledSheetBodyRow>? {
            val trimmed = rawBody.trim()
            if (!trimmed.startsWith("{")) return null
            val obj = runCatching { JSONObject(trimmed) }.getOrNull() ?: return null
            if (!obj.has("rows")) return null
            val arr = obj.optJSONArray("rows") ?: return emptyList()
            val out = ArrayList<PulledSheetBodyRow>(arr.length())
            for (i in 0 until arr.length()) {
                val item = arr.optJSONObject(i) ?: continue
                val dateStr = item.optString("date", "").trim()
                val validDate = runCatching { LocalDate.parse(dateStr).toString() }.getOrNull() ?: continue
                val weight = optPositiveDouble(item, "weight_kg", "weight", "Weight (kg)")
                    ?.takeIf { it in 20.0..350.0 }
                val waist = optPositiveDouble(item, "waist_cm", "waist", "Waist (cm)")
                    ?.takeIf { it in 35.0..250.0 }
                val kcal = optPositiveDouble(item, "calories", "kcal", "calories_kcal")
                    ?.takeIf { it in 300.0..12000.0 }
                    ?.toInt()
                val protein = optPositiveDouble(item, "protein_g", "protein", "Protein")
                    ?.takeIf { it in 5.0..500.0 }
                if (weight != null || waist != null || kcal != null || protein != null) {
                    out.add(PulledSheetBodyRow(validDate, weight, waist, kcal, protein))
                }
            }
            return out
        }

        private fun optPositiveDouble(obj: JSONObject, vararg keys: String): Double? {
            for (k in keys) {
                if (!obj.has(k) || obj.isNull(k)) continue
                val raw = obj.opt(k)
                val parsed = when (raw) {
                    is Number -> raw.toDouble()
                    is String -> raw.trim().replace(",", "").toDoubleOrNull()
                    else -> null
                }
                if (parsed != null && parsed.isFinite() && parsed > 0.0) return parsed
            }
            return null
        }

        /** Build an OkHttpClient with manual Apps Script redirect handling and generous timeouts. */
        fun defaultHttpClient(): OkHttpClient = OkHttpClient.Builder()
            .followRedirects(false)
            .followSslRedirects(false)
            .retryOnConnectionFailure(true)
            .connectTimeout(30, TimeUnit.SECONDS)
            .readTimeout(45, TimeUnit.SECONDS)
            .writeTimeout(45, TimeUnit.SECONDS)
            .build()
    }
}
