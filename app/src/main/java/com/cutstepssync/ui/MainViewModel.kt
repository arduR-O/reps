package com.cutstepssync.ui

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.cutstepssync.BackgroundSyncWorker
import com.cutstepssync.HealthConnectReader
import com.cutstepssync.HealthConnectStatus
import com.cutstepssync.PersistedSyncState
import com.cutstepssync.SdkAvailability
import com.cutstepssync.StepsSyncCoordinator
import com.cutstepssync.SyncPreferences
import com.cutstepssync.data.CsvImportSummary
import com.cutstepssync.data.UniversalImportSummary
import com.cutstepssync.data.WorkoutRepository
import com.cutstepssync.data.db.BodyMetricEntity
import com.cutstepssync.data.db.ExerciseEntity
import com.cutstepssync.data.db.ExerciseType
import com.cutstepssync.data.db.TemplateEntity
import com.cutstepssync.data.db.TemplateExerciseEntity
import com.cutstepssync.data.db.TemplateWithExercises
import com.cutstepssync.data.db.WorkoutSetEntity
import com.cutstepssync.data.db.WorkoutSetWithExercise
import com.cutstepssync.data.fitnotes.SqliteImportSummary
import com.cutstepssync.data.sleep.AndroidSleepDataSource
import com.cutstepssync.data.sync.HealthConnectWriter
import com.cutstepssync.data.sync.WriteBackPermissionStatus
import com.cutstepssync.notifications.WorkoutLiveNotification
import com.cutstepssync.widget.RepsCutStatusWidgetProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.time.LocalDate

enum class TemplateLoadMode {
    APPEND,
    REPLACE,
}

data class QueuedExerciseSlot(
    val exerciseId: Long,
    val targetSets: Int? = null,
    val targetReps: Int? = null,
    val targetRepsMax: Int? = null,
    val supersetGroup: Int? = null,
) {
    val normalizedMaxReps: Int?
        get() = if (targetReps != null) targetRepsMax?.takeIf { it > targetReps } else null

    fun formatSupersetLabel(): String? = when (supersetGroup) {
        1 -> "SS A"
        2 -> "SS B"
        3 -> "SS C"
        else -> null
    }

    fun formatRepRange(): String? {
        val min = targetReps ?: return null
        val max = normalizedMaxReps
        return if (max != null) "$min–$max" else "$min"
    }

    fun formatTargetScheme(exerciseType: ExerciseType = ExerciseType.WEIGHT_REPS): String? {
        val sets = targetSets ?: return null
        if (exerciseType == ExerciseType.TIME || exerciseType == ExerciseType.DISTANCE_TIME) {
            return if (sets == 1) "1 set" else "$sets sets"
        }
        val reps = formatRepRange() ?: return "$sets sets"
        return "$sets × $reps"
    }
}

data class QueueMutationResult(
    val queue: List<QueuedExerciseSlot>,
    val activeExerciseId: Long?,
)

/**
 * Pure, unit-testable day-queue mutations covering template append/replace, in-place exercise
 * replacement, queue reordering, and unlogged queue clearing while never dropping logged sets.
 */
object DayQueueLogic {
    fun materializeQueue(
        queuedSlots: List<QueuedExerciseSlot>,
        loggedExerciseOrder: List<Long>,
    ): List<QueuedExerciseSlot> {
        val result = mutableListOf<QueuedExerciseSlot>()
        val seen = mutableSetOf<Long>()
        queuedSlots.forEach { slot ->
            if (seen.add(slot.exerciseId)) result.add(slot)
        }
        loggedExerciseOrder.forEach { exId ->
            if (seen.add(exId)) result.add(QueuedExerciseSlot(exId))
        }
        return result
    }

    fun applyTemplate(
        queuedSlots: List<QueuedExerciseSlot>,
        loggedExerciseOrder: List<Long>,
        templateSlots: List<QueuedExerciseSlot>,
        mode: TemplateLoadMode,
    ): QueueMutationResult {
        if (templateSlots.isEmpty()) {
            val existing = materializeQueue(queuedSlots, loggedExerciseOrder)
            return QueueMutationResult(existing, existing.firstOrNull()?.exerciseId)
        }
        val loggedSet = loggedExerciseOrder.toSet()
        val templateById = templateSlots.associateBy { it.exerciseId }
        val materialized = materializeQueue(queuedSlots, loggedExerciseOrder)

        return when (mode) {
            TemplateLoadMode.APPEND -> {
                val updatedExisting = materialized.map { slot ->
                    val tplSlot = templateById[slot.exerciseId]
                    val shouldAdoptTargets = tplSlot != null && (
                        (slot.targetSets == null && slot.targetReps == null) ||
                            (slot.targetRepsMax == null && tplSlot.targetRepsMax != null) ||
                            (slot.supersetGroup == null && tplSlot.supersetGroup != null)
                        )
                    if (shouldAdoptTargets) tplSlot!! else slot
                }
                val existingIds = updatedExisting.map { it.exerciseId }.toSet()
                val added = templateSlots.filter { it.exerciseId !in existingIds }
                val merged = updatedExisting + added
                val active = added.firstOrNull()?.exerciseId ?: templateSlots.first().exerciseId
                QueueMutationResult(merged, active)
            }
            TemplateLoadMode.REPLACE -> {
                val preservedLogged = materialized
                    .filter { it.exerciseId in loggedSet }
                    .map { slot -> templateById[slot.exerciseId] ?: slot }
                val preservedIds = preservedLogged.map { it.exerciseId }.toSet()
                val added = templateSlots.filter { it.exerciseId !in preservedIds }
                val merged = preservedLogged + added
                val active = added.firstOrNull()?.exerciseId
                    ?: templateSlots.first().exerciseId
                QueueMutationResult(merged, active)
            }
        }
    }

    fun replaceExercise(
        queuedSlots: List<QueuedExerciseSlot>,
        loggedExerciseOrder: List<Long>,
        oldExerciseId: Long,
        newExerciseId: Long,
        keepOldLoggedSlot: Boolean,
    ): QueueMutationResult {
        val materialized = materializeQueue(queuedSlots, loggedExerciseOrder)
        if (oldExerciseId == newExerciseId) {
            return QueueMutationResult(materialized, newExerciseId)
        }
        val oldIndex = materialized.indexOfFirst { it.exerciseId == oldExerciseId }
        if (oldIndex < 0) {
            val merged = if (materialized.any { it.exerciseId == newExerciseId }) {
                materialized
            } else {
                materialized + QueuedExerciseSlot(newExerciseId)
            }
            return QueueMutationResult(merged, newExerciseId)
        }
        val oldSlot = materialized[oldIndex]
        val replacementSlot = oldSlot.copy(exerciseId = newExerciseId)

        val result = mutableListOf<QueuedExerciseSlot>()
        materialized.forEachIndexed { idx, slot ->
            when {
                idx == oldIndex -> {
                    if (keepOldLoggedSlot) {
                        result.add(slot)
                        result.add(replacementSlot)
                    } else {
                        result.add(replacementSlot)
                    }
                }
                slot.exerciseId == newExerciseId -> {
                    // Avoid duplicate slot when replacing with an exercise already queued elsewhere
                }
                else -> result.add(slot)
            }
        }
        return QueueMutationResult(result, newExerciseId)
    }

    fun reorder(
        queuedSlots: List<QueuedExerciseSlot>,
        loggedExerciseOrder: List<Long>,
        fromIndex: Int,
        toIndex: Int,
        currentActiveId: Long?,
    ): QueueMutationResult {
        val materialized = materializeQueue(queuedSlots, loggedExerciseOrder).toMutableList()
        if (fromIndex !in materialized.indices || toIndex !in materialized.indices || fromIndex == toIndex) {
            return QueueMutationResult(materialized, currentActiveId ?: materialized.firstOrNull()?.exerciseId)
        }
        val moved = materialized.removeAt(fromIndex)
        materialized.add(toIndex, moved)
        return QueueMutationResult(materialized, currentActiveId ?: materialized.firstOrNull()?.exerciseId)
    }

    fun reorderByIds(
        queuedSlots: List<QueuedExerciseSlot>,
        loggedExerciseOrder: List<Long>,
        fromExerciseId: Long,
        toExerciseId: Long,
        currentActiveId: Long?,
    ): QueueMutationResult {
        val materialized = materializeQueue(queuedSlots, loggedExerciseOrder)
        val fromIdx = materialized.indexOfFirst { it.exerciseId == fromExerciseId }
        val toIdx = materialized.indexOfFirst { it.exerciseId == toExerciseId }
        return reorder(queuedSlots, loggedExerciseOrder, fromIdx, toIdx, currentActiveId)
    }

    fun clearUnlogged(
        queuedSlots: List<QueuedExerciseSlot>,
        loggedExerciseOrder: List<Long>,
        currentActiveId: Long?,
    ): QueueMutationResult {
        val loggedSet = loggedExerciseOrder.toSet()
        val kept = materializeQueue(queuedSlots, loggedExerciseOrder).filter { it.exerciseId in loggedSet }
        val active = if (currentActiveId != null && kept.any { it.exerciseId == currentActiveId }) {
            currentActiveId
        } else {
            kept.firstOrNull()?.exerciseId
        }
        return QueueMutationResult(kept, active)
    }
}

data class AppUiState(
    val today: LocalDate = LocalDate.now(),
    val selectedDate: LocalDate = LocalDate.now(),
    val queuedExercisesByDate: Map<String, List<QueuedExerciseSlot>> = emptyMap(),
    val activeExerciseIdByDate: Map<String, Long> = emptyMap(),
    val activeTemplateNameByDate: Map<String, String> = emptyMap(),
    val sessionModeByDate: Map<String, Boolean> = emptyMap(),
    val hcStatus: HealthConnectStatus? = null,
    val hcWriteStatus: WriteBackPermissionStatus = WriteBackPermissionStatus(false, false),
    val hasUsageAccess: Boolean = false,
    val persistedSyncState: PersistedSyncState? = null,
    val todaySteps: Long? = null,
    val yesterdaySteps: Long? = null,
    val todayStepsDate: String = LocalDate.now().toString(),
    val yesterdayStepsDate: String = LocalDate.now().minusDays(1).toString(),
    val isSyncingSteps: Boolean = false,
    val isSyncingWorkouts: Boolean = false,
    val isLoggingSet: Boolean = false,
    val isSavingBody: Boolean = false,
    val isImportingBackup: Boolean = false,
    val csvImportSummary: CsvImportSummary? = null,
    val sqliteImportSummary: SqliteImportSummary? = null,
    val universalImportSummary: UniversalImportSummary? = null,
    val pendingBannerMessage: String? = null,
)

data class IndexedWorkoutSets(
    val byDate: Map<String, List<WorkoutSetWithExercise>> = emptyMap(),
    val byExerciseId: Map<Long, List<WorkoutSetEntity>> = emptyMap(),
)

