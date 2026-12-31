package com.cutstepssync

import android.content.Intent
import android.graphics.Color as AndroidColor
import android.graphics.drawable.ColorDrawable
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color as ComposeColor
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import androidx.health.connect.client.PermissionController
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.cutstepssync.data.db.BodyMetricEntity
import com.cutstepssync.data.db.ExerciseEntity
import com.cutstepssync.data.db.ExerciseType
import com.cutstepssync.data.db.TemplateEntity
import com.cutstepssync.data.db.TemplateExerciseEntity
import com.cutstepssync.data.db.TemplateWithExercises
import com.cutstepssync.data.db.WorkoutSetEntity
import com.cutstepssync.data.db.WorkoutSetWithExercise
import com.cutstepssync.data.sync.HealthConnectWriter
import com.cutstepssync.ui.AppUiState
import com.cutstepssync.ui.IndexedWorkoutSets
import com.cutstepssync.ui.MainViewModel
import com.cutstepssync.ui.TemplateLoadMode
import com.cutstepssync.ui.screens.BackupDataScreen
import com.cutstepssync.ui.screens.BodySyncScreen
import com.cutstepssync.ui.screens.CalendarScreen
import com.cutstepssync.ui.screens.ExerciseStatsScreen
import com.cutstepssync.ui.screens.ImportSummaryModal
import com.cutstepssync.ui.screens.LogScreen
import com.cutstepssync.ui.screens.SettingsScreen
import com.cutstepssync.ui.screens.SleepTrackerScreen
import com.cutstepssync.ui.screens.StatsOverviewScreen
import com.cutstepssync.ui.screens.SyncHubScreen
import com.cutstepssync.ui.screens.ThemeStudioScreen
import com.cutstepssync.ui.theme.AmbientThemeBackdrop
import com.cutstepssync.ui.theme.GymCompanionId
import com.cutstepssync.ui.theme.LocalAmbientBackdropActive
import com.cutstepssync.ui.theme.LocalRepsPalette
import com.cutstepssync.ui.theme.LocalThemeMotionLevel
import com.cutstepssync.ui.theme.RepsColors
import com.cutstepssync.ui.theme.RepsIcons
import com.cutstepssync.ui.theme.RepsPaletteId
import com.cutstepssync.ui.theme.RepsTheme
import com.cutstepssync.ui.theme.ThemeMotionLevel
import com.cutstepssync.ui.theme.rememberSystemReduceMotion
import kotlinx.coroutines.launch
import java.time.LocalDate

object RepsRoutes {
    const val LOG = "log"
    const val LOG_DATE_PATTERN = "log_date/{epochDay}"
    const val CALENDAR = "calendar"
    const val STATS = "stats"
    const val STATS_EXERCISE_PATTERN = "stats/exercise/{exerciseId}"
    const val BODY = "body"
    const val SLEEP = "body/sleep"
    const val SYNC = "body/sync"
    const val SETTINGS = "settings"
    const val DATA = SETTINGS
    const val BACKUP = "settings/backup"
    const val THEMES = "settings/appearance"

    fun statsExercise(exerciseId: Long): String = "stats/exercise/$exerciseId"
    fun logDate(date: LocalDate): String = "log_date/${date.toEpochDay()}"
}

private data class BottomNavTab(
    val route: String,
    val label: String,
    val icon: ImageVector,
)

private val CSV_MIME_TYPES = arrayOf("text/csv", "text/comma-separated-values", "text/plain", "*/*")

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(AndroidColor.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(AndroidColor.TRANSPARENT),
        )
        val openedForRationale = intent?.action in setOf(
            "androidx.health.ACTION_SHOW_PERMISSIONS_RATIONALE",
            Intent.ACTION_VIEW_PERMISSION_USAGE,
        )
        setContent {
            RepsAppContainer(showRationaleBanner = openedForRationale)
        }
    }
}

