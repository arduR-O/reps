package com.cutstepssync

import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.time.LocalDate
import java.util.concurrent.TimeUnit

data class WebhookPostResult(
    val date: LocalDate,
    val steps: Long,
    val httpCode: Int,
    val isSuccessful: Boolean,
    val responseBody: String,
)

data class WebhookGenericResult(
    val httpCode: Int,
    val isSuccessful: Boolean,
    val responseBody: String,
)

class WebhookClient(
    private val endpointUrlProvider: () -> String = { DEFAULT_ENDPOINT_URL },
    private val tokenProvider: () -> String = { DEFAULT_TOKEN },
    private val httpClient: OkHttpClient = defaultHttpClient(),
) {
    constructor(
        endpointUrl: String,
        token: String = DEFAULT_TOKEN,
        httpClient: OkHttpClient = defaultHttpClient(),
    ) : this(
        endpointUrlProvider = { endpointUrl },
        tokenProvider = { token },
        httpClient = httpClient,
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

    /** POST a daily body metric entry (weight, waist, sleep) to the Apps Script webhook. */
    fun postBodyMetric(
        date: String,
        weightKg: Double?,
        waistCm: Double?,
        sleepHours: Double?,
    ): WebhookGenericResult {
        val json = JSONObject()
            .put("token", tokenProvider())
            .put("type", "body")
            .put("date", date)
            .put("weight", weightKg ?: JSONObject.NULL)
            .put("waist", waistCm ?: JSONObject.NULL)
            .put("sleep", sleepHours ?: JSONObject.NULL)
            .toString()
        return postJson(json)
    }

    private fun postJson(payload: String): WebhookGenericResult {
        val url = endpointUrlProvider().trim()
        if (url.isEmpty()) {
            return WebhookGenericResult(
                httpCode = 0,
                isSuccessful = false,
                responseBody = "Webhook not configured. Set URL and token in Settings -> Sync Webhook.",
            )
        }
        val request = Request.Builder()
            .url(url)
            .post(payload.toRequestBody(JSON_MEDIA_TYPE))
            .build()

        httpClient.newCall(request).execute().use { response ->
            val rawBody = response.body?.string().orEmpty().trim()
            return WebhookGenericResult(
                httpCode = response.code,
                isSuccessful = response.isSuccessful,
                responseBody = rawBody.ifEmpty { "(empty response)" },
            )
        }
    }

    companion object {
        val DEFAULT_ENDPOINT_URL: String = BuildConfig.DEFAULT_WEBHOOK_URL
        val DEFAULT_TOKEN: String = BuildConfig.DEFAULT_WEBHOOK_TOKEN
        private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()

        /** Build an OkHttpClient configured to follow Apps Script's 302 -> GET response redirect. */
        fun defaultHttpClient(): OkHttpClient = OkHttpClient.Builder()
            .followRedirects(true)
            .followSslRedirects(false)
            .connectTimeout(30, TimeUnit.SECONDS)
            .readTimeout(30, TimeUnit.SECONDS)
            .writeTimeout(30, TimeUnit.SECONDS)
            .build()
    }
}
