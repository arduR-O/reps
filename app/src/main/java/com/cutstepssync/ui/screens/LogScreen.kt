package com.cutstepssync.ui.screens

import android.os.Build
import android.view.HapticFeedbackConstants
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.cutstepssync.data.csv.FitNotesCsv
import com.cutstepssync.data.db.ExerciseEntity
import com.cutstepssync.data.db.ExerciseType
import com.cutstepssync.data.db.TemplateEntity
import com.cutstepssync.data.db.TemplateExerciseEntity
import com.cutstepssync.data.db.TemplateWithExercises
import com.cutstepssync.data.db.WorkoutSetEntity
import com.cutstepssync.data.db.WorkoutSetWithExercise
import com.cutstepssync.domain.analytics.WorkoutAnalytics
import com.cutstepssync.domain.analytics.WorkoutTimeAndText
import com.cutstepssync.ui.QueuedExerciseSlot
import com.cutstepssync.ui.TemplateLoadMode
import com.cutstepssync.ui.components.ContextActionItem
import com.cutstepssync.ui.components.ContextActionSheet
import com.cutstepssync.ui.components.FlatCard
import com.cutstepssync.ui.components.FlatPrTag
import com.cutstepssync.ui.components.LabeledNumericBox
import com.cutstepssync.ui.components.TabularText
import com.cutstepssync.ui.components.clearFocusOnTap
import com.cutstepssync.ui.components.formatDistanceCompact
import com.cutstepssync.ui.components.formatKgCompact
import com.cutstepssync.ui.components.horizontalLongPressDragOrMenu
import com.cutstepssync.ui.components.horizontalReorderContainer
import com.cutstepssync.ui.components.rememberHorizontalReorderState
import com.cutstepssync.ui.share.WorkoutPosterRenderer
import com.cutstepssync.ui.theme.CompanionEventKind
import com.cutstepssync.ui.theme.CompanionExerciseStyle
import com.cutstepssync.ui.theme.CompanionMood
import com.cutstepssync.ui.theme.GymCompanionBadge
import com.cutstepssync.ui.theme.GymCompanionId
import com.cutstepssync.ui.theme.LocalCompanionDirector
import com.cutstepssync.ui.theme.LocalGymCompanionId
import com.cutstepssync.ui.theme.LocalRepsPalette
import com.cutstepssync.ui.theme.LocalWorldEventState
import com.cutstepssync.ui.theme.MuscleGroupColors
import com.cutstepssync.ui.theme.RepsColors
import com.cutstepssync.ui.theme.RepsHaptics
import com.cutstepssync.ui.theme.RepsIcons
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.NumberFormat
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

private const val DAY_PAGER_CENTER = 3650
private const val MAX_WORKOUT_WEIGHT_KG = 1000.0
private const val MAX_WORKOUT_REPS = 500

