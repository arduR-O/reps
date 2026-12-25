package app.reps.ui

import android.app.Application
import android.net.Uri
import androidx.compose.runtime.Immutable
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import app.reps.data.AppConfigSnapshot
import app.reps.data.AppThemeMode
import app.reps.data.DeletedTemplateSnapshot
import app.reps.data.RemovedDayExerciseSnapshot
import app.reps.data.RepsRepository
import app.reps.data.SettingsKeys
import app.reps.data.SwappedDayExerciseSnapshot
import app.reps.data.TemplateDraftItem
import app.reps.data.TemplateLoadMode
import app.reps.data.db.BodyEntryEntity
import app.reps.data.db.DailyStepsCacheEntity
import app.reps.data.db.DayTemplateEntity
import app.reps.data.db.ExerciseEntity
import app.reps.data.db.JoinedTemplateItemRow
import app.reps.data.db.SleepEntryEntity
import app.reps.data.db.SyncStreamStatusEntity
import app.reps.data.db.WorkoutSetEntity
import app.reps.data.health.HealthConnectAvailability
import app.reps.data.toLoggedSetRecord
import app.reps.domain.csv.CsvFormatKind
import app.reps.domain.math.ChartTimeframe
import app.reps.domain.math.ProgressionMetric
import app.reps.domain.model.DistanceUnit
import app.reps.domain.model.ExerciseType
import app.reps.domain.model.LoggedSetRecord
import app.reps.domain.model.MuscleGroup
import app.reps.domain.model.NumberFormatters
import app.reps.domain.model.SyncStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.InputStream
import java.io.OutputStream
import java.time.LocalDate
import java.time.YearMonth

/** Sub-sections available inside the Training Analytics tab. */
enum class StatsSection(val label: String) {
    PROGRESSION("Exercise"),
    MUSCLE_VOLUME("Muscles"),
    PR_LEDGER("PRs"),
    CUT_AND_STREAKS("Streaks & Cut"),
}

/** Represent a planned or logged exercise block in one calendar day's workout. */
@Immutable
data class SessionExerciseBlock(
    val exercise: ExerciseEntity,
    val exerciseType: ExerciseType,
    val muscleGroup: MuscleGroup,
    val sortOrder: Int,
    val targetSets: Int?,
    val repRangeMin: Int?,
    val repRangeMax: Int?,
    val sets: List<LoggedSetRecord>,
) {
    /** Format target sets and rep range as `3 × 8–12`, or `2 sets` for timed work. */
    val targetBadgeText: String
        get() {
            val s = targetSets ?: return ""
            if (exerciseType == ExerciseType.TIME || exerciseType == ExerciseType.DISTANCE_TIME) {
                return NumberFormatters.pluralize(s, "set")
            }
            val minR = repRangeMin
            val maxR = repRangeMax
            return when {
                minR != null && maxR != null && minR != maxR -> "$s × $minR–$maxR"
                minR != null -> "$s × $minR"
                else -> NumberFormatters.pluralize(s, "set")
            }
        }
}

/** Pair a Day Template header with its ordered exercise target rows. */
@Immutable
data class DayTemplateUiModel(
    val template: DayTemplateEntity,
    val items: List<JoinedTemplateItemRow>,
)

/** Represent a transient snackbar notification with an optional Undo payload. */
sealed interface SnackbarEvent {
    val message: String

    /** Display an informational message with no Undo action. */
    data class Info(override val message: String) : SnackbarEvent

    /** Offer Undo for a deleted logged set. */
    data class UndoableSetDelete(override val message: String, val deleted: WorkoutSetEntity) : SnackbarEvent

    /** Offer Undo for an edited logged set. */
    data class UndoableSetUpdate(override val message: String, val previous: WorkoutSetEntity) : SnackbarEvent

    /** Offer Undo for an exercise removed from a workout day. */
    data class UndoableExerciseRemove(
        override val message: String,
        val snapshot: RemovedDayExerciseSnapshot,
    ) : SnackbarEvent

    /** Offer Undo for a mid-workout exercise swap. */
    data class UndoableExerciseSwap(
        override val message: String,
        val snapshot: SwappedDayExerciseSnapshot,
    ) : SnackbarEvent

    /** Offer Undo for archiving or restoring an exercise in the library. */
    data class UndoableExerciseArchive(
        override val message: String,
        val exerciseId: Long,
        val previousArchived: Boolean,
    ) : SnackbarEvent

    /** Offer Undo for deleting a Day Template. */
    data class UndoableTemplateDelete(
        override val message: String,
        val snapshot: DeletedTemplateSnapshot,
    ) : SnackbarEvent

    /** Offer Undo for deleting a daily body entry. */
    data class UndoableBodyDelete(override val message: String, val deleted: BodyEntryEntity) : SnackbarEvent

