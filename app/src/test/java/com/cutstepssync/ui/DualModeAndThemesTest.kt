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
import com.cutstepssync.notifications.WorkoutLiveNotification
import com.cutstepssync.ui.screens.LogScreen
import com.cutstepssync.ui.screens.SettingsScreen
import com.cutstepssync.ui.screens.ThemeStudioScreen
import com.cutstepssync.ui.share.WorkoutPosterRenderer
import com.cutstepssync.ui.theme.AmbientThemeStyle
import com.cutstepssync.ui.theme.CompanionCosmeticId
import com.cutstepssync.ui.theme.CompanionExerciseStyle
import com.cutstepssync.ui.theme.GymCompanionId
import com.cutstepssync.ui.theme.GyroParallaxFilter
import com.cutstepssync.ui.theme.RainPhysics
import com.cutstepssync.ui.theme.RepsPaletteId
import com.cutstepssync.ui.theme.RepsPalettes
import com.cutstepssync.ui.theme.RepsTheme
import com.cutstepssync.ui.theme.RepsThemeCategory
import com.cutstepssync.ui.theme.ThemeMotionLevel
import com.cutstepssync.ui.theme.evaluateCompanionMilestones
import kotlin.math.abs
import kotlin.math.hypot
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
    fun `all 12 curated palettes pass WCAG contrast ratios and legacy theme IDs migrate safely`() {
        assertEquals(12, RepsPaletteId.CURATED_ENTRIES.size)
        assertEquals(12, RepsPaletteId.entries.size) // 12 curated palettes
        assertEquals(9, RepsPaletteId.CURATED_ENTRIES.count { it.isAnimated && it.ambientStyle != AmbientThemeStyle.NONE })
        assertEquals(3, RepsPaletteId.CURATED_ENTRIES.count { it.matchesCategory(RepsThemeCategory.MINIMAL) })
        assertEquals(3, RepsPaletteId.CURATED_ENTRIES.count { it.isLight })
        assertEquals(3, RepsPaletteId.CURATED_ENTRIES.count { it.matchesCategory(RepsThemeCategory.LIGHT) })
        assertTrue(RepsPaletteId.PAPER.isLight)
        assertTrue(RepsPaletteId.SUNLIT_DUNES.isLight && RepsPaletteId.SUNLIT_DUNES.isAnimated)
        assertTrue(RepsPaletteId.AERIAL_TIDE.isLight && RepsPaletteId.AERIAL_TIDE.isAnimated)
        assertTrue(RepsPaletteId.AURORA_FJORD.isAnimated && !RepsPaletteId.AURORA_FJORD.isLight)
        assertTrue(RepsPaletteId.LIQUID_PRISM.isAnimated && !RepsPaletteId.LIQUID_PRISM.isLight)
        assertEquals(AmbientThemeStyle.SUNLIGHT, RepsPaletteId.PAPER.ambientStyle)
        assertEquals(RepsPaletteId.CARBON, RepsPaletteId.fromId("monochrome"))
        assertEquals(RepsPaletteId.AURORA_FJORD, RepsPaletteId.fromId("aurora"))
        assertEquals(RepsPaletteId.TOKYO_RAIN, RepsPaletteId.fromId("ascii"))
        assertEquals(RepsPaletteId.TOKYO_RAIN, RepsPaletteId.fromId("matrix"))
        assertEquals(RepsPaletteId.TOKYO_RAIN, RepsPaletteId.fromId("slate"))
        assertEquals(RepsPaletteId.STARFIELD, RepsPaletteId.fromId("topo"))
        assertEquals(RepsPaletteId.SUNLIT_DUNES, RepsPaletteId.fromId("ember"))
        assertEquals(6, GymCompanionId.entries.size) // NONE + 5 pixel companions

        RepsPaletteId.CURATED_ENTRIES.forEach { id ->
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
    fun `Tokyo Rain physics keeps streaks collinear with velocity, fast crossing times, and impact-coupled ripples`() {
        val width = 1080f
        val height = 2400f
        val topStartY = -200f
        val waterLineY = height * 0.72f
        var sawFalling = 0
        var sawSplashing = 0

        RainPhysics.SEEDS.forEach { seed ->
            var matchedAtImpact = false
            // Sample 100 time slices over 2 seconds to exercise both falling and splash phases
            for (step in 0 until 100) {
                val t = 10.0 + step * 0.02
                val eval = RainPhysics.evaluateDrop(
                    seed = seed,
                    elapsedSec = t,
                    width = width,
                    height = height,
                    topStartY = topStartY,
                    waterLineY = waterLineY,
                    previewMode = false,
                )
                assertTrue("vy must be downward", eval.vyPxPerSec > 0f)
                assertEquals(
                    "vx/vy ratio must equal wind slope",
                    RainPhysics.WIND_SLOPE,
                    eval.vxPxPerSec / eval.vyPxPerSec,
                    1e-4f,
                )
                // Crossing time from top to wet street must feel brisk (~0.40s..1.25s), never floaty
                val crossingSec = (eval.hitY - topStartY) / eval.vyPxPerSec
                assertTrue("seed ${seed.index} crossingSec=$crossingSec out of brisk rain range", crossingSec in 0.40f..1.25f)

                if (eval.isFalling) {
                    sawFalling++
                    val dx = eval.headX - eval.tailX
                    val dy = eval.headY - eval.tailY
                    val streakLen = hypot(dx.toDouble(), dy.toDouble()).toFloat()
                    val velLen = hypot(eval.vxPxPerSec.toDouble(), eval.vyPxPerSec.toDouble()).toFloat()
                    assertTrue("streak length must be positive", streakLen > 1f)
                    val crossSin = abs((dx * eval.vyPxPerSec - dy * eval.vxPxPerSec) / (streakLen * velLen))
                    assertTrue("streak must be collinear with velocity vector (sin=$crossSin)", crossSin < 1e-3f)
                }
                if (eval.isSplashing) {
                    sawSplashing++
                    assertTrue("splash hitY must land on wet street", eval.hitY >= waterLineY && eval.hitY <= height)
                    assertTrue("splashProgress in [0,1]", eval.splashProgress in 0f..1f)
                    matchedAtImpact = true
                }
            }
            if (seed.hasRipple) {
                assertTrue("ripple-enabled seed ${seed.index} must enter splash phase within 2s", matchedAtImpact)
            }
        }
        assertTrue("expected falling samples", sawFalling > 500)
        assertTrue("expected impact-coupled splash samples", sawSplashing > 100)
    }

    @Test
    fun `theme palette, motion level, and gym companion persist in SyncPreferences and round-trip through App Config CSV`() {
        val prefs = SyncPreferences(app)
        prefs.setThemePaletteId("sakura")
        prefs.setThemeMotionLevel("vivid")
        prefs.setGymCompanionId("capy_bro")

        val state = prefs.load()
        assertEquals("sakura", state.themePaletteId)
        assertEquals("vivid", state.themeMotionLevel)
        assertEquals("capy_bro", state.gymCompanionId)

        // Invalid values are ignored instead of corrupting preferences
        prefs.setThemePaletteId("unknown_theme")
        prefs.setThemeMotionLevel("turbo_invalid")
        prefs.setGymCompanionId("dragon_invalid")
        assertEquals("sakura", prefs.load().themePaletteId)
        assertEquals("vivid", prefs.load().themeMotionLevel)
        assertEquals("capy_bro", prefs.load().gymCompanionId)

        // Legacy theme IDs migrate cleanly instead of failing
        prefs.setThemePaletteId("aurora")
        assertEquals("aurora_fjord", prefs.load().themePaletteId)

        // All 13 palette IDs (12 curated + custom) and all 6 companion IDs are accepted
        RepsPaletteId.entries.forEach { id ->
            prefs.setThemePaletteId(id.id)
            assertEquals(id.id, prefs.load().themePaletteId)
        }
        GymCompanionId.entries.forEach { comp ->
            prefs.setGymCompanionId(comp.id)
            assertEquals(comp.id, prefs.load().gymCompanionId)
        }

        prefs.setThemePaletteId("sunlit_dunes")
        prefs.setThemeMotionLevel("vivid")
        prefs.setGymCompanionId("capy_bro")
        prefs.setCompanionCosmeticId("iron_crown")
        prefs.setGyroParallaxEnabled(true)
        prefs.setLiveWorkoutNotificationEnabled(true)
        assertFalse(prefs.load().guidedSessionsEnabled)
        prefs.setGuidedSessionsEnabled(true)
        assertTrue(prefs.load().guidedSessionsEnabled)
        assertEquals("iron_crown", prefs.load().companionCosmeticId)
        assertTrue(prefs.load().gyroParallaxEnabled)
        assertTrue(prefs.load().liveWorkoutNotificationEnabled)

        val csv = RepsCsvSchemas.exportAppConfig(prefs.load(), includeSecrets = false, includeWebhookUrl = false)
        val parsed = RepsCsvSchemas.parseAppConfig(csv)
        assertEquals("sunlit_dunes", parsed.valuesByKey[RepsCsvSchemas.KEY_THEME_PALETTE])
        assertEquals("vivid", parsed.valuesByKey[RepsCsvSchemas.KEY_THEME_MOTION])
        assertEquals("capy_bro", parsed.valuesByKey[RepsCsvSchemas.KEY_GYM_COMPANION])
        assertEquals("iron_crown", parsed.valuesByKey[RepsCsvSchemas.KEY_COMPANION_COSMETIC])
        assertEquals("true", parsed.valuesByKey[RepsCsvSchemas.KEY_GYRO_PARALLAX])
        assertEquals("true", parsed.valuesByKey[RepsCsvSchemas.KEY_LIVE_WORKOUT_NOTIFICATION])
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

        // Pick Bento companion from the 5-up strip -> Motion control unlocks so user can control companion motion!
        composeRule.onNodeWithText("Bento").assertIsDisplayed().performClick()
        composeRule.waitForIdle()
        assertEquals(GymCompanionId.IRON_CAT, pickedCompanion)
        // Yuzu (5th companion) is also visible above the fold
        composeRule.onNodeWithText("Yuzu").assertIsDisplayed()
        val verticalList = SemanticsMatcher.keyIsDefined(SemanticsProperties.VerticalScrollAxisRange)
        composeRule.onNode(verticalList).performScrollToNode(hasText("Vivid"))
        composeRule.onNodeWithText("Vivid").assertIsDisplayed()

        // Filter to Worlds (9) and pick Kyoto Sakura (LazyColumn virtualizes below-fold items)
        composeRule.onNode(verticalList).performScrollToNode(hasText("Worlds (9)"))
        composeRule.onNodeWithText("Worlds (9)").performClick()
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

        composeRule.onNodeWithText("Classic UI").assertIsDisplayed().performClick()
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
        assertEquals(0, composeRule.onAllNodesWithText("Classic UI").fetchSemanticsNodes().size)
    }

    @Test
    fun `GyroParallaxFilter stays continuous across inverted roll wraparound and upright portrait tilts`() {
        fun rotWithGravity(gx: Float, gy: Float, gz: Float): FloatArray = floatArrayOf(
            1f, 0f, 0f,
            0f, 1f, 0f,
            gx, gy, gz,
        )

        // Crossing +/-pi roll while face-down (gz = -1) must produce a tiny smooth delta, never a +/-1 snap
        val filterInverted = GyroParallaxFilter()
        assertEquals(null, filterInverted.step(rotWithGravity(0.04f, 0f, -0.9992f)))
        val outInverted = filterInverted.step(rotWithGravity(-0.04f, 0f, -0.9992f))
        assertTrue("expected small smooth roll delta across face-down axis, got $outInverted", outInverted != null && abs(outInverted.x) < 0.08f)
        assertTrue("expected near-zero pitch delta across face-down axis, got $outInverted", abs(outInverted!!.y) < 0.02f)

        // Crossing upright vertical (gz changing sign from +0.05 to -0.05 on a bench) stays smooth & gimbal-free
        val filterUpright = GyroParallaxFilter()
        assertEquals(null, filterUpright.step(rotWithGravity(0f, 0.9987f, 0.05f)))
        val outUpright = filterUpright.step(rotWithGravity(0f, 0.9987f, -0.05f))
        assertTrue("expected smooth upright pitch tilt without gimbal snap, got $outUpright", outUpright != null && abs(outUpright.y) in 0.01f..0.08f)

        // Legacy removed "custom" palette ID falls back gracefully to CARBON
        assertEquals(RepsPaletteId.CARBON, RepsPaletteId.parseKnownOrLegacy("custom"))
    }

    @Test
    fun `Companion milestone gear unlocks retroactively from history and maps exercises to lift styles`() {
        val squat = ExerciseEntity(1, "Barbell Back Squat", "Legs", ExerciseType.WEIGHT_REPS)
        val bench = ExerciseEntity(2, "Incline Dumbbell Bench", "Chest", ExerciseType.WEIGHT_REPS)
        val row = ExerciseEntity(3, "Pendlay Row", "Back", ExerciseType.WEIGHT_REPS)
        val curl = ExerciseEntity(4, "EZ-Bar Curl", "Arms", ExerciseType.WEIGHT_REPS)
        val ohp = ExerciseEntity(5, "Overhead Press", "Shoulders", ExerciseType.WEIGHT_REPS)

        assertEquals(CompanionExerciseStyle.SQUAT, CompanionExerciseStyle.fromExercise(squat.category, squat.name))
        assertEquals(CompanionExerciseStyle.BENCH, CompanionExerciseStyle.fromExercise(bench.category, bench.name))
        assertEquals(CompanionExerciseStyle.ROW, CompanionExerciseStyle.fromExercise(row.category, row.name))
        assertEquals(CompanionExerciseStyle.CURL, CompanionExerciseStyle.fromExercise(curl.category, curl.name))
        assertEquals(CompanionExerciseStyle.OVERHEAD, CompanionExerciseStyle.fromExercise(ohp.category, ohp.name))

        val emptyStatus = evaluateCompanionMilestones(emptyList())
        assertEquals(setOf(CompanionCosmeticId.NONE), emptyStatus.unlocked)

        // 55 sets @ 100kg x 5 (27,500 kg tonnage, 6 PRs, 100 kg heaviest lift) unlocks all 4 milestone pieces!
        val bigHistory = (1..55).map { idx ->
            WorkoutSetWithExercise(
                set = WorkoutSetEntity(
                    id = idx.toLong(),
                    date = "2026-12-01",
                    exerciseId = 1,
                    setOrder = idx,
                    weightKg = 100.0,
                    reps = 5,
                    isE1rmPr = idx <= 6,
                ),
                exercise = squat,
            )
        }
        val earned = evaluateCompanionMilestones(bigHistory)
        assertTrue(CompanionCosmeticId.CHALK_CLOUD in earned.unlocked)
        assertTrue(CompanionCosmeticId.LIFTING_BELT in earned.unlocked)
        assertTrue(CompanionCosmeticId.GOLD_HEADBAND in earned.unlocked)
        assertTrue(CompanionCosmeticId.IRON_CROWN in earned.unlocked)
    }

    @Test
    fun `Relative Strength and IPF DOTS track cut-phase strength preservation accurately`() {
        // 100 kg lifter lifting 100 kg -> DOTS = 100 * (500 / 812.32688) ≈ 61.55
        val dots100 = WorkoutAnalytics.calculateDotsScore(100.0, 100.0)
        assertEquals(61.55, dots100, 0.15)
        assertEquals(0.0, WorkoutAnalytics.calculateDotsScore(0.0, 100.0), 0.001)

        // Same 100 kg x 5 (116.67 kg e1RM) while cutting from 104 kg -> 98 kg increases Relative 1RM & DOTS!
        val sets = listOf(
            WorkoutSetEntity(1, "2026-11-01", 1, 1, 100.0, 5),
            WorkoutSetEntity(2, "2026-12-15", 1, 1, 100.0, 5),
        )
        val body = listOf(
            BodyMetricEntity(date = "2026-11-01", weightKg = 104.0),
            BodyMetricEntity(date = "2026-12-14", weightKg = 98.0),
        )
        val points = WorkoutAnalytics.buildExerciseSessionPoints(sets, body)
        assertEquals(2, points.size)
        assertTrue(points[1].relative1Rm!! > points[0].relative1Rm!!)
        assertTrue(points[1].dotsScore!! > points[0].dotsScore!!)

        val summary = WorkoutAnalytics.buildRelativeStrengthSummary(points)!!
        assertTrue(summary.relativeDeltaRatio!! > 0.05)
        assertEquals(-6.0, summary.bodyWeightDeltaKg!!, 0.01)
    }

    @Test
    fun `WorkoutLiveNotification formats clean lockscreen strings and WorkoutPosterRenderer renders 1080x1350 bitmaps`() {
        assertEquals("Last 80 kg × 8 · 3 sets today", WorkoutLiveNotification.formatSummaryLine(80.0, 8, 3, false))
        assertEquals("PR! 82.5 kg × 8 · 4 sets today", WorkoutLiveNotification.formatSummaryLine(82.5, 8, 4, true))
        assertEquals("+ Repeat 80×8", WorkoutLiveNotification.formatRepeatActionLabel(80.0, 8))
        assertEquals("+ Repeat BW×12", WorkoutLiveNotification.formatRepeatActionLabel(null, 12))

        val ex = ExerciseEntity(1, "Barbell Bench Press", "Chest", ExerciseType.WEIGHT_REPS)
        val today = LocalDate.of(2026, 12, 31)
        val sets = listOf(
            WorkoutSetWithExercise(WorkoutSetEntity(1, today.toString(), 1, 1, 80.0, 8, isE1rmPr = true), ex),
        )
        val sixExercises = (1..6).map { i ->
            val exItem = ExerciseEntity(i.toLong(), "Exercise $i", "Chest", ExerciseType.WEIGHT_REPS)
            WorkoutSetWithExercise(
                WorkoutSetEntity(i.toLong(), today.toString(), i.toLong(), 1, 60.0 + i * 5.0, 8, isE1rmPr = (i == 6)),
                exItem,
            )
        }
        val sessionBmp = WorkoutPosterRenderer.renderSessionPoster(
            date = today,
            daySets = sixExercises,
            summary = WorkoutAnalytics.summarizeSession(today.toString(), sixExercises),
            palette = RepsPalettes.AURORA_FJORD,
            templateName = "Push A",
        )
        assertEquals(1080, sessionBmp.width)
        assertEquals(1350, sessionBmp.height)
        sessionBmp.recycle()

        // Changing live weather city must clear cached weather code & temperature immediately
        val wxPrefs = SyncPreferences(app)
        wxPrefs.setLiveWeatherCity("Bengaluru")
        wxPrefs.saveWeatherCache(weatherCode = 2, tempC = 24.5f, updatedMs = System.currentTimeMillis())
        assertEquals(2, wxPrefs.load().cachedWeatherCode)
        assertEquals(24.5f, wxPrefs.load().cachedWeatherTempC)
        wxPrefs.setLiveWeatherCity("Tokyo")
        assertEquals(0, wxPrefs.load().cachedWeatherCode)
        assertEquals(null, wxPrefs.load().cachedWeatherTempC)
        wxPrefs.setLiveWeatherCity("")

        val blockBmp = WorkoutPosterRenderer.renderCutBlockPoster(
            today = today,
            timeframeLabel = "90D",
            summary = WorkoutAnalytics.buildOverviewSummary(sets, today, 90),
            allSets = sets,
            bodyMetrics = listOf(
                BodyMetricEntity(date = "2026-11-01", weightKg = 105.0),
                BodyMetricEntity(date = "2026-12-31", weightKg = 102.2),
            ),
            daysBack = 90,
            palette = RepsPalettes.LIQUID_PRISM,
        )
        assertEquals(1080, blockBmp.width)
        assertEquals(1350, blockBmp.height)
        blockBmp.recycle()
    }

    @Test
    fun `all 5 companions 24x24 sprites and 11x10 emote bubbles have exact dimensions and valid palette glyphs across all worlds`() {
        val companions = GymCompanionId.entries.filter { it != GymCompanionId.NONE }
        assertEquals(5, companions.size)
        // Legacy pixel_shiba migrates safely to EMBER_DRAKE (Kip)
        assertEquals(GymCompanionId.EMBER_DRAKE, GymCompanionId.fromId("pixel_shiba"))

        companions.forEach { comp ->
            val rawFrames = com.cutstepssync.ui.theme.PixelPetSprites.rawFramesFor(comp)
            assertEquals(
                "companion ${comp.id} must define every PetSpritePose",
                com.cutstepssync.ui.theme.PetSpritePose.entries.size,
                rawFrames.size,
            )
            RepsPaletteId.CURATED_ENTRIES.forEach { palId ->
                val pal = RepsPalettes.forId(palId)
                val map = com.cutstepssync.ui.theme.PixelPetSprites.paletteMapFor(comp, pal, palId.ambientStyle)
                rawFrames.forEach { (pose, rows) ->
                    assertEquals("${comp.id}/$pose row count", 24, rows.size)
                    rows.forEachIndexed { y, row ->
                        assertEquals("${comp.id}/$pose row $y width", 24, row.length)
                        row.forEach { ch ->
                            if (ch != '.') {
                                assertTrue("${comp.id}/$pose/${palId.id} unmapped char '$ch'", map.containsKey(ch))
                            }
                        }
                    }
                }
            }
            val baked = com.cutstepssync.ui.theme.PixelPetSprites.bakeAtlas(comp, RepsPalettes.AURORA_FJORD, AmbientThemeStyle.AURORA_FJORD)
            assertEquals(24, baked.gridW)
            assertEquals(24, baked.gridH)
        }

        com.cutstepssync.ui.theme.PixelEmoteSprites.RAW_GLYPHS.forEach { (kind, rows) ->
            assertEquals("emote $kind height", 10, rows.size)
            rows.forEachIndexed { y, row -> assertEquals("emote $kind row $y width", 11, row.length) }
            val bmp = com.cutstepssync.ui.theme.PixelEmoteSprites.getBitmap(kind, Color(0xFFE8A43C))
            assertTrue("emote $kind must bake bitmap", bmp != null && bmp.width == 11 && bmp.height == 10)
        }
    }

    @Test
    fun `CompanionDirector enforces priority, decay, and 15s working timeout`() {
        val dir = com.cutstepssync.ui.theme.CompanionDirectorState()
        dir.emit(com.cutstepssync.ui.theme.CompanionEventKind.SYNC_STARTED, nowUptimeMs = 1_000L)
        assertEquals(com.cutstepssync.ui.theme.CompanionEventKind.SYNC_STARTED, dir.resolveActiveEvent(2_000L).kind)
        // Hard 15s safety timeout prevents stuck working spinner
        assertEquals(com.cutstepssync.ui.theme.CompanionEventKind.NONE, dir.resolveActiveEvent(20_000L).kind)

        // PR beats lower-priority template load while PR is fresh
        dir.emit(com.cutstepssync.ui.theme.CompanionEventKind.PR_HIT, nowUptimeMs = 30_000L)
        dir.emit(com.cutstepssync.ui.theme.CompanionEventKind.TEMPLATE_LOADED, nowUptimeMs = 30_400L)
        assertEquals(com.cutstepssync.ui.theme.CompanionEventKind.PR_HIT, dir.resolveActiveEvent(30_500L).kind)
        assertEquals(com.cutstepssync.ui.theme.CompanionEventKind.NONE, dir.resolveActiveEvent(33_000L).kind)
    }

    @Test
    fun `BeatLastCue targets beating previous session and WarmupLadder snaps cleanly to available plates`() {
        val bench = ExerciseEntity(1, "Barbell Bench Press", "Chest", ExerciseType.WEIGHT_REPS)
        val sets = listOf(
            WorkoutSetEntity(1, "2026-12-20", 1, 1, 80.0, 8),
            WorkoutSetEntity(2, "2026-12-20", 1, 2, 80.0, 7),
        )
        val cueBefore = WorkoutAnalytics.buildBeatLastCue(bench, sets, "2026-12-24", targetRepsMax = 10)!!
        assertEquals("Last 80 kg × 8", cueBefore.lastSummary)
        assertEquals("Next: ×9", cueBefore.nextTarget)
        assertFalse(cueBefore.alreadyBeatenToday)

        // Once top of target rep range (8) is hit, suggests clean weight bump instead of infinite reps
        val cueAtCap = WorkoutAnalytics.buildBeatLastCue(bench, sets, "2026-12-24", targetRepsMax = 8)!!
        assertEquals("Next: 82.5 kg", cueAtCap.nextTarget)

        // Logging 80 x 9 today marks Beat last ✓!
        val withTodayBeat = sets + WorkoutSetEntity(3, "2026-12-24", 1, 1, 80.0, 9)
        val cueAfter = WorkoutAnalytics.buildBeatLastCue(bench, withTodayBeat, "2026-12-24", targetRepsMax = 10)!!
        assertTrue(cueAfter.alreadyBeatenToday)
        assertEquals("Beat last ✓", cueAfter.nextTarget)

        // Warmup ladder for 100 kg on 20 kg bar -> Bar (20), 50x5, 70x3, 85x2, Work 100
        val ramp = WorkoutAnalytics.buildWarmupLadder(100.0, barWeightKg = 20.0)
        assertEquals(5, ramp.size)
        assertEquals(20.0, ramp.first().weightKg, 0.01)
        assertEquals(100.0, ramp.last().weightKg, 0.01)
        assertTrue(ramp.zipWithNext().all { (a, b) -> a.weightKg < b.weightKg })

        // Widget formatter handles populated & empty states cleanly
        val wSnap = com.cutstepssync.widget.RepsCutStatusWidgetProvider.formatWidgetSnapshot(8420L, 7.5, 4, 102.2)
        assertEquals("8,420", wSnap.stepsLabel)
        assertEquals("7.5h", wSnap.sleepLabel)
        assertEquals("4 / 7d", wSnap.workoutsLabel)
        assertEquals("102.2 kg", wSnap.weightLabel)
    }

    @Test
    fun `All 9 AGSL shaders pass strict Vulkan SkSL safety, OLED dither, and premul invariants`() {
        val sources = com.cutstepssync.ui.theme.WorldShaderEffect.allAgslShaderSources()
        assertEquals("Expected all 9 animated worlds to have GPU AGSL shaders", 9, sources.size)

        val smoothstepLiteralRe = Regex("""smoothstep\(\s*(-?\d+(?:\.\d+)?)\s*,\s*(-?\d+(?:\.\d+)?)\s*,""")
        sources.forEach { (style, src) ->
            val codeOnly = src.lines().joinToString("\n") { line -> line.substringBefore("//") }
            assertFalse("$style shader must never call pow() (Vulkan NaN UB on negative base)", codeOnly.contains("pow("))
            assertTrue("$style shader must include OLED dithering", codeOnly.contains("oledDither("))
            assertTrue("$style shader must bind v5 scroll/circadian/weather uniforms",
                codeOnly.contains("uScrollVel") && codeOnly.contains("uDayWarmth") && codeOnly.contains("uWeather"))
            assertTrue(
                "$style shader must use premulOut() or opaque 1.0 alpha output",
                codeOnly.contains("premulOut(") || codeOnly.contains(", 1.0);"),
            )
            smoothstepLiteralRe.findAll(codeOnly).forEach { match ->
                val e0 = match.groupValues[1].toDouble()
                val e1 = match.groupValues[2].toDouble()
                assertTrue(
                    "$style has inverted smoothstep($e0, $e1) which is UB in SPIR-V",
                    e0 < e1,
                )
            }
        }
    }

    @Test
    fun `World events, companion director schedulers, and merged muscle heatmap filters behave deterministically`() {
        val worldEvents = com.cutstepssync.ui.theme.AmbientWorldEventState()
        assertEquals(0L, worldEvents.remainingBurstDurationMs(10_000L))
        worldEvents.triggerTouchRipple(androidx.compose.ui.geometry.Offset(0.5f, 0.8f))
        assertTrue(worldEvents.remainingBurstDurationMs() > 0L)

        val dir = com.cutstepssync.ui.theme.CompanionDirectorState()
        dir.emit(com.cutstepssync.ui.theme.CompanionEventKind.PR_HIT, nowUptimeMs = 5_000L)
        assertEquals(2000L, dir.remainingActiveEventMs(5_500L))
        assertEquals(0L, dir.remainingActiveEventMs(8_000L))

        // Merged Legs region matches both Quads and Hamstrings exercises!
        val quads = ExerciseEntity(10, "Hack Squat", "Quads", ExerciseType.WEIGHT_REPS)
        val hams = ExerciseEntity(11, "Romanian Deadlift", "Hamstrings", ExerciseType.WEIGHT_REPS)
        val chest = ExerciseEntity(12, "Bench Press", "Chest", ExerciseType.WEIGHT_REPS)
        val today = LocalDate.of(2026, 12, 31)
        val sets = listOf(
            WorkoutSetWithExercise(WorkoutSetEntity(1, today.toString(), 10, 1, 100.0, 8), quads),
            WorkoutSetWithExercise(WorkoutSetEntity(2, today.toString(), 11, 1, 110.0, 8), hams),
            WorkoutSetWithExercise(WorkoutSetEntity(3, today.toString(), 12, 1, 80.0, 8), chest),
        )
        val filteredLegs = WorkoutAnalytics.buildTopExercisesBreakdown(
            allSets = sets,
            today = today,
            daysBack = 30L,
            metric = com.cutstepssync.domain.analytics.BreakdownMetric.SETS,
            categoryFilter = "Legs",
        )
        assertEquals(2, filteredLegs.size)
        assertEquals(setOf("Hack Squat", "Romanian Deadlift"), filteredLegs.map { it.exercise.name }.toSet())
    }

    @Test
    fun `v5 engines verify slot-aware BeatLast, Cut Intelligence, QuickSet parser, Sheet pull, Circadian, Weather, Scroll & Tile`() {
        // 1. Slot-aware Beat-Last (Top-Set 100x6 + Back-Off 85x8)
        val bench = ExerciseEntity(1, "Bench Press", "Chest", ExerciseType.WEIGHT_REPS)
        val topAndBackoff = listOf(
            WorkoutSetEntity(1, "2026-12-20", 1, 1, 100.0, 6),
            WorkoutSetEntity(2, "2026-12-20", 1, 2, 85.0, 8),
            WorkoutSetEntity(3, "2026-12-20", 1, 3, 85.0, 8),
        )
        val cueSlot0 = WorkoutAnalytics.buildBeatLastCue(bench, topAndBackoff, "2026-12-24", targetRepsMax = 8, nextSetIndex = 0)!!
        assertEquals("Top set last 100 kg × 6", cueSlot0.lastSummary)
        assertEquals("Next: ×7", cueSlot0.nextTarget)
        val cueSlot1 = WorkoutAnalytics.buildBeatLastCue(bench, topAndBackoff, "2026-12-24", targetRepsMax = 10, nextSetIndex = 1)!!
        assertEquals("Back-off 2 last 85 kg × 8", cueSlot1.lastSummary)
        assertEquals("Next: ×9", cueSlot1.nextTarget)

        // 2. Chalky-hands quick-string parser
        assertEquals(82.5, WorkoutAnalytics.parseQuickSetInput("82.5x8")!!.weightKg!!, 0.01)
        assertEquals(8, WorkoutAnalytics.parseQuickSetInput("82.5 for 8")!!.reps)
        assertEquals(100.0, WorkoutAnalytics.parseQuickSetInput("100 kg 5")!!.weightKg!!, 0.01)
        assertEquals(12, WorkoutAnalytics.parseQuickSetInput("bw x 12")!!.reps)
        val same = WorkoutAnalytics.parseQuickSetInput("same", lastWeightKg = 90.0, lastReps = 6)!!
        assertEquals(90.0, same.weightKg!!, 0.01)
        assertEquals(6, same.reps)

        // 3. Cross-signal Cut Block Intelligence (BW delta, macros, sleep, Rel. 1RM retention)
        val today = LocalDate.of(2026, 12, 31)
        val body = listOf(
            com.cutstepssync.data.db.BodyMetricEntity("2026-12-10", weightKg = 100.0, sleepHours = 7.4, caloriesKcal = 1900, proteinGrams = 155.0),
            com.cutstepssync.data.db.BodyMetricEntity("2026-12-20", weightKg = 98.5, sleepHours = 7.2, caloriesKcal = 1850, proteinGrams = 160.0),
            com.cutstepssync.data.db.BodyMetricEntity("2026-12-30", weightKg = 97.0, sleepHours = 7.0, caloriesKcal = 1800, proteinGrams = 162.0),
        )
        val liftHistory = listOf(
            WorkoutSetWithExercise(WorkoutSetEntity(1, "2026-12-10", 1, 1, 100.0, 6), bench),
            WorkoutSetWithExercise(WorkoutSetEntity(2, "2026-12-30", 1, 1, 100.0, 6), bench),
        )
        val intel = WorkoutAnalytics.buildCutBlockIntelligence(liftHistory, body, today, 30L, "30D")!!
        assertTrue(intel.weightDeltaKg!! < 0.0)
        assertEquals(1, intel.evaluatedLiftsCount)
        assertEquals(1, intel.retainedLiftsCount)
        assertTrue(intel.avgRelStrengthPctDelta!! > 2.0) // Same lift at -3 kg BW -> higher Rel. 1RM!
        assertEquals(1850, intel.avgCaloriesKcal)

        // 4. Bidirectional Sheet Pull JSON parser
        val pulled = com.cutstepssync.WebhookClient.parsePulledBodyRows(
            """{"ok":true,"rows":[{"date":"2026-12-30","weight_kg":97.2,"kcal":1820,"protein_g":158.5}]}""",
        )!!
        assertEquals(1, pulled.size)
        assertEquals(97.2, pulled[0].weightKg!!, 0.01)
        assertEquals(1820, pulled[0].caloriesKcal)
        assertEquals(158.5, pulled[0].proteinGrams!!, 0.01)

        // 5. Circadian solar engine, Open-Meteo weather parser, scroll inertia decay & Quick Tile subtitle
        val dawn = com.cutstepssync.ui.theme.CircadianClock.compute(java.time.LocalTime.of(6, 30))
        assertEquals(com.cutstepssync.ui.theme.CircadianPhase.DAWN, dawn.phase)
        assertTrue(dawn.warmthFactor > 0.7f)
        val lateNight = com.cutstepssync.ui.theme.CircadianClock.compute(java.time.LocalTime.of(23, 30))
        assertEquals(com.cutstepssync.ui.theme.CircadianPhase.NIGHT, lateNight.phase)
        assertTrue(lateNight.isLateNight && lateNight.nightDepth > 0.7f)

        val wx = com.cutstepssync.ui.theme.LiveWeatherClient.parseForecastJson(
            """{"current":{"weather_code":63,"temperature_2m":23.4}}""",
            "Bengaluru",
        )!!
        assertEquals(com.cutstepssync.ui.theme.WeatherAtmosphere.RAIN, wx.atmosphere)
        assertEquals(23.4f, wx.tempC!!, 0.05f)

        val worldEvents = com.cutstepssync.ui.theme.AmbientWorldEventState()
        worldEvents.recordScrollDelta(110f, nowUptimeMs = 10_000L)
        assertTrue(worldEvents.currentScrollVelocity(10_050L) > 0.5f)
        assertEquals(0f, worldEvents.currentScrollVelocity(13_000L), 0.001f)

        assertEquals("6 sets · 8,420 steps", com.cutstepssync.widget.RepsQuickLogTileService.formatTileSubtitle(8420L, 6))
        assertEquals("Log Workout", com.cutstepssync.widget.RepsQuickLogTileService.formatTileSubtitle(null, 0))
    }
}