class MainViewModel(application: Application) : AndroidViewModel(application) {
    private val repository = WorkoutRepository(application)
    private val healthConnectReader = HealthConnectReader(application)
    private val healthConnectWriter = HealthConnectWriter(application)
    private val sleepDataSource = AndroidSleepDataSource(application)
    private val syncPreferences = SyncPreferences(application)
    private val stepsCoordinator = StepsSyncCoordinator.create(application)
    private val queuePrefs = application.getSharedPreferences("reps_day_queue_state", android.content.Context.MODE_PRIVATE)

    val exercises: StateFlow<List<ExerciseEntity>> = repository.observeExercises()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val allExercises: StateFlow<List<ExerciseEntity>> = repository.observeAllExercises()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val allSets: StateFlow<List<WorkoutSetWithExercise>> = repository.observeAllSetsWithExercise()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val indexedSets: StateFlow<IndexedWorkoutSets?> = allSets
        .map { sets ->
            IndexedWorkoutSets(
                byDate = sets.groupBy { it.set.date },
                byExerciseId = sets.groupBy { it.exercise.id }.mapValues { (_, items) -> items.map { it.set } },
            )
        }
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    val templates: StateFlow<List<TemplateWithExercises>> = repository.observeTemplates()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val bodyMetrics: StateFlow<List<BodyMetricEntity>> = repository.observeBodyMetrics()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private val _uiState = MutableStateFlow(AppUiState())
    val uiState: StateFlow<AppUiState> = _uiState.asStateFlow()
    @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
    private val queuePersistDispatcher = Dispatchers.IO.limitedParallelism(1)
    private var weatherJob: kotlinx.coroutines.Job? = null
    private var liveNotifJob: kotlinx.coroutines.Job? = null
    private var isPullingBody = false

    private var refreshJob: Job? = null
    private var refreshPending: Boolean = false
    private var autoSleepJob: Job? = null
    private var pendingAutoSleepDate: LocalDate? = null
    private var pendingForceRecalcAutoSleep: Boolean = false

    init {
        restorePersistedDayQueues()
        viewModelScope.launch {
            syncPreferences.observe()
                .distinctUntilChanged()
                .flowOn(Dispatchers.IO)
                .collect { saved ->
                    _uiState.update { it.copy(persistedSyncState = saved) }
                }
        }
        refreshHealthAndSyncStatus()
    }

    private fun restorePersistedDayQueues() {
        val raw = queuePrefs.getString("state_json", null) ?: return
        runCatching {
            val root = org.json.JSONObject(raw)
            val cutoff = LocalDate.now().minusDays(14).toString()
            val queues = mutableMapOf<String, List<QueuedExerciseSlot>>()
            root.optJSONObject("queues")?.let { obj ->
                val keys = obj.keys()
                while (keys.hasNext()) {
                    val dateKey = keys.next()
                    if (dateKey < cutoff) continue
                    val arr = obj.optJSONArray(dateKey) ?: continue
                    val list = mutableListOf<QueuedExerciseSlot>()
                    for (i in 0 until arr.length()) {
                        val item = arr.optJSONObject(i) ?: continue
                        val exId = item.optLong("id", -1L)
                        if (exId <= 0L) continue
                        val sets = if (item.has("s") && !item.isNull("s")) item.optInt("s") else null
                        val reps = if (item.has("r") && !item.isNull("r")) item.optInt("r") else null
                        val maxR = if (item.has("m") && !item.isNull("m")) item.optInt("m") else null
                        val ss = if (item.has("ss") && !item.isNull("ss")) item.optInt("ss") else null
                        list.add(QueuedExerciseSlot(exId, sets, reps, maxR, ss))
                    }
                    if (list.isNotEmpty()) queues[dateKey] = list
                }
            }
            val actives = mutableMapOf<String, Long>()
            root.optJSONObject("actives")?.let { obj ->
                val keys = obj.keys()
                while (keys.hasNext()) {
                    val dateKey = keys.next()
                    if (dateKey < cutoff) continue
                    val id = obj.optLong(dateKey, -1L)
                    if (id > 0L) actives[dateKey] = id
                }
            }
            val templateNames = mutableMapOf<String, String>()
            root.optJSONObject("templates")?.let { obj ->
                val keys = obj.keys()
                while (keys.hasNext()) {
                    val dateKey = keys.next()
                    if (dateKey < cutoff) continue
                    val tName = obj.optString(dateKey, "")
                    if (tName.isNotBlank()) templateNames[dateKey] = tName
                }
            }
            val savedDate = root.optString("selected_date", "")
                .takeIf { it.isNotBlank() }
                ?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
                ?.takeIf { !it.isBefore(LocalDate.now().minusDays(30)) && !it.isAfter(LocalDate.now().plusDays(7)) }
            if (queues.isNotEmpty() || actives.isNotEmpty() || templateNames.isNotEmpty() || savedDate != null) {
                _uiState.update {
                    it.copy(
                        selectedDate = savedDate ?: it.selectedDate,
                        queuedExercisesByDate = queues,
                        activeExerciseIdByDate = actives,
                        activeTemplateNameByDate = templateNames,
                    )
                }
            }
        }
    }

    private fun persistDayQueues() {
        val snapshot = _uiState.value
        val cutoff = snapshot.today.minusDays(14).toString()
        val queuesCopy = snapshot.queuedExercisesByDate.filterKeys { it >= cutoff }
        val activesCopy = snapshot.activeExerciseIdByDate.filterKeys { it >= cutoff }
        val templatesCopy = snapshot.activeTemplateNameByDate.filterKeys { it >= cutoff }
        viewModelScope.launch(queuePersistDispatcher) {
            runCatching {
                val root = org.json.JSONObject()
                val queuesObj = org.json.JSONObject()
                queuesCopy.forEach { (dateKey, slots) ->
                    val arr = org.json.JSONArray()
                    slots.forEach { slot ->
                        val item = org.json.JSONObject().put("id", slot.exerciseId)
                        slot.targetSets?.let { item.put("s", it) }
                        slot.targetReps?.let { item.put("r", it) }
                        slot.normalizedMaxReps?.let { item.put("m", it) }
                        slot.supersetGroup?.let { item.put("ss", it) }
                        arr.put(item)
                    }
                    queuesObj.put(dateKey, arr)
                }
                val activesObj = org.json.JSONObject()
                activesCopy.forEach { (k, v) -> activesObj.put(k, v) }
                val templatesObj = org.json.JSONObject()
                templatesCopy.forEach { (k, v) -> templatesObj.put(k, v) }
                root.put("queues", queuesObj)
                root.put("actives", activesObj)
                root.put("templates", templatesObj)
                root.put("selected_date", snapshot.selectedDate.toString())
                queuePrefs.edit().putString("state_json", root.toString()).apply()
            }
        }
    }

    fun showBannerMessage(message: String) {
        postMessage(message)
    }

    fun selectDate(date: LocalDate) {
        _uiState.update { it.copy(selectedDate = date) }
        persistDayQueues()
    }

    fun setSessionModeForDate(date: LocalDate, inSession: Boolean) {
        val dateKey = date.toString()
        _uiState.update { state ->
            state.copy(sessionModeByDate = state.sessionModeByDate + (dateKey to inSession))
        }
    }

    fun selectExerciseForDate(date: LocalDate, exerciseId: Long) {
        val dateKey = date.toString()
        _uiState.update { state ->
            state.copy(
                activeExerciseIdByDate = state.activeExerciseIdByDate + (dateKey to exerciseId),
            )
        }
        persistDayQueues()
        if (date == _uiState.value.today && _uiState.value.persistedSyncState?.liveWorkoutNotificationEnabled == true) {
            val lastSet = allSets.value.lastOrNull { it.set.date == dateKey && it.exercise.id == exerciseId }?.set
            refreshLiveWorkoutNotification(
                date = date,
                exerciseId = exerciseId,
                lastWeightKg = lastSet?.weightKg,
                lastReps = lastSet?.reps,
                justHitPr = false,
            )
        }
    }

    fun addExerciseToDateQueue(date: LocalDate, exercise: ExerciseEntity) {
        val dateKey = date.toString()
        _uiState.update { state ->
            val current = state.queuedExercisesByDate[dateKey].orEmpty()
            val updated = if (current.any { it.exerciseId == exercise.id }) {
                current
            } else {
                current + QueuedExerciseSlot(exercise.id)
            }
            state.copy(
                queuedExercisesByDate = state.queuedExercisesByDate + (dateKey to updated),
                activeExerciseIdByDate = state.activeExerciseIdByDate + (dateKey to exercise.id),
                sessionModeByDate = state.sessionModeByDate + (dateKey to true),
            )
        }
        persistDayQueues()
    }

    fun removeExerciseFromDateQueue(date: LocalDate, exerciseId: Long): Pair<QueuedExerciseSlot, Int>? {
        val dateKey = date.toString()
        val current = _uiState.value.queuedExercisesByDate[dateKey].orEmpty()
        val removedIdx = current.indexOfFirst { it.exerciseId == exerciseId }
        val removedSlot = current.getOrNull(removedIdx)
        _uiState.update { state ->
            val slots = state.queuedExercisesByDate[dateKey].orEmpty()
            val remaining = slots.filterNot { it.exerciseId == exerciseId }
            val nextActive = if (state.activeExerciseIdByDate[dateKey] == exerciseId) {
                remaining.getOrNull(removedIdx.coerceAtLeast(0))?.exerciseId
                    ?: remaining.lastOrNull()?.exerciseId
            } else {
                state.activeExerciseIdByDate[dateKey]
            }
            state.copy(
                queuedExercisesByDate = state.queuedExercisesByDate + (dateKey to remaining),
                activeExerciseIdByDate = if (nextActive != null) {
                    state.activeExerciseIdByDate + (dateKey to nextActive)
                } else {
                    state.activeExerciseIdByDate - dateKey
                },
            )
        }
        persistDayQueues()
        return if (removedSlot != null && removedIdx >= 0) removedSlot to removedIdx else null
    }

    fun restoreExerciseToDateQueue(date: LocalDate, slot: QueuedExerciseSlot, index: Int) {
        val dateKey = date.toString()
        _uiState.update { state ->
            val current = state.queuedExercisesByDate[dateKey].orEmpty()
            if (current.any { it.exerciseId == slot.exerciseId }) {
                return@update state.copy(
                    activeExerciseIdByDate = state.activeExerciseIdByDate + (dateKey to slot.exerciseId),
                )
            }
            val mutable = current.toMutableList()
            val safeIdx = index.coerceIn(0, mutable.size)
            mutable.add(safeIdx, slot)
            state.copy(
                queuedExercisesByDate = state.queuedExercisesByDate + (dateKey to mutable),
                activeExerciseIdByDate = state.activeExerciseIdByDate + (dateKey to slot.exerciseId),
            )
        }
        persistDayQueues()
    }

