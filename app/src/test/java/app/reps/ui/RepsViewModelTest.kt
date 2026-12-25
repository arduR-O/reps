package app.reps.ui

import android.app.Application
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.reps.data.RepsRepository
import app.reps.data.TemplateDraftItem
import app.reps.data.db.RepsDatabase
import app.reps.data.sync.WebhookClient
import app.reps.domain.model.SyncStream
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import java.io.File

@RunWith(AndroidJUnit4::class)
@Config(sdk = [34])
class RepsViewModelTest {

    private lateinit var app: Application
    private lateinit var db: RepsDatabase
    private lateinit var dbFile: File
    private lateinit var repository: RepsRepository

    @Before
    fun setUp() = runBlocking {
        app = ApplicationProvider.getApplicationContext()
        dbFile = File(app.cacheDir, "vm_reps_${System.nanoTime()}.db")
        db = Room.databaseBuilder(app, RepsDatabase::class.java, dbFile.absolutePath)
            .allowMainThreadQueries()
            .build()
        repository = RepsRepository(app, db, webhookClient = WebhookClient())
        repository.saveWebhookConfig("", "")
        repository.ensureSeeded()
    }

    @After
    fun tearDown() {
        db.close()
        dbFile.delete()
    }

    @Test
    fun `selecting exercise for stats switches active section to progression`() {
        val vm = RepsViewModel(app, repository)
        vm.setStatsSection(StatsSection.CUT_AND_STREAKS)
        assertEquals(StatsSection.CUT_AND_STREAKS, vm.statsSection.value)

        vm.selectStatsExercise(42L)

        assertEquals(42L, vm.statsExerciseId.value)
        assertEquals(StatsSection.PROGRESSION, vm.statsSection.value)
    }

    @Test
    fun `syncing stream with edited webhook url persists new url before request`() = runBlocking {
        val server = MockWebServer()
        server.start()
        try {
            server.enqueue(
                MockResponse()
                    .setResponseCode(200)
                    .setBody("{\"ok\":true,\"entries\":[{\"date\":\"2026-12-25\",\"weight\":101.4}]}"),
            )
            val vm = RepsViewModel(app, repository)
            val newUrl = server.url("/exec").toString()

            vm.saveAndSyncStream(SyncStream.WEIGHTS_PULL, newUrl, "tok-abc")

            awaitUntil { db.repsDao().getBodyEntry("2026-12-25") != null && !vm.isBusy.value }
            assertEquals(newUrl, repository.loadConfig().webhookUrl)
            assertEquals(101.4, db.repsDao().getBodyEntry("2026-12-25")?.weightKg ?: 0.0, 1e-3)
            assertFalse(vm.isBusy.value)
        } finally {
            server.shutdown()
        }
    }

    @Test
    fun `undoing template deletion restores template header with items`() = runBlocking {
        val bench = db.repsDao().getAllExercises().first { it.name == "Barbell Bench Press" }
        val templateId = repository.saveTemplate(
            templateId = null,
            name = "Bench Focus",
            notes = "",
            items = listOf(TemplateDraftItem(bench.id, 4, 5, 6)),
        )
        val vm = RepsViewModel(app, repository)

        vm.deleteTemplate(templateId)
        val event = withTimeout(5_000) {
            var next = vm.snackbarEvents.first()
            while (next !is SnackbarEvent.UndoableTemplateDelete) {
                next = vm.snackbarEvents.first()
            }
            next
        }
        assertTrue(db.repsDao().getAllTemplates().isEmpty())

        vm.performUndo(event)
        awaitUntil { db.repsDao().getAllTemplates().size == 1 }

        val restored = db.repsDao().getAllTemplates().first()
        assertEquals("Bench Focus", restored.name)
        assertEquals(1, db.repsDao().getTemplateItems(restored.id).size)
    }

    @Test
    fun `undoing exercise archive restores active visibility`() = runBlocking {
        val bench = db.repsDao().getAllExercises().first { it.name == "Barbell Bench Press" }
        val vm = RepsViewModel(app, repository)

        vm.toggleArchiveExercise(bench.id, archive = true)
        val event = withTimeout(5_000) {
            var next = vm.snackbarEvents.first()
            while (next !is SnackbarEvent.UndoableExerciseArchive) {
                next = vm.snackbarEvents.first()
            }
            next
        }
        assertTrue(db.repsDao().getExerciseById(bench.id)?.isArchived == true)

        vm.performUndo(event)
        awaitUntil { db.repsDao().getExerciseById(bench.id)?.isArchived == false }

        assertFalse(db.repsDao().getExerciseById(bench.id)?.isArchived ?: true)
    }

    private suspend fun awaitUntil(predicate: suspend () -> Boolean) {
        withTimeout(5_000) {
            while (!predicate()) {
                delay(25)
            }
        }
    }
}
