package com.cutstepssync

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
        server.enqueue(
            MockResponse()
                .setResponseCode(200)
                .setBody("<!DOCTYPE html><html><body>Script function not found</body></html>"),
        )
        val client = WebhookClient(endpointUrl = server.url("/exec").toString(), token = "example-token")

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
}