    fun createAndAddExercise(
        date: LocalDate,
        name: String,
        category: String,
        type: ExerciseType,
        onCreated: (ExerciseEntity) -> Unit = {},
    ) {
        viewModelScope.launch {
            runCatching {
                repository.createExercise(name = name, category = category, type = type)
            }.onSuccess { created ->
                addExerciseToDateQueue(date, created)
                onCreated(created)
            }.onFailure { err ->
                postMessage(err.message ?: "Could not create exercise.")
            }
        }
    }

    fun createExerciseOnly(
        name: String,
        category: String,
        type: ExerciseType,
        onCreated: (ExerciseEntity) -> Unit,
    ) {
        viewModelScope.launch {
            runCatching {
                repository.createExercise(name = name, category = category, type = type)
            }.onSuccess(onCreated)
                .onFailure { err -> postMessage(err.message ?: "Could not create exercise.") }
        }
    }

    fun updateExerciseNotes(exerciseId: Long, notes: String) {
        viewModelScope.launch {
            runCatching { repository.updateExerciseNotes(exerciseId, notes) }
                .onSuccess { postMessage("Exercise note saved.") }
                .onFailure { err -> postMessage(err.message ?: "Could not save exercise note.") }
        }
    }

    fun updateExercise(
        exerciseId: Long,
        name: String,
        category: String,
        type: ExerciseType,
        notes: String? = null,
    ) {
        viewModelScope.launch {
            runCatching { repository.updateExercise(exerciseId, name, category, type, notes) }
                .onSuccess { updated -> postMessage("Updated ${updated.name}") }
                .onFailure { err -> postMessage(err.message ?: "Could not update exercise.") }
        }
    }

    fun setExerciseArchived(exerciseId: Long, archived: Boolean) {
        viewModelScope.launch {
            runCatching { repository.setExerciseArchived(exerciseId, archived) }
                .onSuccess { updated ->
                    if (updated != null) {
                        postMessage(if (archived) "Archived ${updated.name}" else "Restored ${updated.name}")
                    }
                }
                .onFailure { err -> postMessage(err.message ?: "Could not update exercise.") }
        }
    }

    fun deleteUnusedExercise(exerciseId: Long) {
        viewModelScope.launch {
            runCatching { repository.deleteUnusedExercise(exerciseId) }
                .onSuccess { deleted -> postMessage("Deleted ${deleted.name}") }
                .onFailure { err -> postMessage(err.message ?: "Could not delete exercise.") }
        }
    }

    fun removeExerciseWithSetsUndoable(
        date: LocalDate,
        exerciseId: Long,
        onRemoved: (slot: QueuedExerciseSlot?, originalIndex: Int, deletedSets: List<WorkoutSetEntity>) -> Unit,
    ) {
        val dateKey = date.toString()
        val removedQueue = removeExerciseFromDateQueue(date, exerciseId)
        viewModelScope.launch {
            runCatching { repository.deleteSetsForDateAndExercise(dateKey, exerciseId) }
                .onSuccess { deletedSets ->
                    if (deletedSets.isNotEmpty()) {
                        BackgroundSyncWorker.enqueueWorkoutSync(getApplication(), delaySeconds = 45L)
                    }
                    if (date == _uiState.value.today) {
                        refreshLiveWorkoutNotificationForToday(preferredExerciseId = null)
                        RepsCutStatusWidgetProvider.requestUpdate(getApplication())
                    }
                    onRemoved(removedQueue?.first, removedQueue?.second ?: 0, deletedSets)
                }
                .onFailure { err ->
                    if (removedQueue != null) {
                        restoreExerciseToDateQueue(date, removedQueue.first, removedQueue.second)
                    }
                    postMessage(err.message ?: "Could not remove exercise.")
                }
        }
    }

    fun restoreExerciseWithSets(
        date: LocalDate,
        slot: QueuedExerciseSlot?,
        originalIndex: Int,
        deletedSets: List<WorkoutSetEntity>,
    ) {
        if (slot != null) {
            restoreExerciseToDateQueue(date, slot, originalIndex)
        }
        if (deletedSets.isNotEmpty()) {
            viewModelScope.launch {
                runCatching { repository.restoreSets(deletedSets) }
                    .onSuccess {
                        BackgroundSyncWorker.enqueueWorkoutSync(getApplication(), delaySeconds = 45L)
                        if (date == _uiState.value.today) {
                            refreshLiveWorkoutNotificationForToday(preferredExerciseId = slot?.exerciseId)
                            RepsCutStatusWidgetProvider.requestUpdate(getApplication())
                        }
                    }
                    .onFailure { err -> postMessage(err.message ?: "Could not restore sets.") }
            }
        } else if (date == _uiState.value.today) {
            refreshLiveWorkoutNotificationForToday(preferredExerciseId = slot?.exerciseId)
        }
    }

    fun applyTemplateToDate(
        date: LocalDate,
        template: TemplateWithExercises,
        mode: TemplateLoadMode = TemplateLoadMode.APPEND,
    ) {
        val dateKey = date.toString()
        val ordered = template.orderedItems
        if (ordered.isEmpty()) return
        val loggedOrder = allSets.value
            .filter { it.set.date == dateKey }
            .map { it.exercise.id }
            .distinct()
        val templateSlots = ordered.map { item ->
            QueuedExerciseSlot(
                exerciseId = item.exercise.id,
                targetSets = item.templateExercise.targetSets,
                targetReps = item.templateExercise.targetReps,
                targetRepsMax = item.templateExercise.normalizedMaxReps,
                supersetGroup = item.templateExercise.supersetGroup,
            )
        }

        _uiState.update { state ->
            val existing = state.queuedExercisesByDate[dateKey].orEmpty()
            val mutation = DayQueueLogic.applyTemplate(
                queuedSlots = existing,
                loggedExerciseOrder = loggedOrder,
                templateSlots = templateSlots,
                mode = mode,
            )
            val shouldUpdateTemplateName = mode == TemplateLoadMode.REPLACE ||
                state.activeTemplateNameByDate[dateKey] == null
            state.copy(
                queuedExercisesByDate = state.queuedExercisesByDate + (dateKey to mutation.queue),
                activeExerciseIdByDate = if (mutation.activeExerciseId != null) {
                    state.activeExerciseIdByDate + (dateKey to mutation.activeExerciseId)
                } else {
                    state.activeExerciseIdByDate - dateKey
                },
                activeTemplateNameByDate = if (shouldUpdateTemplateName) {
                    state.activeTemplateNameByDate + (dateKey to template.template.name)
                } else {
                    state.activeTemplateNameByDate
                },
                sessionModeByDate = if (state.persistedSyncState?.guidedSessionsEnabled == true) {
                    state.sessionModeByDate + (dateKey to true)
                } else {
                    state.sessionModeByDate
                },
            )
        }
        persistDayQueues()
        viewModelScope.launch {
            runCatching { repository.markTemplateUsed(template.template.id, dateKey) }
        }
        val verb = if (mode == TemplateLoadMode.REPLACE) "Switched to" else "Loaded"
        postMessage("$verb ${template.template.name}")
    }

    fun replaceExerciseInDateQueue(
        date: LocalDate,
        oldExerciseId: Long,
        newExercise: ExerciseEntity,
        moveLoggedSets: Boolean,
    ) {
        val dateKey = date.toString()
        val loggedOrder = allSets.value
            .filter { it.set.date == dateKey }
            .map { it.exercise.id }
            .distinct()
        val oldHasLoggedSets = oldExerciseId in loggedOrder
        val keepOldLoggedSlot = oldHasLoggedSets && !moveLoggedSets

        fun applyQueueUpdate() {
            _uiState.update { state ->
                val current = state.queuedExercisesByDate[dateKey].orEmpty()
                val mutation = DayQueueLogic.replaceExercise(
                    queuedSlots = current,
                    loggedExerciseOrder = loggedOrder,
                    oldExerciseId = oldExerciseId,
                    newExerciseId = newExercise.id,
                    keepOldLoggedSlot = keepOldLoggedSlot,
                )
                state.copy(
                    queuedExercisesByDate = state.queuedExercisesByDate + (dateKey to mutation.queue),
                    activeExerciseIdByDate = if (mutation.activeExerciseId != null) {
                        state.activeExerciseIdByDate + (dateKey to mutation.activeExerciseId)
                    } else {
                        state.activeExerciseIdByDate - dateKey
                    },
                )
            }
            persistDayQueues()
        }

        if (oldHasLoggedSets && moveLoggedSets) {
            viewModelScope.launch {
                runCatching {
                    repository.moveSetsToExercise(dateKey, oldExerciseId, newExercise.id)
                }.onSuccess { movedCount ->
                    applyQueueUpdate()
                    BackgroundSyncWorker.enqueueWorkoutSync(getApplication(), delaySeconds = 45L)
                    val setWord = if (movedCount == 1) "1 set" else "$movedCount sets"
                    postMessage("Moved $setWord to ${newExercise.name}")
                }.onFailure { err ->
                    postMessage(err.message ?: "Could not move sets.")
                }
            }
        } else {
            applyQueueUpdate()
            val prefix = if (keepOldLoggedSlot) "Added" else "Switched to"
            postMessage("$prefix ${newExercise.name}")
        }
    }

    fun reorderExerciseInDateQueue(date: LocalDate, fromIndex: Int, toIndex: Int) {
        val dateKey = date.toString()
        val loggedOrder = allSets.value
            .filter { it.set.date == dateKey }
            .map { it.exercise.id }
            .distinct()
        _uiState.update { state ->
            val current = state.queuedExercisesByDate[dateKey].orEmpty()
            val mutation = DayQueueLogic.reorder(
                queuedSlots = current,
                loggedExerciseOrder = loggedOrder,
                fromIndex = fromIndex,
                toIndex = toIndex,
                currentActiveId = state.activeExerciseIdByDate[dateKey],
            )
            state.copy(
                queuedExercisesByDate = state.queuedExercisesByDate + (dateKey to mutation.queue),
            )
        }
        persistDayQueues()
    }

    fun reorderExerciseInDateQueueByIds(date: LocalDate, fromExerciseId: Long, toExerciseId: Long) {
        val dateKey = date.toString()
        val loggedOrder = allSets.value
            .filter { it.set.date == dateKey }
            .map { it.exercise.id }
            .distinct()
        _uiState.update { state ->
            val current = state.queuedExercisesByDate[dateKey].orEmpty()
            val mutation = DayQueueLogic.reorderByIds(
                queuedSlots = current,
                loggedExerciseOrder = loggedOrder,
                fromExerciseId = fromExerciseId,
                toExerciseId = toExerciseId,
                currentActiveId = state.activeExerciseIdByDate[dateKey],
            )
            state.copy(
                queuedExercisesByDate = state.queuedExercisesByDate + (dateKey to mutation.queue),
            )
        }
        persistDayQueues()
    }

