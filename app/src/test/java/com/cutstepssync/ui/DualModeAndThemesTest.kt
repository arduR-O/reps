package com.cutstepssync.ui

import android.app.Application
import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.test.swipeUp
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.cutstepssync.PersistedSyncState
import com.cutstepssync.SyncPreferences
import com.cutstepssync.WebhookClient
import com.cutstepssync.data.csv.RepsCsvSchemas
import com.cutstepssync.data.db.ExerciseEntity
import com.cutstepssync.data.db.ExerciseType
import com.cutstepssync.data.db.TemplateEntity
import com.cutstepssync.data.db.TemplateExerciseEntity
import com.cutstepssync.data.db.TemplateExerciseWithDetail
import com.cutstepssync.data.db.TemplateWithExercises
import com.cutstepssync.data.db.WorkoutSetEntity
import com.cutstepssync.data.db.WorkoutSetWithExercise
import com.cutstepssync.domain.analytics.WorkoutTimeAndText
import com.cutstepssync.ui.screens.LogScreen
import com.cutstepssync.ui.screens.SettingsScreen
import com.cutstepssync.ui.screens.ThemeStudioScreen
import com.cutstepssync.ui.theme.AmbientThemeStyle
import com.cutstepssync.ui.theme.GymCompanionId
import com.cutstepssync.ui.theme.RepsPaletteId
import com.cutstepssync.ui.theme.RepsPalettes
import com.cutstepssync.ui.theme.RepsTheme
import com.cutstepssync.ui.theme.ThemeMotionLevel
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
class DualModeAndThemesTest {

    @get:Rule
    val composeRule = createComposeRule()

    private val app: Context
        get() = ApplicationProvider.getApplicationContext()

    private fun contrastRatio(fg: Color, bg: Color): Float {
        val l1 = maxOf(fg.luminance(), bg.luminance())
        val l2 = minOf(fg.luminance(), bg.luminance())
        return (l1 + 0.05f) / (l2 + 0.05f)
    }

    private fun displayedNodeWithText(text: String): SemanticsNodeInteraction {
        val all = composeRule.onAllNodesWithText(text)
        val count = all.fetchSemanticsNodes().size
        for (i in 0 until count) {
            val candidate = all[i]
            if (candidate.isDisplayed()) return candidate
        }
        throw AssertionError("No displayed node with text '$text' (found $count offscreen)")
    }