@Composable
private fun RepsAppContainer(
    showRationaleBanner: Boolean,
    vm: MainViewModel = viewModel(),
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }
    val navController = rememberNavController()

    val uiState by vm.uiState.collectAsStateWithLifecycle()
    val exercises by vm.exercises.collectAsStateWithLifecycle()
    val allExercises by vm.allExercises.collectAsStateWithLifecycle()
    val allSets by vm.allSets.collectAsStateWithLifecycle()
    val indexedSets by vm.indexedSets.collectAsStateWithLifecycle()
    val templates by vm.templates.collectAsStateWithLifecycle()
    val bodyMetrics by vm.bodyMetrics.collectAsStateWithLifecycle()

    val stepPermissionLauncher = rememberLauncherForActivityResult(
        contract = PermissionController.createRequestPermissionResultContract(),
    ) {
        vm.refreshHealthAndSyncStatus()
    }

    val writePermissionLauncher = rememberLauncherForActivityResult(
        contract = PermissionController.createRequestPermissionResultContract(),
    ) { granted ->
        val hasAny = HealthConnectWriter.WRITE_EXERCISE_PERMISSION in granted ||
            HealthConnectWriter.WRITE_WEIGHT_PERMISSION in granted
        vm.setHealthConnectWriteBackEnabled(hasAny)
        vm.refreshHealthAndSyncStatus()
    }

    val importSqliteLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) vm.importFitNotesSqliteFromUri(uri)
    }
    val importSmartCsvLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) vm.importSmartCsvFromUri(uri)
    }
    val importWorkoutsCsvLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) vm.importCsvFromUri(uri)
    }
    val importTemplatesCsvLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) vm.importTemplatesCsvFromUri(uri)
    }
    val importExercisesCsvLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) vm.importExercisesCsvFromUri(uri)
    }
    val importBodyCsvLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) vm.importBodyMetricsCsvFromUri(uri)
    }
    val importConfigCsvLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) vm.importAppConfigCsvFromUri(uri)
    }
    val importZipLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) vm.importAllCsvZipFromUri(uri)
    }

    val exportWorkoutsCsvLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { uri ->
        if (uri != null) vm.exportCsvToUri(uri)
    }
    val exportTemplatesCsvLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { uri ->
        if (uri != null) vm.exportTemplatesCsvToUri(uri)
    }
    val exportExercisesCsvLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { uri ->
        if (uri != null) vm.exportExercisesCsvToUri(uri)
    }
    val exportBodyCsvLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { uri ->
        if (uri != null) vm.exportBodyMetricsCsvToUri(uri)
    }
    val exportFitNotesBodyCsvLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { uri ->
        if (uri != null) vm.exportFitNotesBodyTrackerCsvToUri(uri)
    }
    val exportConfigCsvLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { uri ->
        if (uri != null) vm.exportAppConfigCsvToUri(uri)
    }
    val exportZipLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/zip")) { uri ->
        if (uri != null) vm.exportAllCsvZipToUri(uri)
    }
    val exportDbLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/octet-stream")) { uri ->
        if (uri != null) vm.exportRawDbToUri(uri)
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                vm.refreshHealthAndSyncStatus()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    LaunchedEffect(uiState.pendingBannerMessage) {
        val msg = uiState.pendingBannerMessage ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(message = msg, duration = SnackbarDuration.Short)
        vm.consumeBannerMessage()
    }

    val activePaletteId = RepsPaletteId.fromId(uiState.persistedSyncState?.themePaletteId)
    val activePalette = com.cutstepssync.ui.theme.RepsPalettes.forId(activePaletteId)
    val activeMotionLevel = ThemeMotionLevel.fromId(uiState.persistedSyncState?.themeMotionLevel)
    val activeCompanionId = GymCompanionId.fromId(uiState.persistedSyncState?.gymCompanionId)
    val reduceMotion = rememberSystemReduceMotion()
    val view = LocalView.current
    LaunchedEffect(activePaletteId) {
        val window = (context as? ComponentActivity)?.window
        if (window != null) {
            window.setBackgroundDrawable(ColorDrawable(activePalette.canvas.toArgb()))
            val controller = WindowCompat.getInsetsController(window, view)
            controller.isAppearanceLightStatusBars = activePaletteId.isLight
            controller.isAppearanceLightNavigationBars = activePaletteId.isLight
        }
    }
    RepsTheme(
        paletteId = activePaletteId,
        motionLevel = activeMotionLevel,
        companionId = activeCompanionId,
        reduceMotion = reduceMotion,
    ) {
        RepsNavShell(
        navController = navController,
        showRationaleBanner = showRationaleBanner,
        snackbarHostState = snackbarHostState,
        uiState = uiState,
        exercises = exercises,
        allExercisesIncludingArchived = allExercises,
        allSets = allSets,
        indexedSets = indexedSets,
        templates = templates,
        bodyMetrics = bodyMetrics,
        onSelectDate = vm::selectDate,
        onSelectExercise = vm::selectExerciseForDate,
        onSetSessionMode = vm::setSessionModeForDate,
        onAddExerciseToDate = vm::addExerciseToDateQueue,
        onRemoveExerciseFromDate = { date, exerciseId ->
            val exName = exercises.firstOrNull { it.id == exerciseId }?.name
                ?: allSets.firstOrNull { it.exercise.id == exerciseId }?.exercise?.name
                ?: "exercise"
            val removed = vm.removeExerciseFromDateQueue(date, exerciseId)
            if (removed != null) {
                scope.launch {
                    val res = snackbarHostState.showSnackbar(
                        message = "Removed $exName",
                        actionLabel = "Undo",
                        duration = SnackbarDuration.Short,
                    )
                    if (res == SnackbarResult.ActionPerformed) {
                        vm.restoreExerciseToDateQueue(date, removed.first, removed.second)
                    }
                }
            }
        },
        onRemoveExerciseWithSetsFromDate = { date, exerciseId, onInlineUndo ->
            val exName = exercises.firstOrNull { it.id == exerciseId }?.name
                ?: allSets.firstOrNull { it.exercise.id == exerciseId }?.exercise?.name
                ?: "exercise"
            vm.removeExerciseWithSetsUndoable(date, exerciseId) { slot, origIdx, deletedSets ->
                val msg = if (deletedSets.isEmpty()) {
                    "Removed $exName"
                } else {
                    val setWord = if (deletedSets.size == 1) "1 set" else "${deletedSets.size} sets"
                    "Removed $exName ($setWord)"
                }
                var undone = false
                val undo: () -> Unit = {
                    if (!undone) {
                        undone = true
                        snackbarHostState.currentSnackbarData?.dismiss()
                        vm.restoreExerciseWithSets(date, slot, origIdx, deletedSets)
                    }
                }
                onInlineUndo(msg, undo)
                scope.launch {
                    val res = snackbarHostState.showSnackbar(
                        message = msg,
                        actionLabel = "Undo",
                        duration = SnackbarDuration.Short,
                    )
                    if (res == SnackbarResult.ActionPerformed) {
                        undo()
                    }
                }
            }
        },
        onReplaceExerciseInDate = vm::replaceExerciseInDateQueue,
        onReorderExerciseInDate = vm::reorderExerciseInDateQueue,
        onReorderExerciseInDateByIds = vm::reorderExerciseInDateQueueByIds,
        onClearUnloggedQueue = vm::clearUnloggedExercisesForDate,
        onCreateAndAddExercise = { date, name, cat, type -> vm.createAndAddExercise(date, name, cat, type) },
        onCreateExerciseOnly = vm::createExerciseOnly,
        onUpdateExercise = { id, name, cat, type, notes -> vm.updateExercise(id, name, cat, type, notes) },
        onSetExerciseArchived = vm::setExerciseArchived,
        onDeleteUnusedExercise = vm::deleteUnusedExercise,
        onUpdateExerciseNotes = vm::updateExerciseNotes,
        onApplyTemplate = vm::applyTemplateToDate,
        onSaveTemplate = vm::saveTemplate,
        onSaveDateAsTemplate = vm::saveDateAsTemplate,
        onDuplicateTemplate = vm::duplicateTemplate,
        onReorderTemplates = vm::reorderTemplates,
        onDeleteTemplate = vm::deleteTemplate,
        onLogSet = vm::logSet,
        onUpdateSet = vm::updateSet,
        onDeleteSetWithUndo = { deleted ->
            vm.deleteSet(deleted)
            scope.launch {
                val res = snackbarHostState.showSnackbar(
                    message = "Set deleted",
                    actionLabel = "Undo",
                    duration = SnackbarDuration.Short,
                )
                if (res == SnackbarResult.ActionPerformed) {
                    vm.restoreSet(deleted)
                }
            }
        },
        onFinishWorkout = vm::finishWorkoutAndSync,
        onShowMessage = vm::showBannerMessage,
        onSaveBodyMetric = { metric, sleepEdited -> vm.saveBodyMetric(metric, sleepEdited) },
        onUpdateBodyCheckIn = { date, weight, waist, weightTimeMin ->
            val previous = bodyMetrics.firstOrNull { it.date == date }
            val clearing = weight == null && waist == null && previous != null
            vm.updateBodyCheckIn(date, weight, waist, weightTimeMin)
            if (clearing) {
                scope.launch {
                    val res = snackbarHostState.showSnackbar(
                        message = "Body entry deleted",
                        actionLabel = "Undo",
                        duration = SnackbarDuration.Short,
                    )
                    if (res == SnackbarResult.ActionPerformed) {
                        vm.restoreBodyMetric(date, previous)
                    }
                }
            }
        },
        onSaveManualSleep = vm::saveManualSleep,
        onClearSleep = { date, reRunAuto ->
            val previous = bodyMetrics.firstOrNull { it.date == date }
            vm.clearSleepForDate(date, reRunAuto)
            if (!reRunAuto && previous != null) {
                scope.launch {
                    val res = snackbarHostState.showSnackbar(
                        message = "Sleep entry deleted",
                        actionLabel = "Undo",
                        duration = SnackbarDuration.Short,
                    )
                    if (res == SnackbarResult.ActionPerformed) {
                        vm.restoreBodyMetric(date, previous)
                    }
                }
            }
        },
        onSelectSleepOffset = vm::setSleepFallAsleepOffset,
        onSetSleepTargetHours = vm::setSleepTargetHours,
        onSetBarbellWeightKg = vm::setBarbellWeightKg,
        onSetAvailablePlatesKg = vm::setAvailablePlatesKg,
        onSetThemePaletteId = vm::setThemePaletteId,
        onSetThemeMotionLevel = vm::setThemeMotionLevel,
        onSetGymCompanionId = vm::setGymCompanionId,
        onSetGuidedSessionsEnabled = vm::setGuidedSessionsEnabled,
        onResetAppearance = {
            val prev = uiState.persistedSyncState
            vm.setAppearance()
            if (prev != null) {
                scope.launch {
                    val res = snackbarHostState.showSnackbar(
                        message = "Appearance reset to Carbon",
                        actionLabel = "Undo",
                        duration = SnackbarDuration.Short,
                    )
                    if (res == SnackbarResult.ActionPerformed) {
                        vm.setAppearance(
                            paletteId = prev.themePaletteId,
                            motionLevel = prev.themeMotionLevel,
                            companionId = prev.gymCompanionId,
                        )
                    }
                }
            }
        },
        onResetClassicExperience = {
            val prev = uiState.persistedSyncState
            vm.applyClassicExperience()
            if (prev != null) {
                scope.launch {
                    val res = snackbarHostState.showSnackbar(
                        message = "Switched to Classic",
                        actionLabel = "Undo",
                        duration = SnackbarDuration.Short,
                    )
                    if (res == SnackbarResult.ActionPerformed) {
                        vm.applyClassicExperience(
                            paletteId = prev.themePaletteId,
                            motionLevel = prev.themeMotionLevel,
                            companionId = prev.gymCompanionId,
                            guidedSessions = prev.guidedSessionsEnabled,
                        )
                    }
                }
            }
        },
        onRecalculateAutoSleep = vm::recalculateAutoSleep,
        onSetWebhookConfig = vm::setWebhookConfig,
        onEnableUsageAccess = {
            runCatching { context.startActivity(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS)) }
                .onFailure {
                    runCatching { context.startActivity(Intent(Settings.ACTION_SETTINGS)) }
                }
        },
        onDismissCsvImportSummary = vm::dismissCsvImportSummary,
        onDismissSqliteImportSummary = vm::dismissSqliteImportSummary,
        onDismissUniversalImportSummary = vm::dismissUniversalImportSummary,
        onImportSmartCsv = { importSmartCsvLauncher.launch(CSV_MIME_TYPES) },
        onExportAllCsvZip = { exportZipLauncher.launch("Reps_Backup_${uiState.today}.zip") },
        onImportAllCsvZip = { importZipLauncher.launch(arrayOf("application/zip", "application/x-zip-compressed", "*/*")) },
        onImportFitNotesSqlite = { importSqliteLauncher.launch(arrayOf("*/*")) },
        onImportWorkoutsCsv = { importWorkoutsCsvLauncher.launch(CSV_MIME_TYPES) },
        onExportWorkoutsCsv = { exportWorkoutsCsvLauncher.launch("FitNotes_Export_${uiState.today}.csv") },
        onImportTemplatesCsv = { importTemplatesCsvLauncher.launch(CSV_MIME_TYPES) },
        onExportTemplatesCsv = { exportTemplatesCsvLauncher.launch("Reps_Templates_${uiState.today}.csv") },
        onImportExercisesCsv = { importExercisesCsvLauncher.launch(CSV_MIME_TYPES) },
        onExportExercisesCsv = { exportExercisesCsvLauncher.launch("Reps_Exercises_${uiState.today}.csv") },
        onImportBodyCsv = { importBodyCsvLauncher.launch(CSV_MIME_TYPES) },
        onExportBodyCsv = { exportBodyCsvLauncher.launch("Reps_Body_Sleep_${uiState.today}.csv") },
        onExportFitNotesBodyCsv = { exportFitNotesBodyCsvLauncher.launch("FitNotes_BodyTracker_Export_${uiState.today}.csv") },
        onImportConfigCsv = { importConfigCsvLauncher.launch(CSV_MIME_TYPES) },
        onExportConfigCsv = { exportConfigCsvLauncher.launch("Reps_Config_${uiState.today}.csv") },
        onExportRawDb = { exportDbLauncher.launch("reps_backup_${uiState.today}.db") },
        onGrantStepPermissions = {
            val requested = uiState.hcStatus?.permissionsToRequest() ?: setOf(
                HealthConnectReader.READ_STEPS_PERMISSION,
                HealthConnectReader.READ_BACKGROUND_PERMISSION,
            )
            stepPermissionLauncher.launch(requested)
        },
        onOpenHealthConnectPlayStore = {
            val marketUri = Uri.parse("market://details?id=${HealthConnectReader.HEALTH_CONNECT_PACKAGE}")
            runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, marketUri)) }
                .onFailure {
                    val webUri = Uri.parse("https://play.google.com/store/apps/details?id=${HealthConnectReader.HEALTH_CONNECT_PACKAGE}")
                    runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, webUri)) }
                }
        },
        onSyncStepsNow = vm::syncStepsNow,
        onSyncWorkoutsNow = vm::syncWorkoutsNow,
        onSyncAllNow = vm::syncAllNow,
        onToggleWriteBack = { enabled ->
            if (!enabled) {
                vm.setHealthConnectWriteBackEnabled(false)
            } else if (uiState.hcWriteStatus.allGranted) {
                vm.setHealthConnectWriteBackEnabled(true)
            } else {
                writePermissionLauncher.launch(HealthConnectWriter.WRITE_PERMISSIONS)
            }
        },
    )
    }
}

