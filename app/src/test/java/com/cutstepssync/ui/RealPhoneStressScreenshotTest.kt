package com.cutstepssync.ui

import android.app.Application
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.cutstepssync.HealthConnectStatus
import com.cutstepssync.PersistedSyncState
import com.cutstepssync.SdkAvailability
import com.cutstepssync.data.db.BodyMetricEntity
import com.cutstepssync.data.db.ExerciseEntity
import com.cutstepssync.data.db.ExerciseType
import com.cutstepssync.data.db.TemplateEntity
import com.cutstepssync.data.db.TemplateExerciseEntity
import com.cutstepssync.data.db.TemplateExerciseWithDetail
import com.cutstepssync.data.db.TemplateWithExercises
import com.cutstepssync.data.db.WorkoutSetEntity
import com.cutstepssync.data.db.WorkoutSetWithExercise
import com.cutstepssync.data.sync.WriteBackPermissionStatus
import com.cutstepssync.domain.analytics.WorkoutAnalytics
import com.cutstepssync.ui.screens.BodySyncScreen
import com.cutstepssync.ui.screens.CalendarScreen
import com.cutstepssync.ui.screens.DataBackupScreen
import com.cutstepssync.ui.screens.ExerciseHistorySheetContent
import com.cutstepssync.ui.screens.ExerciseStatsScreen
import com.cutstepssync.ui.screens.LogScreen
import com.cutstepssync.ui.screens.SleepTrackerScreen
import com.cutstepssync.ui.screens.StatsOverviewScreen
import com.cutstepssync.ui.screens.StatsTabSegment
import com.cutstepssync.ui.screens.TemplateBuilderSheetContent
import com.cutstepssync.ui.screens.TemplatesSheetContent
import com.cutstepssync.ui.theme.RepsColors
import com.cutstepssync.ui.theme.RepsIcons
import com.cutstepssync.ui.theme.RepsTheme
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.LocalDate
import kotlin.math.sin

/**
 * Real-phone stress screenshot suite targeting the exact blind spots that 14-day fontScale=1.0
 * fixtures miss: OxygenOS fontScale=1.25 on a narrower 384dp viewport, 18-month multi-year
 * FitNotes logs (80 weeks / 200+ weigh-ins), 3-digit lifts (122.5 kg x 12), narrow 0.4 kg cuts,
 * single-point weigh-ins, and past-day Log headers showing both Today + Finish simultaneously.
 */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(
    sdk = [35],
    qualifiers = "w384dp-h844dp-480dpi",
    application = Application::class,
)
class RealPhoneStressScreenshotTest {

    @get:Rule
    val composeRule = createComposeRule()

    private val today = LocalDate.of(2026, 12, 23)

    private val heavyExercises = listOf(
        ExerciseEntity(1, "Barbell Back Squat (High Bar)", "Legs", ExerciseType.WEIGHT_REPS, notes = "Brace hard, break knees and hips together"),
        ExerciseEntity(2, "Romanian Deadlift", "Legs", ExerciseType.WEIGHT_REPS),
        ExerciseEntity(3, "Overhead Dumbbell Press", "Shoulders", ExerciseType.WEIGHT_REPS),
        ExerciseEntity(4, "Lat Pulldown", "Back", ExerciseType.WEIGHT_REPS),
    )

    private val syncState = PersistedSyncState(
        lastSyncTimestampMs = 1798041600000L,
        lastSyncResponse = "HTTP 200",
        lastSyncSucceeded = true,
        lastTodayDate = "2026-12-23",
        lastTodaySteps = 12450L,
        lastYesterdayDate = "2026-12-22",
        lastYesterdaySteps = 10890L,
        lastWorkoutsSyncTimestampMs = 1798041000000L,
        lastWorkoutsSyncResponse = "HTTP 200",
        lastWorkoutsSyncSucceeded = true,
        lastBodySyncTimestampMs = 1798039200000L,
        lastBodySyncResponse = "HTTP 200",
        lastBodySyncSucceeded = true,
        healthConnectWriteBackEnabled = true,
        sleepFallAsleepOffsetMinutes = 10,
        sleepTargetHours = 7.5,
        barbellWeightKg = 20.0,
    )

