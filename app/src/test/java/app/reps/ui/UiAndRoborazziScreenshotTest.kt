package app.reps.ui

import android.app.Application
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.unit.Density
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.reps.RepsRootApp
import app.reps.data.AppThemeMode
import app.reps.data.RepsRepository
import app.reps.data.SettingsKeys
import app.reps.data.TemplateDraftItem
import app.reps.data.TemplateLoadMode
import app.reps.data.db.BodyEntryEntity
import app.reps.data.db.RepsDatabase
import app.reps.domain.model.DistanceUnit
import com.github.takahirom.roborazzi.captureRoboImage
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.time.LocalDate

@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "en-rUS-w412dp-h915dp-480dpi")
class UiAndRoborazziScreenshotTest {

    @get:Rule
    val composeRule = createComposeRule()

    private lateinit var app: Application
    private lateinit var db: RepsDatabase
    private lateinit var repository: RepsRepository
    private lateinit var dbFile: File

    @Before
    fun setUp() = runBlocking {
        app = ApplicationProvider.getApplicationContext()
        dbFile = File(app.cacheDir, "ui_reps_${System.nanoTime()}.db")
        db = Room.databaseBuilder(app, RepsDatabase::class.java, dbFile.absolutePath)
            .allowMainThreadQueries()
            .build()
        repository = RepsRepository(app, db)
        repository.saveWebhookConfig("", "")
        repository.ensureSeeded()
        seedRealisticTrainingCutDataset()
    }

    @After
    fun tearDown() {
        db.close()
        dbFile.delete()
    }

    @Test
    fun `composer save button keeps exact vertical coordinate across exercise modalities`() {
        val vm = RepsViewModel(app, repository)
        composeRule.setContent {
            RepsRootApp(viewModel = vm)
        }
        composeRule.waitUntil(5_000) {
            vm.daySessionBlocks.value.isNotEmpty() &&
                vm.bodyEntries.value.isNotEmpty() &&
                vm.sleepEntries.value.isNotEmpty()
        }
        composeRule.waitForIdle()

        val saveTopOnFirst = composeRule.onNodeWithText("Save").fetchSemanticsNode().boundsInRoot.top
        val weightTopOnFirst = composeRule.onNodeWithContentDescription("Weight (kg)").fetchSemanticsNode().boundsInRoot.top

        composeRule.onRoot().captureRoboImage("build/outputs/roborazzi/01_log_dark.png")

        composeRule.onNodeWithText("Next").performClick()
        composeRule.waitForIdle()

        val saveTopOnSecond = composeRule.onNodeWithText("Save").fetchSemanticsNode().boundsInRoot.top
        val weightTopOnSecond = composeRule.onNodeWithContentDescription("Weight (kg)").fetchSemanticsNode().boundsInRoot.top
        assertEquals(saveTopOnFirst, saveTopOnSecond, 0.5f)
        assertEquals(weightTopOnFirst, weightTopOnSecond, 0.5f)

        composeRule.onNodeWithContentDescription("Barbell plate calculator").performClick()
        composeRule.waitForIdle()
        composeRule.onRoot().captureRoboImage("build/outputs/roborazzi/13_modal_plate_calculator_dark.png")
        composeRule.onNodeWithContentDescription("Close plate calculator").performClick()
        composeRule.waitForIdle()

        // Exercise 3: BODYWEIGHT_REPS (Push ups)
        composeRule.onNodeWithText("Next").performClick()
        composeRule.waitForIdle()
        assertEquals(saveTopOnFirst, composeRule.onNodeWithText("Save").fetchSemanticsNode().boundsInRoot.top, 0.5f)
        composeRule.onRoot().captureRoboImage("build/outputs/roborazzi/10_log_bodyweight_dark.png")

        // Exercise 4: TIME (Plank)
        composeRule.onNodeWithText("Next").performClick()
        composeRule.waitForIdle()
        assertEquals(saveTopOnFirst, composeRule.onNodeWithText("Save").fetchSemanticsNode().boundsInRoot.top, 0.5f)
        composeRule.onRoot().captureRoboImage("build/outputs/roborazzi/11_log_time_dark.png")

        // Exercise 5: DISTANCE_TIME (Farmer Walk) — top chip must auto-scroll into view alongside header
        composeRule.onNodeWithText("Next").performClick()
        composeRule.waitForIdle()
        assertEquals(saveTopOnFirst, composeRule.onNodeWithText("Save").fetchSemanticsNode().boundsInRoot.top, 0.5f)
        assertEquals(2, composeRule.onAllNodesWithText("Farmer Walk").fetchSemanticsNodes().size)
        composeRule.onRoot().captureRoboImage("build/outputs/roborazzi/12_log_distance_time_dark.png")

        composeRule.onNodeWithText("Calendar").performClick()
        composeRule.waitForIdle()
        composeRule.onRoot().captureRoboImage("build/outputs/roborazzi/02_calendar_dark.png")

        composeRule.onNodeWithText("Stats").performClick()
        composeRule.waitForIdle()
        composeRule.onRoot().captureRoboImage("build/outputs/roborazzi/03_stats_progression_dark.png")

        composeRule.onNodeWithText("Streaks & Cut").performClick()
        composeRule.waitForIdle()
        composeRule.onRoot().captureRoboImage("build/outputs/roborazzi/04_stats_cut_watch_dark.png")

        composeRule.onNodeWithText("Body").performClick()
        composeRule.waitForIdle()
        composeRule.onRoot().captureRoboImage("build/outputs/roborazzi/05_body_dark.png")

        composeRule.onNodeWithText("Sleep").performClick()
        composeRule.waitForIdle()
        composeRule.onRoot().captureRoboImage("build/outputs/roborazzi/06_sleep_dark.png")

        composeRule.onNodeWithContentDescription("Sync and backup").performClick()
        composeRule.waitForIdle()
        composeRule.onRoot().captureRoboImage("build/outputs/roborazzi/07_sync_backup_dark.png")
    }

