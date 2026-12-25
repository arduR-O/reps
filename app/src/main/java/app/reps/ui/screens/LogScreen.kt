package app.reps.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.reps.data.AppConfigSnapshot
import app.reps.data.TemplateDraftItem
import app.reps.data.TemplateLoadMode
import app.reps.data.db.ExerciseEntity
import app.reps.data.db.SyncStreamStatusEntity
import app.reps.domain.math.StrengthMath
import app.reps.domain.model.DistanceUnit
import app.reps.domain.model.ExerciseType
import app.reps.domain.model.LoggedSetRecord
import app.reps.domain.model.MuscleGroup
import app.reps.domain.model.NumberFormatters
import app.reps.domain.model.PrType
import app.reps.domain.model.SyncRunState
import app.reps.ui.DayTemplateUiModel
import app.reps.ui.SessionExerciseBlock
import app.reps.ui.components.FlushInputField
import app.reps.ui.components.HairlineCard
import app.reps.ui.components.StatusBadge
import app.reps.ui.theme.RepsIcons
import app.reps.ui.theme.muscleGroupColor
import java.time.LocalDate
import java.time.format.DateTimeFormatter

private val LOG_DATE_FMT: DateTimeFormatter = DateTimeFormatter.ofPattern("EEE, d MMM")
private val TODAY_SHORT_DATE_FMT: DateTimeFormatter = DateTimeFormatter.ofPattern("d MMM")

