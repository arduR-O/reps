package com.cutstepssync.ui

import android.app.Application
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.performTouchInput
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.cutstepssync.SyncPreferences
import com.cutstepssync.data.WorkoutRepository
import com.cutstepssync.data.csv.FitNotesCsv
import com.cutstepssync.data.csv.RepsCsvSchemas
import com.cutstepssync.data.db.AppDatabase
import com.cutstepssync.data.db.BodyMetricEntity
import com.cutstepssync.data.db.ExerciseEntity
import com.cutstepssync.data.db.ExerciseType
import com.cutstepssync.data.db.TemplateEntity
import com.cutstepssync.data.db.TemplateExerciseEntity
import com.cutstepssync.data.db.TemplateExerciseWithDetail
import com.cutstepssync.data.db.TemplateWithExercises
import com.cutstepssync.data.db.WorkoutSetEntity
import com.cutstepssync.data.db.WorkoutSetWithExercise
import com.cutstepssync.domain.analytics.WorkoutAnalytics
import com.cutstepssync.domain.analytics.WorkoutTimeAndText
import com.cutstepssync.ui.screens.CsvFormatGuideSheetContent
import com.cutstepssync.ui.screens.CsvFormatTab
import com.cutstepssync.ui.screens.EditSetDialogContent
import com.cutstepssync.ui.screens.LogScreen
import com.cutstepssync.ui.screens.TemplateBuilderModalSheet
import com.cutstepssync.ui.screens.TemplateBuilderSheetContent
import com.cutstepssync.ui.screens.TemplatesSheetContent
import com.cutstepssync.ui.theme.RepsTheme
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import java.time.LocalDate

@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "w412dp-h915dp-xxhdpi", application = Application::class)
class TouchAndUserStoriesTest {

    @get:Rule
    val composeRule = createComposeRule()

    private lateinit var app: Application
    private lateinit var roomDb: AppDatabase
    private lateinit var syncPrefs: SyncPreferences
    private lateinit var repository: WorkoutRepository

