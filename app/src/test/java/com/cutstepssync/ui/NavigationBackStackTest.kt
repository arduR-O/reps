package com.cutstepssync.ui

import android.app.Application
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.navigation.NavHostController
import androidx.navigation.compose.rememberNavController
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.cutstepssync.RepsNavShell
import com.cutstepssync.RepsRoutes
import com.cutstepssync.data.db.ExerciseEntity
import com.cutstepssync.data.db.ExerciseType
import com.cutstepssync.ui.theme.RepsTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import java.time.LocalDate

@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], application = Application::class)
class NavigationBackStackTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun `back navigation walks visited tabs and sub-destinations before exiting at root Log`() {
        lateinit var navController: NavHostController
        val today = LocalDate.of(2026, 12, 23)
        val exercises = listOf(ExerciseEntity(1, "Bench Press", "Chest", ExerciseType.WEIGHT_REPS))

        composeRule.setContent {
            navController = rememberNavController()
            val snackbar = remember { SnackbarHostState() }
            RepsTheme {
                RepsNavShell(
                    navController = navController,
                    showRationaleBanner = false,
                    snackbarHostState = snackbar,
                    uiState = AppUiState(today = today, selectedDate = today),
                    exercises = exercises,
                    allSets = emptyList(),
                    templates = emptyList(),
                    bodyMetrics = emptyList(),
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
                    onFinishWorkout = { _, _ -> },
                    onSaveBodyMetric = { _, _ -> },
                    onSaveManualSleep = { _, _, _, _ -> },
                    onSelectSleepOffset = {},
                    onEnableUsageAccess = {},
                    onDismissCsvImportSummary = {},
                    onDismissSqliteImportSummary = {},
                    onImportFitNotesSqlite = {},
                    onImportWorkoutsCsv = {},
                    onExportWorkoutsCsv = {},
                    onExportRawDb = {},
                    onGrantStepPermissions = {},
                    onOpenHealthConnectPlayStore = {},
                    onSyncStepsNow = {},
                    onSyncWorkoutsNow = {},
                    onToggleWriteBack = {},
                )
            }
        }

        // Start on root Log
        assertEquals(RepsRoutes.LOG, navController.currentDestination?.route)

        // Log -> Calendar -> Stats -> Exercise Deep-Dive
        composeRule.onNodeWithText("Calendar").performClick()
        composeRule.waitForIdle()
        assertEquals(RepsRoutes.CALENDAR, navController.currentDestination?.route)

        composeRule.onNodeWithText("Stats").performClick()
        composeRule.waitForIdle()
        assertEquals(RepsRoutes.STATS, navController.currentDestination?.route)

        composeRule.runOnUiThread {
            navController.navigate(RepsRoutes.statsExercise(1L))
        }
        composeRule.waitForIdle()
        assertEquals(RepsRoutes.STATS_EXERCISE_PATTERN, navController.currentDestination?.route)

        // System Back 1: Exercise Deep-Dive -> Stats
        var popped = false
        composeRule.runOnUiThread { popped = navController.popBackStack() }
        composeRule.waitForIdle()
        assertTrue(popped)
        assertEquals(RepsRoutes.STATS, navController.currentDestination?.route)

        // System Back 2: Stats -> Calendar (does NOT exit app!)
        composeRule.runOnUiThread { popped = navController.popBackStack() }
        composeRule.waitForIdle()
        assertTrue(popped)
        assertEquals(RepsRoutes.CALENDAR, navController.currentDestination?.route)

        // System Back 3: Calendar -> Log
        composeRule.runOnUiThread { popped = navController.popBackStack() }
        composeRule.waitForIdle()
        assertTrue(popped)
        assertEquals(RepsRoutes.LOG, navController.currentDestination?.route)

        // Verify Body -> Sleep -> Back -> Body -> Data -> Back -> Body -> Back -> Log
        composeRule.onNodeWithText("Body").performClick()
        composeRule.waitForIdle()
        assertEquals(RepsRoutes.BODY, navController.currentDestination?.route)

        composeRule.runOnUiThread { navController.navigate(RepsRoutes.SLEEP) }
        composeRule.waitForIdle()
        assertEquals(RepsRoutes.SLEEP, navController.currentDestination?.route)

        composeRule.runOnUiThread { popped = navController.popBackStack() }
        composeRule.waitForIdle()
        assertTrue(popped)
        assertEquals(RepsRoutes.BODY, navController.currentDestination?.route)

        composeRule.runOnUiThread { navController.navigate(RepsRoutes.SYNC) }
        composeRule.waitForIdle()
        assertEquals(RepsRoutes.SYNC, navController.currentDestination?.route)

        composeRule.runOnUiThread { popped = navController.popBackStack() }
        composeRule.waitForIdle()
        assertTrue(popped)
        assertEquals(RepsRoutes.BODY, navController.currentDestination?.route)

        composeRule.runOnUiThread { navController.navigate(RepsRoutes.DATA) }
        composeRule.waitForIdle()
        assertEquals(RepsRoutes.DATA, navController.currentDestination?.route)

        composeRule.runOnUiThread { popped = navController.popBackStack() }
        composeRule.waitForIdle()
        assertTrue(popped)
        assertEquals(RepsRoutes.BODY, navController.currentDestination?.route)

        composeRule.runOnUiThread { popped = navController.popBackStack() }
        composeRule.waitForIdle()
        assertTrue(popped)
        assertEquals(RepsRoutes.LOG, navController.currentDestination?.route)