/**
 * Render the primary in-gym workout logging screen with fixed thumb geometry.
 *
 * Preserves unsaved set drafts across tab switches, supports zero-backspace prefill,
 * displays live PR badges, and keeps date/template/sync controls unclipped at 1.3x text scale.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun LogScreen(
    today: LocalDate,
    selectedDate: LocalDate,
    sessionBlocks: List<SessionExerciseBlock>,
    selectedExerciseId: Long?,
    allExercises: List<ExerciseEntity>,
    allLoggedSets: List<LoggedSetRecord>,
    templates: List<DayTemplateUiModel>,
    syncStatuses: List<SyncStreamStatusEntity>,
    config: AppConfigSnapshot,
    onStepDay: (Long) -> Unit,
    onJumpToday: () -> Unit,
    onOpenCalendarJump: () -> Unit,
    onSelectSessionExercise: (Long) -> Unit,
    onAddExerciseToDay: (Long) -> Unit,
    onCreateOrUpdateExercise: (Long?, String, String, MuscleGroup, ExerciseType, String, Boolean, (Long) -> Unit) -> Unit,
    onUpdateFormCues: (Long, String) -> Unit,
    onToggleArchiveExercise: (Long, Boolean) -> Unit,
    onMoveExercise: (Long, Boolean) -> Unit,
    onSwapExercise: (Long, Long, Boolean) -> Unit,
    onRemoveExercise: (Long, String) -> Unit,
    onClearUnlogged: () -> Unit,
    onLogOrUpdateSet: (Long?, Long, Double?, Int?, Double?, DistanceUnit?, Int?, String) -> Unit,
    onDeleteSet: (Long) -> Unit,
    onFinishWorkout: () -> Unit,
    onLoadTemplate: (Long, TemplateLoadMode) -> Unit,
    onSaveTemplate: (Long?, String, String, List<TemplateDraftItem>) -> Unit,
    onSaveTodayAsTemplate: (String) -> Unit,
    onDuplicateTemplate: (Long) -> Unit,
    onMoveTemplate: (Long, Boolean) -> Unit,
    onDeleteTemplate: (Long) -> Unit,
    onSavePlateConfig: (Double, List<Double>) -> Unit,
    onShowValidationMessage: (String) -> Unit,
    onOpenSyncAndBackup: () -> Unit,
    onOpenExerciseInStats: (Long) -> Unit,
) {
    val activeBlock = remember(sessionBlocks, selectedExerciseId) {
        sessionBlocks.firstOrNull { it.exercise.id == selectedExerciseId } ?: sessionBlocks.firstOrNull()
    }

    val contextKey = "${selectedDate}|${activeBlock?.exercise?.id ?: -1L}"
    var editingSetId by rememberSaveable(contextKey) { mutableStateOf<Long?>(null) }
    var weightInput by rememberSaveable(contextKey) { mutableStateOf("") }
    var repsInput by rememberSaveable(contextKey) { mutableStateOf("") }
    var distanceInput by rememberSaveable(contextKey) { mutableStateOf("") }
    var distanceUnitSymbol by rememberSaveable(contextKey) { mutableStateOf("km") }
    var durationInput by rememberSaveable(contextKey) { mutableStateOf("") }
    var draftNote by rememberSaveable(contextKey) { mutableStateOf("") }
    var lastPrefilledKey by rememberSaveable(contextKey) { mutableStateOf("") }

    val activeExSetsHistory = remember(allLoggedSets, activeBlock?.exercise?.id) {
        val id = activeBlock?.exercise?.id ?: return@remember emptyList()
        allLoggedSets.filter { it.exerciseId == id }
    }

    val currentPrefillKey = remember(selectedDate, activeBlock?.exercise?.id, activeBlock?.sets) {
        val lastSet = activeBlock?.sets?.lastOrNull()
        "${selectedDate}|${activeBlock?.exercise?.id ?: -1L}|${activeBlock?.sets?.size ?: 0}|" +
            "${lastSet?.id ?: -1L}|${lastSet?.weightKg}|${lastSet?.reps}|${lastSet?.distanceValue}|${lastSet?.durationSeconds}"
    }

    LaunchedEffect(currentPrefillKey, editingSetId) {
        val block = activeBlock ?: return@LaunchedEffect
        if (editingSetId != null) return@LaunchedEffect
        if (lastPrefilledKey == currentPrefillKey) return@LaunchedEffect

        val todayLastSet = block.sets.lastOrNull()
        if (todayLastSet != null) {
            weightInput = todayLastSet.weightKg?.let { NumberFormatters.formatDecimal(it, maxDecimals = 2) }
                ?: if (block.exerciseType == ExerciseType.BODYWEIGHT_REPS) "0" else ""
            repsInput = todayLastSet.reps?.toString().orEmpty()
            distanceInput = todayLastSet.distanceValue?.let { NumberFormatters.formatDecimal(it, maxDecimals = 2) }.orEmpty()
            distanceUnitSymbol = todayLastSet.distanceUnit?.symbol ?: "km"
            durationInput = todayLastSet.durationSeconds?.let { NumberFormatters.formatDurationCompact(it) }.orEmpty()
            lastPrefilledKey = currentPrefillKey
            return@LaunchedEffect
        }

        val priorOtherDay = activeExSetsHistory
            .filter { it.date.isBefore(selectedDate) }
            .groupBy { it.date }
            .maxByOrNull { it.key }
            ?.value
            ?.sortedBy { it.setOrder }
            ?.firstOrNull()

        if (priorOtherDay != null) {
            weightInput = priorOtherDay.weightKg?.let { NumberFormatters.formatDecimal(it, maxDecimals = 2) }
                ?: if (block.exerciseType == ExerciseType.BODYWEIGHT_REPS) "0" else ""
            repsInput = (priorOtherDay.reps ?: block.repRangeMin)?.toString().orEmpty()
            distanceInput = priorOtherDay.distanceValue?.let { NumberFormatters.formatDecimal(it, maxDecimals = 2) }.orEmpty()
            distanceUnitSymbol = priorOtherDay.distanceUnit?.symbol ?: "km"
            durationInput = priorOtherDay.durationSeconds?.let { NumberFormatters.formatDurationCompact(it) }.orEmpty()
        } else {
            when (block.exerciseType) {
                ExerciseType.WEIGHT_REPS -> {
                    weightInput = "20"
                    repsInput = (block.repRangeMin ?: 8).toString()
                }
                ExerciseType.BODYWEIGHT_REPS -> {
                    weightInput = "0"
                    repsInput = (block.repRangeMin ?: 10).toString()
                }
                ExerciseType.TIME -> {
                    durationInput = "1:00"
                }
                ExerciseType.DISTANCE_TIME -> {
                    distanceInput = "0"
                    distanceUnitSymbol = if (block.exercise.name.contains("Walk", ignoreCase = true)) "m" else "km"
                    durationInput = "0:40"
                }
            }
        }
        lastPrefilledKey = currentPrefillKey
    }

    var pickerMode by remember { mutableStateOf<ExercisePickerPurpose?>(null) }
    var pendingSwapChoice by remember { mutableStateOf<PendingSwapDecision?>(null) }
    var showTemplatesSheet by remember { mutableStateOf(false) }
    var showPlateCalculator by remember { mutableStateOf(false) }
    var showHistorySheet by remember { mutableStateOf(false) }
    var showFormCuesDialog by remember { mutableStateOf(false) }
    var showDraftNoteDialog by remember { mutableStateOf(false) }
    var viewedSetNote by remember { mutableStateOf<LoggedSetRecord?>(null) }
    var showSaveAsTemplateDialog by remember { mutableStateOf(false) }
    var editingExerciseEntity by remember { mutableStateOf<ExerciseEntity?>(null) }

    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current
    val imeVisible = WindowInsets.ime.getBottom(LocalDensity.current) > 0
    val isToday = selectedDate == today
    val overallSyncState = remember(syncStatuses) {
        when {
            syncStatuses.any { it.state == SyncRunState.FAILED.name } -> SyncRunState.FAILED
            syncStatuses.any { it.state == SyncRunState.SYNCING.name } -> SyncRunState.SYNCING
            syncStatuses.any { it.state == SyncRunState.SUCCESS.name } -> SyncRunState.SUCCESS
            else -> SyncRunState.IDLE
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 52.dp)
                .padding(horizontal = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                modifier = Modifier.weight(1f),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = { onStepDay(-1) }) {
                    Icon(RepsIcons.ChevronLeft, contentDescription = "Previous day")
                }
                TextButton(
                    onClick = onOpenCalendarJump,
                    modifier = Modifier.weight(1f, fill = false),
                    contentPadding = PaddingValues(horizontal = 6.dp),
                ) {
                    Text(
                        text = if (isToday) {
                            "Today, ${selectedDate.format(TODAY_SHORT_DATE_FMT)}"
                        } else {
                            selectedDate.format(LOG_DATE_FMT)
                        },
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onBackground,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                IconButton(onClick = { onStepDay(1) }) {
                    Icon(RepsIcons.ChevronRight, contentDescription = "Next day")
                }
            }

            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = { showTemplatesSheet = true }) {
                    Icon(
                        imageVector = RepsIcons.Templates,
                        contentDescription = "Day templates",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                IconButton(onClick = { pickerMode = ExercisePickerPurpose.ADD_TO_DAY }) {
                    Icon(
                        imageVector = RepsIcons.Plus,
                        contentDescription = "Add exercise",
                        tint = MaterialTheme.colorScheme.primary,
                    )
                }
                IconButton(onClick = onOpenSyncAndBackup) {
                    Box {
                        Icon(
                            imageVector = RepsIcons.Sync,
                            contentDescription = when (overallSyncState) {
                                SyncRunState.FAILED -> "Sync and backup (attention needed)"
                                SyncRunState.SYNCING -> "Sync and backup (syncing)"
                                SyncRunState.SUCCESS -> "Sync and backup (all streams healthy)"
                                SyncRunState.IDLE -> "Sync and backup"
                            },
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        if (overallSyncState != SyncRunState.IDLE) {
                            val dotColor = when (overallSyncState) {
                                SyncRunState.FAILED -> MaterialTheme.colorScheme.error
                                SyncRunState.SYNCING -> MaterialTheme.colorScheme.primary
                                SyncRunState.SUCCESS -> MaterialTheme.colorScheme.tertiary
                                SyncRunState.IDLE -> MaterialTheme.colorScheme.outline
                            }
                            Box(
                                modifier = Modifier
                                    .align(Alignment.TopEnd)
                                    .size(7.dp)
                                    .background(dotColor, CircleShape),
                            )
                        }
                    }
                }
            }
        }

        if (!isToday) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(MaterialTheme.colorScheme.primaryContainer)
                    .padding(horizontal = 14.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = if (selectedDate.isBefore(today)) {
                        "Logging past date · ${selectedDate.format(LOG_DATE_FMT)}"
                    } else {
                        "Planning future date · ${selectedDate.format(LOG_DATE_FMT)}"
                    },
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                TextButton(
                    onClick = onJumpToday,
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                ) {
                    Text(
                        text = "Jump to Today",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
            }
        }

        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

        if (sessionBlocks.isEmpty() || activeBlock == null) {
            EmptyWorkoutDayView(
                templates = templates,
                onAddExercise = { pickerMode = ExercisePickerPurpose.ADD_TO_DAY },
                onOpenTemplates = { showTemplatesSheet = true },
                onQuickLoadTemplate = { templateId -> onLoadTemplate(templateId, TemplateLoadMode.REPLACE) },
            )
        } else {
            val anySetsLoggedToday = remember(sessionBlocks) { sessionBlocks.any { it.sets.isNotEmpty() } }
            val sessionChipsListState = rememberLazyListState()
            val activeChipIndex = remember(sessionBlocks, activeBlock.exercise.id) {
                sessionBlocks.indexOfFirst { it.exercise.id == activeBlock.exercise.id }
            }
            LaunchedEffect(activeChipIndex, sessionBlocks.size) {
                if (activeChipIndex >= 0) {
                    sessionChipsListState.scrollToItem(activeChipIndex)
                }
            }

            LazyRow(
                state = sessionChipsListState,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp),
                contentPadding = PaddingValues(horizontal = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                items(sessionBlocks, key = { it.exercise.id }) { block ->
                    val isSelected = block.exercise.id == activeBlock.exercise.id
                    val countText = if (block.targetSets != null) {
                        "${block.sets.size}/${block.targetSets}"
                    } else {
                        "${block.sets.size}"
                    }
                    Surface(
                        onClick = {
                            editingSetId = null
                            draftNote = ""
                            onSelectSessionExercise(block.exercise.id)
                        },
                        modifier = Modifier.semantics {
                            role = Role.Tab
                            selected = isSelected
                            stateDescription = "${block.muscleGroup.displayName}, $countText sets"
                        },
                        shape = RoundedCornerShape(8.dp),
                        color = if (isSelected) {
                            MaterialTheme.colorScheme.primaryContainer
                        } else {
                            MaterialTheme.colorScheme.surface
                        },
                        border = BorderStroke(
                            width = 1.dp,
                            color = if (isSelected) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.outlineVariant
                            },
                        ),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(7.dp)
                                    .background(muscleGroupColor(block.muscleGroup), CircleShape),
                            )
                            Text(
                                text = block.exercise.name,
                                style = MaterialTheme.typography.labelLarge,
                                color = if (isSelected) {
                                    MaterialTheme.colorScheme.onPrimaryContainer
                                } else {
                                    MaterialTheme.colorScheme.onSurface
                                },
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = countText,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }

                if (anySetsLoggedToday) {
                    item(key = "finish_workout_chip") {
                        Surface(
                            onClick = onFinishWorkout,
                            shape = RoundedCornerShape(8.dp),
                            color = MaterialTheme.colorScheme.tertiaryContainer,
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                Icon(
                                    imageVector = RepsIcons.Check,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onTertiaryContainer,
                                    modifier = Modifier.size(15.dp),
                                )
                                Text(
                                    text = "Finish",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.onTertiaryContainer,
                                )
                            }
                        }
                    }
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

            ActiveExerciseHeaderBar(
                block = activeBlock,
                blockIndex = sessionBlocks.indexOfFirst { it.exercise.id == activeBlock.exercise.id },
                totalBlocks = sessionBlocks.size,
                hasUnloggedBlocks = sessionBlocks.any { it.sets.isEmpty() },
                onOpenFormCues = { showFormCuesDialog = true },
                onOpenPlates = { showPlateCalculator = true },
                onOpenHistory = { showHistorySheet = true },
                onSwap = { pickerMode = ExercisePickerPurpose.SWAP_ACTIVE(activeBlock.exercise.id) },
                onMoveUp = { onMoveExercise(activeBlock.exercise.id, true) },
                onMoveDown = { onMoveExercise(activeBlock.exercise.id, false) },
                onEditExercise = { editingExerciseEntity = activeBlock.exercise },
                onRemoveFromDay = { onRemoveExercise(activeBlock.exercise.id, activeBlock.exercise.name) },
                onClearUnlogged = onClearUnlogged,
                onSaveDayAsTemplate = { showSaveAsTemplateDialog = true },
                onFinishWorkout = onFinishWorkout,
            )

            val editingSetNumber = remember(activeBlock.sets, editingSetId) {
                editingSetId?.let { targetId ->
                    activeBlock.sets.indexOfFirst { it.id == targetId }.takeIf { it >= 0 }?.plus(1)
                }
            }

            val saveCurrentSet: () -> Unit = {
                val parsedSet = parseComposerInputs(
                    type = activeBlock.exerciseType,
                    weightText = weightInput,
                    repsText = repsInput,
                    distText = distanceInput,
                    distUnitSymbol = distanceUnitSymbol,
                    durText = durationInput,
                )
                if (parsedSet != null) {
                    val wasEditing = editingSetId != null
                    onLogOrUpdateSet(
                        editingSetId,
                        activeBlock.exercise.id,
                        parsedSet.weightKg,
                        parsedSet.reps,
                        parsedSet.distanceVal,
                        parsedSet.distanceUnit,
                        parsedSet.durationSec,
                        draftNote,
                    )
                    editingSetId = null
                    draftNote = ""
                    if (wasEditing) {
                        lastPrefilledKey = ""
                    }
                    focusManager.clearFocus()
                    keyboardController?.hide()
                } else {
                    onShowValidationMessage(validationPromptFor(activeBlock.exerciseType))
                }
            }

            SetComposerBar(
                exerciseType = activeBlock.exerciseType,
                editingSetNumber = editingSetNumber,
                weightInput = weightInput,
                onWeightChange = { weightInput = it },
                repsInput = repsInput,
                onRepsChange = { repsInput = it },
                distanceInput = distanceInput,
                onDistanceChange = { distanceInput = it },
                distanceUnitSymbol = distanceUnitSymbol,
                onToggleDistanceUnit = {
                    distanceUnitSymbol = if (distanceUnitSymbol == "km") "m" else "km"
                },
                durationInput = durationInput,
                onDurationChange = { durationInput = it },
                hasDraftNote = draftNote.isNotBlank(),
                onOpenNoteDialog = { showDraftNoteDialog = true },
                onCancelEdit = {
                    editingSetId = null
                    draftNote = ""
                    lastPrefilledKey = ""
                },
                onSave = saveCurrentSet,
            )

            val whatToBeat = remember(activeExSetsHistory, selectedDate) {
                StrengthMath.computeWhatToBeat(
                    priorSets = activeExSetsHistory,
                    currentDate = selectedDate,
                ) { NumberFormatters.formatDecimal(it, maxDecimals = 2) }
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .background(MaterialTheme.colorScheme.surfaceContainerLow)
                    .clickable(
                        role = Role.Button,
                        onClickLabel = "Open exercise history",
                        onClick = { showHistorySheet = true },
                    )
                    .padding(horizontal = 14.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = if (whatToBeat != null) {
                        "Last: ${whatToBeat.lastSessionTopSummary} · Beat: ${whatToBeat.beatTargetSummary}"
                    } else {
                        "No prior session — first logged set establishes baseline"
                    },
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = "History",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.secondary,
                )
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

            LazyColumn(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (activeBlock.sets.isEmpty()) {
                    item(key = "empty_sets") {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 28.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = if (activeBlock.targetBadgeText.isNotEmpty()) {
                                    "Target: ${activeBlock.targetBadgeText} — enter values above and tap Save."
                                } else {
                                    "No sets logged yet for ${activeBlock.exercise.name}."
                                },
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                } else {
                    itemsIndexed(activeBlock.sets, key = { _, item -> item.id }) { index, setRecord ->
                        LoggedSetRowItem(
                            setNumber = index + 1,
                            record = setRecord,
                            isBeingEdited = editingSetId == setRecord.id,
                            onInspectNote = { viewedSetNote = setRecord },
                            onEditSet = {
                                if (editingSetId == setRecord.id) {
                                    editingSetId = null
                                    draftNote = ""
                                    lastPrefilledKey = ""
                                } else {
                                    editingSetId = setRecord.id
                                    weightInput = setRecord.weightKg?.let { NumberFormatters.formatDecimal(it, maxDecimals = 2) }.orEmpty()
                                    repsInput = setRecord.reps?.toString().orEmpty()
                                    distanceInput = setRecord.distanceValue?.let { NumberFormatters.formatDecimal(it, maxDecimals = 2) }.orEmpty()
                                    distanceUnitSymbol = setRecord.distanceUnit?.symbol ?: "km"
                                    durationInput = setRecord.durationSeconds?.let { NumberFormatters.formatDurationCompact(it) }.orEmpty()
                                    draftNote = setRecord.comment
                                }
                            },
                            onDeleteSet = {
                                if (editingSetId == setRecord.id) {
                                    editingSetId = null
                                    draftNote = ""
                                    lastPrefilledKey = ""
                                }
                                onDeleteSet(setRecord.id)
                            },
                        )
                    }
                }
            }

            if (!imeVisible) {
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                val currentIdx = sessionBlocks.indexOfFirst { it.exercise.id == activeBlock.exercise.id }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .background(MaterialTheme.colorScheme.surface)
                        .padding(horizontal = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    TextButton(
                        enabled = currentIdx > 0,
                        onClick = {
                            sessionBlocks.getOrNull(currentIdx - 1)?.let {
                                editingSetId = null
                                draftNote = ""
                                onSelectSessionExercise(it.exercise.id)
                            }
                        },
                    ) {
                        Icon(RepsIcons.ChevronLeft, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Prev")
                    }

                    Text(
                        text = "Exercise ${currentIdx + 1} of ${sessionBlocks.size}",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )

                    TextButton(
                        onClick = {
                            val next = sessionBlocks.getOrNull(currentIdx + 1)
                            editingSetId = null
                            draftNote = ""
                            if (next != null) {
                                onSelectSessionExercise(next.exercise.id)
                            } else {
                                pickerMode = ExercisePickerPurpose.ADD_TO_DAY
                            }
                        },
                    ) {
                        Text(if (currentIdx < sessionBlocks.lastIndex) "Next" else "Add Exercise")
                        Spacer(Modifier.width(4.dp))
                        Icon(
                            if (currentIdx < sessionBlocks.lastIndex) RepsIcons.ChevronRight else RepsIcons.Plus,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
            }
        }
    }

    pickerMode?.let { purpose ->
        ExercisePickerModal(
            title = when (purpose) {
                ExercisePickerPurpose.ADD_TO_DAY -> "Add Exercise to Workout"
                is ExercisePickerPurpose.SWAP_ACTIVE -> "Swap Exercise"
            },
            exercises = allExercises,
            onDismiss = { pickerMode = null },
            onPickExercise = { pickedId ->
                when (purpose) {
                    ExercisePickerPurpose.ADD_TO_DAY -> onAddExerciseToDay(pickedId)
                    is ExercisePickerPurpose.SWAP_ACTIVE -> {
                        val oldBlock = sessionBlocks.firstOrNull { it.exercise.id == purpose.oldExerciseId }
                        if (pickedId != purpose.oldExerciseId) {
                            if (oldBlock != null && oldBlock.sets.isNotEmpty()) {
                                val targetName = allExercises.firstOrNull { it.id == pickedId }?.name ?: "new exercise"
                                pendingSwapChoice = PendingSwapDecision(
                                    oldExerciseId = purpose.oldExerciseId,
                                    oldExerciseName = oldBlock.exercise.name,
                                    loggedSetCount = oldBlock.sets.size,
                                    newExerciseId = pickedId,
                                    newExerciseName = targetName,
                                )
                            } else {
                                onSwapExercise(purpose.oldExerciseId, pickedId, true)
                            }
                        }
                    }
                }
                pickerMode = null
            },
            onCreateOrUpdateExercise = onCreateOrUpdateExercise,
            onToggleArchive = onToggleArchiveExercise,
        )
    }

    pendingSwapChoice?.let { choice ->
        val setCountLabel = NumberFormatters.pluralize(choice.loggedSetCount, "logged set")
        AlertDialog(
            onDismissRequest = { pendingSwapChoice = null },
            title = { Text("Swap ${choice.oldExerciseName}?") },
            text = {
                Text(
                    "You already have $setCountLabel on ${choice.oldExerciseName} today. " +
                        "Keep those sets on ${choice.oldExerciseName} and add ${choice.newExerciseName} next, " +
                        "or move today's sets onto ${choice.newExerciseName}?",
                )
            },
            confirmButton = {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Button(
                        onClick = {
                            onSwapExercise(choice.oldExerciseId, choice.newExerciseId, false)
                            pendingSwapChoice = null
                        },
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text("Keep Logged Sets & Add Next")
                    }
                    OutlinedButton(
                        onClick = {
                            onSwapExercise(choice.oldExerciseId, choice.newExerciseId, true)
                            pendingSwapChoice = null
                        },
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text("Move Today's Sets to ${choice.newExerciseName}")
                    }
                    TextButton(
                        onClick = { pendingSwapChoice = null },
                        modifier = Modifier.align(Alignment.End),
                    ) {
                        Text("Cancel")
                    }
                }
            },
        )
    }

    editingExerciseEntity?.let { ex ->
        ExerciseFormDialog(
            initial = ex,
            onDismiss = { editingExerciseEntity = null },
            onSave = { id, name, cat, group, type, cues, archived ->
                onCreateOrUpdateExercise(id, name, cat, group, type, cues, archived) {}
                editingExerciseEntity = null
            },
        )
    }

    if (showTemplatesSheet) {
        TemplatesManagerModal(
            templates = templates,
            allExercises = allExercises,
            dayAlreadyHasExercises = sessionBlocks.isNotEmpty(),
            canSaveToday = sessionBlocks.isNotEmpty(),
            onDismiss = { showTemplatesSheet = false },
            onLoadTemplate = { tId, mode ->
                onLoadTemplate(tId, mode)
                showTemplatesSheet = false
            },
            onSaveTemplate = onSaveTemplate,
            onDuplicateTemplate = onDuplicateTemplate,
            onMoveTemplate = onMoveTemplate,
            onDeleteTemplate = onDeleteTemplate,
            onCreateOrUpdateExercise = onCreateOrUpdateExercise,
            onToggleArchiveExercise = onToggleArchiveExercise,
            onSaveTodayAsTemplate = {
                showTemplatesSheet = false
                showSaveAsTemplateDialog = true
            },
        )
    }

    if (showPlateCalculator) {
        PlateCalculatorModal(
            initialTargetKg = weightInput.toDoubleOrNull() ?: config.barbellWeightKg,
            barbellWeightKg = config.barbellWeightKg,
            availablePlatesKg = config.availablePlatesKg,
            onSaveConfig = onSavePlateConfig,
            onApplyWeightToSet = { calculatedKg ->
                weightInput = NumberFormatters.formatDecimal(calculatedKg, maxDecimals = 2)
                showPlateCalculator = false
            },
            onDismiss = { showPlateCalculator = false },
        )
    }

    if (showHistorySheet && activeBlock != null) {
        ExerciseHistoryModal(
            exercise = activeBlock.exercise,
            exerciseType = activeBlock.exerciseType,
            sets = activeExSetsHistory,
            onOpenFullStats = {
                showHistorySheet = false
                onOpenExerciseInStats(activeBlock.exercise.id)
            },
            onDismiss = { showHistorySheet = false },
        )
    }

    if (showFormCuesDialog && activeBlock != null) {
        var cueDraft by rememberSaveable(activeBlock.exercise.id, activeBlock.exercise.formCues) {
            mutableStateOf(activeBlock.exercise.formCues)
        }
        AlertDialog(
            onDismissRequest = { showFormCuesDialog = false },
            title = { Text("${activeBlock.exercise.name} · Form Cues") },
            text = {
                OutlinedTextField(
                    value = cueDraft,
                    onValueChange = { cueDraft = it },
                    label = { Text("Form cues & setup notes") },
                    minLines = 3,
                    modifier = Modifier.fillMaxWidth(),
                )
            },
            confirmButton = {
                Button(onClick = {
                    onUpdateFormCues(activeBlock.exercise.id, cueDraft)
                    showFormCuesDialog = false
                }) {
                    Text("Save Cues")
                }
            },
            dismissButton = {
                TextButton(onClick = { showFormCuesDialog = false }) { Text("Close") }
            },
        )
    }

    if (showDraftNoteDialog) {
        var localNote by rememberSaveable(draftNote) { mutableStateOf(draftNote) }
        AlertDialog(
            onDismissRequest = { showDraftNoteDialog = false },
            title = { Text("Set Note") },
            text = {
                OutlinedTextField(
                    value = localNote,
                    onValueChange = { localNote = it },
                    label = { Text("Comment for this set") },
                    minLines = 2,
                    modifier = Modifier.fillMaxWidth(),
                )
            },
            confirmButton = {
                Button(onClick = {
                    draftNote = localNote
                    showDraftNoteDialog = false
                }) {
                    Text("Apply")
                }
            },
            dismissButton = {
                if (draftNote.isNotEmpty()) {
                    TextButton(onClick = {
                        draftNote = ""
                        showDraftNoteDialog = false
                    }) { Text("Clear") }
                } else {
                    TextButton(onClick = { showDraftNoteDialog = false }) { Text("Cancel") }
                }
            },
        )
    }

    viewedSetNote?.let { targetSet ->
        AlertDialog(
            onDismissRequest = { viewedSetNote = null },
            title = { Text("Set Comment") },
            text = {
                Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                    Text(targetSet.comment)
                }
            },
            confirmButton = {
                TextButton(onClick = { viewedSetNote = null }) { Text("Close") }
            },
        )
    }

    if (showSaveAsTemplateDialog) {
        var nameDraft by rememberSaveable(selectedDate.toString()) {
            mutableStateOf("Workout ${selectedDate.format(LOG_DATE_FMT)}")
        }
        AlertDialog(
            onDismissRequest = { showSaveAsTemplateDialog = false },
            title = { Text("Save Day as Template") },
            text = {
                OutlinedTextField(
                    value = nameDraft,
                    onValueChange = { nameDraft = it },
                    label = { Text("Template name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
            },
            confirmButton = {
                Button(
                    enabled = nameDraft.isNotBlank(),
                    onClick = {
                        onSaveTodayAsTemplate(nameDraft.trim())
                        showSaveAsTemplateDialog = false
                    },
                ) {
                    Text("Save Template")
                }
            },
            dismissButton = {
                TextButton(onClick = { showSaveAsTemplateDialog = false }) { Text("Cancel") }
            },
        )
    }
}

private sealed interface ExercisePickerPurpose {
    data object ADD_TO_DAY : ExercisePickerPurpose
    data class SWAP_ACTIVE(val oldExerciseId: Long) : ExercisePickerPurpose
}

private data class PendingSwapDecision(
    val oldExerciseId: Long,
    val oldExerciseName: String,
    val loggedSetCount: Int,
    val newExerciseId: Long,
    val newExerciseName: String,
)

@Composable
private fun EmptyWorkoutDayView(
    templates: List<DayTemplateUiModel>,
    onAddExercise: () -> Unit,
    onOpenTemplates: () -> Unit,
    onQuickLoadTemplate: (Long) -> Unit,
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            HairlineCard {
                Text(
                    text = "No exercises logged on this day",
                    style = MaterialTheme.typography.titleMedium,
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = "Pick an exercise directly or load one of your day templates.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(14.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Button(onClick = onAddExercise, modifier = Modifier.weight(1f)) {
                        Icon(RepsIcons.Plus, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Add Exercise")
                    }
                    OutlinedButton(onClick = onOpenTemplates, modifier = Modifier.weight(1f)) {
                        Icon(RepsIcons.Templates, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Templates")
                    }
                }
            }
        }

        if (templates.isNotEmpty()) {
            item {
                Text(
                    text = "Quick-Load Day Template",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            items(templates, key = { it.template.id }) { tmpl ->
                HairlineCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(tmpl.template.name, style = MaterialTheme.typography.titleMedium)
                            Text(
                                text = tmpl.items.joinToString(" · ") {
                                    "${it.exerciseName} (${it.targetSets}×${it.repRangeMin}–${it.repRangeMax})"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        Spacer(Modifier.width(8.dp))
                        FilledTonalButton(onClick = { onQuickLoadTemplate(tmpl.template.id) }) {
                            Text("Load")
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ActiveExerciseHeaderBar(
    block: SessionExerciseBlock,
    blockIndex: Int,
    totalBlocks: Int,
    hasUnloggedBlocks: Boolean,
    onOpenFormCues: () -> Unit,
    onOpenPlates: () -> Unit,
    onOpenHistory: () -> Unit,
    onSwap: () -> Unit,
    onMoveUp: () -> Unit,
    onMoveDown: () -> Unit,
    onEditExercise: () -> Unit,
    onRemoveFromDay: () -> Unit,
    onClearUnlogged: () -> Unit,
    onSaveDayAsTemplate: () -> Unit,
    onFinishWorkout: () -> Unit,
) {
    var menuOpen by remember { mutableStateOf(false) }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(52.dp)
            .padding(start = 14.dp, end = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    text = block.exercise.name,
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                if (block.targetBadgeText.isNotEmpty()) {
                    StatusBadge(
                        text = block.targetBadgeText,
                        containerColor = MaterialTheme.colorScheme.secondaryContainer,
                        contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                    )
                }
            }
        }

        IconButton(onClick = onOpenFormCues) {
            Icon(
                imageVector = RepsIcons.Info,
                contentDescription = if (block.exercise.formCues.isNotBlank()) {
                    "Form cues: ${block.exercise.formCues}"
                } else {
                    "Add form cues"
                },
                tint = if (block.exercise.formCues.isNotBlank()) {
                    MaterialTheme.colorScheme.primary
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
            )
        }
        if (block.exerciseType == ExerciseType.WEIGHT_REPS) {
            IconButton(onClick = onOpenPlates) {
                Icon(
                    imageVector = RepsIcons.Plates,
                    contentDescription = "Barbell plate calculator",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        IconButton(onClick = onOpenHistory) {
            Icon(
                imageVector = RepsIcons.Chart,
                contentDescription = "Exercise history and stats",
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        Box {
            IconButton(onClick = { menuOpen = true }) {
                Icon(
                    imageVector = RepsIcons.MoreVert,
                    contentDescription = "Session and exercise options",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                DropdownMenuItem(
                    text = { Text("Swap / Replace Exercise") },
                    leadingIcon = { Icon(RepsIcons.Swap, contentDescription = null) },
                    onClick = { menuOpen = false; onSwap() },
                )
                if (blockIndex > 0) {
                    DropdownMenuItem(
                        text = { Text("Move Earlier in Workout") },
                        leadingIcon = { Icon(RepsIcons.ArrowUp, contentDescription = null) },
                        onClick = { menuOpen = false; onMoveUp() },
                    )
                }
                if (blockIndex < totalBlocks - 1) {
                    DropdownMenuItem(
                        text = { Text("Move Later in Workout") },
                        leadingIcon = { Icon(RepsIcons.ArrowDown, contentDescription = null) },
                        onClick = { menuOpen = false; onMoveDown() },
                    )
                }
                DropdownMenuItem(
                    text = { Text("Edit Exercise Details") },
                    leadingIcon = { Icon(RepsIcons.Edit, contentDescription = null) },
                    onClick = { menuOpen = false; onEditExercise() },
                )
                DropdownMenuItem(
                    text = { Text("Remove from Today") },
                    leadingIcon = { Icon(RepsIcons.Trash, contentDescription = null) },
                    onClick = { menuOpen = false; onRemoveFromDay() },
                )
                HorizontalDivider()
                if (hasUnloggedBlocks) {
                    DropdownMenuItem(
                        text = { Text("Clear Unlogged Planned") },
                        onClick = { menuOpen = false; onClearUnlogged() },
                    )
                }
                DropdownMenuItem(
                    text = { Text("Save Today as Template") },
                    leadingIcon = { Icon(RepsIcons.Templates, contentDescription = null) },
                    onClick = { menuOpen = false; onSaveDayAsTemplate() },
                )
                DropdownMenuItem(
                    text = { Text("Finish Workout") },
                    leadingIcon = { Icon(RepsIcons.Check, contentDescription = null) },
                    onClick = { menuOpen = false; onFinishWorkout() },
                )
            }
        }
    }
}

@Composable
private fun SetComposerBar(
    exerciseType: ExerciseType,
    editingSetNumber: Int?,
    weightInput: String,
    onWeightChange: (String) -> Unit,
    repsInput: String,
    onRepsChange: (String) -> Unit,
    distanceInput: String,
    onDistanceChange: (String) -> Unit,
    distanceUnitSymbol: String,
    onToggleDistanceUnit: () -> Unit,
    durationInput: String,
    onDurationChange: (String) -> Unit,
    hasDraftNote: Boolean,
    onOpenNoteDialog: () -> Unit,
    onCancelEdit: () -> Unit,
    onSave: () -> Unit,
) {
    val isEditing = editingSetNumber != null

    Column(modifier = Modifier.fillMaxWidth()) {
        if (isEditing) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(MaterialTheme.colorScheme.secondaryContainer)
                    .padding(horizontal = 14.dp, vertical = 2.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "Editing Set #$editingSetNumber",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                )
                TextButton(
                    onClick = onCancelEdit,
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                ) {
                    Text("Cancel Edit", style = MaterialTheme.typography.labelMedium)
                }
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 78.dp)
                .padding(horizontal = 12.dp, vertical = 4.dp),
            verticalAlignment = Alignment.Bottom,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            when (exerciseType) {
                ExerciseType.WEIGHT_REPS -> {
                    FlushInputField(
                        label = "Weight (kg)",
                        value = weightInput,
                        onValueChange = onWeightChange,
                        placeholder = "0.0",
                        keyboardType = KeyboardType.Decimal,
                        imeAction = ImeAction.Next,
                        modifier = Modifier.weight(1f),
                    )
                    FlushInputField(
                        label = "Reps",
                        value = repsInput,
                        onValueChange = onRepsChange,
                        placeholder = "8",
                        keyboardType = KeyboardType.Number,
                        imeAction = ImeAction.Done,
                        onImeDone = onSave,
                        modifier = Modifier.weight(0.85f),
                    )
                }
                ExerciseType.BODYWEIGHT_REPS -> {
                    FlushInputField(
                        label = "+Load (kg)",
                        value = weightInput,
                        onValueChange = onWeightChange,
                        placeholder = "0.0",
                        keyboardType = KeyboardType.Decimal,
                        imeAction = ImeAction.Next,
                        modifier = Modifier.weight(0.85f),
                    )
                    FlushInputField(
                        label = "Reps",
                        value = repsInput,
                        onValueChange = onRepsChange,
                        placeholder = "10",
                        keyboardType = KeyboardType.Number,
                        imeAction = ImeAction.Done,
                        onImeDone = onSave,
                        modifier = Modifier.weight(1f),
                    )
                }
                ExerciseType.TIME -> {
                    FlushInputField(
                        label = "Time (MM:SS or sec)",
                        value = durationInput,
                        onValueChange = onDurationChange,
                        placeholder = "1:00",
                        keyboardType = KeyboardType.Text,
                        imeAction = ImeAction.Done,
                        onImeDone = onSave,
                        modifier = Modifier.weight(1.4f),
                    )
                    OutlinedButton(
                        onClick = {
                            val base = NumberFormatters.parseDurationSeconds(durationInput) ?: 0
                            onDurationChange(NumberFormatters.formatDurationCompact(base + 15))
                        },
                        modifier = Modifier.height(48.dp),
                        contentPadding = PaddingValues(horizontal = 8.dp),
                    ) {
                        Text("+15s", maxLines = 1)
                    }
                }
                ExerciseType.DISTANCE_TIME -> {
                    FlushInputField(
                        label = "Dist ($distanceUnitSymbol)",
                        value = distanceInput,
                        onValueChange = onDistanceChange,
                        placeholder = "0.0",
                        keyboardType = KeyboardType.Decimal,
                        imeAction = ImeAction.Next,
                        modifier = Modifier.weight(0.85f),
                    )
                    OutlinedButton(
                        onClick = onToggleDistanceUnit,
                        modifier = Modifier.height(48.dp),
                        contentPadding = PaddingValues(horizontal = 10.dp),
                    ) {
                        Text(distanceUnitSymbol, maxLines = 1)
                    }
                    FlushInputField(
                        label = "Time (MM:SS)",
                        value = durationInput,
                        onValueChange = onDurationChange,
                        placeholder = "13:00",
                        keyboardType = KeyboardType.Text,
                        imeAction = ImeAction.Done,
                        onImeDone = onSave,
                        modifier = Modifier.weight(0.95f),
                    )
                }
            }

            IconButton(
                onClick = onOpenNoteDialog,
                modifier = Modifier.size(48.dp),
            ) {
                Icon(
                    imageVector = RepsIcons.Note,
                    contentDescription = if (hasDraftNote) "Edit set note (present)" else "Add set note",
                    tint = if (hasDraftNote) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                )
            }

            Button(
                onClick = onSave,
                modifier = Modifier.height(48.dp),
                shape = RoundedCornerShape(8.dp),
                contentPadding = PaddingValues(horizontal = 14.dp),
            ) {
                Text(
                    text = if (isEditing) "Update" else "Save",
                    style = MaterialTheme.typography.labelLarge,
                    maxLines = 1,
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun LoggedSetRowItem(
    setNumber: Int,
    record: LoggedSetRecord,
    isBeingEdited: Boolean,
    onInspectNote: () -> Unit,
    onEditSet: () -> Unit,
    onDeleteSet: () -> Unit,
) {
    val prTypes = remember(record.prMask) { PrType.unpack(record.prMask) }
    var menuExpanded by remember { mutableStateOf(false) }

    val subtitle1Rm = remember(record) { formatSetSecondary1Rm(record) }

    Surface(
        onClick = onEditSet,
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 58.dp),
        shape = RoundedCornerShape(10.dp),
        color = if (isBeingEdited) {
            MaterialTheme.colorScheme.primaryContainer
        } else {
            MaterialTheme.colorScheme.surface
        },
        border = BorderStroke(
            width = 1.dp,
            color = if (isBeingEdited) {
                MaterialTheme.colorScheme.primary
            } else {
                MaterialTheme.colorScheme.outlineVariant
            },
        ),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 12.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = "#$setNumber",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.width(26.dp),
            )

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = formatSetSummary(record),
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (subtitle1Rm != null) {
                    Text(
                        text = subtitle1Rm,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                    )
                }
            }

            if (prTypes.isNotEmpty()) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    for (pr in prTypes) {
                        StatusBadge(
                            text = pr.badgeLabel,
                            containerColor = MaterialTheme.colorScheme.tertiaryContainer,
                            contentColor = MaterialTheme.colorScheme.onTertiaryContainer,
                        )
                    }
                }
            }

            if (record.comment.isNotBlank()) {
                IconButton(onClick = onInspectNote) {
                    Icon(
                        imageVector = RepsIcons.Note,
                        contentDescription = "View set comment",
                        tint = MaterialTheme.colorScheme.primary,
                    )
                }
            }

            Box {
                IconButton(onClick = { menuExpanded = true }) {
                    Icon(
                        imageVector = RepsIcons.MoreVert,
                        contentDescription = "Set #$setNumber actions",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                DropdownMenu(expanded = menuExpanded, onDismissRequest = { menuExpanded = false }) {
                    DropdownMenuItem(
                        text = { Text(if (isBeingEdited) "Exit Edit" else "Edit Set") },
                        leadingIcon = { Icon(RepsIcons.Edit, contentDescription = null) },
                        onClick = { menuExpanded = false; onEditSet() },
                    )
                    if (record.comment.isNotBlank()) {
                        DropdownMenuItem(
                            text = { Text("View Note") },
                            leadingIcon = { Icon(RepsIcons.Note, contentDescription = null) },
                            onClick = { menuExpanded = false; onInspectNote() },
                        )
                    }
                    DropdownMenuItem(
                        text = { Text("Delete Set", color = MaterialTheme.colorScheme.error) },
                        leadingIcon = {
                            Icon(RepsIcons.Trash, contentDescription = null, tint = MaterialTheme.colorScheme.error)
                        },
                        onClick = { menuExpanded = false; onDeleteSet() },
                    )
                }
            }
        }
    }
}

internal fun formatSetSummary(record: LoggedSetRecord): String {
    return when (record.exerciseType) {
        ExerciseType.WEIGHT_REPS -> {
            val w = NumberFormatters.formatDecimal(record.weightKg ?: 0.0, maxDecimals = 2)
            val r = record.reps ?: 0
            "$w kg × $r"
        }
        ExerciseType.BODYWEIGHT_REPS -> {
            val load = record.weightKg ?: 0.0
            val r = record.reps ?: 0
            if (load > 0.0) {
                "BW + ${NumberFormatters.formatDecimal(load, maxDecimals = 2)} kg × $r"
            } else {
                "BW (0.0 kg) × $r"
            }
        }
        ExerciseType.TIME -> {
            NumberFormatters.formatDurationHms(record.durationSeconds ?: 0)
        }
        ExerciseType.DISTANCE_TIME -> {
            val d = NumberFormatters.formatDecimal(record.distanceValue ?: 0.0, maxDecimals = 2)
            val u = record.distanceUnit?.symbol ?: "m"
            val t = NumberFormatters.formatDurationHms(record.durationSeconds ?: 0)
            "$d $u · $t"
        }
    }
}

internal fun formatSetSecondary1Rm(record: LoggedSetRecord): String? {
    if (record.exerciseType != ExerciseType.WEIGHT_REPS) return null
    val w = record.weightKg ?: return null
    val r = record.reps ?: return null
    if (w <= 0.0 || r <= 1) return null
    val e1rm = StrengthMath.epleyOneRepMax(w, r)
    return "Est. 1RM ${NumberFormatters.formatDecimal(e1rm, maxDecimals = 1)} kg"
}

private data class ParsedComposerSet(
    val weightKg: Double?,
    val reps: Int?,
    val distanceVal: Double?,
    val distanceUnit: DistanceUnit?,
    val durationSec: Int?,
)

private fun parseComposerInputs(
    type: ExerciseType,
    weightText: String,
    repsText: String,
    distText: String,
    distUnitSymbol: String,
    durText: String,
): ParsedComposerSet? {
    return when (type) {
        ExerciseType.WEIGHT_REPS -> {
            val w = weightText.trim().toDoubleOrNull()?.takeIf { it >= 0.0 } ?: return null
            val r = repsText.trim().toIntOrNull()?.takeIf { it >= 1 } ?: return null
            ParsedComposerSet(w, r, null, null, null)
        }
        ExerciseType.BODYWEIGHT_REPS -> {
            val w = weightText.trim().ifEmpty { "0" }.toDoubleOrNull()?.takeIf { it >= 0.0 } ?: return null
            val r = repsText.trim().toIntOrNull()?.takeIf { it >= 1 } ?: return null
            ParsedComposerSet(w, r, null, null, null)
        }
        ExerciseType.TIME -> {
            val dur = NumberFormatters.parseDurationSeconds(durText)?.takeIf { it >= 1 } ?: return null
            ParsedComposerSet(null, null, null, null, dur)
        }
        ExerciseType.DISTANCE_TIME -> {
            val dist = distText.trim().ifEmpty { "0" }.toDoubleOrNull()?.takeIf { it >= 0.0 } ?: return null
            val unit = if (distUnitSymbol == "km") DistanceUnit.KM else DistanceUnit.M
            val dur = NumberFormatters.parseDurationSeconds(durText)?.takeIf { it >= 1 } ?: return null
            ParsedComposerSet(null, null, dist, unit, dur)
        }
    }
}

private fun validationPromptFor(type: ExerciseType): String = when (type) {
    ExerciseType.WEIGHT_REPS -> "Enter weight (≥ 0 kg) and reps (≥ 1)"
    ExerciseType.BODYWEIGHT_REPS -> "Enter reps (≥ 1) and optional added load (≥ 0 kg)"
    ExerciseType.TIME -> "Enter time as MM:SS, H:MM:SS, or seconds (≥ 1s)"
    ExerciseType.DISTANCE_TIME -> "Enter distance (≥ 0) and time as MM:SS or H:MM:SS (≥ 1s)"
}
