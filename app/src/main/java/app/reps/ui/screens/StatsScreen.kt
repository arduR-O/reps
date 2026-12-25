package app.reps.ui.screens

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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.reps.data.db.ExerciseEntity
import app.reps.domain.math.ChartTimeframe
import app.reps.domain.math.ProgressionMetric
import app.reps.domain.math.StrengthMath
import app.reps.domain.model.ExerciseType
import app.reps.domain.model.LoggedSetRecord
import app.reps.domain.model.MuscleGroup
import app.reps.domain.model.NumberFormatters
import app.reps.domain.model.PrType
import app.reps.ui.StatsSection
import app.reps.ui.components.HairlineCard
import app.reps.ui.components.SectionHeadingRow
import app.reps.ui.components.StatusBadge
import app.reps.ui.components.TelemetryLineChart
import app.reps.ui.components.TelemetrySeriesPoint
import app.reps.ui.components.TelemetryStatCell
import app.reps.ui.theme.RepsIcons
import app.reps.ui.theme.muscleGroupColor
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.temporal.TemporalAdjusters

private val SHORT_DAY_FMT: DateTimeFormatter = DateTimeFormatter.ofPattern("d MMM yyyy")

/**
 * Render local training analytics for progressions, muscles, PRs, and cut watch.
 *
 * Includes interactive Canvas progression charts, an all-time Rep-Max table,
 * weekly muscle volume, a filterable PR ledger, and 2-session cut regression alerts.
 */