    @Before
    fun setUp() {
        app = ApplicationProvider.getApplicationContext()
        roomDb = Room.inMemoryDatabaseBuilder(app, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        syncPrefs = SyncPreferences(app)
        syncPrefs.setWebhookConfig("", "")
        repository = WorkoutRepository(context = app, db = roomDb, syncPreferences = syncPrefs)
    }

    @After
    fun tearDown() {
        roomDb.close()
    }

    @Test
    fun `every CSV Format Guide sample parses cleanly through the real importer with zero skipped rows`() {
        // 1. Templates sample
        val parsedTemplates = RepsCsvSchemas.parseTemplates(CsvFormatTab.TEMPLATES.sampleCsv)
        assertEquals(0, parsedTemplates.skippedLines)
        assertEquals(5, parsedTemplates.rows.size)
        val upperARows = parsedTemplates.rows.filter { it.templateName == "Upper A" }
        assertEquals(3, upperARows.size)
        assertEquals(8, upperARows[0].targetReps)
        assertEquals(10, upperARows[0].targetRepsMax)

        // 2. Workouts sample
        val parsedWorkouts = FitNotesCsv.parse(CsvFormatTab.WORKOUTS.sampleCsv)
        assertEquals(0, parsedWorkouts.skippedLines)
        assertEquals(3, parsedWorkouts.rows.size)
        assertEquals(3.0, parsedWorkouts.rows[2].distance!!, 0.001)
        assertEquals(1080, parsedWorkouts.rows[2].durationSec)

        // 3. Exercises sample
        val parsedExercises = RepsCsvSchemas.parseExercises(CsvFormatTab.EXERCISES.sampleCsv)
        assertEquals(0, parsedExercises.skippedLines)
        assertEquals(3, parsedExercises.rows.size)
        assertEquals(ExerciseType.BODYWEIGHT_REPS, parsedExercises.rows[1].type)

        // 4. Body & Sleep sample
        val parsedBody = RepsCsvSchemas.parseBodyMetrics(CsvFormatTab.BODY.sampleCsv)
        assertEquals(0, parsedBody.skippedLines)
        assertEquals(2, parsedBody.rows.size)
        assertEquals(76.4, parsedBody.rows[0].weightKg!!, 0.001)
        assertEquals("MANUAL", parsedBody.rows[0].sleepSource)

        // 5. Settings/Config sample
        val parsedConfig = RepsCsvSchemas.parseAppConfig(CsvFormatTab.CONFIG.sampleCsv)
        assertEquals(0, parsedConfig.skippedLines)
        assertTrue(parsedConfig.valuesByKey.containsKey("barbell_weight_kg"))
        assertEquals("7.5", parsedConfig.valuesByKey["sleep_target_hours"])
    }

    @Test
    fun `templates sheet shows active template banner, Clear action, Switch Add label, and press-and-hold options`() {
        val ex1 = ExerciseEntity(1, "Bench Press", "Chest", ExerciseType.WEIGHT_REPS)
        val ex2 = ExerciseEntity(2, "Lat Pulldown", "Back", ExerciseType.WEIGHT_REPS)
        val templates = listOf(
            TemplateWithExercises(
                template = TemplateEntity(1, "Upper A", "#F5A623", 0, "2026-12-22"),
                items = listOf(
                    TemplateExerciseWithDetail(TemplateExerciseEntity(1, 1, 1, 0, 4, 8, 10), ex1),
                    TemplateExerciseWithDetail(TemplateExerciseEntity(2, 1, 2, 1, 3, 10, 12), ex2),
                ),
            ),
            TemplateWithExercises(
                template = TemplateEntity(2, "Legs", "#4ADE80", 1, "2026-12-21"),
                items = listOf(
                    TemplateExerciseWithDetail(TemplateExerciseEntity(3, 2, 1, 0, 3, 6, 8), ex1),
                ),
            ),
        )
        var cleared = false
        var duplicated: TemplateWithExercises? = null
        var persistedOrder: List<Long>? = null

        composeRule.setContent {
            RepsTheme {
                TemplatesSheetContent(
                    templates = templates,
                    canSaveToday = true,
                    isToday = true,
                    activeTemplateName = "Upper A",
                    hasUnloggedExercises = true,
                    hasAnyDayExercises = true,
                    onSelectTemplate = {},
                    onCreateNew = {},
                    onEditTemplate = {},
                    onDuplicateTemplate = { duplicated = it },
                    onReorderTemplates = { persistedOrder = it },
                    onDeleteTemplate = {},
                    onClearDayPlan = { cleared = true },
                    onSaveTodayAsTemplate = {},
                )
            }
        }

        // Active banner + Active badge + rep range text visible
        composeRule.onNodeWithText("Loaded: Upper A").assertIsDisplayed()
        composeRule.onNodeWithText("Active").assertIsDisplayed()
        composeRule.onNodeWithText("4 × 8–10").assertIsDisplayed()

        // Drag Upper A template handle downward past Legs -> persists NEW reordered IDs [2, 1] without snapping back!
        composeRule.onNodeWithContentDescription("Drag to reorder Upper A")
            .performTouchInput {
                down(center)
                repeat(24) {
                    advanceEventTime(16L)
                    moveBy(Offset(0f, 35f))
                }
                advanceEventTime(16L)
                up()
            }
        composeRule.waitForIdle()
        assertEquals(listOf(2L, 1L), persistedOrder)

        // Tap Clear Plan -> confirm dialog -> invokes onClearDayPlan
        composeRule.onNodeWithText("Clear Plan").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Clear loaded template?").assertIsDisplayed()
        composeRule.onNodeWithText("Clear").performClick()
        composeRule.waitForIdle()
        assertTrue(cleared)

        // Press and hold on Upper A template card -> opens contextual options -> Duplicate Template
        composeRule.onNodeWithText("Upper A").performTouchInput { longClick() }
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Duplicate Template").performClick()
        composeRule.waitForIdle()
        assertEquals("Upper A", duplicated?.template?.name)
    }

    @Test
    fun `dragging a drag handle in TemplateBuilderSheet reorders exercises`() {
        val ex1 = ExerciseEntity(1, "Bench Press", "Chest", ExerciseType.WEIGHT_REPS)
        val ex2 = ExerciseEntity(2, "Lat Pulldown", "Back", ExerciseType.WEIGHT_REPS)
        val ex3 = ExerciseEntity(3, "Overhead Press", "Shoulders", ExerciseType.WEIGHT_REPS)
        val initialTemplate = TemplateWithExercises(
            template = TemplateEntity(1, "Upper A", "#F5A623", 0, null),
            items = listOf(
                TemplateExerciseWithDetail(TemplateExerciseEntity(1, 1, 1, 0, 4, 8, 10), ex1),
                TemplateExerciseWithDetail(TemplateExerciseEntity(2, 1, 2, 1, 3, 10, 12), ex2),
                TemplateExerciseWithDetail(TemplateExerciseEntity(3, 1, 3, 2, 3, 8, 10), ex3),
            ),
        )
        var savedOrder: List<Long> = emptyList()

        composeRule.setContent {
            RepsTheme {
                TemplateBuilderSheetContent(
                    existing = initialTemplate,
                    exercises = listOf(ex1, ex2, ex3),
                    onSave = { _, _, _, items -> savedOrder = items.map { it.exerciseId } },
                    onDismiss = {},
                    onCreateExercise = { _, _, _, _ -> },
                )
            }
        }

        // Drag first exercise handle smoothly downward past the second card (xxhdpi: 1dp = 3px -> ~450px per card)
        composeRule.onNodeWithContentDescription("Drag to reorder Bench Press")
            .performTouchInput {
                down(center)
                repeat(20) {
                    advanceEventTime(16L)
                    moveBy(Offset(0f, 35f))
                }
                advanceEventTime(16L)
                up()
            }
        composeRule.waitForIdle()

        composeRule.onNodeWithText("Save Template").performClick()
        composeRule.waitForIdle()

        assertEquals(3, savedOrder.size)
        assertTrue("Expected Bench Press to move down from index 0, got $savedOrder", savedOrder[0] != 1L)
    }

    @Test
    fun `pressing and holding a logged set on LogScreen opens contextual options sheet`() {
        val today = LocalDate.of(2026, 12, 23)
        val ex1 = ExerciseEntity(1, "Bench Press", "Chest", ExerciseType.WEIGHT_REPS)
        val set1 = WorkoutSetEntity(
            id = 10,
            date = today.toString(),
            exerciseId = 1,
            setOrder = 1,
            weightKg = 80.0,
            reps = 8,
            timestamp = 1700000000000L,
        )

        composeRule.setContent {
            RepsTheme {
                LogScreen(
                    today = today,
                    selectedDate = today,
                    exercises = listOf(ex1),
                    allSets = listOf(WorkoutSetWithExercise(set1, ex1)),
                    templates = emptyList(),
                    queuedByDate = mapOf(
                        today.toString() to listOf(
                            QueuedExerciseSlot(1, targetSets = 4, targetReps = 8, targetRepsMax = 10),
                        ),
                    ),
                    activeExerciseIdByDate = mapOf(today.toString() to 1L),
                    guidedSessionsEnabled = true,
                    hcWriteBackEnabled = false,
                    hasWriteExercisePermission = false,
                    isSyncingWorkouts = false,
                    onSelectDate = {},
                    onSelectExercise = { _, _ -> },
                    onAddExerciseToDate = { _, _ -> },
                    onCreateAndAddExercise = { _, _, _, _ -> },
                    onCreateExerciseOnly = { _, _, _, _ -> },
                    onApplyTemplate = { _, _, _ -> },
                    onSaveTemplate = { _, _, _, _ -> },
                    onSaveDateAsTemplate = { _, _, _ -> },
                    onDeleteTemplate = {},
                    onLogSet = { _, _, _, _, _, _, _, _, _ -> },
                    onUpdateSet = {},
                    onDeleteSetWithUndo = {},
                    onOpenExerciseStats = {},
                    onFinishWorkout = { _, _ -> },
                )
            }
        }

        // Template target rep range is prominently displayed
        composeRule.onNodeWithText("4 × 8–10").assertIsDisplayed()

        // Press and hold the logged set row -> contextual options sheet opens
        composeRule.onNodeWithText("80 kg × 8").performTouchInput { longClick() }
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Copy to Inputs").assertIsDisplayed()
        composeRule.onNodeWithText("Edit Set").assertIsDisplayed()
        composeRule.onNodeWithText("Delete Set").assertIsDisplayed()
    }

    @Test
    fun `holding and sliding a queue pill horizontally reorders the exercise strip, while holding and lifting opens options`() {
        val today = LocalDate.of(2026, 12, 23)
        val ex1 = ExerciseEntity(1, "Bench", "Chest", ExerciseType.WEIGHT_REPS)
        val ex2 = ExerciseEntity(2, "Row", "Back", ExerciseType.WEIGHT_REPS)
        val ex3 = ExerciseEntity(3, "Press", "Shoulders", ExerciseType.WEIGHT_REPS)
        var lastMove: Pair<Long, Long>? = null
        var selectCalls = 0

        composeRule.setContent {
            RepsTheme {
                LogScreen(
                    today = today,
                    selectedDate = today,
                    exercises = listOf(ex1, ex2, ex3),
                    allSets = emptyList(),
                    templates = emptyList(),
                    queuedByDate = mapOf(
                        today.toString() to listOf(
                            QueuedExerciseSlot(1, targetSets = 3, targetReps = 8, targetRepsMax = 10),
                            QueuedExerciseSlot(2, targetSets = 3, targetReps = 10, targetRepsMax = 12),
                            QueuedExerciseSlot(3, targetSets = 3, targetReps = 8, targetRepsMax = 10),
                        ),
                    ),
                    activeExerciseIdByDate = mapOf(today.toString() to 1L),
                    guidedSessionsEnabled = true,
                    hcWriteBackEnabled = false,
                    hasWriteExercisePermission = false,
                    isSyncingWorkouts = false,
                    onSelectDate = {},
                    onSelectExercise = { _, _ -> selectCalls++ },
                    onAddExerciseToDate = { _, _ -> },
                    onCreateAndAddExercise = { _, _, _, _ -> },
                    onCreateExerciseOnly = { _, _, _, _ -> },
                    onApplyTemplate = { _, _, _ -> },
                    onSaveTemplate = { _, _, _, _ -> },
                    onSaveDateAsTemplate = { _, _, _ -> },
                    onDeleteTemplate = {},
                    onReorderExerciseInDateByIds = { _, fromId, toId -> lastMove = fromId to toId },
                    onLogSet = { _, _, _, _, _, _, _, _, _ -> },
                    onUpdateSet = {},
                    onDeleteSetWithUndo = {},
                    onOpenExerciseStats = {},
                    onFinishWorkout = { _, _ -> },
                )
            }
        }

        // 1. Long-press and lift without sliding -> opens contextual menu WITHOUT firing tap selection
        composeRule.onAllNodesWithText("Row").onFirst().performTouchInput { longClick() }
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Replace Exercise").assertIsDisplayed()
        composeRule.onNodeWithText("Remove from Day").assertIsDisplayed()
        assertEquals("Long-press menu must NOT double-fire onSelectExercise", 0, selectCalls)
        composeRule.onNodeWithText("Remove from Day").performClick()
        composeRule.waitForIdle()

        // 2. Long-press and slide "Bench" pill right across "Row" -> reorders WITHOUT firing tap selection
        composeRule.onAllNodesWithText("Bench").onFirst().performTouchInput {
            down(center)
            advanceEventTime(viewConfiguration.longPressTimeoutMillis + 100L)
            repeat(15) {
                advanceEventTime(16L)
                moveBy(Offset(30f, 0f))
            }
            advanceEventTime(16L)
            up()
        }
        composeRule.waitForIdle()
        assertNotNull("Expected horizontal long-press drag to trigger queue reorder", lastMove)
        assertEquals(1L, lastMove!!.first)
        assertEquals("Long-press drag release must NOT double-fire onSelectExercise", 0, selectCalls)

        // 3. Normal quick tap DOES fire onSelectExercise
        composeRule.onAllNodesWithText("Press").onFirst().performClick()
        composeRule.waitForIdle()
        assertEquals(1, selectCalls)
    }

    @Test
    fun `DayQueueLogic reorderByIds preserves unrendered ids and moves active slot cleanly`() {
        val slots = listOf(
            QueuedExerciseSlot(10, 4, 8, 10),
            QueuedExerciseSlot(20, 3, 10, 12),
            QueuedExerciseSlot(30, 3, 8, 10),
        )
        val reordered = DayQueueLogic.reorderByIds(
            queuedSlots = slots,
            loggedExerciseOrder = emptyList(),
            fromExerciseId = 10L,
            toExerciseId = 30L,
            currentActiveId = 10L,
        )
        assertEquals(listOf(20L, 30L, 10L), reordered.queue.map { it.exerciseId })
        assertEquals(10L, reordered.activeExerciseId)
    }

    @Test
    fun `exercise library supports archive, unarchive, guarded deleteUnused, and atomic undoable set removal`() = runBlocking {
        val exUsed = repository.createExercise("Incline Bench", "Chest", ExerciseType.WEIGHT_REPS)
        val exUnused = repository.createExercise("Cable Fly", "Chest", ExerciseType.WEIGHT_REPS)

        val logged = repository.logSet(
            date = "2026-12-23",
            exerciseId = exUsed.id,
            weightKg = 30.0,
            reps = 10,
            distance = null,
            distanceUnit = null,
            durationSec = null,
            comment = "controlled",
        )
        assertNotNull(logged)

        // Used exercise cannot be deleted while sets exist
        val deleteUsedErr = runCatching { repository.deleteUnusedExercise(exUsed.id) }.exceptionOrNull()
        assertTrue(deleteUsedErr is IllegalArgumentException)

        // Unused exercise deletes cleanly
        val deletedUnused = repository.deleteUnusedExercise(exUnused.id)
        assertEquals(exUnused.id, deletedUnused.id)
        assertTrue(repository.observeAllExercises().first().none { it.id == exUnused.id })

        // Archive hides from observeExercises() but keeps in observeAllExercises()
        repository.setExerciseArchived(exUsed.id, true)
        assertTrue(repository.observeExercises().first().none { it.id == exUsed.id })
        assertTrue(repository.observeAllExercises().first().any { it.id == exUsed.id && it.isArchived })
        repository.setExerciseArchived(exUsed.id, false)
        assertTrue(repository.observeExercises().first().any { it.id == exUsed.id })

        // Atomic remove + restore sets for a date
        val removed = repository.deleteSetsForDateAndExercise("2026-12-23", exUsed.id)
        assertEquals(1, removed.size)
        assertEquals(0, repository.observeAllSetsWithExercise().first().size)
        repository.restoreSets(removed)
        assertEquals(1, repository.observeAllSetsWithExercise().first().size)
    }

    @Test
    fun `saveTemplate rejects duplicate names, reorderTemplates persists order, and duplicateTemplate copies items`() = runBlocking {
        val ex1 = repository.createExercise("Bench Press", "Chest", ExerciseType.WEIGHT_REPS)
        val ex2 = repository.createExercise("Row", "Back", ExerciseType.WEIGHT_REPS)

        val t1Id = repository.saveTemplate(
            id = 0L,
            name = "Upper A",
            accentColorHex = "#F5A623",
            exercises = listOf(TemplateExerciseEntity(templateId = 0, exerciseId = ex1.id, sortOrder = 0, targetSets = 4, targetReps = 8, targetRepsMax = 10)),
        )
        val t2Id = repository.saveTemplate(
            id = 0L,
            name = "Upper B",
            accentColorHex = "#38BDF8",
            exercises = listOf(TemplateExerciseEntity(templateId = 0, exerciseId = ex2.id, sortOrder = 0, targetSets = 3, targetReps = 10, targetRepsMax = 12)),
        )

        // Duplicate name rejected (case-insensitive)
        val dupErr = runCatching {
            repository.saveTemplate(id = 0L, name = "upper a", accentColorHex = "#F5A623", exercises = emptyList())
        }.exceptionOrNull()
        assertTrue(dupErr is IllegalArgumentException)

        // Reorder persists new sortOrder
        repository.reorderTemplates(listOf(t2Id, t1Id))
        val reordered = repository.observeTemplates().first()
        assertEquals(listOf(t2Id, t1Id), reordered.map { it.template.id })

        // Duplicate creates "(Copy)" with identical items
        val copyId = repository.duplicateTemplate(t1Id)
        val all = repository.observeTemplates().first()
        val copy = all.first { it.template.id == copyId }
        assertEquals("Upper A (Copy)", copy.template.name)
        assertEquals(1, copy.items.size)
        assertEquals(10, copy.items[0].templateExercise.targetRepsMax)
    }

    @Test
    fun `blank webhook URL short-circuits neutrally instead of failing with sync error`() = runBlocking {
        syncPrefs.setWebhookConfig("", "")
        val workoutResult = repository.syncWorkoutsWebhook()
        assertTrue(workoutResult.succeeded)
        assertTrue(workoutResult.message.contains("Saved locally", ignoreCase = true))

        repository.saveBodyMetricLocal(BodyMetricEntity(date = "2026-12-23", weightKg = 76.0))
        val bodyResult = repository.syncBodyMetricByDate("2026-12-23")
        assertTrue(bodyResult.succeeded)
        assertTrue(bodyResult.message.contains("Saved locally", ignoreCase = true))
    }

    @Test
    fun `detectRegression expires stale alerts after 30 days and requires meaningful drop, while cardio gets PR flags`() {
        val today = LocalDate.of(2026, 12, 23)
        val squat = ExerciseEntity(1, "Barbell Squat", "Legs", ExerciseType.WEIGHT_REPS)
        val run = ExerciseEntity(2, "Running", "Cardio", ExerciseType.DISTANCE_TIME)

        // Stale drop from 45 days ago should NOT alert today
        val staleSets = listOf(
            WorkoutSetEntity(1, today.minusDays(60).toString(), 1, 1, 100.0, 5),
            WorkoutSetEntity(2, today.minusDays(52).toString(), 1, 1, 90.0, 5),
            WorkoutSetEntity(3, today.minusDays(45).toString(), 1, 1, 85.0, 5),
        )
        assertNull(WorkoutAnalytics.detectRegression(squat, staleSets, referenceToday = today))

        // Tiny <2% / <1kg fluctuation should NOT alert
        val tinyDropSets = listOf(
            WorkoutSetEntity(1, today.minusDays(14).toString(), 1, 1, 100.0, 5),
            WorkoutSetEntity(2, today.minusDays(7).toString(), 1, 1, 99.5, 5),
            WorkoutSetEntity(3, today.minusDays(1).toString(), 1, 1, 99.5, 5),
        )
        assertNull(WorkoutAnalytics.detectRegression(squat, tinyDropSets, referenceToday = today))

        // Real 2-session recent drop >= 2% DOES alert
        val realDropSets = listOf(
            WorkoutSetEntity(1, today.minusDays(14).toString(), 1, 1, 100.0, 5),
            WorkoutSetEntity(2, today.minusDays(7).toString(), 1, 1, 95.0, 5),
            WorkoutSetEntity(3, today.minusDays(1).toString(), 1, 1, 90.0, 5),
        )
        assertNotNull(WorkoutAnalytics.detectRegression(squat, realDropSets, referenceToday = today))

        // Cardio distance / duration PRs are flagged
        val cardioSets = listOf(
            WorkoutSetEntity(1, "2026-12-20", run.id, 1, distance = 3.0, distanceUnit = "km", durationSec = 900),
            WorkoutSetEntity(2, "2026-12-22", run.id, 1, distance = 5.0, distanceUnit = "km", durationSec = 1500),
        )
        val flagged = WorkoutAnalytics.recalculatePrFlags(cardioSets)
        assertTrue(flagged[1].isWeightPr) // Distance PR
        assertTrue(flagged[1].isRepPr)    // Duration PR
    }

    @Test
    fun `CSV Format Guide tabs switch cleanly and only show Import on wired tabs`() {
        composeRule.setContent {
            RepsTheme {
                CsvFormatGuideSheetContent(
                    initialTab = CsvFormatTab.TEMPLATES,
                    importableTabs = setOf(CsvFormatTab.TEMPLATES),
                    onImportTab = {},
                )
            }
        }
        composeRule.onNodeWithText("CSV Format Guide").assertIsDisplayed()
        composeRule.onNodeWithText("Template, Exercise").assertIsDisplayed()
        composeRule.onNodeWithText("Copy Sample CSV").assertIsDisplayed()
        composeRule.onNodeWithText("Import").assertIsDisplayed()

        composeRule.onNodeWithText("Body & Sleep").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Date (plus Weight/Waist/Sleep, OR FitNotes Measurement + Value)").assertIsDisplayed()
        composeRule.onNodeWithText("Import").assertDoesNotExist()
    }

    @Test
    fun `5-item vertical drag moves exactly one slot without skipping neighbors`() {
        val exercises = (1L..5L).map { id ->
            ExerciseEntity(id, "Exercise $id", "Chest", ExerciseType.WEIGHT_REPS)
        }
        val initialTemplate = TemplateWithExercises(
            template = TemplateEntity(1, "Push Full", "#F5A623", 0, null),
            items = exercises.mapIndexed { idx, ex ->
                TemplateExerciseWithDetail(
                    TemplateExerciseEntity(idx.toLong() + 1L, 1, ex.id, idx, 3, 8, 12),
                    ex,
                )
            },
        )
        var savedOrder: List<Long> = emptyList()

        composeRule.setContent {
            RepsTheme {
                TemplateBuilderSheetContent(
                    existing = initialTemplate,
                    exercises = exercises,
                    onSave = { _, _, _, items -> savedOrder = items.map { it.exerciseId } },
                    onDismiss = {},
                    onCreateExercise = { _, _, _, _ -> },
                )
            }
        }

        // Measure the exact vertical center-to-center distance between item 1 and item 2, then drag by 1 slot.
        val bounds1 = composeRule.onNodeWithContentDescription("Drag to reorder Exercise 1").fetchSemanticsNode().boundsInRoot
        val bounds2 = composeRule.onNodeWithContentDescription("Drag to reorder Exercise 2").fetchSemanticsNode().boundsInRoot
        val oneSlotPx = bounds2.center.y - bounds1.center.y
        val stepPx = oneSlotPx / 12f

        composeRule.onNodeWithContentDescription("Drag to reorder Exercise 1")
            .performTouchInput {
                down(center)
                repeat(12) {
                    advanceEventTime(16L)
                    moveBy(Offset(0f, stepPx))
                }
                advanceEventTime(16L)
                up()
            }
        composeRule.waitForIdle()

        composeRule.onNodeWithText("Save Template").performClick()
        composeRule.waitForIdle()

        assertEquals(
            "Dragging down by 1 card must move Exercise 1 strictly to index 1 without skipping neighbors",
            listOf(2L, 1L, 3L, 4L, 5L),
            savedOrder,
        )
    }

    @Test
    fun `wrapped TemplateBuilderModalSheet never dismisses when dragging downward inside the sheet`() {
        val exercises = (1L..5L).map { id ->
            ExerciseEntity(id, "Exercise $id", "Back", ExerciseType.WEIGHT_REPS)
        }
        val initialTemplate = TemplateWithExercises(
            template = TemplateEntity(1, "Pull Day", "#38BDF8", 0, null),
            items = exercises.mapIndexed { idx, ex ->
                TemplateExerciseWithDetail(
                    TemplateExerciseEntity(idx.toLong() + 1L, 1, ex.id, idx, 3, 8, 12),
                    ex,
                )
            },
        )
        var dismissed = false

        composeRule.setContent {
            RepsTheme {
                TemplateBuilderModalSheet(
                    existing = initialTemplate,
                    exercises = exercises,
                    onDismiss = { dismissed = true },
                    onCreateExercise = { _, _, _, _ -> },
                    onSave = { _, _, _, _ -> },
                )
            }
        }
        composeRule.waitForIdle()

        // Swipe downward aggressively inside the real ModalBottomSheet wrapper (previously dismissed the sheet!)
        composeRule.onNodeWithText("Exercise 1").performTouchInput {
            down(center)
            repeat(20) {
                advanceEventTime(16L)
                moveBy(Offset(0f, 32f))
            }
            advanceEventTime(16L)
            up()
        }
        composeRule.waitForIdle()

        assertTrue("Edit Template modal sheet must stay open on downward drag/scroll", !dismissed)
        composeRule.onNodeWithText("Edit Template").assertIsDisplayed()
    }

    @Test
    fun `5-item horizontal queue drag moves strictly one slot without skipping neighbors`() {
        val today = LocalDate.of(2026, 12, 30)
        val exercises = (1L..5L).map { id ->
            ExerciseEntity(id, "Ex$id", "Chest", ExerciseType.WEIGHT_REPS)
        }
        var currentQueue = exercises.map { QueuedExerciseSlot(it.id, 3, 8, 10) }

        composeRule.setContent {
            val queueState = androidx.compose.runtime.remember {
                androidx.compose.runtime.mutableStateOf(currentQueue)
            }
            RepsTheme {
                LogScreen(
                    today = today,
                    selectedDate = today,
                    exercises = exercises,
                    allSets = emptyList(),
                    templates = emptyList(),
                    queuedByDate = mapOf(today.toString() to queueState.value),
                    activeExerciseIdByDate = mapOf(today.toString() to 1L),
                    guidedSessionsEnabled = true,
                    hcWriteBackEnabled = false,
                    hasWriteExercisePermission = false,
                    isSyncingWorkouts = false,
                    onSelectDate = {},
                    onSelectExercise = { _, _ -> },
                    onAddExerciseToDate = { _, _ -> },
                    onCreateAndAddExercise = { _, _, _, _ -> },
                    onCreateExerciseOnly = { _, _, _, _ -> },
                    onApplyTemplate = { _, _, _ -> },
                    onSaveTemplate = { _, _, _, _ -> },
                    onSaveDateAsTemplate = { _, _, _ -> },
                    onDeleteTemplate = {},
                    onReorderExerciseInDateByIds = { _, fromId, toId ->
                        val res = DayQueueLogic.reorderByIds(queueState.value, emptyList(), fromId, toId, 1L)
                        queueState.value = res.queue
                        currentQueue = res.queue
                    },
                    onLogSet = { _, _, _, _, _, _, _, _, _ -> },
                    onUpdateSet = {},
                    onDeleteSetWithUndo = {},
                    onOpenExerciseStats = {},
                    onFinishWorkout = { _, _ -> },
                )
            }
        }
        composeRule.waitForIdle()

        val bounds1 = composeRule.onAllNodesWithText("Ex1").onFirst().fetchSemanticsNode().boundsInRoot
        val bounds2 = composeRule.onAllNodesWithText("Ex2").onFirst().fetchSemanticsNode().boundsInRoot
        val onePillPx = bounds2.center.x - bounds1.center.x
        val stepPx = onePillPx / 10f

        composeRule.onAllNodesWithText("Ex1").onFirst().performTouchInput {
            down(center)
            advanceEventTime(viewConfiguration.longPressTimeoutMillis + 80L)
            repeat(10) {
                advanceEventTime(16L)
                moveBy(Offset(stepPx, 0f))
            }
            advanceEventTime(16L)
            up()
        }
        composeRule.waitForIdle()

        assertEquals(
            "Dragging right by 1 pill width must move Ex1 strictly to index 1 without skipping neighbors",
            listOf(2L, 1L, 3L, 4L, 5L),
            currentQueue.map { it.exerciseId },
        )
    }

    @Test
    fun `LogScreen displays same-day set timestamps, hides legacy bogus times, shows rep ranges, and copies workout text from menu`() {
        val today = LocalDate.of(2026, 12, 30)
        val dateKey = today.toString()
        val ex1 = ExerciseEntity(1, "Bench Press", "Chest", ExerciseType.WEIGHT_REPS)
        val realTs = WorkoutTimeAndText.combineDateAndMinutesToEpochMs(dateKey, 19 * 60 + 8)
        val setReal = WorkoutSetEntity(
            id = 10,
            date = dateKey,
            exerciseId = 1,
            setOrder = 1,
            weightKg = 80.0,
            reps = 8,
            timestamp = realTs,
        )
        val setLegacy = WorkoutSetEntity(
            id = 11,
            date = dateKey,
            exerciseId = 1,
            setOrder = 2,
            weightKg = 82.5,
            reps = 6,
            timestamp = 0L,
        )
        var lastMessage: String? = null

        composeRule.setContent {
            RepsTheme {
                LogScreen(
                    today = today,
                    selectedDate = today,
                    exercises = listOf(ex1),
                    allSets = listOf(
                        WorkoutSetWithExercise(setReal, ex1),
                        WorkoutSetWithExercise(setLegacy, ex1),
                    ),
                    templates = emptyList(),
                    queuedByDate = mapOf(
                        dateKey to listOf(
                            QueuedExerciseSlot(1, targetSets = 4, targetReps = 8, targetRepsMax = 10),
                        ),
                    ),
                    activeExerciseIdByDate = mapOf(dateKey to 1L),
                    activeTemplateNameByDate = mapOf(dateKey to "Upper A"),
                    guidedSessionsEnabled = true,
                    hcWriteBackEnabled = false,
                    hasWriteExercisePermission = false,
                    isSyncingWorkouts = false,
                    onSelectDate = {},
                    onSelectExercise = { _, _ -> },
                    onAddExerciseToDate = { _, _ -> },
                    onCreateAndAddExercise = { _, _, _, _ -> },
                    onCreateExerciseOnly = { _, _, _, _ -> },
                    onApplyTemplate = { _, _, _ -> },
                    onSaveTemplate = { _, _, _, _ -> },
                    onSaveDateAsTemplate = { _, _, _ -> },
                    onDeleteTemplate = {},
                    onLogSet = { _, _, _, _, _, _, _, _, _ -> },
                    onUpdateSet = {},
                    onDeleteSetWithUndo = {},
                    onOpenExerciseStats = {},
                    onShowMessage = { lastMessage = it },
                    onFinishWorkout = { _, _ -> },
                )
            }
        }

        // Unmistakable rep range indicators across header, Reps label, and Sets card header
        composeRule.onNodeWithText("4 × 8–10").assertIsDisplayed()
        composeRule.onNodeWithText("Reps (8–10)").assertIsDisplayed()
        composeRule.onNodeWithText("Sets (2/4) · 8–10 reps").assertIsDisplayed()
        // Same-day set timestamp visible; legacy 0L set has no bogus time
        composeRule.onNodeWithText("19:08").assertIsDisplayed()

        // Open 3-dots Exercise options -> tap "Copy Day's Workout" -> populates Android clipboard cleanly
        composeRule.onNodeWithContentDescription("Exercise options").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Copy Day's Workout").performClick()
        composeRule.waitForIdle()

        assertEquals("Copied workout to clipboard", lastMessage)
        val cm = app.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        val copied = cm.primaryClip?.getItemAt(0)?.text?.toString().orEmpty()
        assertTrue(copied.contains("Upper A"))
        assertTrue(copied.contains("Bench Press (Chest)"))
        assertTrue(copied.contains("80 kg × 8 (19:08)"))
        assertTrue(copied.contains("82.5 kg × 6"))
    }

    @Test
    fun `EditSetDialogContent edits set logged clock time into same-day epoch timestamp`() {
        val dateKey = "2026-12-30"
        val initialTs = WorkoutTimeAndText.combineDateAndMinutesToEpochMs(dateKey, 19 * 60 + 8)
        val set = WorkoutSetEntity(
            id = 42,
            date = dateKey,
            exerciseId = 1,
            setOrder = 1,
            weightKg = 80.0,
            reps = 8,
            timestamp = initialTs,
        )
        var savedSet: WorkoutSetEntity? = null

        composeRule.setContent {
            RepsTheme {
                EditSetDialogContent(
                    set = set,
                    exerciseType = ExerciseType.WEIGHT_REPS,
                    onDismiss = {},
                    onSave = { savedSet = it },
                    onDelete = {},
                )
            }
        }

        composeRule.onNode(hasSetTextAction() and hasText("19:08")).performTextReplacement("18:45")
        composeRule.onNodeWithText("Save").performClick()
        composeRule.waitForIdle()

        assertNotNull(savedSet)
        assertEquals(
            "18:45",
            WorkoutTimeAndText.formatSameDayClockTime(dateKey, savedSet!!.timestamp),
        )
    }
}