    fun clearUnloggedExercisesForDate(date: LocalDate) {
        val dateKey = date.toString()
        val loggedOrder = allSets.value
            .filter { it.set.date == dateKey }
            .map { it.exercise.id }
            .distinct()
        _uiState.update { state ->
            val current = state.queuedExercisesByDate[dateKey].orEmpty()
            val mutation = DayQueueLogic.clearUnlogged(
                queuedSlots = current,
                loggedExerciseOrder = loggedOrder,
                currentActiveId = state.activeExerciseIdByDate[dateKey],
            )
            state.copy(
                queuedExercisesByDate = state.queuedExercisesByDate + (dateKey to mutation.queue),
                activeExerciseIdByDate = if (mutation.activeExerciseId != null) {
                    state.activeExerciseIdByDate + (dateKey to mutation.activeExerciseId)
                } else {
                    state.activeExerciseIdByDate - dateKey
                },
                activeTemplateNameByDate = state.activeTemplateNameByDate - dateKey,
            )
        }
        persistDayQueues()
        postMessage("Cleared unlogged exercises")
    }

    fun saveTemplate(
        id: Long,
        name: String,
        accentColorHex: String,
        exercises: List<TemplateExerciseEntity>,
    ) {
        val previousName = if (id != 0L) {
            templates.value.firstOrNull { it.template.id == id }?.template?.name
        } else {
            null
        }
        viewModelScope.launch {
            runCatching {
                repository.saveTemplate(
                    id = id,
                    name = name,
                    accentColorHex = accentColorHex,
                    exercises = exercises,
                )
            }.onSuccess {
                // Propagate edited target sets / rep ranges ONLY into dates whose active template matches this template,
                // and keep activeTemplateNameByDate in sync if the template was renamed.
                val targetsByExerciseId = exercises.associateBy { it.exerciseId }
                val trimmedName = name.trim()
                _uiState.update { state ->
                    val updatedActiveNames = state.activeTemplateNameByDate.mapValues { (_, activeName) ->
                        if (previousName != null && activeName.equals(previousName, ignoreCase = true)) {
                            trimmedName
                        } else {
                            activeName
                        }
                    }
                    val matchingDates = updatedActiveNames
                        .filterValues { activeName -> activeName.equals(trimmedName, ignoreCase = true) }
                        .keys
                    val selectedDateKey = state.selectedDate.toString()
                    val updatedQueues = state.queuedExercisesByDate.mapValues { (dateKey, slots) ->
                        val shouldUpdateDate = dateKey in matchingDates || (
                            dateKey == selectedDateKey &&
                                updatedActiveNames[dateKey] == null &&
                                slots.any { it.exerciseId in targetsByExerciseId }
                            )
                        if (!shouldUpdateDate) {
                            slots
                        } else {
                            slots.map { slot ->
                                val item = targetsByExerciseId[slot.exerciseId]
                                if (item != null) {
                                    slot.copy(
                                        targetSets = item.targetSets,
                                        targetReps = item.targetReps,
                                        targetRepsMax = item.normalizedMaxReps,
                                        supersetGroup = item.supersetGroup,
                                    )
                                } else {
                                    slot
                                }
                            }
                        }
                    }
                    state.copy(
                        queuedExercisesByDate = updatedQueues,
                        activeTemplateNameByDate = updatedActiveNames,
                    )
                }
                persistDayQueues()
                postMessage("Saved template \"$trimmedName\"")
            }.onFailure { err ->
                postMessage(err.message ?: "Could not save template.")
            }
        }
    }

    fun reorderTemplates(orderedIds: List<Long>) {
        viewModelScope.launch {
            runCatching { repository.reorderTemplates(orderedIds) }
                .onFailure { err -> postMessage(err.message ?: "Could not reorder templates.") }
        }
    }

    fun duplicateTemplate(template: TemplateWithExercises) {
        viewModelScope.launch {
            runCatching { repository.duplicateTemplate(template.template.id) }
                .onSuccess { postMessage("Duplicated \"${template.template.name}\"") }
                .onFailure { err -> postMessage(err.message ?: "Could not duplicate template.") }
        }
    }

    fun saveDateAsTemplate(date: LocalDate, name: String, accentColorHex: String) {
        val dateKey = date.toString()
        val daySets = allSets.value.filter { it.set.date == dateKey }
        val queuedSlots = _uiState.value.queuedExercisesByDate[dateKey].orEmpty()
        val queuedById = queuedSlots.associateBy { it.exerciseId }
        val exById = exercises.value.associateBy { it.id }
        val orderedIds = buildList {
            queuedSlots.forEach { slot ->
                if (slot.exerciseId !in this) add(slot.exerciseId)
            }
            daySets.forEach { item ->
                if (item.exercise.id !in this) add(item.exercise.id)
            }
        }
        if (orderedIds.isEmpty()) {
            postMessage("Add at least one exercise first.")
            return
        }
        val trimmedName = name.trim()
        val matchingExisting = templates.value.firstOrNull {
            it.template.name.equals(trimmedName, ignoreCase = true)
        }
        val items = orderedIds.mapIndexed { idx, exId ->
            val setsForEx = daySets.filter { it.exercise.id == exId }
            val slot = queuedById[exId]
            val exType = exById[exId]?.type
                ?: setsForEx.firstOrNull()?.exercise?.type
                ?: ExerciseType.WEIGHT_REPS
            val usesReps = exType == ExerciseType.WEIGHT_REPS || exType == ExerciseType.BODYWEIGHT_REPS
            val loggedReps = setsForEx.mapNotNull { it.set.reps?.takeIf { r -> r > 0 } }
            val hasLogged = setsForEx.isNotEmpty()
            val targetSets = (if (hasLogged) setsForEx.size else (slot?.targetSets ?: 3)).coerceIn(1, 20)
            val targetRepsMin = if (usesReps) {
                (if (loggedReps.isNotEmpty()) loggedReps.min() else (slot?.targetReps ?: 8)).coerceIn(1, 100)
            } else {
                1
            }
            val targetRepsMax = if (usesReps) {
                if (loggedReps.isNotEmpty()) {
                    loggedReps.max().takeIf { it > targetRepsMin }?.coerceIn(1, 100)
                } else {
                    slot?.normalizedMaxReps?.takeIf { it > targetRepsMin }?.coerceIn(1, 100)
                }
            } else {
                null
            }
            TemplateExerciseEntity(
                templateId = matchingExisting?.template?.id ?: 0L,
                exerciseId = exId,
                sortOrder = idx,
                targetSets = targetSets,
                targetReps = targetRepsMin,
                targetRepsMax = targetRepsMax,
                supersetGroup = slot?.supersetGroup,
            )
        }
        // Link this date to the newly saved template and backfill its targets immediately so rep ranges display right away.
        val newSlots = items.map { item ->
            QueuedExerciseSlot(
                exerciseId = item.exerciseId,
                targetSets = item.targetSets,
                targetReps = item.targetReps,
                targetRepsMax = item.normalizedMaxReps,
                supersetGroup = item.supersetGroup,
            )
        }
        _uiState.update { state ->
            state.copy(
                queuedExercisesByDate = state.queuedExercisesByDate + (dateKey to newSlots),
                activeTemplateNameByDate = state.activeTemplateNameByDate + (dateKey to trimmedName),
            )
        }
        persistDayQueues()
        saveTemplate(
            id = matchingExisting?.template?.id ?: 0L,
            name = trimmedName,
            accentColorHex = matchingExisting?.template?.accentColorHex ?: accentColorHex,
            exercises = items,
        )
    }

    fun deleteTemplate(template: TemplateEntity) {
        viewModelScope.launch {
            runCatching { repository.deleteTemplate(template) }
                .onSuccess {
                    _uiState.update { state ->
                        val cleaned = state.activeTemplateNameByDate.filterValues { activeName ->
                            !activeName.equals(template.name, ignoreCase = true)
                        }
                        state.copy(activeTemplateNameByDate = cleaned)
                    }
                    persistDayQueues()
                    postMessage("Deleted template \"${template.name}\"")
                }
                .onFailure { err -> postMessage(err.message ?: "Could not delete template.") }
        }
    }

    fun logSet(
        date: LocalDate,
        exerciseId: Long,
        weightKg: Double?,
        reps: Int?,
        distance: Double? = null,
        distanceUnit: String? = null,
        durationSec: Int? = null,
        comment: String? = null,
        onSaved: (isPr: Boolean) -> Unit = {},
    ) {
        if (_uiState.value.isLoggingSet) return
        _uiState.update { it.copy(isLoggingSet = true) }
        val normalizedDist = distance?.takeIf { it.isFinite() && it > 0.0 }
        val normalizedDistUnit = if (normalizedDist != null) distanceUnit else null
        viewModelScope.launch {
            try {
                runCatching {
                    repository.logSet(
                        date = date.toString(),
                        exerciseId = exerciseId,
                        weightKg = weightKg,
                        reps = reps,
                        distance = normalizedDist,
                        distanceUnit = normalizedDistUnit,
                        durationSec = durationSec,
                        comment = comment,
                    )
                }.onSuccess { saved ->
                    BackgroundSyncWorker.enqueueWorkoutSync(getApplication(), delaySeconds = 45L)
                    val isPr = saved.isE1rmPr || saved.isWeightPr || saved.isRepPr
                    if (date == _uiState.value.today) {
                        refreshLiveWorkoutNotification(
                            date = date,
                            exerciseId = exerciseId,
                            lastWeightKg = saved.weightKg,
                            lastReps = saved.reps,
                            justHitPr = isPr,
                        )
                        RepsCutStatusWidgetProvider.requestUpdate(getApplication())
                    }
                    onSaved(isPr)
                }.onFailure { err ->
                    postMessage(err.message ?: "Could not save set.")
                }
            } finally {
                _uiState.update { it.copy(isLoggingSet = false) }
            }
        }
    }

    fun updateSet(set: WorkoutSetEntity) {
        val normalizedDist = set.distance?.takeIf { it.isFinite() && it > 0.0 }
        val normalized = set.copy(
            distance = normalizedDist,
            distanceUnit = if (normalizedDist != null) set.distanceUnit else null,
        )
        viewModelScope.launch {
            runCatching { repository.updateSet(normalized) }
                .onSuccess {
                    BackgroundSyncWorker.enqueueWorkoutSync(getApplication(), delaySeconds = 45L)
                    if (normalized.date == _uiState.value.today.toString()) {
                        refreshLiveWorkoutNotificationForToday(normalized.exerciseId)
                        RepsCutStatusWidgetProvider.requestUpdate(getApplication())
                    }
                }
                .onFailure { err -> postMessage(err.message ?: "Could not update set.") }
        }
    }