    private val hcOk = HealthConnectStatus(
        availability = SdkAvailability.AVAILABLE,
        hasReadSteps = true,
        hasBackgroundRead = true,
        backgroundReadSupported = true,
    )

    @Test
    fun stress01_bodyNarrowCutAndLog_125x() {
        val narrowMetrics = listOf(
            BodyMetricEntity("2026-12-10", 76.5, 82.4, 7.2, sleepStartMinutes = 1420, sleepEndMinutes = 412, sleepSource = "AUTO"),
            BodyMetricEntity("2026-12-12", 76.4, 82.3, 7.6, sleepStartMinutes = 1410, sleepEndMinutes = 426, sleepSource = "AUTO"),
            BodyMetricEntity("2026-12-14", 76.3, 82.3, 7.1, sleepStartMinutes = 1430, sleepEndMinutes = 416, sleepSource = "AUTO"),
            BodyMetricEntity("2026-12-16", 76.2, 82.2, 7.8, sleepStartMinutes = 1405, sleepEndMinutes = 433, sleepSource = "MANUAL"),
            BodyMetricEntity("2026-12-18", 76.4, 82.2, 7.4, sleepStartMinutes = 1425, sleepEndMinutes = 429, sleepSource = "AUTO"),
            BodyMetricEntity("2026-12-20", 76.2, 82.1, 7.9, sleepStartMinutes = 1400, sleepEndMinutes = 434, sleepSource = "AUTO"),
            BodyMetricEntity("2026-12-22", 76.1, 82.1, 7.5, sleepStartMinutes = 1415, sleepEndMinutes = 425, sleepSource = "AUTO"),
            BodyMetricEntity("2026-12-23", 76.1, 82.0, 7.4, sleepStartMinutes = 1420, sleepEndMinutes = 424, sleepSource = "AUTO"),
        )
        composeRule.setContent {
            ScaledShell(fontScale = 1.25f, selectedTab = 3) {
                BodySyncScreen(
                    today = today,
                    bodyMetrics = narrowMetrics,
                    hasUsageAccess = true,
                    hcStatus = hcOk,
                    hcWriteStatus = WriteBackPermissionStatus(true, true),
                    persistedSyncState = syncState,
                    todaySteps = 12450L,
                    yesterdaySteps = 10890L,
                    todayStepsDate = "2026-12-23",
                    yesterdayStepsDate = "2026-12-22",
                    isSyncingSteps = false,
                    isSyncingWorkouts = false,
                    isSavingBody = false,
                    onSaveBodyMetric = { _, _ -> },
                    onOpenSleepTracker = {},
                    onOpenDataBackup = {},
                    onEnableUsageAccess = {},
                    onGrantStepPermissions = {},
                    onOpenHealthConnectPlayStore = {},
                    onSyncStepsNow = {},
                    onSyncWorkoutsNow = {},
                    onToggleWriteBack = {},
                )
            }
        }
        composeRule.onRoot().captureRoboImage("build/outputs/roborazzi/stress01_body_narrow_cut_125x.png")
    }

    @Test
    fun stress02_body18MonthDenseAll_125x() {
        val start = LocalDate.of(2025, 6, 23)
        val denseMetrics = (0..548 step 2).map { offset ->
            val d = start.plusDays(offset.toLong())
            val w = 84.5 - (offset / 548.0) * 8.3 + sin(offset / 9.0) * 0.6
            BodyMetricEntity(
                date = d.toString(),
                weightKg = (w * 10).toInt() / 10.0,
                waistCm = ((88.0 - (offset / 548.0) * 5.8) * 10).toInt() / 10.0,
                sleepHours = 7.4,
                sleepStartMinutes = 1420,
                sleepEndMinutes = 425,
                sleepSource = "AUTO",
            )
        }
        composeRule.setContent {
            ScaledShell(fontScale = 1.25f, selectedTab = 3) {
                BodySyncScreen(
                    today = today,
                    bodyMetrics = denseMetrics,
                    hasUsageAccess = true,
                    hcStatus = hcOk,
                    hcWriteStatus = WriteBackPermissionStatus(true, true),
                    persistedSyncState = syncState,
                    todaySteps = 12450L,
                    yesterdaySteps = 10890L,
                    todayStepsDate = "2026-12-23",
                    yesterdayStepsDate = "2026-12-22",
                    isSyncingSteps = false,
                    isSyncingWorkouts = false,
                    isSavingBody = false,
                    onSaveBodyMetric = { _, _ -> },
                    onOpenSleepTracker = {},
                    onOpenDataBackup = {},
                    onEnableUsageAccess = {},
                    onGrantStepPermissions = {},
                    onOpenHealthConnectPlayStore = {},
                    onSyncStepsNow = {},
                    onSyncWorkoutsNow = {},
                    onToggleWriteBack = {},
                )
            }
        }
        composeRule.onNodeWithText("All").performClick()
        composeRule.waitForIdle()
        composeRule.onRoot().captureRoboImage("build/outputs/roborazzi/stress02_body_18m_dense_all_125x.png")
    }