    @Test
    fun `older workout day opens in FitNotes overview showing all exercises and sets, enters sideways Session mode on tap, and returns cleanly`() {
        val today = LocalDate.of(2026, 12, 31)
        val yesterday = today.minusDays(1)
        val yKey = yesterday.toString()

        val ex1 = ExerciseEntity(1, "Bench Press", "Chest", ExerciseType.WEIGHT_REPS)
        val ex2 = ExerciseEntity(2, "Barbell Row", "Back", ExerciseType.WEIGHT_REPS)
        val ex3 = ExerciseEntity(3, "Lateral Raise", "Shoulders", ExerciseType.WEIGHT_REPS)
        val ts1 = WorkoutTimeAndText.combineDateAndMinutesToEpochMs(yKey, 19 * 60 + 5)
        val ts2 = WorkoutTimeAndText.combineDateAndMinutesToEpochMs(yKey, 19 * 60 + 20)
        val ts3 = WorkoutTimeAndText.combineDateAndMinutesToEpochMs(yKey, 19 * 60 + 40)

        val sets = listOf(
            WorkoutSetWithExercise(WorkoutSetEntity(10, yKey, 1, 1, 80.0, 8, timestamp = ts1), ex1),
            WorkoutSetWithExercise(WorkoutSetEntity(11, yKey, 1, 2, 82.5, 6, timestamp = ts1 + 180_000), ex1),
            WorkoutSetWithExercise(WorkoutSetEntity(12, yKey, 2, 1, 70.0, 10, timestamp = ts2), ex2),
            WorkoutSetWithExercise(WorkoutSetEntity(13, yKey, 3, 1, 12.5, 14, timestamp = ts3), ex3),
        )
        val selectedIds = mutableListOf<Long>()

        composeRule.setContent {
            RepsTheme(paletteId = RepsPaletteId.CARBON, companionId = GymCompanionId.IRON_CAT) {
                LogScreen(
                    today = today,
                    selectedDate = yesterday,
                    exercises = listOf(ex1, ex2, ex3),
                    allSets = sets,
                    templates = emptyList(),
                    queuedByDate = emptyMap(),
                    activeExerciseIdByDate = emptyMap(),
                    activeTemplateNameByDate = mapOf(yKey to "Upper A"),
                    hcWriteBackEnabled = false,
                    hasWriteExercisePermission = false,
                    isSyncingWorkouts = false,
                    onSelectDate = {},
                    onSelectExercise = { _, exId -> selectedIds.add(exId) },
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
        composeRule.waitForIdle()

        // Default on older day: FitNotes vertical overview showing ALL exercises & sets together
        composeRule.onNodeWithText("Upper A").assertIsDisplayed()
        composeRule.onNodeWithText("Log Sets").assertIsDisplayed()
        composeRule.onNodeWithText("Bench Press").assertIsDisplayed()
        composeRule.onNodeWithText("80 kg × 8").assertIsDisplayed()
        composeRule.onNodeWithText("Barbell Row").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("70 kg × 10").performScrollTo().assertIsDisplayed()

        // Tap Barbell Row -> opens Guided Session Mode focused on Barbell Row
        composeRule.onNodeWithText("Barbell Row").performScrollTo().performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithText("Overview").assertIsDisplayed()
        displayedNodeWithText("Save").assertIsDisplayed()
        composeRule.onNodeWithText("70 kg × 10").assertIsDisplayed()
        assertEquals(2L, selectedIds.last())

        // Swipe sideways left on the workspace -> moves to Lateral Raise (index 2)
        composeRule.onNodeWithText("70 kg × 10").performTouchInput { swipeLeft() }
        composeRule.waitForIdle()

        composeRule.onNodeWithText("12.5 kg × 14").assertIsDisplayed()
        assertEquals(3L, selectedIds.last())

        // Tap Overview -> returns to full-day FitNotes scroll view
        composeRule.onNodeWithText("Overview").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Log Sets").assertIsDisplayed()
        composeRule.onNodeWithText("80 kg × 8").assertIsDisplayed()
    }

    @Test
    fun `blank today honors opt-in Guided Sessions toggle and keeps Simple FitNotes overview by default`() {
        val today = LocalDate.of(2026, 12, 31)
        val ex1 = ExerciseEntity(1, "Incline Dumbbell Press", "Chest", ExerciseType.WEIGHT_REPS)
        val ex2 = ExerciseEntity(2, "Cable Row", "Back", ExerciseType.WEIGHT_REPS)
        val tpl = TemplateWithExercises(
            template = TemplateEntity(id = 1, name = "Push A", accentColorHex = "#E8A43C", sortOrder = 0, lastUsedDate = null),
            items = listOf(
                TemplateExerciseWithDetail(TemplateExerciseEntity(1, 1, 1, 0, 4, 8, 10), ex1),
                TemplateExerciseWithDetail(TemplateExerciseEntity(2, 1, 2, 1, 3, 10, 12), ex2),
            ),
        )

        composeRule.setContent {
            var queue by remember { mutableStateOf<Map<String, List<QueuedExerciseSlot>>>(emptyMap()) }
            var active by remember { mutableStateOf<Map<String, Long>>(emptyMap()) }
            var guided by remember { mutableStateOf(false) }
            RepsTheme(paletteId = RepsPaletteId.STARFIELD, companionId = GymCompanionId.ZEN_KOI) {
                LogScreen(
                    today = today,
                    selectedDate = today,
                    exercises = listOf(ex1, ex2),
                    allSets = emptyList(),
                    templates = listOf(tpl),
                    queuedByDate = queue,
                    activeExerciseIdByDate = active,
                    guidedSessionsEnabled = guided,
                    hcWriteBackEnabled = false,
                    hasWriteExercisePermission = false,
                    isSyncingWorkouts = false,
                    onSelectDate = {},
                    onSelectExercise = { d, exId -> active = active + (d.toString() to exId) },
                    onAddExerciseToDate = { _, _ -> },
                    onCreateAndAddExercise = { _, _, _, _ -> },
                    onCreateExerciseOnly = { _, _, _, _ -> },
                    onApplyTemplate = { d, selected, _ ->
                        queue = queue + (
                            d.toString() to selected.orderedItems.map {
                                QueuedExerciseSlot(
                                    exerciseId = it.exercise.id,
                                    targetSets = it.templateExercise.targetSets,
                                    targetReps = it.templateExercise.targetReps,
                                    targetRepsMax = it.templateExercise.targetRepsMax,
                                )
                            }
                            )
                        active = active + (d.toString() to selected.orderedItems.first().exercise.id)
                    },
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
        composeRule.waitForIdle()

        composeRule.onNodeWithText("Ready to train").assertIsDisplayed()
        // In Simple (default) mode, hero shows single Add Exercise CTA and Quick Start loads into FitNotes Overview
        assertEquals(0, composeRule.onAllNodesWithText("Start Workout").fetchSemanticsNodes().size)
        displayedNodeWithText("Add Exercise").assertIsDisplayed()
        displayedNodeWithText("Push A").assertIsDisplayed()

        // Tap Load on Push A -> stays on FitNotes Overview with rep ranges and Start CTA
        displayedNodeWithText("Load").performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithText("Start").assertIsDisplayed()
        displayedNodeWithText("4 × 8–10").assertIsDisplayed()
        displayedNodeWithText("Incline Dumbbell Press").assertIsDisplayed()

        // Tap Incline Dumbbell Press -> enters exercise logger cleanly
        displayedNodeWithText("Incline Dumbbell Press").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Overview").assertIsDisplayed()
        displayedNodeWithText("Reps (8–10)").assertIsDisplayed()
    }

    @Test
    fun `SyncPreferences setWebhookConfig restores built-in defaults on null and disables sync on empty string`() {
        val prefs = SyncPreferences(app)
        prefs.setWebhookConfig("https://example.com/custom", "custom-token")
        assertEquals("https://example.com/custom", prefs.load().webhookUrl)
        assertEquals("custom-token", prefs.load().webhookToken)

        // Local Only writes explicit empty string
        prefs.setWebhookConfig("", "")
        assertEquals("", prefs.load().webhookUrl)
        assertEquals("", prefs.load().webhookToken)

        // Default button passes (null, null) -> removes overrides and restores build defaults
        prefs.setWebhookConfig(null, null)
        assertEquals(WebhookClient.DEFAULT_ENDPOINT_URL, prefs.load().webhookUrl)
        assertEquals(WebhookClient.DEFAULT_TOKEN, prefs.load().webhookToken)
    }

    @Test
    fun `all 12 palettes pass WCAG contrast ratios and keep animated, classic, and light theme metadata consistent`() {
        assertEquals(12, RepsPaletteId.entries.size)
        assertEquals(8, RepsPaletteId.entries.count { it.isAnimated && it.ambientStyle != AmbientThemeStyle.NONE })
        assertEquals(1, RepsPaletteId.entries.count { it.isLight })
        assertTrue(RepsPaletteId.PAPER.isLight)
        assertEquals(AmbientThemeStyle.SUNLIGHT, RepsPaletteId.PAPER.ambientStyle)
        assertEquals(RepsPaletteId.ASCII, RepsPaletteId.fromId("matrix"))
        assertEquals(RepsPaletteId.TOKYO_RAIN, RepsPaletteId.fromId("slate"))

        RepsPaletteId.entries.forEach { id ->
            val p = RepsPalettes.forId(id)
            assertEquals(id, p.id)
            assertEquals(id.isLight, p.isLight)
            assertTrue("${id.id} label blank", id.label.isNotBlank())
            assertTrue("${id.id} subtitle blank", id.subtitle.isNotBlank())

            val primaryOnCanvas = contrastRatio(p.textPrimary, p.canvas)
            val primaryOnSurface = contrastRatio(p.textPrimary, p.surface)
            val secondaryOnSurface = contrastRatio(p.textSecondary, p.surface)
            val onAccentContrast = contrastRatio(p.onAccent, p.accent)
            val accentOnCanvas = contrastRatio(p.accent, p.canvas)
            val prBadgeContrast = contrastRatio(p.prAccent, p.prAccentSubtle)

            assertTrue("${id.id} textPrimary/canvas=$primaryOnCanvas", primaryOnCanvas >= 7.0f)
            assertTrue("${id.id} textPrimary/surface=$primaryOnSurface", primaryOnSurface >= 7.0f)
            assertTrue("${id.id} textSecondary/surface=$secondaryOnSurface", secondaryOnSurface >= 4.5f)
            assertTrue("${id.id} onAccent/accent=$onAccentContrast", onAccentContrast >= 4.5f)
            assertTrue("${id.id} accent/canvas=$accentOnCanvas", accentOnCanvas >= 4.5f)
            assertTrue("${id.id} prAccent/prAccentSubtle=$prBadgeContrast", prBadgeContrast >= 4.5f)
            if (p.isLight) {
                val mutedOnCanvas = contrastRatio(p.textMuted, p.canvas)
                assertTrue("${id.id} light textMuted/canvas=$mutedOnCanvas", mutedOnCanvas >= 4.5f)
            }
            if (id != RepsPaletteId.CARBON) {
                assertFalse("${id.id} accent must not collide identically with gain", p.accent == p.gain)
            }
        }
    }

    @Test
    fun `theme palette, motion level, and gym companion persist in SyncPreferences and round-trip through App Config CSV`() {
        val prefs = SyncPreferences(app)
        prefs.setThemePaletteId("sakura")
        prefs.setThemeMotionLevel("vivid")
        prefs.setGymCompanionId("iron_cat")

        val state = prefs.load()
        assertEquals("sakura", state.themePaletteId)
        assertEquals("vivid", state.themeMotionLevel)
        assertEquals("iron_cat", state.gymCompanionId)

        // Invalid values are ignored instead of corrupting preferences
        prefs.setThemePaletteId("unknown_theme")
        prefs.setThemeMotionLevel("turbo_invalid")
        prefs.setGymCompanionId("dragon_invalid")
        assertEquals("sakura", prefs.load().themePaletteId)
        assertEquals("vivid", prefs.load().themeMotionLevel)
        assertEquals("iron_cat", prefs.load().gymCompanionId)

        // All 12 palette IDs are accepted
        RepsPaletteId.entries.forEach { id ->
            prefs.setThemePaletteId(id.id)
            assertEquals(id.id, prefs.load().themePaletteId)
        }

        prefs.setThemePaletteId("aurora")
        prefs.setThemeMotionLevel("vivid")
        prefs.setGymCompanionId("zen_koi")
        assertFalse(prefs.load().guidedSessionsEnabled)
        prefs.setGuidedSessionsEnabled(true)
        assertTrue(prefs.load().guidedSessionsEnabled)

        val csv = RepsCsvSchemas.exportAppConfig(prefs.load(), includeSecrets = false, includeWebhookUrl = false)
        val parsed = RepsCsvSchemas.parseAppConfig(csv)
        assertEquals("aurora", parsed.valuesByKey[RepsCsvSchemas.KEY_THEME_PALETTE])
        assertEquals("vivid", parsed.valuesByKey[RepsCsvSchemas.KEY_THEME_MOTION])
        assertEquals("zen_koi", parsed.valuesByKey[RepsCsvSchemas.KEY_GYM_COMPANION])
        assertEquals("true", parsed.valuesByKey[RepsCsvSchemas.KEY_GUIDED_SESSIONS])
    }

    @Test
    fun `ThemeStudioScreen hides motion on static Carbon, filters categories, selects animated theme and companion, and triggers PR preview`() {
        var pickedPalette: RepsPaletteId? = null
        var pickedMotion: ThemeMotionLevel? = null
        var pickedCompanion: GymCompanionId? = null

        composeRule.setContent {
            var activePalette by remember { mutableStateOf(RepsPaletteId.CARBON) }
            var activeMotion by remember { mutableStateOf(ThemeMotionLevel.SUBTLE) }
            var activeCompanion by remember { mutableStateOf(GymCompanionId.NONE) }
            RepsTheme(
                paletteId = activePalette,
                motionLevel = activeMotion,
                companionId = activeCompanion,
            ) {
                ThemeStudioScreen(
                    activePaletteId = activePalette,
                    activeMotionLevel = activeMotion,
                    activeCompanionId = activeCompanion,
                    onSelectPalette = {
                        activePalette = it
                        pickedPalette = it
                    },
                    onSelectMotionLevel = {
                        activeMotion = it
                        pickedMotion = it
                    },
                    onSelectCompanion = {
                        activeCompanion = it
                        pickedCompanion = it
                    },
                    onBack = {},
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithText("Themes & Companions").assertIsDisplayed()
        composeRule.onNodeWithText("Incline Dumbbell Bench").assertIsDisplayed()
        // Motion control stays hidden on static Classic Carbon with companion Off
        assertEquals(0, composeRule.onAllNodesWithText("Vivid").fetchSemanticsNodes().size)

        // Pick Iron Cat companion from the 5-up strip -> Motion control unlocks so user can control companion motion!
        composeRule.onNodeWithText("Cat").assertIsDisplayed().performClick()
        composeRule.waitForIdle()
        assertEquals(GymCompanionId.IRON_CAT, pickedCompanion)
        val verticalList = SemanticsMatcher.keyIsDefined(SemanticsProperties.VerticalScrollAxisRange)
        composeRule.onNode(verticalList).performScrollToNode(hasText("Vivid"))
        composeRule.onNodeWithText("Vivid").assertIsDisplayed()

        // Filter to Animated (8) and pick Kyoto Sakura (LazyColumn virtualizes below-fold items)
        composeRule.onNode(verticalList).performScrollToNode(hasText("Animated (8)"))
        composeRule.onNodeWithText("Animated (8)").performClick()
        composeRule.waitForIdle()
        composeRule.onNode(verticalList).performScrollToNode(hasText("Kyoto Sakura"))
        composeRule.onAllNodesWithText("Kyoto Sakura").onFirst().performClick()
        composeRule.waitForIdle()
        assertEquals(RepsPaletteId.SAKURA, pickedPalette)

        // Motion control now appears immediately below live preview; tap Vivid
        composeRule.onNode(verticalList).performScrollToNode(hasText("Vivid"))
        composeRule.onNodeWithText("Vivid").performClick()
        composeRule.waitForIdle()
        assertEquals(ThemeMotionLevel.VIVID, pickedMotion)

        // Trigger interactive PR preview on live card
        composeRule.onNode(verticalList).performScrollToNode(hasText("Preview PR"))
        composeRule.onNodeWithText("Preview PR").performClick()
        composeRule.waitForIdle()
    }

    @Test
    fun `SettingsScreen groups Appearance, Training opt-ins, Sleep, Sync, and Backup with 1-tap Classic reset`() {
        var guided = true
        var openedThemes = false
        var openedBackup = false
        var resetClassic = false

        composeRule.setContent {
            var guidedState by remember { mutableStateOf(guided) }
            val state = PersistedSyncState(
                lastSyncTimestampMs = null,
                lastSyncResponse = "",
                lastSyncSucceeded = null,
                lastTodayDate = null,
                lastTodaySteps = null,
                lastYesterdayDate = null,
                lastYesterdaySteps = null,
                lastWorkoutsSyncTimestampMs = null,
                lastWorkoutsSyncResponse = "",
                lastWorkoutsSyncSucceeded = null,
                lastBodySyncTimestampMs = null,
                lastBodySyncResponse = "",
                lastBodySyncSucceeded = null,
                themePaletteId = "sakura",
                themeMotionLevel = "vivid",
                gymCompanionId = "iron_cat",
                guidedSessionsEnabled = guidedState,
            )
            RepsTheme(paletteId = RepsPaletteId.SAKURA, companionId = GymCompanionId.IRON_CAT) {
                SettingsScreen(
                    persistedSyncState = state,
                    hasUsageAccess = true,
                    onBack = {},
                    onOpenThemeStudio = { openedThemes = true },
                    onOpenSyncHub = {},
                    onOpenBackupData = { openedBackup = true },
                    onSetGuidedSessionsEnabled = {
                        guidedState = it
                        guided = it
                    },
                    onSetBarbellWeightKg = {},
                    onSetAvailablePlatesKg = {},
                    onSetSleepTargetHours = {},
                    onSelectSleepOffset = {},
                    onSetWebhookConfig = { _, _ -> },
                    onResetClassicExperience = { resetClassic = true },
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithText("Settings").assertIsDisplayed()
        composeRule.onNodeWithText("Themes & Companions").assertIsDisplayed().performClick()
        assertTrue(openedThemes)

        composeRule.onNodeWithText("Guided Sessions").assertIsDisplayed().performClick()
        composeRule.waitForIdle()
        assertFalse(guided)

        val settingsList = SemanticsMatcher.keyIsDefined(SemanticsProperties.VerticalScrollAxisRange)
        composeRule.onNode(settingsList).performScrollToNode(hasText("Backup & Data"))
        composeRule.onNodeWithText("Backup & Data").performClick()
        assertTrue(openedBackup)

        composeRule.onNodeWithText("Classic").assertIsDisplayed().performClick()
        assertTrue(resetClassic)
    }

    @Test
    fun `SettingsScreen hides Classic when on Classic Carbon even if hidden motion pref was Vivid`() {
        val state = PersistedSyncState(
            lastSyncTimestampMs = null,
            lastSyncResponse = "",
            lastSyncSucceeded = null,
            lastTodayDate = null,
            lastTodaySteps = null,
            lastYesterdayDate = null,
            lastYesterdaySteps = null,
            lastWorkoutsSyncTimestampMs = null,
            lastWorkoutsSyncResponse = "",
            lastWorkoutsSyncSucceeded = null,
            lastBodySyncTimestampMs = null,
            lastBodySyncResponse = "",
            lastBodySyncSucceeded = null,
            themePaletteId = "carbon",
            themeMotionLevel = "vivid",
            gymCompanionId = "none",
            guidedSessionsEnabled = false,
        )
        composeRule.setContent {
            RepsTheme(paletteId = RepsPaletteId.CARBON) {
                SettingsScreen(
                    persistedSyncState = state,
                    hasUsageAccess = true,
                    onBack = {},
                    onOpenThemeStudio = {},
                    onOpenSyncHub = {},
                    onOpenBackupData = {},
                    onSetBarbellWeightKg = {},
                    onSetSleepTargetHours = {},
                    onSetWebhookConfig = { _, _ -> },
                    onResetClassicExperience = {},
                )
            }
        }
        composeRule.waitForIdle()
        assertEquals(0, composeRule.onAllNodesWithText("Classic").fetchSemanticsNodes().size)
    }
}