    fun deleteSet(set: WorkoutSetEntity) {
        viewModelScope.launch {
            runCatching { repository.deleteSet(set) }
                .onSuccess {
                    BackgroundSyncWorker.enqueueWorkoutSync(getApplication(), delaySeconds = 45L)
                    if (set.date == _uiState.value.today.toString()) {
                        refreshLiveWorkoutNotificationForToday(set.exerciseId)
                        RepsCutStatusWidgetProvider.requestUpdate(getApplication())
                    }
                }
                .onFailure { err -> postMessage(err.message ?: "Could not delete set.") }
        }
    }

    fun restoreSet(set: WorkoutSetEntity) {
        viewModelScope.launch {
            runCatching { repository.restoreSet(set) }
                .onSuccess {
                    BackgroundSyncWorker.enqueueWorkoutSync(getApplication(), delaySeconds = 45L)
                    if (set.date == _uiState.value.today.toString()) {
                        refreshLiveWorkoutNotificationForToday(set.exerciseId)
                        RepsCutStatusWidgetProvider.requestUpdate(getApplication())
                    }
                }
                .onFailure { err -> postMessage(err.message ?: "Could not restore set.") }
        }
    }

    private fun hasWebhookConfigured(): Boolean =
        _uiState.value.persistedSyncState?.webhookUrl?.isNotBlank()
            ?: syncPreferences.load().webhookUrl.isNotBlank()

    fun finishWorkoutAndSync(date: LocalDate, writeToHealthConnect: Boolean) {
        val dateKey = date.toString()
        val templateName = _uiState.value.activeTemplateNameByDate[dateKey]
        val dayExercises = allSets.value
            .filter { it.set.date == dateKey }
            .map { it.exercise.category }
            .distinct()
        val title = (templateName ?: if (dayExercises.isNotEmpty()) {
            dayExercises.take(2).joinToString(" & ") + " Training"
        } else {
            "Strength Workout"
        }).take(200)
        val notes = allSets.value
            .filter { it.set.date == dateKey }
            .groupBy { it.exercise.name }
            .entries
            .joinToString(", ") { (name, sets) -> "$name (${sets.size} sets)" }
            .take(2000)

        // On-device Health Connect write runs locally right away (never blocked by offline mode or coalescing).
        if (writeToHealthConnect) {
            viewModelScope.launch {
                runCatching {
                    repository.writeWorkoutSessionToHealthConnect(
                        date = dateKey,
                        title = title,
                        notes = notes.takeIf { it.isNotBlank() },
                    )
                }
            }
        }
        BackgroundSyncWorker.enqueueWorkoutSync(getApplication(), delaySeconds = 0L)
        if (date == _uiState.value.today) {
            WorkoutLiveNotification.dismiss(getApplication())
            RepsCutStatusWidgetProvider.requestUpdate(getApplication())
        }
        _uiState.update { state ->
            state.copy(sessionModeByDate = state.sessionModeByDate + (dateKey to false))
        }
        postMessage(
            if (hasWebhookConfigured()) "Workout saved · syncing in background" else "Workout saved locally",
        )
    }

    fun syncAllNow() {
        if (_uiState.value.isSyncingSteps || _uiState.value.isSyncingWorkouts) return
        _uiState.update { it.copy(isSyncingSteps = true, isSyncingWorkouts = true) }
        viewModelScope.launch {
            try {
                val hc = _uiState.value.hcStatus
                var anyFailed = false
                if (hc?.availability == SdkAvailability.AVAILABLE && hc.hasReadSteps) {
                    val stepsOutcome = withContext(Dispatchers.IO) {
                        stepsCoordinator.sync(isBackground = false)
                    }
                    if (!stepsOutcome.succeeded) anyFailed = true
                    _uiState.update { state ->
                        state.copy(
                            todaySteps = stepsOutcome.snapshot?.todaySteps ?: state.todaySteps,
                            yesterdaySteps = stepsOutcome.snapshot?.yesterdaySteps ?: state.yesterdaySteps,
                            todayStepsDate = stepsOutcome.snapshot?.todayDate?.toString() ?: state.todayStepsDate,
                            yesterdayStepsDate = stepsOutcome.snapshot?.yesterdayDate?.toString() ?: state.yesterdayStepsDate,
                        )
                    }
                }
                val webhookReady = hasWebhookConfigured()
                if (webhookReady) {
                    if (_uiState.value.persistedSyncState?.sheetWeightPullEnabled == true) {
                        val pullOutcome = repository.pullBodyMetricsFromSheet(daysBack = 60)
                        if (!pullOutcome.succeeded) anyFailed = true
                    }
                    val workoutsOutcome = repository.syncWorkoutsWebhook()
                    if (!workoutsOutcome.succeeded) anyFailed = true
                    val recentBodyDates = bodyMetrics.value
                        .takeLast(7)
                        .map { it.date }
                    recentBodyDates.forEach { d ->
                        val bodyOutcome = repository.syncBodyMetricByDate(d, writeWeightToHealthConnect = false)
                        if (!bodyOutcome.succeeded) anyFailed = true
                    }
                }

                val refreshed = withContext(Dispatchers.IO) { syncPreferences.load() }
                RepsCutStatusWidgetProvider.requestUpdate(getApplication())
                _uiState.update {
                    it.copy(
                        persistedSyncState = refreshed,
                        pendingBannerMessage = when {
                            !webhookReady -> "Steps refreshed locally (no webhook configured)."
                            anyFailed -> "Sync completed with errors."
                            else -> "All streams synced."
                        },
                    )
                }
            } finally {
                _uiState.update { it.copy(isSyncingSteps = false, isSyncingWorkouts = false) }
            }
        }
    }

    fun syncWorkoutsNow() {
        if (_uiState.value.isSyncingWorkouts) return
        _uiState.update { it.copy(isSyncingWorkouts = true) }
        viewModelScope.launch {
            try {
                val outcome = repository.syncWorkoutsWebhook()
                val refreshed = withContext(Dispatchers.IO) { syncPreferences.load() }
                RepsCutStatusWidgetProvider.requestUpdate(getApplication())
                _uiState.update {
                    it.copy(
                        persistedSyncState = refreshed,
                        pendingBannerMessage = outcome.message,
                    )
                }
            } finally {
                _uiState.update { it.copy(isSyncingWorkouts = false) }
            }
        }
    }

    fun saveBodyMetric(metric: BodyMetricEntity, sleepEdited: Boolean = true) {
        if (_uiState.value.isSavingBody) return
        _uiState.update { it.copy(isSavingBody = true) }
        viewModelScope.launch {
            try {
                runCatching {
                    repository.saveBodyMetricLocal(metric, sleepEdited = sleepEdited)
                }.onSuccess { saved ->
                    if (metric.weightKg != null) {
                        viewModelScope.launch {
                            runCatching { repository.writeBodyWeightToHealthConnect(saved.date) }
                        }
                    }
                    BackgroundSyncWorker.enqueueBodySync(
                        context = getApplication(),
                        date = saved.date,
                    )
                    RepsCutStatusWidgetProvider.requestUpdate(getApplication())
                    postMessage(
                        if (hasWebhookConfigured()) "Saved · syncing in background" else "Saved locally",
                    )
                }.onFailure { err ->
                    postMessage(err.message ?: "Could not save body check-in.")
                }
            } finally {
                _uiState.update { it.copy(isSavingBody = false) }
            }
        }
    }

    fun updateBodyCheckIn(
        date: String,
        weightKg: Double?,
        waistCm: Double?,
        weightTimeMinutes: Int? = null,
    ) {
        if (_uiState.value.isSavingBody) return
        _uiState.update { it.copy(isSavingBody = true) }
        val isClearingBody = weightKg == null && waistCm == null
        viewModelScope.launch {
            try {
                runCatching {
                    repository.updateBodyCheckInLocal(
                        date = date,
                        weightKg = weightKg,
                        waistCm = waistCm,
                        weightTimeMinutes = weightTimeMinutes,
                    )
                }.onSuccess { saved ->
                    if (saved != null && weightKg != null) {
                        viewModelScope.launch {
                            runCatching { repository.writeBodyWeightToHealthConnect(saved.date) }
                        }
                    }
                    BackgroundSyncWorker.enqueueBodySync(
                        context = getApplication(),
                        date = date,
                    )
                    RepsCutStatusWidgetProvider.requestUpdate(getApplication())
                    val webhookReady = hasWebhookConfigured()
                    postMessage(
                        when {
                            isClearingBody && webhookReady -> "Body entry cleared · syncing"
                            isClearingBody -> "Body entry cleared"
                            webhookReady -> "Saved · syncing in background"
                            else -> "Saved locally"
                        },
                    )
                }.onFailure { err ->
                    postMessage(err.message ?: "Could not update body entry.")
                }
            } finally {
                _uiState.update { it.copy(isSavingBody = false) }
            }
        }
    }

    fun restoreBodyMetric(date: String, previous: BodyMetricEntity?) {
        viewModelScope.launch {
            runCatching { repository.restoreBodyMetric(date, previous) }
                .onSuccess {
                    BackgroundSyncWorker.enqueueBodySync(getApplication(), date)
                    RepsCutStatusWidgetProvider.requestUpdate(getApplication())
                    postMessage("Entry restored")
                }
                .onFailure { err -> postMessage(err.message ?: "Could not restore entry.") }
        }
    }

    /** Copy a `.fitnotes` SQLite URI to cacheDir (capped at 50 MB), import atomically, and clean up. */
    fun importFitNotesSqliteFromUri(uri: Uri) {
        if (_uiState.value.isImportingBackup) return
        _uiState.update { it.copy(isImportingBackup = true) }
        viewModelScope.launch {
            var tempFile: File? = null
            try {
                val targetFile = withContext(Dispatchers.IO) {
                    val app = getApplication<Application>()
                    val created = File.createTempFile("fitnotes_import_", ".db", app.cacheDir)
                    tempFile = created
                    val maxBytes = 50L * 1024L * 1024L
                    app.contentResolver.openInputStream(uri)?.use { input ->
                        created.outputStream().use { output ->
                            val buf = ByteArray(8192)
                            var total = 0L
                            while (true) {
                                val read = input.read(buf)
                                if (read <= 0) break
                                total += read
                                require(total <= maxBytes) { "Backup file exceeds 50 MB limit." }
                                output.write(buf, 0, read)
                            }
                        }
                    } ?: error("Unable to open selected backup file.")
                    created
                }
                val summary = repository.importFitNotesSqliteFile(targetFile)
                _uiState.update { it.copy(sqliteImportSummary = summary) }
            } catch (e: Exception) {
                postMessage("FitNotes import failed: ${e.message ?: e.javaClass.simpleName}")
            } finally {
                withContext(NonCancellable + Dispatchers.IO) {
                    tempFile?.let { file ->
                        file.delete()
                        File(file.absolutePath + "-wal").delete()
                        File(file.absolutePath + "-shm").delete()
                    }
                }
                _uiState.update { it.copy(isImportingBackup = false) }
            }
        }
    }