    @Test
    fun stress03_bodySinglePoint_125x() {
        val singleMetric = listOf(BodyMetricEntity("2026-12-23", 76.2, 82.2, 7.4, sleepStartMinutes = 1420, sleepEndMinutes = 425, sleepSource = "AUTO"))
        composeRule.setContent {
            ScaledShell(fontScale = 1.25f, selectedTab = 3) {
                BodySyncScreen(
                    today = today,
                    bodyMetrics = singleMetric,
                    hasUsageAccess = true,
                    hcStatus = hcOk,
                    hcWriteStatus = WriteBackPermissionStatus(true, true),
                    persistedSyncState = syncState,
                    todaySteps = 6840L,
                    yesterdaySteps = 9412L,
                    todayStepsDate = "2026-12-23",
                    yesterdayStepsDate = "2026-12-22",
                    isSyncingSteps = false,
                    isSyncingWorkouts = false,
                    isSavingBody = false,
                    onSaveBodyMetric = { _, _ -> },
                    onOpenSleepTracker = {},
                    onOpenDataBackup = {},
                    onEnableUsageAccess = {},
                    onGrantStepPermissions = {},
                    onOpenHealthConnectPlayStore = {},
                    onSyncStepsNow = {},
                    onSyncWorkoutsNow = {},
                    onToggleWriteBack = {},
                )
            }
        }
        composeRule.onRoot().captureRoboImage("build/outputs/roborazzi/stress03_body_single_point_125x.png")
    }