@Composable
fun LogScreen(
    today: LocalDate,
    selectedDate: LocalDate,
    exercises: List<ExerciseEntity>,
    allSets: List<WorkoutSetWithExercise>,
    precomputedSetsByDate: Map<String, List<WorkoutSetWithExercise>>? = null,
    precomputedSetsByExerciseId: Map<Long, List<WorkoutSetEntity>>? = null,
    templates: List<TemplateWithExercises>,
    queuedByDate: Map<String, List<QueuedExerciseSlot>>,
    activeExerciseIdByDate: Map<String, Long>,
    hcWriteBackEnabled: Boolean,
    hasWriteExercisePermission: Boolean,
    isSyncingWorkouts: Boolean,
    isLoggingSet: Boolean = false,
    barbellWeightKg: Double = 20.0,
    availablePlatesKg: List<Double> = com.cutstepssync.PersistedSyncState.DEFAULT_AVAILABLE_PLATES_KG,
    allExercisesIncludingArchived: List<ExerciseEntity> = exercises,
    activeTemplateNameByDate: Map<String, String> = emptyMap(),
    sessionModeByDate: Map<String, Boolean> = emptyMap(),
    guidedSessionsEnabled: Boolean = false,
    onSelectDate: (LocalDate) -> Unit,
    onSelectExercise: (LocalDate, Long) -> Unit,
    onSetSessionMode: (LocalDate, Boolean) -> Unit = { _, _ -> },
    onAddExerciseToDate: (LocalDate, ExerciseEntity) -> Unit,
    onRemoveExerciseFromDate: (LocalDate, Long) -> Unit = { _, _ -> },
    onRemoveExerciseWithSetsFromDate: (LocalDate, Long, (String, () -> Unit) -> Unit) -> Unit = { _, _, _ -> },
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
    onImportTemplatesCsv: () -> Unit = {},
    onExportTemplatesCsv: () -> Unit = {},
    onSetBarbellWeightKg: ((Double) -> Unit)? = null,
    onSetAvailablePlatesKg: ((List<Double>) -> Unit)? = null,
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
    onOpenExerciseStats: (Long) -> Unit,
    onOpenSyncSettings: (() -> Unit)? = null,
    onShowMessage: (String) -> Unit = {},
    onFinishWorkout: (LocalDate, Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    val pagerAnchorEpochDay = rememberSaveable { today.toEpochDay() }
    val pagerAnchorDate = remember(pagerAnchorEpochDay) { LocalDate.ofEpochDay(pagerAnchorEpochDay) }
    val maxForwardDays = maxOf(
        0,
        ChronoUnit.DAYS.between(pagerAnchorDate, today).toInt(),
        ChronoUnit.DAYS.between(pagerAnchorDate, selectedDate).toInt(),
    )
    val maxPageIndex = (DAY_PAGER_CENTER + maxForwardDays).coerceAtMost(DAY_PAGER_CENTER * 2)
    val initialPage = remember(pagerAnchorDate, selectedDate, maxPageIndex) {
        (DAY_PAGER_CENTER + ChronoUnit.DAYS.between(pagerAnchorDate, selectedDate).toInt())
            .coerceIn(0, maxPageIndex)
    }
    val pagerState = rememberPagerState(
        initialPage = initialPage,
        pageCount = { maxPageIndex + 1 },
    )
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val activePalette = LocalRepsPalette.current
    val worldEvents = LocalWorldEventState.current
    val director = LocalCompanionDirector.current
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current
    val clipboardManager = LocalClipboardManager.current
    val haptic = LocalHapticFeedback.current

    val latestSelectedDate by rememberUpdatedState(selectedDate)
    val latestOnSelectDate by rememberUpdatedState(onSelectDate)
    var lastEmittedPagerDate by remember { mutableStateOf<LocalDate?>(null) }
    var isDraggingQueuePill by remember { mutableStateOf(false) }
    val localSessionModeByDate = remember { mutableStateMapOf<String, Boolean>() }
    val localActiveExerciseIdByDate = remember { mutableStateMapOf<String, Long>() }

    LaunchedEffect(guidedSessionsEnabled) {
        if (!guidedSessionsEnabled) {
            localSessionModeByDate.clear()
        }
    }

    fun setSessionMode(date: LocalDate, inSession: Boolean) {
        localSessionModeByDate[date.toString()] = inSession
        onSetSessionMode(date, inSession)
    }

    fun selectExercise(date: LocalDate, exerciseId: Long) {
        localActiveExerciseIdByDate[date.toString()] = exerciseId
        onSelectExercise(date, exerciseId)
    }

    LaunchedEffect(selectedDate, pagerAnchorDate) {
        if (selectedDate == lastEmittedPagerDate) {
            lastEmittedPagerDate = null
            return@LaunchedEffect
        }
        val rawDelta = ChronoUnit.DAYS.between(pagerAnchorDate, selectedDate)
        if (rawDelta !in -DAY_PAGER_CENTER.toLong()..DAY_PAGER_CENTER.toLong()) return@LaunchedEffect
        val targetPage = (DAY_PAGER_CENTER + rawDelta.toInt()).coerceIn(0, DAY_PAGER_CENTER * 2)
        if (!pagerState.isScrollInProgress && pagerState.currentPage != targetPage) {
            pagerState.scrollToPage(targetPage)
        }
    }

    LaunchedEffect(pagerState) {
        snapshotFlow { pagerState.settledPage }
            .distinctUntilChanged()
            .drop(1)
            .collect { settled ->
                focusManager.clearFocus(force = false)
                keyboardController?.hide()
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                val pageDate = pagerAnchorDate.plusDays((settled - DAY_PAGER_CENTER).toLong())
                if (pageDate != latestSelectedDate) {
                    lastEmittedPagerDate = pageDate
                    latestOnSelectDate(pageDate)
                }
            }
    }

    var showTemplatesSheet by remember { mutableStateOf(false) }
    var showCsvFormatGuide by remember { mutableStateOf(false) }
    var pendingTemplateLoad by remember { mutableStateOf<Pair<LocalDate, TemplateWithExercises>?>(null) }
    var editingTemplate by remember { mutableStateOf<TemplateWithExercises?>(null) }
    var showTemplateBuilder by remember { mutableStateOf(false) }
    var returnToTemplatesAfterEdit by remember { mutableStateOf(false) }
    var showSaveTodayTemplateDialog by remember { mutableStateOf(false) }
    var showExerciseSearchSheet by remember { mutableStateOf(false) }
    var replacingExercise by remember { mutableStateOf<Pair<LocalDate, ExerciseEntity>?>(null) }
    var pendingReplaceWithSets by remember { mutableStateOf<Triple<LocalDate, ExerciseEntity, ExerciseEntity>?>(null) }
    var pendingRemoveWithSets by remember { mutableStateOf<Triple<LocalDate, ExerciseEntity, Int>?>(null) }
    var showQueueManagerSheet by remember { mutableStateOf(false) }
    var queueManagerInlineUndo by remember { mutableStateOf<Pair<String, () -> Unit>?>(null) }
    var showFinishSheet by remember { mutableStateOf(false) }
    var plateCalcRequest by remember { mutableStateOf<Pair<Double, (Double) -> Unit>?>(null) }
    var editingSet by remember { mutableStateOf<WorkoutSetEntity?>(null) }
    var commentingSet by remember { mutableStateOf<WorkoutSetEntity?>(null) }
    var notesExercise by remember { mutableStateOf<ExerciseEntity?>(null) }
    var editingExercise by remember { mutableStateOf<ExerciseEntity?>(null) }

    val dateFormatter = remember { DateTimeFormatter.ofPattern("EEE, MMM d", Locale.US) }
    val setsByDate = precomputedSetsByDate ?: remember(allSets) { allSets.groupBy { it.set.date } }
    val setsByExerciseId = precomputedSetsByExerciseId ?: remember(allSets) {
        allSets.groupBy { it.exercise.id }.mapValues { (_, items) -> items.map { it.set } }
    }
    val currentDateKey = selectedDate.toString()
    val currentDaySets = setsByDate[currentDateKey].orEmpty()
    LaunchedEffect(currentDaySets, queuedByDate, currentDateKey) {
        val slots = queuedByDate[currentDateKey].orEmpty()
        val totalTarget = slots.sumOf { it.targetSets ?: 3 }.coerceAtLeast(12)
        worldEvents.sessionProgress = (currentDaySets.size.toFloat() / totalTarget.toFloat()).coerceIn(0f, 1f)
    }
    val todayExerciseIds = remember(currentDaySets, queuedByDate, currentDateKey) {
        buildSet {
            currentDaySets.forEach { add(it.exercise.id) }
            queuedByDate[currentDateKey].orEmpty().forEach { add(it.exerciseId) }
        }
    }

    fun isDateInSessionMode(date: LocalDate): Boolean {
        val key = date.toString()
        val queued = queuedByDate[key].orEmpty()
        val sets = setsByDate[key].orEmpty()
        if (queued.isEmpty() && sets.isEmpty()) return false
        return sessionModeByDate[key]
            ?: localSessionModeByDate[key]
            ?: (date == today && queued.isNotEmpty() && guidedSessionsEnabled)
    }

    val currentInSession = isDateInSessionMode(selectedDate)

    BackHandler(enabled = currentInSession) {
        focusManager.clearFocus(force = false)
        keyboardController?.hide()
        setSessionMode(selectedDate, false)
    }

    fun copyDayWorkoutToClipboard(date: LocalDate) {
        val key = date.toString()
        val sets = setsByDate[key].orEmpty()
        if (sets.isEmpty()) {
            onShowMessage("No sets logged to copy.")
            return
        }
        val orderIds = queuedByDate[key].orEmpty().map { it.exerciseId }
        val text = WorkoutTimeAndText.formatDayWorkoutAsText(
            date = date,
            daySets = sets,
            exerciseOrderIds = orderIds,
            templateName = activeTemplateNameByDate[key],
        )
        clipboardManager.setText(AnnotatedString(text))
        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        onShowMessage("Copied workout to clipboard")
    }

    var isSharingPoster by remember { mutableStateOf(false) }

    fun shareDayWorkoutPoster(date: LocalDate) {
        if (isSharingPoster) return
        val key = date.toString()
        val sets = setsByDate[key].orEmpty()
        if (sets.isEmpty()) {
            onShowMessage("Log at least 1 set to create a poster.")
            return
        }
        val paletteSnap = activePalette
        val templateSnap = activeTemplateNameByDate[key]
        isSharingPoster = true
        scope.launch {
            try {
                val bitmap = withContext(Dispatchers.Default) {
                    val summary = WorkoutAnalytics.summarizeSession(key, allSets)
                    WorkoutPosterRenderer.renderSessionPoster(
                        date = date,
                        daySets = sets,
                        summary = summary,
                        palette = paletteSnap,
                        templateName = templateSnap,
                    )
                }
                val shared = WorkoutPosterRenderer.sharePosterBitmap(
                    context = context,
                    bitmap = bitmap,
                    filenamePrefix = "reps_session_$key",
                )
                if (shared) {
                    director.emit(CompanionEventKind.POSTER_SHARED, worldEvents = worldEvents)
                } else {
                    onShowMessage("Could not open share sheet.")
                }
            } finally {
                isSharingPoster = false
            }
        }
    }

    fun requestTemplateLoad(date: LocalDate, tpl: TemplateWithExercises, enterSession: Boolean = guidedSessionsEnabled) {
        val dateKey = date.toString()
        val hasExisting = setsByDate[dateKey].orEmpty().isNotEmpty() ||
            queuedByDate[dateKey].orEmpty().isNotEmpty()
        if (hasExisting) {
            pendingTemplateLoad = date to tpl
        } else {
            setSessionMode(date, enterSession)
            onApplyTemplate(date, tpl, TemplateLoadMode.REPLACE)
        }
    }

    fun handleReplacementPicked(date: LocalDate, oldEx: ExerciseEntity, newEx: ExerciseEntity) {
        val loggedCount = setsByDate[date.toString()].orEmpty().count { it.exercise.id == oldEx.id }
        val strengthSet = setOf(ExerciseType.WEIGHT_REPS, ExerciseType.BODYWEIGHT_REPS)
        val typesCompatible = oldEx.type == newEx.type || (oldEx.type in strengthSet && newEx.type in strengthSet)
        if (loggedCount > 0 && typesCompatible) {
            pendingReplaceWithSets = Triple(date, oldEx, newEx)
        } else {
            onReplaceExerciseInDate(date, oldEx.id, newEx, false)
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .nestedScroll(worldEvents.scrollConnection)
            .clearFocusOnTap()
            .background(RepsColors.ScreenBackground),
    ) {
        // Single-row top bar sized so past dates + Today + Finish + icons never crush at fontScale 1.25+
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .padding(horizontal = 4.dp, vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                modifier = Modifier.weight(1f),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(
                    onClick = {
                        scope.launch {
                            pagerState.animateScrollToPage((pagerState.currentPage - 1).coerceAtLeast(0))
                        }
                    },
                    modifier = Modifier.size(42.dp),
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowLeft,
                        contentDescription = "Previous day",
                        tint = RepsColors.TextSecondary,
                    )
                }

                val todayDateFmt = remember { DateTimeFormatter.ofPattern("MMM d", Locale.US) }
                val yearDateFmt = remember { DateTimeFormatter.ofPattern("EEE, MMM d, ''yy", Locale.US) }
                val dateLabel = when {
                    selectedDate == today -> "Today, ${selectedDate.format(todayDateFmt)}"
                    selectedDate.year != today.year -> selectedDate.format(yearDateFmt)
                    else -> selectedDate.format(dateFormatter)
                }
                Text(
                    text = dateLabel,
                    style = MaterialTheme.typography.titleMedium,
                    color = RepsColors.TextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        .weight(1f, fill = false)
                        .clip(RoundedCornerShape(6.dp))
                        .clickable {
                            val todayPage = (DAY_PAGER_CENTER + ChronoUnit.DAYS.between(pagerAnchorDate, today).toInt())
                                .coerceIn(0, DAY_PAGER_CENTER * 2)
                            scope.launch { pagerState.animateScrollToPage(todayPage) }
                        }
                        .padding(horizontal = 3.dp, vertical = 6.dp),
                )

                val canGoNextDay = selectedDate.isBefore(today)
                if (canGoNextDay) {
                    IconButton(
                        onClick = {
                            scope.launch {
                                pagerState.animateScrollToPage(
                                    (pagerState.currentPage + 1).coerceAtMost(maxPageIndex),
                                )
                            }
                        },
                        modifier = Modifier.size(40.dp),
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                            contentDescription = "Next day",
                            tint = RepsColors.TextSecondary,
                        )
                    }
                }

                if (selectedDate != today) {
                    val isAfterToday = selectedDate.isAfter(today)
                    if (!canGoNextDay) Spacer(modifier = Modifier.width(6.dp))
                    Row(
                        modifier = Modifier
                            .heightIn(min = 38.dp)
                            .clip(RoundedCornerShape(7.dp))
                            .background(RepsColors.Surface)
                            .border(1.dp, RepsColors.BorderStrong, RoundedCornerShape(7.dp))
                            .clickable {
                                val todayPage = (DAY_PAGER_CENTER + ChronoUnit.DAYS.between(pagerAnchorDate, today).toInt())
                                    .coerceIn(0, DAY_PAGER_CENTER * 2)
                                scope.launch { pagerState.animateScrollToPage(todayPage) }
                            }
                            .padding(horizontal = 8.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        if (isAfterToday) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowLeft,
                                contentDescription = null,
                                tint = RepsColors.Accent,
                                modifier = Modifier.size(14.dp),
                            )
                        }
                        Text(
                            text = "Today",
                            style = MaterialTheme.typography.labelSmall,
                            color = RepsColors.Accent,
                            maxLines = 1,
                        )
                        if (!isAfterToday) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                                contentDescription = null,
                                tint = RepsColors.Accent,
                                modifier = Modifier.size(14.dp),
                            )
                        }
                    }
                }
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                // Keep Finish in the top bar for today only (past-day finish/sync lives in the exercise ⋮ menu)
                if (currentDaySets.isNotEmpty() && selectedDate == today) {
                    val finishContainer = if (RepsColors.IsLight) {
                        RepsColors.Surface.copy(alpha = 0.94f)
                    } else {
                        RepsColors.GainSubtle
                    }
                    Box(
                        modifier = Modifier
                            .heightIn(min = 40.dp)
                            .clip(RoundedCornerShape(7.dp))
                            .background(finishContainer)
                            .border(1.dp, RepsColors.Gain.copy(alpha = if (RepsColors.IsLight) 0.72f else 0.55f), RoundedCornerShape(7.dp))
                            .clickable { showFinishSheet = true }
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = "Finish",
                            style = MaterialTheme.typography.labelMedium.copy(
                                fontWeight = if (RepsColors.IsLight) FontWeight.SemiBold else MaterialTheme.typography.labelMedium.fontWeight,
                            ),
                            color = RepsColors.Gain,
                            maxLines = 1,
                        )
                    }
                    Spacer(modifier = Modifier.width(4.dp))
                }
                IconButton(
                    onClick = { showTemplatesSheet = true },
                    modifier = Modifier.size(42.dp),
                ) {
                    Icon(
                        imageVector = RepsIcons.Layers,
                        contentDescription = "Templates",
                        tint = RepsColors.TextSecondary,
                    )
                }
                IconButton(
                    onClick = { showExerciseSearchSheet = true },
                    modifier = Modifier.size(42.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Add,
                        contentDescription = "Add exercise",
                        tint = RepsColors.Accent,
                    )
                }
            }
        }

        HorizontalDivider(color = RepsColors.Border, thickness = 1.dp)

        HorizontalPager(
            state = pagerState,
            beyondViewportPageCount = 1,
            userScrollEnabled = !currentInSession && !isDraggingQueuePill,
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
        ) { page ->
            val pageDate = pagerAnchorDate.plusDays((page - DAY_PAGER_CENTER).toLong())
            val pageKey = pageDate.toString()
            DayWorkoutPage(
                date = pageDate,
                exercises = exercises,
                daySets = setsByDate[pageKey].orEmpty(),
                setsByExerciseId = setsByExerciseId,
                templates = templates,
                queuedSlots = queuedByDate[pageKey].orEmpty(),
                explicitActiveExerciseId = activeExerciseIdByDate[pageKey] ?: localActiveExerciseIdByDate[pageKey],
                activeTemplateName = activeTemplateNameByDate[pageKey],
                isSessionMode = isDateInSessionMode(pageDate),
                guidedSessionsEnabled = guidedSessionsEnabled,
                isPageVisible = page == pagerState.settledPage,
                isLoggingSet = isLoggingSet,
                onSetSessionMode = { inSession -> setSessionMode(pageDate, inSession) },
                onSelectExercise = { exId -> selectExercise(pageDate, exId) },
                onReorderExerciseByIds = { fromId, toId -> onReorderExerciseInDateByIds(pageDate, fromId, toId) },
                onDraggingQueueChange = { isDraggingQueuePill = it },
                onRemoveExerciseFromQueue = { exId -> onRemoveExerciseFromDate(pageDate, exId) },
                onRequestRemoveExerciseWithSets = { ex, count -> pendingRemoveWithSets = Triple(pageDate, ex, count) },
                onReplaceExerciseRequest = { ex -> replacingExercise = pageDate to ex },
                onOpenQueueManager = {
                    queueManagerInlineUndo = null
                    showQueueManagerSheet = true
                },
                onApplyTemplate = { tpl -> requestTemplateLoad(pageDate, tpl) },
                onEditTemplate = { tpl ->
                    editingTemplate = tpl
                    showTemplateBuilder = true
                },
                onDuplicateTemplate = onDuplicateTemplate,
                onDeleteTemplate = onDeleteTemplate,
                onOpenTemplates = {
                    if (templates.isEmpty()) {
                        editingTemplate = null
                        showTemplateBuilder = true
                    } else {
                        showTemplatesSheet = true
                    }
                },
                onOpenAddExercise = { showExerciseSearchSheet = true },
                onOpenExerciseStats = onOpenExerciseStats,
                onOpenEditExercise = { ex -> editingExercise = ex },
                onOpenExerciseNotes = { ex -> notesExercise = ex },
                onOpenPlateCalc = { w, onApply -> plateCalcRequest = w to onApply },
                onCopyDayWorkout = { copyDayWorkoutToClipboard(pageDate) },
                onShareDayPoster = { shareDayWorkoutPoster(pageDate) },
                onOpenFinishSheet = { showFinishSheet = true },
                isToday = pageDate == today,
                onLogSet = { exId, w, r, d, du, dur, comment, onSaved ->
                    onLogSet(pageDate, exId, w, r, d, du, dur, comment, onSaved)
                },
                onEditSet = { editingSet = it },
                onCommentSet = { commentingSet = it },
                onDeleteSet = onDeleteSetWithUndo,
            )
        }
    }

    if (showTemplatesSheet) {
        val currentQueued = queuedByDate[currentDateKey].orEmpty()
        val loggedIds = currentDaySets.map { it.exercise.id }.toSet()
        val hasUnlogged = currentQueued.any { it.exerciseId !in loggedIds }
        TemplatesModalSheet(
            templates = templates,
            canSaveToday = currentDaySets.isNotEmpty() || currentQueued.isNotEmpty(),
            isToday = selectedDate == today,
            activeTemplateName = activeTemplateNameByDate[currentDateKey],
            hasUnloggedExercises = hasUnlogged,
            hasAnyDayExercises = currentDaySets.isNotEmpty() || currentQueued.isNotEmpty(),
            onDismiss = { showTemplatesSheet = false },
            onSelectTemplate = { tpl ->
                showTemplatesSheet = false
                requestTemplateLoad(selectedDate, tpl)
            },
            onCreateNew = {
                editingTemplate = null
                returnToTemplatesAfterEdit = true
                showTemplatesSheet = false
                showTemplateBuilder = true
            },
            onEditTemplate = { tpl ->
                editingTemplate = tpl
                returnToTemplatesAfterEdit = true
                showTemplatesSheet = false
                showTemplateBuilder = true
            },
            onDuplicateTemplate = onDuplicateTemplate,
            onDeleteTemplate = onDeleteTemplate,
            onReorderTemplates = onReorderTemplates,
            onClearDayPlan = {
                onClearUnloggedQueue(selectedDate)
                showTemplatesSheet = false
            },
            onSaveTodayAsTemplate = {
                showTemplatesSheet = false
                showSaveTodayTemplateDialog = true
            },
            onImportTemplatesCsv = {
                showTemplatesSheet = false
                onImportTemplatesCsv()
            },
            onExportTemplatesCsv = {
                showTemplatesSheet = false
                onExportTemplatesCsv()
            },
            onOpenCsvFormatGuide = {
                showTemplatesSheet = false
                showCsvFormatGuide = true
            },
        )
    }

    if (showCsvFormatGuide) {
        CsvFormatGuideModalSheet(
            initialTab = CsvFormatTab.TEMPLATES,
            importableTabs = setOf(CsvFormatTab.TEMPLATES),
            onDismiss = { showCsvFormatGuide = false },
            onImportTab = { tab ->
                if (tab == CsvFormatTab.TEMPLATES) onImportTemplatesCsv()
            },
        )
    }

    if (showTemplateBuilder) {
        TemplateBuilderModalSheet(
            existing = editingTemplate,
            exercises = exercises,
            allSets = allSets,
            existingTemplateNames = templates.map { it.template.name },
            onDismiss = {
                showTemplateBuilder = false
                if (returnToTemplatesAfterEdit) {
                    returnToTemplatesAfterEdit = false
                    showTemplatesSheet = true
                }
            },
            onCreateExercise = onCreateExerciseOnly,
            onSave = { id, name, hex, items ->
                onSaveTemplate(id, name, hex, items)
                showTemplateBuilder = false
                if (returnToTemplatesAfterEdit) {
                    returnToTemplatesAfterEdit = false
                    showTemplatesSheet = true
                }
            },
        )
    }

    if (showSaveTodayTemplateDialog) {
        SaveTodayTemplateDialog(
            existingTemplateNames = templates.map { it.template.name },
            isToday = selectedDate == today,
            onDismiss = { showSaveTodayTemplateDialog = false },
            onConfirm = { name, hex ->
                onSaveDateAsTemplate(selectedDate, name, hex)
                showSaveTodayTemplateDialog = false
            },
        )
    }

    if (showExerciseSearchSheet) {
        ExerciseSearchModalSheet(
            exercises = exercises,
            allSets = allSets,
            allExercisesIncludingArchived = allExercisesIncludingArchived,
            todayExerciseIds = todayExerciseIds,
            onDismiss = { showExerciseSearchSheet = false },
            onSelectExercise = { ex ->
                setSessionMode(selectedDate, true)
                onAddExerciseToDate(selectedDate, ex)
                showExerciseSearchSheet = false
            },
            onCreateExercise = { name, category, type ->
                setSessionMode(selectedDate, true)
                onCreateAndAddExercise(selectedDate, name, category, type)
                showExerciseSearchSheet = false
            },
            onEditExercise = onUpdateExercise,
            onSetExerciseArchived = onSetExerciseArchived,
            onDeleteUnusedExercise = onDeleteUnusedExercise,
        )
    }

    pendingTemplateLoad?.let { (targetDate, tpl) ->
        val dayHasLoggedSets = setsByDate[targetDate.toString()].orEmpty().isNotEmpty()
        TemplateLoadModeDialog(
            templateName = tpl.template.name,
            hasLoggedSets = dayHasLoggedSets,
            isToday = targetDate == today,
            onDismiss = { pendingTemplateLoad = null },
            onReplace = {
                setSessionMode(targetDate, guidedSessionsEnabled)
                onApplyTemplate(targetDate, tpl, TemplateLoadMode.REPLACE)
                pendingTemplateLoad = null
            },
            onAppend = {
                setSessionMode(targetDate, guidedSessionsEnabled)
                onApplyTemplate(targetDate, tpl, TemplateLoadMode.APPEND)
                pendingTemplateLoad = null
            },
        )
    }

    replacingExercise?.let { (targetDate, oldEx) ->
        ExerciseSearchModalSheet(
            exercises = exercises,
            allSets = allSets,
            todayExerciseIds = todayExerciseIds,
            replacingExerciseName = oldEx.name,
            initialCategory = oldEx.category,
            excludedExerciseId = oldEx.id,
            onDismiss = { replacingExercise = null },
            onSelectExercise = { newEx ->
                replacingExercise = null
                handleReplacementPicked(targetDate, oldEx, newEx)
            },
            onCreateExercise = { name, category, type ->
                onCreateExerciseOnly(name, category, type) { created ->
                    replacingExercise = null
                    handleReplacementPicked(targetDate, oldEx, created)
                }
            },
        )
    }

    pendingReplaceWithSets?.let { (targetDate, oldEx, newEx) ->
        val loggedCount = setsByDate[targetDate.toString()].orEmpty().count { it.exercise.id == oldEx.id }
        ReplaceLoggedExerciseDialog(
            oldExerciseName = oldEx.name,
            newExerciseName = newEx.name,
            loggedSetCount = loggedCount,
            isToday = targetDate == today,
            onDismiss = { pendingReplaceWithSets = null },
            onMoveSets = {
                onReplaceExerciseInDate(targetDate, oldEx.id, newEx, true)
                pendingReplaceWithSets = null
            },
            onKeepSetsAndAddNext = {
                onReplaceExerciseInDate(targetDate, oldEx.id, newEx, false)
                pendingReplaceWithSets = null
            },
        )
    }

    pendingRemoveWithSets?.let { (targetDate, ex, count) ->
        val setWord = if (count == 1) "1 logged set" else "$count logged sets"
        AlertDialog(
            onDismissRequest = { pendingRemoveWithSets = null },
            containerColor = RepsColors.Surface,
            title = { Text("Remove ${ex.name}?") },
            text = {
                Text(
                    text = "Deletes $setWord on this day and removes ${ex.name} from the queue. You can undo right after.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = RepsColors.TextSecondary,
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        pendingRemoveWithSets = null
                        onRemoveExerciseWithSetsFromDate(targetDate, ex.id) { _, _ -> }
                    },
                ) {
                    Text("Remove", color = RepsColors.Alert)
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingRemoveWithSets = null }) { Text("Cancel") }
            },
        )
    }

    if (showQueueManagerSheet) {
        val exerciseById = remember(exercises, templates) {
            buildMap {
                templates.forEach { tpl ->
                    tpl.orderedItems.forEach { item -> put(item.exercise.id, item.exercise) }
                }
                exercises.forEach { put(it.id, it) }
            }
        }
        val currentQueueEntries = remember(queuedByDate, currentDateKey, currentDaySets, exerciseById) {
            val result = mutableListOf<Pair<ExerciseEntity, QueuedExerciseSlot>>()
            val seen = mutableSetOf<Long>()
            queuedByDate[currentDateKey].orEmpty().forEach { slot ->
                val ex = exerciseById[slot.exerciseId] ?: return@forEach
                if (seen.add(ex.id)) result.add(ex to slot)
            }
            currentDaySets.forEach { item ->
                if (seen.add(item.exercise.id)) {
                    result.add(item.exercise to QueuedExerciseSlot(item.exercise.id))
                }
            }
            result
        }
        val setCountsByEx = remember(currentDaySets) {
            currentDaySets.groupingBy { it.exercise.id }.eachCount()
        }
        DayQueueManagerModalSheet(
            entries = currentQueueEntries,
            loggedCountsByExerciseId = setCountsByEx,
            isToday = selectedDate == today,
            onDismiss = {
                showQueueManagerSheet = false
                queueManagerInlineUndo = null
            },
            onMove = { from, to -> onReorderExerciseInDate(selectedDate, from, to) },
            onMoveByIds = { fromId, toId -> onReorderExerciseInDateByIds(selectedDate, fromId, toId) },
            onReplace = { ex ->
                showQueueManagerSheet = false
                replacingExercise = selectedDate to ex
            },
            onRemove = { exId ->
                val removedName = currentQueueEntries.firstOrNull { it.first.id == exId }?.first?.name ?: "exercise"
                onRemoveExerciseWithSetsFromDate(selectedDate, exId) { _, undoAction ->
                    queueManagerInlineUndo = "Removed $removedName" to {
                        undoAction()
                        queueManagerInlineUndo = null
                    }
                }
            },
            onRemoveWithSets = { ex ->
                onRemoveExerciseWithSetsFromDate(selectedDate, ex.id) { label, undoAction ->
                    queueManagerInlineUndo = label to {
                        undoAction()
                        queueManagerInlineUndo = null
                    }
                }
            },
            inlineUndoLabel = queueManagerInlineUndo?.first,
            onInlineUndo = queueManagerInlineUndo?.second,
            onClearUnlogged = {
                onClearUnloggedQueue(selectedDate)
                showQueueManagerSheet = false
            },
        )
    }

    if (showFinishSheet) {
        val summary = remember(allSets, currentDateKey) {
            WorkoutAnalytics.summarizeSession(currentDateKey, allSets)
        }
        SessionRecapModalSheet(
            date = selectedDate,
            today = today,
            summary = summary,
            hcWriteBackEnabled = hcWriteBackEnabled,
            hasWriteExercisePermission = hasWriteExercisePermission,
            isSyncing = isSyncingWorkouts,
            onDismiss = { showFinishSheet = false },
            onCopyWorkoutText = { copyDayWorkoutToClipboard(selectedDate) },
            onOpenSyncSettings = onOpenSyncSettings,
            onConfirmFinish = { writeToHc ->
                setSessionMode(selectedDate, false)
                onFinishWorkout(selectedDate, writeToHc)
                showFinishSheet = false
            },
        )
    }

    plateCalcRequest?.let { (weight, onApply) ->
        PlateCalculatorDialog(
            targetWeightKg = weight,
            defaultBarWeightKg = barbellWeightKg,
            availablePlatesKg = availablePlatesKg,
            onSetBarbellWeightKg = onSetBarbellWeightKg,
            onSetAvailablePlatesKg = onSetAvailablePlatesKg,
            onApplyWeightKg = onApply,
            onDismiss = { plateCalcRequest = null },
        )
    }

    editingExercise?.let { targetEx ->
        val freshEx = exercises.firstOrNull { it.id == targetEx.id } ?: targetEx
        EditExerciseDialog(
            exercise = freshEx,
            onDismiss = { editingExercise = null },
            onSave = { newName, newCategory, newType, newNotes ->
                onUpdateExercise(freshEx.id, newName, newCategory, newType, newNotes)
                editingExercise = null
            },
        )
    }

    notesExercise?.let { targetEx ->
        val freshEx = exercises.firstOrNull { it.id == targetEx.id }
            ?: allSets.firstOrNull { it.exercise.id == targetEx.id }?.exercise
            ?: targetEx
        ExerciseNotesDialog(
            exerciseName = freshEx.name,
            initialNotes = freshEx.notes,
            onDismiss = { notesExercise = null },
            onSave = { updatedNotes ->
                onUpdateExerciseNotes(freshEx.id, updatedNotes)
                notesExercise = null
            },
        )
    }

    editingSet?.let { target ->
        val ex = exercises.firstOrNull { it.id == target.exerciseId }
            ?: allSets.firstOrNull { it.exercise.id == target.exerciseId }?.exercise
        EditSetDialog(
            set = target,
            exerciseType = ex?.type ?: ExerciseType.WEIGHT_REPS,
            onDismiss = { editingSet = null },
            onSave = { updated ->
                onUpdateSet(updated)
                editingSet = null
            },
            onDelete = {
                onDeleteSetWithUndo(target)
                editingSet = null
            },
        )
    }

    commentingSet?.let { target ->
        SetCommentDialog(
            initialComment = target.comment.orEmpty(),
            onDismiss = { commentingSet = null },
            onSave = { text ->
                onUpdateSet(target.copy(comment = text.trim().takeIf { it.isNotEmpty() }))
                commentingSet = null
            },
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun DayWorkoutPage(
    date: LocalDate,
    exercises: List<ExerciseEntity>,
    daySets: List<WorkoutSetWithExercise>,
    setsByExerciseId: Map<Long, List<WorkoutSetEntity>>,
    templates: List<TemplateWithExercises>,
    queuedSlots: List<QueuedExerciseSlot>,
    explicitActiveExerciseId: Long?,
    activeTemplateName: String?,
    isSessionMode: Boolean,
    guidedSessionsEnabled: Boolean = false,
    isPageVisible: Boolean,
    isLoggingSet: Boolean,
    onSetSessionMode: (Boolean) -> Unit,
    onSelectExercise: (Long) -> Unit,
    onReorderExerciseByIds: (Long, Long) -> Unit = { _, _ -> },
    onDraggingQueueChange: (Boolean) -> Unit = {},
    onRemoveExerciseFromQueue: (Long) -> Unit,
    onRequestRemoveExerciseWithSets: (ExerciseEntity, Int) -> Unit = { _, _ -> },
    onReplaceExerciseRequest: (ExerciseEntity) -> Unit = {},
    onOpenQueueManager: () -> Unit = {},
    onApplyTemplate: (TemplateWithExercises) -> Unit,
    onEditTemplate: (TemplateWithExercises) -> Unit = {},
    onDuplicateTemplate: (TemplateWithExercises) -> Unit = {},
    onDeleteTemplate: (TemplateEntity) -> Unit = {},
    onOpenTemplates: () -> Unit,
    onOpenAddExercise: () -> Unit,
    onOpenExerciseStats: (Long) -> Unit,
    onOpenEditExercise: (ExerciseEntity) -> Unit = {},
    onOpenExerciseNotes: (ExerciseEntity) -> Unit,
    onOpenPlateCalc: (Double, (Double) -> Unit) -> Unit,
    onCopyDayWorkout: () -> Unit = {},
    onShareDayPoster: () -> Unit = {},
    onOpenFinishSheet: () -> Unit = {},
    isToday: Boolean = true,
    onLogSet: (
        exerciseId: Long,
        weightKg: Double?,
        reps: Int?,
        distance: Double?,
        distanceUnit: String?,
        durationSec: Int?,
        comment: String?,
        onSaved: (isPr: Boolean) -> Unit,
    ) -> Unit,
    onAfterSetSaved: (() -> Unit)? = null,
    onEditSet: (WorkoutSetEntity) -> Unit,
    onCommentSet: (WorkoutSetEntity) -> Unit,
    onDeleteSet: (WorkoutSetEntity) -> Unit,
) {
    val exerciseById = remember(exercises, templates) {
        buildMap {
            templates.forEach { tpl ->
                tpl.orderedItems.forEach { item -> put(item.exercise.id, item.exercise) }
            }
            exercises.forEach { put(it.id, it) }
        }
    }

    val queueEntries = remember(queuedSlots, daySets, exerciseById) {
        val result = mutableListOf<Pair<ExerciseEntity, QueuedExerciseSlot>>()
        val seen = mutableSetOf<Long>()
        queuedSlots.forEach { slot ->
            val ex = exerciseById[slot.exerciseId] ?: return@forEach
            if (seen.add(ex.id)) result.add(ex to slot)
        }
        daySets.forEach { item ->
            if (seen.add(item.exercise.id)) {
                result.add(item.exercise to QueuedExerciseSlot(item.exercise.id))
            }
        }
        result
    }

    if (queueEntries.isEmpty()) {
        EmptyDayState(
            isToday = isToday,
            isPageVisible = isPageVisible,
            guidedSessionsEnabled = guidedSessionsEnabled,
            templates = templates,
            onApplyTemplate = onApplyTemplate,
            onEditTemplate = onEditTemplate,
            onDuplicateTemplate = onDuplicateTemplate,
            onDeleteTemplate = onDeleteTemplate,
            onOpenTemplates = onOpenTemplates,
            onOpenAddExercise = onOpenAddExercise,
        )
        return
    }

    AnimatedContent(
        targetState = isSessionMode,
        transitionSpec = {
            if (targetState) {
                (slideInHorizontally(tween(240, easing = FastOutSlowInEasing)) { it / 5 } + fadeIn(tween(200)))
                    .togetherWith(slideOutHorizontally(tween(220, easing = FastOutSlowInEasing)) { -it / 6 } + fadeOut(tween(160)))
            } else {
                (slideInHorizontally(tween(240, easing = FastOutSlowInEasing)) { -it / 5 } + fadeIn(tween(200)))
                    .togetherWith(slideOutHorizontally(tween(220, easing = FastOutSlowInEasing)) { it / 6 } + fadeOut(tween(160)))
            }.using(SizeTransform(clip = false))
        },
        label = "DayWorkoutModeTransition",
    ) { inSession ->
        if (!inSession) {
            FitNotesDayOverview(
                date = date,
                isToday = isToday,
                isPageVisible = isPageVisible,
                activeTemplateName = activeTemplateName,
                queueEntries = queueEntries,
                daySets = daySets,
                onOpenExerciseInSession = { exId ->
                    onSelectExercise(exId)
                    onSetSessionMode(true)
                },
                onEnterSession = {
                    val targetId = explicitActiveExerciseId
                        ?.takeIf { id -> queueEntries.any { it.first.id == id } }
                        ?: queueEntries.first().first.id
                    onSelectExercise(targetId)
                    onSetSessionMode(true)
                },
                onCopyDayWorkout = onCopyDayWorkout,
                onShareDayPoster = onShareDayPoster,
                onOpenAddExercise = onOpenAddExercise,
                onOpenTemplates = onOpenTemplates,
                onReplaceExerciseRequest = onReplaceExerciseRequest,
                onOpenEditExercise = onOpenEditExercise,
                onOpenExerciseStats = onOpenExerciseStats,
                onOpenQueueManager = onOpenQueueManager,
                onRemoveExerciseFromQueue = onRemoveExerciseFromQueue,
                onRequestRemoveExerciseWithSets = onRequestRemoveExerciseWithSets,
                onEditSet = onEditSet,
                onCommentSet = onCommentSet,
                onDeleteSet = onDeleteSet,
            )
        } else {
            GuidedSessionContent(
                date = date,
                isToday = isToday,
                isPageVisible = isPageVisible,
                queueEntries = queueEntries,
                daySets = daySets,
                setsByExerciseId = setsByExerciseId,
                explicitActiveExerciseId = explicitActiveExerciseId,
                isLoggingSet = isLoggingSet,
                onExitToOverview = { onSetSessionMode(false) },
                onSelectExercise = onSelectExercise,
                onReorderExerciseByIds = onReorderExerciseByIds,
                onDraggingQueueChange = onDraggingQueueChange,
                onRemoveExerciseFromQueue = onRemoveExerciseFromQueue,
                onRequestRemoveExerciseWithSets = onRequestRemoveExerciseWithSets,
                onReplaceExerciseRequest = onReplaceExerciseRequest,
                onOpenQueueManager = onOpenQueueManager,
                onOpenExerciseStats = onOpenExerciseStats,
                onOpenEditExercise = onOpenEditExercise,
                onOpenExerciseNotes = onOpenExerciseNotes,
                onOpenPlateCalc = onOpenPlateCalc,
                onCopyDayWorkout = onCopyDayWorkout,
                onShareDayPoster = onShareDayPoster,
                onOpenFinishSheet = onOpenFinishSheet,
                onLogSet = onLogSet,
                onEditSet = onEditSet,
                onCommentSet = onCommentSet,
                onDeleteSet = onDeleteSet,
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class, ExperimentalLayoutApi::class)
@Composable
private fun FitNotesDayOverview(
    date: LocalDate,
    isToday: Boolean,
    isPageVisible: Boolean,
    activeTemplateName: String?,
    queueEntries: List<Pair<ExerciseEntity, QueuedExerciseSlot>>,
    daySets: List<WorkoutSetWithExercise>,
    onOpenExerciseInSession: (Long) -> Unit,
    onEnterSession: () -> Unit,
    onCopyDayWorkout: () -> Unit,
    onShareDayPoster: () -> Unit = {},
    onOpenAddExercise: () -> Unit,
    onOpenTemplates: () -> Unit,
    onReplaceExerciseRequest: (ExerciseEntity) -> Unit,
    onOpenEditExercise: (ExerciseEntity) -> Unit,
    onOpenExerciseStats: (Long) -> Unit,
    onOpenQueueManager: () -> Unit,
    onRemoveExerciseFromQueue: (Long) -> Unit,
    onRequestRemoveExerciseWithSets: (ExerciseEntity, Int) -> Unit,
    onEditSet: (WorkoutSetEntity) -> Unit,
    onCommentSet: (WorkoutSetEntity) -> Unit,
    onDeleteSet: (WorkoutSetEntity) -> Unit,
) {
    val haptic = LocalHapticFeedback.current
    val dateKey = date.toString()

    val setsByExId = remember(daySets) {
        daySets.groupBy { it.exercise.id }.mapValues { (_, list) -> list.map { it.set } }
    }
    val totalSets = daySets.size
    val totalTonnage = remember(daySets) {
        daySets.sumOf { (it.set.weightKg ?: 0.0) * (it.set.reps ?: 0) }
    }
    val prCount = remember(daySets) {
        daySets.count { it.set.isE1rmPr || it.set.isWeightPr || it.set.isRepPr }
    }
    val timeSpanLabel = remember(daySets, dateKey) {
        val validTimes = daySets.mapNotNull { item ->
            WorkoutTimeAndText.formatSameDayClockTime(item.set.date, item.set.timestamp)
                ?.let { item.set.timestamp to it }
        }.sortedBy { it.first }
        when {
            validTimes.isEmpty() -> null
            validTimes.first().second == validTimes.last().second -> validTimes.first().second
            else -> "${validTimes.first().second}–${validTimes.last().second}"
        }
    }
    val hasUnlogged = remember(queueEntries, setsByExId) {
        queueEntries.any { (ex, _) -> setsByExId[ex.id].isNullOrEmpty() }
    }

    var contextExercise by remember { mutableStateOf<ExerciseEntity?>(null) }
    var contextSet by remember { mutableStateOf<Pair<WorkoutSetEntity, ExerciseType>?>(null) }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item(key = "day_summary_card") {
            val statsLine = buildList {
                add(if (queueEntries.size == 1) "1 exercise" else "${queueEntries.size} exercises")
                add(if (totalSets == 1) "1 set" else "$totalSets sets")
                if (totalTonnage > 0.0) add(formatVolumeWithCommas(totalTonnage))
            }.joinToString(" · ")

            FlatCard(
                modifier = Modifier.fillMaxWidth(),
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    // Row 1: Title/PR + Primary CTA (single continuous companion rides the bottom promenade rail)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(3.dp),
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Text(
                                    text = activeTemplateName ?: if (isToday) "Today's Workout" else "Workout Session",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = RepsColors.TextPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f, fill = false),
                                )
                                if (prCount > 0) {
                                    FlatPrTag(label = if (prCount == 1) "1 PR" else "$prCount PRs")
                                }
                            }
                            if (timeSpanLabel != null) {
                                TabularText(
                                    text = timeSpanLabel,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = RepsColors.TextMuted,
                                    maxLines = 1,
                                )
                            }
                        }
                        Row(
                            modifier = Modifier
                                .heightIn(min = 40.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(RepsColors.Accent)
                                .clickable {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    onEnterSession()
                                }
                                .padding(start = 12.dp, end = 8.dp, top = 8.dp, bottom = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(2.dp),
                        ) {
                            Text(
                                text = when {
                                    isToday && totalSets == 0 -> "Start"
                                    isToday && hasUnlogged -> "Resume"
                                    else -> "Log Sets"
                                },
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                color = RepsColors.OnAccent,
                                maxLines = 1,
                            )
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                                contentDescription = null,
                                tint = RepsColors.OnAccent,
                                modifier = Modifier.size(16.dp),
                            )
                        }
                    }

                    // Row 2: Full-width stats + single-line Copy workout (zero truncation or awkward wrap)
                    HorizontalDivider(color = RepsColors.Border.copy(alpha = 0.65f), thickness = 1.dp)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        TabularText(
                            text = statsLine,
                            style = MaterialTheme.typography.bodySmall,
                            color = RepsColors.TextSecondary,
                            maxLines = 1,
                            modifier = Modifier.weight(1f),
                        )
                        if (totalSets > 0) {
                            Spacer(modifier = Modifier.width(6.dp))
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(2.dp),
                            ) {
                                Row(
                                    modifier = Modifier
                                        .heightIn(min = 34.dp)
                                        .clip(RoundedCornerShape(6.dp))
                                        .clickable(onClick = onShareDayPoster)
                                        .padding(horizontal = 6.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Share,
                                        contentDescription = "Share workout poster",
                                        tint = RepsColors.Accent,
                                        modifier = Modifier.size(13.dp),
                                    )
                                    Text(
                                        text = "Poster",
                                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Medium),
                                        color = RepsColors.Accent,
                                        maxLines = 1,
                                    )
                                }
                                Row(
                                    modifier = Modifier
                                        .heightIn(min = 34.dp)
                                        .clip(RoundedCornerShape(6.dp))
                                        .clickable(onClick = onCopyDayWorkout)
                                        .padding(horizontal = 6.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                                ) {
                                    Icon(
                                        imageVector = RepsIcons.ContentCopy,
                                        contentDescription = "Copy day workout",
                                        tint = RepsColors.Accent,
                                        modifier = Modifier.size(13.dp),
                                    )
                                    Text(
                                        text = "Copy",
                                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Medium),
                                        color = RepsColors.Accent,
                                        maxLines = 1,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        items(queueEntries, key = { it.first.id }) { (exercise, slot) ->
            val exSets = setsByExId[exercise.id].orEmpty()
            val targetSets = slot.targetSets
            val targetMet = targetSets != null && exSets.size >= targetSets
            val targetScheme = slot.formatTargetScheme(exercise.type)
            val categoryColor = MuscleGroupColors.colorFor(exercise.category)

            FlatCard(
                modifier = Modifier.fillMaxWidth(),
                contentPadding = PaddingValues(0.dp),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 54.dp)
                        .combinedClickable(
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onOpenExerciseInSession(exercise.id)
                            },
                            onLongClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                contextExercise = exercise
                            },
                        )
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .width(3.dp)
                            .height(26.dp)
                            .clip(RoundedCornerShape(2.dp))
                            .background(categoryColor),
                    )
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(3.dp),
                    ) {
                        Text(
                            text = exercise.name,
                            style = MaterialTheme.typography.titleMedium,
                            color = RepsColors.TextPrimary,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(2.dp),
                        ) {
                            Text(
                                text = exercise.category,
                                style = MaterialTheme.typography.bodySmall,
                                color = RepsColors.TextMuted,
                            )
                            if (targetScheme != null) {
                                TabularText(
                                    text = targetScheme,
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                    color = RepsColors.Accent,
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(4.dp))
                                        .background(RepsColors.AccentSubtle)
                                        .border(1.dp, RepsColors.Accent.copy(alpha = 0.45f), RoundedCornerShape(4.dp))
                                        .padding(horizontal = 5.dp, vertical = 1.dp),
                                )
                            }
                        }
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        val badgeText = when {
                            targetSets != null -> "${exSets.size}/$targetSets"
                            exSets.size == 1 -> "1 set"
                            else -> "${exSets.size} sets"
                        }
                        TabularText(
                            text = badgeText,
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = when {
                                targetMet -> RepsColors.Gain
                                exSets.isNotEmpty() -> RepsColors.TextSecondary
                                else -> RepsColors.TextMuted
                            },
                        )
                        if (targetMet) {
                            Icon(
                                imageVector = Icons.Rounded.Check,
                                contentDescription = null,
                                tint = RepsColors.Gain,
                                modifier = Modifier.size(14.dp),
                            )
                        }
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                            contentDescription = "Open in session",
                            tint = RepsColors.TextMuted,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }

                HorizontalDivider(color = RepsColors.Border, thickness = 1.dp)

                if (exSets.isEmpty()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 44.dp)
                            .clickable { onOpenExerciseInSession(exercise.id) }
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = "No sets logged yet · Tap to log",
                            style = MaterialTheme.typography.bodySmall,
                            color = RepsColors.TextMuted,
                        )
                    }
                } else {
                    exSets.forEachIndexed { idx, set ->
                        val hasPr = set.isE1rmPr || set.isWeightPr || set.isRepPr
                        val hasComment = !set.comment.isNullOrBlank()
                        val clockLabel = remember(set.date, set.timestamp) {
                            WorkoutTimeAndText.formatSameDayClockTime(set.date, set.timestamp)
                        }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 46.dp)
                                .combinedClickable(
                                    onClick = { onEditSet(set) },
                                    onLongClick = {
                                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                        contextSet = set to exercise.type
                                    },
                                )
                                .padding(horizontal = 14.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                modifier = Modifier.weight(1f),
                            ) {
                                TabularText(
                                    text = "${idx + 1}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = RepsColors.TextSecondary,
                                    modifier = Modifier.widthIn(min = 18.dp),
                                )
                                TabularText(
                                    text = formatSetPrimaryLabel(set, exercise.type),
                                    style = MaterialTheme.typography.titleSmall.copy(fontSize = 14.sp),
                                    color = RepsColors.TextPrimary,
                                    modifier = Modifier.weight(1f, fill = false),
                                )
                            }
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                if (hasComment) {
                                    IconButton(
                                        onClick = { onCommentSet(set) },
                                        modifier = Modifier.size(34.dp),
                                    ) {
                                        Icon(
                                            imageVector = RepsIcons.Chat,
                                            contentDescription = "View or edit set note",
                                            tint = RepsColors.Accent,
                                            modifier = Modifier.size(16.dp),
                                        )
                                    }
                                }
                                if (hasPr) {
                                    val isCardioOrTimed = exercise.type == ExerciseType.DISTANCE_TIME ||
                                        exercise.type == ExerciseType.TIME
                                    val prTag = when {
                                        set.isE1rmPr -> "1RM PR"
                                        set.isWeightPr -> if (isCardioOrTimed) "Dist PR" else "Weight PR"
                                        else -> if (isCardioOrTimed) "Time PR" else "Rep PR"
                                    }
                                    FlatPrTag(label = prTag)
                                }
                                if (clockLabel != null) {
                                    TabularText(
                                        text = clockLabel,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = RepsColors.TextMuted,
                                        textAlign = TextAlign.End,
                                        modifier = Modifier.widthIn(min = 38.dp),
                                    )
                                }
                            }
                        }
                        if (idx < exSets.lastIndex) {
                            HorizontalDivider(
                                color = RepsColors.Border.copy(alpha = 0.65f),
                                thickness = 0.5.dp,
                                modifier = Modifier.padding(horizontal = 14.dp),
                            )
                        }
                    }
                }
            }
        }

        item(key = "overview_footer_actions") {
            val footerBtnBg = RepsColors.Surface.copy(alpha = if (RepsColors.IsLight) 0.95f else 0.92f)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 2.dp, bottom = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutlinedButton(
                    onClick = onOpenAddExercise,
                    shape = RoundedCornerShape(8.dp),
                    colors = ButtonDefaults.outlinedButtonColors(containerColor = footerBtnBg),
                    border = BorderStroke(1.dp, RepsColors.BorderStrong),
                    modifier = Modifier
                        .weight(1f)
                        .height(46.dp),
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = null, tint = RepsColors.Accent, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Add Exercise", color = RepsColors.TextPrimary, maxLines = 1)
                }
                OutlinedButton(
                    onClick = onOpenTemplates,
                    shape = RoundedCornerShape(8.dp),
                    colors = ButtonDefaults.outlinedButtonColors(containerColor = footerBtnBg),
                    border = BorderStroke(1.dp, RepsColors.BorderStrong),
                    modifier = Modifier
                        .weight(1f)
                        .height(46.dp),
                ) {
                    Icon(RepsIcons.Layers, contentDescription = null, tint = RepsColors.TextSecondary, modifier = Modifier.size(17.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Templates", color = RepsColors.TextPrimary, maxLines = 1)
                }
            }
        }
    }

    contextExercise?.let { targetEx ->
        val loggedCount = setsByExId[targetEx.id]?.size ?: 0
        ContextActionSheet(
            title = targetEx.name,
            subtitle = listOfNotNull(
                targetEx.category,
                if (loggedCount > 0) "$loggedCount sets logged" else null,
            ).joinToString(" · "),
            onDismiss = { contextExercise = null },
            actions = buildList {
                add(
                    ContextActionItem(
                        label = "Open in Session",
                        icon = RepsIcons.FitnessCenter,
                        onClick = { onOpenExerciseInSession(targetEx.id) },
                    ),
                )
                add(
                    ContextActionItem(
                        label = "Replace Exercise",
                        icon = RepsIcons.SwapHoriz,
                        onClick = { onReplaceExerciseRequest(targetEx) },
                    ),
                )
                add(
                    ContextActionItem(
                        label = "Edit Exercise & Cue",
                        icon = Icons.Rounded.Edit,
                        onClick = { onOpenEditExercise(targetEx) },
                    ),
                )
                add(
                    ContextActionItem(
                        label = "Exercise History & Stats",
                        icon = RepsIcons.History,
                        onClick = { onOpenExerciseStats(targetEx.id) },
                    ),
                )
                if (queueEntries.size > 1) {
                    add(
                        ContextActionItem(
                            label = "Reorder / Manage Day",
                            icon = RepsIcons.DragHandle,
                            onClick = onOpenQueueManager,
                        ),
                    )
                }
                add(
                    ContextActionItem(
                        label = if (loggedCount == 0) "Remove from Day" else "Remove Exercise & $loggedCount Sets",
                        icon = Icons.Rounded.Delete,
                        destructive = true,
                        onClick = {
                            if (loggedCount == 0) {
                                onRemoveExerciseFromQueue(targetEx.id)
                            } else {
                                onRequestRemoveExerciseWithSets(targetEx, loggedCount)
                            }
                        },
                    ),
                )
            },
        )
    }

    contextSet?.let { (set, exType) ->
        val hasNote = !set.comment.isNullOrBlank()
        val clockLabel = WorkoutTimeAndText.formatSameDayClockTime(set.date, set.timestamp)
        ContextActionSheet(
            title = formatSetPrimaryLabel(set, exType),
            subtitle = listOfNotNull(
                clockLabel?.let { "Logged at $it" },
                set.comment?.takeIf { it.isNotBlank() },
            ).joinToString(" · ").takeIf { it.isNotEmpty() },
            onDismiss = { contextSet = null },
            actions = listOf(
                ContextActionItem(
                    label = "Edit Set",
                    icon = Icons.Rounded.Edit,
                    onClick = { onEditSet(set) },
                ),
                ContextActionItem(
                    label = if (hasNote) "View / Edit Note" else "Add Note",
                    icon = RepsIcons.Chat,
                    onClick = { onCommentSet(set) },
                ),
                ContextActionItem(
                    label = "Delete Set",
                    icon = Icons.Rounded.Delete,
                    destructive = true,
                    onClick = { onDeleteSet(set) },
                ),
            ),
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun GuidedSessionContent(
    date: LocalDate,
    isToday: Boolean,
    isPageVisible: Boolean,
    queueEntries: List<Pair<ExerciseEntity, QueuedExerciseSlot>>,
    daySets: List<WorkoutSetWithExercise>,
    setsByExerciseId: Map<Long, List<WorkoutSetEntity>>,
    explicitActiveExerciseId: Long?,
    isLoggingSet: Boolean,
    onExitToOverview: () -> Unit,
    onSelectExercise: (Long) -> Unit,
    onReorderExerciseByIds: (Long, Long) -> Unit,
    onDraggingQueueChange: (Boolean) -> Unit,
    onRemoveExerciseFromQueue: (Long) -> Unit,
    onRequestRemoveExerciseWithSets: (ExerciseEntity, Int) -> Unit,
    onReplaceExerciseRequest: (ExerciseEntity) -> Unit,
    onOpenQueueManager: () -> Unit,
    onOpenExerciseStats: (Long) -> Unit,
    onOpenEditExercise: (ExerciseEntity) -> Unit,
    onOpenExerciseNotes: (ExerciseEntity) -> Unit,
    onOpenPlateCalc: (Double, (Double) -> Unit) -> Unit,
    onCopyDayWorkout: () -> Unit,
    onShareDayPoster: () -> Unit = {},
    onOpenFinishSheet: () -> Unit,
    onLogSet: (
        exerciseId: Long,
        weightKg: Double?,
        reps: Int?,
        distance: Double?,
        distanceUnit: String?,
        durationSec: Int?,
        comment: String?,
        onSaved: (isPr: Boolean) -> Unit,
    ) -> Unit,
    onAfterSetSaved: (() -> Unit)? = null,
    onEditSet: (WorkoutSetEntity) -> Unit,
    onCommentSet: (WorkoutSetEntity) -> Unit,
    onDeleteSet: (WorkoutSetEntity) -> Unit,
) {
    val dateKey = date.toString()
    val haptic = LocalHapticFeedback.current
    val view = LocalView.current
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current
    @OptIn(ExperimentalLayoutApi::class)
    val imeVisible = WindowInsets.isImeVisible

    var selectedExerciseId by remember(dateKey) { mutableStateOf(explicitActiveExerciseId) }
    LaunchedEffect(explicitActiveExerciseId) {
        if (explicitActiveExerciseId != null) {
            selectedExerciseId = explicitActiveExerciseId
        }
    }

    val activeIndex = remember(queueEntries, selectedExerciseId) {
        val idx = queueEntries.indexOfFirst { it.first.id == selectedExerciseId }
        if (idx >= 0) idx else 0
    }
    val activeExercise = queueEntries[activeIndex].first

    val exercisePagerState = rememberPagerState(
        initialPage = activeIndex.coerceIn(0, (queueEntries.size - 1).coerceAtLeast(0)),
        pageCount = { queueEntries.size },
    )
    var programmaticTargetPage by remember(dateKey) { mutableStateOf<Int?>(null) }
    var lastSyncedExerciseId by remember(dateKey) { mutableStateOf<Long?>(activeExercise.id) }
    val latestQueueEntries by rememberUpdatedState(queueEntries)
    val latestSelectedId by rememberUpdatedState(selectedExerciseId)
    val latestOnSelectExercise by rememberUpdatedState(onSelectExercise)

    val queueIdsKey = remember(queueEntries) { queueEntries.map { it.first.id } }
    LaunchedEffect(activeIndex, queueIdsKey) {
        val target = activeIndex.coerceIn(0, (queueEntries.size - 1).coerceAtLeast(0))
        val targetId = queueEntries.getOrNull(target)?.first?.id
        if (exercisePagerState.currentPage != target) {
            programmaticTargetPage = target
            if (targetId == lastSyncedExerciseId) {
                exercisePagerState.scrollToPage(target)
            } else {
                exercisePagerState.animateScrollToPage(target)
            }
            if (exercisePagerState.currentPage == target) {
                programmaticTargetPage = null
            }
        } else {
            programmaticTargetPage = null
        }
        lastSyncedExerciseId = targetId
    }

    LaunchedEffect(exercisePagerState) {
        snapshotFlow { exercisePagerState.settledPage }
            .distinctUntilChanged()
            .drop(1)
            .collect { settled ->
                val pending = programmaticTargetPage
                if (pending != null) {
                    if (settled == pending) programmaticTargetPage = null
                    return@collect
                }
                val entry = latestQueueEntries.getOrNull(settled) ?: return@collect
                if (entry.first.id != latestSelectedId) {
                    focusManager.clearFocus(force = false)
                    keyboardController?.hide()
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    selectedExerciseId = entry.first.id
                    lastSyncedExerciseId = entry.first.id
                    latestOnSelectExercise(entry.first.id)
                }
            }
    }

    val queueRowState = rememberLazyListState()
    val horizontalReorderState = rememberHorizontalReorderState(queueRowState) { fromKey, toKey ->
        val fromId = fromKey as? Long ?: return@rememberHorizontalReorderState
        val toId = toKey as? Long ?: return@rememberHorizontalReorderState
        onReorderExerciseByIds(fromId, toId)
    }
    LaunchedEffect(horizontalReorderState.isDragging) {
        onDraggingQueueChange(horizontalReorderState.isDragging)
    }
    DisposableEffect(Unit) {
        onDispose { onDraggingQueueChange(false) }
    }
    LaunchedEffect(activeIndex) {
        if (!horizontalReorderState.isDragging && activeIndex in queueEntries.indices) {
            queueRowState.animateScrollToItem((activeIndex - 1).coerceAtLeast(0))
        }
    }

    var contextQueueExercise by remember { mutableStateOf<ExerciseEntity?>(null) }
    val loggedCountsByEx = remember(daySets) { daySets.groupingBy { it.exercise.id }.eachCount() }
    val completedExerciseCount = remember(queueEntries, loggedCountsByEx) {
        queueEntries.count { (ex, slot) ->
            val logged = loggedCountsByEx[ex.id] ?: 0
            if (slot.targetSets != null) logged >= slot.targetSets else logged > 0
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        // Pinned Overview chip + horizontal drag-reorderable Exercise Queue Strip
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 50.dp)
                .padding(start = 12.dp, top = 6.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Row(
                modifier = Modifier
                    .heightIn(min = 38.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(RepsColors.Surface)
                    .border(1.dp, RepsColors.BorderStrong, RoundedCornerShape(8.dp))
                    .clickable {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        focusManager.clearFocus(force = false)
                        keyboardController?.hide()
                        onExitToOverview()
                    }
                    .padding(start = 6.dp, end = 9.dp, top = 7.dp, bottom = 7.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowLeft,
                    contentDescription = null,
                    tint = RepsColors.TextSecondary,
                    modifier = Modifier.size(16.dp),
                )
                Text(
                    text = "Overview",
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Medium),
                    color = RepsColors.TextPrimary,
                    maxLines = 1,
                )
            }

            LazyRow(
                state = queueRowState,
                modifier = Modifier
                    .weight(1f)
                    .horizontalReorderContainer(horizontalReorderState),
                contentPadding = PaddingValues(end = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                items(queueEntries, key = { it.first.id }) { (exercise, slot) ->
                    val isSelected = exercise.id == activeExercise.id
                    val isDraggingThis = horizontalReorderState.draggingKey == exercise.id
                    val loggedCount = loggedCountsByEx[exercise.id] ?: 0
                    val targetMet = slot.targetSets != null && loggedCount >= slot.targetSets
                    val progress = when {
                        slot.targetSets != null -> " $loggedCount/${slot.targetSets}"
                        loggedCount > 0 -> " ($loggedCount)"
                        else -> ""
                    }
                    Row(
                        modifier = Modifier
                            .then(if (!isDraggingThis) Modifier.animateItem() else Modifier)
                            .horizontalLongPressDragOrMenu(
                                state = horizontalReorderState,
                                key = exercise.id,
                                onTap = {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    selectedExerciseId = exercise.id
                                    onSelectExercise(exercise.id)
                                },
                                onOpenMenu = { contextQueueExercise = exercise },
                            )
                            .heightIn(min = 38.dp)
                            .widthIn(max = 184.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(if (isSelected || isDraggingThis) RepsColors.SurfaceRaised else RepsColors.Surface)
                            .border(
                                width = if (isDraggingThis) 1.5.dp else 1.dp,
                                color = if (isSelected || isDraggingThis) RepsColors.Accent else RepsColors.Border,
                                shape = RoundedCornerShape(8.dp),
                            )
                            .padding(horizontal = 10.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Text(
                            text = exercise.name,
                            style = MaterialTheme.typography.labelMedium,
                            color = if (isSelected || isDraggingThis) RepsColors.TextPrimary else RepsColors.TextSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false),
                        )
                        if (progress.isNotEmpty()) {
                            TabularText(
                                text = progress,
                                style = MaterialTheme.typography.labelMedium,
                                color = when {
                                    targetMet -> RepsColors.Gain
                                    isSelected -> RepsColors.Accent
                                    else -> RepsColors.TextMuted
                                },
                            )
                        }
                        if (targetMet) {
                            Icon(
                                imageVector = Icons.Rounded.Check,
                                contentDescription = null,
                                tint = RepsColors.Gain,
                                modifier = Modifier.size(13.dp),
                            )
                        }
                    }
                }
            }
        }

        HorizontalDivider(color = RepsColors.Border, thickness = 1.dp)

        // Side-by-side swipeable exercise workspace with zero-FBO draw-phase 120Hz parallax
        HorizontalPager(
            state = exercisePagerState,
            beyondViewportPageCount = 1,
            userScrollEnabled = !horizontalReorderState.isDragging && queueEntries.size > 1,
            key = { idx -> queueEntries.getOrNull(idx)?.first?.id ?: idx },
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
        ) { pageIdx ->
            val entry = queueEntries.getOrNull(pageIdx) ?: return@HorizontalPager
            val (pageExercise, pageSlot) = entry
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        val pageOffset = ((exercisePagerState.currentPage - pageIdx) +
                            exercisePagerState.currentPageOffsetFraction).coerceIn(-1f, 1f)
                        val absOff = abs(pageOffset)
                        val scale = 1f - 0.025f * absOff
                        scaleX = scale
                        scaleY = scale
                        translationX = -pageOffset * size.width * 0.045f
                    },
            ) {
                ExerciseSessionWorkspace(
                    dateKey = dateKey,
                    isToday = isToday,
                    isPageVisible = isPageVisible && pageIdx == exercisePagerState.settledPage,
                    activeExercise = pageExercise,
                    activeSlot = pageSlot,
                    queueCount = queueEntries.size,
                    daySets = daySets,
                    allSetsForActive = setsByExerciseId[pageExercise.id].orEmpty(),
                    isLoggingSet = isLoggingSet,
                    onOpenQueueContext = { contextQueueExercise = pageExercise },
                    onRemoveExerciseFromQueue = { onRemoveExerciseFromQueue(pageExercise.id) },
                    onRequestRemoveExerciseWithSets = { count -> onRequestRemoveExerciseWithSets(pageExercise, count) },
                    onReplaceExerciseRequest = { onReplaceExerciseRequest(pageExercise) },
                    onOpenQueueManager = onOpenQueueManager,
                    onOpenExerciseStats = { onOpenExerciseStats(pageExercise.id) },
                    onOpenEditExercise = { onOpenEditExercise(pageExercise) },
                    onOpenExerciseNotes = { onOpenExerciseNotes(pageExercise) },
                    onOpenPlateCalc = onOpenPlateCalc,
                    onCopyDayWorkout = onCopyDayWorkout,
                    onShareDayPoster = onShareDayPoster,
                    onOpenFinishSheet = onOpenFinishSheet,
                    onLogSet = { exId, w, r, d, du, dur, c, cb ->
                        val preCount = daySets.count { it.exercise.id == pageExercise.id }
                        onLogSet(exId, w, r, d, du, dur, c) { isPr ->
                            cb(isPr)
                            val ssGroup = pageSlot.supersetGroup
                            if (ssGroup != null) {
                                val myCountAfter = preCount + 1
                                val partnerIdx = queueEntries.indexOfFirst { (ex, sl) ->
                                    ex.id != pageExercise.id &&
                                        sl.supersetGroup == ssGroup &&
                                        daySets.count { it.exercise.id == ex.id } < myCountAfter
                                }
                                if (partnerIdx >= 0) {
                                    val partnerId = queueEntries[partnerIdx].first.id
                                    selectedExerciseId = partnerId
                                    onSelectExercise(partnerId)
                                }
                            }
                        }
                    },
                    onAfterSetSaved = null,
                    onEditSet = onEditSet,
                    onCommentSet = onCommentSet,
                    onDeleteSet = onDeleteSet,
                )
            }
        }

        // Pinned Prev / Next Exercise Bar with 48.dp buttons + thumb-zone Queue Manager trigger
        if (queueEntries.size > 1 && !imeVisible) {
            val prevEntry = queueEntries.getOrNull(activeIndex - 1)?.first
            val nextEntry = queueEntries.getOrNull(activeIndex + 1)?.first
            HorizontalDivider(color = RepsColors.Border, thickness = 1.dp)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 58.dp)
                    .background(RepsColors.Surface)
                    .padding(horizontal = 12.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutlinedButton(
                    onClick = {
                        prevEntry?.let {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            selectedExerciseId = it.id
                            onSelectExercise(it.id)
                        }
                    },
                    enabled = prevEntry != null,
                    shape = RoundedCornerShape(8.dp),
                    border = BorderStroke(1.dp, if (prevEntry != null) RepsColors.BorderStrong else RepsColors.Border),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp),
                ) {
                    if (prevEntry != null) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowLeft,
                            contentDescription = null,
                            tint = RepsColors.TextSecondary,
                            modifier = Modifier.size(16.dp),
                        )
                        Spacer(modifier = Modifier.width(2.dp))
                        Text(
                            text = prevEntry.name,
                            style = MaterialTheme.typography.labelMedium,
                            color = RepsColors.TextPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false),
                        )
                    } else {
                        Text(
                            text = "Previous",
                            style = MaterialTheme.typography.labelMedium,
                            color = RepsColors.TextMuted.copy(alpha = 0.62f),
                            maxLines = 1,
                        )
                    }
                }

                Box(
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .widthIn(min = 52.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(RepsColors.Canvas)
                        .border(1.dp, RepsColors.BorderStrong, RoundedCornerShape(8.dp))
                        .clickable {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onOpenQueueManager()
                        }
                        .padding(horizontal = 10.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    TabularText(
                        text = "${activeIndex + 1}/${queueEntries.size}",
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = RepsColors.Accent,
                    )
                }

                OutlinedButton(
                    onClick = {
                        nextEntry?.let {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            selectedExerciseId = it.id
                            onSelectExercise(it.id)
                        }
                    },
                    enabled = nextEntry != null,
                    shape = RoundedCornerShape(8.dp),
                    border = BorderStroke(1.dp, if (nextEntry != null) RepsColors.BorderStrong else RepsColors.Border),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp),
                ) {
                    if (nextEntry != null) {
                        Text(
                            text = nextEntry.name,
                            style = MaterialTheme.typography.labelMedium,
                            color = RepsColors.TextPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false),
                        )
                        Spacer(modifier = Modifier.width(2.dp))
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                            contentDescription = null,
                            tint = RepsColors.TextSecondary,
                            modifier = Modifier.size(16.dp),
                        )
                    } else {
                        Text(
                            text = "Next",
                            style = MaterialTheme.typography.labelMedium,
                            color = RepsColors.TextMuted.copy(alpha = 0.62f),
                            maxLines = 1,
                        )
                    }
                }
            }
        }
    }

    contextQueueExercise?.let { targetEx ->
        val loggedCount = loggedCountsByEx[targetEx.id] ?: 0
        ContextActionSheet(
            title = targetEx.name,
            subtitle = listOfNotNull(
                targetEx.category,
                if (loggedCount > 0) "$loggedCount sets logged" else null,
            ).joinToString(" · "),
            onDismiss = { contextQueueExercise = null },
            actions = buildList {
                add(
                    ContextActionItem(
                        label = "Replace Exercise",
                        icon = RepsIcons.SwapHoriz,
                        onClick = { onReplaceExerciseRequest(targetEx) },
                    ),
                )
                add(
                    ContextActionItem(
                        label = "Edit Exercise & Cue",
                        icon = Icons.Rounded.Edit,
                        onClick = { onOpenEditExercise(targetEx) },
                    ),
                )
                add(
                    ContextActionItem(
                        label = "Exercise History & Stats",
                        icon = RepsIcons.History,
                        onClick = { onOpenExerciseStats(targetEx.id) },
                    ),
                )
                if (queueEntries.size > 1) {
                    add(
                        ContextActionItem(
                            label = "Reorder / Manage Day",
                            icon = RepsIcons.DragHandle,
                            onClick = onOpenQueueManager,
                        ),
                    )
                }
                add(
                    ContextActionItem(
                        label = if (loggedCount == 0) "Remove from Day" else "Remove Exercise & $loggedCount Sets",
                        icon = Icons.Rounded.Delete,
                        destructive = true,
                        onClick = {
                            if (loggedCount == 0) {
                                onRemoveExerciseFromQueue(targetEx.id)
                            } else {
                                onRequestRemoveExerciseWithSets(targetEx, loggedCount)
                            }
                        },
                    ),
                )
            },
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ExerciseSessionWorkspace(
    dateKey: String,
    isToday: Boolean,
    isPageVisible: Boolean,
    activeExercise: ExerciseEntity,
    activeSlot: QueuedExerciseSlot,
    queueCount: Int,
    daySets: List<WorkoutSetWithExercise>,
    allSetsForActive: List<WorkoutSetEntity>,
    isLoggingSet: Boolean,
    onOpenQueueContext: () -> Unit,
    onRemoveExerciseFromQueue: () -> Unit,
    onRequestRemoveExerciseWithSets: (Int) -> Unit,
    onReplaceExerciseRequest: () -> Unit,
    onOpenQueueManager: () -> Unit,
    onOpenExerciseStats: () -> Unit,
    onOpenEditExercise: () -> Unit,
    onOpenExerciseNotes: () -> Unit,
    onOpenPlateCalc: (Double, (Double) -> Unit) -> Unit,
    onCopyDayWorkout: () -> Unit,
    onShareDayPoster: () -> Unit = {},
    onOpenFinishSheet: () -> Unit,
    onLogSet: (
        exerciseId: Long,
        weightKg: Double?,
        reps: Int?,
        distance: Double?,
        distanceUnit: String?,
        durationSec: Int?,
        comment: String?,
        onSaved: (isPr: Boolean) -> Unit,
    ) -> Unit,
    onAfterSetSaved: (() -> Unit)? = null,
    onEditSet: (WorkoutSetEntity) -> Unit,
    onCommentSet: (WorkoutSetEntity) -> Unit,
    onDeleteSet: (WorkoutSetEntity) -> Unit,
) {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val activePalette = LocalRepsPalette.current
    val worldEvents = LocalWorldEventState.current
    val director = LocalCompanionDirector.current
    val view = LocalView.current
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current
    val scope = rememberCoroutineScope()
    val companionId = LocalGymCompanionId.current
    val activeExerciseStyle = remember(activeExercise.category, activeExercise.name) {
        CompanionExerciseStyle.fromExercise(activeExercise.category, activeExercise.name)
    }

    var companionBurstMood by remember(activeExercise.id, dateKey) { mutableStateOf<CompanionMood?>(null) }
    var companionBurstNonce by remember(activeExercise.id, dateKey) { mutableIntStateOf(0) }
    // (baselineLastSetIdBeforeSave, isPr) -> waits for Room Flow to emit the newly inserted row
    var pendingHighlight by remember(activeExercise.id, dateKey) { mutableStateOf<Pair<Long?, Boolean>?>(null) }
    var highlightTriggerNonce by remember(activeExercise.id, dateKey) { mutableIntStateOf(0) }
    var highlightedSetId by remember(activeExercise.id, dateKey) { mutableStateOf<Long?>(null) }
    var highlightedSetIsPr by remember(activeExercise.id, dateKey) { mutableStateOf(false) }
    val highlightAlpha = remember(activeExercise.id, dateKey) { Animatable(0f) }
    val setListState = rememberLazyListState()

    LaunchedEffect(companionBurstNonce) {
        val burst = companionBurstMood ?: return@LaunchedEffect
        delay(if (burst == CompanionMood.PR_CELEBRATION) 2400L else 1600L)
        companionBurstMood = null
    }

    val todaySetsForActive = remember(daySets, activeExercise.id) {
        daySets.filter { it.exercise.id == activeExercise.id }.map { it.set }
    }
    val latestSetTimestampMs = todaySetsForActive.lastOrNull()?.timestamp
    LaunchedEffect(todaySetsForActive.lastOrNull()?.id, pendingHighlight) {
        val pending = pendingHighlight ?: return@LaunchedEffect
        val latestId = todaySetsForActive.lastOrNull()?.id ?: return@LaunchedEffect
        if (latestId == pending.first) return@LaunchedEffect
        pendingHighlight = null
        highlightedSetId = latestId
        highlightedSetIsPr = pending.second
        highlightTriggerNonce++
    }
    // Separate key so clearing pendingHighlight never cancels the fade or auto-scroll
    LaunchedEffect(highlightTriggerNonce) {
        if (highlightTriggerNonce == 0) return@LaunchedEffect
        val lastIdx = todaySetsForActive.lastIndex
        if (lastIdx >= 0) {
            setListState.animateScrollToItem(lastIdx)
        }
        highlightAlpha.snapTo(1f)
        highlightAlpha.animateTo(
            targetValue = 0f,
            animationSpec = tween(durationMillis = 1050, easing = FastOutSlowInEasing),
        )
        highlightedSetId = null
    }
    val targetMet = activeSlot.targetSets != null && todaySetsForActive.size >= activeSlot.targetSets
    val resolvedCompanionMood = companionBurstMood ?: if (targetMet) CompanionMood.TARGET_DONE else CompanionMood.IDLE

    val priorSeedSet = remember(allSetsForActive, dateKey, activeExercise.type) {
        val lastPriorDate = allSetsForActive.lastOrNull { it.date < dateKey }?.date ?: return@remember null
        val priorSessionSets = allSetsForActive.filter { it.date == lastPriorDate }
        when (activeExercise.type) {
            ExerciseType.WEIGHT_REPS -> priorSessionSets.maxByOrNull { s ->
                val w = s.weightKg ?: 0.0
                val r = s.reps ?: 0
                if (w > 0.0 && r > 0) WorkoutAnalytics.estimate1Rm(w, r) else 0.0
            } ?: priorSessionSets.firstOrNull()
            ExerciseType.BODYWEIGHT_REPS -> priorSessionSets.maxByOrNull { it.reps ?: 0 } ?: priorSessionSets.firstOrNull()
            ExerciseType.DISTANCE_TIME, ExerciseType.TIME -> priorSessionSets.firstOrNull()
        }
    }
    val priorTopLabel = remember(activeExercise, allSetsForActive, dateKey) {
        WorkoutAnalytics.buildPriorTopSetLabel(activeExercise, allSetsForActive, dateKey)
    }
    val beatLastCue = remember(activeExercise, allSetsForActive, dateKey, activeSlot.normalizedMaxReps, todaySetsForActive.size) {
        WorkoutAnalytics.buildBeatLastCue(
            exercise = activeExercise,
            allSetsForExercise = allSetsForActive,
            currentDate = dateKey,
            targetRepsMax = activeSlot.normalizedMaxReps,
            nextSetIndex = todaySetsForActive.size,
        )
    }
    val seedSet = todaySetsForActive.lastOrNull() ?: priorSeedSet

    var hasUserEditedInputs by rememberSaveable(activeExercise.id, dateKey, activeExercise.type) {
        mutableStateOf(false)
    }
    var weightText by rememberSaveable(activeExercise.id, dateKey, activeExercise.type) {
        mutableStateOf(
            when (activeExercise.type) {
                ExerciseType.BODYWEIGHT_REPS -> seedSet?.weightKg?.takeIf { it > 0.0 }?.let(::formatKgCompact).orEmpty()
                else -> seedSet?.weightKg?.let(::formatKgCompact).orEmpty()
            },
        )
    }
    var repsText by rememberSaveable(activeExercise.id, dateKey, activeExercise.type) {
        mutableStateOf((seedSet?.reps ?: activeSlot.targetReps)?.toString().orEmpty())
    }
    var distanceText by rememberSaveable(activeExercise.id, dateKey, activeExercise.type) {
        mutableStateOf(seedSet?.distance?.takeIf { it > 0.0 }?.let(::formatDistanceCompact).orEmpty())
    }
    var distanceUnit by rememberSaveable(activeExercise.id, dateKey, activeExercise.type) {
        mutableStateOf(seedSet?.distanceUnit?.takeIf { it.isNotBlank() } ?: "km")
    }
    var timeText by rememberSaveable(activeExercise.id, dateKey, activeExercise.type) {
        mutableStateOf(seedSet?.durationSec?.let(FitNotesCsv::formatDurationCompact).orEmpty())
    }

    LaunchedEffect(
        seedSet?.id,
        seedSet?.weightKg,
        seedSet?.reps,
        seedSet?.distance,
        seedSet?.distanceUnit,
        seedSet?.durationSec,
        activeExercise.type,
        activeSlot.targetReps,
    ) {
        if (!hasUserEditedInputs) {
            weightText = when (activeExercise.type) {
                ExerciseType.BODYWEIGHT_REPS -> seedSet?.weightKg?.takeIf { it > 0.0 }?.let(::formatKgCompact).orEmpty()
                else -> seedSet?.weightKg?.let(::formatKgCompact).orEmpty()
            }
            repsText = (seedSet?.reps ?: activeSlot.targetReps)?.toString().orEmpty()
            distanceText = seedSet?.distance?.takeIf { it > 0.0 }?.let(::formatDistanceCompact).orEmpty()
            distanceUnit = seedSet?.distanceUnit?.takeIf { it.isNotBlank() } ?: "km"
            timeText = seedSet?.durationSec?.let(FitNotesCsv::formatDurationCompact).orEmpty()
        }
    }

    var showHistorySheet by remember(activeExercise.id, dateKey) { mutableStateOf(false) }
    var headerMenuExpanded by remember(activeExercise.id, dateKey) { mutableStateOf(false) }
    var showQuickLogDialog by remember(activeExercise.id, dateKey) { mutableStateOf(false) }
    var contextSet by remember { mutableStateOf<WorkoutSetEntity?>(null) }

    val secondFieldFocus = remember(activeExercise.id, dateKey, activeExercise.type) { FocusRequester() }

    fun copySetIntoInputs(copied: WorkoutSetEntity) {
        hasUserEditedInputs = true
        when (activeExercise.type) {
            ExerciseType.WEIGHT_REPS -> {
                copied.weightKg?.let { weightText = formatKgCompact(it) }
                copied.reps?.let { repsText = it.toString() }
            }
            ExerciseType.BODYWEIGHT_REPS -> {
                weightText = copied.weightKg?.takeIf { it > 0.0 }?.let(::formatKgCompact).orEmpty()
                copied.reps?.let { repsText = it.toString() }
            }
            ExerciseType.DISTANCE_TIME -> {
                distanceText = copied.distance?.takeIf { it > 0.0 }?.let(::formatDistanceCompact).orEmpty()
                copied.distanceUnit?.takeIf { it.isNotBlank() }?.let { distanceUnit = it }
                timeText = copied.durationSec?.let(FitNotesCsv::formatDurationCompact).orEmpty()
            }
            ExerciseType.TIME -> {
                copied.durationSec?.let { timeText = FitNotesCsv.formatDurationCompact(it) }
            }
        }
    }

    val parsedWeight = weightText.replace(',', '.').trim().toDoubleOrNull()
        ?.takeIf { it.isFinite() && it in 0.0..MAX_WORKOUT_WEIGHT_KG }
    val parsedReps = repsText.trim().toIntOrNull()?.takeIf { it in 1..MAX_WORKOUT_REPS }
    val maxDistForUnit = if (distanceUnit.equals("m", ignoreCase = true) ||
        distanceUnit.equals("ft", ignoreCase = true) ||
        distanceUnit.equals("yd", ignoreCase = true)
    ) 1_000_000.0 else 1000.0
    val parsedDistance = distanceText.replace(',', '.').trim().toDoubleOrNull()
        ?.takeIf { it.isFinite() && it in 0.0..maxDistForUnit }
    val parsedDuration = FitNotesCsv.parseDurationSeconds(timeText)?.takeIf { it > 0 }

    val canSave = !isLoggingSet && when (activeExercise.type) {
        ExerciseType.WEIGHT_REPS -> parsedWeight != null && parsedReps != null
        ExerciseType.BODYWEIGHT_REPS -> parsedReps != null && (weightText.isBlank() || parsedWeight != null)
        ExerciseType.DISTANCE_TIME -> (distanceText.isBlank() || parsedDistance != null) &&
            (timeText.isBlank() || parsedDuration != null) &&
            ((parsedDistance != null && parsedDistance > 0.0) || parsedDuration != null)
        ExerciseType.TIME -> parsedDuration != null
    }

    fun performConfirmHaptic() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            view.performHapticFeedback(HapticFeedbackConstants.CONFIRM)
        } else {
            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        }
    }

    fun submitSet() {
        if (!canSave) return
        performConfirmHaptic()
        focusManager.clearFocus(force = true)
        keyboardController?.hide()
        val baselineLastId = todaySetsForActive.lastOrNull()?.id
        val onSaved: (Boolean) -> Unit = { isPr ->
            hasUserEditedInputs = false
            pendingHighlight = baselineLastId to isPr
            companionBurstMood = if (isPr) CompanionMood.PR_CELEBRATION else CompanionMood.LOGGED_SET
            companionBurstNonce++
            if (isPr) {
                RepsHaptics.performPrCelebration(context)
                director.emit(CompanionEventKind.PR_HIT, exerciseStyle = activeExerciseStyle, worldEvents = worldEvents)
            } else {
                RepsHaptics.performSetSaved(context)
                director.emit(CompanionEventKind.SET_LOGGED, exerciseStyle = activeExerciseStyle, worldEvents = worldEvents)
            }
            onAfterSetSaved?.invoke()
        }
        val cleanDist = parsedDistance?.takeIf { it > 0.0 }
        when (activeExercise.type) {
            ExerciseType.WEIGHT_REPS -> onLogSet(
                activeExercise.id,
                parsedWeight,
                parsedReps,
                null,
                null,
                null,
                null,
                onSaved,
            )
            ExerciseType.BODYWEIGHT_REPS -> onLogSet(
                activeExercise.id,
                parsedWeight ?: 0.0,
                parsedReps,
                null,
                null,
                null,
                null,
                onSaved,
            )
            ExerciseType.DISTANCE_TIME -> onLogSet(
                activeExercise.id,
                null,
                null,
                cleanDist,
                if (cleanDist != null) distanceUnit else null,
                parsedDuration,
                null,
                onSaved,
            )
            ExerciseType.TIME -> onLogSet(
                activeExercise.id,
                null,
                null,
                null,
                null,
                parsedDuration,
                null,
                onSaved,
            )
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 12.dp),
    ) {
        // Exercise Header Row with prominent template rep range + top-aligned 44dp action targets
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 52.dp)
                .padding(top = 6.dp, bottom = 2.dp),
            verticalAlignment = Alignment.Top,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Column(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(6.dp))
                    .combinedClickable(
                        onClick = onOpenExerciseNotes,
                        onLongClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            onOpenQueueContext()
                        },
                    )
                    .padding(top = 4.dp, end = 4.dp),
                verticalArrangement = Arrangement.spacedBy(5.dp, Alignment.CenterVertically),
            ) {
                Text(
                    text = activeExercise.name,
                    style = MaterialTheme.typography.titleLarge.copy(
                        fontSize = 16.5.sp,
                        lineHeight = 20.sp,
                        letterSpacing = (-0.2).sp,
                    ),
                    color = RepsColors.TextPrimary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                @OptIn(ExperimentalLayoutApi::class)
                androidx.compose.foundation.layout.FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    val targetLabel = activeSlot.formatTargetScheme(activeExercise.type)
                    if (targetLabel != null) {
                        TabularText(
                            text = targetLabel,
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = RepsColors.Accent,
                            modifier = Modifier
                                .clip(RoundedCornerShape(4.dp))
                                .background(RepsColors.AccentSubtle)
                                .border(1.dp, RepsColors.Accent.copy(alpha = 0.45f), RoundedCornerShape(4.dp))
                                .padding(horizontal = 6.dp, vertical = 1.dp),
                        )
                    }
                    activeSlot.formatSupersetLabel()?.let { ssLabel ->
                        TabularText(
                            text = ssLabel,
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                            color = RepsColors.ChartBlue,
                            modifier = Modifier
                                .clip(RoundedCornerShape(4.dp))
                                .background(RepsColors.ChartBlueSubtle)
                                .border(1.dp, RepsColors.ChartBlue.copy(alpha = 0.45f), RoundedCornerShape(4.dp))
                                .padding(horizontal = 5.dp, vertical = 1.dp),
                        )
                    }
                    val secondaryBits = listOfNotNull(
                        if (targetLabel == null || (priorTopLabel == null && beatLastCue == null)) activeExercise.category else null,
                        beatLastCue?.lastSummary ?: priorTopLabel,
                    ).joinToString(" · ")
                    if (secondaryBits.isNotEmpty()) {
                        TabularText(
                            text = secondaryBits,
                            style = MaterialTheme.typography.bodySmall,
                            color = RepsColors.TextSecondary,
                            maxLines = 1,
                        )
                    }
                    if (beatLastCue != null) {
                        TabularText(
                            text = "· ${beatLastCue.nextTarget}",
                            style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                            color = if (beatLastCue.alreadyBeatenToday) RepsColors.Gain else RepsColors.Accent,
                            maxLines = 1,
                        )
                    }
                    if (activeExercise.notes.isNotBlank()) {
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(4.dp))
                                .background(RepsColors.SurfaceRaised)
                                .border(1.dp, RepsColors.BorderStrong, RoundedCornerShape(4.dp))
                                .padding(horizontal = 5.dp, vertical = 1.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(3.dp),
                        ) {
                            Icon(
                                imageVector = RepsIcons.Chat,
                                contentDescription = null,
                                tint = RepsColors.Accent,
                                modifier = Modifier.size(11.dp),
                            )
                            Text(
                                text = "Cue",
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Medium),
                                color = RepsColors.TextSecondary,
                                maxLines = 1,
                            )
                        }
                    }
                }
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(0.dp),
            ) {
                IconButton(
                    onClick = onReplaceExerciseRequest,
                    modifier = Modifier.size(44.dp),
                ) {
                    Icon(
                        imageVector = RepsIcons.SwapHoriz,
                        contentDescription = "Replace exercise",
                        tint = RepsColors.TextSecondary,
                        modifier = Modifier.size(20.dp),
                    )
                }
                IconButton(
                    onClick = { showHistorySheet = true },
                    modifier = Modifier.size(44.dp),
                ) {
                    Icon(
                        imageVector = RepsIcons.History,
                        contentDescription = "Exercise history",
                        tint = RepsColors.TextSecondary,
                        modifier = Modifier.size(20.dp),
                    )
                }
                Box {
                    IconButton(
                        onClick = { headerMenuExpanded = true },
                        modifier = Modifier.size(44.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.MoreVert,
                            contentDescription = "Exercise options",
                            tint = RepsColors.TextSecondary,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                    DropdownMenu(
                        expanded = headerMenuExpanded,
                        onDismissRequest = { headerMenuExpanded = false },
                        containerColor = RepsColors.SurfaceRaised,
                    ) {
                        DropdownMenuItem(
                            text = { Text("Replace Exercise") },
                            onClick = {
                                headerMenuExpanded = false
                                onReplaceExerciseRequest()
                            },
                        )
                        DropdownMenuItem(
                            text = {
                                Text(
                                    text = if (todaySetsForActive.isEmpty()) {
                                        "Remove from Day"
                                    } else {
                                        "Remove Exercise & ${todaySetsForActive.size} Sets"
                                    },
                                    color = RepsColors.Alert,
                                )
                            },
                            onClick = {
                                headerMenuExpanded = false
                                if (todaySetsForActive.isEmpty()) {
                                    onRemoveExerciseFromQueue()
                                } else {
                                    onRequestRemoveExerciseWithSets(todaySetsForActive.size)
                                }
                            },
                        )
                        if (queueCount > 1) {
                            DropdownMenuItem(
                                text = { Text("Reorder / Manage Day") },
                                onClick = {
                                    headerMenuExpanded = false
                                    onOpenQueueManager()
                                },
                            )
                        }
                        DropdownMenuItem(
                            text = { Text("Exercise Statistics") },
                            onClick = {
                                headerMenuExpanded = false
                                onOpenExerciseStats()
                            },
                        )
                        DropdownMenuItem(
                            text = { Text("Edit Exercise") },
                            onClick = {
                                headerMenuExpanded = false
                                onOpenEditExercise()
                            },
                        )
                        DropdownMenuItem(
                            text = {
                                Text(if (activeExercise.notes.isNotBlank()) "Edit Exercise Cue" else "Add Exercise Cue")
                            },
                            onClick = {
                                headerMenuExpanded = false
                                onOpenExerciseNotes()
                            },
                        )
                        if (activeExercise.type == ExerciseType.WEIGHT_REPS) {
                            DropdownMenuItem(
                                text = { Text("Plate Calculator") },
                                onClick = {
                                    headerMenuExpanded = false
                                    onOpenPlateCalc(parsedWeight ?: seedSet?.weightKg ?: 20.0) { appliedKg ->
                                        hasUserEditedInputs = true
                                        weightText = formatKgCompact(appliedKg)
                                    }
                                },
                            )
                        }
                        if (activeExercise.type == ExerciseType.WEIGHT_REPS || activeExercise.type == ExerciseType.BODYWEIGHT_REPS) {
                            DropdownMenuItem(
                                text = { Text("Quick Log (Voice / Text)") },
                                onClick = {
                                    headerMenuExpanded = false
                                    showQuickLogDialog = true
                                },
                            )
                        }
                        if (daySets.isNotEmpty()) {
                            HorizontalDivider(color = RepsColors.Border, thickness = 1.dp)
                            DropdownMenuItem(
                                text = { Text("Copy Day's Workout") },
                                onClick = {
                                    headerMenuExpanded = false
                                    onCopyDayWorkout()
                                },
                            )
                            DropdownMenuItem(
                                text = { Text("Share Workout Poster") },
                                onClick = {
                                    headerMenuExpanded = false
                                    onShareDayPoster()
                                },
                            )
                        }
                        if (!isToday && daySets.isNotEmpty()) {
                            DropdownMenuItem(
                                text = { Text("Finish & Sync Workout") },
                                onClick = {
                                    headerMenuExpanded = false
                                    onOpenFinishSheet()
                                },
                            )
                        }
                    }
                }
            }
        }

        // Pixel-locked Direct Numeric Input Row + Confident Wide Save Button
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 6.dp, bottom = 10.dp),
            verticalAlignment = Alignment.Bottom,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            val repRangePlaceholder = activeSlot.formatRepRange().orEmpty()
            val repsFieldLabel = if (repRangePlaceholder.isNotEmpty()) "Reps ($repRangePlaceholder)" else "Reps"
            when (activeExercise.type) {
                ExerciseType.WEIGHT_REPS -> {
                    LabeledNumericBox(
                        label = "Weight (kg)",
                        value = weightText,
                        onValueChange = { raw ->
                            hasUserEditedInputs = true
                            // Auto-split shorthand ("80x12", "85 for 8") only on multi-char paste so incremental
                            // typing ("80 1" -> "2") never splits mid-number and corrupts Weight into 802 kg.
                            val isMultiCharPaste = raw.length - weightText.length >= 3
                            val quick = if (isMultiCharPaste && raw.any { ch -> ch == 'x' || ch == 'X' || ch == '×' || ch == '*' || ch == ' ' || ch.isLetter() }) {
                                WorkoutAnalytics.parseQuickSetInput(raw, seedSet?.weightKg, seedSet?.reps)
                            } else {
                                null
                            }
                            if (quick != null && quick.weightKg != null) {
                                weightText = formatKgCompact(quick.weightKg)
                                repsText = quick.reps.toString()
                            } else {
                                weightText = raw
                            }
                        },
                        isError = weightText.isNotBlank() && parsedWeight == null,
                        keyboardOptions = KeyboardOptions(
                            keyboardType = KeyboardType.Decimal,
                            imeAction = ImeAction.Next,
                        ),
                        keyboardActions = KeyboardActions(onNext = { secondFieldFocus.requestFocus() }),
                        onEnterPressed = { secondFieldFocus.requestFocus() },
                        modifier = Modifier.weight(0.39f),
                    )
                    LabeledNumericBox(
                        label = repsFieldLabel,
                        value = repsText,
                        onValueChange = {
                            hasUserEditedInputs = true
                            repsText = it
                        },
                        placeholder = repRangePlaceholder,
                        isError = repsText.isNotBlank() && parsedReps == null,
                        keyboardOptions = KeyboardOptions(
                            keyboardType = KeyboardType.Number,
                            imeAction = ImeAction.Done,
                        ),
                        keyboardActions = KeyboardActions(onDone = { submitSet() }),
                        onEnterPressed = { submitSet() },
                        focusRequester = secondFieldFocus,
                        modifier = Modifier.weight(0.28f),
                    )
                }

                ExerciseType.BODYWEIGHT_REPS -> {
                    LabeledNumericBox(
                        label = repsFieldLabel,
                        value = repsText,
                        onValueChange = {
                            hasUserEditedInputs = true
                            repsText = it
                        },
                        placeholder = repRangePlaceholder,
                        isError = repsText.isNotBlank() && parsedReps == null,
                        keyboardOptions = KeyboardOptions(
                            keyboardType = KeyboardType.Number,
                            imeAction = ImeAction.Next,
                        ),
                        keyboardActions = KeyboardActions(onNext = { secondFieldFocus.requestFocus() }),
                        onEnterPressed = { secondFieldFocus.requestFocus() },
                        modifier = Modifier.weight(0.39f),
                    )
                    LabeledNumericBox(
                        label = "Added (kg)",
                        value = weightText,
                        onValueChange = {
                            hasUserEditedInputs = true
                            weightText = it
                        },
                        placeholder = "0",
                        isError = weightText.isNotBlank() && parsedWeight == null,
                        keyboardOptions = KeyboardOptions(
                            keyboardType = KeyboardType.Decimal,
                            imeAction = ImeAction.Done,
                        ),
                        keyboardActions = KeyboardActions(onDone = { submitSet() }),
                        onEnterPressed = { submitSet() },
                        focusRequester = secondFieldFocus,
                        modifier = Modifier.weight(0.28f),
                    )
                }

                ExerciseType.DISTANCE_TIME -> {
                    LabeledNumericBox(
                        label = "Distance ($distanceUnit)",
                        value = distanceText,
                        onValueChange = {
                            hasUserEditedInputs = true
                            distanceText = it
                        },
                        isError = distanceText.isNotBlank() && parsedDistance == null,
                        keyboardOptions = KeyboardOptions(
                            keyboardType = KeyboardType.Decimal,
                            imeAction = ImeAction.Next,
                        ),
                        keyboardActions = KeyboardActions(onNext = { secondFieldFocus.requestFocus() }),
                        modifier = Modifier.weight(0.32f),
                    )
                    OutlinedButton(
                        onClick = {
                            hasUserEditedInputs = true
                            val currentVal = distanceText.replace(',', '.').trim().toDoubleOrNull()
                                ?.takeIf { it.isFinite() && it >= 0.0 }
                            val metersFactor = when (distanceUnit.lowercase(Locale.ROOT)) {
                                "km" -> 1000.0
                                "m" -> 1.0
                                "mi" -> 1609.344
                                "ft" -> 0.3048
                                "yd" -> 0.9144
                                else -> 1.0
                            }
                            val targetUnit = when (distanceUnit.lowercase(Locale.ROOT)) {
                                "km" -> "m"
                                "m" -> "mi"
                                else -> "km"
                            }
                            distanceUnit = targetUnit
                            if (currentVal != null && currentVal > 0.0) {
                                val meters = currentVal * metersFactor
                                val converted = when (targetUnit) {
                                    "m" -> meters
                                    "mi" -> meters / 1609.344
                                    else -> meters / 1000.0
                                }
                                distanceText = formatDistanceCompact(converted)
                            }
                        },
                        shape = RoundedCornerShape(8.dp),
                        border = BorderStroke(1.dp, RepsColors.BorderStrong),
                        contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp),
                        modifier = Modifier
                            .defaultMinSize(minWidth = 48.dp)
                            .height(48.dp),
                    ) {
                        Text(distanceUnit, color = RepsColors.TextSecondary, maxLines = 1)
                    }
                    LabeledNumericBox(
                        label = "Time (MM:SS)",
                        value = timeText,
                        onValueChange = {
                            hasUserEditedInputs = true
                            timeText = it
                        },
                        placeholder = "0:38",
                        isError = timeText.isNotBlank() && parsedDuration == null,
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                        keyboardActions = KeyboardActions(onDone = { submitSet() }),
                        focusRequester = secondFieldFocus,
                        modifier = Modifier.weight(0.32f),
                    )
                }

                ExerciseType.TIME -> {
                    LabeledNumericBox(
                        label = "Time (MM:SS)",
                        value = timeText,
                        onValueChange = {
                            hasUserEditedInputs = true
                            timeText = it
                        },
                        placeholder = "0:38",
                        isError = timeText.isNotBlank() && parsedDuration == null,
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                        keyboardActions = KeyboardActions(onDone = { submitSet() }),
                        modifier = Modifier.weight(0.66f),
                    )
                }
            }

            Button(
                onClick = { submitSet() },
                enabled = canSave,
                shape = RoundedCornerShape(8.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = RepsColors.Accent,
                    contentColor = RepsColors.OnAccent,
                    disabledContainerColor = RepsColors.InputSurface,
                    disabledContentColor = RepsColors.TextMuted,
                ),
                contentPadding = PaddingValues(horizontal = 16.dp),
                modifier = Modifier
                    .weight(0.33f)
                    .height(48.dp),
            ) {
                Text(
                    text = "Save",
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                )
            }
        }

        val inputValidationError = when (activeExercise.type) {
            ExerciseType.WEIGHT_REPS -> when {
                weightText.isNotBlank() && parsedWeight == null -> "Enter weight between 0 and 1,000 kg"
                repsText.isNotBlank() && parsedReps == null -> "Enter reps between 1 and 500"
                else -> null
            }
            ExerciseType.BODYWEIGHT_REPS -> when {
                repsText.isNotBlank() && parsedReps == null -> "Enter reps between 1 and 500"
                weightText.isNotBlank() && parsedWeight == null -> "Enter added weight between 0 and 1,000 kg"
                else -> null
            }
            ExerciseType.DISTANCE_TIME -> when {
                distanceText.isNotBlank() && parsedDistance == null -> "Enter a valid distance"
                timeText.isNotBlank() && parsedDuration == null -> "Use MM:SS format (e.g. 14:30)"
                else -> null
            }
            ExerciseType.TIME -> if (timeText.isNotBlank() && parsedDuration == null) {
                "Use MM:SS format (e.g. 1:30)"
            } else {
                null
            }
        }
        if (inputValidationError != null) {
            Text(
                text = inputValidationError,
                style = MaterialTheme.typography.bodySmall,
                color = RepsColors.Alert,
                modifier = Modifier.padding(bottom = 6.dp),
            )
        }
        HorizontalDivider(
            color = RepsColors.Border,
            thickness = 1.dp,
            modifier = Modifier.padding(bottom = 8.dp),
        )

        // Pinned Sets card header + smoothly clipped scrolling set rows + optional zero-height-shift Gym Companion
        if (todaySetsForActive.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
            ) {
                FlatCard(
                    modifier = Modifier.fillMaxWidth(),
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "No sets logged yet",
                            style = MaterialTheme.typography.bodyMedium,
                            color = RepsColors.TextMuted,
                        )
                        if (companionId != GymCompanionId.NONE) {
                            GymCompanionBadge(
                                companionId = companionId,
                                mood = resolvedCompanionMood,
                                width = 44.dp,
                                height = 44.dp,
                                animate = isPageVisible,
                                exerciseStyle = activeExerciseStyle,
                                lastSetTimestampMs = latestSetTimestampMs,
                            )
                        }
                    }
                }
            }
        } else {
            val targetSets = activeSlot.targetSets
            val repRange = activeSlot.formatRepRange()
            val setsHeaderLabel = buildString {
                if (targetSets != null) {
                    append("Sets (${todaySetsForActive.size}/$targetSets)")
                } else {
                    append("Sets (${todaySetsForActive.size})")
                }
                if (repRange != null && (activeExercise.type == ExerciseType.WEIGHT_REPS || activeExercise.type == ExerciseType.BODYWEIGHT_REPS)) {
                    append(" · ")
                    append(repRange)
                    append(" reps")
                }
            }
            val exTonnage = todaySetsForActive.sumOf { (it.weightKg ?: 0.0) * (it.reps ?: 0) }
            val cardShape = RoundedCornerShape(10.dp)

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .padding(bottom = 12.dp),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(cardShape)
                        .background(RepsColors.CardSurface, cardShape)
                        .border(1.dp, RepsColors.Border, cardShape),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 7.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        TabularText(
                            text = setsHeaderLabel,
                            style = MaterialTheme.typography.labelMedium,
                            color = RepsColors.TextSecondary,
                            modifier = Modifier.weight(1f, fill = false),
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            if (exTonnage > 0.0) {
                                TabularText(
                                    text = formatVolumeWithCommas(exTonnage),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = RepsColors.TextSecondary,
                                )
                            }
                            if (companionId != GymCompanionId.NONE) {
                                GymCompanionBadge(
                                    companionId = companionId,
                                    mood = resolvedCompanionMood,
                                    width = 40.dp,
                                    height = 40.dp,
                                    animate = isPageVisible,
                                    exerciseStyle = activeExerciseStyle,
                                    lastSetTimestampMs = latestSetTimestampMs,
                                )
                            }
                        }
                    }
                    HorizontalDivider(color = RepsColors.Border, thickness = 1.dp)
                    LazyColumn(
                        state = setListState,
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f, fill = false),
                    ) {
                        itemsIndexed(todaySetsForActive, key = { _, s -> s.id }) { idx, set ->
                            val isHighlightTarget = set.id == highlightedSetId
                            val flashTint = if (highlightedSetIsPr) RepsColors.PrAccent else RepsColors.Accent
                            val maxFlashAlpha = if (highlightedSetIsPr) 0.24f else 0.18f
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .drawBehind {
                                        if (isHighlightTarget) {
                                            val a = highlightAlpha.value
                                            if (a > 0.01f) {
                                                drawRect(flashTint.copy(alpha = maxFlashAlpha * a))
                                            }
                                        }
                                    }
                                    .animateItem(),
                            ) {
                                LoggedSetRow(
                                    setNumber = idx + 1,
                                    set = set,
                                    exerciseType = activeExercise.type,
                                    onEdit = { onEditSet(set) },
                                    onLongClick = {
                                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                        contextSet = set
                                    },
                                    onComment = { onCommentSet(set) },
                                    onCopyToInputs = {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        copySetIntoInputs(set)
                                    },
                                    onDelete = { onDeleteSet(set) },
                                )
                                if (idx < todaySetsForActive.lastIndex) {
                                    HorizontalDivider(color = RepsColors.Border, thickness = 1.dp)
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    contextSet?.let { set ->
        val hasNote = !set.comment.isNullOrBlank()
        val clockLabel = WorkoutTimeAndText.formatSameDayClockTime(set.date, set.timestamp)
        val subtitleText = listOfNotNull(
            clockLabel?.let { "Logged at $it" },
            set.comment?.takeIf { it.isNotBlank() },
        ).joinToString(" · ").takeIf { it.isNotEmpty() }
        ContextActionSheet(
            title = formatSetPrimaryLabel(set, activeExercise.type),
            subtitle = subtitleText,
            onDismiss = { contextSet = null },
            actions = listOf(
                ContextActionItem(
                    label = "Edit Set",
                    icon = Icons.Rounded.Edit,
                    onClick = { onEditSet(set) },
                ),
                ContextActionItem(
                    label = if (hasNote) "View / Edit Note" else "Add Note",
                    icon = RepsIcons.Chat,
                    onClick = { onCommentSet(set) },
                ),
                ContextActionItem(
                    label = "Copy to Inputs",
                    icon = RepsIcons.ContentCopy,
                    onClick = { copySetIntoInputs(set) },
                ),
                ContextActionItem(
                    label = "Delete Set",
                    icon = Icons.Rounded.Delete,
                    destructive = true,
                    onClick = { onDeleteSet(set) },
                ),
            ),
        )
    }

    if (showHistorySheet) {
        ExerciseHistoryModalSheet(
            exercise = activeExercise,
            allSetsForExercise = allSetsForActive,
            excludeDate = dateKey,
            onDismiss = { showHistorySheet = false },
            onEditNotes = {
                showHistorySheet = false
                onOpenExerciseNotes()
            },
            onCopySetToInput = { copied ->
                copySetIntoInputs(copied)
                showHistorySheet = false
            },
            onOpenFullStats = {
                showHistorySheet = false
                onOpenExerciseStats()
            },
        )
    }

    if (showQuickLogDialog) {
        var quickText by remember(activeExercise.id, dateKey) { mutableStateOf("") }
        val parsed = remember(quickText, seedSet) {
            WorkoutAnalytics.parseQuickSetInput(
                raw = quickText,
                lastWeightKg = seedSet?.weightKg,
                lastReps = seedSet?.reps,
            )
        }
        AlertDialog(
            onDismissRequest = { showQuickLogDialog = false },
            containerColor = RepsColors.Surface,
            title = { Text("Quick Log · ${activeExercise.name}", style = MaterialTheme.typography.titleMedium) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Type or dictate via keyboard mic (e.g. \"82.5 for 8\", \"100x5\", or \"same\").",
                        style = MaterialTheme.typography.bodySmall,
                        color = RepsColors.TextSecondary,
                    )
                    androidx.compose.material3.OutlinedTextField(
                        value = quickText,
                        onValueChange = { quickText = it.take(40) },
                        placeholder = { Text("82.5 for 8", style = MaterialTheme.typography.bodyMedium) },
                        singleLine = true,
                        colors = androidx.compose.material3.OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = RepsColors.Accent,
                            unfocusedBorderColor = RepsColors.BorderStrong,
                            focusedContainerColor = RepsColors.InputSurface,
                            unfocusedContainerColor = RepsColors.InputSurface,
                        ),
                        modifier = Modifier.fillMaxWidth(),
                    )
                    val missingWeightForWeightedLift = parsed != null &&
                        activeExercise.type == ExerciseType.WEIGHT_REPS &&
                        (parsed.weightKg == null || parsed.weightKg < 0.0)
                    if (missingWeightForWeightedLift) {
                        Text(
                            text = "Include weight in kg for weighted lifts (e.g. 60 for 12).",
                            style = MaterialTheme.typography.labelMedium,
                            color = RepsColors.Alert,
                        )
                    } else if (parsed != null) {
                        val preview = if (parsed.weightKg != null && parsed.weightKg > 0.0) {
                            "${formatKgCompact(parsed.weightKg)} kg × ${parsed.reps}"
                        } else {
                            "BW × ${parsed.reps}"
                        }
                        TabularText(
                            text = "Ready: $preview",
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = RepsColors.Gain,
                        )
                    }
                }
            },
            confirmButton = {
                val missingWeightForWeightedLift = parsed != null &&
                    activeExercise.type == ExerciseType.WEIGHT_REPS &&
                    (parsed.weightKg == null || parsed.weightKg < 0.0)
                val canSubmitQuickLog = parsed != null && !missingWeightForWeightedLift && !isLoggingSet
                TextButton(
                    enabled = canSubmitQuickLog,
                    onClick = {
                        val p = parsed ?: return@TextButton
                        val baselineLastId = todaySetsForActive.lastOrNull()?.id
                        val logWeight = if (activeExercise.type == ExerciseType.BODYWEIGHT_REPS) (p.weightKg ?: 0.0) else p.weightKg
                        if (activeExercise.type == ExerciseType.WEIGHT_REPS && (logWeight == null || logWeight < 0.0)) return@TextButton
                        showQuickLogDialog = false
                        performConfirmHaptic()
                        onLogSet(
                            activeExercise.id,
                            logWeight,
                            p.reps,
                            null,
                            null,
                            null,
                            null,
                        ) { isPr ->
                            hasUserEditedInputs = false
                            pendingHighlight = baselineLastId to isPr
                            companionBurstMood = if (isPr) CompanionMood.PR_CELEBRATION else CompanionMood.LOGGED_SET
                            companionBurstNonce++
                            if (isPr) {
                                RepsHaptics.performPrCelebration(context)
                                director.emit(CompanionEventKind.PR_HIT, exerciseStyle = activeExerciseStyle, worldEvents = worldEvents)
                            } else {
                                RepsHaptics.performSetSaved(context)
                                director.emit(CompanionEventKind.SET_LOGGED, exerciseStyle = activeExerciseStyle, worldEvents = worldEvents)
                            }
                            onAfterSetSaved?.invoke()
                        }
                    },
                ) {
                    Text("Log Set", color = if (canSubmitQuickLog) RepsColors.Accent else RepsColors.TextMuted)
                }
            },
            dismissButton = {
                TextButton(onClick = { showQuickLogDialog = false }) { Text("Cancel") }
            },
        )
    }
}