    fun dismissSqliteImportSummary() {
        _uiState.update { it.copy(sqliteImportSummary = null) }
    }

    fun importCsvFromUri(uri: Uri) {
        runTextImport(uri, "Workouts CSV import failed") { text ->
            val summary = repository.importFitNotesCsv(text)
            _uiState.update { it.copy(csvImportSummary = summary) }
        }
    }

    fun dismissCsvImportSummary() {
        _uiState.update { it.copy(csvImportSummary = null) }
    }

    fun importSmartCsvFromUri(uri: Uri) {
        runTextImport(uri, "CSV import failed") { text ->
            val summary = repository.importSmartCsv(text)
            val refreshed = withContext(Dispatchers.IO) { syncPreferences.load() }
            _uiState.update { it.copy(universalImportSummary = summary, persistedSyncState = refreshed) }
        }
    }

    fun importTemplatesCsvFromUri(uri: Uri) {
        runTextImport(uri, "Templates CSV import failed") { text ->
            val summary = repository.importTemplatesCsv(text).toUniversalSummary()
            _uiState.update { it.copy(universalImportSummary = summary) }
        }
    }

    fun importExercisesCsvFromUri(uri: Uri) {
        runTextImport(uri, "Exercises CSV import failed") { text ->
            val summary = repository.importExercisesCsv(text).toUniversalSummary()
            _uiState.update { it.copy(universalImportSummary = summary) }
        }
    }

    fun importBodyMetricsCsvFromUri(uri: Uri) {
        runTextImport(uri, "Body & Sleep CSV import failed") { text ->
            val summary = repository.importBodyMetricsCsv(text).toUniversalSummary()
            _uiState.update { it.copy(universalImportSummary = summary) }
        }
    }

    fun importAppConfigCsvFromUri(uri: Uri) {
        runTextImport(uri, "App Config CSV import failed") { text ->
            val summary = repository.importAppConfigCsv(text).toUniversalSummary()
            val refreshed = withContext(Dispatchers.IO) { syncPreferences.load() }
            _uiState.update { it.copy(universalImportSummary = summary, persistedSyncState = refreshed) }
        }
    }

    fun importAllCsvZipFromUri(uri: Uri) {
        if (_uiState.value.isImportingBackup) return
        _uiState.update { it.copy(isImportingBackup = true) }
        viewModelScope.launch {
            try {
                val summary = withContext(Dispatchers.IO) {
                    getApplication<Application>().contentResolver
                        .openInputStream(uri)
                        ?.use { input -> repository.importAllCsvZip(input) }
                        ?: error("Unable to open selected ZIP archive.")
                }
                val refreshed = withContext(Dispatchers.IO) { syncPreferences.load() }
                RepsCutStatusWidgetProvider.requestUpdate(getApplication())
                _uiState.update { it.copy(universalImportSummary = summary, persistedSyncState = refreshed) }
            } catch (e: Exception) {
                postMessage("ZIP restore failed: ${e.message ?: e.javaClass.simpleName}")
            } finally {
                _uiState.update { it.copy(isImportingBackup = false) }
            }
        }
    }

    fun dismissUniversalImportSummary() {
        _uiState.update { it.copy(universalImportSummary = null) }
    }

    private fun runTextImport(
        uri: Uri,
        errorPrefix: String,
        block: suspend (String) -> Unit,
    ) {
        if (_uiState.value.isImportingBackup) return
        _uiState.update { it.copy(isImportingBackup = true) }
        viewModelScope.launch {
            try {
                val csvText = withContext(Dispatchers.IO) {
                    val stream = getApplication<Application>().contentResolver
                        .openInputStream(uri)
                        ?: error("Unable to open selected CSV file.")
                    stream.use { input ->
                        val maxBytes = 10 * 1024 * 1024
                        val buffer = ByteArray(8192)
                        val out = java.io.ByteArrayOutputStream()
                        var total = 0
                        while (true) {
                            val read = input.read(buffer)
                            if (read <= 0) break
                            total += read
                            require(total <= maxBytes) { "CSV file exceeds 10 MB limit." }
                            out.write(buffer, 0, read)
                        }
                        out.toString(Charsets.UTF_8.name())
                    }
                }
                block(csvText)
            } catch (e: Exception) {
                postMessage("$errorPrefix: ${e.message ?: e.javaClass.simpleName}")
            } finally {
                _uiState.update { it.copy(isImportingBackup = false) }
            }
        }
    }

    fun exportCsvToUri(uri: Uri) = runTextExport(uri, "Exported FitNotes CSV.", "CSV export failed") {
        repository.exportFitNotesCsv()
    }

    fun exportTemplatesCsvToUri(uri: Uri) = runTextExport(uri, "Exported Templates CSV.", "Templates export failed") {
        repository.exportTemplatesCsv()
    }

    fun exportExercisesCsvToUri(uri: Uri) = runTextExport(uri, "Exported Exercises CSV.", "Exercises export failed") {
        repository.exportExercisesCsv()
    }

    fun exportBodyMetricsCsvToUri(uri: Uri) = runTextExport(uri, "Exported Body & Sleep CSV.", "Body export failed") {
        repository.exportBodyMetricsCsv()
    }

    fun exportFitNotesBodyTrackerCsvToUri(uri: Uri) =
        runTextExport(uri, "Exported FitNotes BodyTracker CSV.", "FitNotes Body export failed") {
            repository.exportFitNotesBodyTrackerCsv()
        }

    fun exportAppConfigCsvToUri(uri: Uri) = runTextExport(uri, "Exported App Config CSV.", "Config export failed") {
        repository.exportAppConfigCsv()
    }

    private fun runTextExport(
        uri: Uri,
        successMessage: String,
        errorPrefix: String,
        producer: suspend () -> String,
    ) {
        viewModelScope.launch {
            runCatching {
                val csv = producer()
                withContext(Dispatchers.IO) {
                    getApplication<Application>().contentResolver
                        .openOutputStream(uri, "wt")
                        ?.bufferedWriter()
                        ?.use { it.write(csv) }
                        ?: error("Unable to open destination file.")
                }
            }.onSuccess {
                postMessage(successMessage)
            }.onFailure { err ->
                postMessage("$errorPrefix: ${err.message ?: err.javaClass.simpleName}")
            }
        }
    }

    fun exportAllCsvZipToUri(uri: Uri) {
        viewModelScope.launch {
            runCatching {
                withContext(Dispatchers.IO) {
                    getApplication<Application>().contentResolver
                        .openOutputStream(uri, "wt")
                        ?.use { output -> repository.exportAllCsvZip(output) }
                        ?: error("Unable to open destination file.")
                }
            }.onSuccess {
                postMessage("Exported all CSVs (.zip).")
            }.onFailure { err ->
                postMessage("ZIP export failed: ${err.message ?: err.javaClass.simpleName}")
            }
        }
    }

    fun exportRawDbToUri(uri: Uri) {
        viewModelScope.launch {
            var snapshot: File? = null
            runCatching {
                // Build consistent snapshot BEFORE opening SAF destination so a failure never wipes an existing backup.
                snapshot = repository.createRawDatabaseSnapshot()
                withContext(Dispatchers.IO) {
                    getApplication<Application>().contentResolver
                        .openOutputStream(uri, "wt")
                        ?.use { output ->
                            snapshot!!.inputStream().use { input -> input.copyTo(output) }
                            output.flush()
                        }
                        ?: error("Unable to open destination file.")
                }
            }.onSuccess {
                postMessage("Exported SQLite database.")
            }.onFailure { err ->
                postMessage("DB export failed: ${err.message ?: err.javaClass.simpleName}")
            }
            withContext(NonCancellable + Dispatchers.IO) { snapshot?.delete() }
        }
    }

    fun setHealthConnectWriteBackEnabled(enabled: Boolean) {
        viewModelScope.launch {
            val loaded = withContext(Dispatchers.IO) {
                syncPreferences.setHealthConnectWriteBackEnabled(enabled)
                syncPreferences.load()
            }
            _uiState.update { it.copy(persistedSyncState = loaded) }
        }
    }

    fun setSleepFallAsleepOffset(minutes: Int) {
        viewModelScope.launch {
            val loaded = withContext(Dispatchers.IO) {
                syncPreferences.setSleepFallAsleepOffsetMinutes(minutes)
                syncPreferences.load()
            }
            _uiState.update { it.copy(persistedSyncState = loaded) }
            launchAutoSleepCapture(_uiState.value.today, forceRecalculateAuto = true)
        }
    }

    fun setSleepTargetHours(hours: Double) {
        viewModelScope.launch {
            val loaded = withContext(Dispatchers.IO) {
                syncPreferences.setSleepTargetHours(hours)
                syncPreferences.load()
            }
            _uiState.update { it.copy(persistedSyncState = loaded) }
        }
    }

    fun setBarbellWeightKg(kg: Double) {
        viewModelScope.launch {
            val loaded = withContext(Dispatchers.IO) {
                syncPreferences.setBarbellWeightKg(kg)
                syncPreferences.load()
            }
            _uiState.update { it.copy(persistedSyncState = loaded) }
        }
    }

    fun setAvailablePlatesKg(plates: List<Double>) {
        viewModelScope.launch {
            val loaded = withContext(Dispatchers.IO) {
                syncPreferences.setAvailablePlatesKg(plates)
                syncPreferences.load()
            }
            _uiState.update { it.copy(persistedSyncState = loaded) }
        }
    }

    fun setThemePaletteId(paletteId: String) {
        viewModelScope.launch {
            val loaded = withContext(Dispatchers.IO) {
                syncPreferences.setThemePaletteId(paletteId)
                syncPreferences.load()
            }
            _uiState.update { it.copy(persistedSyncState = loaded) }
            RepsCutStatusWidgetProvider.requestUpdate(getApplication())
        }
    }

    fun setThemeMotionLevel(level: String) {
        viewModelScope.launch {
            val loaded = withContext(Dispatchers.IO) {
                syncPreferences.setThemeMotionLevel(level)
                syncPreferences.load()
            }
            _uiState.update { it.copy(persistedSyncState = loaded) }
        }
    }

    fun setGymCompanionId(companionId: String) {
        viewModelScope.launch {
            val loaded = withContext(Dispatchers.IO) {
                syncPreferences.setGymCompanionId(companionId)
                syncPreferences.load()
            }
            _uiState.update { it.copy(persistedSyncState = loaded) }
            RepsCutStatusWidgetProvider.requestUpdate(getApplication())
        }
    }