    @Test
    fun stress04_logPastDay3DigitSets_125x() {
        val yesterday = today.minusDays(1)
        val sets = buildHeavyMultiYearSets()
        val queue = mapOf(
            yesterday.toString() to listOf(
                QueuedExerciseSlot(1, targetSets = 10, targetReps = 8, targetRepsMax = 12),
                QueuedExerciseSlot(2, targetSets = 3, targetReps = 8, targetRepsMax = 10),
                QueuedExerciseSlot(3, targetSets = 3, targetReps = 10, targetRepsMax = 12),
            ),
        )
        composeRule.setContent {
            ScaledShell(fontScale = 1.25f, selectedTab = 0) {
                LogScreen(
                    today = today,
                    selectedDate = yesterday,
                    exercises = heavyExercises,
                    allSets = sets,
                    templates = emptyList(),
                    queuedByDate = queue,
                    activeExerciseIdByDate = mapOf(yesterday.toString() to 1L),
                    hcWriteBackEnabled = true,
                    hasWriteExercisePermission = true,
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
        composeRule.onRoot().performTouchInput {
            swipeUp(startY = bottom * 0.72f, endY = bottom * 0.28f)
        }
        composeRule.waitForIdle()
        composeRule.onRoot().captureRoboImage("build/outputs/roborazzi/stress04_log_past_day_3digit_125x.png")
    }

    @Test
    fun stress05_historySheet3Digit_125x() {
        val sets = buildHeavyMultiYearSets().filter { it.exercise.id == 1L }.map { it.set }
        composeRule.setContent {
            ScaledBox(fontScale = 1.25f) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(RepsColors.Surface)
                        .padding(top = 16.dp),
                ) {
                    ExerciseHistorySheetContent(
                        exercise = heavyExercises[0],
                        allSetsForExercise = sets,
                        excludeDate = today.toString(),
                        onEditNotes = {},
                        onCopySetToInput = {},
                        onOpenFullStats = {},
                    )
                }
            }
        }
        composeRule.onRoot().captureRoboImage("build/outputs/roborazzi/stress05_history_sheet_3digit_125x.png")
    }

    @Test
    fun stress06_statsOverview80WeeksAll_125x() {
        val sets = buildHeavyMultiYearSets()
        composeRule.setContent {
            ScaledShell(fontScale = 1.25f, selectedTab = 2) {
                StatsOverviewScreen(
                    today = today,
                    exercises = heavyExercises,
                    allSets = sets,
                    onOpenExercise = {},
                    initialSegment = StatsTabSegment.OVERVIEW,
                )
            }
        }
        composeRule.onNodeWithText("All").performClick()
        composeRule.waitForIdle()
        composeRule.onRoot().captureRoboImage("build/outputs/roborazzi/stress06_stats_overview_80w_125x.png")
    }

    @Test
    fun stress07_statsDeepDive3Digit18m_125x() {
        val sets = buildHeavyMultiYearSets()
        composeRule.setContent {
            ScaledBox(fontScale = 1.25f) {
                ExerciseStatsScreen(
                    today = today,
                    exerciseId = 1L,
                    exercises = heavyExercises,
                    allSets = sets,
                    onBack = {},
                    onSelectExercise = {},
                )
            }
        }
        composeRule.onRoot().captureRoboImage("build/outputs/roborazzi/stress07_stats_deepdive_3digit_125x.png")
    }

    @Test
    fun stress08_calendar_125x() {
        val sets = buildHeavyMultiYearSets()
        composeRule.setContent {
            ScaledShell(fontScale = 1.25f, selectedTab = 1) {
                CalendarScreen(
                    today = today,
                    allSets = sets,
                    selectedDate = today.minusDays(1),
                    onOpenInLog = {},
                )
            }
        }
        composeRule.onRoot().captureRoboImage("build/outputs/roborazzi/stress08_calendar_125x.png")
    }

    @Test
    fun stress09_sleepSettings_125x() {
        val metrics = (0 until 14).map { i ->
            val hrs = 6.8 + (i % 4) * 0.4
            val startMin = 23 * 60 + 35
            val endMin = (startMin + (hrs * 60).toInt()) % (24 * 60)
            BodyMetricEntity(
                date = today.minusDays((13 - i).toLong()).toString(),
                sleepHours = hrs,
                sleepStartMinutes = startMin,
                sleepEndMinutes = endMin,
                sleepSource = if (i % 3 == 0) "MANUAL" else "AUTO",
            )
        }
        composeRule.setContent {
            ScaledBox(fontScale = 1.25f) {
                SleepTrackerScreen(
                    today = today,
                    bodyMetrics = metrics,
                    hasUsageAccess = true,
                    fallAsleepOffsetMinutes = 10,
                    sleepTargetHours = 7.5,
                    onBack = {},
                    onEnableUsageAccess = {},
                    onSelectFallAsleepOffset = {},
                    onSelectSleepTargetHours = {},
                    onSaveManualSleep = { _, _, _, _ -> },
                )
            }
        }
        composeRule.onNodeWithText("Sleep Settings").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("15 min").performScrollTo()
        composeRule.waitForIdle()
        composeRule.onRoot().captureRoboImage("build/outputs/roborazzi/stress09_sleep_settings_125x.png")
    }

    @Test
    fun stress11_templatesSheet_125x() {
        val templates = listOf(
            TemplateWithExercises(
                template = TemplateEntity(1, "Upper Strength A", "#F5A623", 0, "2026-12-22"),
                items = listOf(
                    TemplateExerciseWithDetail(TemplateExerciseEntity(1, 1, 1, 0, 4, 6, 8), heavyExercises[0]),
                    TemplateExerciseWithDetail(TemplateExerciseEntity(2, 1, 3, 1, 3, 10, 12), heavyExercises[2]),
                ),
            ),
        )
        composeRule.setContent {
            ScaledBox(fontScale = 1.25f) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(RepsColors.Surface)
                        .padding(top = 16.dp),
                ) {
                    TemplatesSheetContent(
                        templates = templates,
                        canSaveToday = true,
                        onSelectTemplate = {},
                        onCreateNew = {},
                        onEditTemplate = {},
                        onDeleteTemplate = {},
                        onSaveTodayAsTemplate = {},
                    )
                }
            }
        }
        composeRule.onRoot().captureRoboImage("build/outputs/roborazzi/stress11_templates_sheet_125x.png")
    }

    @Test
    fun stress13_templateBuilder_125x() {
        val template = TemplateWithExercises(
            template = TemplateEntity(1, "Upper Strength A", "#F5A623", 0, "2026-12-22"),
            items = listOf(
                TemplateExerciseWithDetail(TemplateExerciseEntity(1, 1, 1, 0, 4, 6, 8), heavyExercises[0]),
                TemplateExerciseWithDetail(TemplateExerciseEntity(2, 1, 3, 1, 3, 10, 12), heavyExercises[2]),
            ),
        )
        composeRule.setContent {
            ScaledBox(fontScale = 1.25f) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(RepsColors.Surface)
                        .padding(top = 16.dp),
                ) {
                    TemplateBuilderSheetContent(
                        existing = template,
                        exercises = heavyExercises,
                        onCreateExercise = { _, _, _, _ -> },
                        onSave = { _, _, _, _ -> },
                    )
                }
            }
        }
        composeRule.onRoot().captureRoboImage("build/outputs/roborazzi/stress13_template_builder_125x.png")
    }

    @Test
    fun stress12_statsPrsAnd90d_125x() {
        val sets = buildHeavyMultiYearSets()
        composeRule.setContent {
            ScaledShell(fontScale = 1.25f, selectedTab = 2) {
                StatsOverviewScreen(
                    today = today,
                    exercises = heavyExercises,
                    allSets = sets,
                    onOpenExercise = {},
                    initialSegment = StatsTabSegment.PRS,
                )
            }
        }
        composeRule.onRoot().captureRoboImage("build/outputs/roborazzi/stress12_stats_prs_125x.png")
    }

    @Test
    fun stress10_dataSettings_125x() {
        composeRule.setContent {
            ScaledBox(fontScale = 1.25f) {
                DataBackupScreen(
                    persistedSyncState = syncState,
                    isImporting = false,
                    csvImportSummary = null,
                    sqliteImportSummary = null,
                    universalImportSummary = null,
                    onBack = {},
                    onDismissCsvImportSummary = {},
                    onDismissSqliteImportSummary = {},
                    onDismissUniversalImportSummary = {},
                    onImportSmartCsv = {},
                    onExportAllCsvZip = {},
                    onImportAllCsvZip = {},
                    onImportWorkoutsCsv = {},
                    onExportWorkoutsCsv = {},
                    onImportTemplatesCsv = {},
                    onExportTemplatesCsv = {},
                    onImportExercisesCsv = {},
                    onExportExercisesCsv = {},
                    onImportBodyCsv = {},
                    onExportBodyCsv = {},
                    onImportConfigCsv = {},
                    onExportConfigCsv = {},
                    onImportFitNotesSqlite = {},
                    onExportRawDb = {},
                    onSetBarbellWeightKg = {},
                    onSetSleepTargetHours = {},
                    onSetWebhookConfig = { _, _ -> },
                )
            }
        }
        composeRule.onRoot().captureRoboImage("build/outputs/roborazzi/stress10_data_settings_125x.png")
    }

    @Composable
    private fun ScaledBox(fontScale: Float, content: @Composable () -> Unit) {
        val current = LocalDensity.current
        CompositionLocalProvider(
            LocalDensity provides Density(density = current.density, fontScale = fontScale),
        ) {
            RepsTheme { content() }
        }
    }

    @Composable
    private fun ScaledShell(fontScale: Float, selectedTab: Int, content: @Composable () -> Unit) {
        val navItems = listOf(
            "Log" to RepsIcons.FitnessCenter,
            "Calendar" to RepsIcons.CalendarMonth,
            "Stats" to RepsIcons.QueryStats,
            "Body" to RepsIcons.MonitorWeight,
        )
        ScaledBox(fontScale = fontScale) {
            Scaffold(
                containerColor = RepsColors.Canvas,
                bottomBar = {
                    Column {
                        HorizontalDivider(color = RepsColors.Border, thickness = 1.dp)
                        NavigationBar(containerColor = RepsColors.NavBarSurface, tonalElevation = 0.dp) {
                            navItems.forEachIndexed { idx, (label, icon) ->
                                NavigationBarItem(
                                    selected = idx == selectedTab,
                                    onClick = {},
                                    icon = { Icon(icon, contentDescription = label) },
                                    label = { Text(label) },
                                    colors = NavigationBarItemDefaults.colors(
                                        selectedIconColor = RepsColors.Accent,
                                        selectedTextColor = RepsColors.Accent,
                                        indicatorColor = RepsColors.SurfaceRaised,
                                        unselectedIconColor = RepsColors.TextMuted,
                                        unselectedTextColor = RepsColors.TextMuted,
                                    ),
                                )
                            }
                        }
                    }
                },
            ) { innerPadding ->
                Box(modifier = Modifier.fillMaxWidth().padding(innerPadding)) {
                    content()
                }
            }
        }
    }

    /** Generates 80 weeks (Jun 2025 -> Dec 2026) of realistic 3-digit strength sessions + 10 sets on Dec 22. */
    private fun buildHeavyMultiYearSets(): List<WorkoutSetWithExercise> {
        val exMap = heavyExercises.associateBy { it.id }
        val start = LocalDate.of(2025, 6, 23)
        var id = 1L
        val raw = mutableListOf<WorkoutSetEntity>()

        for (week in 0 until 79) {
            val d = start.plusWeeks(week.toLong())
            if (d.isAfter(today.minusDays(2))) break
            val squatKg = 90.0 + (week / 79.0) * 30.0
            val snappedKg = ((squatKg / 2.5).toInt()) * 2.5
            raw.add(WorkoutSetEntity(id = id++, date = d.toString(), exerciseId = 1, setOrder = 1, weightKg = snappedKg, reps = 8, timestamp = id))
            raw.add(WorkoutSetEntity(id = id++, date = d.toString(), exerciseId = 1, setOrder = 2, weightKg = snappedKg + 2.5, reps = 5, timestamp = id))
            raw.add(WorkoutSetEntity(id = id++, date = d.plusDays(2).toString(), exerciseId = 3, setOrder = 1, weightKg = 25.0 + (week % 4) * 2.5, reps = 10, timestamp = id))
        }

        // Yesterday (Tue, Dec 22): 10 sets of 3-digit Barbell Back Squat + Shoulders + Back
        val yesterdayStr = today.minusDays(1).toString()
        for (order in 1..10) {
            val w = if (order >= 8) 122.5 else 115.0
            val r = if (order == 10) 12 else 8
            raw.add(
                WorkoutSetEntity(
                    id = id++,
                    date = yesterdayStr,
                    exerciseId = 1,
                    setOrder = order,
                    weightKg = w,
                    reps = r,
                    comment = if (order == 10) "hard top set, depth solid" else null,
                    timestamp = id,
                ),
            )
        }
        raw.add(WorkoutSetEntity(id = id++, date = yesterdayStr, exerciseId = 3, setOrder = 1, weightKg = 32.5, reps = 10, timestamp = id))
        raw.add(WorkoutSetEntity(id = id++, date = yesterdayStr, exerciseId = 4, setOrder = 1, weightKg = 65.0, reps = 10, timestamp = id))

        return raw.groupBy { it.exerciseId }
            .values
            .flatMap { WorkoutAnalytics.recalculatePrFlags(it) }
            .sortedWith(compareBy({ it.date }, { it.setOrder }, { it.id }))
            .map { set -> WorkoutSetWithExercise(set = set, exercise = exMap.getValue(set.exerciseId)) }
    }
}