        // Already at root Log -> returns false (now safe to exit)
        composeRule.runOnUiThread { popped = navController.popBackStack() }
        composeRule.waitForIdle()
        assertFalse(popped)
    }

    @Test
    fun `opening exercise stats from Log then tapping Stats tab replaces detail so Back returns to Log`() {
        lateinit var navController: NavHostController
        val today = LocalDate.of(2026, 12, 23)
        val exercises = listOf(ExerciseEntity(1, "Bench Press", "Chest", ExerciseType.WEIGHT_REPS))

        composeRule.setContent {
            navController = rememberNavController()
            val snackbar = remember { SnackbarHostState() }
            RepsTheme {
                RepsNavShell(
                    navController = navController,
                    showRationaleBanner = false,
                    snackbarHostState = snackbar,
                    uiState = AppUiState(today = today, selectedDate = today),
                    exercises = exercises,
                    allSets = emptyList(),
                    templates = emptyList(),
                    bodyMetrics = emptyList(),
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
                    onFinishWorkout = { _, _ -> },
                    onSaveBodyMetric = { _, _ -> },
                    onSaveManualSleep = { _, _, _, _ -> },
                    onSelectSleepOffset = {},
                    onEnableUsageAccess = {},
                    onDismissCsvImportSummary = {},
                    onDismissSqliteImportSummary = {},
                    onImportFitNotesSqlite = {},
                    onImportWorkoutsCsv = {},
                    onExportWorkoutsCsv = {},
                    onExportRawDb = {},
                    onGrantStepPermissions = {},
                    onOpenHealthConnectPlayStore = {},
                    onSyncStepsNow = {},
                    onSyncWorkoutsNow = {},
                    onToggleWriteBack = {},
                )
            }
        }

        // Start on root Log -> jump directly into Exercise Deep-Dive -> Back pops straight to Log
        assertEquals(RepsRoutes.LOG, navController.currentDestination?.route)

        composeRule.runOnUiThread { navController.navigate(RepsRoutes.statsExercise(1L)) }
        composeRule.waitForIdle()
        assertEquals(RepsRoutes.STATS_EXERCISE_PATTERN, navController.currentDestination?.route)

        var popped = false
        composeRule.runOnUiThread { popped = navController.popBackStack() }
        composeRule.waitForIdle()
        assertTrue(popped)
        assertEquals(RepsRoutes.LOG, navController.currentDestination?.route)
    }

    @Test
    fun `opening another date in Log from Calendar does not snap selectedDate back to today`() {
        lateinit var navController: NavHostController
        val today = LocalDate.of(2026, 12, 23)
        val targetDate = LocalDate.of(2026, 12, 19)
        var observedDate by mutableStateOf(today)

        composeRule.setContent {
            navController = rememberNavController()
            val snackbar = remember { SnackbarHostState() }
            RepsTheme {
                RepsNavShell(
                    navController = navController,
                    showRationaleBanner = false,
                    snackbarHostState = snackbar,
                    uiState = AppUiState(today = today, selectedDate = observedDate),
                    exercises = emptyList(),
                    allSets = emptyList(),
                    templates = emptyList(),
                    bodyMetrics = emptyList(),
                    onSelectDate = { observedDate = it },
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
                    onFinishWorkout = { _, _ -> },
                    onSaveBodyMetric = { _, _ -> },
                    onSaveManualSleep = { _, _, _, _ -> },
                    onSelectSleepOffset = {},
                    onEnableUsageAccess = {},
                    onDismissCsvImportSummary = {},
                    onDismissSqliteImportSummary = {},
                    onImportFitNotesSqlite = {},
                    onImportWorkoutsCsv = {},
                    onExportWorkoutsCsv = {},
                    onExportRawDb = {},
                    onGrantStepPermissions = {},
                    onOpenHealthConnectPlayStore = {},
                    onSyncStepsNow = {},
                    onSyncWorkoutsNow = {},
                    onToggleWriteBack = {},
                )
            }
        }

        // Navigate Log -> Calendar -> tap day 19 -> Open in Log
        composeRule.onNodeWithText("Calendar").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("19").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Open in Log").performScrollTo().performClick()
        composeRule.waitForIdle()

        assertEquals(RepsRoutes.LOG_DATE_PATTERN, navController.currentDestination?.route)
        // Root Log's global selectedDate stays untouched (Today) so returning to Log never traps the user on a past day!
        assertEquals(today, observedDate)
        composeRule.onNodeWithText("Sat, Dec 19").assertExists()
        // Bottom navigation bar stays visible on LOG_DATE_PATTERN so user is never stranded
        composeRule.onNodeWithText("Calendar").assertExists()

        // Tapping "Today" jump pill inside LOG_DATE_PATTERN updates the header & date instead of staying frozen on Dec 19
        composeRule.onNodeWithText("Today").performClick()
        composeRule.waitForIdle()
        assertEquals(today, observedDate)
        composeRule.onNodeWithText("Today, Dec 23").assertExists()

        // System Back STILL returns cleanly to Calendar instead of exiting the app
        var popped = false
        composeRule.runOnUiThread { popped = navController.popBackStack() }
        composeRule.waitForIdle()
        assertTrue(popped)
        assertEquals(RepsRoutes.CALENDAR, navController.currentDestination?.route)
    }
}
