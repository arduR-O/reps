package com.cutstepssync

import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.time.LocalDate

class WebhookClientTest {
    private lateinit var server: MockWebServer

    @Before
    fun setUp() {
        server = MockWebServer()
        server.start()
    }

    @After
    fun tearDown() {
        server.shutdown()
    }

    @Test
    fun `POST steps sends JSON payload and follows 302 redirect to GET response body`() {
        server.enqueue(
            MockResponse()
                .setResponseCode(302)
                .addHeader("Location", server.url("/macros/echo").toString()),
        )
        server.enqueue(
            MockResponse()
                .setResponseCode(200)
                .setBody("""{"status":"ok","updated":"2026-12-23"}"""),
        )

        val client = WebhookClient(
            endpointUrl = server.url("/exec").toString(),
            token = "example-token",
        )
        val result = client.postDailySteps(LocalDate.of(2026, 12, 23), 8750L)

        assertTrue(result.isSuccessful)
        assertEquals(200, result.httpCode)
        assertEquals("""{"status":"ok","updated":"2026-12-23"}""", result.responseBody)

        val firstRequest = server.takeRequest()
        assertEquals("POST", firstRequest.method)
        assertEquals("/exec", firstRequest.path)
        assertTrue(firstRequest.getHeader("Content-Type")!!.startsWith("application/json"))
        assertEquals(
            """{"token":"example-token","date":"2026-12-23","steps":8750}""",
            firstRequest.body.readUtf8(),
        )

        val secondRequest = server.takeRequest()
        assertEquals("GET", secondRequest.method)
        assertEquals("/macros/echo", secondRequest.path)
    }

    @Test
    fun `POST workouts sends escaped CSV payload and follows 302 redirect`() {
        server.enqueue(
            MockResponse()
                .setResponseCode(302)
                .addHeader("Location", server.url("/macros/echo").toString()),
        )
        server.enqueue(MockResponse().setResponseCode(200).setBody("""{"rows":2}"""))

        val csv = "Date,Exercise,Category,Weight,Weight Unit,Reps,Distance,Distance Unit,Time,Comment\n" +
            "2026-12-23,Smith squat,Legs,40.0,kgs,8,,,,\"good depth, felt quads\""
        val client = WebhookClient(endpointUrl = server.url("/exec").toString(), token = "example-token")

        val result = client.postWorkoutsCsv(csv)

        assertTrue(result.isSuccessful)
        assertEquals("""{"rows":2}""", result.responseBody)

        val req = server.takeRequest()
        val parsed = JSONObject(req.body.readUtf8())
        assertEquals("example-token", parsed.getString("token"))
        assertEquals("workouts", parsed.getString("type"))
        assertEquals(csv, parsed.getString("csv"))
    }

    @Test
    fun `POST body sends daily biometrics JSON payload`() {
        server.enqueue(MockResponse().setResponseCode(200).setBody("""{"ok":true}"""))

        val client = WebhookClient(endpointUrl = server.url("/exec").toString(), token = "example-token")
        val result = client.postBodyMetric("2026-12-23", weightKg = 74.2, waistCm = 81.5, sleepHours = null)

        assertTrue(result.isSuccessful)
        val parsed = JSONObject(server.takeRequest().body.readUtf8())
        assertEquals("example-token", parsed.getString("token"))
        assertEquals("body", parsed.getString("type"))
        assertEquals("2026-12-23", parsed.getString("date"))
        assertEquals(74.2, parsed.getDouble("weight"), 0.001)
        assertEquals(81.5, parsed.getDouble("waist"), 0.001)
        assertTrue(parsed.isNull("sleep"))
    }

    @Test
    fun `blank webhook URL returns clean unconfigured error without throwing`() {
        val client = WebhookClient(endpointUrl = "", token = "")
        val result = client.postBodyMetric("2026-12-23", weightKg = 75.0, waistCm = null, sleepHours = null)

        assertFalse(result.isSuccessful)
        assertEquals(0, result.httpCode)
        assertTrue(result.responseBody.contains("Webhook not configured"))
    }

    @Test
    fun `HTTP 200 with Apps Script error JSON or HTML error page is treated as failure`() {
        server.enqueue(
            MockResponse()
                .setResponseCode(200)
                .setBody("""{"ok":false,"error":"ReferenceError: TOKEN is not defined"}"""),
        )
        repeat(3) {
            server.enqueue(
                MockResponse()
                    .setResponseCode(200)
                    .setBody("<!DOCTYPE html><html><body>Script function not found</body></html>"),
            )
        }
        val client = WebhookClient(
            endpointUrlProvider = { server.url("/exec").toString() },
            tokenProvider = { "example-token" },
            retryDelaysMs = listOf(10L, 20L),
            sleepFn = {},
        )

        val jsonErr = client.postWorkoutsCsv("Date,Exercise\n")
        assertFalse(jsonErr.isSuccessful)
        assertEquals(200, jsonErr.httpCode)
        assertTrue(jsonErr.responseBody.contains("TOKEN is not defined"))

        val htmlErr = client.postWorkoutsCsv("Date,Exercise\n")
        assertFalse(htmlErr.isSuccessful)
        assertEquals(200, htmlErr.httpCode)
    }

