package com.cutstepssync.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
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
import com.cutstepssync.ui.theme.RepsColors
import com.cutstepssync.ui.theme.RepsIcons
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.launch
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
    onSelectDate: (LocalDate) -> Unit,
    onSelectExercise: (LocalDate, Long) -> Unit,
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
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current
    val clipboardManager = LocalClipboardManager.current
    val haptic = LocalHapticFeedback.current

    val latestSelectedDate by rememberUpdatedState(selectedDate)
    val latestOnSelectDate by rememberUpdatedState(onSelectDate)
    var lastEmittedPagerDate by remember { mutableStateOf<LocalDate?>(null) }
    var isDraggingQueuePill by remember { mutableStateOf(false) }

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
    val setsByDate = remember(allSets) { allSets.groupBy { it.set.date } }
    val setsByExerciseId = remember(allSets) {
        allSets.groupBy { it.exercise.id }.mapValues { (_, items) -> items.map { it.set } }
    }
    val currentDateKey = selectedDate.toString()
    val currentDaySets = setsByDate[currentDateKey].orEmpty()
    val todayExerciseIds = remember(currentDaySets, queuedByDate, currentDateKey) {
        buildSet {
            currentDaySets.forEach { add(it.exercise.id) }
            queuedByDate[currentDateKey].orEmpty().forEach { add(it.exerciseId) }
        }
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

    fun requestTemplateLoad(date: LocalDate, tpl: TemplateWithExercises) {
        val dateKey = date.toString()
        val hasExisting = setsByDate[dateKey].orEmpty().isNotEmpty() ||
            queuedByDate[dateKey].orEmpty().isNotEmpty()
        if (hasExisting) {
            pendingTemplateLoad = date to tpl
        } else {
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
            .clearFocusOnTap()
            .background(RepsColors.Canvas),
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

                val yearDateFmt = remember { DateTimeFormatter.ofPattern("EEE, MMM d, ''yy", Locale.US) }
                val dateLabel = when {
                    selectedDate == today -> "Today, ${selectedDate.format(DateTimeFormatter.ofPattern("MMM d", Locale.US))}"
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
                IconButton(
                    onClick = {
                        scope.launch {
                            pagerState.animateScrollToPage(
                                (pagerState.currentPage + 1).coerceAtMost(maxPageIndex),
                            )
                        }
                    },
                    enabled = canGoNextDay,
                    modifier = Modifier.size(36.dp),
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                        contentDescription = "Next day",
                        tint = if (canGoNextDay) RepsColors.TextSecondary else RepsColors.BorderStrong,
                    )
                }

                if (selectedDate != today) {
                    Box(
                        modifier = Modifier
                            .heightIn(min = 28.dp)
                            .clip(RoundedCornerShape(6.dp))
                            .background(RepsColors.Surface)
                            .border(1.dp, RepsColors.BorderStrong, RoundedCornerShape(6.dp))
                            .clickable {
                                val todayPage = (DAY_PAGER_CENTER + ChronoUnit.DAYS.between(pagerAnchorDate, today).toInt())
                                    .coerceIn(0, DAY_PAGER_CENTER * 2)
                                scope.launch { pagerState.animateScrollToPage(todayPage) }
                            }
                            .padding(horizontal = 7.dp, vertical = 4.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = if (selectedDate.isAfter(today)) "← Today" else "Today →",
                            style = MaterialTheme.typography.labelSmall,
                            color = RepsColors.Accent,
                            maxLines = 1,
                        )
                    }
                }
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                // Keep Finish in the top bar for today only (past-day finish/sync lives in the exercise ⋮ menu)
                if (currentDaySets.isNotEmpty() && selectedDate == today) {
                    Box(
                        modifier = Modifier
                            .heightIn(min = 30.dp)
                            .clip(RoundedCornerShape(6.dp))
                            .background(RepsColors.GainSubtle)
                            .border(1.dp, RepsColors.Gain.copy(alpha = 0.55f), RoundedCornerShape(6.dp))
                            .clickable { showFinishSheet = true }
                            .padding(horizontal = 8.dp, vertical = 4.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = "Finish",
                            style = MaterialTheme.typography.labelMedium,
                            color = RepsColors.Gain,
                            maxLines = 1,
                        )
                    }
                    Spacer(modifier = Modifier.width(2.dp))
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
            userScrollEnabled = !isDraggingQueuePill,
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
        ) { page ->
            val pageDate = pagerAnchorDate.plusDays((page - DAY_PAGER_CENTER).toLong())
            DayWorkoutPage(
                date = pageDate,
                exercises = exercises,
                daySets = setsByDate[pageDate.toString()].orEmpty(),
                setsByExerciseId = setsByExerciseId,
                templates = templates,
                queuedSlots = queuedByDate[pageDate.toString()].orEmpty(),
                explicitActiveExerciseId = activeExerciseIdByDate[pageDate.toString()],
                isLoggingSet = isLoggingSet,
                onSelectExercise = { exId -> onSelectExercise(pageDate, exId) },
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
                onAddExerciseToDate(selectedDate, ex)
                showExerciseSearchSheet = false
            },
            onCreateExercise = { name, category, type ->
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
                onApplyTemplate(targetDate, tpl, TemplateLoadMode.REPLACE)
                pendingTemplateLoad = null
            },
            onAppend = {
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
    isLoggingSet: Boolean,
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
    onEditSet: (WorkoutSetEntity) -> Unit,
    onCommentSet: (WorkoutSetEntity) -> Unit,
    onDeleteSet: (WorkoutSetEntity) -> Unit,
) {
    val dateKey = date.toString()
    val haptic = LocalHapticFeedback.current
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current
    val scope = rememberCoroutineScope()
    @OptIn(ExperimentalLayoutApi::class)
    val imeVisible = WindowInsets.isImeVisible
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

    val activeIndex = remember(queueEntries, explicitActiveExerciseId) {
        val idx = queueEntries.indexOfFirst { it.first.id == explicitActiveExerciseId }
        if (idx >= 0) idx else 0
    }
    val (activeExercise, activeSlot) = queueEntries[activeIndex]

    val queueRowState = rememberLazyListState()
    val horizontalReorderState = rememberHorizontalReorderState(queueRowState) { fromKey, toKey ->
        val fromId = fromKey as? Long ?: return@rememberHorizontalReorderState
        val toId = toKey as? Long ?: return@rememberHorizontalReorderState
        onReorderExerciseByIds(fromId, toId)
    }
    LaunchedEffect(horizontalReorderState.isDragging) {
        onDraggingQueueChange(horizontalReorderState.isDragging)
    }
    LaunchedEffect(activeIndex) {
        if (!horizontalReorderState.isDragging && activeIndex in queueEntries.indices) {
            queueRowState.animateScrollToItem((activeIndex - 1).coerceAtLeast(0))
        }
    }

    val allSetsForActive = setsByExerciseId[activeExercise.id].orEmpty()
    val todaySetsForActive = remember(daySets, activeExercise.id) {
        daySets.filter { it.exercise.id == activeExercise.id }.map { it.set }
    }
    val priorSeedSet = remember(allSetsForActive, dateKey, activeExercise.type) {
        val lastPriorDate = allSetsForActive.lastOrNull { it.date < dateKey }?.date ?: return@remember null
        val priorSessionSets = allSetsForActive.filter { it.date == lastPriorDate }
        // Prefill from last session's top working set (matching the "Last 20 kg × 9" cue), not a fatigued drop set.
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
    val seedSet = todaySetsForActive.lastOrNull() ?: priorSeedSet

    var hasUserEditedInputs by remember(activeExercise.id, dateKey, activeExercise.type) { mutableStateOf(false) }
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

    // Sync untouched prefill inputs when allSets finishes loading after cold start or when the latest set is edited.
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
    var contextQueueExercise by remember { mutableStateOf<ExerciseEntity?>(null) }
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

    fun submitSet() {
        if (!canSave) return
        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        focusManager.clearFocus(force = true)
        keyboardController?.hide()
        hasUserEditedInputs = false
        val onSaved: (Boolean) -> Unit = { isPr ->
            if (isPr) {
                scope.launch {
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    delay(90L)
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                }
            }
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
        modifier = Modifier.fillMaxSize(),
    ) {
        // Exercise Queue Strip: tap to switch, hold + slide horizontally to reorder, hold + lift for quick options
        LazyRow(
            state = queueRowState,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 50.dp)
                .horizontalReorderContainer(horizontalReorderState),
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            items(queueEntries, key = { it.first.id }) { (exercise, slot) ->
                val isSelected = exercise.id == activeExercise.id
                val isDraggingThis = horizontalReorderState.draggingKey == exercise.id
                val loggedCount = daySets.count { it.exercise.id == exercise.id }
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

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .padding(horizontal = 12.dp),
        ) {
            // Single-line Exercise Header Row with prominent template rep range + 44dp action targets
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 52.dp)
                    .padding(vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(6.dp))
                        .combinedClickable(
                            onClick = { onOpenExerciseNotes(activeExercise) },
                            onLongClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                contextQueueExercise = activeExercise
                            },
                        )
                        .padding(end = 4.dp),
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
                    @OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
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
                        val secondaryBits = listOfNotNull(
                            if (targetLabel == null || priorTopLabel == null) activeExercise.category else null,
                            priorTopLabel,
                        ).joinToString(" · ")
                        if (secondaryBits.isNotEmpty()) {
                            TabularText(
                                text = secondaryBits,
                                style = MaterialTheme.typography.bodySmall,
                                color = RepsColors.TextMuted,
                                maxLines = 1,
                            )
                        }
                        if (activeExercise.notes.isNotBlank()) {
                            Text(
                                text = "Cue",
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Medium),
                                color = RepsColors.TextSecondary,
                                maxLines = 1,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(4.dp))
                                    .background(RepsColors.SurfaceRaised)
                                    .border(1.dp, RepsColors.BorderStrong, RoundedCornerShape(4.dp))
                                    .padding(horizontal = 6.dp, vertical = 1.dp),
                            )
                        }
                    }
                }

                // 44.dp touch action buttons: Replace + History + Overflow Menu
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(0.dp),
                ) {
                    IconButton(
                        onClick = { onReplaceExerciseRequest(activeExercise) },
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
                                    onReplaceExerciseRequest(activeExercise)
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
                                        onRemoveExerciseFromQueue(activeExercise.id)
                                    } else {
                                        onRequestRemoveExerciseWithSets(activeExercise, todaySetsForActive.size)
                                    }
                                },
                            )
                            if (queueEntries.size > 1) {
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
                                    onOpenExerciseStats(activeExercise.id)
                                },
                            )
                            DropdownMenuItem(
                                text = { Text("Edit Exercise") },
                                onClick = {
                                    headerMenuExpanded = false
                                    onOpenEditExercise(activeExercise)
                                },
                            )
                            DropdownMenuItem(
                                text = {
                                    Text(if (activeExercise.notes.isNotBlank()) "Edit Exercise Cue" else "Add Exercise Cue")
                                },
                                onClick = {
                                    headerMenuExpanded = false
                                    onOpenExerciseNotes(activeExercise)
                                },
                            )
                            if (activeExercise.type == ExerciseType.WEIGHT_REPS) {
                                DropdownMenuItem(
                                    text = { Text("Plate Calculator") },
                                    onClick = {
                                        headerMenuExpanded = false
                                        onOpenPlateCalc(parsedWeight ?: seedSet?.weightKg ?: 20.0) { appliedKg ->
                                            weightText = formatKgCompact(appliedKg)
                                        }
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
                            onValueChange = {
                                hasUserEditedInputs = true
                                weightText = it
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
                                val currentVal = distanceText.replace(',', '.').trim().toDoubleOrNull()?.takeIf { it.isFinite() && it >= 0.0 }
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

            // Pinned Sets card header + smoothly clipped scrolling set rows (keeps set count & volume always visible)
            if (todaySetsForActive.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                ) {
                    FlatCard(
                        modifier = Modifier.fillMaxWidth(),
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 14.dp),
                    ) {
                        Text(
                            text = "No sets logged yet",
                            style = MaterialTheme.typography.bodyMedium,
                            color = RepsColors.TextMuted,
                        )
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
                            .background(RepsColors.Surface, cardShape)
                            .border(1.dp, RepsColors.Border, cardShape),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 9.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            TabularText(
                                text = setsHeaderLabel,
                                style = MaterialTheme.typography.labelMedium,
                                color = RepsColors.TextSecondary,
                            )
                            if (exTonnage > 0.0) {
                                TabularText(
                                    text = formatVolumeWithCommas(exTonnage),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = RepsColors.TextMuted,
                                )
                            }
                        }
                        HorizontalDivider(color = RepsColors.Border, thickness = 1.dp)
                        LazyColumn(
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(1f, fill = false),
                        ) {
                            itemsIndexed(todaySetsForActive, key = { _, s -> s.id }) { idx, set ->
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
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

        // Pinned Prev / Next Exercise Bar with 48.dp buttons + thumb-zone Queue Manager button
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
                            color = RepsColors.TextMuted,
                            maxLines = 1,
                        )
                    }
                }

                // One-handed thumb-zone trigger for Day Queue Manager (drag-reorder, swap, remove, clear)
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
                            color = RepsColors.TextMuted,
                            maxLines = 1,
                        )
                    }
                }
            }
        }
    }

    contextQueueExercise?.let { targetEx ->
        val loggedCount = daySets.count { it.exercise.id == targetEx.id }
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
                            onClick = { onOpenQueueManager() },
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
                onOpenExerciseNotes(activeExercise)
            },
            onCopySetToInput = { copied ->
                copySetIntoInputs(copied)
                showHistorySheet = false
            },
            onOpenFullStats = {
                showHistorySheet = false
                onOpenExerciseStats(activeExercise.id)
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
    var contextTemplate by remember { mutableStateOf<TemplateWithExercises?>(null) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 12.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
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
                        text = "Templates",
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

                val quickTemplates = templates.take(5)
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
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Box(
                                    modifier = Modifier
                                        .heightIn(min = 40.dp)
                                        .clip(RoundedCornerShape(6.dp))
                                        .background(RepsColors.Canvas)
                                        .border(1.dp, RepsColors.BorderStrong, RoundedCornerShape(6.dp))
                                        .clickable { onEditTemplate(tpl) }
                                        .padding(horizontal = 12.dp, vertical = 8.dp),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Text(
                                        text = "Edit",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = RepsColors.TextSecondary,
                                    )
                                }
                                Box(
                                    modifier = Modifier
                                        .heightIn(min = 40.dp)
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(RepsColors.Accent)
                                        .clickable { onApplyTemplate(tpl) }
                                        .padding(horizontal = 16.dp, vertical = 8.dp),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Text(
                                        text = "Load",
                                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                        color = RepsColors.OnAccent,
                                    )
                                }
                            }
                        }

                        if (ordered.isNotEmpty()) {
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                ordered.take(4).forEach { item ->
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
                                if (ordered.size > 4) {
                                    Text(
                                        text = "+${ordered.size - 4} more",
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

                if (templates.size > 5) {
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

            OutlinedButton(
                onClick = onOpenAddExercise,
                shape = RoundedCornerShape(8.dp),
                border = BorderStroke(1.dp, RepsColors.BorderStrong),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp),
            ) {
                Icon(Icons.Rounded.Add, contentDescription = null, tint = RepsColors.Accent, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("Add Single Exercise", color = RepsColors.TextPrimary, fontWeight = FontWeight.Medium)
            }
        } else {
            Spacer(modifier = Modifier.height(60.dp))
            FlatCard(
                modifier = Modifier.fillMaxWidth(),
                contentPadding = PaddingValues(18.dp),
            ) {
                Text(
                    text = "No sets logged",
                    style = MaterialTheme.typography.titleLarge,
                    color = RepsColors.TextPrimary,
                )
                Spacer(modifier = Modifier.height(14.dp))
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
                    Text("Add Exercise", fontWeight = FontWeight.SemiBold)
                }
                Spacer(modifier = Modifier.height(8.dp))
                OutlinedButton(
                    onClick = onOpenTemplates,
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp),
                ) {
                    Text("Create Template", color = RepsColors.TextPrimary)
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
                    label = "Load Template",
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
