package app.reps

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import app.reps.ui.RepsViewModel
import app.reps.ui.SnackbarEvent
import app.reps.ui.components.FullScreenModalHostState
import app.reps.ui.components.LocalFullScreenModalHost
import app.reps.ui.screens.BodyScreen
import app.reps.ui.screens.CalendarScreen
import app.reps.ui.screens.LogScreen
import app.reps.ui.screens.SleepScreen
import app.reps.ui.screens.StatsScreen
import app.reps.ui.screens.SyncAndBackupScreen
import app.reps.ui.theme.RepsIcons
import app.reps.ui.theme.RepsTheme
import kotlinx.coroutines.flow.collectLatest

/** Define top-level navigation tabs in Reps. */
enum class TopDestination(val route: String, val label: String, val icon: ImageVector) {
    LOG("log", "Log", RepsIcons.Barbell),
    CALENDAR("calendar", "Calendar", RepsIcons.Calendar),
    STATS("stats", "Stats", RepsIcons.Chart),
    BODY("body", "Body", RepsIcons.Scale),
    SLEEP("sleep", "Sleep", RepsIcons.Moon),
}

const val ROUTE_SYNC_BACKUP = "sync_backup"

/** Host the single-activity Jetpack Compose navigation graph. */
class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val vm: RepsViewModel = viewModel()
            RepsRootApp(viewModel = vm)
        }
    }
}