    @Test
    fun `POST body includes optional weigh-in time and sleep metadata when provided`() {
        server.enqueue(MockResponse().setResponseCode(200).setBody("""{"ok":true}"""))
        val client = WebhookClient(endpointUrl = server.url("/exec").toString(), token = "example-token")

        val result = client.postBodyMetric(
            date = "2026-12-24",
            weightKg = 102.2,
            waistCm = 94.0,
            sleepHours = 7.4,
            weightTime = "07:45",
            sleepStart = "23:40",
            sleepEnd = "07:05",
            sleepSource = "AUTO",
        )

        assertTrue(result.isSuccessful)
        val parsed = JSONObject(server.takeRequest().body.readUtf8())
        assertEquals("07:45", parsed.getString("weightTime"))
        assertEquals("23:40", parsed.getString("sleepStart"))
        assertEquals("07:05", parsed.getString("sleepEnd"))
        assertEquals("AUTO", parsed.getString("sleepSource"))
    }

    @Test
    fun `redirect policy preserves POST for script_google_com exec bounces and uses GET for googleusercontent echo`() {
        assertTrue(
            WebhookClient.shouldPreservePostOnRedirect(
                302,
                "https://script.google.com/macros/s/AKfycb123/exec".toHttpUrl(),
            ),
        )
        assertTrue(
            WebhookClient.shouldPreservePostOnRedirect(
                307,
                "https://example.com/anything".toHttpUrl(),
            ),
        )
        assertFalse(
            WebhookClient.shouldPreservePostOnRedirect(
                302,
                "https://script.googleusercontent.com/macros/echo?user_content_key=abc".toHttpUrl(),
            ),
        )
    }

    @Test
    fun `transient 503 and HTML Apps Script bounce retry and succeed on third attempt`() {
        server.enqueue(MockResponse().setResponseCode(503).setBody("Service Unavailable"))
        server.enqueue(
            MockResponse()
                .setResponseCode(200)
                .setBody("<!DOCTYPE html><html><body><div style=\"font-family:monospace\">Script function not found: doGet</div></body></html>"),
        )
        server.enqueue(MockResponse().setResponseCode(200).setBody("""{"ok":true,"rows":10}"""))

        val sleeps = mutableListOf<Long>()
        val client = WebhookClient(
            endpointUrlProvider = { server.url("/exec").toString() },
            tokenProvider = { "example-token" },
            retryDelaysMs = listOf(100L, 200L),
            sleepFn = { sleeps.add(it) },
        )

        val result = client.postWorkoutsCsv("Date,Exercise\n2026-12-30,Bench Press\n")
        assertTrue(result.isSuccessful)
        assertEquals(200, result.httpCode)
        assertEquals(3, server.requestCount)
        assertEquals(listOf(100L, 200L), sleeps)
    }

    @Test
    fun `permanent unauthorized error does not retry and marks isRetryable false`() {
        server.enqueue(
            MockResponse()
                .setResponseCode(200)
                .setBody("""{"ok":false,"error":"unauthorized"}"""),
        )
        val sleeps = mutableListOf<Long>()
        val client = WebhookClient(
            endpointUrlProvider = { server.url("/exec").toString() },
            tokenProvider = { "wrong-token" },
            retryDelaysMs = listOf(100L, 200L),
            sleepFn = { sleeps.add(it) },
        )

        val result = client.postBodyMetric("2026-12-30", weightKg = 100.0, waistCm = null, sleepHours = null)
        assertFalse(result.isSuccessful)
        assertFalse(result.isRetryable)
        assertEquals(1, server.requestCount)
        assertTrue(sleeps.isEmpty())
    }

    @Test
    fun `giant Google CSP HTML error page summarizes to single readable line without script leakage`() {
        val giantHtml = """
            <!DOCTYPE html><html><head>
            <script nonce="6-YPGjdWP9tt1hF2XqnPmg">window['ppConfig'] = {productName: '26981ed0'};(function(){'use strict';var x=''.repeat(500);})();</script>
            <title>Error</title>
            <style type="text/css">body{background-color:#fff;}</style>
            </head><body><div><img alt="Google Apps Script" src="//ssl.gstatic.com/logo.png"></div>
            <div style="text-align:center;font-family:monospace;margin:50px auto">Script function not found: doGet</div>
            </body></html>
        """.trimIndent()

        val summary = WebhookClient.summarizeResponseBody(giantHtml)
        assertEquals("Apps Script error: Script function not found: doGet", summary)
        assertFalse(summary.contains("ppConfig"))
        assertFalse(summary.contains("<script"))

        val prefixedSummary = WebhookClient.summarizeDisplayMessage("HTTP 200 — $giantHtml")
        assertEquals("HTTP 200 — Apps Script error: Script function not found: doGet", prefixedSummary)
    }

    @Test
    fun `malformed truncated JSON response is rejected and marked retryable`() {
        val truncated = """{"ok": true, "rows": """
        assertFalse(WebhookClient.isResponseBodyAccepted(truncated))
        assertTrue(WebhookClient.isRetryableFailure(200, truncated))
    }

    @Test
    fun `HTTP 307 redirect preserves POST only on same host and never cross-host`() {
        val origin = "https://script.google.com/macros/s/AKfycb123/exec".toHttpUrl()
        val sameHost = "https://script.google.com/macros/s/AKfycb456/exec".toHttpUrl()
        val crossHost = "https://evil.example.com/steal".toHttpUrl()
        assertTrue(WebhookClient.shouldPreservePostOnRedirect(307, sameHost, sourceUrl = origin))
        assertFalse(WebhookClient.shouldPreservePostOnRedirect(307, crossHost, sourceUrl = origin))
        assertFalse(WebhookClient.shouldPreservePostOnRedirect(308, crossHost, sourceUrl = origin))
    }
}
