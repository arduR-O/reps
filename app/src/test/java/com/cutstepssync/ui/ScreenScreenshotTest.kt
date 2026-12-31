package com.cutstepssync.ui

import android.app.Application
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performScrollTo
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
import com.cutstepssync.domain.analytics.WorkoutTimeAndText
import com.cutstepssync.ui.components.ChartPoint
import com.cutstepssync.ui.components.CleanLineChart
import com.cutstepssync.ui.components.FlatCard
import com.cutstepssync.ui.components.FullscreenChartContent
import com.cutstepssync.ui.components.TabularText
import com.cutstepssync.ui.components.formatKgOneDecimal
import com.cutstepssync.ui.screens.BackupDataScreen
import com.cutstepssync.ui.screens.BodySyncScreen
import com.cutstepssync.ui.screens.CalendarScreen
import com.cutstepssync.ui.screens.CsvFormatGuideSheetContent
import com.cutstepssync.ui.screens.CsvFormatTab
import com.cutstepssync.ui.screens.ExerciseHistorySheetContent
import com.cutstepssync.ui.screens.ExerciseSearchSheetContent
import com.cutstepssync.ui.screens.ExerciseStatsScreen
import com.cutstepssync.ui.screens.FlatFilterChip
import com.cutstepssync.ui.screens.LogScreen
import com.cutstepssync.ui.screens.QuietMetricChip
import com.cutstepssync.ui.screens.SettingsScreen
import com.cutstepssync.ui.screens.SleepTrackerScreen
import com.cutstepssync.ui.screens.StatsOverviewScreen
import com.cutstepssync.ui.screens.StatsTabSegment
import com.cutstepssync.ui.screens.SyncHubScreen
import com.cutstepssync.ui.screens.TemplateBuilderSheetContent
import com.cutstepssync.ui.screens.TemplateLoadModeDialog
import com.cutstepssync.ui.screens.TemplatesSheetContent
import com.cutstepssync.ui.screens.ThemeStudioScreen
import com.cutstepssync.ui.theme.AmbientThemeBackdrop
import com.cutstepssync.ui.theme.CompanionMood
import com.cutstepssync.ui.theme.GymCompanionId
import com.cutstepssync.ui.theme.LocalAmbientBackdropActive
import com.cutstepssync.ui.theme.LocalRepsPalette
import com.cutstepssync.ui.theme.RepsColors
import com.cutstepssync.ui.theme.RepsIcons
import com.cutstepssync.ui.theme.RepsPaletteId
import com.cutstepssync.ui.theme.RepsTheme
import com.cutstepssync.ui.theme.ThemeMotionLevel
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(
    sdk = [35],
    qualifiers = "w424dp-h933dp-480dpi",
    application = Application::class,
)
class ScreenScreenshotTest {

    @get:Rule
    val composeRule = createComposeRule()

    private val today = LocalDate.of(2026, 12, 23)

    private val fixtureExercises = listOf(
        ExerciseEntity(1, "Incline Dumbbell Bench Press (30° Bench)", "Chest", ExerciseType.WEIGHT_REPS, notes = "Seat pin 3, tuck elbows 45 deg, full pause"),
        ExerciseEntity(2, "Lat Pulldown", "Back", ExerciseType.WEIGHT_REPS),
        ExerciseEntity(3, "Smith Squat", "Legs", ExerciseType.WEIGHT_REPS),
        ExerciseEntity(4, "Romanian Deadlift", "Legs", ExerciseType.WEIGHT_REPS),
        ExerciseEntity(5, "Leg Press", "Legs", ExerciseType.WEIGHT_REPS),
        ExerciseEntity(6, "Overhead Press", "Shoulders", ExerciseType.WEIGHT_REPS),
        ExerciseEntity(7, "Dumbbell Curl", "Biceps", ExerciseType.WEIGHT_REPS),
        ExerciseEntity(8, "Dumbbell Skullcrusher", "Triceps", ExerciseType.WEIGHT_REPS),
        ExerciseEntity(11, "Overhead Tricep Extension", "Triceps", ExerciseType.WEIGHT_REPS),
        ExerciseEntity(12, "Cable Tricep Pushdown", "Triceps", ExerciseType.WEIGHT_REPS),
        ExerciseEntity(9, "Running (Treadmill)", "Cardio", ExerciseType.DISTANCE_TIME),
        ExerciseEntity(10, "Push Ups", "Chest", ExerciseType.BODYWEIGHT_REPS),
    )

    private val fixtureSets: List<WorkoutSetWithExercise> = buildFixtureSets()

    private val fixtureTemplates = listOf(
        TemplateWithExercises(
            template = TemplateEntity(1, "Upper A", "#F5A623", 0, "2026-12-22"),
            items = listOf(
                TemplateExerciseWithDetail(TemplateExerciseEntity(1, 1, 1, 0, 4, 8, 10), fixtureExercises[0]),
                TemplateExerciseWithDetail(TemplateExerciseEntity(2, 1, 2, 1, 3, 10, 12), fixtureExercises[1]),
                TemplateExerciseWithDetail(TemplateExerciseEntity(3, 1, 6, 2, 3, 8, 12), fixtureExercises[5]),
                TemplateExerciseWithDetail(TemplateExerciseEntity(4, 1, 7, 3, 3, 10, 15), fixtureExercises[6]),
                TemplateExerciseWithDetail(TemplateExerciseEntity(8, 1, 11, 4, 3, 10, 12), fixtureExercises[8]),
            ),
        ),
        TemplateWithExercises(
            template = TemplateEntity(2, "Legs & Posterior", "#2EE09A", 1, "2026-12-23"),
            items = listOf(
                TemplateExerciseWithDetail(TemplateExerciseEntity(5, 2, 3, 0, 3, 6, 8), fixtureExercises[2]),
                TemplateExerciseWithDetail(TemplateExerciseEntity(6, 2, 4, 1, 3, 8, 10), fixtureExercises[3]),
                TemplateExerciseWithDetail(TemplateExerciseEntity(7, 2, 5, 2, 3, 10, 12), fixtureExercises[4]),
            ),
        ),
    )

    private val fixtureBodyMetrics = listOf(
        BodyMetricEntity("2026-12-10", 78.2, 84.0, 7.1, sleepStartMinutes = 23 * 60 + 50, sleepEndMinutes = 6 * 60 + 56, sleepSource = "AUTO"),
        BodyMetricEntity("2026-12-11", 78.0, 83.9, 7.6, sleepStartMinutes = 23 * 60 + 30, sleepEndMinutes = 7 * 60 + 6, sleepSource = "AUTO"),
        BodyMetricEntity("2026-12-12", 77.8, 83.8, 8.2, sleepStartMinutes = 0 * 60 + 10, sleepEndMinutes = 8 * 60 + 22, sleepSource = "MANUAL"),
        BodyMetricEntity("2026-12-13", 77.5, 83.6, 7.8, sleepStartMinutes = 23 * 60 + 45, sleepEndMinutes = 7 * 60 + 33, sleepSource = "AUTO"),
        BodyMetricEntity("2026-12-14", 77.4, 83.5, 6.7, sleepStartMinutes = 0 * 60 + 20, sleepEndMinutes = 7 * 60 + 2, sleepSource = "AUTO"),
        BodyMetricEntity("2026-12-15", 77.3, 83.4, 7.4, sleepStartMinutes = 23 * 60 + 40, sleepEndMinutes = 7 * 60 + 4, sleepSource = "AUTO"),
        BodyMetricEntity("2026-12-16", 76.9, 83.1, 7.1, sleepStartMinutes = 23 * 60 + 55, sleepEndMinutes = 7 * 60 + 1, sleepSource = "AUTO"),
        BodyMetricEntity("2026-12-17", 76.8, 83.0, 7.9, sleepStartMinutes = 23 * 60 + 25, sleepEndMinutes = 7 * 60 + 19, sleepSource = "MANUAL"),
        BodyMetricEntity("2026-12-18", 76.7, 82.9, 6.9, sleepStartMinutes = 0 * 60 + 15, sleepEndMinutes = 7 * 60 + 9, sleepSource = "AUTO"),
        BodyMetricEntity("2026-12-19", 76.5, 82.6, 7.6, sleepStartMinutes = 23 * 60 + 45, sleepEndMinutes = 7 * 60 + 21, sleepSource = "AUTO"),
        BodyMetricEntity("2026-12-20", 76.6, 82.6, 8.1, sleepStartMinutes = 23 * 60 + 35, sleepEndMinutes = 7 * 60 + 41, sleepSource = "AUTO", weightTimeMinutes = 7 * 60 + 50),
        BodyMetricEntity("2026-12-21", 76.7, 82.5, 7.3, sleepStartMinutes = 23 * 60 + 50, sleepEndMinutes = 7 * 60 + 8, sleepSource = "AUTO", weightTimeMinutes = 7 * 60 + 38),
        BodyMetricEntity("2026-12-22", 76.4, 82.3, 7.5, sleepStartMinutes = 23 * 60 + 35, sleepEndMinutes = 7 * 60 + 5, sleepSource = "MANUAL", weightTimeMinutes = 7 * 60 + 42),
        BodyMetricEntity("2026-12-23", 76.2, 82.2, 7.4, sleepStartMinutes = 23 * 60 + 40, sleepEndMinutes = 7 * 60 + 5, sleepSource = "AUTO", weightTimeMinutes = 7 * 60 + 45),
    )