    fun setAppearance(
        paletteId: String = PersistedSyncState.DEFAULT_THEME_PALETTE_ID,
        motionLevel: String = PersistedSyncState.DEFAULT_THEME_MOTION_LEVEL,
        companionId: String = PersistedSyncState.DEFAULT_GYM_COMPANION_ID,
        companionCosmeticId: String = PersistedSyncState.DEFAULT_COMPANION_COSMETIC_ID,
        gyroParallaxEnabled: Boolean = PersistedSyncState.DEFAULT_GYRO_PARALLAX_ENABLED,
        circadianSkyEnabled: Boolean = PersistedSyncState.DEFAULT_CIRCADIAN_SKY_ENABLED,
        liveWeatherCity: String = "",
    ) {
        weatherJob?.cancel()
        viewModelScope.launch {
            val loaded = withContext(Dispatchers.IO) {
                syncPreferences.setAppearance(
                    paletteId = paletteId,
                    motionLevel = motionLevel,
                    companionId = companionId,
                    companionCosmeticId = companionCosmeticId,
                    gyroParallaxEnabled = gyroParallaxEnabled,
                    circadianSkyEnabled = circadianSkyEnabled,
                    liveWeatherCity = liveWeatherCity,
                )
                syncPreferences.load()
            }
            _uiState.update { it.copy(persistedSyncState = loaded) }
            RepsCutStatusWidgetProvider.requestUpdate(getApplication())
            if (liveWeatherCity.isNotBlank()) {
                refreshLiveWeatherIfNeeded(force = true)
            }
        }
    }

    fun setSheetWeightPullEnabled(enabled: Boolean) {
        viewModelScope.launch {
            val loaded = withContext(Dispatchers.IO) {
                syncPreferences.setSheetWeightPullEnabled(enabled)
                syncPreferences.load()
            }
            _uiState.update { it.copy(persistedSyncState = loaded) }
            if (enabled && hasWebhookConfigured()) {
                pullSheetBodyMetricsNow()
            }
        }
    }

    fun pullSheetBodyMetricsNow() {
        if (isPullingBody) return
        isPullingBody = true
        viewModelScope.launch {
            try {
                val outcome = repository.pullBodyMetricsFromSheet(daysBack = 60)
                val refreshed = withContext(Dispatchers.IO) { syncPreferences.load() }
                RepsCutStatusWidgetProvider.requestUpdate(getApplication())
                _uiState.update {
                    it.copy(
                        persistedSyncState = refreshed,
                        pendingBannerMessage = outcome.message,
                    )
                }
            } finally {
                isPullingBody = false
            }
        }
    }

    fun setCircadianSkyEnabled(enabled: Boolean) {
        viewModelScope.launch {
            val loaded = withContext(Dispatchers.IO) {
                syncPreferences.setCircadianSkyEnabled(enabled)
                syncPreferences.load()
            }
            _uiState.update { it.copy(persistedSyncState = loaded) }
        }
    }

    fun setLiveWeatherCity(city: String) {
        weatherJob?.cancel()
        viewModelScope.launch {
            val clean = city.trim()
            val loaded = withContext(Dispatchers.IO) {
                syncPreferences.setLiveWeatherCity(clean)
                syncPreferences.load()
            }
            _uiState.update { it.copy(persistedSyncState = loaded) }
            if (clean.isNotEmpty()) {
                refreshLiveWeatherIfNeeded(force = true)
            }
        }
    }

    fun refreshLiveWeatherIfNeeded(force: Boolean = false) {
        weatherJob?.cancel()
        weatherJob = viewModelScope.launch {
            val prefs = withContext(Dispatchers.IO) { syncPreferences.load() }
            val requestedCity = prefs.liveWeatherCity.trim()
            if (requestedCity.isEmpty()) return@launch
            val now = System.currentTimeMillis()
            if (!force && prefs.cachedWeatherUpdatedMs > 0L && (now - prefs.cachedWeatherUpdatedMs) < com.cutstepssync.ui.theme.LiveWeatherClient.CACHE_TTL_MS) {
                return@launch
            }
            val snap = withContext(Dispatchers.IO) {
                com.cutstepssync.ui.theme.LiveWeatherClient.fetchForCity(requestedCity)
            }
            val latestCity = withContext(Dispatchers.IO) { syncPreferences.load().liveWeatherCity.trim() }
            if (!latestCity.equals(requestedCity, ignoreCase = true)) return@launch
            if (snap != null) {
                val updated = withContext(Dispatchers.IO) {
                    syncPreferences.saveWeatherCache(snap.atmosphere.code, snap.tempC, now)
                    syncPreferences.load()
                }
                _uiState.update { it.copy(persistedSyncState = updated) }
            } else if (force) {
                postMessage("Could not look up weather for \"$requestedCity\".")
            }
        }
    }

    fun setGyroParallaxEnabled(enabled: Boolean) {
        viewModelScope.launch {
            val loaded = withContext(Dispatchers.IO) {
                syncPreferences.setGyroParallaxEnabled(enabled)
                syncPreferences.load()
            }
            _uiState.update { it.copy(persistedSyncState = loaded) }
        }
    }

    fun setCompanionCosmeticId(cosmeticId: String) {
        viewModelScope.launch {
            val loaded = withContext(Dispatchers.IO) {
                syncPreferences.setCompanionCosmeticId(cosmeticId)
                syncPreferences.load()
            }
            _uiState.update { it.copy(persistedSyncState = loaded) }
        }
    }

    fun setLiveWorkoutNotificationEnabled(enabled: Boolean) {
        viewModelScope.launch {
            val loaded = withContext(Dispatchers.IO) {
                syncPreferences.setLiveWorkoutNotificationEnabled(enabled)
                syncPreferences.load()
            }
            _uiState.update { it.copy(persistedSyncState = loaded) }
            if (!enabled) {
                WorkoutLiveNotification.dismiss(getApplication())
            } else {
                val today = _uiState.value.today
                val todayKey = today.toString()
                val activeExId = _uiState.value.activeExerciseIdByDate[todayKey]
                    ?: _uiState.value.queuedExercisesByDate[todayKey]?.firstOrNull()?.exerciseId
                    ?: allSets.value.lastOrNull { it.set.date == todayKey }?.exercise?.id
                if (activeExId != null) {
                    val lastSet = allSets.value.lastOrNull { it.set.date == todayKey && it.exercise.id == activeExId }?.set
                    refreshLiveWorkoutNotification(
                        date = today,
                        exerciseId = activeExId,
                        lastWeightKg = lastSet?.weightKg,
                        lastReps = lastSet?.reps,
                        justHitPr = false,
                    )
                }
            }
        }
    }

    private fun refreshLiveWorkoutNotificationForToday(preferredExerciseId: Long?) {
        if (_uiState.value.persistedSyncState?.liveWorkoutNotificationEnabled != true) return
        val today = _uiState.value.today
        val todayKey = today.toString()
        val exerciseId = _uiState.value.activeExerciseIdByDate[todayKey]
            ?: preferredExerciseId
            ?: _uiState.value.queuedExercisesByDate[todayKey]?.firstOrNull()?.exerciseId
        liveNotifJob?.cancel()
        liveNotifJob = viewModelScope.launch {
            val todaySets = withContext(Dispatchers.IO) {
                runCatching {
                    com.cutstepssync.data.db.AppDatabase.getInstance(getApplication())
                        .workoutSetDao()
                        .getSetsForDateOnce(todayKey)
                }.getOrDefault(emptyList())
            }
            val resolvedExId = exerciseId ?: todaySets.lastOrNull()?.exerciseId
            if (resolvedExId == null) {
                WorkoutLiveNotification.dismiss(getApplication())
                return@launch
            }
            val exercise = exercises.value.firstOrNull { it.id == resolvedExId }
                ?: allExercises.value.firstOrNull { it.id == resolvedExId }
            if (exercise == null) {
                WorkoutLiveNotification.dismiss(getApplication())
                return@launch
            }
            val lastForEx = todaySets.lastOrNull { it.exerciseId == resolvedExId }
            val slot = _uiState.value.queuedExercisesByDate[todayKey]?.firstOrNull { it.exerciseId == resolvedExId }
            WorkoutLiveNotification.syncOngoingWorkout(
                context = getApplication(),
                enabled = true,
                date = todayKey,
                exerciseId = resolvedExId,
                exerciseName = exercise.name,
                targetScheme = slot?.formatTargetScheme(exercise.type),
                lastWeightKg = lastForEx?.weightKg,
                lastReps = lastForEx?.reps,
                completedSetsToday = todaySets.size,
                justHitPr = false,
            )
        }
    }

    private fun refreshLiveWorkoutNotification(
        date: LocalDate,
        exerciseId: Long,
        lastWeightKg: Double?,
        lastReps: Int?,
        justHitPr: Boolean,
        knownTodayCount: Int? = null,
    ) {
        val enabled = _uiState.value.persistedSyncState?.liveWorkoutNotificationEnabled == true
        if (!enabled) {
            liveNotifJob?.cancel()
            WorkoutLiveNotification.dismiss(getApplication())
            return
        }
        val dateKey = date.toString()
        val exercise = exercises.value.firstOrNull { it.id == exerciseId }
            ?: allExercises.value.firstOrNull { it.id == exerciseId }
            ?: return
        val slot = _uiState.value.queuedExercisesByDate[dateKey]?.firstOrNull { it.exerciseId == exerciseId }
        liveNotifJob?.cancel()
        liveNotifJob = viewModelScope.launch {
            val todayCount = knownTodayCount ?: withContext(Dispatchers.IO) {
                runCatching {
                    com.cutstepssync.data.db.AppDatabase.getInstance(getApplication())
                        .workoutSetDao()
                        .getSetsForDateOnce(dateKey)
                        .size
                }.getOrDefault(allSets.value.count { it.set.date == dateKey })
            }
            WorkoutLiveNotification.syncOngoingWorkout(
                context = getApplication(),
                enabled = true,
                date = dateKey,
                exerciseId = exerciseId,
                exerciseName = exercise.name,
                targetScheme = slot?.formatTargetScheme(exercise.type),
                lastWeightKg = lastWeightKg,
                lastReps = lastReps,
                completedSetsToday = todayCount,
                justHitPr = justHitPr,
            )
        }
    }

    fun setGuidedSessionsEnabled(enabled: Boolean) {
        viewModelScope.launch {
            val loaded = withContext(Dispatchers.IO) {
                syncPreferences.setGuidedSessionsEnabled(enabled)
                syncPreferences.load()
            }
            _uiState.update { state ->
                state.copy(
                    persistedSyncState = loaded,
                    sessionModeByDate = if (!enabled) emptyMap() else state.sessionModeByDate,
                )
            }
        }
    }