/** Render adaptive navigation chrome, scoped destination flows, and Undo snackbars. */
@Composable
fun RepsRootApp(
    viewModel: RepsViewModel,
    navController: NavHostController = rememberNavController(),
) {
    val config by viewModel.config.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val context = LocalContext.current
    var returnToCalendarOnBack by rememberSaveable { mutableStateOf(false) }

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                viewModel.refreshPermissionStates()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    LaunchedEffect(viewModel) {
        viewModel.snackbarEvents.collectLatest { event ->
            snackbarHostState.currentSnackbarData?.dismiss()
            val hasUndo = event !is SnackbarEvent.Info
            val res = snackbarHostState.showSnackbar(
                message = event.message,
                actionLabel = if (hasUndo) "Undo" else null,
                duration = if (hasUndo) SnackbarDuration.Long else SnackbarDuration.Short,
            )
            if (res == SnackbarResult.ActionPerformed && hasUndo) {
                viewModel.performUndo(event)
            }
        }
    }

    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = navBackStackEntry?.destination?.route ?: TopDestination.LOG.route

    fun navigateTopLevel(dest: TopDestination, fromCalendarJump: Boolean = false) {
        returnToCalendarOnBack = fromCalendarJump
        navController.navigate(dest.route) {
            popUpTo(navController.graph.findStartDestination().id) {
                saveState = true
            }
            launchSingleTop = true
            restoreState = true
        }
    }

    fun openSyncScreen() {
        navController.navigate(ROUTE_SYNC_BACKUP) {
            launchSingleTop = true
        }
    }

    BackHandler(enabled = returnToCalendarOnBack && currentRoute == TopDestination.LOG.route) {
        returnToCalendarOnBack = false
        navigateTopLevel(TopDestination.CALENDAR)
    }

    RepsTheme(themeMode = config.themeMode) {
        val modalHostState = remember { FullScreenModalHostState() }
        CompositionLocalProvider(LocalFullScreenModalHost provides modalHostState) {
            BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                val useNavigationRail = maxWidth >= 600.dp
                val showNavChrome = currentRoute != ROUTE_SYNC_BACKUP
                val hasActiveModal = modalHostState.entries.isNotEmpty()

                Box(
                    modifier = if (hasActiveModal) {
                        Modifier.fillMaxSize().clearAndSetSemantics {}
                    } else {
                        Modifier.fillMaxSize()
                    },
                ) {
                    Scaffold(
                contentWindowInsets = WindowInsets.safeDrawing,
                snackbarHost = {
                    if (!hasActiveModal) {
                        SnackbarHost(hostState = snackbarHostState)
                    }
                },
                bottomBar = {
                    if (!useNavigationRail && showNavChrome) {
                        NavigationBar(
                            containerColor = MaterialTheme.colorScheme.surface,
                            tonalElevation = 0.dp,
                        ) {
                            TopDestination.entries.forEach { dest ->
                                val selected = currentRoute == dest.route
                                NavigationBarItem(
                                    selected = selected,
                                    onClick = { navigateTopLevel(dest) },
                                    icon = { Icon(dest.icon, contentDescription = null) },
                                    label = { Text(dest.label, maxLines = 1) },
                                )
                            }
                        }
                    }
                },
            ) { innerPadding ->
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                        .consumeWindowInsets(innerPadding)
                        .imePadding(),
                ) {
                    if (useNavigationRail && showNavChrome) {
                        NavigationRail(
                            modifier = Modifier.fillMaxHeight(),
                            containerColor = MaterialTheme.colorScheme.surface,
                        ) {
                            TopDestination.entries.forEach { dest ->
                                val selected = currentRoute == dest.route
                                NavigationRailItem(
                                    selected = selected,
                                    onClick = { navigateTopLevel(dest) },
                                    icon = { Icon(dest.icon, contentDescription = null) },
                                    label = { Text(dest.label) },
                                )
                            }
                        }
                    }

                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight(),
                        contentAlignment = Alignment.TopCenter,
                    ) {
                        Box(
                            modifier = if (useNavigationRail) {
                                Modifier.widthIn(max = 760.dp).fillMaxSize()
                            } else {
                                Modifier.fillMaxSize()
                            },
                        ) {
                            NavHost(
                                navController = navController,
                                startDestination = TopDestination.LOG.route,
                            ) {
                            composable(TopDestination.LOG.route) {
                                val today by viewModel.today.collectAsStateWithLifecycle()
                                val selectedDate by viewModel.selectedDate.collectAsStateWithLifecycle()
                                val sessionBlocks by viewModel.daySessionBlocks.collectAsStateWithLifecycle()
                                val selectedSessionExId by viewModel.selectedSessionExerciseId.collectAsStateWithLifecycle()
                                val exercises by viewModel.exercises.collectAsStateWithLifecycle()
                                val allSets by viewModel.allLoggedSets.collectAsStateWithLifecycle()
                                val templates by viewModel.templates.collectAsStateWithLifecycle()
                                val syncStatuses by viewModel.syncStatuses.collectAsStateWithLifecycle()

                                LogScreen(
                                    today = today,
                                    selectedDate = selectedDate,
                                    sessionBlocks = sessionBlocks,
                                    selectedExerciseId = selectedSessionExId,
                                    allExercises = exercises,
                                    allLoggedSets = allSets,
                                    templates = templates,
                                    syncStatuses = syncStatuses,
                                    config = config,
                                    onStepDay = viewModel::stepDay,
                                    onJumpToday = { viewModel.selectDate(today) },
                                    onOpenCalendarJump = { navigateTopLevel(TopDestination.CALENDAR) },
                                    onSelectSessionExercise = viewModel::selectSessionExercise,
                                    onAddExerciseToDay = viewModel::addExerciseToSelectedDay,
                                    onCreateOrUpdateExercise = viewModel::createOrUpdateExercise,
                                    onUpdateFormCues = viewModel::updateFormCues,
                                    onToggleArchiveExercise = viewModel::toggleArchiveExercise,
                                    onMoveExercise = viewModel::moveExerciseInSession,
                                    onSwapExercise = viewModel::swapExerciseInSession,
                                    onRemoveExercise = viewModel::removeExerciseFromSession,
                                    onClearUnlogged = viewModel::clearUnloggedExercises,
                                    onLogOrUpdateSet = viewModel::logOrUpdateSet,
                                    onDeleteSet = viewModel::deleteSetWithUndo,
                                    onFinishWorkout = viewModel::finishSelectedDayWorkout,
                                    onLoadTemplate = viewModel::loadTemplate,
                                    onSaveTemplate = viewModel::saveTemplate,
                                    onSaveTodayAsTemplate = viewModel::saveSelectedDayAsTemplate,
                                    onDuplicateTemplate = viewModel::duplicateTemplate,
                                    onMoveTemplate = viewModel::moveTemplate,
                                    onDeleteTemplate = viewModel::deleteTemplate,
                                    onSavePlateConfig = viewModel::savePlateConfig,
                                    onShowValidationMessage = viewModel::showMessage,
                                    onOpenSyncAndBackup = ::openSyncScreen,
                                    onOpenExerciseInStats = { exId ->
                                        viewModel.selectStatsExercise(exId)
                                        navigateTopLevel(TopDestination.STATS)
                                    },
                                )
                            }

                            composable(TopDestination.CALENDAR.route) {
                                val today by viewModel.today.collectAsStateWithLifecycle()
                                val calendarMonth by viewModel.calendarMonth.collectAsStateWithLifecycle()
                                val selectedDate by viewModel.selectedDate.collectAsStateWithLifecycle()
                                val allSets by viewModel.allLoggedSets.collectAsStateWithLifecycle()

                                CalendarScreen(
                                    today = today,
                                    displayedMonth = calendarMonth,
                                    selectedDate = selectedDate,
                                    allSets = allSets,
                                    onChangeMonth = viewModel::setCalendarMonth,
                                    onSelectDate = viewModel::selectDate,
                                    onOpenDayInLog = { date ->
                                        viewModel.selectDate(date)
                                        navigateTopLevel(TopDestination.LOG, fromCalendarJump = true)
                                    },
                                    onOpenSyncAndBackup = ::openSyncScreen,
                                )
                            }

                            composable(TopDestination.STATS.route) {
                                val today by viewModel.today.collectAsStateWithLifecycle()
                                val exercises by viewModel.exercises.collectAsStateWithLifecycle()
                                val allSets by viewModel.allLoggedSets.collectAsStateWithLifecycle()
                                val activeSection by viewModel.statsSection.collectAsStateWithLifecycle()
                                val statsExerciseId by viewModel.statsExerciseId.collectAsStateWithLifecycle()
                                val statsMetric by viewModel.statsMetric.collectAsStateWithLifecycle()
                                val statsTimeframe by viewModel.statsTimeframe.collectAsStateWithLifecycle()

                                StatsScreen(
                                    today = today,
                                    allExercises = exercises,
                                    allSets = allSets,
                                    activeSection = activeSection,
                                    selectedExerciseId = statsExerciseId,
                                    selectedMetric = statsMetric,
                                    selectedTimeframe = statsTimeframe,
                                    onSelectSection = viewModel::setStatsSection,
                                    onSelectExercise = viewModel::selectStatsExercise,
                                    onSelectMetric = viewModel::setStatsMetric,
                                    onSelectTimeframe = viewModel::setStatsTimeframe,
                                    onOpenSyncAndBackup = ::openSyncScreen,
                                )
                            }

                            composable(TopDestination.BODY.route) {
                                val today by viewModel.today.collectAsStateWithLifecycle()
                                val bodyEntries by viewModel.bodyEntries.collectAsStateWithLifecycle()
                                val syncStatuses by viewModel.syncStatuses.collectAsStateWithLifecycle()
                                val isBusy by viewModel.isBusy.collectAsStateWithLifecycle()

                                BodyScreen(
                                    today = today,
                                    bodyEntries = bodyEntries,
                                    syncStatuses = syncStatuses,
                                    webhookConfigured = config.webhookUrl.isNotBlank(),
                                    isBusy = isBusy,
                                    onPullSheetWeights = viewModel::pullWeightsFromSheetNow,
                                    onSaveBodyEntry = viewModel::saveBodyCheckIn,
                                    onDeleteBodyEntry = viewModel::deleteBodyEntryWithUndo,
                                    onOpenSyncAndBackup = ::openSyncScreen,
                                )
                            }

                            composable(TopDestination.SLEEP.route) {
                                val today by viewModel.today.collectAsStateWithLifecycle()
                                val sleepEntries by viewModel.sleepEntries.collectAsStateWithLifecycle()
                                val usageGranted by viewModel.usageAccessGranted.collectAsStateWithLifecycle()

                                SleepScreen(
                                    today = today,
                                    sleepEntries = sleepEntries,
                                    config = config,
                                    usageAccessGranted = usageGranted,
                                    onOpenUsageAccessSettings = {
                                        runCatching {
                                            context.startActivity(
                                                viewModel.repository.usageStatsGateway.createUsageAccessSettingsIntent(),
                                            )
                                        }
                                    },
                                    onRescanAutoSleep = viewModel::rescanAutomaticSleep,
                                    onSaveSleepConfig = viewModel::saveSleepSettings,
                                    onSaveManualSleep = viewModel::saveManualSleep,
                                    onUnlockManualToAuto = viewModel::unlockManualSleepToAuto,
                                    onDeleteSleepEntry = viewModel::deleteSleepEntryWithUndo,
                                    onOpenSyncAndBackup = ::openSyncScreen,
                                )
                            }

                            composable(ROUTE_SYNC_BACKUP) {
                                val today by viewModel.today.collectAsStateWithLifecycle()
                                val syncStatuses by viewModel.syncStatuses.collectAsStateWithLifecycle()
                                val recentSteps by viewModel.recentSteps.collectAsStateWithLifecycle()
                                val hcAvailability by viewModel.healthConnectAvailability.collectAsStateWithLifecycle()
                                val hcStepsGranted by viewModel.healthConnectReadStepsGranted.collectAsStateWithLifecycle()
                                val isBusy by viewModel.isBusy.collectAsStateWithLifecycle()

                                SyncAndBackupScreen(
                                    today = today,
                                    config = config,
                                    syncStatuses = syncStatuses,
                                    recentSteps = recentSteps,
                                    healthConnectAvailability = hcAvailability,
                                    healthConnectReadStepsGranted = hcStepsGranted,
                                    isBusy = isBusy,
                                    onBack = {
                                        val entry = navController.currentBackStackEntry
                                        if (entry?.lifecycle?.currentState?.isAtLeast(Lifecycle.State.RESUMED) == true) {
                                            navController.navigateUp()
                                        }
                                    },
                                    onRefreshPermissions = viewModel::refreshPermissionStates,
                                    onSaveWebhookConfig = viewModel::saveWebhookSettings,
                                    onToggleWriteExercise = viewModel::setHealthConnectWriteExercise,
                                    onToggleWriteWeight = viewModel::setHealthConnectWriteWeight,
                                    onSaveAndSyncAll = viewModel::saveAndSyncAll,
                                    onSaveAndSyncStream = viewModel::saveAndSyncStream,
                                    onImportFitNotesSqlite = viewModel::importFitNotesSqlite,
                                    onImportCsvUri = { uri, kind ->
                                        viewModel.importCsvStream(
                                            openInput = { context.contentResolver.openInputStream(uri) },
                                            forcedKind = kind,
                                        )
                                    },
                                    onExportCsvUri = { kind, uri ->
                                        viewModel.exportCsvToStream(
                                            kind = kind,
                                            openOutput = { context.contentResolver.openOutputStream(uri, "wt") },
                                        )
                                    },
                                    onExportZipUri = { uri ->
                                        viewModel.exportFullZip {
                                            context.contentResolver.openOutputStream(uri, "wt")
                                        }
                                    },
                                    onRestoreZipUri = { uri ->
                                        viewModel.restoreFullZip {
                                            context.contentResolver.openInputStream(uri)
                                        }
                                    },
                                    onExportRawDbUri = { uri ->
                                        viewModel.exportRawDb {
                                            context.contentResolver.openOutputStream(uri, "wt")
                                        }
                                    },
                                    onSelectTheme = viewModel::setThemeMode,
                                    onShowToast = viewModel::showMessage,
                                )
                            }
                        }
                        }
                    }
                }
            }
                }

                modalHostState.entries.forEachIndexed { index, entry ->
                    key(entry.id) {
                        val isTopModal = index == modalHostState.entries.lastIndex
                        BackHandler(enabled = isTopModal) {
                            entry.onDismissState.value.invoke()
                        }
                        Surface(
                            modifier = if (isTopModal) {
                                Modifier.fillMaxSize()
                            } else {
                                Modifier.fillMaxSize().clearAndSetSemantics {}
                            },
                            color = MaterialTheme.colorScheme.background,
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .windowInsetsPadding(WindowInsets.safeDrawing)
                                    .clipToBounds(),
                                content = entry.contentState.value,
                            )
                        }
                    }
                }

                if (hasActiveModal) {
                    SnackbarHost(
                        hostState = snackbarHostState,
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .windowInsetsPadding(WindowInsets.safeDrawing)
                            .padding(bottom = 12.dp),
                    )
                }
            }
        }
    }
}