    @Test
    fun `unfocused set inputs keep collapsed text selection`() {
        val vm = RepsViewModel(app, repository)
        composeRule.setContent {
            RepsRootApp(viewModel = vm)
        }
        composeRule.waitUntil(5_000) { vm.daySessionBlocks.value.isNotEmpty() }
        composeRule.waitForIdle()

        val weightSelection = composeRule
            .onNodeWithContentDescription("Weight (kg)")
            .fetchSemanticsNode()
            .config[SemanticsProperties.TextSelectionRange]
        val repsSelection = composeRule
            .onNodeWithContentDescription("Reps")
            .fetchSemanticsNode()
            .config[SemanticsProperties.TextSelectionRange]

        org.junit.Assert.assertTrue(weightSelection.collapsed)
        org.junit.Assert.assertTrue(repsSelection.collapsed)
    }

    @Test
    fun `focusing prefilled weight input selects full value until save clears focus`() {
        val vm = RepsViewModel(app, repository)
        composeRule.setContent {
            RepsRootApp(viewModel = vm)
        }
        composeRule.waitUntil(5_000) { vm.daySessionBlocks.value.isNotEmpty() }
        composeRule.waitForIdle()

        composeRule.onNodeWithContentDescription("Weight (kg)").performClick()
        composeRule.waitForIdle()

        val focusedNode = composeRule.onNodeWithContentDescription("Weight (kg)").fetchSemanticsNode()
        val focusedText = focusedNode.config[SemanticsProperties.EditableText].text
        val focusedRange = focusedNode.config[SemanticsProperties.TextSelectionRange]
        assertEquals(TextRange(0, focusedText.length), focusedRange)

        composeRule.onNodeWithText("Save").performClick()
        composeRule.waitForIdle()

        val afterSaveNode = composeRule.onNodeWithContentDescription("Weight (kg)").fetchSemanticsNode()
        org.junit.Assert.assertFalse(afterSaveNode.config[SemanticsProperties.Focused])
        org.junit.Assert.assertTrue(afterSaveNode.config[SemanticsProperties.TextSelectionRange].collapsed)
    }