    /** Offer Undo for deleting a nightly sleep entry. */
    data class UndoableSleepDelete(override val message: String, val deleted: SleepEntryEntity) : SnackbarEvent
}

/** Coordinate UDF screen state, permissions, undoable actions, and sync for Reps. */
@OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
class RepsViewModel(
    application: Application,
    val repository: RepsRepository,
) : AndroidViewModel(application) {

    constructor(application: Application) : this(
        application = application,
        repository = RepsRepository.getInstance(application),
    )

    private val _today = MutableStateFlow(LocalDate.now())
    val today: StateFlow<LocalDate> = _today.asStateFlow()

    private val _selectedDate = MutableStateFlow(LocalDate.now())
    val selectedDate: StateFlow<LocalDate> = _selectedDate.asStateFlow()

    private val _selectedSessionExerciseId = MutableStateFlow<Long?>(null)
    val selectedSessionExerciseId: StateFlow<Long?> = _selectedSessionExerciseId.asStateFlow()

    private val _calendarMonth = MutableStateFlow(YearMonth.now())
    val calendarMonth: StateFlow<YearMonth> = _calendarMonth.asStateFlow()

    private val _statsSection = MutableStateFlow(StatsSection.PROGRESSION)
    val statsSection: StateFlow<StatsSection> = _statsSection.asStateFlow()

    private val _statsExerciseId = MutableStateFlow<Long?>(null)
    val statsExerciseId: StateFlow<Long?> = _statsExerciseId.asStateFlow()

    private val _statsMetric = MutableStateFlow(ProgressionMetric.EST_1RM)
    val statsMetric: StateFlow<ProgressionMetric> = _statsMetric.asStateFlow()

    private val _statsTimeframe = MutableStateFlow(ChartTimeframe.THREE_MONTHS)
    val statsTimeframe: StateFlow<ChartTimeframe> = _statsTimeframe.asStateFlow()

    private val _usageAccessGranted = MutableStateFlow(repository.usageStatsGateway.hasUsageStatsPermission())
    val usageAccessGranted: StateFlow<Boolean> = _usageAccessGranted.asStateFlow()

    private val _healthConnectAvailability = MutableStateFlow(repository.healthConnectGateway.checkAvailability())
    val healthConnectAvailability: StateFlow<HealthConnectAvailability> = _healthConnectAvailability.asStateFlow()

    private val _healthConnectReadStepsGranted = MutableStateFlow(false)
    val healthConnectReadStepsGranted: StateFlow<Boolean> = _healthConnectReadStepsGranted.asStateFlow()

    private val _isBusy = MutableStateFlow(false)
    val isBusy: StateFlow<Boolean> = _isBusy.asStateFlow()

    private val _snackbarChannel = Channel<SnackbarEvent>(Channel.BUFFERED)
    val snackbarEvents: Flow<SnackbarEvent> = _snackbarChannel.receiveAsFlow()

    val config: StateFlow<AppConfigSnapshot> = repository.observeConfig()
        .stateIn(viewModelScope, SharingStarted.Eagerly, AppConfigSnapshot())

    val exercises: StateFlow<List<ExerciseEntity>> = repository.observeExercises()
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val allLoggedSets: StateFlow<List<LoggedSetRecord>> = repository.observeAllJoinedSets()
        .map { rows -> rows.map { it.toLoggedSetRecord() } }
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val daySessionBlocks: StateFlow<List<SessionExerciseBlock>> = _selectedDate
        .flatMapLatest { date ->
            combine(
                repository.observeDaySlots(date),
                repository.observeSetsForDate(date),
                repository.observeExercises(),
            ) { slots, setRows, allExercises ->
                val exMap = allExercises.associateBy { it.id }
                val setsByEx = setRows.map { it.toLoggedSetRecord() }.groupBy { it.exerciseId }
                val slotMap = slots.associateBy { it.exerciseId }
                val orderedExIds = (slots.sortedBy { it.sortOrder }.map { it.exerciseId } + setsByEx.keys).distinct()

                orderedExIds.mapIndexedNotNull { idx, exId ->
                    val entity = exMap[exId] ?: return@mapIndexedNotNull null
                    val slot = slotMap[exId]
                    SessionExerciseBlock(
                        exercise = entity,
                        exerciseType = ExerciseType.fromToken(entity.exerciseType),
                        muscleGroup = runCatching { MuscleGroup.valueOf(entity.muscleGroup) }
                            .getOrElse { MuscleGroup.fromCategoryName(entity.categoryName) },
                        sortOrder = slot?.sortOrder ?: idx,
                        targetSets = slot?.targetSets,
                        repRangeMin = slot?.repRangeMin,
                        repRangeMax = slot?.repRangeMax,
                        sets = setsByEx[exId].orEmpty().sortedBy { it.setOrder },
                    )
                }.sortedBy { it.sortOrder }
            }
        }
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val templates: StateFlow<List<DayTemplateUiModel>> = combine(
        repository.observeTemplates(),
        repository.observeAllJoinedTemplateItems(),
    ) { headers, joinedItems ->
        val itemsByTemplate = joinedItems.groupBy { it.templateId }
        headers.map { tmpl ->
            DayTemplateUiModel(
                template = tmpl,
                items = itemsByTemplate[tmpl.id].orEmpty().sortedBy { it.sortOrder },
            )
        }
    }.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val bodyEntries: StateFlow<List<BodyEntryEntity>> = repository.observeBodyEntries()
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val sleepEntries: StateFlow<List<SleepEntryEntity>> = repository.observeSleepEntries()
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val recentSteps: StateFlow<List<DailyStepsCacheEntity>> = repository.observeRecentSteps()
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val syncStatuses: StateFlow<List<SyncStreamStatusEntity>> = repository.observeSyncStatuses()
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    init {
        viewModelScope.launch(Dispatchers.IO) {
            repository.ensureSeeded()
            refreshPermissionStates()
            repository.captureAutomaticSleepIfPermitted()
            val cfg = repository.loadConfig()
            if (cfg.webhookUrl.isNotBlank()) {
                runCatching { repository.syncSheetWeightsPull(cfg) }
            }
        }
    }

    /** Refresh current calendar date, `UsageStats` grant, and Health Connect status. */
    fun refreshPermissionStates() {
        val currentToday = LocalDate.now()
        if (_today.value != currentToday) {
            val wasOnOldToday = _selectedDate.value == _today.value
            _today.value = currentToday
            if (wasOnOldToday) {
                _selectedDate.value = currentToday
                _calendarMonth.value = YearMonth.from(currentToday)
            }
        }
        _usageAccessGranted.value = repository.usageStatsGateway.hasUsageStatsPermission()
        _healthConnectAvailability.value = repository.healthConnectGateway.checkAvailability()
        viewModelScope.launch(Dispatchers.IO) {
            val stepsGranted = repository.healthConnectGateway.hasReadStepsPermission()
            _healthConnectReadStepsGranted.value = stepsGranted
            if (_usageAccessGranted.value) {
                repository.captureAutomaticSleepIfPermitted()
            }
        }
    }

    /** Emit a plain informational message through the snackbar channel. */
    fun showMessage(message: String) {
        viewModelScope.launch {
            _snackbarChannel.send(SnackbarEvent.Info(message))
        }
    }

    /** Select [date] for workout logging and sync the displayed calendar month. */
    fun selectDate(date: LocalDate) {
        _selectedDate.value = date
        _calendarMonth.value = YearMonth.from(date)
    }

    /** Advance or rewind the active workout date by [deltaDays]. */
    fun stepDay(deltaDays: Long) {
        val next = _selectedDate.value.plusDays(deltaDays)
        _selectedDate.value = next
        _calendarMonth.value = YearMonth.from(next)
    }

    /** Focus [exerciseId] inside the active day's workout queue. */
    fun selectSessionExercise(exerciseId: Long?) {
        _selectedSessionExerciseId.value = exerciseId
    }

    /** Set the displayed month on the monthly Calendar tab. */
    fun setCalendarMonth(month: YearMonth) {
        _calendarMonth.value = month
    }

    /** Switch the active Analytics sub-section. */
    fun setStatsSection(section: StatsSection) {
        _statsSection.value = section
    }

    /** Focus [exerciseId] in Analytics and switch directly to the Progression view. */
    fun selectStatsExercise(exerciseId: Long) {
        _statsExerciseId.value = exerciseId
        _statsSection.value = StatsSection.PROGRESSION
    }

    /** Select the active chart metric in Exercise Analytics. */
    fun setStatsMetric(metric: ProgressionMetric) {
        _statsMetric.value = metric
    }

    /** Select the active chart timeframe in Exercise Analytics. */
    fun setStatsTimeframe(timeframe: ChartTimeframe) {
        _statsTimeframe.value = timeframe
    }

    /** Add [exerciseId] to the selected workout day and focus it. */
    fun addExerciseToSelectedDay(exerciseId: Long) {
        val date = _selectedDate.value
        viewModelScope.launch(Dispatchers.IO) {
            repository.addExerciseToDay(date, exerciseId)
            _selectedSessionExerciseId.value = exerciseId
        }
    }

    /** Create or update an exercise and invoke [onSaved] on the main thread. */
    fun createOrUpdateExercise(
        id: Long?,
        name: String,
        categoryName: String,
        muscleGroup: MuscleGroup,
        type: ExerciseType,
        formCues: String,
        isArchived: Boolean = false,
        onSaved: (Long) -> Unit = {},
    ) {
        viewModelScope.launch(Dispatchers.IO) {
            runCatching {
                repository.saveExercise(id, name, categoryName, muscleGroup, type, formCues, isArchived)
            }.onSuccess { savedId ->
                withContext(Dispatchers.Main) { onSaved(savedId) }
                _snackbarChannel.send(SnackbarEvent.Info(if (id == null) "Exercise created" else "Exercise updated"))
            }.onFailure { err ->
                _snackbarChannel.send(SnackbarEvent.Info(err.message ?: "Failed to save exercise"))
            }
        }
    }

    /** Save form cues for [exerciseId]. */
    fun updateFormCues(exerciseId: Long, cues: String) {
        viewModelScope.launch(Dispatchers.IO) {
            repository.updateExerciseFormCues(exerciseId, cues)
            _snackbarChannel.send(SnackbarEvent.Info("Form cues saved"))
        }
    }

    /** Archive or restore [exerciseId] with Snackbar Undo support. */
    fun toggleArchiveExercise(exerciseId: Long, archive: Boolean) {
        viewModelScope.launch(Dispatchers.IO) {
            repository.setExerciseArchived(exerciseId, archive)
            _snackbarChannel.send(
                SnackbarEvent.UndoableExerciseArchive(
                    message = if (archive) "Exercise archived" else "Exercise restored",
                    exerciseId = exerciseId,
                    previousArchived = !archive,
                ),
            )
        }
    }

    /** Move [exerciseId] one slot up or down in the selected day's session order. */
    fun moveExerciseInSession(exerciseId: Long, moveUp: Boolean) {
        val blocks = daySessionBlocks.value
        val idx = blocks.indexOfFirst { it.exercise.id == exerciseId }
        if (idx < 0) return
        val targetIdx = if (moveUp) idx - 1 else idx + 1
        if (targetIdx !in blocks.indices) return
        val mutable = blocks.map { it.exercise.id }.toMutableList()
        val tmp = mutable[idx]
        mutable[idx] = mutable[targetIdx]
        mutable[targetIdx] = tmp
        val date = _selectedDate.value
        viewModelScope.launch(Dispatchers.IO) {
            repository.reorderDayExercises(date, mutable)
        }
    }

    /** Swap [oldExerciseId] for [newExerciseId] mid-workout with Undo support. */
    fun swapExerciseInSession(
        oldExerciseId: Long,
        newExerciseId: Long,
        moveLoggedSets: Boolean = true,
    ) {
        val date = _selectedDate.value
        viewModelScope.launch(Dispatchers.IO) {
            val snapshot = repository.swapExerciseInDay(
                date = date,
                oldExerciseId = oldExerciseId,
                newExerciseId = newExerciseId,
                moveLoggedSets = moveLoggedSets,
            ) ?: return@launch
            _selectedSessionExerciseId.value = newExerciseId
            val label = if (moveLoggedSets || snapshot.reassignedSetsBeforeSwap.isEmpty()) {
                "Exercise swapped"
            } else {
                "Kept logged sets & added replacement exercise"
            }
            _snackbarChannel.send(SnackbarEvent.UndoableExerciseSwap(label, snapshot))
        }
    }

    /** Remove [exerciseId] from the selected day's workout with Undo support. */
    fun removeExerciseFromSession(exerciseId: Long, exerciseName: String) {
        val date = _selectedDate.value
        viewModelScope.launch(Dispatchers.IO) {
            val snap = repository.removeExerciseFromDay(date, exerciseId)
            if (_selectedSessionExerciseId.value == exerciseId) {
                _selectedSessionExerciseId.value = null
            }
            _snackbarChannel.send(SnackbarEvent.UndoableExerciseRemove("Removed $exerciseName", snap))
        }
    }

    /** Clear all planned exercises with zero logged sets on the selected day. */
    fun clearUnloggedExercises() {
        val date = _selectedDate.value
        viewModelScope.launch(Dispatchers.IO) {
            val count = repository.clearUnloggedPlannedExercises(date)
            val msg = if (count > 0) {
                "Cleared ${NumberFormatters.pluralize(count, "unlogged exercise")}"
            } else {
                "No unlogged exercises to clear"
            }
            _snackbarChannel.send(SnackbarEvent.Info(msg))
        }
    }

    /** Log a new set or update [editingSetId] (offering Undo on edits). */
    fun logOrUpdateSet(
        editingSetId: Long?,
        exerciseId: Long,
        weightKg: Double?,
        reps: Int?,
        distanceValue: Double?,
        distanceUnit: DistanceUnit?,
        durationSeconds: Int?,
        comment: String,
    ) {
        val date = _selectedDate.value
        viewModelScope.launch(Dispatchers.IO) {
            if (editingSetId == null) {
                repository.logSet(
                    date = date,
                    exerciseId = exerciseId,
                    weightKg = weightKg,
                    reps = reps,
                    distanceValue = distanceValue,
                    distanceUnit = distanceUnit,
                    durationSeconds = durationSeconds,
                    comment = comment,
                )
            } else {
                val previous = repository.updateSet(
                    setId = editingSetId,
                    weightKg = weightKg,
                    reps = reps,
                    distanceValue = distanceValue,
                    distanceUnit = distanceUnit,
                    durationSeconds = durationSeconds,
                    comment = comment,
                )
                if (previous != null) {
                    _snackbarChannel.send(SnackbarEvent.UndoableSetUpdate("Set updated", previous))
                }
            }
        }
    }

    /** Delete [setId] and emit an undoable snackbar event. */
    fun deleteSetWithUndo(setId: Long) {
        viewModelScope.launch(Dispatchers.IO) {
            val deleted = repository.deleteSet(setId) ?: return@launch
            _snackbarChannel.send(SnackbarEvent.UndoableSetDelete("Set deleted", deleted))
        }
    }

    /** Finish the selected day's workout, mirror if enabled, and queue sync. */
    fun finishSelectedDayWorkout() {
        val date = _selectedDate.value
        viewModelScope.launch(Dispatchers.IO) {
            val wroteHc = repository.finishWorkout(date)
            val msg = if (wroteHc) {
                "Workout finished · Saved to Health Connect & queued sync"
            } else {
                "Workout finished · Queued webhook sync"
            }
            _snackbarChannel.send(SnackbarEvent.Info(msg))
        }
    }

    /** Load [templateId] onto the selected day using [mode]. */
    fun loadTemplate(templateId: Long, mode: TemplateLoadMode) {
        val date = _selectedDate.value
        viewModelScope.launch(Dispatchers.IO) {
            repository.loadTemplateOntoDay(date, templateId, mode)
            _selectedSessionExerciseId.value = null
            _snackbarChannel.send(
                SnackbarEvent.Info(
                    if (mode == TemplateLoadMode.REPLACE) "Template loaded (replaced plan)" else "Template appended to plan",
                ),
            )
        }
    }

    /** Create or update a Day Template and its ordered items. */
    fun saveTemplate(templateId: Long?, name: String, notes: String, items: List<TemplateDraftItem>) {
        viewModelScope.launch(Dispatchers.IO) {
            runCatching {
                repository.saveTemplate(templateId, name, notes, items)
            }.onSuccess {
                _snackbarChannel.send(SnackbarEvent.Info("Template saved"))
            }.onFailure { err ->
                _snackbarChannel.send(SnackbarEvent.Info(err.message ?: "Could not save template"))
            }
        }
    }

    /** Save the selected day's exercises as a new reusable Day Template. */
    fun saveSelectedDayAsTemplate(templateName: String) {
        val date = _selectedDate.value
        viewModelScope.launch(Dispatchers.IO) {
            runCatching {
                repository.saveDayAsTemplate(date, templateName)
            }.onSuccess {
                _snackbarChannel.send(SnackbarEvent.Info("Saved '$templateName' template"))
            }.onFailure { err ->
                _snackbarChannel.send(SnackbarEvent.Info(err.message ?: "Could not save template"))
            }
        }
    }

    /** Duplicate [templateId]. */
    fun duplicateTemplate(templateId: Long) {
        viewModelScope.launch(Dispatchers.IO) {
            runCatching { repository.duplicateTemplate(templateId) }
                .onSuccess { _snackbarChannel.send(SnackbarEvent.Info("Template duplicated")) }
        }
    }

    /** Move [templateId] up or down in the template list without touching its items. */
    fun moveTemplate(templateId: Long, moveUp: Boolean) {
        val list = templates.value.map { it.template.id }.toMutableList()
        val idx = list.indexOf(templateId)
        val target = if (moveUp) idx - 1 else idx + 1
        if (idx < 0 || target !in list.indices) return
        val tmp = list[idx]
        list[idx] = list[target]
        list[target] = tmp
        viewModelScope.launch(Dispatchers.IO) {
            repository.reorderTemplates(list)
        }
    }

    /** Delete [templateId] and offer Snackbar Undo. */
    fun deleteTemplate(templateId: Long) {
        viewModelScope.launch(Dispatchers.IO) {
            val deleted = repository.deleteTemplate(templateId) ?: return@launch
            _snackbarChannel.send(
                SnackbarEvent.UndoableTemplateDelete(
                    message = "Deleted '${deleted.template.name}'",
                    snapshot = deleted,
                ),
            )
        }
    }

    /** Persist custom barbell weight and active gym plate denominations. */
    fun savePlateConfig(barbellKg: Double, platesKg: List<Double>) {
        viewModelScope.launch(Dispatchers.IO) {
            repository.savePlateCalculatorConfig(barbellKg, platesKg)
        }
    }

    /** Persist the selected dark, light, or system theme preference. */
    fun setThemeMode(mode: AppThemeMode) {
        viewModelScope.launch(Dispatchers.IO) {
            repository.saveSetting(SettingsKeys.THEME_MODE, mode.name)
        }
    }

    /** Pull LLM-logged daily weights from the common Google Sheet now. */
    fun pullWeightsFromSheetNow() {
        viewModelScope.launch(Dispatchers.IO) {
            _isBusy.value = true
            try {
                val res = repository.syncSheetWeightsPull()
                _snackbarChannel.send(
                    SnackbarEvent.Info(
                        if (res.isSuccessful) "Synced weights from Common Sheet" else res.errorSummary,
                    ),
                )
            } finally {
                _isBusy.value = false
            }
        }
    }

    /** Save a local body check-in while respecting `SHEET` weight ownership. */
    fun saveBodyCheckIn(
        date: LocalDate,
        weightKg: Double?,
        weightTimeHm: String?,
        waistCm: Double?,
        notes: String,
        overrideSheetWeight: Boolean = false,
    ) {
        viewModelScope.launch(Dispatchers.IO) {
            repository.saveLocalBodyEntry(
                date = date,
                weightKg = weightKg,
                weightTimeHm = weightTimeHm,
                waistCm = waistCm,
                notes = notes,
                overrideSheetWeight = overrideSheetWeight,
            )
            _snackbarChannel.send(SnackbarEvent.Info("Body entry saved"))
        }
    }

    /** Delete the body entry for [date] and emit an undoable snackbar event. */
    fun deleteBodyEntryWithUndo(date: LocalDate) {
        viewModelScope.launch(Dispatchers.IO) {
            val deleted = repository.deleteBodyEntry(date) ?: return@launch
            _snackbarChannel.send(SnackbarEvent.UndoableBodyDelete("Body entry deleted", deleted))
        }
    }

    /** Save a manual sleep entry and lock [date] as `MANUAL`. */
    fun saveManualSleep(
        date: LocalDate,
        durationHours: Double,
        sleepStartHm: String?,
        sleepEndHm: String?,
        notes: String,
    ) {
        viewModelScope.launch(Dispatchers.IO) {
            repository.saveManualSleep(date, durationHours, sleepStartHm, sleepEndHm, notes)
            _snackbarChannel.send(SnackbarEvent.Info("Manual sleep saved (locked from auto-overwrite)"))
        }
    }

    /** Remove a `MANUAL` sleep lock on [date] and re-run automatic sleep inference. */
    fun unlockManualSleepToAuto(date: LocalDate) {
        viewModelScope.launch(Dispatchers.IO) {
            repository.resetSleepToAuto(date)
            _snackbarChannel.send(SnackbarEvent.Info("Reset to automatic sleep detection"))
        }
    }

    /** Delete the sleep entry on [date] and emit an undoable snackbar event. */
    fun deleteSleepEntryWithUndo(date: LocalDate) {
        viewModelScope.launch(Dispatchers.IO) {
            val deleted = repository.deleteSleepEntry(date) ?: return@launch
            _snackbarChannel.send(SnackbarEvent.UndoableSleepDelete("Sleep entry deleted", deleted))
        }
    }

    /** Update nightly sleep target and fall-asleep latency offset. */
    fun saveSleepSettings(targetHours: Double, fallAsleepOffsetMin: Int) {
        viewModelScope.launch(Dispatchers.IO) {
            repository.saveSleepConfig(targetHours, fallAsleepOffsetMin)
            repository.captureAutomaticSleepIfPermitted()
            _snackbarChannel.send(SnackbarEvent.Info("Sleep settings updated"))
        }
    }

    /** Re-scan `UsageStatsManager` and Health Connect steps for automatic sleep. */
    fun rescanAutomaticSleep() {
        viewModelScope.launch(Dispatchers.IO) {
            refreshPermissionStates()
            val count = repository.captureAutomaticSleepIfPermitted()
            val msg = if (count > 0) {
                "Captured ${NumberFormatters.pluralize(count, "automatic sleep night")}"
            } else {
                "Auto sleep up to date"
            }
            _snackbarChannel.send(SnackbarEvent.Info(msg))
        }
    }

    /** Reverse the mutation captured inside [event]. */
    fun performUndo(event: SnackbarEvent) {
        viewModelScope.launch(Dispatchers.IO) {
            when (event) {
                is SnackbarEvent.UndoableSetDelete -> repository.restoreDeletedSet(event.deleted)
                is SnackbarEvent.UndoableSetUpdate -> repository.restoreUpdatedSet(event.previous)
                is SnackbarEvent.UndoableExerciseRemove -> repository.restoreRemovedDayExercise(event.snapshot)
                is SnackbarEvent.UndoableExerciseSwap -> {
                    repository.restoreSwappedExercise(event.snapshot)
                    _selectedSessionExerciseId.value = event.snapshot.oldExerciseId
                }
                is SnackbarEvent.UndoableExerciseArchive -> {
                    repository.setExerciseArchived(event.exerciseId, event.previousArchived)
                }
                is SnackbarEvent.UndoableTemplateDelete -> repository.restoreDeletedTemplate(event.snapshot)
                is SnackbarEvent.UndoableBodyDelete -> repository.restoreBodyEntry(event.deleted)
                is SnackbarEvent.UndoableSleepDelete -> repository.restoreSleepEntry(event.deleted)
                is SnackbarEvent.Info -> Unit
            }
        }
    }

    /** Persist Google Apps Script webhook URL and token. */
    fun saveWebhookSettings(url: String, token: String) {
        viewModelScope.launch(Dispatchers.IO) {
            repository.saveWebhookConfig(url, token)
            _snackbarChannel.send(SnackbarEvent.Info("Webhook settings saved"))
        }
    }

    /** Toggle optional Health Connect workout session write-back. */
    fun setHealthConnectWriteExercise(enabled: Boolean) {
        viewModelScope.launch(Dispatchers.IO) {
            repository.saveSetting(SettingsKeys.HC_WRITE_EXERCISE_ENABLED, enabled.toString())
        }
    }

    /** Toggle optional Health Connect body weight write-back. */
    fun setHealthConnectWriteWeight(enabled: Boolean) {
        viewModelScope.launch(Dispatchers.IO) {
            repository.saveSetting(SettingsKeys.HC_WRITE_WEIGHT_ENABLED, enabled.toString())
        }
    }

    /** Save [url] and [token] if edited, then sync all four streams sequentially. */
    fun saveAndSyncAll(url: String, token: String) {
        viewModelScope.launch(Dispatchers.IO) {
            _isBusy.value = true
            try {
                repository.saveWebhookConfig(url, token)
                repository.captureAutomaticSleepIfPermitted()
                val ok = repository.syncAllStreams()
                _snackbarChannel.send(
                    SnackbarEvent.Info(
                        if (ok) "All streams synced" else "Sync completed with warnings — check stream details",
                    ),
                )
            } finally {
                _isBusy.value = false
            }
        }
    }

    /** Sync all four configured webhook streams manually. */
    fun runManualSyncAll() {
        viewModelScope.launch(Dispatchers.IO) {
            _isBusy.value = true
            try {
                repository.captureAutomaticSleepIfPermitted()
                val ok = repository.syncAllStreams()
                _snackbarChannel.send(
                    SnackbarEvent.Info(
                        if (ok) "All streams synced" else "Sync completed with warnings — check stream details",
                    ),
                )
            } finally {
                _isBusy.value = false
            }
        }
    }

    /** Save [url] and [token] if edited, then run a single sync [stream] sequentially. */
    fun saveAndSyncStream(stream: SyncStream, url: String, token: String) {
        viewModelScope.launch(Dispatchers.IO) {
            _isBusy.value = true
            try {
                repository.saveWebhookConfig(url, token)
                val res = when (stream) {
                    SyncStream.WEIGHTS_PULL -> repository.syncSheetWeightsPull()
                    SyncStream.STEPS -> repository.syncStepsStream()
                    SyncStream.WORKOUTS -> repository.syncWorkoutsStream()
                    SyncStream.BODY_SLEEP -> {
                        repository.captureAutomaticSleepIfPermitted()
                        repository.syncBodyAndSleepStream()
                    }
                }
                _snackbarChannel.send(
                    SnackbarEvent.Info(
                        if (res.isSuccessful) "${stream.title}: Synced" else "${stream.title}: ${res.errorSummary}",
                    ),
                )
            } finally {
                _isBusy.value = false
            }
        }
    }

    /** Run a single sync [stream] using saved webhook credentials. */
    fun runSingleStreamSync(stream: SyncStream) {
        viewModelScope.launch(Dispatchers.IO) {
            _isBusy.value = true
            try {
                val res = when (stream) {
                    SyncStream.WEIGHTS_PULL -> repository.syncSheetWeightsPull()
                    SyncStream.STEPS -> repository.syncStepsStream()
                    SyncStream.WORKOUTS -> repository.syncWorkoutsStream()
                    SyncStream.BODY_SLEEP -> {
                        repository.captureAutomaticSleepIfPermitted()
                        repository.syncBodyAndSleepStream()
                    }
                }
                _snackbarChannel.send(
                    SnackbarEvent.Info(
                        if (res.isSuccessful) "${stream.title}: Synced" else "${stream.title}: ${res.errorSummary}",
                    ),
                )
            } finally {
                _isBusy.value = false
            }
        }
    }

    /** Import a `.fitnotes` SQLite backup from [uri]. */
    fun importFitNotesSqlite(uri: Uri) {
        viewModelScope.launch(Dispatchers.IO) {
            _isBusy.value = true
            try {
                runCatching { repository.importFitNotesSqliteUri(uri) }
                    .onSuccess { s ->
                        val setsTxt = NumberFormatters.pluralize(s.setsImported, "set")
                        val bodyTxt = NumberFormatters.pluralize(s.bodyDaysImported, "body day")
                        val tmplTxt = NumberFormatters.pluralize(s.templatesImported, "template")
                        _snackbarChannel.send(
                            SnackbarEvent.Info(
                                "Imported $setsTxt (${s.setsSkippedDuplicate} skipped), $bodyTxt, $tmplTxt",
                            ),
                        )
                    }
                    .onFailure { err ->
                        _snackbarChannel.send(SnackbarEvent.Info("FitNotes DB import failed: ${err.message}"))
                    }
            } finally {
                _isBusy.value = false
            }
        }
    }

    /** Import a CSV dataset opened from [openInput]. */
    fun importCsvStream(openInput: () -> InputStream?, forcedKind: CsvFormatKind? = null) {
        viewModelScope.launch(Dispatchers.IO) {
            _isBusy.value = true
            try {
                runCatching {
                    val text = openInput()?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }
                        ?: error("Could not open selected CSV file.")
                    repository.importCsv(text, forcedKind)
                }.onSuccess { s ->
                    val rowTxt = NumberFormatters.pluralize(s.rowsImported, "row")
                    val skipTxt = NumberFormatters.pluralize(s.rowsSkipped, "duplicate")
                    _snackbarChannel.send(
                        SnackbarEvent.Info("${s.format.displayName}: imported $rowTxt, skipped $skipTxt"),
                    )
                }.onFailure { err ->
                    _snackbarChannel.send(SnackbarEvent.Info("CSV import failed: ${err.message}"))
                }
            } finally {
                _isBusy.value = false
            }
        }
    }

    /** Export [kind] as RFC-4180 CSV into [openOutput]. */
    fun exportCsvToStream(kind: CsvFormatKind, openOutput: () -> OutputStream?) {
        viewModelScope.launch(Dispatchers.IO) {
            _isBusy.value = true
            try {
                runCatching {
                    val csv = repository.exportCsv(kind)
                    openOutput()?.bufferedWriter(Charsets.UTF_8)?.use { it.write(csv) }
                        ?: error("Could not write to selected destination.")
                }.onSuccess {
                    _snackbarChannel.send(SnackbarEvent.Info("Exported ${kind.displayName}"))
                }.onFailure { err ->
                    _snackbarChannel.send(SnackbarEvent.Info("Export failed: ${err.message}"))
                }
            } finally {
                _isBusy.value = false
            }
        }
    }

    /** Export a Full ZIP Backup bundle into [openOutput]. */
    fun exportFullZip(openOutput: () -> OutputStream?) {
        viewModelScope.launch(Dispatchers.IO) {
            _isBusy.value = true
            try {
                runCatching {
                    val out = openOutput() ?: error("Could not open output file.")
                    repository.exportFullZipBackup(out)
                }.onSuccess {
                    _snackbarChannel.send(SnackbarEvent.Info("Full ZIP backup exported"))
                }.onFailure { err ->
                    _snackbarChannel.send(SnackbarEvent.Info("ZIP backup failed: ${err.message}"))
                }
            } finally {
                _isBusy.value = false
            }
        }
    }

    /** Restore a Full ZIP Backup bundle opened from [openInput]. */
    fun restoreFullZip(openInput: () -> InputStream?) {
        viewModelScope.launch(Dispatchers.IO) {
            _isBusy.value = true
            try {
                runCatching {
                    val input = openInput() ?: error("Could not open selected ZIP file.")
                    repository.restoreFullZipBackup(input)
                }.onSuccess { s ->
                    val dsTxt = NumberFormatters.pluralize(s.filesProcessed, "dataset")
                    val recTxt = NumberFormatters.pluralize(s.totalRowsImported, "record")
                    _snackbarChannel.send(SnackbarEvent.Info("Restored $dsTxt ($recTxt)"))
                }.onFailure { err ->
                    _snackbarChannel.send(SnackbarEvent.Info("ZIP restore failed: ${err.message}"))
                }
            } finally {
                _isBusy.value = false
            }
        }
    }

    /** Export a consistent raw SQLite `.db` snapshot into [openOutput]. */
    fun exportRawDb(openOutput: () -> OutputStream?) {
        viewModelScope.launch(Dispatchers.IO) {
            _isBusy.value = true
            try {
                runCatching {
                    val out = openOutput() ?: error("Could not open output file.")
                    repository.exportRawSqliteDatabase(out)
                }.onSuccess {
                    _snackbarChannel.send(SnackbarEvent.Info("Raw SQLite .db exported"))
                }.onFailure { err ->
                    _snackbarChannel.send(SnackbarEvent.Info("DB export failed: ${err.message}"))
                }
            } finally {
                _isBusy.value = false
            }
        }
    }
}