    private val fixtureSyncState = PersistedSyncState(
        lastSyncTimestampMs = 1798041600000L,
        lastSyncResponse = "2026-12-22 (9,412): HTTP 200\n2026-12-23 (6,840): HTTP 200",
        lastSyncSucceeded = true,
        lastTodayDate = "2026-12-23",
        lastTodaySteps = 6840L,
        lastYesterdayDate = "2026-12-22",
        lastYesterdaySteps = 9412L,
        lastWorkoutsSyncTimestampMs = 1798041000000L,
        lastWorkoutsSyncResponse = "HTTP 200 — {\"rows\":34}",
        lastWorkoutsSyncSucceeded = true,
        lastBodySyncTimestampMs = 1798039200000L,
        lastBodySyncResponse = "HTTP 200 — {\"ok\":true}",
        lastBodySyncSucceeded = true,
        healthConnectWriteBackEnabled = true,
        sleepFallAsleepOffsetMinutes = 10,
        sleepTargetHours = 7.5,
        barbellWeightKg = 20.0,
    )

    @Test
    fun capture01_logEmpty() {
        composeRule.setContent {
            PhoneShell(selectedTab = 0) {
                LogScreen(
                    today = today,
                    selectedDate = today.plusDays(1),
                    exercises = fixtureExercises,
                    allSets = fixtureSets,
                    templates = fixtureTemplates,
                    queuedByDate = emptyMap(),
                    activeExerciseIdByDate = emptyMap(),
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
        composeRule.onRoot().captureRoboImage("build/outputs/roborazzi/01_log_empty.png")
    }

    @Test
    fun capture02_logDense() {
        val queue = mapOf(
            today.toString() to listOf(
                QueuedExerciseSlot(1, targetSets = 4, targetReps = 8, targetRepsMax = 10),
                QueuedExerciseSlot(2, targetSets = 3, targetReps = 10, targetRepsMax = 12),
                QueuedExerciseSlot(3, targetSets = 3, targetReps = 6, targetRepsMax = 8),
                QueuedExerciseSlot(4, targetSets = 3, targetReps = 8, targetRepsMax = 10),
                QueuedExerciseSlot(5, targetSets = 3, targetReps = 10, targetRepsMax = 12),
                QueuedExerciseSlot(6, targetSets = 3, targetReps = 8, targetRepsMax = 12),
                QueuedExerciseSlot(7, targetSets = 3, targetReps = 10, targetRepsMax = 15),
            ),
        )
        composeRule.setContent {
            PhoneShell(selectedTab = 0) {
                LogScreen(
                    today = today,
                    selectedDate = today,
                    exercises = fixtureExercises,
                    allSets = fixtureSets,
                    templates = fixtureTemplates,
                    queuedByDate = queue,
                    activeExerciseIdByDate = mapOf(today.toString() to 1L),
                    guidedSessionsEnabled = true,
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
        composeRule.onRoot().captureRoboImage("build/outputs/roborazzi/02_log_dense.png")
    }

    @Test
    fun capture03_exerciseHistorySheet() {
        composeRule.setContent {
            RepsTheme {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(RepsColors.Surface)
                        .padding(top = 24.dp),
                ) {
                    ExerciseHistorySheetContent(
                        exercise = fixtureExercises[0],
                        allSetsForExercise = fixtureSets.filter { it.exercise.id == 1L }.map { it.set },
                        excludeDate = today.toString(),
                        onEditNotes = {},
                        onCopySetToInput = {},
                        onOpenFullStats = {},
                    )
                }
            }
        }
        composeRule.onRoot().captureRoboImage("build/outputs/roborazzi/03_log_exercise_history_sheet.png")
    }

    @Test
    fun capture04_exercisePickerSheet() {
        composeRule.setContent {
            RepsTheme {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(RepsColors.Surface)
                        .padding(top = 24.dp),
                ) {
                    ExerciseSearchSheetContent(
                        exercises = fixtureExercises,
                        allSets = fixtureSets,
                        todayExerciseIds = setOf(1L, 2L, 3L, 4L, 5L, 6L, 7L),
                        onSelectExercise = {},
                        onCreateExercise = { _, _, _ -> },
                    )
                }
            }
        }
        composeRule.onRoot().captureRoboImage("build/outputs/roborazzi/04_exercise_picker_sheet.png")
    }

    @Test
    fun capture05_templatesSheet() {
        composeRule.setContent {
            RepsTheme {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(RepsColors.Surface)
                        .padding(top = 24.dp),
                ) {
                    TemplatesSheetContent(
                        templates = fixtureTemplates,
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
        composeRule.onRoot().captureRoboImage("build/outputs/roborazzi/05_templates_sheet.png")
    }

    @Test
    fun capture21_templatesActiveBannerDrag() {
        composeRule.setContent {
            RepsTheme {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(RepsColors.Surface)
                        .padding(top = 16.dp),
                ) {
                    TemplatesSheetContent(
                        templates = fixtureTemplates,
                        canSaveToday = true,
                        isToday = true,
                        activeTemplateName = "Upper A",
                        hasUnloggedExercises = true,
                        hasAnyDayExercises = true,
                        onSelectTemplate = {},
                        onCreateNew = {},
                        onEditTemplate = {},
                        onDeleteTemplate = {},
                        onSaveTodayAsTemplate = {},
                    )
                }
            }
        }
        composeRule.onRoot().captureRoboImage("build/outputs/roborazzi/21_templates_active_banner_drag.png")
    }

    @Test
    fun capture22_csvFormatGuide() {
        composeRule.setContent {
            RepsTheme {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(RepsColors.Surface)
                        .padding(top = 16.dp),
                ) {
                    CsvFormatGuideSheetContent(
                        initialTab = CsvFormatTab.TEMPLATES,
                        onDismiss = {},
                        onImportTab = {},
                    )
                }
            }
        }
        composeRule.onRoot().captureRoboImage("build/outputs/roborazzi/22_csv_format_guide.png")
    }

    @Test
    fun capture23_contextActionSheet() {
        composeRule.setContent {
            RepsTheme {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(RepsColors.Canvas),
                ) {
                    // Dimmed scrim simulating ModalBottomSheet over the active Log screen
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(androidx.compose.ui.graphics.Color.Black.copy(alpha = 0.56f)),
                    )
                    androidx.compose.material3.Surface(
                        color = RepsColors.Surface,
                        shape = androidx.compose.foundation.shape.RoundedCornerShape(
                            topStart = 20.dp,
                            topEnd = 20.dp,
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .align(Alignment.BottomCenter),
                    ) {
                        Column(modifier = Modifier.fillMaxWidth()) {
                            com.cutstepssync.ui.screens.SheetDragHandle()
                            com.cutstepssync.ui.components.ContextActionSheetContent(
                                title = "Flat Dumbbell Bench Press",
                                subtitle = "Set 2 · 22.5 kg × 8  (Est. 1RM 28.5 kg)",
                                actions = listOf(
                                    com.cutstepssync.ui.components.ContextActionItem(
                                        label = "Edit Set",
                                        subtitle = "Change weight, reps, or note",
                                        onClick = {},
                                    ),
                                    com.cutstepssync.ui.components.ContextActionItem(
                                        label = "Add / Edit Note",
                                        subtitle = "Attach a note to this set",
                                        onClick = {},
                                    ),
                                    com.cutstepssync.ui.components.ContextActionItem(
                                        label = "Copy to Inputs",
                                        subtitle = "Load 22.5 kg × 8 into the entry bar",
                                        onClick = {},
                                    ),
                                    com.cutstepssync.ui.components.ContextActionItem(
                                        label = "Delete Set",
                                        destructive = true,
                                        onClick = {},
                                    ),
                                ),
                                onDismiss = {},
                            )
                        }
                    }
                }
            }
        }
        composeRule.onRoot().captureRoboImage("build/outputs/roborazzi/23_context_action_sheet.png")
    }

    @Test
    fun capture06_calendar() {
        composeRule.setContent {
            PhoneShell(selectedTab = 1) {
                CalendarScreen(
                    today = today,
                    allSets = fixtureSets,
                    selectedDate = today,
                    onOpenInLog = {},
                )
            }
        }
        composeRule.onRoot().captureRoboImage("build/outputs/roborazzi/06_calendar.png")
    }

    @Test
    fun capture07_statsOverview() {
        composeRule.setContent {
            PhoneShell(selectedTab = 2) {
                StatsOverviewScreen(
                    today = today,
                    exercises = fixtureExercises,
                    allSets = fixtureSets,
                    onOpenExercise = {},
                    initialSegment = StatsTabSegment.OVERVIEW,
                )
            }
        }
        composeRule.onRoot().captureRoboImage("build/outputs/roborazzi/07_stats_overview.png")
    }

    @Test
    fun capture08_statsBreakdown() {
        composeRule.setContent {
            PhoneShell(selectedTab = 2) {
                StatsOverviewScreen(
                    today = today,
                    exercises = fixtureExercises,
                    allSets = fixtureSets,
                    onOpenExercise = {},
                    initialSegment = StatsTabSegment.BREAKDOWN,
                )
            }
        }
        composeRule.onRoot().captureRoboImage("build/outputs/roborazzi/08_stats_breakdown.png")
    }

    @Test
    fun capture09_statsPrs() {
        composeRule.setContent {
            PhoneShell(selectedTab = 2) {
                StatsOverviewScreen(
                    today = today,
                    exercises = fixtureExercises,
                    allSets = fixtureSets,
                    onOpenExercise = {},
                    initialSegment = StatsTabSegment.PRS,
                )
            }
        }
        composeRule.onRoot().captureRoboImage("build/outputs/roborazzi/09_stats_prs.png")
    }

    @Test
    fun capture10_statsExercises() {
        composeRule.setContent {
            PhoneShell(selectedTab = 2) {
                StatsOverviewScreen(
                    today = today,
                    exercises = fixtureExercises,
                    allSets = fixtureSets,
                    onOpenExercise = {},
                    initialSegment = StatsTabSegment.EXERCISES,
                )
            }
        }
        composeRule.onRoot().captureRoboImage("build/outputs/roborazzi/10_stats_exercises.png")
    }

    @Test
    fun capture11_statsExerciseDeepDive() {
        composeRule.setContent {
            RepsTheme {
                ExerciseStatsScreen(
                    today = today,
                    exerciseId = 1L,
                    exercises = fixtureExercises,
                    allSets = fixtureSets,
                    onBack = {},
                    onSelectExercise = {},
                )
            }
        }
        composeRule.onRoot().captureRoboImage("build/outputs/roborazzi/11_stats_exercise_deep_dive.png")
    }

    @Test
    fun capture12_fullscreenChart() {
        val dateFmt = DateTimeFormatter.ofPattern("MMM d", Locale.US)
        val benchPoints = WorkoutAnalytics.buildExerciseSessionPoints(
            fixtureSets.filter { it.exercise.id == 1L }.map { it.set },
        ).map { pt ->
            ChartPoint(
                xLabel = pt.date.format(dateFmt),
                value = pt.topE1rm,
                detailLabel = if (pt.setCount == 1) "1 set" else "${pt.setCount} sets",
                epochDay = pt.date.toEpochDay(),
            )
        }
        val periodDelta = WorkoutAnalytics.buildChartPeriodDelta(benchPoints.map { it.value })!!
        val pctPart = periodDelta.percentDelta?.let { String.format(Locale.US, " (%+.0f%%)", it) }.orEmpty()
        val displayDelta = (Math.round(periodDelta.latestValue * 10.0) - Math.round(benchPoints.first().value * 10.0)) / 10.0
        val deltaText = "${if (displayDelta >= 0) "+" else ""}${formatKgOneDecimal(displayDelta)} kg$pctPart · ${benchPoints.first().xLabel} – ${benchPoints.last().xLabel}"
        composeRule.setContent {
            RepsTheme {
                FullscreenChartContent(
                    title = fixtureExercises[0].name,
                    subtitle = "Est. 1RM · All",
                    kpis = listOf(
                        "Start" to "${formatKgOneDecimal(benchPoints.first().value)} kg",
                        "Peak" to "${formatKgOneDecimal(periodDelta.bestValue)} kg",
                        "Avg" to "${formatKgOneDecimal(periodDelta.avgValue)} kg",
                        "Sessions" to benchPoints.size.toString(),
                    ),
                    onDismiss = {},
                    controlsContent = {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                                items(listOf("1M", "3M", "6M", "1Y", "All")) { tf ->
                                    FlatFilterChip(label = tf, selected = tf == "All", onClick = {})
                                }
                            }
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                items(listOf("Est. 1RM", "Max Weight", "Volume", "Max Reps", "Total Reps", "Avg Weight", "Best Set")) { m ->
                                    QuietMetricChip(label = m, selected = m == "Est. 1RM", onClick = {}, horizontalPadding = 8.dp)
                                }
                            }
                        }
                    },
                    footerContent = {
                        FlatCard(
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(0.dp),
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 8.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Text("All Sessions (${benchPoints.size})", style = MaterialTheme.typography.labelSmall, color = RepsColors.TextMuted)
                                Text("Est. 1RM", style = MaterialTheme.typography.labelSmall, color = RepsColors.TextMuted)
                            }
                            HorizontalDivider(color = RepsColors.Border, thickness = 1.dp)
                            val reversed = benchPoints.asReversed()
                            LazyColumn(modifier = Modifier.fillMaxSize()) {
                                itemsIndexed(reversed, key = { i, pt -> "${pt.xLabel}_$i" }) { idx, pt ->
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 12.dp, vertical = 8.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                            TabularText(pt.xLabel, MaterialTheme.typography.bodySmall, color = RepsColors.TextPrimary)
                                            TabularText(pt.detailLabel, MaterialTheme.typography.bodySmall, color = RepsColors.TextMuted)
                                        }
                                        TabularText(
                                            text = "${formatKgOneDecimal(pt.value)} kg",
                                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                                            color = RepsColors.TextPrimary,
                                        )
                                    }
                                    if (idx < reversed.lastIndex) {
                                        HorizontalDivider(color = RepsColors.Border, thickness = 1.dp)
                                    }
                                }
                            }
                        }
                    },
                ) { fullHeight ->
                    CleanLineChart(
                        points = benchPoints,
                        lineColor = RepsColors.Accent,
                        valueFormatter = { "${formatKgOneDecimal(it)} kg" },
                        chartHeight = fullHeight,
                        deltaLabel = deltaText,
                        deltaPositive = periodDelta.absoluteDelta >= 0.0,
                        showHeader = false,
                    )
                }
            }
        }
        composeRule.onRoot().captureRoboImage("build/outputs/roborazzi/12_fullscreen_chart.png")
    }

    @Test
    fun capture13_bodySync() {
        composeRule.setContent {
            PhoneShell(selectedTab = 3) {
                BodySyncScreen(
                    today = today,
                    bodyMetrics = fixtureBodyMetrics,
                    hasUsageAccess = true,
                    hcStatus = HealthConnectStatus(
                        availability = SdkAvailability.AVAILABLE,
                        hasReadSteps = true,
                        hasBackgroundRead = true,
                        backgroundReadSupported = true,
                    ),
                    hcWriteStatus = WriteBackPermissionStatus(true, true),
                    persistedSyncState = fixtureSyncState,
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
        composeRule.onRoot().captureRoboImage("build/outputs/roborazzi/13_body_sync.png")
    }

    @Test
    fun capture14_bodySyncHub() {
        composeRule.setContent {
            RepsTheme {
                SyncHubScreen(
                    hcStatus = HealthConnectStatus(
                        availability = SdkAvailability.AVAILABLE,
                        hasReadSteps = true,
                        hasBackgroundRead = true,
                        backgroundReadSupported = true,
                    ),
                    hcWriteStatus = WriteBackPermissionStatus(true, true),
                    persistedSyncState = fixtureSyncState,
                    todaySteps = 6840L,
                    yesterdaySteps = 9412L,
                    todayStepsDate = "2026-12-23",
                    yesterdayStepsDate = "2026-12-22",
                    isSyncingSteps = false,
                    isSyncingWorkouts = false,
                    onBack = {},
                    onSetWebhookConfig = { _, _ -> },
                    onGrantStepPermissions = {},
                    onOpenHealthConnectPlayStore = {},
                    onSyncAllNow = {},
                    onToggleWriteBack = {},
                )
            }
        }
        composeRule.onRoot().captureRoboImage("build/outputs/roborazzi/14_body_sync_hub.png")
    }

    @Test
    fun capture17_templateBuilderRepRanges() {
        composeRule.setContent {
            RepsTheme {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(RepsColors.Surface)
                        .padding(top = 24.dp),
                ) {
                    TemplateBuilderSheetContent(
                        existing = fixtureTemplates[0],
                        exercises = fixtureExercises,
                        onCreateExercise = { _, _, _, _ -> },
                        onSave = { _, _, _, _ -> },
                    )
                }
            }
        }
        composeRule.onRoot().captureRoboImage("build/outputs/roborazzi/17_template_builder_rep_ranges.png")
    }

    @Test
    fun capture18_replaceExerciseSheet() {
        composeRule.setContent {
            RepsTheme {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(RepsColors.Surface)
                        .padding(top = 24.dp),
                ) {
                    ExerciseSearchSheetContent(
                        exercises = fixtureExercises,
                        allSets = fixtureSets,
                        todayExerciseIds = setOf(1L, 2L, 11L),
                        replacingExerciseName = "Overhead Tricep Extension",
                        initialCategory = "Triceps",
                        excludedExerciseId = 11L,
                        onSelectExercise = {},
                        onCreateExercise = { _, _, _ -> },
                    )
                }
            }
        }
        composeRule.onRoot().captureRoboImage("build/outputs/roborazzi/18_replace_exercise_sheet.png")
    }

    @Test
    fun capture19_templateLoadModeDialog() {
        composeRule.setContent {
            RepsTheme {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(RepsColors.Canvas),
                ) {
                    TemplateLoadModeDialog(
                        templateName = "Legs & Posterior",
                        hasLoggedSets = true,
                        onDismiss = {},
                        onReplace = {},
                        onAppend = {},
                    )
                }
            }
        }
        composeRule.onRoot().captureRoboImage("build/outputs/roborazzi/19_template_load_mode_dialog.png")
    }

    @Test
    fun capture20_logUnloggedTemplateExercise() {
        val queue = mapOf(
            today.toString() to listOf(
                QueuedExerciseSlot(1, targetSets = 4, targetReps = 8, targetRepsMax = 10),
                QueuedExerciseSlot(11, targetSets = 3, targetReps = 10, targetRepsMax = 12),
                QueuedExerciseSlot(7, targetSets = 3, targetReps = 10, targetRepsMax = 15),
            ),
        )
        composeRule.setContent {
            PhoneShell(selectedTab = 0) {
                LogScreen(
                    today = today,
                    selectedDate = today,
                    exercises = fixtureExercises,
                    allSets = fixtureSets,
                    templates = fixtureTemplates,
                    queuedByDate = queue,
                    activeExerciseIdByDate = mapOf(today.toString() to 11L),
                    guidedSessionsEnabled = true,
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
        composeRule.onRoot().captureRoboImage("build/outputs/roborazzi/20_log_unlogged_slot.png")
    }

    @Test
    fun capture15_sleepTracker() {
        composeRule.setContent {
            RepsTheme {
                SleepTrackerScreen(
                    today = today,
                    bodyMetrics = fixtureBodyMetrics,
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
        composeRule.onRoot().captureRoboImage("build/outputs/roborazzi/15_sleep_tracker.png")
    }

    @Test
    fun capture16_settingsHome() {
        composeRule.setContent {
            RepsTheme {
                SettingsScreen(
                    persistedSyncState = fixtureSyncState,
                    hcStatus = HealthConnectStatus(
                        availability = SdkAvailability.AVAILABLE,
                        hasReadSteps = true,
                        hasBackgroundRead = true,
                        backgroundReadSupported = true,
                    ),
                    hcWriteStatus = WriteBackPermissionStatus(true, true),
                    hasUsageAccess = true,
                    onBack = {},
                    onOpenThemeStudio = {},
                    onOpenSyncHub = {},
                    onOpenBackupData = {},
                    onSetBarbellWeightKg = {},
                    onSetAvailablePlatesKg = {},
                    onSetSleepTargetHours = {},
                    onSelectSleepOffset = {},
                    onRecalculateAutoSleep = {},
                    onSetWebhookConfig = { _, _ -> },
                    onResetClassicExperience = {},
                )
            }
        }
        composeRule.onRoot().captureRoboImage("build/outputs/roborazzi/16_settings_home.png")
    }

    @Test
    fun capture39_settingsSakuraCustomized() {
        val customState = fixtureSyncState.copy(
            themePaletteId = "sakura",
            themeMotionLevel = "vivid",
            gymCompanionId = "iron_cat",
            guidedSessionsEnabled = true,
        )
        composeRule.setContent {
            RepsTheme(
                paletteId = RepsPaletteId.SAKURA,
                motionLevel = ThemeMotionLevel.VIVID,
                companionId = GymCompanionId.IRON_CAT,
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(RepsColors.Canvas),
                ) {
                    AmbientThemeBackdrop(
                        palette = LocalRepsPalette.current,
                        motionLevel = ThemeMotionLevel.VIVID,
                        modifier = Modifier.fillMaxSize(),
                    )
                    CompositionLocalProvider(LocalAmbientBackdropActive provides true) {
                        SettingsScreen(
                            persistedSyncState = customState,
                            hcStatus = HealthConnectStatus(
                                availability = SdkAvailability.AVAILABLE,
                                hasReadSteps = true,
                                hasBackgroundRead = true,
                                backgroundReadSupported = true,
                            ),
                            hcWriteStatus = WriteBackPermissionStatus(true, true),
                            hasUsageAccess = true,
                            onBack = {},
                            onOpenThemeStudio = {},
                            onOpenSyncHub = {},
                            onOpenBackupData = {},
                            onSetBarbellWeightKg = {},
                            onSetAvailablePlatesKg = {},
                            onSetSleepTargetHours = {},
                            onSelectSleepOffset = {},
                            onRecalculateAutoSleep = {},
                            onSetWebhookConfig = { _, _ -> },
                            onResetClassicExperience = {},
                        )
                    }
                }
            }
        }
        composeRule.onRoot().captureRoboImage("build/outputs/roborazzi/39_settings_sakura.png")
    }

    @Test
    fun capture40_backupData() {
        composeRule.setContent {
            RepsTheme {
                BackupDataScreen(
                    isImporting = false,
                    onBack = {},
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
                )
            }
        }
        composeRule.onRoot().captureRoboImage("build/outputs/roborazzi/40_backup_data.png")
    }

    @Test
    fun capture24_plateCalculatorCustomBarAndPlates() {
        val plates = listOf(15.0, 10.0, 5.0, 2.5)
        val breakdown = WorkoutAnalytics.calculatePlates(58.0, barWeightKg = 18.0, availablePlatesKg = plates)
        composeRule.setContent {
            RepsTheme {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(RepsColors.Canvas)
                        .padding(20.dp),
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(RepsColors.Surface, androidx.compose.foundation.shape.RoundedCornerShape(16.dp))
                            .padding(20.dp),
                    ) {
                        Text(
                            text = "Plates · 58 kg",
                            style = androidx.compose.material3.MaterialTheme.typography.titleMedium,
                            color = RepsColors.TextPrimary,
                            modifier = Modifier.padding(bottom = 12.dp),
                        )
                        com.cutstepssync.ui.screens.PlateCalculatorContent(
                            weightText = "58",
                            onWeightTextChange = {},
                            activeWeight = 58.0,
                            barWeightKg = 18.0,
                            enabledPlates = plates,
                            breakdown = breakdown,
                            onSelectBarPreset = {},
                            onOpenCustomBar = {},
                            onTogglePlate = {},
                        )
                    }
                }
            }
        }
        composeRule.onRoot().captureRoboImage("build/outputs/roborazzi/24_plate_calculator_custom.png")
    }

    @Test
    fun capture25_logPitchBlackTheme() {
        val queue = mapOf(
            today.toString() to listOf(
                QueuedExerciseSlot(1, targetSets = 4, targetReps = 8, targetRepsMax = 10),
                QueuedExerciseSlot(2, targetSets = 3, targetReps = 10, targetRepsMax = 12),
                QueuedExerciseSlot(3, targetSets = 3, targetReps = 6, targetRepsMax = 8),
            ),
        )
        composeRule.setContent {
            PhoneShell(selectedTab = 0, paletteId = RepsPaletteId.PITCH) {
                LogScreen(
                    today = today,
                    selectedDate = today,
                    exercises = fixtureExercises,
                    allSets = fixtureSets,
                    templates = fixtureTemplates,
                    queuedByDate = queue,
                    activeExerciseIdByDate = mapOf(today.toString() to 1L),
                    guidedSessionsEnabled = true,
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
        composeRule.onRoot().captureRoboImage("build/outputs/roborazzi/25_log_pitch_black.png")
    }

    @Test
    fun capture26_logAbyssalDriftSora() {
        val queue = mapOf(
            today.toString() to listOf(
                QueuedExerciseSlot(1, targetSets = 4, targetReps = 8, targetRepsMax = 10),
                QueuedExerciseSlot(2, targetSets = 3, targetReps = 10, targetRepsMax = 12),
                QueuedExerciseSlot(3, targetSets = 3, targetReps = 6, targetRepsMax = 8),
            ),
        )
        composeRule.setContent {
            PhoneShell(
                selectedTab = 0,
                paletteId = RepsPaletteId.ABYSSAL_DRIFT,
                motionLevel = ThemeMotionLevel.VIVID,
                companionId = GymCompanionId.ZEN_KOI,
            ) {
                LogScreen(
                    today = today,
                    selectedDate = today,
                    exercises = fixtureExercises,
                    allSets = fixtureSets,
                    templates = fixtureTemplates,
                    queuedByDate = queue,
                    activeExerciseIdByDate = mapOf(today.toString() to 1L),
                    guidedSessionsEnabled = true,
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
        composeRule.onRoot().captureRoboImage("build/outputs/roborazzi/26_log_abyssal_drift.png")
    }

    @Test
    fun capture27_logFitNotesOverview() {
        composeRule.setContent {
            PhoneShell(
                selectedTab = 0,
                paletteId = RepsPaletteId.CARBON,
                companionId = GymCompanionId.IRON_CAT,
            ) {
                LogScreen(
                    today = today.plusDays(1),
                    selectedDate = today,
                    exercises = fixtureExercises,
                    allSets = fixtureSets,
                    templates = fixtureTemplates,
                    queuedByDate = mapOf(
                        today.toString() to listOf(
                            QueuedExerciseSlot(1, targetSets = 4, targetReps = 8, targetRepsMax = 10),
                            QueuedExerciseSlot(2, targetSets = 3, targetReps = 10, targetRepsMax = 12),
                            QueuedExerciseSlot(3, targetSets = 3, targetReps = 6, targetRepsMax = 8),
                            QueuedExerciseSlot(4, targetSets = 3, targetReps = 8, targetRepsMax = 10),
                            QueuedExerciseSlot(5, targetSets = 3, targetReps = 10, targetRepsMax = 12),
                        ),
                    ),
                    activeExerciseIdByDate = emptyMap(),
                    activeTemplateNameByDate = mapOf(today.toString() to "Upper A"),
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
        composeRule.onRoot().captureRoboImage("build/outputs/roborazzi/27_log_fitnotes_overview.png")
    }

    @Test
    fun capture28_themeStudio() {
        composeRule.setContent {
            RepsTheme(
                paletteId = RepsPaletteId.SAKURA,
                motionLevel = ThemeMotionLevel.VIVID,
                companionId = GymCompanionId.IRON_CAT,
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(RepsColors.Canvas),
                ) {
                    AmbientThemeBackdrop(
                        palette = LocalRepsPalette.current,
                        motionLevel = ThemeMotionLevel.VIVID,
                        modifier = Modifier.fillMaxSize(),
                    )
                    CompositionLocalProvider(LocalAmbientBackdropActive provides true) {
                        ThemeStudioScreen(
                            activePaletteId = RepsPaletteId.SAKURA,
                            activeMotionLevel = ThemeMotionLevel.VIVID,
                            activeCompanionId = GymCompanionId.IRON_CAT,
                            onSelectPalette = {},
                            onSelectMotionLevel = {},
                            onSelectCompanion = {},
                            onBack = {},
                        )
                    }
                }
            }
        }
        composeRule.onRoot().captureRoboImage("build/outputs/roborazzi/28_theme_studio.png")
    }

    @Test
    fun capture29_logSakuraCat() {
        val queue = mapOf(
            today.toString() to listOf(
                QueuedExerciseSlot(1, targetSets = 4, targetReps = 8, targetRepsMax = 10),
                QueuedExerciseSlot(2, targetSets = 3, targetReps = 10, targetRepsMax = 12),
                QueuedExerciseSlot(3, targetSets = 3, targetReps = 6, targetRepsMax = 8),
            ),
        )
        composeRule.setContent {
            PhoneShell(
                selectedTab = 0,
                paletteId = RepsPaletteId.SAKURA,
                motionLevel = ThemeMotionLevel.VIVID,
                companionId = GymCompanionId.IRON_CAT,
            ) {
                LogScreen(
                    today = today,
                    selectedDate = today,
                    exercises = fixtureExercises,
                    allSets = fixtureSets,
                    templates = fixtureTemplates,
                    queuedByDate = queue,
                    activeExerciseIdByDate = mapOf(today.toString() to 1L),
                    guidedSessionsEnabled = true,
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
        composeRule.onRoot().captureRoboImage("build/outputs/roborazzi/29_log_sakura_cat.png")
    }

    @Test
    fun capture30_logSunlitDunesYuzu() {
        val queue = mapOf(
            today.toString() to listOf(
                QueuedExerciseSlot(1, targetSets = 4, targetReps = 8, targetRepsMax = 10),
                QueuedExerciseSlot(2, targetSets = 3, targetReps = 10, targetRepsMax = 12),
                QueuedExerciseSlot(3, targetSets = 3, targetReps = 6, targetRepsMax = 8),
            ),
        )
        composeRule.setContent {
            PhoneShell(
                selectedTab = 0,
                paletteId = RepsPaletteId.SUNLIT_DUNES,
                motionLevel = ThemeMotionLevel.VIVID,
                companionId = GymCompanionId.CAPY_BRO,
            ) {
                LogScreen(
                    today = today,
                    selectedDate = today,
                    exercises = fixtureExercises,
                    allSets = fixtureSets,
                    templates = fixtureTemplates,
                    queuedByDate = queue,
                    activeExerciseIdByDate = mapOf(today.toString() to 1L),
                    guidedSessionsEnabled = true,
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
        composeRule.onRoot().captureRoboImage("build/outputs/roborazzi/30_log_sunlit_dunes.png")
    }

    @Test
    fun capture31_logAerialTideMochi() {
        composeRule.setContent {
            PhoneShell(
                selectedTab = 0,
                paletteId = RepsPaletteId.AERIAL_TIDE,
                motionLevel = ThemeMotionLevel.VIVID,
                companionId = GymCompanionId.EMBER_DRAKE,
            ) {
                LogScreen(
                    today = today.plusDays(1),
                    selectedDate = today,
                    exercises = fixtureExercises,
                    allSets = fixtureSets,
                    templates = fixtureTemplates,
                    queuedByDate = mapOf(
                        today.toString() to listOf(
                            QueuedExerciseSlot(1, targetSets = 4, targetReps = 8, targetRepsMax = 10),
                            QueuedExerciseSlot(2, targetSets = 3, targetReps = 10, targetRepsMax = 12),
                            QueuedExerciseSlot(3, targetSets = 3, targetReps = 6, targetRepsMax = 8),
                        ),
                    ),
                    activeExerciseIdByDate = emptyMap(),
                    activeTemplateNameByDate = mapOf(today.toString() to "Upper A"),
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
        composeRule.onRoot().captureRoboImage("build/outputs/roborazzi/31_log_aerial_tide.png")
    }

    @Test
    fun capture32_logPaperLightTheme() {
        val queue = mapOf(
            today.toString() to listOf(
                QueuedExerciseSlot(1, targetSets = 4, targetReps = 8, targetRepsMax = 10),
                QueuedExerciseSlot(2, targetSets = 3, targetReps = 10, targetRepsMax = 12),
                QueuedExerciseSlot(3, targetSets = 3, targetReps = 6, targetRepsMax = 8),
            ),
        )
        composeRule.setContent {
            PhoneShell(
                selectedTab = 0,
                paletteId = RepsPaletteId.PAPER,
                companionId = GymCompanionId.ZEN_KOI,
            ) {
                LogScreen(
                    today = today,
                    selectedDate = today,
                    exercises = fixtureExercises,
                    allSets = fixtureSets,
                    templates = fixtureTemplates,
                    queuedByDate = queue,
                    activeExerciseIdByDate = mapOf(today.toString() to 1L),
                    guidedSessionsEnabled = true,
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
        composeRule.onRoot().captureRoboImage("build/outputs/roborazzi/32_log_paper_light.png")
    }

    @Test
    fun capture33_logStarfieldKoiBlank() {
        composeRule.setContent {
            PhoneShell(
                selectedTab = 0,
                paletteId = RepsPaletteId.STARFIELD,
                motionLevel = ThemeMotionLevel.VIVID,
                companionId = GymCompanionId.ZEN_KOI,
            ) {
                LogScreen(
                    today = today,
                    selectedDate = today,
                    exercises = fixtureExercises,
                    allSets = emptyList(),
                    templates = fixtureTemplates,
                    queuedByDate = emptyMap(),
                    activeExerciseIdByDate = emptyMap(),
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
        composeRule.onRoot().captureRoboImage("build/outputs/roborazzi/33_log_starfield_koi.png")
    }

    @Test
    fun capture34_logSakuraBlankStage() {
        composeRule.setContent {
            PhoneShell(
                selectedTab = 0,
                paletteId = RepsPaletteId.SAKURA,
                motionLevel = ThemeMotionLevel.VIVID,
                companionId = GymCompanionId.IRON_CAT,
            ) {
                LogScreen(
                    today = today,
                    selectedDate = today,
                    exercises = fixtureExercises,
                    allSets = emptyList(),
                    templates = fixtureTemplates,
                    queuedByDate = emptyMap(),
                    activeExerciseIdByDate = emptyMap(),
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
        composeRule.onRoot().captureRoboImage("build/outputs/roborazzi/34_log_sakura_stage.png")
    }

    @Test
    fun capture35_logSynthwaveTheme() {
        val queue = mapOf(
            today.toString() to listOf(
                QueuedExerciseSlot(1, targetSets = 4, targetReps = 8, targetRepsMax = 10),
                QueuedExerciseSlot(2, targetSets = 3, targetReps = 10, targetRepsMax = 12),
                QueuedExerciseSlot(3, targetSets = 3, targetReps = 6, targetRepsMax = 8),
            ),
        )
        composeRule.setContent {
            PhoneShell(
                selectedTab = 0,
                paletteId = RepsPaletteId.SYNTHWAVE,
                motionLevel = ThemeMotionLevel.VIVID,
                companionId = GymCompanionId.IRON_CAT,
            ) {
                LogScreen(
                    today = today,
                    selectedDate = today,
                    exercises = fixtureExercises,
                    allSets = fixtureSets,
                    templates = fixtureTemplates,
                    queuedByDate = queue,
                    activeExerciseIdByDate = mapOf(today.toString() to 1L),
                    guidedSessionsEnabled = true,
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
        composeRule.onRoot().captureRoboImage("build/outputs/roborazzi/35_log_synthwave.png")
    }

    @Test
    fun capture36_logAbyssalBlankStage() {
        composeRule.setContent {
            PhoneShell(
                selectedTab = 0,
                paletteId = RepsPaletteId.ABYSSAL_DRIFT,
                motionLevel = ThemeMotionLevel.VIVID,
                companionId = GymCompanionId.CAPY_BRO,
            ) {
                LogScreen(
                    today = today,
                    selectedDate = today,
                    exercises = fixtureExercises,
                    allSets = emptyList(),
                    templates = fixtureTemplates,
                    queuedByDate = emptyMap(),
                    activeExerciseIdByDate = emptyMap(),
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
        composeRule.onRoot().captureRoboImage("build/outputs/roborazzi/36_log_abyssal_stage.png")
    }

    @Test
    fun capture37_logTokyoRainTheme() {
        val queue = mapOf(
            today.toString() to listOf(
                QueuedExerciseSlot(1, targetSets = 4, targetReps = 8, targetRepsMax = 10),
                QueuedExerciseSlot(2, targetSets = 3, targetReps = 10, targetRepsMax = 12),
                QueuedExerciseSlot(3, targetSets = 3, targetReps = 6, targetRepsMax = 8),
            ),
        )
        composeRule.setContent {
            PhoneShell(
                selectedTab = 0,
                paletteId = RepsPaletteId.TOKYO_RAIN,
                motionLevel = ThemeMotionLevel.VIVID,
                companionId = GymCompanionId.MINI_MECH,
            ) {
                LogScreen(
                    today = today,
                    selectedDate = today,
                    exercises = fixtureExercises,
                    allSets = fixtureSets,
                    templates = fixtureTemplates,
                    queuedByDate = queue,
                    activeExerciseIdByDate = mapOf(today.toString() to 1L),
                    guidedSessionsEnabled = true,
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
        composeRule.onRoot().captureRoboImage("build/outputs/roborazzi/37_log_tokyo_rain.png")
    }

    @Test
    fun capture38_statsPaperLight() {
        composeRule.setContent {
            PhoneShell(
                selectedTab = 2,
                paletteId = RepsPaletteId.PAPER,
                motionLevel = ThemeMotionLevel.SUBTLE,
                companionId = GymCompanionId.ZEN_KOI,
            ) {
                StatsOverviewScreen(
                    today = today,
                    exercises = fixtureExercises,
                    allSets = fixtureSets,
                    onOpenExercise = {},
                    initialSegment = StatsTabSegment.OVERVIEW,
                )
            }
        }
        composeRule.onRoot().captureRoboImage("build/outputs/roborazzi/38_stats_paper_light.png")
    }

    @Test
    fun capture40_logTokyoRainStage() {
        composeRule.setContent {
            PhoneShell(
                selectedTab = 0,
                paletteId = RepsPaletteId.TOKYO_RAIN,
                motionLevel = ThemeMotionLevel.VIVID,
                companionId = GymCompanionId.MINI_MECH,
            ) {
                LogScreen(
                    today = today,
                    selectedDate = today,
                    exercises = fixtureExercises,
                    allSets = emptyList(),
                    templates = fixtureTemplates,
                    queuedByDate = emptyMap(),
                    activeExerciseIdByDate = emptyMap(),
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
        composeRule.onRoot().captureRoboImage("build/outputs/roborazzi/40_log_tokyo_rain_stage.png")
    }

    @Test
    fun capture41_logSunlitDunesStage() {
        composeRule.setContent {
            PhoneShell(
                selectedTab = 0,
                paletteId = RepsPaletteId.SUNLIT_DUNES,
                motionLevel = ThemeMotionLevel.VIVID,
                companionId = GymCompanionId.CAPY_BRO,
            ) {
                LogScreen(
                    today = today,
                    selectedDate = today,
                    exercises = fixtureExercises,
                    allSets = emptyList(),
                    templates = fixtureTemplates,
                    queuedByDate = emptyMap(),
                    activeExerciseIdByDate = emptyMap(),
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
        composeRule.onRoot().captureRoboImage("build/outputs/roborazzi/41_log_sunlit_dunes_stage.png")
    }

    @Test
    fun capture42_logAerialTideStage() {
        composeRule.setContent {
            PhoneShell(
                selectedTab = 0,
                paletteId = RepsPaletteId.AERIAL_TIDE,
                motionLevel = ThemeMotionLevel.VIVID,
                companionId = GymCompanionId.EMBER_DRAKE,
            ) {
                LogScreen(
                    today = today,
                    selectedDate = today,
                    exercises = fixtureExercises,
                    allSets = emptyList(),
                    templates = fixtureTemplates,
                    queuedByDate = emptyMap(),
                    activeExerciseIdByDate = emptyMap(),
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
        composeRule.onRoot().captureRoboImage("build/outputs/roborazzi/42_log_aerial_tide_stage.png")
    }

    @Test
    fun capture43_logSynthwaveStage() {
        composeRule.setContent {
            PhoneShell(
                selectedTab = 0,
                paletteId = RepsPaletteId.SYNTHWAVE,
                motionLevel = ThemeMotionLevel.VIVID,
                companionId = GymCompanionId.IRON_CAT,
            ) {
                LogScreen(
                    today = today,
                    selectedDate = today,
                    exercises = fixtureExercises,
                    allSets = emptyList(),
                    templates = fixtureTemplates,
                    queuedByDate = emptyMap(),
                    activeExerciseIdByDate = emptyMap(),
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
        composeRule.onRoot().captureRoboImage("build/outputs/roborazzi/43_log_synthwave_stage.png")
    }

    @Test
    fun capture44_logAuroraFjordStage() {
        composeRule.setContent {
            PhoneShell(
                selectedTab = 0,
                paletteId = RepsPaletteId.AURORA_FJORD,
                motionLevel = ThemeMotionLevel.VIVID,
                companionId = GymCompanionId.CAPY_BRO,
                companionCosmeticId = com.cutstepssync.ui.theme.CompanionCosmeticId.IRON_CROWN,
            ) {
                LogScreen(
                    today = today,
                    selectedDate = today,
                    exercises = fixtureExercises,
                    allSets = emptyList(),
                    templates = fixtureTemplates,
                    queuedByDate = emptyMap(),
                    activeExerciseIdByDate = emptyMap(),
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
        composeRule.onRoot().captureRoboImage("build/outputs/roborazzi/44_log_aurora_fjord_stage.png")
    }

    @Test
    fun capture45_logLiquidPrismStage() {
        composeRule.setContent {
            PhoneShell(
                selectedTab = 0,
                paletteId = RepsPaletteId.LIQUID_PRISM,
                motionLevel = ThemeMotionLevel.VIVID,
                companionId = GymCompanionId.MINI_MECH,
            ) {
                LogScreen(
                    today = today,
                    selectedDate = today,
                    exercises = fixtureExercises,
                    allSets = emptyList(),
                    templates = fixtureTemplates,
                    queuedByDate = emptyMap(),
                    activeExerciseIdByDate = emptyMap(),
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
        composeRule.onRoot().captureRoboImage("build/outputs/roborazzi/45_log_liquid_prism_stage.png")
    }

    @Test
    fun capture47_exerciseStatsRelativeStrength() {
        composeRule.setContent {
            RepsTheme(paletteId = RepsPaletteId.CARBON) {
                com.cutstepssync.ui.screens.ExerciseStatsScreen(
                    today = today,
                    exerciseId = 1L,
                    exercises = fixtureExercises,
                    allSets = fixtureSets,
                    bodyMetrics = fixtureBodyMetrics,
                    onBack = {},
                    onSelectExercise = {},
                )
            }
        }
        composeRule.onRoot().captureRoboImage("build/outputs/roborazzi/47_exercise_stats_relative_strength.png")
    }

    @Test
    fun capture48_themeStudioV4() {
        val milestones = com.cutstepssync.ui.theme.CompanionMilestoneStatus(
            totalSets = 142,
            totalVolumeKg = 48_200.0,
            totalPrs = 12,
            heaviestLiftKg = 110.0,
            unlocked = com.cutstepssync.ui.theme.CompanionCosmeticId.entries.toSet(),
        )
        composeRule.setContent {
            RepsTheme(
                paletteId = RepsPaletteId.AURORA_FJORD,
                motionLevel = ThemeMotionLevel.VIVID,
                companionId = GymCompanionId.IRON_CAT,
                companionCosmeticId = com.cutstepssync.ui.theme.CompanionCosmeticId.GOLD_HEADBAND,
            ) {
                ThemeStudioScreen(
                    activePaletteId = RepsPaletteId.AURORA_FJORD,
                    activeMotionLevel = ThemeMotionLevel.VIVID,
                    activeCompanionId = GymCompanionId.IRON_CAT,
                    activeCosmeticId = com.cutstepssync.ui.theme.CompanionCosmeticId.GOLD_HEADBAND,
                    milestoneStatus = milestones,
                    gyroParallaxEnabled = true,
                    onSelectPalette = {},
                    onSelectMotionLevel = {},
                    onSelectCompanion = {},
                    onBack = {},
                )
            }
        }
        composeRule.onRoot().captureRoboImage("build/outputs/roborazzi/48_theme_studio_v4.png")
    }

    @Test
    fun capture49_petContactSheetZoomed() {
        val pets = listOf(
            GymCompanionId.IRON_CAT,
            GymCompanionId.EMBER_DRAKE,
            GymCompanionId.MINI_MECH,
            GymCompanionId.ZEN_KOI,
            GymCompanionId.CAPY_BRO,
        )
        composeRule.setContent {
            Column(modifier = Modifier.fillMaxSize()) {
                // Top half: Dark OLED (Aurora Fjord accent) — IDLE, LIFT, CELEBRATE zoomed big!
                RepsTheme(
                    paletteId = RepsPaletteId.AURORA_FJORD,
                    motionLevel = ThemeMotionLevel.VIVID,
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f)
                            .background(Color(0xFF06080D))
                            .padding(horizontal = 10.dp, vertical = 14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Text(
                            text = "24×24 LIVING COMPANIONS · OLED DARK (IDLE / LIFT / PR)",
                            style = androidx.compose.material3.MaterialTheme.typography.labelSmall,
                            color = Color(0xFF9FB4C8),
                        )
                        listOf(
                            "IDLE" to CompanionMood.IDLE,
                            "LIFT" to CompanionMood.LOGGED_SET,
                            "PR" to CompanionMood.PR_CELEBRATION,
                        ).forEach { (rowLabel, mood) ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                pets.forEach { pet ->
                                    Column(
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.spacedBy(2.dp),
                                    ) {
                                        com.cutstepssync.ui.theme.GymCompanionBadge(
                                            companionId = pet,
                                            mood = mood,
                                            width = 64.dp,
                                            height = 64.dp,
                                            animate = false,
                                            showThemeAccessory = false,
                                            clickable = false,
                                            registerAsInlineAnchor = false,
                                        )
                                        Text(
                                            text = if (rowLabel == "IDLE") pet.label else rowLabel,
                                            style = androidx.compose.material3.MaterialTheme.typography.labelSmall,
                                            color = Color(0xFFD8E4F0),
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
                // Bottom half: Daylight Paper — IDLE + WALK/SKATEBOARD + SLEEP zoomed big!
                RepsTheme(
                    paletteId = RepsPaletteId.PAPER,
                    motionLevel = ThemeMotionLevel.VIVID,
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f)
                            .background(Color(0xFFF4EFE6))
                            .padding(horizontal = 10.dp, vertical = 14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Text(
                            text = "24×24 LIVING COMPANIONS · DAYLIGHT PAPER (IDLE / WALK / SLEEP)",
                            style = androidx.compose.material3.MaterialTheme.typography.labelSmall,
                            color = Color(0xFF4D453E),
                        )
                        listOf(
                            Triple("IDLE", CompanionMood.IDLE, false),
                            Triple("WALK", CompanionMood.IDLE, true),
                            Triple("SLEEP", CompanionMood.REST_DAY, false),
                        ).forEach { (rowLabel, mood, walking) ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                pets.forEach { pet ->
                                    Column(
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.spacedBy(2.dp),
                                    ) {
                                        com.cutstepssync.ui.theme.GymCompanionBadge(
                                            companionId = pet,
                                            mood = mood,
                                            width = 64.dp,
                                            height = 64.dp,
                                            animate = false,
                                            showThemeAccessory = false,
                                            clickable = false,
                                            forceWalkingPreview = walking,
                                            registerAsInlineAnchor = false,
                                        )
                                        Text(
                                            text = if (rowLabel == "IDLE") pet.label else rowLabel,
                                            style = androidx.compose.material3.MaterialTheme.typography.labelSmall,
                                            color = Color(0xFF1D1A16),
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
        composeRule.onRoot().captureRoboImage("build/outputs/roborazzi/49_pet_contact_sheet_zoomed.png")
    }

    @Test
    fun capture50_statsBreakdownMuscleHeatmap() {
        composeRule.setContent {
            PhoneShell(selectedTab = 2) {
                StatsOverviewScreen(
                    today = today,
                    exercises = fixtureExercises,
                    allSets = fixtureSets,
                    bodyMetrics = fixtureBodyMetrics,
                    onOpenExercise = {},
                    initialSegment = StatsTabSegment.BREAKDOWN,
                )
            }
        }
        composeRule.onRoot().captureRoboImage("build/outputs/roborazzi/50_stats_muscle_heatmap.png")
    }

    @Test
    fun capture51_barbellWarmupLadder() {
        val plates = PersistedSyncState.DEFAULT_AVAILABLE_PLATES_KG
        val breakdown = WorkoutAnalytics.calculatePlates(100.0, barWeightKg = 20.0, availablePlatesKg = plates)
        composeRule.setContent {
            RepsTheme {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(RepsColors.Canvas)
                        .padding(20.dp),
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(RepsColors.Surface, androidx.compose.foundation.shape.RoundedCornerShape(16.dp))
                            .padding(20.dp),
                    ) {
                        Text(
                            text = "Plates · 100 kg",
                            style = androidx.compose.material3.MaterialTheme.typography.titleMedium,
                            color = RepsColors.TextPrimary,
                            modifier = Modifier.padding(bottom = 12.dp),
                        )
                        com.cutstepssync.ui.screens.PlateCalculatorContent(
                            weightText = "100",
                            onWeightTextChange = {},
                            activeWeight = 100.0,
                            barWeightKg = 20.0,
                            enabledPlates = plates,
                            breakdown = breakdown,
                            onSelectBarPreset = {},
                            onOpenCustomBar = {},
                            onTogglePlate = {},
                        )
                    }
                }
            }
        }
        composeRule.onRoot().captureRoboImage("build/outputs/roborazzi/51_barbell_warmup_ladder.png")
    }

    @Test
    fun capture52_sessionPosterSixExercises() {
        val daySets = fixtureSets.filter { it.set.date == today.toString() }
        val bmp = com.cutstepssync.ui.share.WorkoutPosterRenderer.renderSessionPoster(
            date = today,
            daySets = daySets,
            summary = WorkoutAnalytics.summarizeSession(today.toString(), daySets),
            palette = com.cutstepssync.ui.theme.RepsPalettes.AURORA_FJORD,
            templateName = "Upper A",
        )
        val outFile = java.io.File("build/outputs/roborazzi/52_session_poster_preview.png")
        outFile.parentFile?.mkdirs()
        outFile.outputStream().use { bmp.compress(android.graphics.Bitmap.CompressFormat.PNG, 95, it) }
        bmp.recycle()
    }

    @Composable
    private fun PhoneShell(
        selectedTab: Int,
        paletteId: RepsPaletteId = RepsPaletteId.CARBON,
        motionLevel: ThemeMotionLevel = ThemeMotionLevel.SUBTLE,
        companionId: GymCompanionId = GymCompanionId.NONE,
        companionCosmeticId: com.cutstepssync.ui.theme.CompanionCosmeticId = com.cutstepssync.ui.theme.CompanionCosmeticId.NONE,
        content: @Composable () -> Unit,
    ) {
        val navItems = listOf(
            "Log" to RepsIcons.FitnessCenter,
            "Calendar" to RepsIcons.CalendarMonth,
            "Stats" to RepsIcons.QueryStats,
            "Body" to RepsIcons.MonitorWeight,
        )
        RepsTheme(
            paletteId = paletteId,
            motionLevel = motionLevel,
            companionId = companionId,
            companionCosmeticId = companionCosmeticId,
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(RepsColors.Canvas),
            ) {
                AmbientThemeBackdrop(
                    palette = LocalRepsPalette.current,
                    motionLevel = motionLevel,
                    modifier = Modifier.fillMaxSize(),
                )
                CompositionLocalProvider(LocalAmbientBackdropActive provides true) {
                    Scaffold(
                        containerColor = Color.Transparent,
                        bottomBar = {
                            Column {
                                HorizontalDivider(color = RepsColors.Border, thickness = 1.dp)
                                NavigationBar(
                                    containerColor = RepsColors.NavBarSurface,
                                    tonalElevation = 0.dp,
                                ) {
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
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(innerPadding),
                        ) {
                            content()
                        }
                    }
                }
            }
        }
    }

    private fun buildFixtureSets(): List<WorkoutSetWithExercise> {
        val exMap = fixtureExercises.associateBy { it.id }
        var id = 1L
        fun mk(date: String, exId: Long, order: Int, weight: Double, reps: Int, comment: String? = null): WorkoutSetEntity {
            val mins = (19 * 60 + 5 + (exId.toInt() - 1) * 11 + (order - 1) * 3).coerceAtMost(23 * 59)
            return WorkoutSetEntity(
                id = id++,
                date = date,
                exerciseId = exId,
                setOrder = order,
                weightKg = weight,
                reps = reps,
                comment = comment,
                timestamp = WorkoutTimeAndText.combineDateAndMinutesToEpochMs(date, mins),
            )
        }

        val raw = listOf(
            // Exercise 1: Long-name bench progression across 7 dates + 4 sets on Dec 23 (1 multi-line comment collapsed, 1 PR)
            mk("2026-10-28", 1, 1, 17.5, 8),
            mk("2026-11-08", 1, 1, 20.0, 8),
            mk("2026-11-18", 1, 1, 20.0, 10),
            mk("2026-11-26", 1, 1, 22.5, 8),
            mk("2026-12-04", 1, 1, 22.5, 9, "clean pause off chest"),
            mk("2026-12-14", 1, 1, 25.0, 8, "felt strong, left shoulder stable"),
            mk("2026-12-14", 1, 2, 25.0, 7),
            mk("2026-12-23", 1, 1, 22.5, 10),
            mk("2026-12-23", 1, 2, 25.0, 8, "controlled eccentric with full pause at bottom, upper chest fatigue before triceps"),
            mk("2026-12-23", 1, 3, 25.0, 9),
            mk("2026-12-23", 1, 4, 27.5, 7),

            // Additional dense exercises on Dec 23
            mk("2026-12-23", 2, 1, 40.0, 12),
            mk("2026-12-23", 3, 1, 40.0, 8),
            mk("2026-12-23", 3, 2, 42.5, 6),
            mk("2026-12-23", 4, 1, 40.0, 8),
            mk("2026-12-23", 5, 1, 40.0, 10),
            mk("2026-12-23", 6, 1, 17.5, 9),

            // Exercise 2 (Lat Pulldown): peak then 2 cut dips -> triggers Regression Watch
            mk("2026-12-02", 2, 1, 45.0, 12),
            mk("2026-12-12", 2, 1, 42.5, 11),
            mk("2026-12-22", 2, 1, 40.0, 10),

            // Earlier multi-week sessions for Calendar, Weekly Trend, Breakdown, and Heatmap
            mk("2026-12-22", 6, 1, 15.0, 9),
            mk("2026-12-22", 7, 1, 12.5, 10),
            mk("2026-12-22", 8, 1, 7.5, 13),
            mk("2026-12-19", 3, 1, 37.5, 8),
            mk("2026-12-19", 4, 1, 37.5, 8),
            mk("2026-12-16", 1, 1, 25.0, 8),
            mk("2026-12-16", 7, 1, 12.5, 11),
            mk("2026-12-12", 7, 1, 12.5, 9),
            mk("2026-12-08", 3, 1, 35.0, 8),
            mk("2026-12-08", 5, 1, 37.5, 12),
            mk("2026-12-03", 6, 1, 15.0, 8),
            mk("2026-11-26", 3, 1, 35.0, 5),
            mk("2026-11-18", 2, 1, 40.0, 10),
            mk("2026-11-08", 3, 1, 32.5, 8),
        )

        return raw.groupBy { it.exerciseId }
            .values
            .flatMap { WorkoutAnalytics.recalculatePrFlags(it) }
            .sortedWith(compareBy({ it.date }, { it.setOrder }, { it.id }))
            .map { set -> WorkoutSetWithExercise(set = set, exercise = exMap.getValue(set.exerciseId)) }
    }
}
