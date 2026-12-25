package app.reps.data.sync

import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.File
import java.time.LocalDate

class WebhookClientTest {

    private lateinit var server: MockWebServer
    private lateinit var client: WebhookClient

    @Before
    fun setUp() {
        server = MockWebServer()
        server.start()
        client = WebhookClient()
    }

    @After
    fun tearDown() {
        server.shutdown()
    }

    @Test
    fun `apps script 302 redirect converts post to get on echo url`() {
        val echoUrl = server.url("/macros/echo?user_content_key=abc").toString()
        server.enqueue(
            MockResponse()
                .setResponseCode(302)
                .addHeader("Location", echoUrl),
        )
        server.enqueue(
            MockResponse()
                .setResponseCode(200)
                .addHeader("Content-Type", "application/json")
                .setBody("{\"ok\":true,\"updated\":\"2026-12-25\",\"steps\":7863}"),
        )

        val result = client.postSteps(
            endpointUrl = server.url("/macros/s/deploy/exec").toString(),
            token = "secret-123",
            date = LocalDate.of(2026, 12, 25),
            steps = 7863L,
        )

        assertTrue(result.isSuccessful)
        assertEquals(200, result.httpCode)

        val firstReq = server.takeRequest()
        assertEquals("POST", firstReq.method)
        val sentJson = JSONObject(firstReq.body.readUtf8())
        assertEquals("secret-123", sentJson.getString("token"))
        assertEquals("2026-12-25", sentJson.getString("date"))
        assertEquals(7863L, sentJson.getLong("steps"))

        val secondReq = server.takeRequest()
        assertEquals("GET", secondReq.method)
        assertEquals(0L, secondReq.bodySize)
    }

    @Test
    fun `http 200 json with ok false fails sync with server message`() {
        server.enqueue(
            MockResponse()
                .setResponseCode(200)
                .setBody("{\"ok\":false,\"error\":\"unauthorized\"}"),
        )

        val jsonErr = client.postWorkoutsCsv(
            endpointUrl = server.url("/exec").toString(),
            token = "wrong",
            fitNotesCsv = "Date,Exercise\n",
        )

        assertFalse(jsonErr.isSuccessful)
        assertTrue(jsonErr.errorSummary.contains("unauthorized"))
    }

    @Test
    fun `http 200 html sign in wall fails sync`() {
        server.enqueue(
            MockResponse()
                .setResponseCode(200)
                .addHeader("Content-Type", "text/html; charset=utf-8")
                .setBody("<!DOCTYPE html><html><head><title>Google Accounts</title></head><body>Sign in</body></html>"),
        )

        val htmlErr = client.postWorkoutsCsv(
            endpointUrl = server.url("/exec").toString(),
            token = "tok",
            fitNotesCsv = "Date,Exercise\n",
        )

        assertFalse(htmlErr.isSuccessful)
        assertTrue(htmlErr.errorSummary.contains("HTML"))
    }

    @Test
    fun `sleep push serializes weight as json null to preserve sheet weights`() {
        server.enqueue(MockResponse().setResponseCode(200).setBody("{\"ok\":true}"))

        val res = client.postBodyAndSleep(
            endpointUrl = server.url("/exec").toString(),
            token = "tok-99",
            date = LocalDate.of(2026, 12, 25),
            weightKg = null,
            waistCm = 96.5,
            sleepHours = 7.5,
            weightTimeHm = null,
            sleepStartHm = "23:40",
            sleepEndHm = "07:10",
            sleepSource = "AUTO",
        )

        assertTrue(res.isSuccessful)
        val bodyJson = JSONObject(server.takeRequest().body.readUtf8())
        assertEquals("body", bodyJson.getString("type"))
        assertTrue("weight must be JSON null", bodyJson.has("weight") && bodyJson.isNull("weight"))
        assertEquals(96.5, bodyJson.getDouble("waist"), 1e-3)
        assertEquals(7.5, bodyJson.getDouble("sleep"), 1e-3)
        assertEquals("23:40", bodyJson.getString("sleepStart"))
        assertEquals("07:10", bodyJson.getString("sleepEnd"))
        assertEquals("AUTO", bodyJson.getString("sleepSource"))
    }

    @Test
    fun `pull weights parses sheet daily weight entries`() {
        server.enqueue(
            MockResponse()
                .setResponseCode(200)
                .setBody(
                    """
                    {
                      "ok": true,
                      "entries": [
                        {"date": "2026-12-24", "weight": 102.8, "waist": 96.0},
                        {"date": "2026-12-25", "weight": 102.0}
                      ]
                    }
                    """.trimIndent(),
                ),
        )

        val pull = client.pullSheetWeights(server.url("/exec").toString(), "tok")

        assertTrue(pull.callResult.isSuccessful)
        assertEquals(2, pull.entries.size)
        assertEquals(LocalDate.of(2026, 12, 25), pull.entries.last().date)
        assertEquals(102.0, pull.entries.last().weightKg, 1e-3)
    }

    @Test
    fun `http 200 empty response body fails sync`() {
        server.enqueue(MockResponse().setResponseCode(200).setBody(""))

        val emptyErr = client.postWorkoutsCsv(
            endpointUrl = server.url("/exec").toString(),
            token = "tok",
            fitNotesCsv = "Date,Exercise\n",
        )

        assertFalse(emptyErr.isSuccessful)
        assertTrue(emptyErr.errorSummary.contains("empty", ignoreCase = true))
    }

    @Test
    fun `http 200 script function not found plaintext fails sync`() {
        server.enqueue(
            MockResponse()
                .setResponseCode(200)
                .setBody("Script function not found: doGet"),
        )

        val pull = client.pullSheetWeights(server.url("/exec").toString(), "tok")

        assertFalse(pull.callResult.isSuccessful)
        assertTrue(pull.callResult.errorSummary.contains("Script function not found"))
    }

    @Test
    fun `pull weights parses remote workouts row count for shrink guard`() {
        server.enqueue(
            MockResponse()
                .setResponseCode(200)
                .setBody("{\"ok\":true,\"workoutsRowCount\":3161,\"entries\":[]}"),
        )

        val pull = client.pullSheetWeights(server.url("/exec").toString(), "tok")

        assertTrue(pull.callResult.isSuccessful)
        assertEquals(3161, pull.remoteWorkoutsRowCount)
    }

    @Test
    fun `embedded apps script template matches docs code gs file byte for byte`() {
        val codeGsFile = File("docs/Code.gs").takeIf { it.exists() } ?: File("../docs/Code.gs")

        assertTrue("docs/Code.gs must exist", codeGsFile.exists())
        assertEquals(codeGsFile.readText().trim(), AppsScriptTemplate.CODE_GS.trim())
    }

    @Test
    fun `clearing waist serializes clear waist flag in body webhook payload`() {
        server.enqueue(MockResponse().setResponseCode(200).setBody("{\"ok\":true}"))

        val res = client.postBodyAndSleep(
            endpointUrl = server.url("/exec").toString(),
            token = "tok-clear",
            date = LocalDate.of(2026, 12, 25),
            waistCm = null,
            clearWaist = true,
        )

        assertTrue(res.isSuccessful)
        val bodyJson = JSONObject(server.takeRequest().body.readUtf8())
        assertTrue(bodyJson.isNull("waist"))
        assertTrue(bodyJson.getBoolean("clearWaist"))
    }
}