@Composable
fun StatsScreen(
    today: LocalDate,
    allExercises: List<ExerciseEntity>,
    allSets: List<LoggedSetRecord>,
    activeSection: StatsSection,
    selectedExerciseId: Long?,
    selectedMetric: ProgressionMetric,
    selectedTimeframe: ChartTimeframe,
    onSelectSection: (StatsSection) -> Unit,
    onSelectExercise: (Long) -> Unit,
    onSelectMetric: (ProgressionMetric) -> Unit,
    onSelectTimeframe: (ChartTimeframe) -> Unit,
    onOpenSyncAndBackup: () -> Unit,
) {
    var showExercisePicker by remember { mutableStateOf(false) }

    val activeExercise = remember(allExercises, allSets, selectedExerciseId) {
        allExercises.firstOrNull { it.id == selectedExerciseId }
            ?: run {
                val latestExId = allSets.maxByOrNull { it.date }?.exerciseId
                allExercises.firstOrNull { it.id == latestExId }
            }
            ?: allExercises.firstOrNull()
    }

    val activeExerciseSets = remember(allSets, activeExercise?.id) {
        val id = activeExercise?.id ?: return@remember emptyList()
        allSets.filter { it.exerciseId == id }
    }

    val activeExerciseType = remember(activeExercise) {
        ExerciseType.fromToken(activeExercise?.exerciseType)
    }

    val availableMetrics = remember(activeExerciseType) {
        when (activeExerciseType) {
            ExerciseType.WEIGHT_REPS -> listOf(
                ProgressionMetric.EST_1RM,
                ProgressionMetric.MAX_WEIGHT,
                ProgressionMetric.SESSION_VOLUME,
                ProgressionMetric.MAX_REPS,
            )
            ExerciseType.BODYWEIGHT_REPS -> listOf(
                ProgressionMetric.MAX_REPS,
                ProgressionMetric.MAX_WEIGHT,
                ProgressionMetric.EST_1RM,
            )
            ExerciseType.TIME -> listOf(ProgressionMetric.CARDIO_DURATION)
            ExerciseType.DISTANCE_TIME -> listOf(
                ProgressionMetric.CARDIO_DISTANCE,
                ProgressionMetric.CARDIO_DURATION,
                ProgressionMetric.CARDIO_PACE,
            )
        }
    }

    val effectiveMetric = if (selectedMetric in availableMetrics) selectedMetric else availableMetrics.first()
    val archivedExerciseIds = remember(allExercises) {
        allExercises.asSequence().filter { it.isArchived }.map { it.id }.toSet()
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
                .padding(start = 16.dp, end = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text("Analytics", style = MaterialTheme.typography.titleLarge)
            IconButton(onClick = onOpenSyncAndBackup) {
                Icon(
                    RepsIcons.Sync,
                    contentDescription = "Sync and backup",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        LazyRow(
            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            items(StatsSection.entries) { sec ->
                FilterChip(
                    selected = activeSection == sec,
                    onClick = { onSelectSection(sec) },
                    label = { Text(sec.label, maxLines = 1) },
                )
            }
        }

        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

        when (activeSection) {
            StatsSection.PROGRESSION -> ExerciseProgressionSection(
                today = today,
                activeExercise = activeExercise,
                exerciseType = activeExerciseType,
                exerciseSets = activeExerciseSets,
                availableMetrics = availableMetrics,
                effectiveMetric = effectiveMetric,
                timeframe = selectedTimeframe,
                onPickExercise = { showExercisePicker = true },
                onSelectMetric = onSelectMetric,
                onSelectTimeframe = onSelectTimeframe,
            )
            StatsSection.MUSCLE_VOLUME -> MuscleVolumeSection(
                today = today,
                allSets = allSets,
            )
            StatsSection.PR_LEDGER -> PrLedgerSection(
                allSets = allSets,
                onJumpToExercise = onSelectExercise,
            )
            StatsSection.CUT_AND_STREAKS -> ConsistencyAndCutSection(
                today = today,
                allSets = allSets,
                archivedExerciseIds = archivedExerciseIds,
                onJumpToExercise = onSelectExercise,
            )
        }
    }

    if (showExercisePicker) {
        ExercisePickerModal(
            title = "Select Exercise for Stats",
            exercises = allExercises,
            onDismiss = { showExercisePicker = false },
            onPickExercise = { pickedId ->
                onSelectExercise(pickedId)
                showExercisePicker = false
            },
            onCreateOrUpdateExercise = null,
            onToggleArchive = null,
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ExerciseProgressionSection(
    today: LocalDate,
    activeExercise: ExerciseEntity?,
    exerciseType: ExerciseType,
    exerciseSets: List<LoggedSetRecord>,
    availableMetrics: List<ProgressionMetric>,
    effectiveMetric: ProgressionMetric,
    timeframe: ChartTimeframe,
    onPickExercise: () -> Unit,
    onSelectMetric: (ProgressionMetric) -> Unit,
    onSelectTimeframe: (ChartTimeframe) -> Unit,
) {
    val chartPoints = remember(exerciseSets, effectiveMetric, timeframe, today) {
        StrengthMath.buildProgressionSeries(exerciseSets, effectiveMetric, timeframe, today)
            .map { TelemetrySeriesPoint(it.date, it.value, subtitle = it.detailLabel) }
    }

    val repMaxRows = remember(exerciseSets) {
        StrengthMath.computeRepMaxTable(exerciseSets, listOf(1, 3, 5, 8, 10))
    }
    val hasWeightedHistory = remember(repMaxRows) {
        repMaxRows.any { it.actualWeightKg != null || it.estimatedWeightKg != null }
    }
    val maxBodyweightReps = remember(exerciseSets) {
        exerciseSets.maxOfOrNull { it.reps ?: 0 } ?: 0
    }

    val recentSessions = remember(exerciseSets) {
        exerciseSets.groupBy { it.date }.entries.sortedByDescending { it.key }.take(15)
    }
    val sessionCount = remember(exerciseSets) { exerciseSets.map { it.date }.distinct().size }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            OutlinedButton(
                onClick = onPickExercise,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Icon(RepsIcons.Search, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text(
                    text = activeExercise?.name ?: "Choose Exercise",
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    text = NumberFormatters.pluralize(sessionCount, "session"),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        item {
            HairlineCard {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    availableMetrics.forEach { metric ->
                        FilterChip(
                            selected = effectiveMetric == metric,
                            onClick = { onSelectMetric(metric) },
                            label = { Text(metric.label) },
                        )
                    }
                }
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    ChartTimeframe.entries.forEach { tf ->
                        FilterChip(
                            selected = timeframe == tf,
                            onClick = { onSelectTimeframe(tf) },
                            label = { Text(tf.label) },
                        )
                    }
                }
                Spacer(Modifier.height(8.dp))
                TelemetryLineChart(
                    points = chartPoints,
                    unitSuffix = effectiveMetric.unitSuffix,
                    primaryLabel = effectiveMetric.label,
                )
            }
        }

        if (exerciseType == ExerciseType.WEIGHT_REPS ||
            (exerciseType == ExerciseType.BODYWEIGHT_REPS && hasWeightedHistory)
        ) {
            item {
                HairlineCard {
                    SectionHeadingRow(title = "All-Time Rep-Max Table")
                    Spacer(Modifier.height(8.dp))
                    Row(modifier = Modifier.fillMaxWidth()) {
                        Text(
                            text = "Bracket",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.weight(0.65f),
                        )
                        Text(
                            text = "Actual Best",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.End,
                            modifier = Modifier.weight(1.25f),
                        )
                        Text(
                            text = "Epley Est.",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.End,
                            modifier = Modifier.weight(1f),
                        )
                    }
                    Spacer(Modifier.height(4.dp))
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    repMaxRows.forEach { row ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = "${row.targetReps}RM",
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                modifier = Modifier.weight(0.65f),
                            )
                            Text(
                                text = if (row.actualWeightKg != null) {
                                    "${NumberFormatters.formatDecimal(row.actualWeightKg, minDecimals = 1, maxDecimals = 2)} kg (×${row.actualRepsPerformed})"
                                } else {
                                    "—"
                                },
                                style = MaterialTheme.typography.bodyMedium,
                                textAlign = TextAlign.End,
                                modifier = Modifier.weight(1.25f),
                            )
                            Text(
                                text = row.estimatedWeightKg?.let {
                                    "${NumberFormatters.formatDecimal(it, minDecimals = 1, maxDecimals = 1)} kg"
                                } ?: "—",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.secondary,
                                textAlign = TextAlign.End,
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }
                }
            }
        } else if (exerciseType == ExerciseType.BODYWEIGHT_REPS && maxBodyweightReps > 0) {
            item {
                HairlineCard {
                    SectionHeadingRow(title = "All-Time Bodyweight Best")
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = "Best single set: ${NumberFormatters.pluralize(maxBodyweightReps, "rep")} at bodyweight (0.0 kg).",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }

        if (recentSessions.isNotEmpty()) {
            item {
                Text("Recent Sessions", style = MaterialTheme.typography.titleMedium)
            }
            items(recentSessions, key = { it.key.toString() }) { (date, daySets) ->
                HairlineCard {
                    Text(date.format(SHORT_DAY_FMT), style = MaterialTheme.typography.titleSmall)
                    Spacer(Modifier.height(4.dp))
                    daySets.sortedBy { it.setOrder }.forEachIndexed { idx, s ->
                        Text(
                            text = "${idx + 1}. ${formatSetSummary(s)}" +
                                if (s.comment.isNotBlank()) " — “${s.comment}”" else "",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun MuscleVolumeSection(
    today: LocalDate,
    allSets: List<LoggedSetRecord>,
) {
    var rangeDays by rememberSaveable { mutableIntStateOf(7) }
    val startDate = remember(today, rangeDays) {
        if (rangeDays == 0) {
            today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
        } else {
            today.minusDays((rangeDays - 1).toLong())
        }
    }

    val breakdown = remember(allSets, startDate, today) {
        StrengthMath.computeMuscleBreakdown(allSets, startDate, today)
    }
    val maxSets = remember(breakdown) { (breakdown.maxOfOrNull { it.hardSets } ?: 1).coerceAtLeast(1) }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(
                    selected = rangeDays == 0,
                    onClick = { rangeDays = 0 },
                    label = { Text("This Week") },
                )
                FilterChip(
                    selected = rangeDays == 7,
                    onClick = { rangeDays = 7 },
                    label = { Text("Rolling 7d") },
                )
                FilterChip(
                    selected = rangeDays == 28,
                    onClick = { rangeDays = 28 },
                    label = { Text("Last 28d") },
                )
            }
        }

        item {
            HairlineCard {
                SectionHeadingRow(title = "Sets & Volume by Muscle Group")
                Spacer(Modifier.height(10.dp))
                if (breakdown.isEmpty()) {
                    Text(
                        text = "No logged sets in this date range.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        breakdown.forEach { row ->
                            val color = muscleGroupColor(row.muscleGroup)
                            val frac = (row.hardSets.toFloat() / maxSets.toFloat()).coerceIn(0.05f, 1f)
                            val setLabel = NumberFormatters.pluralize(row.hardSets, "set")
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                ) {
                                    Text(
                                        text = row.muscleGroup.displayName,
                                        style = MaterialTheme.typography.titleSmall,
                                    )
                                    Text(
                                        text = "$setLabel · ${NumberFormatters.formatDecimal(row.volumeKg, maxDecimals = 0)} kg",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(8.dp)
                                        .background(
                                            MaterialTheme.colorScheme.surfaceContainerHigh,
                                            RoundedCornerShape(4.dp),
                                        ),
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth(frac)
                                            .height(8.dp)
                                            .background(color, RoundedCornerShape(4.dp)),
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PrLedgerSection(
    allSets: List<LoggedSetRecord>,
    onJumpToExercise: (Long) -> Unit,
) {
    var muscleFilter by rememberSaveable { mutableStateOf<MuscleGroup?>(null) }

    val prRecords = remember(allSets, muscleFilter) {
        allSets
            .filter { it.prMask != 0 && (muscleFilter == null || it.muscleGroup == muscleFilter) }
            .sortedWith(compareByDescending<LoggedSetRecord> { it.date }.thenByDescending { it.id })
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                item {
                    FilterChip(
                        selected = muscleFilter == null,
                        onClick = { muscleFilter = null },
                        label = { Text("All (${allSets.count { it.prMask != 0 }})") },
                    )
                }
                items(MuscleGroup.entries) { m ->
                    FilterChip(
                        selected = muscleFilter == m,
                        onClick = { muscleFilter = if (muscleFilter == m) null else m },
                        label = { Text(m.displayName) },
                    )
                }
            }
        }

        if (prRecords.isEmpty()) {
            item {
                HairlineCard {
                    Text(
                        text = "Personal records appear here automatically as subsequent sessions beat your baseline Est. 1RM, Weight, Reps at Weight, Distance, or Time.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        } else {
            items(prRecords, key = { it.id }) { setRecord ->
                HairlineCard(modifier = Modifier.clickable { onJumpToExercise(setRecord.exerciseId) }) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(setRecord.exerciseName, style = MaterialTheme.typography.titleMedium)
                            Text(
                                text = "${setRecord.date.format(SHORT_DAY_FMT)} · ${formatSetSummary(setRecord)}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Spacer(Modifier.width(8.dp))
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            PrType.unpack(setRecord.prMask).forEach { pr ->
                                StatusBadge(
                                    text = pr.badgeLabel,
                                    containerColor = MaterialTheme.colorScheme.tertiaryContainer,
                                    contentColor = MaterialTheme.colorScheme.onTertiaryContainer,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ConsistencyAndCutSection(
    today: LocalDate,
    allSets: List<LoggedSetRecord>,
    archivedExerciseIds: Set<Long>,
    onJumpToExercise: (Long) -> Unit,
) {
    val consistency = remember(allSets, today) {
        val trainedDates = allSets.map { it.date }.toSet()
        StrengthMath.computeConsistency(trainedDates, today, weeksToDisplay = 12)
    }

    val regressions = remember(allSets, archivedExerciseIds, today) {
        StrengthMath.detectCutRegressions(
            sets = allSets,
            archivedExerciseIds = archivedExerciseIds,
            today = today,
        )
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            HairlineCard {
                SectionHeadingRow(title = "Training Consistency")
                Spacer(Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    TelemetryStatCell(
                        label = "Streak",
                        value = "${consistency.currentWeekStreak} w",
                        valueColor = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.weight(1f),
                    )
                    TelemetryStatCell(
                        label = "Best",
                        value = "${consistency.longestWeekStreak} w",
                        modifier = Modifier.weight(1f),
                    )
                    TelemetryStatCell(
                        label = "30 Days",
                        value = "${consistency.workoutsLast30Days} d",
                        modifier = Modifier.weight(1f),
                    )
                    TelemetryStatCell(
                        label = "Lifetime",
                        value = "${consistency.totalWorkoutDays} d",
                        modifier = Modifier.weight(1f),
                    )
                }

                Spacer(Modifier.height(14.dp))
                Text(
                    text = "12-Week Sessions / Week",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(6.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(54.dp),
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                    verticalAlignment = Alignment.Bottom,
                ) {
                    val maxCount = (consistency.recentWeekCounts.maxOfOrNull { it.sessionCount } ?: 1).coerceAtLeast(4)
                    consistency.recentWeekCounts.forEach { weekCount ->
                        val count = weekCount.sessionCount
                        val frac = (count.toFloat() / maxCount.toFloat()).coerceIn(0.08f, 1f)
                        Column(
                            modifier = Modifier.weight(1f),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Bottom,
                        ) {
                            Text(
                                text = count.toString(),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height((34f * frac).dp)
                                    .background(
                                        color = if (count > 0) {
                                            MaterialTheme.colorScheme.secondary
                                        } else {
                                            MaterialTheme.colorScheme.surfaceContainerHigh
                                        },
                                        shape = RoundedCornerShape(3.dp),
                                    ),
                            )
                        }
                    }
                }
            }
        }

        item {
            HairlineCard {
                SectionHeadingRow(title = "Cut-Safe Strength Regression Watch")
                Spacer(Modifier.height(4.dp))
                Text(
                    text = "Flags active lifts where top-set Est. 1RM dropped below the prior 30-day peak across 2 consecutive sessions (filtering out 1-day cut noise).",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(10.dp))

                if (regressions.isEmpty()) {
                    StatusBadge(
                        text = "All active lifts holding steady vs 30-day peak",
                        containerColor = MaterialTheme.colorScheme.tertiaryContainer,
                        contentColor = MaterialTheme.colorScheme.onTertiaryContainer,
                    )
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        regressions.forEach { alert ->
                            val badgeText = buildString {
                                append("-${NumberFormatters.formatDecimal(alert.dropPercent, maxDecimals = 1)}%")
                                if (alert.isAcceleratingDrop) append(" · Accelerating")
                            }
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { onJumpToExercise(alert.exerciseId) }
                                    .background(
                                        MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.4f),
                                        RoundedCornerShape(8.dp),
                                    )
                                    .padding(10.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(
                                        text = alert.exerciseName,
                                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                        modifier = Modifier.weight(1f),
                                    )
                                    Spacer(Modifier.width(6.dp))
                                    StatusBadge(
                                        text = badgeText,
                                        containerColor = MaterialTheme.colorScheme.error,
                                        contentColor = MaterialTheme.colorScheme.onError,
                                    )
                                }
                                Text(
                                    text = "30d Peak: ${NumberFormatters.formatDecimal(alert.prior30DayPeak1RmKg, maxDecimals = 1)} kg (${alert.priorPeakDate}) → " +
                                        "${NumberFormatters.formatDecimal(alert.previousSession1RmKg, maxDecimals = 1)} kg → " +
                                        "${NumberFormatters.formatDecimal(alert.latestSession1RmKg, maxDecimals = 1)} kg",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