    fun applyClassicExperience(
        paletteId: String = PersistedSyncState.DEFAULT_THEME_PALETTE_ID,
        motionLevel: String = PersistedSyncState.DEFAULT_THEME_MOTION_LEVEL,
        companionId: String = PersistedSyncState.DEFAULT_GYM_COMPANION_ID,
        guidedSessions: Boolean = PersistedSyncState.DEFAULT_GUIDED_SESSIONS_ENABLED,
        companionCosmeticId: String = PersistedSyncState.DEFAULT_COMPANION_COSMETIC_ID,
        gyroParallaxEnabled: Boolean = PersistedSyncState.DEFAULT_GYRO_PARALLAX_ENABLED,
        liveWorkoutNotificationEnabled: Boolean = PersistedSyncState.DEFAULT_LIVE_WORKOUT_NOTIFICATION_ENABLED,
        circadianSkyEnabled: Boolean = PersistedSyncState.DEFAULT_CIRCADIAN_SKY_ENABLED,
        liveWeatherCity: String = "",
    ) {
        weatherJob?.cancel()
        viewModelScope.launch {
            val loaded = withContext(Dispatchers.IO) {
                syncPreferences.setAppearance(
                    paletteId = paletteId,
                    motionLevel = motionLevel,
                    companionId = companionId,
                    guidedSessionsEnabled = guidedSessions,
                    companionCosmeticId = companionCosmeticId,
                    gyroParallaxEnabled = gyroParallaxEnabled,
                    liveWorkoutNotificationEnabled = liveWorkoutNotificationEnabled,
                    circadianSkyEnabled = circadianSkyEnabled,
                    liveWeatherCity = liveWeatherCity,
                )
                syncPreferences.load()
            }
            if (!liveWorkoutNotificationEnabled) {
                WorkoutLiveNotification.dismiss(getApplication())
            }
            RepsCutStatusWidgetProvider.requestUpdate(getApplication())
            _uiState.update { state ->
                state.copy(
                    persistedSyncState = loaded,
                    sessionModeByDate = if (!guidedSessions) emptyMap() else state.sessionModeByDate,
                )
            }
            if (liveWeatherCity.isNotBlank()) {
                refreshLiveWeatherIfNeeded(force = true)
            }
        }
    }

    fun recalculateAutoSleep() {
        if (!_uiState.value.hasUsageAccess) {
            postMessage("Enable Usage Access first to infer auto-sleep.")
            return
        }
        launchAutoSleepCapture(_uiState.value.today, forceRecalculateAuto = true)
        postMessage("Re-scanning past 7 nights…")
    }

    fun setWebhookConfig(url: String?, token: String?) {
        viewModelScope.launch {
            val loaded = withContext(Dispatchers.IO) {
                syncPreferences.setWebhookConfig(url, token)
                syncPreferences.load()
            }
            _uiState.update {
                it.copy(
                    persistedSyncState = loaded,
                    pendingBannerMessage = "Webhook settings updated.",
                )
            }
        }
    }

    fun saveManualSleep(date: String, hours: Double, startMinutes: Int?, endMinutes: Int?) {
        viewModelScope.launch {
            runCatching {
                repository.saveManualSleepLocal(date, hours, startMinutes, endMinutes)
            }.onSuccess { saved ->
                BackgroundSyncWorker.enqueueBodySync(
                    context = getApplication(),
                    date = saved.date,
                )
                RepsCutStatusWidgetProvider.requestUpdate(getApplication())
                postMessage(
                    if (hasWebhookConfigured()) "Sleep saved · syncing in background" else "Sleep saved locally",
                )
            }.onFailure { err ->
                postMessage(err.message ?: "Could not save sleep.")
            }
        }
    }

    fun clearSleepForDate(date: String, reRunAuto: Boolean = false) {
        viewModelScope.launch {
            if (reRunAuto) {
                val parsed = runCatching { LocalDate.parse(date) }.getOrNull()
                if (parsed == null || parsed.isBefore(_uiState.value.today.minusDays(7))) {
                    postMessage("Auto-sleep inference is only available for the past 7 days.")
                    return@launch
                }
                if (!_uiState.value.hasUsageAccess) {
                    postMessage("Enable Usage Access first to infer auto-sleep.")
                    return@launch
                }
                runCatching { repository.resetSleepToAutoIfAvailable(parsed) }
                    .onSuccess { replaced ->
                        if (replaced) {
                            BackgroundSyncWorker.enqueueBodySync(getApplication(), date)
                            RepsCutStatusWidgetProvider.requestUpdate(getApplication())
                            postMessage("Reset to Auto-Sleep")
                        } else {
                            postMessage("No auto-sleep window detected for $date; kept manual entry.")
                        }
                    }
                    .onFailure { err -> postMessage(err.message ?: "Could not infer auto-sleep.") }
            } else {
                runCatching { repository.clearSleepLocal(date) }
                    .onSuccess {
                        BackgroundSyncWorker.enqueueBodySync(getApplication(), date)
                        RepsCutStatusWidgetProvider.requestUpdate(getApplication())
                        postMessage("Sleep entry deleted")
                    }
                    .onFailure { err -> postMessage(err.message ?: "Could not delete sleep entry.") }
            }
        }
    }

    fun refreshHealthAndSyncStatus() {
        if (refreshJob?.isActive == true) {
            refreshPending = true
            return
        }
        refreshJob = viewModelScope.launch {
            do {
                refreshPending = false
                val currentToday = LocalDate.now()
                _uiState.update { state ->
                    val rolledOver = currentToday != state.today
                    state.copy(
                        today = currentToday,
                        selectedDate = if (rolledOver && state.selectedDate == state.today) currentToday else state.selectedDate,
                    )
                }

                val saved = withContext(Dispatchers.IO) { syncPreferences.load() }
                val usageGranted = withContext(Dispatchers.IO) { sleepDataSource.hasUsageAccess() }
                _uiState.update {
                    val savedTodayDate = saved.lastTodayDate ?: currentToday.toString()
                    val savedYesterdayDate = saved.lastYesterdayDate ?: currentToday.minusDays(1).toString()
                    val dateChanged = savedTodayDate != it.todayStepsDate
                    it.copy(
                        hasUsageAccess = usageGranted,
                        persistedSyncState = saved,
                        todaySteps = if (dateChanged || it.todaySteps == null) saved.lastTodaySteps else it.todaySteps,
                        yesterdaySteps = if (dateChanged || it.yesterdaySteps == null) saved.lastYesterdaySteps else it.yesterdaySteps,
                        todayStepsDate = savedTodayDate,
                        yesterdayStepsDate = savedYesterdayDate,
                    )
                }

                val status = withContext(Dispatchers.IO) { healthConnectReader.getStatus() }
                val writeStatus = withContext(Dispatchers.IO) { healthConnectWriter.getWritePermissionStatus() }
                _uiState.update { it.copy(hcStatus = status, hcWriteStatus = writeStatus) }

                if (status.availability == SdkAvailability.AVAILABLE && status.hasReadSteps) {
                    runCatching {
                        withContext(Dispatchers.IO) { healthConnectReader.readYesterdayAndTodaySteps() }
                    }.onSuccess { snapshot ->
                        withContext(Dispatchers.IO) { syncPreferences.saveStepCounts(snapshot) }
                        val refreshedSync = withContext(Dispatchers.IO) { syncPreferences.load() }
                        RepsCutStatusWidgetProvider.requestUpdate(getApplication())
                        _uiState.update {
                            it.copy(
                                todaySteps = snapshot.todaySteps,
                                yesterdaySteps = snapshot.yesterdaySteps,
                                todayStepsDate = snapshot.todayDate.toString(),
                                yesterdayStepsDate = snapshot.yesterdayDate.toString(),
                                persistedSyncState = refreshedSync,
                            )
                        }
                    }
                }

                if (usageGranted) {
                    launchAutoSleepCapture(currentToday)
                }
                if (saved.liveWeatherCity.isNotBlank()) {
                    refreshLiveWeatherIfNeeded(force = false)
                }
            } while (refreshPending)
        }
    }

    private fun launchAutoSleepCapture(date: LocalDate, forceRecalculateAuto: Boolean = false) {
        if (autoSleepJob?.isActive == true) {
            pendingAutoSleepDate = date
            pendingForceRecalcAutoSleep = pendingForceRecalcAutoSleep || forceRecalculateAuto
            return
        }
        autoSleepJob = viewModelScope.launch {
            var targetDate: LocalDate? = date
            var forceRecalc = forceRecalculateAuto
            while (targetDate != null) {
                val activeDate = targetDate
                val activeForce = forceRecalc
                pendingAutoSleepDate = null
                pendingForceRecalcAutoSleep = false
                val writtenDates = runCatching {
                    repository.backfillAutoSleepWindow(
                        today = activeDate,
                        daysBack = 7L,
                        forceRecalculateAuto = activeForce,
                    )
                }.getOrDefault(emptyList())
                writtenDates.forEach { writtenDate ->
                    BackgroundSyncWorker.enqueueBodySync(getApplication(), writtenDate)
                }
                val postSleepSync = withContext(Dispatchers.IO) { syncPreferences.load() }
                _uiState.update { state ->
                    state.copy(
                        persistedSyncState = postSleepSync,
                        pendingBannerMessage = if (activeForce) {
                            if (writtenDates.isEmpty()) {
                                "Auto-sleep checked — past 7 nights already up to date."
                            } else {
                                val word = if (writtenDates.size == 1) "night" else "nights"
                                "Auto-sleep updated for ${writtenDates.size} $word."
                            }
                        } else {
                            state.pendingBannerMessage
                        },
                    )
                }
                targetDate = pendingAutoSleepDate
                forceRecalc = pendingForceRecalcAutoSleep
            }
        }
    }

    fun syncStepsNow() {
        if (_uiState.value.isSyncingSteps) return
        _uiState.update { it.copy(isSyncingSteps = true) }
        viewModelScope.launch {
            try {
                val outcome = withContext(Dispatchers.IO) {
                    stepsCoordinator.sync(isBackground = false)
                }
                val loaded = withContext(Dispatchers.IO) { syncPreferences.load() }
                    _uiState.update { state ->
                        state.copy(
                            todaySteps = outcome.snapshot?.todaySteps ?: state.todaySteps,
                            yesterdaySteps = outcome.snapshot?.yesterdaySteps ?: state.yesterdaySteps,
                            todayStepsDate = outcome.snapshot?.todayDate?.toString() ?: state.todayStepsDate,
                            yesterdayStepsDate = outcome.snapshot?.yesterdayDate?.toString() ?: state.yesterdayStepsDate,
                            persistedSyncState = loaded,
                            pendingBannerMessage = if (outcome.succeeded) {
                                "Steps synced."
                            } else {
                                outcome.responseSummary
                            },
                        )
                    }
                    RepsCutStatusWidgetProvider.requestUpdate(getApplication())
            } finally {
                _uiState.update { it.copy(isSyncingSteps = false) }
            }
        }
    }

    fun consumeBannerMessage() {
        _uiState.update { it.copy(pendingBannerMessage = null) }
    }

    private fun postMessage(message: String) {
        _uiState.update { it.copy(pendingBannerMessage = message) }
    }
}