private fun formatSetPrimaryLabel(set: WorkoutSetEntity, exerciseType: ExerciseType): String =
    when (exerciseType) {
        ExerciseType.DISTANCE_TIME, ExerciseType.TIME -> {
            val d = set.distance?.takeIf { it > 0.0 }?.let {
                "${formatDistanceCompact(it)} ${set.distanceUnit.orEmpty()}".trim()
            }
            val t = set.durationSec?.let(FitNotesCsv::formatDurationCompact)
            listOfNotNull(d, t).joinToString(" · ").ifEmpty { "Logged" }
        }
        ExerciseType.BODYWEIGHT_REPS -> {
            val w = set.weightKg ?: 0.0
            if (w > 0.0) "Bodyweight + ${formatKgCompact(w)} kg × ${set.reps ?: 0}"
            else "Bodyweight × ${set.reps ?: 0}"
        }
        ExerciseType.WEIGHT_REPS -> {
            val w = set.weightKg ?: 0.0
            if (w > 0.0) "${formatKgCompact(w)} kg × ${set.reps ?: 0}"
            else "Bodyweight × ${set.reps ?: 0}"
        }
    }

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun LoggedSetRow(
    setNumber: Int,
    set: WorkoutSetEntity,
    exerciseType: ExerciseType,
    onEdit: () -> Unit,
    onLongClick: () -> Unit,
    onComment: () -> Unit,
    onCopyToInputs: () -> Unit,
    onDelete: () -> Unit,
) {
    var menuExpanded by remember(set.id) { mutableStateOf(false) }

    val hasPr = set.isE1rmPr || set.isWeightPr || set.isRepPr
    val hasComment = !set.comment.isNullOrBlank()
    val clockTimeLabel = remember(set.date, set.timestamp) {
        WorkoutTimeAndText.formatSameDayClockTime(set.date, set.timestamp)
    }

    // Uniform min 52.dp height — tap to edit, hold for contextual action sheet, 44dp separated icon targets
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 52.dp)
            .combinedClickable(
                onClick = onEdit,
                onLongClick = onLongClick,
            )
            .padding(start = 12.dp, end = 2.dp, top = 4.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.weight(1f),
        ) {
            TabularText(
                text = "$setNumber",
                style = MaterialTheme.typography.bodyMedium,
                color = RepsColors.TextMuted,
                modifier = Modifier.widthIn(min = 20.dp),
            )

            Column(
                modifier = Modifier.weight(1f, fill = false),
                verticalArrangement = Arrangement.spacedBy(1.dp),
            ) {
                TabularText(
                    text = formatSetPrimaryLabel(set, exerciseType),
                    style = MaterialTheme.typography.titleMedium,
                    color = RepsColors.TextPrimary,
                )
                if (clockTimeLabel != null) {
                    TabularText(
                        text = clockTimeLabel,
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp),
                        color = RepsColors.TextMuted,
                    )
                }
            }
        }

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            if (hasComment) {
                IconButton(
                    onClick = onComment,
                    modifier = Modifier.size(44.dp),
                ) {
                    Icon(
                        imageVector = RepsIcons.Chat,
                        contentDescription = "View or edit set note",
                        tint = RepsColors.Accent,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
            if (hasPr) {
                val isCardioOrTimed = exerciseType == ExerciseType.DISTANCE_TIME || exerciseType == ExerciseType.TIME
                val prTag = when {
                    set.isE1rmPr -> "1RM PR"
                    set.isWeightPr -> if (isCardioOrTimed) "Dist PR" else "Weight PR"
                    else -> if (isCardioOrTimed) "Time PR" else "Rep PR"
                }
                FlatPrTag(label = prTag)
            }
            Box {
                IconButton(
                    onClick = { menuExpanded = true },
                    modifier = Modifier.size(44.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.MoreVert,
                        contentDescription = "Set actions",
                        tint = RepsColors.TextMuted,
                        modifier = Modifier.size(19.dp),
                    )
                }
                DropdownMenu(
                    expanded = menuExpanded,
                    onDismissRequest = { menuExpanded = false },
                    containerColor = RepsColors.SurfaceRaised,
                ) {
                    DropdownMenuItem(
                        text = { Text("Edit") },
                        onClick = {
                            menuExpanded = false
                            onEdit()
                        },
                    )
                    DropdownMenuItem(
                        text = { Text(if (hasComment) "View / Edit Note" else "Add Note") },
                        onClick = {
                            menuExpanded = false
                            onComment()
                        },
                    )
                    DropdownMenuItem(
                        text = { Text("Copy to Inputs") },
                        onClick = {
                            menuExpanded = false
                            onCopyToInputs()
                        },
                    )
                    DropdownMenuItem(
                        text = { Text("Delete", color = RepsColors.Alert) },
                        onClick = {
                            menuExpanded = false
                            onDelete()
                        },
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun EmptyDayState(
    isToday: Boolean,
    isPageVisible: Boolean,
    guidedSessionsEnabled: Boolean = false,
    templates: List<TemplateWithExercises>,
    onApplyTemplate: (TemplateWithExercises) -> Unit,
    onEditTemplate: (TemplateWithExercises) -> Unit,
    onDuplicateTemplate: (TemplateWithExercises) -> Unit = {},
    onDeleteTemplate: (TemplateEntity) -> Unit = {},
    onOpenTemplates: () -> Unit,
    onOpenAddExercise: () -> Unit,
) {
    val shortDateFmt = remember { DateTimeFormatter.ofPattern("MMM d", Locale.US) }
    val haptic = LocalHapticFeedback.current
    val companionId = LocalGymCompanionId.current
    val worldEvents = LocalWorldEventState.current
    var contextTemplate by remember { mutableStateOf<TemplateWithExercises?>(null) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .pointerInput(Unit) {
                detectTapGestures { pos ->
                    if (size.width > 0 && size.height > 0) {
                        worldEvents.triggerTouchRipple(Offset(pos.x / size.width, pos.y / size.height))
                    }
                }
            }
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 12.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        // Calm FitNotes-style blank-day hero card: Start Workout (guided side-by-side session) OR ad-hoc Add Exercise
        FlatCard(
            modifier = Modifier.fillMaxWidth(),
            contentPadding = PaddingValues(16.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(3.dp),
                ) {
                    Text(
                        text = if (isToday) "Ready to train" else "No workout logged",
                        style = MaterialTheme.typography.titleLarge,
                        color = RepsColors.TextPrimary,
                    )
                    Text(
                        text = when {
                            templates.isEmpty() -> "Add an exercise to log sets, or build a reusable template."
                            guidedSessionsEnabled -> "Start a guided session from a template, or add any exercise directly."
                            else -> "Add any exercise to log sets, or quick-start a routine below."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = RepsColors.TextSecondary,
                    )
                }
                if (companionId != GymCompanionId.NONE) {
                    Spacer(modifier = Modifier.width(8.dp))
                    GymCompanionBadge(
                        companionId = companionId,
                        mood = CompanionMood.REST_DAY,
                        width = 52.dp,
                        height = 52.dp,
                        animate = isPageVisible,
                    )
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            if (templates.isNotEmpty()) {
                if (guidedSessionsEnabled) {
                    Button(
                        onClick = onOpenTemplates,
                        shape = RoundedCornerShape(8.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = RepsColors.Accent,
                            contentColor = RepsColors.OnAccent,
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp),
                    ) {
                        Icon(RepsIcons.Layers, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Start Workout", fontWeight = FontWeight.Bold)
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    OutlinedButton(
                        onClick = onOpenAddExercise,
                        shape = RoundedCornerShape(8.dp),
                        border = BorderStroke(1.dp, RepsColors.BorderStrong),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(46.dp),
                    ) {
                        Icon(Icons.Rounded.Add, contentDescription = null, tint = RepsColors.Accent, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Add Exercise", color = RepsColors.TextPrimary, fontWeight = FontWeight.Medium)
                    }
                } else {
                    Button(
                        onClick = onOpenAddExercise,
                        shape = RoundedCornerShape(8.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = RepsColors.Accent,
                            contentColor = RepsColors.OnAccent,
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp),
                    ) {
                        Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Add Exercise", fontWeight = FontWeight.Bold)
                    }
                }
            } else {
                Button(
                    onClick = onOpenAddExercise,
                    shape = RoundedCornerShape(8.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = RepsColors.Accent,
                        contentColor = RepsColors.OnAccent,
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp),
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Add Exercise", fontWeight = FontWeight.SemiBold)
                }
                Spacer(modifier = Modifier.height(8.dp))
                OutlinedButton(
                    onClick = onOpenTemplates,
                    shape = RoundedCornerShape(8.dp),
                    border = BorderStroke(1.dp, RepsColors.BorderStrong),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(46.dp),
                ) {
                    Text("Create Template", color = RepsColors.TextPrimary)
                }
            }
        }

        if (templates.isNotEmpty()) {
            FlatCard(
                modifier = Modifier.fillMaxWidth(),
                contentPadding = PaddingValues(0.dp),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "Quick Start",
                        style = MaterialTheme.typography.titleMedium,
                        color = RepsColors.TextPrimary,
                    )
                    TextButton(
                        onClick = onOpenTemplates,
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                    ) {
                        Text("Manage", color = RepsColors.Accent, fontWeight = FontWeight.Medium)
                    }
                }
                HorizontalDivider(color = RepsColors.Border, thickness = 1.dp)

                val quickTemplates = templates.take(4)
                quickTemplates.forEachIndexed { idx, tpl ->
                    val ordered = tpl.orderedItems
                    val lastUsed = tpl.template.lastUsedDate?.let { raw ->
                        runCatching { LocalDate.parse(raw).format(shortDateFmt) }.getOrDefault(raw)
                    }
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .combinedClickable(
                                onClick = { onApplyTemplate(tpl) },
                                onLongClick = {
                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                    contextTemplate = tpl
                                },
                            )
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(2.dp),
                            ) {
                                Text(
                                    text = tpl.template.name,
                                    style = MaterialTheme.typography.titleMedium,
                                    color = RepsColors.TextPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                val countText = if (ordered.size == 1) "1 exercise" else "${ordered.size} exercises"
                                TabularText(
                                    text = countText + (lastUsed?.let { " · Last used $it" } ?: ""),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = RepsColors.TextMuted,
                                )
                            }
                            Spacer(modifier = Modifier.width(8.dp))
                            Box(
                                modifier = Modifier
                                    .heightIn(min = 42.dp)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(RepsColors.AccentSubtle)
                                    .border(1.dp, RepsColors.Accent.copy(alpha = 0.55f), RoundedCornerShape(8.dp))
                                    .clickable { onApplyTemplate(tpl) }
                                    .padding(horizontal = 16.dp, vertical = 9.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = if (guidedSessionsEnabled) "Start" else "Load",
                                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                    color = RepsColors.Accent,
                                )
                            }
                        }

                        if (ordered.isNotEmpty()) {
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                ordered.take(3).forEach { item ->
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Text(
                                            text = item.exercise.name,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = RepsColors.TextPrimary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f),
                                        )
                                        Spacer(modifier = Modifier.width(10.dp))
                                        TabularText(
                                            text = item.templateExercise.formatTargetScheme(item.exercise.type),
                                            style = MaterialTheme.typography.labelMedium,
                                            color = RepsColors.Accent,
                                        )
                                    }
                                }
                                if (ordered.size > 3) {
                                    Text(
                                        text = "+${ordered.size - 3} more",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = RepsColors.TextMuted,
                                    )
                                }
                            }
                        }
                    }
                    if (idx < quickTemplates.lastIndex) {
                        HorizontalDivider(color = RepsColors.Border, thickness = 1.dp)
                    }
                }

                if (templates.size > 4) {
                    HorizontalDivider(color = RepsColors.Border, thickness = 1.dp)
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .clickable(onClick = onOpenTemplates),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = "View all ${templates.size} templates",
                            style = MaterialTheme.typography.labelLarge,
                            color = RepsColors.Accent,
                        )
                    }
                }
            }
        }
    }

    var templatePendingDelete by remember { mutableStateOf<TemplateEntity?>(null) }
    contextTemplate?.let { tpl ->
        ContextActionSheet(
            title = tpl.template.name,
            subtitle = if (tpl.orderedItems.size == 1) "1 exercise" else "${tpl.orderedItems.size} exercises",
            onDismiss = { contextTemplate = null },
            actions = listOf(
                ContextActionItem(
                    label = "Start Workout",
                    icon = RepsIcons.Layers,
                    onClick = { onApplyTemplate(tpl) },
                ),
                ContextActionItem(
                    label = "Edit Template",
                    icon = Icons.Rounded.Edit,
                    onClick = { onEditTemplate(tpl) },
                ),
                ContextActionItem(
                    label = "Duplicate Template",
                    icon = RepsIcons.ContentCopy,
                    onClick = { onDuplicateTemplate(tpl) },
                ),
                ContextActionItem(
                    label = "Delete Template",
                    icon = Icons.Rounded.Delete,
                    destructive = true,
                    onClick = { templatePendingDelete = tpl.template },
                ),
            ),
        )
    }

    templatePendingDelete?.let { target ->
        AlertDialog(
            onDismissRequest = { templatePendingDelete = null },
            containerColor = RepsColors.Surface,
            title = { Text("Delete \"${target.name}\"?") },
            text = {
                Text(
                    text = "This removes the template permanently. Logged workouts are not affected.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = RepsColors.TextSecondary,
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        templatePendingDelete = null
                        onDeleteTemplate(target)
                    },
                ) {
                    Text("Delete", color = RepsColors.Alert)
                }
            },
            dismissButton = {
                TextButton(onClick = { templatePendingDelete = null }) { Text("Cancel") }
            },
        )
    }
}

private fun formatVolumeWithCommas(kg: Double): String {
    val rounded = (kg * 10.0).roundToInt() / 10.0
    val intFmt = NumberFormat.getIntegerInstance(Locale.US)
    return if (abs(rounded - rounded.toLong()) < 0.05) {
        "${intFmt.format(rounded.toLong())} kg"
    } else {
        val whole = rounded.toLong()
        val tenths = ((abs(rounded - whole) * 10.0).roundToInt()) % 10
        "${intFmt.format(whole)}.$tenths kg"
    }
}