/**
 * Top-level navigation shell hoisted cleanly for both production Activity and JVM UI/navigation tests.
 * Tab navigation preserves chronological back-stack history so system Back walks previous screens
 * and exits only when already at the root Log destination.
 */
@Composable
fun RepsNavShell(
    navController: NavHostController,
    showRationaleBanner: Boolean,
    snackbarHostState: SnackbarHostState,
    uiState: AppUiState,
    exercises: List<ExerciseEntity>,
    allSets: List<WorkoutSetWithExercise>,
    indexedSets: IndexedWorkoutSets? = null,
    templates: List<TemplateWithExercises>,
    bodyMetrics: List<BodyMetricEntity>,
    allExercisesIncludingArchived: List<ExerciseEntity> = exercises,
    onSelectDate: (LocalDate) -> Unit,
    onSelectExercise: (LocalDate, Long) -> Unit,
    onSetSessionMode: (LocalDate, Boolean) -> Unit = { _, _ -> },
    onAddExerciseToDate: (LocalDate, ExerciseEntity) -> Unit,
    onRemoveExerciseFromDate: (LocalDate, Long) -> Unit = { _, _ -> },
    onRemoveExerciseWithSetsFromDate: (LocalDate, Long, (String, () -> Unit) -> Unit) -> Unit = { d, id, _ ->
        onRemoveExerciseFromDate(d, id)
    },
    onReplaceExerciseInDate: (LocalDate, Long, ExerciseEntity, Boolean) -> Unit = { _, _, _, _ -> },
    onReorderExerciseInDate: (LocalDate, Int, Int) -> Unit = { _, _, _ -> },
    onReorderExerciseInDateByIds: (LocalDate, Long, Long) -> Unit = { _, _, _ -> },
    onClearUnloggedQueue: (LocalDate) -> Unit = {},
    onCreateAndAddExercise: (LocalDate, String, String, ExerciseType) -> Unit,
    onCreateExerciseOnly: (String, String, ExerciseType, (ExerciseEntity) -> Unit) -> Unit,
    onUpdateExercise: (Long, String, String, ExerciseType, String) -> Unit = { _, _, _, _, _ -> },
    onSetExerciseArchived: (Long, Boolean) -> Unit = { _, _ -> },
    onDeleteUnusedExercise: (Long) -> Unit = {},
    onUpdateExerciseNotes: (Long, String) -> Unit = { _, _ -> },
    onApplyTemplate: (LocalDate, TemplateWithExercises, TemplateLoadMode) -> Unit,
    onSaveTemplate: (Long, String, String, List<TemplateExerciseEntity>) -> Unit,
    onSaveDateAsTemplate: (LocalDate, String, String) -> Unit,
    onDuplicateTemplate: (TemplateWithExercises) -> Unit = {},
    onReorderTemplates: (List<Long>) -> Unit = {},
    onDeleteTemplate: (TemplateEntity) -> Unit,
    onLogSet: (
        date: LocalDate,
        exerciseId: Long,
        weightKg: Double?,
        reps: Int?,
        distance: Double?,
        distanceUnit: String?,
        durationSec: Int?,
        comment: String?,
        onSaved: (isPr: Boolean) -> Unit,
    ) -> Unit,
    onUpdateSet: (WorkoutSetEntity) -> Unit,
    onDeleteSetWithUndo: (WorkoutSetEntity) -> Unit,
    onFinishWorkout: (LocalDate, Boolean) -> Unit,
    onShowMessage: (String) -> Unit = {},
    onSaveBodyMetric: (BodyMetricEntity, Boolean) -> Unit,
    onUpdateBodyCheckIn: (String, Double?, Double?, Int?) -> Unit = { date, w, wa, wt ->
        onSaveBodyMetric(BodyMetricEntity(date = date, weightKg = w, waistCm = wa, weightTimeMinutes = wt), false)
    },
    onSaveManualSleep: (String, Double, Int?, Int?) -> Unit,
    onClearSleep: (String, Boolean) -> Unit = { _, _ -> },
    onSelectSleepOffset: (Int) -> Unit,
    onSetSleepTargetHours: (Double) -> Unit = {},
    onSetBarbellWeightKg: (Double) -> Unit = {},
    onSetAvailablePlatesKg: (List<Double>) -> Unit = {},
    onSetThemePaletteId: (String) -> Unit = {},
    onSetThemeMotionLevel: (String) -> Unit = {},
    onSetGymCompanionId: (String) -> Unit = {},
    onSetGuidedSessionsEnabled: (Boolean) -> Unit = {},
    onResetAppearance: (() -> Unit)? = null,
    onResetClassicExperience: (() -> Unit)? = null,
    onRecalculateAutoSleep: (() -> Unit)? = null,
    onSetWebhookConfig: (String?, String?) -> Unit = { _, _ -> },
    onEnableUsageAccess: () -> Unit,
    onDismissCsvImportSummary: () -> Unit,
    onDismissSqliteImportSummary: () -> Unit,
    onDismissUniversalImportSummary: () -> Unit = {},
    onImportSmartCsv: () -> Unit = {},
    onExportAllCsvZip: () -> Unit = {},
    onImportAllCsvZip: () -> Unit = {},
    onImportFitNotesSqlite: () -> Unit,
    onImportWorkoutsCsv: () -> Unit,
    onExportWorkoutsCsv: () -> Unit,
    onImportTemplatesCsv: () -> Unit = {},
    onExportTemplatesCsv: () -> Unit = {},
    onImportExercisesCsv: () -> Unit = {},
    onExportExercisesCsv: () -> Unit = {},
    onImportBodyCsv: () -> Unit = {},
    onExportBodyCsv: () -> Unit = {},
    onExportFitNotesBodyCsv: () -> Unit = {},
    onImportConfigCsv: () -> Unit = {},
    onExportConfigCsv: () -> Unit = {},
    onExportRawDb: () -> Unit,
    onGrantStepPermissions: () -> Unit,
    onOpenHealthConnectPlayStore: () -> Unit,
    onSyncStepsNow: () -> Unit,
    onSyncWorkoutsNow: () -> Unit,
    onSyncAllNow: () -> Unit = {
        onSyncStepsNow()
        onSyncWorkoutsNow()
    },
    onToggleWriteBack: (Boolean) -> Unit,
) {
    val tabs = remember {
        listOf(
            BottomNavTab(RepsRoutes.LOG, "Log", RepsIcons.FitnessCenter),
            BottomNavTab(RepsRoutes.CALENDAR, "Calendar", RepsIcons.CalendarMonth),
            BottomNavTab(RepsRoutes.STATS, "Stats", RepsIcons.QueryStats),
            BottomNavTab(RepsRoutes.BODY, "Body", RepsIcons.MonitorWeight),
        )
    }

    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = navBackStackEntry?.destination?.route ?: RepsRoutes.LOG
    val haptic = LocalHapticFeedback.current
    val showBottomBar = currentRoute in setOf(
        RepsRoutes.LOG,
        RepsRoutes.LOG_DATE_PATTERN,
        RepsRoutes.CALENDAR,
        RepsRoutes.STATS,
        RepsRoutes.BODY,
    )

    fun navigateToTab(route: String) {
        if (currentRoute == route) return
        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        val poppedExisting = navController.popBackStack(route, inclusive = false)
        if (!poppedExisting) {
            navController.navigate(route) {
                if (route == RepsRoutes.STATS && currentRoute == RepsRoutes.STATS_EXERCISE_PATTERN) {
                    popUpTo(RepsRoutes.STATS_EXERCISE_PATTERN) { inclusive = true }
                }
                if (route == RepsRoutes.BODY && (currentRoute == RepsRoutes.SLEEP || currentRoute == RepsRoutes.SYNC || currentRoute.startsWith(RepsRoutes.SETTINGS))) {
                    popUpTo(currentRoute) { inclusive = true }
                }
                launchSingleTop = true
            }
        }
    }

    val activePalette = LocalRepsPalette.current
    val activeMotionLevel = LocalThemeMotionLevel.current
    val pauseRootBackdrop = currentRoute == RepsRoutes.THEMES || currentRoute == RepsRoutes.SETTINGS
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(RepsColors.Canvas),
    ) {
        AmbientThemeBackdrop(
            palette = activePalette,
            motionLevel = if (pauseRootBackdrop) ThemeMotionLevel.OFF else activeMotionLevel,
            modifier = Modifier.fillMaxSize(),
        )
        CompositionLocalProvider(LocalAmbientBackdropActive provides true) {
            Scaffold(
                containerColor = ComposeColor.Transparent,
        snackbarHost = {
            SnackbarHost(
                hostState = snackbarHostState,
                modifier = Modifier.imePadding(),
            ) { data ->
                Snackbar(
                    snackbarData = data,
                    containerColor = RepsColors.SurfaceRaised,
                    contentColor = RepsColors.TextPrimary,
                    actionColor = RepsColors.Accent,
                    dismissActionContentColor = RepsColors.TextSecondary,
                    shape = RoundedCornerShape(10.dp),
                )
            }
        },
        bottomBar = {
            if (showBottomBar) {
                Column {
                    HorizontalDivider(color = RepsColors.Border, thickness = 1.dp)
                    NavigationBar(
                        containerColor = RepsColors.NavBarSurface,
                        tonalElevation = 0.dp,
                    ) {
                        tabs.forEach { tab ->
                            val selected = currentRoute == tab.route ||
                                (tab.route == RepsRoutes.LOG && currentRoute == RepsRoutes.LOG_DATE_PATTERN)
                            NavigationBarItem(
                                selected = selected,
                                onClick = { navigateToTab(tab.route) },
                                icon = { Icon(tab.icon, contentDescription = tab.label) },
                                label = { Text(tab.label) },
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
            }
        },
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .consumeWindowInsets(innerPadding)
                .imePadding(),
        ) {
            if (showRationaleBanner) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 6.dp)
                        .background(RepsColors.Surface, RoundedCornerShape(8.dp))
                        .border(1.dp, RepsColors.Border, RoundedCornerShape(8.dp))
                        .padding(12.dp),
                ) {
                    Text(
                        text = "Health Connect Privacy",
                        style = MaterialTheme.typography.titleSmall,
                        color = RepsColors.TextPrimary,
                    )
                    Text(
                        text = "Reps reads daily steps (including every 4 hours in background) and optionally writes completed workouts and weigh-ins solely to sync your personal tracker.",
                        style = MaterialTheme.typography.bodySmall,
                        color = RepsColors.TextSecondary,
                    )
                }
            }

            NavHost(
                navController = navController,
                startDestination = RepsRoutes.LOG,
                enterTransition = { fadeIn(animationSpec = tween(130)) },
                exitTransition = { fadeOut(animationSpec = tween(100)) },
                popEnterTransition = { fadeIn(animationSpec = tween(130)) },
                popExitTransition = { fadeOut(animationSpec = tween(100)) },
                modifier = Modifier.weight(1f),
            ) {
                composable(RepsRoutes.LOG) {
                    LogScreen(
                        today = uiState.today,
                        selectedDate = uiState.selectedDate,
                        exercises = exercises,
                        allExercisesIncludingArchived = allExercisesIncludingArchived,
                        allSets = allSets,
                        precomputedSetsByDate = indexedSets?.byDate,
                        precomputedSetsByExerciseId = indexedSets?.byExerciseId,
                        templates = templates,
                        queuedByDate = uiState.queuedExercisesByDate,
                        activeExerciseIdByDate = uiState.activeExerciseIdByDate,
                        activeTemplateNameByDate = uiState.activeTemplateNameByDate,
                        sessionModeByDate = uiState.sessionModeByDate,
                        guidedSessionsEnabled = uiState.persistedSyncState?.guidedSessionsEnabled == true,
                        onSetSessionMode = onSetSessionMode,
                        hcWriteBackEnabled = uiState.persistedSyncState?.healthConnectWriteBackEnabled == true,
                        hasWriteExercisePermission = uiState.hcWriteStatus.hasWriteExercise,
                        isSyncingWorkouts = uiState.isSyncingWorkouts,
                        isLoggingSet = uiState.isLoggingSet,
                        barbellWeightKg = uiState.persistedSyncState?.barbellWeightKg ?: 20.0,
                        availablePlatesKg = uiState.persistedSyncState?.availablePlatesKg
                            ?: PersistedSyncState.DEFAULT_AVAILABLE_PLATES_KG,
                        onSelectDate = onSelectDate,
                        onSelectExercise = onSelectExercise,
                        onAddExerciseToDate = onAddExerciseToDate,
                        onRemoveExerciseFromDate = onRemoveExerciseFromDate,
                        onRemoveExerciseWithSetsFromDate = onRemoveExerciseWithSetsFromDate,
                        onReplaceExerciseInDate = onReplaceExerciseInDate,
                        onReorderExerciseInDate = onReorderExerciseInDate,
                        onReorderExerciseInDateByIds = onReorderExerciseInDateByIds,
                        onClearUnloggedQueue = onClearUnloggedQueue,
                        onCreateAndAddExercise = onCreateAndAddExercise,
                        onCreateExerciseOnly = onCreateExerciseOnly,
                        onUpdateExercise = onUpdateExercise,
                        onSetExerciseArchived = onSetExerciseArchived,
                        onDeleteUnusedExercise = onDeleteUnusedExercise,
                        onUpdateExerciseNotes = onUpdateExerciseNotes,
                        onApplyTemplate = onApplyTemplate,
                        onSaveTemplate = onSaveTemplate,
                        onSaveDateAsTemplate = onSaveDateAsTemplate,
                        onDuplicateTemplate = onDuplicateTemplate,
                        onReorderTemplates = onReorderTemplates,
                        onDeleteTemplate = onDeleteTemplate,
                        onImportTemplatesCsv = onImportTemplatesCsv,
                        onExportTemplatesCsv = onExportTemplatesCsv,
                        onSetBarbellWeightKg = onSetBarbellWeightKg,
                        onSetAvailablePlatesKg = onSetAvailablePlatesKg,
                        onLogSet = onLogSet,
                        onUpdateSet = onUpdateSet,
                        onDeleteSetWithUndo = onDeleteSetWithUndo,
                        onOpenExerciseStats = { exerciseId ->
                            navController.navigate(RepsRoutes.statsExercise(exerciseId)) {
                                launchSingleTop = true
                            }
                        },
                        onOpenSyncSettings = {
                            navController.navigate(RepsRoutes.SYNC) {
                                launchSingleTop = true
                            }
                        },
                        onShowMessage = onShowMessage,
                        onFinishWorkout = onFinishWorkout,
                    )
                }

                composable(
                    route = RepsRoutes.LOG_DATE_PATTERN,
                    arguments = listOf(navArgument("epochDay") { type = NavType.LongType }),
                ) { entry ->
                    val epochDay = entry.arguments?.getLong("epochDay") ?: uiState.selectedDate.toEpochDay()
                    var routeDateEpoch by rememberSaveable(epochDay) {
                        mutableLongStateOf(epochDay)
                    }
                    val routeSelectedDate = LocalDate.ofEpochDay(routeDateEpoch)
                    LogScreen(
                        today = uiState.today,
                        selectedDate = routeSelectedDate,
                        exercises = exercises,
                        allExercisesIncludingArchived = allExercisesIncludingArchived,
                        allSets = allSets,
                        precomputedSetsByDate = indexedSets?.byDate,
                        precomputedSetsByExerciseId = indexedSets?.byExerciseId,
                        templates = templates,
                        queuedByDate = uiState.queuedExercisesByDate,
                        activeExerciseIdByDate = uiState.activeExerciseIdByDate,
                        activeTemplateNameByDate = uiState.activeTemplateNameByDate,
                        sessionModeByDate = uiState.sessionModeByDate,
                        guidedSessionsEnabled = uiState.persistedSyncState?.guidedSessionsEnabled == true,
                        onSetSessionMode = onSetSessionMode,
                        hcWriteBackEnabled = uiState.persistedSyncState?.healthConnectWriteBackEnabled == true,
                        hasWriteExercisePermission = uiState.hcWriteStatus.hasWriteExercise,
                        isSyncingWorkouts = uiState.isSyncingWorkouts,
                        isLoggingSet = uiState.isLoggingSet,
                        barbellWeightKg = uiState.persistedSyncState?.barbellWeightKg ?: 20.0,
                        availablePlatesKg = uiState.persistedSyncState?.availablePlatesKg
                            ?: PersistedSyncState.DEFAULT_AVAILABLE_PLATES_KG,
                        onSelectDate = { nextDate ->
                            routeDateEpoch = nextDate.toEpochDay()
                        },
                        onSelectExercise = onSelectExercise,
                        onAddExerciseToDate = onAddExerciseToDate,
                        onRemoveExerciseFromDate = onRemoveExerciseFromDate,
                        onRemoveExerciseWithSetsFromDate = onRemoveExerciseWithSetsFromDate,
                        onReplaceExerciseInDate = onReplaceExerciseInDate,
                        onReorderExerciseInDate = onReorderExerciseInDate,
                        onReorderExerciseInDateByIds = onReorderExerciseInDateByIds,
                        onClearUnloggedQueue = onClearUnloggedQueue,
                        onCreateAndAddExercise = onCreateAndAddExercise,
                        onCreateExerciseOnly = onCreateExerciseOnly,
                        onUpdateExercise = onUpdateExercise,
                        onSetExerciseArchived = onSetExerciseArchived,
                        onDeleteUnusedExercise = onDeleteUnusedExercise,
                        onUpdateExerciseNotes = onUpdateExerciseNotes,
                        onApplyTemplate = onApplyTemplate,
                        onSaveTemplate = onSaveTemplate,
                        onSaveDateAsTemplate = onSaveDateAsTemplate,
                        onDuplicateTemplate = onDuplicateTemplate,
                        onReorderTemplates = onReorderTemplates,
                        onDeleteTemplate = onDeleteTemplate,
                        onImportTemplatesCsv = onImportTemplatesCsv,
                        onExportTemplatesCsv = onExportTemplatesCsv,
                        onSetBarbellWeightKg = onSetBarbellWeightKg,
                        onSetAvailablePlatesKg = onSetAvailablePlatesKg,
                        onLogSet = onLogSet,
                        onUpdateSet = onUpdateSet,
                        onDeleteSetWithUndo = onDeleteSetWithUndo,
                        onOpenExerciseStats = { exerciseId ->
                            navController.navigate(RepsRoutes.statsExercise(exerciseId)) {
                                launchSingleTop = true
                            }
                        },
                        onOpenSyncSettings = {
                            navController.navigate(RepsRoutes.SYNC) {
                                launchSingleTop = true
                            }
                        },
                        onShowMessage = onShowMessage,
                        onFinishWorkout = onFinishWorkout,
                    )
                }

                composable(RepsRoutes.CALENDAR) {
                    CalendarScreen(
                        today = uiState.today,
                        allSets = allSets,
                        selectedDate = uiState.selectedDate,
                        activeTemplateNameByDate = uiState.activeTemplateNameByDate,
                        onOpenInLog = { date ->
                            onSetSessionMode(date, false)
                            navController.navigate(RepsRoutes.logDate(date)) {
                                launchSingleTop = true
                            }
                        },
                        onOpenExerciseInLog = { date, exerciseId ->
                            onSelectExercise(date, exerciseId)
                            onSetSessionMode(date, true)
                            navController.navigate(RepsRoutes.logDate(date)) {
                                launchSingleTop = true
                            }
                        },
                        onOpenSettings = {
                            navController.navigate(RepsRoutes.DATA) {
                                launchSingleTop = true
                            }
                        },
                        onShowMessage = onShowMessage,
                    )
                }

                composable(RepsRoutes.STATS) {
                    StatsOverviewScreen(
                        today = uiState.today,
                        exercises = exercises,
                        allExercisesIncludingArchived = allExercisesIncludingArchived,
                        allSets = allSets,
                        onOpenExercise = { exerciseId ->
                            navController.navigate(RepsRoutes.statsExercise(exerciseId)) {
                                launchSingleTop = true
                            }
                        },
                        onOpenSettings = {
                            navController.navigate(RepsRoutes.DATA) {
                                launchSingleTop = true
                            }
                        },
                        onUpdateExercise = onUpdateExercise,
                        onSetExerciseArchived = onSetExerciseArchived,
                        onDeleteUnusedExercise = onDeleteUnusedExercise,
                    )
                }

                composable(
                    route = RepsRoutes.STATS_EXERCISE_PATTERN,
                    arguments = listOf(navArgument("exerciseId") { type = NavType.LongType }),
                ) { entry ->
                    val exerciseId = entry.arguments?.getLong("exerciseId") ?: 0L
                    ExerciseStatsScreen(
                        today = uiState.today,
                        exerciseId = exerciseId,
                        exercises = allExercisesIncludingArchived,
                        allSets = allSets,
                        onBack = { navController.popBackStack(RepsRoutes.STATS_EXERCISE_PATTERN, inclusive = true) },
                        onSelectExercise = { newId ->
                            navController.navigate(RepsRoutes.statsExercise(newId)) {
                                popUpTo(RepsRoutes.STATS_EXERCISE_PATTERN) { inclusive = true }
                            }
                        },
                        onOpenDateInLog = { date, exId ->
                            onSelectExercise(date, exId)
                            onSetSessionMode(date, true)
                            navController.navigate(RepsRoutes.logDate(date)) {
                                launchSingleTop = true
                            }
                        },
                    )
                }

                composable(RepsRoutes.BODY) {
                    BodySyncScreen(
                        today = uiState.today,
                        bodyMetrics = bodyMetrics,
                        hasUsageAccess = uiState.hasUsageAccess,
                        hcStatus = uiState.hcStatus,
                        hcWriteStatus = uiState.hcWriteStatus,
                        persistedSyncState = uiState.persistedSyncState,
                        todaySteps = uiState.todaySteps,
                        yesterdaySteps = uiState.yesterdaySteps,
                        todayStepsDate = uiState.todayStepsDate,
                        yesterdayStepsDate = uiState.yesterdayStepsDate,
                        isSyncingSteps = uiState.isSyncingSteps,
                        isSyncingWorkouts = uiState.isSyncingWorkouts,
                        isSavingBody = uiState.isSavingBody,
                        onSaveBodyMetric = onSaveBodyMetric,
                        onUpdateBodyCheckIn = onUpdateBodyCheckIn,
                        onOpenSleepTracker = {
                            navController.navigate(RepsRoutes.SLEEP) {
                                launchSingleTop = true
                            }
                        },
                        onOpenSyncHub = {
                            navController.navigate(RepsRoutes.SYNC) {
                                launchSingleTop = true
                            }
                        },
                        onOpenDataBackup = {
                            navController.navigate(RepsRoutes.DATA) {
                                launchSingleTop = true
                            }
                        },
                        onEnableUsageAccess = onEnableUsageAccess,
                        onGrantStepPermissions = onGrantStepPermissions,
                        onOpenHealthConnectPlayStore = onOpenHealthConnectPlayStore,
                        onSyncStepsNow = onSyncStepsNow,
                        onSyncWorkoutsNow = onSyncWorkoutsNow,
                        onSyncAllNow = onSyncAllNow,
                        onToggleWriteBack = onToggleWriteBack,
                    )
                }

                composable(RepsRoutes.SYNC) {
                    SyncHubScreen(
                        hcStatus = uiState.hcStatus,
                        hcWriteStatus = uiState.hcWriteStatus,
                        persistedSyncState = uiState.persistedSyncState,
                        todaySteps = uiState.todaySteps,
                        yesterdaySteps = uiState.yesterdaySteps,
                        todayStepsDate = uiState.todayStepsDate,
                        yesterdayStepsDate = uiState.yesterdayStepsDate,
                        isSyncingSteps = uiState.isSyncingSteps,
                        isSyncingWorkouts = uiState.isSyncingWorkouts,
                        onBack = { navController.popBackStack(RepsRoutes.SYNC, inclusive = true) },
                        onSetWebhookConfig = onSetWebhookConfig,
                        onGrantStepPermissions = onGrantStepPermissions,
                        onOpenHealthConnectPlayStore = onOpenHealthConnectPlayStore,
                        onSyncStepsNow = onSyncStepsNow,
                        onSyncAllNow = onSyncAllNow,
                        onToggleWriteBack = onToggleWriteBack,
                    )
                }

                composable(RepsRoutes.SLEEP) {
                    SleepTrackerScreen(
                        today = uiState.today,
                        bodyMetrics = bodyMetrics,
                        hasUsageAccess = uiState.hasUsageAccess,
                        fallAsleepOffsetMinutes = uiState.persistedSyncState?.sleepFallAsleepOffsetMinutes ?: 10,
                        sleepTargetHours = uiState.persistedSyncState?.sleepTargetHours ?: 7.5,
                        onBack = { navController.popBackStack(RepsRoutes.SLEEP, inclusive = true) },
                        onOpenSettings = {
                            navController.navigate(RepsRoutes.SETTINGS) {
                                launchSingleTop = true
                            }
                        },
                        onEnableUsageAccess = onEnableUsageAccess,
                        onSelectFallAsleepOffset = onSelectSleepOffset,
                        onSelectSleepTargetHours = onSetSleepTargetHours,
                        onRecalculateAutoSleep = onRecalculateAutoSleep,
                        onSaveManualSleep = onSaveManualSleep,
                        onClearSleep = onClearSleep,
                    )
                }

                composable(RepsRoutes.SETTINGS) {
                    SettingsScreen(
                        persistedSyncState = uiState.persistedSyncState,
                        hcStatus = uiState.hcStatus,
                        hcWriteStatus = uiState.hcWriteStatus,
                        hasUsageAccess = uiState.hasUsageAccess,
                        onBack = { navController.popBackStack(RepsRoutes.SETTINGS, inclusive = true) },
                        onOpenThemeStudio = {
                            navController.navigate(RepsRoutes.THEMES) {
                                launchSingleTop = true
                            }
                        },
                        onOpenSyncHub = {
                            navController.navigate(RepsRoutes.SYNC) {
                                launchSingleTop = true
                            }
                        },
                        onOpenBackupData = {
                            navController.navigate(RepsRoutes.BACKUP) {
                                launchSingleTop = true
                            }
                        },
                        onSetGuidedSessionsEnabled = onSetGuidedSessionsEnabled,
                        onSetBarbellWeightKg = onSetBarbellWeightKg,
                        onSetAvailablePlatesKg = onSetAvailablePlatesKg,
                        onSetSleepTargetHours = onSetSleepTargetHours,
                        onSelectSleepOffset = onSelectSleepOffset,
                        onEnableUsageAccess = onEnableUsageAccess,
                        onRecalculateAutoSleep = onRecalculateAutoSleep,
                        onSetWebhookConfig = onSetWebhookConfig,
                        onResetClassicExperience = onResetClassicExperience,
                    )
                }

                composable(RepsRoutes.BACKUP) {
                    BackupDataScreen(
                        isImporting = uiState.isImportingBackup,
                        onBack = { navController.popBackStack(RepsRoutes.BACKUP, inclusive = true) },
                        onDismissCsvImportSummary = onDismissCsvImportSummary,
                        onDismissSqliteImportSummary = onDismissSqliteImportSummary,
                        onDismissUniversalImportSummary = onDismissUniversalImportSummary,
                        onImportSmartCsv = onImportSmartCsv,
                        onExportAllCsvZip = onExportAllCsvZip,
                        onImportAllCsvZip = onImportAllCsvZip,
                        onImportWorkoutsCsv = onImportWorkoutsCsv,
                        onExportWorkoutsCsv = onExportWorkoutsCsv,
                        onImportTemplatesCsv = onImportTemplatesCsv,
                        onExportTemplatesCsv = onExportTemplatesCsv,
                        onImportExercisesCsv = onImportExercisesCsv,
                        onExportExercisesCsv = onExportExercisesCsv,
                        onImportBodyCsv = onImportBodyCsv,
                        onExportBodyCsv = onExportBodyCsv,
                        onExportFitNotesBodyCsv = onExportFitNotesBodyCsv,
                        onImportConfigCsv = onImportConfigCsv,
                        onExportConfigCsv = onExportConfigCsv,
                        onImportFitNotesSqlite = onImportFitNotesSqlite,
                        onExportRawDb = onExportRawDb,
                    )
                }

                composable(RepsRoutes.THEMES) {
                    ThemeStudioScreen(
                        activePaletteId = RepsPaletteId.fromId(uiState.persistedSyncState?.themePaletteId),
                        activeMotionLevel = ThemeMotionLevel.fromId(uiState.persistedSyncState?.themeMotionLevel),
                        activeCompanionId = GymCompanionId.fromId(uiState.persistedSyncState?.gymCompanionId),
                        onSelectPalette = { id -> onSetThemePaletteId(id.id) },
                        onSelectMotionLevel = { lvl -> onSetThemeMotionLevel(lvl.id) },
                        onSelectCompanion = { comp -> onSetGymCompanionId(comp.id) },
                        onResetAppearance = onResetAppearance,
                        onBack = { navController.popBackStack(RepsRoutes.THEMES, inclusive = true) },
                    )
                }
            }
        }
    }
    }
    }

    // Root-level import summary dialogs so imports triggered from Log->Templates OR Body->Data always display
    uiState.csvImportSummary?.let { summary ->
        ImportSummaryModal(
            title = "Workouts CSV Imported",
            lines = summary.toUniversalSummary().lines,
            onDismiss = onDismissCsvImportSummary,
        )
    }

    uiState.sqliteImportSummary?.let { summary ->
        ImportSummaryModal(
            title = "FitNotes Backup Imported",
            lines = listOf(
                "Sets imported: ${summary.importedSets}",
                "Duplicates skipped: ${summary.skippedDuplicateSets}",
                "Exercises created: ${summary.createdExercises}",
                "Notes & comments: ${summary.importedComments}",
                "Body entries imported: ${summary.importedBodyMetrics}",
                "Templates imported: ${summary.importedTemplates}",
                "PRs flagged: ${summary.totalPrsFlagged}",
            ),
            onDismiss = onDismissSqliteImportSummary,
        )
    }

    uiState.universalImportSummary?.let { summary ->
        ImportSummaryModal(
            title = summary.title,
            lines = summary.lines,
            onDismiss = onDismissUniversalImportSummary,
        )
    }
}