    @Test
    fun `past date log header stays unclipped in light mode at 1_3x font scale`() = runBlocking {
        repository.saveSetting(SettingsKeys.THEME_MODE, AppThemeMode.LIGHT.name)
        val vm = RepsViewModel(app, repository)
        vm.stepDay(-1)

        composeRule.setContent {
            val baseDensity = LocalDensity.current
            CompositionLocalProvider(
                LocalDensity provides Density(density = baseDensity.density, fontScale = 1.3f),
            ) {
                RepsRootApp(viewModel = vm)
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithText("Jump to Today").fetchSemanticsNode()
        composeRule.onNodeWithContentDescription("Sync and backup").fetchSemanticsNode()
        composeRule.onRoot().captureRoboImage("build/outputs/roborazzi/08_log_light_font130.png")

        composeRule.onNodeWithText("Body").performClick()
        composeRule.waitForIdle()
        composeRule.onRoot().captureRoboImage("build/outputs/roborazzi/09_body_light_font130.png")

        composeRule.onNodeWithText("Calendar").performClick()
        composeRule.waitForIdle()
        composeRule.onRoot().captureRoboImage("build/outputs/roborazzi/15_calendar_light_font130.png")

        composeRule.onNodeWithText("Sleep").performClick()
        composeRule.waitForIdle()
        composeRule.onRoot().captureRoboImage("build/outputs/roborazzi/16_sleep_light_font130.png")
    }

    @Test
    fun `prior session reps win over template minimum reps on first set prefill`() {
        val vm = RepsViewModel(app, repository)
        vm.stepDay(-1)
        composeRule.setContent {
            RepsRootApp(viewModel = vm)
        }
        composeRule.waitUntil(5_000) { vm.daySessionBlocks.value.isNotEmpty() }
        composeRule.waitForIdle()

        val repsPrefill = composeRule
            .onNodeWithContentDescription("Reps")
            .fetchSemanticsNode()
            .config[SemanticsProperties.EditableText]
            .text
        assertEquals("11", repsPrefill)
    }

    @Test
    fun `deleting template inside templates modal displays clickable undo snackbar above modal`() {
        val vm = RepsViewModel(app, repository)
        composeRule.setContent {
            RepsRootApp(viewModel = vm)
        }
        composeRule.waitUntil(5_000) { vm.templates.value.isNotEmpty() }
        composeRule.waitForIdle()

        composeRule.onNodeWithContentDescription("Day templates").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Upper A").fetchSemanticsNode()

        composeRule.onNodeWithText("Delete").performClick()
        composeRule.waitUntil(5_000) {
            org.robolectric.shadows.ShadowLooper.idleMainLooper()
            composeRule.onAllNodesWithText("Undo").fetchSemanticsNodes().isNotEmpty()
        }

        composeRule.onNodeWithText("Undo").performClick()
        composeRule.waitUntil(5_000) {
            org.robolectric.shadows.ShadowLooper.idleMainLooper()
            composeRule.onAllNodesWithText("Upper A").fetchSemanticsNodes().isNotEmpty()
        }

        assertEquals(1, vm.templates.value.size)
    }

    @Test
    @Config(sdk = [34], qualifiers = "en-rUS-w700dp-h900dp-320dpi")
    fun `tablet width renders navigation rail layout cleanly`() {
        val vm = RepsViewModel(app, repository)
        composeRule.setContent {
            RepsRootApp(viewModel = vm)
        }
        composeRule.waitUntil(5_000) {
            vm.daySessionBlocks.value.isNotEmpty() &&
                vm.bodyEntries.value.isNotEmpty() &&
                vm.sleepEntries.value.isNotEmpty()
        }
        composeRule.waitForIdle()

        composeRule.onRoot().captureRoboImage("build/outputs/roborazzi/14_log_tablet_rail_dark.png")
    }

    private suspend fun seedRealisticTrainingCutDataset() {
        val today = LocalDate.now()
        val allEx = db.repsDao().getAllExercises()
        val bench = allEx.first { it.name == "Barbell Bench Press" }
        val lat = allEx.first { it.name == "Lat Pulldown" }
        val squat = allEx.first { it.name == "Barbell Squat" }
        val run = allEx.first { it.name == "Running (Treadmill)" }
        val pushUps = allEx.first { it.name == "Push ups" }
        val plank = allEx.first { it.name == "Plank" }
        val farmerWalk = allEx.first { it.name == "Farmer Walk" }

        repository.updateExerciseFormCues(lat.id, "")
        repository.updateExerciseFormCues(
            bench.id,
            "Line 1: Retract scapulae.\nLine 2: Drive heels into floor.\nLine 3: Touch lower sternum.",
        )

        val tmpl = repository.saveTemplate(
            templateId = null,
            name = "Upper A",
            notes = "Cut maintenance block",
            items = listOf(
                TemplateDraftItem(lat.id, 3, 8, 12),
                TemplateDraftItem(bench.id, 3, 6, 8),
                TemplateDraftItem(pushUps.id, 2, 12, 15),
                TemplateDraftItem(plank.id, 2, 1, 1),
                TemplateDraftItem(farmerWalk.id, 2, 1, 1),
            ),
        )
        repository.loadTemplateOntoDay(today, tmpl, TemplateLoadMode.REPLACE)
        repository.loadTemplateOntoDay(today.minusDays(1), tmpl, TemplateLoadMode.REPLACE)

        repository.logSet(today.minusDays(21), squat.id, 110.0, 6, null, null, null, "")
        repository.logSet(today.minusDays(14), squat.id, 102.5, 5, null, null, null, "")
        repository.logSet(today.minusDays(7), squat.id, 100.0, 5, null, null, null, "legs fatigued on deficit")

        repository.logSet(today.minusDays(10), lat.id, 31.75, 10, null, null, null, "")
        repository.logSet(today.minusDays(5), lat.id, 31.75, 11, null, null, null, "")
        repository.logSet(today.minusDays(3), run.id, null, null, 2.4, DistanceUnit.KM, 14 * 60, "")

        repository.logSet(today, lat.id, 31.75, 12, null, null, null, "")
        repository.logSet(today, lat.id, 34.25, 10, null, null, null, "")
        repository.logSet(
            today,
            bench.id,
            86.25,
            6,
            null,
            null,
            null,
            "paused every rep, controlled eccentric\nno spotter touch",
        )
        repository.logSet(today, pushUps.id, 0.0, 15, null, null, null, "")
        repository.logSet(today, plank.id, null, null, null, null, 75, "")
        repository.logSet(today, farmerWalk.id, null, null, 0.0, DistanceUnit.M, 38, "27.5")

        for (i in 10 downTo 0) {
            val d = today.minusDays(i.toLong())
            db.repsDao().upsertBodyEntry(
                BodyEntryEntity(
                    date = d.toString(),
                    weightKg = 104.5 - (10 - i) * 0.24,
                    weightTimeHm = "07:50",
                    waistCm = if (i % 3 == 0) 97.5 - (10 - i) * 0.15 else null,
                    notes = if (i == 0) "Morning post-washroom" else "",
                    weightSource = "SHEET",
                ),
            )
        }

        for (i in 7 downTo 0) {
            val d = today.minusDays(i.toLong())
            if (i == 2) {
                repository.saveManualSleep(d, 8.2, "23:10", "07:22", "Weekend catch-up")
            } else {
                db.repsDao().upsertAutoSleepProtected(
                    date = d.toString(),
                    durationHours = 7.1 + (i % 3) * 0.35,
                    sleepStartHm = "23:45",
                    sleepEndHm = "07:05",
                )
            }
        }
    }
}
