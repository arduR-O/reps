package com.cutstepssync.ui.screens

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.VerticalDivider
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.draw.clip
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.cutstepssync.data.csv.FitNotesCsv
import com.cutstepssync.data.db.BodyMetricEntity
import com.cutstepssync.data.db.ExerciseEntity
import com.cutstepssync.data.db.ExerciseType
import com.cutstepssync.data.db.WorkoutSetWithExercise
import com.cutstepssync.domain.analytics.BreakdownMetric
import com.cutstepssync.domain.analytics.PrFilterType
import com.cutstepssync.domain.analytics.WorkoutAnalytics
import com.cutstepssync.ui.share.WorkoutPosterRenderer
import com.cutstepssync.ui.theme.LocalRepsPalette
import kotlinx.coroutines.launch
import com.cutstepssync.ui.components.BreakdownBarItem
import com.cutstepssync.ui.components.BreakdownBarList
import com.cutstepssync.ui.components.ChartPoint
import com.cutstepssync.ui.components.CleanLineChart
import com.cutstepssync.ui.components.ConsistencyGridCanvas
import com.cutstepssync.ui.components.ContextActionItem
import com.cutstepssync.ui.components.ContextActionSheet
import com.cutstepssync.ui.components.DayOfWeekBarChart
import com.cutstepssync.ui.components.FlatCard
import com.cutstepssync.ui.components.FlatPrTag
import com.cutstepssync.ui.components.FullscreenChartDialog
import com.cutstepssync.ui.components.KpiMetricCell
import com.cutstepssync.ui.components.MuscleHeatmapCard
import com.cutstepssync.ui.components.RepRangeDistributionVisual
import com.cutstepssync.ui.components.RepsModalBottomSheet
import com.cutstepssync.ui.components.RepsSegmentedControl
import com.cutstepssync.ui.components.TabularText
import com.cutstepssync.ui.components.TrendBarPoint
import com.cutstepssync.ui.components.WeeklyTrendBarChart
import com.cutstepssync.ui.components.clearFocusOnTap
import com.cutstepssync.ui.components.formatDistanceCompact
import com.cutstepssync.ui.components.formatKgCompact
import com.cutstepssync.ui.components.formatKgOneDecimal
import com.cutstepssync.ui.components.formatTonnageCompact
import com.cutstepssync.ui.theme.MuscleGroupColors
import com.cutstepssync.ui.theme.RepsColors
import com.cutstepssync.ui.theme.RepsIcons
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.text.NumberFormat
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

enum class StatsTabSegment(val label: String) {
    OVERVIEW("Overview"),
    BREAKDOWN("Breakdown"),
    PRS("PRs"),
    EXERCISES("Exercises"),
}

private enum class GlobalTimeframe(val label: String, val daysBack: Long?) {
    D7("7D", 7),
    D30("30D", 30),
    D90("90D", 90),
    Y1("1Y", 365),
    ALL("All", null),
}

private enum class WeeklyTrendMetric(val label: String) {
    VOLUME("Volume"),
    SETS("Sets"),
    WORKOUTS("Workouts"),
    AVG_REPS("Reps / Set"),
}

private enum class DeepDiveTimeframe(val label: String, val daysBack: Long?) {
    ONE_MONTH("1M", 30),
    THREE_MONTHS("3M", 90),
    SIX_MONTHS("6M", 180),
    ONE_YEAR("1Y", 365),
    ALL("All", null),
}

private enum class StrengthChartMetric(val label: String) {
    EST_1RM("Est. 1RM"),
    RELATIVE_1RM("Rel. 1RM"),
    DOTS("DOTS"),
    MAX_WEIGHT("Max Weight"),
    SESSION_VOLUME("Volume"),
    MAX_REPS("Max Reps"),
    TOTAL_REPS("Total Reps"),
    AVG_WEIGHT("Avg Weight"),
    MAX_SET_VOL("Best Set Vol."),
}

private enum class CardioChartMetric(val label: String) {
    DISTANCE("Distance"),
    DURATION("Duration"),
    PACE("Pace"),
}

@Composable
fun StatsOverviewScreen(
    today: LocalDate,
    exercises: List<ExerciseEntity>,
    allSets: List<WorkoutSetWithExercise>,
    onOpenExercise: (Long) -> Unit,
    onOpenSettings: () -> Unit = {},
    bodyMetrics: List<BodyMetricEntity> = emptyList(),
    allExercisesIncludingArchived: List<ExerciseEntity> = exercises,
    onUpdateExercise: ((Long, String, String, ExerciseType, String) -> Unit)? = null,
    onSetExerciseArchived: ((Long, Boolean) -> Unit)? = null,
    onDeleteUnusedExercise: ((Long) -> Unit)? = null,
    modifier: Modifier = Modifier,
    initialSegment: StatsTabSegment = StatsTabSegment.OVERVIEW,
) {
    val context = LocalContext.current
    val activePalette = LocalRepsPalette.current
    val director = com.cutstepssync.ui.theme.LocalCompanionDirector.current
    val worldEvents = com.cutstepssync.ui.theme.LocalWorldEventState.current
    val scope = rememberCoroutineScope()
    var isSharingPoster by remember { mutableStateOf(false) }
    var segment by rememberSaveable { mutableStateOf(initialSegment) }
    var timeframe by rememberSaveable { mutableStateOf(GlobalTimeframe.D90) }

    Column(
        modifier = modifier
            .fillMaxSize()
            .nestedScroll(worldEvents.scrollConnection)
            .clearFocusOnTap()
            .background(RepsColors.ScreenBackground),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "Stats",
                    style = MaterialTheme.typography.headlineSmall,
                    color = RepsColors.TextPrimary,
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (allSets.isNotEmpty()) {
                        IconButton(
                            enabled = !isSharingPoster,
                            onClick = {
                                if (isSharingPoster) return@IconButton
                                isSharingPoster = true
                                val paletteSnap = activePalette
                                val timeframeSnap = timeframe
                                scope.launch {
                                    try {
                                        val bitmap = withContext(Dispatchers.Default) {
                                            val summary = WorkoutAnalytics.buildOverviewSummary(allSets, today, timeframeSnap.daysBack)
                                            WorkoutPosterRenderer.renderCutBlockPoster(
                                                today = today,
                                                timeframeLabel = timeframeSnap.label,
                                                summary = summary,
                                                allSets = allSets,
                                                bodyMetrics = bodyMetrics,
                                                daysBack = timeframeSnap.daysBack,
                                                palette = paletteSnap,
                                            )
                                        }
                                        val shared = WorkoutPosterRenderer.sharePosterBitmap(
                                            context = context,
                                            bitmap = bitmap,
                                            filenamePrefix = "reps_block_${timeframeSnap.label.lowercase(Locale.US)}_$today",
                                        )
                                        if (shared) {
                                            director.emit(
                                                com.cutstepssync.ui.theme.CompanionEventKind.POSTER_SHARED,
                                                worldEvents = worldEvents,
                                            )
                                        }
                                    } finally {
                                        isSharingPoster = false
                                    }
                                }
                            },
                            modifier = Modifier.size(44.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Share,
                                contentDescription = "Share summary poster",
                                tint = RepsColors.TextSecondary,
                                modifier = Modifier.size(19.dp),
                            )
                        }
                    }
                    IconButton(
                        onClick = onOpenSettings,
                        modifier = Modifier.size(44.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Settings,
                            contentDescription = "Settings",
                            tint = RepsColors.TextSecondary,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }
            }
            RepsSegmentedControl(
                options = StatsTabSegment.entries,
                selected = segment,
                labelFor = { it.label },
                onSelect = { segment = it },
            )
        }
        HorizontalDivider(color = RepsColors.Border, thickness = 1.dp)

        when (segment) {
            StatsTabSegment.OVERVIEW -> StatsOverviewContent(
                today = today,
                exercises = exercises,
                allSets = allSets,
                bodyMetrics = bodyMetrics,
                timeframe = timeframe,
                onSelectTimeframe = { timeframe = it },
                onOpenExercise = onOpenExercise,
            )
            StatsTabSegment.BREAKDOWN -> StatsBreakdownContent(
                today = today,
                allSets = allSets,
                timeframe = timeframe,
                onSelectTimeframe = { timeframe = it },
                onOpenExercise = onOpenExercise,
            )
            StatsTabSegment.PRS -> StatsPrLedgerContent(
                today = today,
                allSets = allSets,
                onOpenExercise = onOpenExercise,
            )
            StatsTabSegment.EXERCISES -> StatsExerciseDirectoryContent(
                today = today,
                exercises = exercises,
                allExercisesIncludingArchived = allExercisesIncludingArchived,
                allSets = allSets,
                onOpenExercise = onOpenExercise,
                onUpdateExercise = onUpdateExercise,
                onSetExerciseArchived = onSetExerciseArchived,
                onDeleteUnusedExercise = onDeleteUnusedExercise,
            )
        }
    }
}

private const val ASYNC_ANALYTICS_SET_THRESHOLD = 300

private fun formatKgWithCommas(kg: Double): String {
    if (!kg.isFinite() || kg <= 0.0) return "0 kg"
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

/**
 * Computes analytics synchronously for small histories (instant frame 1, zero flicker) and offloads
 * large multi-year FitNotes logs (>300 sets) to [Dispatchers.Default] without blocking composition
 * or double-computing. Callers must snapshot Compose state inputs into plain `val`s before calling.
 */
@Composable
private fun <T> rememberAnalyticsState(
    setCount: Int,
    vararg keys: Any?,
    compute: () -> T,
): T? {
    if (setCount <= ASYNC_ANALYTICS_SET_THRESHOLD) {
        return remember(*keys) { compute() }
    }
    var cached by remember { mutableStateOf<T?>(null) }
    LaunchedEffect(*keys) {
        cached = withContext(Dispatchers.Default) { compute() }
    }
    return cached
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TimeframeWithRangeRow(
    today: LocalDate,
    timeframe: GlobalTimeframe,
    onSelectTimeframe: (GlobalTimeframe) -> Unit,
) {
    val fmt = remember { DateTimeFormatter.ofPattern("MMM d", Locale.US) }
    val rangeText = remember(today, timeframe) {
        val days = timeframe.daysBack
        if (days == null) "All time"
        else "${today.minusDays(days - 1).format(fmt)} – ${today.format(fmt)}"
    }
    FlowRow(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Row(
            modifier = Modifier.align(Alignment.CenterVertically),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            GlobalTimeframe.entries.forEach { tf ->
                FlatFilterChip(
                    label = tf.label,
                    selected = timeframe == tf,
                    onClick = { onSelectTimeframe(tf) },
                    horizontalPadding = 8.dp,
                )
            }
        }
        TabularText(
            text = rangeText,
            style = MaterialTheme.typography.labelSmall,
            color = RepsColors.TextMuted,
            modifier = Modifier.align(Alignment.CenterVertically),
        )
    }
}

private data class OverviewAnalyticsSnapshot(
    val summary: com.cutstepssync.domain.analytics.StatsOverviewSummary,
    val weeklySeries: List<com.cutstepssync.domain.analytics.WeeklyTrainingPoint>,
    val monthlySeries: List<com.cutstepssync.domain.analytics.MonthlyTrainingPoint>,
    val heatmapCells: List<com.cutstepssync.domain.analytics.HeatmapDayCell>,
    val regressions: List<com.cutstepssync.domain.analytics.RegressionAlert>,
    val cutIntel: com.cutstepssync.domain.analytics.CutBlockIntelligence?,
)

@Composable
private fun StatsOverviewContent(
    today: LocalDate,
    exercises: List<ExerciseEntity>,
    allSets: List<WorkoutSetWithExercise>,
    bodyMetrics: List<BodyMetricEntity>,
    timeframe: GlobalTimeframe,
    onSelectTimeframe: (GlobalTimeframe) -> Unit,
    onOpenExercise: (Long) -> Unit,
) {
    var trendMetric by rememberSaveable { mutableStateOf(WeeklyTrendMetric.VOLUME) }
    var showFullscreenTrend by remember { mutableStateOf(false) }

    val daysBack = timeframe.daysBack
    val snapshot = rememberAnalyticsState(allSets.size, allSets, exercises, bodyMetrics, today, daysBack) {
        val grouped = allSets.groupBy { it.exercise.id }
        val regList = exercises.mapNotNull { ex ->
            val exSets = grouped[ex.id]?.map { it.set }.orEmpty()
            WorkoutAnalytics.detectRegression(ex, exSets, referenceToday = today)
        }.sortedByDescending { it.dropPercent }
        val weekly = WorkoutAnalytics.buildWeeklyTrainingSeries(allSets, today, daysBack)
        val monthly = if (weekly.size > 26) {
            WorkoutAnalytics.buildMonthlyTrainingSeries(allSets, today, daysBack)
        } else {
            emptyList()
        }
        OverviewAnalyticsSnapshot(
            summary = WorkoutAnalytics.buildOverviewSummary(allSets, today, daysBack),
            weeklySeries = weekly,
            monthlySeries = monthly,
            heatmapCells = WorkoutAnalytics.build16WeekHeatmap(allSets, today),
            regressions = regList,
            cutIntel = WorkoutAnalytics.buildCutBlockIntelligence(
                allSets = allSets,
                bodyMetrics = bodyMetrics,
                today = today,
                daysBack = daysBack,
                windowLabel = timeframe.label,
            ),
        )
    } ?: return
    val summary = snapshot.summary
    val weeklySeries = snapshot.weeklySeries
    val monthlySeries = snapshot.monthlySeries
    val useMonthlyBuckets = monthlySeries.isNotEmpty()
    val heatmapCells = snapshot.heatmapCells
    val regressions = snapshot.regressions
    val cutIntel = snapshot.cutIntel

    val intFmt = remember { NumberFormat.getIntegerInstance(Locale.US) }
    val weekFmt = remember { DateTimeFormatter.ofPattern("MMM d", Locale.US) }
    val monthFmt = remember { DateTimeFormatter.ofPattern("MMM ''yy", Locale.US) }
    val monthFullFmt = remember { DateTimeFormatter.ofPattern("MMMM yyyy", Locale.US) }
    val barPoints = remember(weeklySeries, monthlySeries, useMonthlyBuckets, trendMetric) {
        if (useMonthlyBuckets) {
            monthlySeries.map { mo ->
                val value = when (trendMetric) {
                    WeeklyTrendMetric.VOLUME -> mo.volumeKg
                    WeeklyTrendMetric.SETS -> mo.sets.toDouble()
                    WeeklyTrendMetric.WORKOUTS -> mo.workouts.toDouble()
                    WeeklyTrendMetric.AVG_REPS -> mo.avgRepsPerSet
                }
                val workoutWord = if (mo.workouts == 1) "1 workout" else "${mo.workouts} workouts"
                val setWord = if (mo.sets == 1) "1 set" else "${mo.sets} sets"
                TrendBarPoint(
                    xLabel = mo.monthStart.format(monthFmt),
                    value = value,
                    rangeLabel = mo.monthStart.format(monthFullFmt),
                    detailLabel = "$workoutWord · $setWord",
                    epochDay = mo.monthStart.toEpochDay(),
                )
            }
        } else {
            weeklySeries.map { wk ->
                val value = when (trendMetric) {
                    WeeklyTrendMetric.VOLUME -> wk.volumeKg
                    WeeklyTrendMetric.SETS -> wk.sets.toDouble()
                    WeeklyTrendMetric.WORKOUTS -> wk.workouts.toDouble()
                    WeeklyTrendMetric.AVG_REPS -> wk.avgRepsPerSet
                }
                val startLabel = wk.weekStart.format(weekFmt)
                val endLabel = wk.weekStart.plusDays(6).format(weekFmt)
                val workoutWord = if (wk.workouts == 1) "1 workout" else "${wk.workouts} workouts"
                val setWord = if (wk.sets == 1) "1 set" else "${wk.sets} sets"
                TrendBarPoint(
                    xLabel = startLabel,
                    value = value,
                    rangeLabel = "$startLabel – $endLabel",
                    detailLabel = "$workoutWord · $setWord",
                    epochDay = wk.weekStart.toEpochDay(),
                )
            }
        }
    }
    val periodUnitTitle = if (useMonthlyBuckets) "Monthly" else "Weekly"
    val avgLegendPrefix = if (useMonthlyBuckets) "Active month average" else "Active week average"
    val trendColor = when (trendMetric) {
        WeeklyTrendMetric.VOLUME -> RepsColors.Accent
        WeeklyTrendMetric.SETS -> RepsColors.ChartBlue
        WeeklyTrendMetric.WORKOUTS -> RepsColors.Gain
        WeeklyTrendMetric.AVG_REPS -> MuscleGroupColors.Biceps
    }
    // Keep chart readout in consistent kg (matching `(kg)` title, `k` axis, and `kg` legend)
    val trendFormatter: (Double) -> String = { v ->
        when (trendMetric) {
            WeeklyTrendMetric.VOLUME -> "${intFmt.format(v.roundToInt())} kg"
            WeeklyTrendMetric.SETS -> "${intFmt.format(v.roundToInt())} sets"
            WeeklyTrendMetric.WORKOUTS -> if (v.roundToInt() == 1) "1 session" else "${intFmt.format(v.roundToInt())} sessions"
            WeeklyTrendMetric.AVG_REPS -> String.format(Locale.US, "%.1f reps", v)
        }
    }
    // Consistent kg shorthand on Y-axis (never mixing tonnes `t` with `kg` header/legend)
    val trendAxisFormatter: (Double) -> String = { v ->
        when (trendMetric) {
            WeeklyTrendMetric.VOLUME -> when {
                v >= 1000.0 -> {
                    val k = v / 1000.0
                    if (abs(k - k.toInt()) < 0.05) "${k.toInt()}k" else String.format(Locale.US, "%.1fk", k)
                }
                else -> "${v.toInt()}"
            }
            WeeklyTrendMetric.AVG_REPS -> String.format(Locale.US, "%.1f", v)
            else -> "${v.toInt()}"
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        TimeframeWithRangeRow(
            today = today,
            timeframe = timeframe,
            onSelectTimeframe = onSelectTimeframe,
        )

        // 2x2 Summary KPI Grid — uniform primary numerals and concise plain-English sublabels
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            val streakLabel = when (summary.activeWeeklyStreak) {
                0 -> "No active streak"
                1 -> "1-week streak"
                else -> "${summary.activeWeeklyStreak}-week streak"
            }
            KpiMetricCell(
                label = "Workouts",
                value = summary.workouts.toString(),
                sublabel = streakLabel,
                modifier = Modifier.weight(1f),
            )
            KpiMetricCell(
                label = "Total Sets",
                value = intFmt.format(summary.totalSets),
                sublabel = "${String.format(Locale.US, "%.1f", summary.avgSetsPerWorkout)} per workout",
                modifier = Modifier.weight(1f),
            )
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            KpiMetricCell(
                label = "Volume",
                value = formatTonnageCompact(summary.totalVolumeKg),
                sublabel = "${formatTonnageCompact(summary.avgVolumePerWorkoutKg)} per workout",
                modifier = Modifier.weight(1f),
            )
            val prSublabel = when {
                summary.prCount == 0 -> "No records yet"
                summary.repOrWeightPrCount == 0 -> "${summary.e1rmPrCount} Est. 1RM"
                summary.e1rmPrCount == 0 -> "${summary.repOrWeightPrCount} Weight / Rep"
                else -> "${summary.e1rmPrCount} Est. 1RM · ${summary.repOrWeightPrCount} other"
            }
            KpiMetricCell(
                label = "PRs Hit",
                value = summary.prCount.toString(),
                sublabel = prSublabel,
                modifier = Modifier.weight(1f),
            )
        }

        // Quiet Cross-Signal Cut Intelligence (bodyweight delta, sleep, Sheet macros & Rel. 1RM retention)
        cutIntel?.let { intel ->
            CutBlockIntelligenceCard(intel = intel)
        }

        // Compact 200.dp Training Trend Chart (fits 0-baseline above the fold; expands fullscreen on tap)
        FlatCard(contentPadding = PaddingValues(vertical = 12.dp)) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = if (trendMetric == WeeklyTrendMetric.VOLUME) "$periodUnitTitle Volume (kg)" else "$periodUnitTitle ${trendMetric.label}",
                    style = MaterialTheme.typography.titleMedium,
                    color = RepsColors.TextPrimary,
                )
            }
            Spacer(modifier = Modifier.height(8.dp))
            LazyRow(
                modifier = Modifier.fillMaxWidth(),
                contentPadding = PaddingValues(horizontal = 14.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                items(WeeklyTrendMetric.entries, key = { it.name }) { m ->
                    QuietMetricChip(
                        label = m.label,
                        selected = trendMetric == m,
                        onClick = { trendMetric = m },
                    )
                }
            }
            Spacer(modifier = Modifier.height(10.dp))
            Box(modifier = Modifier.padding(horizontal = 10.dp)) {
                WeeklyTrendBarChart(
                    points = barPoints,
                    barColor = trendColor,
                    valueFormatter = trendFormatter,
                    axisFormatter = trendAxisFormatter,
                    minAxisStep = if (trendMetric == WeeklyTrendMetric.AVG_REPS) 0.5 else 1.0,
                    avgLegendPrefix = avgLegendPrefix,
                    chartHeight = 200.dp,
                    onExpand = if (barPoints.isNotEmpty()) ({ showFullscreenTrend = true }) else null,
                )
            }
        }

        // Interactive 16-Week Consistency Heatmap (explicitly labeled as fixed 16-week window)
        FlatCard {
            Text(
                text = "16-Week Consistency",
                style = MaterialTheme.typography.titleMedium,
                color = RepsColors.TextPrimary,
            )
            Spacer(modifier = Modifier.height(8.dp))
            ConsistencyGridCanvas(cells = heatmapCells)
        }

        // Cut Regression Watch — 1 calm status row when steady, expands automatically when lifts drop
        FlatCard {
            if (regressions.isEmpty()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "Regression Watch",
                        style = MaterialTheme.typography.titleMedium,
                        color = RepsColors.TextPrimary,
                    )
                    Text(
                        text = "All steady",
                        style = MaterialTheme.typography.labelMedium,
                        color = RepsColors.Gain,
                    )
                }
            } else {
                Text(
                    text = "Regression Watch",
                    style = MaterialTheme.typography.titleMedium,
                    color = RepsColors.TextPrimary,
                )
                Spacer(modifier = Modifier.height(8.dp))
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    regressions.forEachIndexed { idx, alert ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onOpenExercise(alert.exerciseId) }
                                .padding(vertical = 6.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = alert.exerciseName,
                                    style = MaterialTheme.typography.titleSmall,
                                    color = RepsColors.TextPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                TabularText(
                                    text = "Est. 1RM ${formatKgOneDecimal(alert.latestE1rm)} kg (peak ${formatKgOneDecimal(alert.prior30DayPeakE1rm)} kg)",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = RepsColors.TextSecondary,
                                )
                            }
                            Spacer(modifier = Modifier.width(8.dp))
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(2.dp),
                            ) {
                                TabularText(
                                    text = "Down 2 sessions",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = RepsColors.Alert,
                                )
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                                    contentDescription = null,
                                    tint = RepsColors.TextMuted,
                                    modifier = Modifier.size(16.dp),
                                )
                            }
                        }
                        if (idx < regressions.lastIndex) {
                            HorizontalDivider(color = RepsColors.Border, thickness = 1.dp)
                        }
                    }
                }
            }
        }
    }

    if (showFullscreenTrend) {
        val values = barPoints.map { it.value }
        val nonZero = values.filter { it > 0.0 }
        val reversedPeriods = barPoints.asReversed()
        val periodListLabel = if (useMonthlyBuckets) "Months" else "Weeks"
        FullscreenChartDialog(
            title = if (trendMetric == WeeklyTrendMetric.VOLUME) "$periodUnitTitle Volume (kg)" else "$periodUnitTitle ${trendMetric.label}",
            subtitle = "Timeframe · ${timeframe.label}",
            kpis = if (values.isNotEmpty()) {
                listOf(
                    "Latest" to trendFormatter(values.last()),
                    "Peak" to trendFormatter(values.max()),
                    "Average" to trendFormatter(if (nonZero.isNotEmpty()) nonZero.average() else 0.0),
                    "Active" to "${nonZero.size} of ${values.size}",
                )
            } else {
                emptyList()
            },
            onDismiss = { showFullscreenTrend = false },
            controlsContent = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                        items(GlobalTimeframe.entries, key = { it.name }) { tf ->
                            FlatFilterChip(
                                label = tf.label,
                                selected = timeframe == tf,
                                onClick = { onSelectTimeframe(tf) },
                                horizontalPadding = 8.dp,
                            )
                        }
                    }
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                        items(WeeklyTrendMetric.entries, key = { it.name }) { m ->
                            QuietMetricChip(
                                label = m.label,
                                selected = trendMetric == m,
                                onClick = { trendMetric = m },
                                horizontalPadding = 9.dp,
                            )
                        }
                    }
                }
            },
            footerContent = {
                FlatCard(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(0.dp),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = "$periodListLabel (${reversedPeriods.size})",
                            style = MaterialTheme.typography.labelSmall,
                            color = RepsColors.TextMuted,
                        )
                        Text(trendMetric.label, style = MaterialTheme.typography.labelSmall, color = RepsColors.TextMuted)
                    }
                    HorizontalDivider(color = RepsColors.Border, thickness = 1.dp)
                    LazyColumn(modifier = Modifier.fillMaxSize()) {
                        itemsIndexed(reversedPeriods, key = { i, pt -> "${pt.rangeLabel}_$i" }) { idx, pt ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 8.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    TabularText(pt.rangeLabel, MaterialTheme.typography.bodySmall, color = RepsColors.TextPrimary)
                                    if (pt.detailLabel.isNotBlank()) {
                                        TabularText(pt.detailLabel, MaterialTheme.typography.labelSmall, color = RepsColors.TextMuted)
                                    }
                                }
                                TabularText(
                                    text = trendFormatter(pt.value),
                                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                                    color = if (pt.value > 0.0) RepsColors.TextPrimary else RepsColors.TextMuted,
                                )
                            }
                            if (idx < reversedPeriods.lastIndex) {
                                HorizontalDivider(color = RepsColors.Border, thickness = 1.dp)
                            }
                        }
                    }
                }
            },
        ) { fullHeight ->
            WeeklyTrendBarChart(
                points = barPoints,
                barColor = trendColor,
                valueFormatter = trendFormatter,
                axisFormatter = trendAxisFormatter,
                minAxisStep = if (trendMetric == WeeklyTrendMetric.AVG_REPS) 0.5 else 1.0,
                avgLegendPrefix = avgLegendPrefix,
                chartHeight = fullHeight,
                showHeader = false,
            )
        }
    }
}

private data class BreakdownAnalyticsSnapshot(
    val muscleRows: List<com.cutstepssync.domain.analytics.MuscleBreakdownRow>,
    val topExercises: List<com.cutstepssync.domain.analytics.TopExerciseBreakdownRow>,
    val dayOfWeekCounts: List<com.cutstepssync.domain.analytics.DayOfWeekCount>,
    val repRangeBuckets: List<com.cutstepssync.domain.analytics.RepRangeBucket>,
)

@Composable
private fun StatsBreakdownContent(
    today: LocalDate,
    allSets: List<WorkoutSetWithExercise>,
    timeframe: GlobalTimeframe,
    onSelectTimeframe: (GlobalTimeframe) -> Unit,
    onOpenExercise: (Long) -> Unit,
) {
    var metric by rememberSaveable { mutableStateOf(BreakdownMetric.SETS) }
    var selectedCategory by rememberSaveable { mutableStateOf<String?>(null) }

    val daysBack = timeframe.daysBack
    val activeMetric = metric
    val activeCategory = selectedCategory
    val breakdown = rememberAnalyticsState(allSets.size, allSets, today, daysBack, activeMetric, activeCategory) {
        BreakdownAnalyticsSnapshot(
            muscleRows = WorkoutAnalytics.buildMuscleBreakdown(allSets, today, daysBack, activeMetric),
            topExercises = WorkoutAnalytics.buildTopExercisesBreakdown(
                allSets,
                today,
                daysBack,
                activeMetric,
                activeCategory,
            ).take(8),
            dayOfWeekCounts = WorkoutAnalytics.buildDayOfWeekDistribution(allSets, today, daysBack),
            repRangeBuckets = WorkoutAnalytics.buildRepRangeDistribution(allSets, today, daysBack),
        )
    } ?: return
    val muscleRows = breakdown.muscleRows
    val topExercises = breakdown.topExercises
    val dayOfWeekCounts = breakdown.dayOfWeekCounts
    val repRangeBuckets = breakdown.repRangeBuckets

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        TimeframeWithRangeRow(
            today = today,
            timeframe = timeframe,
            onSelectTimeframe = onSelectTimeframe,
        )

        if (muscleRows.isNotEmpty()) {
            MuscleHeatmapCard(
                rows = muscleRows,
                selectedCategory = selectedCategory,
                onSelectCategory = { selectedCategory = it },
            )
        }

        // Muscle Group Split — metric chips unified with Overview (eliminates competing second segmented bar)
        FlatCard(contentPadding = PaddingValues(vertical = 14.dp)) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "Muscle Group Split",
                    style = MaterialTheme.typography.titleMedium,
                    color = RepsColors.TextPrimary,
                )
            }
            Spacer(modifier = Modifier.height(8.dp))
            LazyRow(
                modifier = Modifier.fillMaxWidth(),
                contentPadding = PaddingValues(horizontal = 14.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                items(BreakdownMetric.entries, key = { it.name }) { m ->
                    QuietMetricChip(
                        label = m.label,
                        selected = metric == m,
                        onClick = { metric = m },
                    )
                }
            }
            Spacer(modifier = Modifier.height(12.dp))
            Box(modifier = Modifier.padding(horizontal = 14.dp)) {
                BreakdownBarList(
                    items = muscleRows.map { row ->
                        val valText = when (metric) {
                            BreakdownMetric.SETS -> if (row.sets == 1) "1 set" else "${row.sets} sets"
                            BreakdownMetric.VOLUME -> formatTonnageCompact(row.volumeKg)
                            BreakdownMetric.REPS -> "${row.reps} reps"
                            BreakdownMetric.WORKOUTS -> if (row.workouts == 1) "1 day" else "${row.workouts} days"
                        }
                        BreakdownBarItem(
                            key = row.category,
                            label = row.category,
                            valueText = valText,
                            sharePercent = row.sharePercent,
                            color = MuscleGroupColors.colorFor(row.category),
                        )
                    },
                    selectedKey = selectedCategory,
                    onSelectKey = { cat ->
                        selectedCategory = if (selectedCategory.equals(cat, ignoreCase = true)) null else cat
                    },
                )
            }
        }

        // Top Exercises Leaderboard
        FlatCard(contentPadding = PaddingValues(0.dp)) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = selectedCategory?.let { "Top $it Exercises" } ?: "Top Exercises",
                    style = MaterialTheme.typography.titleMedium,
                    color = RepsColors.TextPrimary,
                )
                TabularText(
                    text = if (topExercises.size == 1) "1 lift" else "${topExercises.size} lifts",
                    style = MaterialTheme.typography.labelSmall,
                    color = RepsColors.TextMuted,
                )
            }
            HorizontalDivider(color = RepsColors.Border, thickness = 1.dp)
            if (topExercises.isEmpty()) {
                Text(
                    text = "No exercises logged in this range.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = RepsColors.TextMuted,
                    modifier = Modifier.padding(14.dp),
                )
            } else {
                topExercises.forEachIndexed { idx, row ->
                    val metricText = when (metric) {
                        BreakdownMetric.SETS -> "${row.sets} sets"
                        BreakdownMetric.VOLUME -> formatTonnageCompact(row.volumeKg)
                        BreakdownMetric.REPS -> "${row.reps} reps"
                        BreakdownMetric.WORKOUTS -> "${row.workouts} sessions"
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onOpenExercise(row.exercise.id) }
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = row.exercise.name,
                                style = MaterialTheme.typography.titleSmall,
                                color = RepsColors.TextPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            val e1rmPart = if (row.bestE1rmKg > 0.0) {
                                " · Est. 1RM ${formatKgOneDecimal(row.bestE1rmKg)} kg"
                            } else {
                                ""
                            }
                            TabularText(
                                text = "${row.exercise.category}$e1rmPart",
                                style = MaterialTheme.typography.bodySmall,
                                color = RepsColors.TextMuted,
                            )
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            TabularText(
                                text = metricText,
                                style = MaterialTheme.typography.labelLarge,
                                color = RepsColors.Accent,
                            )
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                                contentDescription = null,
                                tint = RepsColors.TextMuted,
                                modifier = Modifier.size(16.dp),
                            )
                        }
                    }
                    if (idx < topExercises.lastIndex) {
                        HorizontalDivider(color = RepsColors.Border, thickness = 1.dp)
                    }
                }
            }
        }

        // Rep-Range Mix
        FlatCard {
            Text(
                text = "Rep-Range Distribution",
                style = MaterialTheme.typography.titleMedium,
                color = RepsColors.TextPrimary,
            )
            Spacer(modifier = Modifier.height(10.dp))
            RepRangeDistributionVisual(buckets = repRangeBuckets)
        }

        // Day-of-Week Training Cadence
        FlatCard {
            Text(
                text = "Workouts by Day of Week",
                style = MaterialTheme.typography.titleMedium,
                color = RepsColors.TextPrimary,
            )
            Spacer(modifier = Modifier.height(10.dp))
            DayOfWeekBarChart(counts = dayOfWeekCounts)
        }
    }
}

@Composable
private fun StatsPrLedgerContent(
    today: LocalDate,
    allSets: List<WorkoutSetWithExercise>,
    onOpenExercise: (Long) -> Unit,
) {
    var prRange by rememberSaveable { mutableStateOf(GlobalTimeframe.ALL) }
    var prType by rememberSaveable { mutableStateOf(PrFilterType.ALL) }
    var selectedCategory by rememberSaveable { mutableStateOf<String?>(null) }

    val daysBack = prRange.daysBack
    val activeType = prType
    val activeCategory = selectedCategory
    val ledger = rememberAnalyticsState(allSets.size, allSets, today, daysBack, activeType, activeCategory) {
        WorkoutAnalytics.buildPrLedger(
            allSets = allSets,
            today = today,
            daysBack = daysBack,
            categoryFilter = activeCategory,
            typeFilter = activeType,
        )
    } ?: return
    val shortDateFmt = remember { DateTimeFormatter.ofPattern("MMM d", Locale.US) }
    val yearDateFmt = remember { DateTimeFormatter.ofPattern("MMM d, yyyy", Locale.US) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        // Unified global timeframe bar matching Overview and Breakdown (includes 7D..All)
        Box(modifier = Modifier.padding(horizontal = 12.dp)) {
            TimeframeWithRangeRow(
                today = today,
                timeframe = prRange,
                onSelectTimeframe = { prRange = it },
            )
        }

        // Pinned Type dropdown + scrolling Muscle Group chips so Type filter never scrolls off-screen
        var prTypeMenuExpanded by remember { mutableStateOf(false) }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Box {
                FlatFilterChip(
                    label = if (prType == PrFilterType.ALL) "Type: All ▾" else "${prType.label} ▾",
                    selected = prType != PrFilterType.ALL,
                    onClick = { prTypeMenuExpanded = true },
                )
                DropdownMenu(
                    expanded = prTypeMenuExpanded,
                    onDismissRequest = { prTypeMenuExpanded = false },
                    containerColor = RepsColors.SurfaceRaised,
                ) {
                    PrFilterType.entries.forEach { type ->
                        DropdownMenuItem(
                            text = {
                                Text(
                                    text = type.label,
                                    color = if (type == prType) RepsColors.Accent else RepsColors.TextPrimary,
                                )
                            },
                            onClick = {
                                prType = type
                                prTypeMenuExpanded = false
                            },
                        )
                    }
                }
            }
            VerticalDivider(
                modifier = Modifier.height(22.dp),
                thickness = 1.dp,
                color = RepsColors.BorderStrong,
            )
            LazyRow(
                modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(end = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(5.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                item(key = "pr_all_muscles") {
                    FlatFilterChip(label = "All Muscles", selected = selectedCategory == null, onClick = { selectedCategory = null })
                }
                items(MuscleGroupColors.StandardCategories, key = { it }) { cat ->
                    FlatFilterChip(
                        label = cat,
                        selected = selectedCategory == cat,
                        onClick = { selectedCategory = if (selectedCategory == cat) null else cat },
                    )
                }
            }
        }

        // Deduplicated PR Ledger Card showing actual record value prominently + green session delta
        FlatCard(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp),
            contentPadding = PaddingValues(0.dp),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TabularText(
                    text = if (ledger.size == 1) "1 record" else "${ledger.size} records",
                    style = MaterialTheme.typography.labelMedium,
                    color = RepsColors.TextSecondary,
                )
                Text(
                    text = when (prType) {
                        PrFilterType.ALL -> "Record"
                        PrFilterType.E1RM -> "Est. 1RM"
                        PrFilterType.WEIGHT -> "Max Weight"
                        PrFilterType.REPS -> "Reps"
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = RepsColors.TextMuted,
                )
            }
            HorizontalDivider(color = RepsColors.Border, thickness = 1.dp)

            if (ledger.isEmpty()) {
                Text(
                    text = "No PRs match these filters.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = RepsColors.TextMuted,
                    modifier = Modifier.padding(14.dp),
                )
            } else {
                ledger.take(50).forEachIndexed { idx, entry ->
                    val parsedDate = runCatching { LocalDate.parse(entry.set.date) }.getOrNull()
                    val formattedDate = when {
                        parsedDate == null -> entry.set.date
                        parsedDate.year == today.year -> parsedDate.format(shortDateFmt)
                        else -> parsedDate.format(yearDateFmt)
                    }
                    val w = entry.set.weightKg ?: 0.0
                    val setDesc = when {
                        entry.exercise.type == ExerciseType.BODYWEIGHT_REPS && w > 0.0 ->
                            "Bodyweight + ${formatKgCompact(w)} kg × ${entry.set.reps}"
                        w > 0.0 -> "${formatKgCompact(w)} kg × ${entry.set.reps}"
                        else -> "Bodyweight × ${entry.set.reps}"
                    }
                    val typeTag = if (prType == PrFilterType.ALL) " · ${entry.prType.label}" else ""

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onOpenExercise(entry.exercise.id) }
                            .padding(horizontal = 14.dp, vertical = 11.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                text = entry.exercise.name,
                                style = MaterialTheme.typography.titleSmall,
                                color = RepsColors.TextPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            TabularText(
                                text = "$formattedDate · $setDesc$typeTag",
                                style = MaterialTheme.typography.bodySmall,
                                color = RepsColors.TextMuted,
                            )
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                TabularText(
                                    text = entry.recordValueLabel,
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                    color = RepsColors.TextPrimary,
                                )
                                TabularText(
                                    text = entry.deltaLabel,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = RepsColors.Gain,
                                )
                            }
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                                contentDescription = null,
                                tint = RepsColors.TextMuted,
                                modifier = Modifier.size(16.dp),
                            )
                        }
                    }
                    if (idx < ledger.lastIndex && idx < 49) {
                        HorizontalDivider(color = RepsColors.Border, thickness = 1.dp)
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun StatsExerciseDirectoryContent(
    today: LocalDate,
    exercises: List<ExerciseEntity>,
    allExercisesIncludingArchived: List<ExerciseEntity> = exercises,
    allSets: List<WorkoutSetWithExercise>,
    onOpenExercise: (Long) -> Unit,
    onUpdateExercise: ((Long, String, String, ExerciseType, String) -> Unit)? = null,
    onSetExerciseArchived: ((Long, Boolean) -> Unit)? = null,
    onDeleteUnusedExercise: ((Long) -> Unit)? = null,
) {
    val keyboardController = LocalSoftwareKeyboardController.current
    val haptic = LocalHapticFeedback.current
    var query by rememberSaveable { mutableStateOf("") }
    var selectedCategory by rememberSaveable { mutableStateOf<String?>(null) }
    var showArchivedOnly by rememberSaveable { mutableStateOf(false) }
    var contextExercise by remember { mutableStateOf<ExerciseEntity?>(null) }
    var editingExercise by remember { mutableStateOf<ExerciseEntity?>(null) }

    val archivedExercises = remember(allExercisesIncludingArchived) {
        allExercisesIncludingArchived.filter { it.isArchived }
    }
    val allCategories = remember(exercises) {
        (MuscleGroupColors.StandardCategories + exercises.map { it.category })
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .distinctBy { it.lowercase(Locale.ROOT) }
    }
    val sourceExercises = if (showArchivedOnly) archivedExercises else exercises

    val setsByExId = remember(allSets) {
        allSets.groupBy { it.exercise.id }.mapValues { (_, list) -> list.map { it.set } }
    }
    val directory = rememberAnalyticsState(allSets.size, sourceExercises, allSets) {
        WorkoutAnalytics.buildExerciseDirectory(sourceExercises, allSets)
    } ?: return
    val filtered = remember(directory, query, selectedCategory) {
        val tokens = query.trim().lowercase().split(" ").filter { it.isNotBlank() }
        directory.filter { item ->
            val catOk = selectedCategory == null || item.exercise.category.equals(selectedCategory, ignoreCase = true)
            val hay = "${item.exercise.name} ${item.exercise.category}".lowercase()
            catOk && tokens.all { hay.contains(it) }
        }
    }
    val shortDateFmt = remember { DateTimeFormatter.ofPattern("MMM d", Locale.US) }
    val yearDateFmt = remember { DateTimeFormatter.ofPattern("MMM d, yyyy", Locale.US) }
    val hasLibraryActions = onUpdateExercise != null || onSetExerciseArchived != null || onDeleteUnusedExercise != null

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            placeholder = { Text("Search exercises", color = RepsColors.TextMuted) },
            leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null, tint = RepsColors.TextMuted) },
            trailingIcon = if (query.isNotEmpty()) {
                {
                    IconButton(onClick = { query = "" }) {
                        Icon(Icons.Rounded.Close, contentDescription = "Clear search", tint = RepsColors.TextSecondary)
                    }
                }
            } else {
                null
            },
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(onSearch = { keyboardController?.hide() }),
            singleLine = true,
            shape = RoundedCornerShape(8.dp),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp),
        )

        LazyRow(
            modifier = Modifier.fillMaxWidth(),
            contentPadding = PaddingValues(horizontal = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            item(key = "dir_all") {
                FlatFilterChip(
                    label = "All",
                    selected = !showArchivedOnly && selectedCategory == null,
                    onClick = {
                        showArchivedOnly = false
                        selectedCategory = null
                    },
                    horizontalPadding = 8.dp,
                )
            }
            items(allCategories, key = { it }) { cat ->
                FlatFilterChip(
                    label = cat,
                    selected = !showArchivedOnly && selectedCategory == cat,
                    onClick = {
                        showArchivedOnly = false
                        selectedCategory = if (selectedCategory == cat) null else cat
                    },
                    horizontalPadding = 8.dp,
                )
            }
            if (archivedExercises.isNotEmpty() && onSetExerciseArchived != null) {
                item(key = "dir_archived") {
                    FlatFilterChip(
                        label = "Archived (${archivedExercises.size})",
                        selected = showArchivedOnly,
                        onClick = {
                            showArchivedOnly = !showArchivedOnly
                            selectedCategory = null
                        },
                        horizontalPadding = 8.dp,
                    )
                }
            }
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .padding(horizontal = 12.dp),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .wrapContentHeight()
                    .clip(RoundedCornerShape(10.dp))
                    .background(RepsColors.Surface)
                    .border(1.dp, RepsColors.Border, RoundedCornerShape(10.dp)),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 9.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text("Exercise", style = MaterialTheme.typography.labelSmall, color = RepsColors.TextMuted)
                    Text("Est. 1RM", style = MaterialTheme.typography.labelSmall, color = RepsColors.TextMuted)
                }
                HorizontalDivider(color = RepsColors.Border, thickness = 1.dp)

                if (filtered.isEmpty()) {
                    Text(
                        text = if (showArchivedOnly) "No archived exercises." else "No matching exercises.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = RepsColors.TextMuted,
                        modifier = Modifier.padding(14.dp),
                    )
                } else {
                    LazyColumn(modifier = Modifier.fillMaxWidth().wrapContentHeight()) {
                        itemsIndexed(filtered, key = { _, item -> item.exercise.id }) { idx, item ->
                            val subtitle = if (item.sessionCount == 0) {
                                "${item.exercise.category} · Not logged yet"
                            } else {
                                val lastStr = item.lastDate?.let { raw ->
                                    val d = runCatching { LocalDate.parse(raw) }.getOrNull()
                                    when {
                                        d == null -> raw
                                        d.year == today.year -> d.format(shortDateFmt)
                                        else -> d.format(yearDateFmt)
                                    }
                                }.orEmpty()
                                val sessWord = if (item.sessionCount == 1) "1 session" else "${item.sessionCount} sessions"
                                "${item.exercise.category} · $sessWord · $lastStr"
                            }
                            val exSets = setsByExId[item.exercise.id].orEmpty()
                            val bestText = when (item.exercise.type) {
                                ExerciseType.BODYWEIGHT_REPS -> {
                                    val bestReps = exSets.mapNotNull { it.reps }.maxOrNull()
                                    val maxAdded = exSets.mapNotNull { it.weightKg }.filter { it > 0.0 }.maxOrNull()
                                    when {
                                        maxAdded != null && bestReps != null -> "+${formatKgCompact(maxAdded)} kg"
                                        bestReps != null -> "$bestReps reps"
                                        else -> "—"
                                    }
                                }
                                ExerciseType.DISTANCE_TIME -> {
                                    val bestDist = exSets.filter { (it.distance ?: 0.0) > 0.0 }.maxByOrNull { it.distance ?: 0.0 }
                                    val bestDur = exSets.mapNotNull { it.durationSec }.maxOrNull()
                                    when {
                                        bestDist != null -> "${formatDistanceCompact(bestDist.distance!!)} ${bestDist.distanceUnit.orEmpty()}".trim()
                                        bestDur != null -> FitNotesCsv.formatDurationCompact(bestDur)
                                        else -> "—"
                                    }
                                }
                                ExerciseType.TIME -> {
                                    exSets.mapNotNull { it.durationSec }.maxOrNull()?.let(FitNotesCsv::formatDurationCompact) ?: "—"
                                }
                                ExerciseType.WEIGHT_REPS -> {
                                    if (item.bestE1rmKg > 0.0) "${formatKgOneDecimal(item.bestE1rmKg)} kg" else "—"
                                }
                            }

                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 52.dp)
                                    .animateItem()
                                    .combinedClickable(
                                        onClick = { onOpenExercise(item.exercise.id) },
                                        onLongClick = if (hasLibraryActions) {
                                            {
                                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                                contextExercise = item.exercise
                                            }
                                        } else {
                                            null
                                        },
                                    )
                                    .padding(horizontal = 14.dp, vertical = 11.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Text(
                                        text = item.exercise.name,
                                        style = MaterialTheme.typography.titleSmall,
                                        color = if (item.exercise.isArchived) RepsColors.TextMuted else RepsColors.TextPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    TabularText(
                                        text = subtitle,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = RepsColors.TextMuted,
                                    )
                                }
                                Spacer(modifier = Modifier.width(8.dp))
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    TabularText(
                                        text = bestText,
                                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                                        color = if (bestText != "—") RepsColors.TextPrimary else RepsColors.TextMuted,
                                    )
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                                        contentDescription = null,
                                        tint = RepsColors.TextMuted,
                                        modifier = Modifier.size(16.dp),
                                    )
                                }
                            }
                            if (idx < filtered.lastIndex) {
                                HorizontalDivider(color = RepsColors.Border, thickness = 1.dp)
                            }
                        }
                    }
                }
            }
        }
    }

    contextExercise?.let { ex ->
        val loggedCount = setsByExId[ex.id].orEmpty().size
        ContextActionSheet(
            title = ex.name,
            subtitle = "${ex.category} · $loggedCount logged sets",
            onDismiss = { contextExercise = null },
            actions = buildList {
                add(
                    ContextActionItem(
                        label = "Open Exercise Stats",
                        icon = RepsIcons.QueryStats,
                        onClick = { onOpenExercise(ex.id) },
                    ),
                )
                if (onUpdateExercise != null) {
                    add(
                        ContextActionItem(
                            label = "Edit Exercise & Cue",
                            icon = Icons.Rounded.Edit,
                            onClick = { editingExercise = ex },
                        ),
                    )
                }
                if (onSetExerciseArchived != null) {
                    add(
                        ContextActionItem(
                            label = if (ex.isArchived) "Unarchive Exercise" else "Archive Exercise",
                            subtitle = if (ex.isArchived) "Restore to active picker" else "Hide from picker; keep history",
                            onClick = { onSetExerciseArchived(ex.id, !ex.isArchived) },
                        ),
                    )
                }
                if (onDeleteUnusedExercise != null && loggedCount == 0) {
                    add(
                        ContextActionItem(
                            label = "Delete Exercise",
                            subtitle = "Permanent; only allowed with 0 sets",
                            icon = Icons.Rounded.Delete,
                            destructive = true,
                            onClick = { onDeleteUnusedExercise(ex.id) },
                        ),
                    )
                }
            },
        )
    }

    editingExercise?.let { ex ->
        EditExerciseDialog(
            exercise = ex,
            onDismiss = { editingExercise = null },
            onSave = { n, cat, t, notes ->
                onUpdateExercise?.invoke(ex.id, n, cat, t, notes)
                editingExercise = null
            },
        )
    }
}

@Composable
fun ExerciseStatsScreen(
    today: LocalDate,
    exerciseId: Long,
    exercises: List<ExerciseEntity>,
    allSets: List<WorkoutSetWithExercise>,
    onBack: () -> Unit,
    onSelectExercise: (Long) -> Unit,
    bodyMetrics: List<BodyMetricEntity> = emptyList(),
    onOpenDateInLog: ((LocalDate, Long) -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    // Resolve from active catalog OR historical sets so archived exercises never silently swap lifts
    val exercise = remember(exercises, allSets, exerciseId) {
        exercises.firstOrNull { it.id == exerciseId }
            ?: allSets.firstOrNull { it.exercise.id == exerciseId }?.exercise
    }
    var showPicker by remember { mutableStateOf(false) }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(RepsColors.ScreenBackground),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 54.dp)
                .padding(horizontal = 4.dp, vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onBack) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                    contentDescription = "Back",
                    tint = RepsColors.TextPrimary,
                )
            }
            Row(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(6.dp))
                    .clickable { showPicker = true }
                    .padding(horizontal = 6.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f, fill = false)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        Text(
                            text = exercise?.name ?: "Exercise",
                            style = MaterialTheme.typography.titleMedium,
                            color = RepsColors.TextPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false),
                        )
                        Icon(
                            imageVector = Icons.Rounded.KeyboardArrowDown,
                            contentDescription = "Switch exercise",
                            tint = RepsColors.TextSecondary,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                    if (exercise != null) {
                        Text(
                            text = exercise.category,
                            style = MaterialTheme.typography.bodySmall,
                            color = RepsColors.TextMuted,
                            maxLines = 1,
                        )
                    }
                }
            }
        }
        HorizontalDivider(color = RepsColors.Border, thickness = 1.dp)

        if (exercise == null) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text("Exercise not found.", color = RepsColors.TextMuted)
            }
        } else {
            ExerciseDeepDiveBody(
                today = today,
                exercise = exercise,
                allSets = allSets,
                bodyMetrics = bodyMetrics,
                onOpenDateInLog = onOpenDateInLog,
            )
        }
    }

    if (showPicker) {
        ExercisePickerModal(
            exercises = exercises,
            allSets = allSets,
            selectedExerciseId = exerciseId,
            onDismiss = { showPicker = false },
            onSelect = { ex ->
                showPicker = false
                onSelectExercise(ex.id)
            },
        )
    }
}

@Composable
private fun ExerciseDeepDiveBody(
    today: LocalDate,
    exercise: ExerciseEntity,
    allSets: List<WorkoutSetWithExercise>,
    bodyMetrics: List<BodyMetricEntity> = emptyList(),
    onOpenDateInLog: ((LocalDate, Long) -> Unit)? = null,
) {
    val keyboardController = LocalSoftwareKeyboardController.current
    val isTimeOnly = exercise.type == ExerciseType.TIME
    val isCardio = exercise.type == ExerciseType.DISTANCE_TIME || isTimeOnly
    val setsForExercise = remember(allSets, exercise.id) {
        allSets.filter { it.exercise.id == exercise.id }.map { it.set }
    }
    val isUnweightedBw = remember(exercise.type, setsForExercise) {
        exercise.type == ExerciseType.BODYWEIGHT_REPS && setsForExercise.all { (it.weightKg ?: 0.0) <= 0.0 }
    }

    var timeframe by rememberSaveable(exercise.id) { mutableStateOf(DeepDiveTimeframe.ALL) }
    var strengthMetric by rememberSaveable(exercise.id, isUnweightedBw) {
        mutableStateOf(if (isUnweightedBw) StrengthChartMetric.MAX_REPS else StrengthChartMetric.EST_1RM)
    }
    var cardioMetric by rememberSaveable(exercise.id, isTimeOnly) {
        mutableStateOf(if (isTimeOnly) CardioChartMetric.DURATION else CardioChartMetric.DISTANCE)
    }
    var expandAllRepMaxes by remember(exercise.id) { mutableStateOf(false) }
    var showFullscreenChart by remember(exercise.id) { mutableStateOf(false) }
    var historyQuery by remember(exercise.id) { mutableStateOf("") }

    val sessionPoints = remember(setsForExercise, bodyMetrics) {
        WorkoutAnalytics.buildExerciseSessionPoints(setsForExercise, bodyMetrics)
    }
    val filteredPoints = remember(sessionPoints, timeframe, today) {
        val days = timeframe.daysBack
        if (days == null) {
            sessionPoints
        } else {
            val cutoff = today.minusDays((days - 1).coerceAtLeast(0))
            sessionPoints.filter { !it.date.isBefore(cutoff) && !it.date.isAfter(today) }
        }
    }
    val hasRelativeStrength = remember(sessionPoints) {
        sessionPoints.any { it.relative1Rm != null }
    }
    val relativeSummary = remember(filteredPoints) {
        WorkoutAnalytics.buildRelativeStrengthSummary(filteredPoints)
    }
    val regression = remember(exercise, setsForExercise, today) {
        WorkoutAnalytics.detectRegression(exercise, setsForExercise, referenceToday = today)
    }
    val lifetime = remember(setsForExercise) {
        WorkoutAnalytics.buildExerciseLifetimeStats(setsForExercise)
    }
    val repMaxGrid = remember(setsForExercise, expandAllRepMaxes) {
        if (expandAllRepMaxes) {
            WorkoutAnalytics.buildRepMaxGrid(setsForExercise, targets = (1..12).toList())
        } else {
            WorkoutAnalytics.buildPreviewRepMaxGrid(setsForExercise)
        }
    }

    val dateFormatter = remember { DateTimeFormatter.ofPattern("MMM d", Locale.US) }
    val fullDateFormatter = remember { DateTimeFormatter.ofPattern("MMM d, yyyy", Locale.US) }

    val chartPoints = remember(filteredPoints, isCardio, strengthMetric, cardioMetric) {
        filteredPoints.mapNotNull { pt ->
            val value: Double = if (isCardio) {
                when (cardioMetric) {
                    CardioChartMetric.DISTANCE -> pt.totalDistanceKm
                    CardioChartMetric.DURATION -> pt.totalDurationSec / 60.0
                    CardioChartMetric.PACE -> pt.paceMinPerKm ?: return@mapNotNull null
                }
            } else {
                when (strengthMetric) {
                    StrengthChartMetric.EST_1RM -> pt.topE1rm
                    StrengthChartMetric.RELATIVE_1RM -> pt.relative1Rm ?: return@mapNotNull null
                    StrengthChartMetric.DOTS -> pt.dotsScore ?: return@mapNotNull null
                    StrengthChartMetric.MAX_WEIGHT -> pt.maxWeightKg
                    StrengthChartMetric.SESSION_VOLUME -> pt.sessionVolumeKg
                    StrengthChartMetric.MAX_REPS -> pt.maxReps.toDouble()
                    StrengthChartMetric.TOTAL_REPS -> pt.totalReps.toDouble()
                    StrengthChartMetric.AVG_WEIGHT -> pt.avgWeightKg
                    StrengthChartMetric.MAX_SET_VOL -> pt.maxSetVolumeKg
                }
            }
            val setLabel = when {
                !isCardio && (strengthMetric == StrengthChartMetric.RELATIVE_1RM || strengthMetric == StrengthChartMetric.DOTS) &&
                    pt.matchedBodyWeightKg != null ->
                    "${formatKgOneDecimal(pt.topE1rm)} kg @ ${formatKgOneDecimal(pt.matchedBodyWeightKg)} kg BW"
                pt.setCount == 1 -> "1 set"
                else -> "${pt.setCount} sets"
            }
            ChartPoint(
                xLabel = pt.date.format(dateFormatter),
                value = value,
                detailLabel = setLabel,
                epochDay = pt.date.toEpochDay(),
            )
        }
    }

    val valueFormatter: (Double) -> String = { v ->
        if (isCardio) {
            when (cardioMetric) {
                CardioChartMetric.DISTANCE -> "${formatDistanceCompact(v)} km"
                CardioChartMetric.DURATION -> String.format(Locale.US, "%.1f min", v)
                CardioChartMetric.PACE -> String.format(Locale.US, "%.2f /km", v)
            }
        } else {
            when (strengthMetric) {
                StrengthChartMetric.RELATIVE_1RM -> String.format(Locale.US, "%.2f× BW", v)
                StrengthChartMetric.DOTS -> String.format(Locale.US, "%.0f DOTS", v)
                StrengthChartMetric.MAX_REPS, StrengthChartMetric.TOTAL_REPS -> "${v.toInt()} reps"
                StrengthChartMetric.SESSION_VOLUME, StrengthChartMetric.MAX_SET_VOL -> formatTonnageCompact(v)
                else -> "${formatKgOneDecimal(v)} kg"
            }
        }
    }
    // Unitless Y-axis ticks (unit shown once in headline/readout) so 3-digit weights never clip and plot stays wide
    val axisFormatter: ((Double) -> String)? = if (isCardio) {
        when (cardioMetric) {
            CardioChartMetric.DISTANCE -> null
            CardioChartMetric.DURATION -> { v -> "${v.toInt()}m" }
            CardioChartMetric.PACE -> { v -> String.format(Locale.US, "%.1f", v) }
        }
    } else {
        when (strengthMetric) {
            StrengthChartMetric.RELATIVE_1RM -> { v -> String.format(Locale.US, "%.2f", v) }
            StrengthChartMetric.DOTS -> { v -> "${v.roundToInt()}" }
            StrengthChartMetric.MAX_REPS, StrengthChartMetric.TOTAL_REPS -> { v -> "${v.toInt()}" }
            StrengthChartMetric.SESSION_VOLUME, StrengthChartMetric.MAX_SET_VOL -> { v ->
                if (v >= 1000.0) {
                    val k = v / 1000.0
                    if (abs(k - k.toInt()) < 0.05) "${k.toInt()}k" else String.format(Locale.US, "%.1fk", k)
                } else {
                    "${v.toInt()}"
                }
            }
            else -> null
        }
    }
    val minAxisStep = if (isCardio) {
        when (cardioMetric) {
            CardioChartMetric.DISTANCE -> 0.1
            CardioChartMetric.DURATION -> 1.0
            CardioChartMetric.PACE -> 0.1
        }
    } else {
        when (strengthMetric) {
            StrengthChartMetric.RELATIVE_1RM -> 0.05
            StrengthChartMetric.DOTS -> 2.0
            StrengthChartMetric.MAX_REPS, StrengthChartMetric.TOTAL_REPS -> 1.0
            StrengthChartMetric.SESSION_VOLUME, StrengthChartMetric.MAX_SET_VOL -> 10.0
            else -> 0.5
        }
    }

    val periodDelta = remember(chartPoints) {
        WorkoutAnalytics.buildChartPeriodDelta(chartPoints.map { it.value })
    }
    val deltaCoreText = remember(periodDelta, chartPoints, isCardio, strengthMetric, cardioMetric) {
        if (periodDelta == null || chartPoints.size < 2) return@remember null
        val firstVal = chartPoints.first().value
        val latestVal = periodDelta.latestValue
        val displayDelta1 = (Math.round(latestVal * 10.0) - Math.round(firstVal * 10.0)) / 10.0
        val sign = if (periodDelta.absoluteDelta >= 0.0) "+" else ""
        val absStr = if (isCardio) {
            when (cardioMetric) {
                CardioChartMetric.DISTANCE -> "${sign}${formatDistanceCompact(periodDelta.absoluteDelta)} km"
                CardioChartMetric.DURATION -> String.format(Locale.US, "%+.1f min", displayDelta1)
                CardioChartMetric.PACE -> String.format(Locale.US, "%+.2f /km", periodDelta.absoluteDelta)
            }
        } else {
            when (strengthMetric) {
                StrengthChartMetric.RELATIVE_1RM -> String.format(Locale.US, "%+.2f×", periodDelta.absoluteDelta)
                StrengthChartMetric.DOTS -> String.format(Locale.US, "%+.1f", periodDelta.absoluteDelta)
                StrengthChartMetric.MAX_REPS, StrengthChartMetric.TOTAL_REPS ->
                    String.format(Locale.US, "%+d reps", periodDelta.absoluteDelta.toInt())
                StrengthChartMetric.SESSION_VOLUME, StrengthChartMetric.MAX_SET_VOL ->
                    if (periodDelta.absoluteDelta < 0.0) {
                        "-${formatTonnageCompact(abs(periodDelta.absoluteDelta))}"
                    } else {
                        "+${formatTonnageCompact(periodDelta.absoluteDelta)}"
                    }
                else -> String.format(Locale.US, "%+.1f kg", displayDelta1)
            }
        }
        val pctPart = periodDelta.percentDelta?.let { String.format(Locale.US, " (%+.0f%%)", it) }.orEmpty()
        "$absStr$pctPart"
    }
    val allTimePeak = remember(sessionPoints, isCardio, strengthMetric, cardioMetric) {
        sessionPoints.mapNotNull { pt ->
            if (isCardio) {
                when (cardioMetric) {
                    CardioChartMetric.DISTANCE -> pt.totalDistanceKm
                    CardioChartMetric.DURATION -> pt.totalDurationSec / 60.0
                    CardioChartMetric.PACE -> pt.paceMinPerKm
                }
            } else {
                when (strengthMetric) {
                    StrengthChartMetric.EST_1RM -> pt.topE1rm
                    StrengthChartMetric.RELATIVE_1RM -> pt.relative1Rm
                    StrengthChartMetric.DOTS -> pt.dotsScore
                    StrengthChartMetric.MAX_WEIGHT -> pt.maxWeightKg
                    StrengthChartMetric.SESSION_VOLUME -> pt.sessionVolumeKg
                    StrengthChartMetric.MAX_REPS -> pt.maxReps.toDouble()
                    StrengthChartMetric.TOTAL_REPS -> pt.totalReps.toDouble()
                    StrengthChartMetric.AVG_WEIGHT -> pt.avgWeightKg
                    StrengthChartMetric.MAX_SET_VOL -> pt.maxSetVolumeKg
                }
            }
        }.let { vals ->
            if (vals.isEmpty()) null
            else if (isCardio && cardioMetric == CardioChartMetric.PACE) vals.min()
            else vals.max()
        }
    }
    val deltaText = remember(deltaCoreText, periodDelta, allTimePeak, timeframe, isCardio, strengthMetric, cardioMetric) {
        val core = deltaCoreText ?: return@remember null
        val delta = periodDelta ?: return@remember core
        val isPace = isCardio && cardioMetric == CardioChartMetric.PACE
        val atAllTimePeak = allTimePeak != null && if (isPace) {
            Math.round(delta.latestValue * 100.0) <= Math.round(allTimePeak * 100.0)
        } else {
            Math.round(delta.latestValue * 10.0) >= Math.round(allTimePeak * 10.0)
        }
        val atPeriodPeak = if (isPace) {
            Math.round(delta.latestValue * 100.0) <= Math.round(delta.minValue * 100.0)
        } else {
            Math.round(delta.latestValue * 10.0) >= Math.round(delta.bestValue * 10.0)
        }
        when {
            atAllTimePeak -> "$core · All-time peak"
            atPeriodPeak && timeframe != DeepDiveTimeframe.ALL -> "$core · Period peak"
            else -> "$core · Peak ${valueFormatter(if (isPace) delta.minValue else delta.bestValue)}"
        }
    }
    val fullscreenDeltaText = remember(deltaCoreText, chartPoints) {
        val core = deltaCoreText ?: return@remember null
        if (chartPoints.size < 2) core else "$core · ${chartPoints.first().xLabel} – ${chartPoints.last().xLabel}"
    }
    val deltaPositive = remember(periodDelta, isCardio, cardioMetric) {
        if (periodDelta == null) null
        else if (isCardio && cardioMetric == CardioChartMetric.PACE) periodDelta.absoluteDelta <= 0.0
        else periodDelta.absoluteDelta >= 0.0
    }

    val intFmt = remember { NumberFormat.getIntegerInstance(Locale.US) }
    val chartCardTitle = remember(isCardio, strengthMetric, cardioMetric) {
        if (isCardio) {
            when (cardioMetric) {
                CardioChartMetric.DISTANCE -> "Distance (km)"
                CardioChartMetric.DURATION -> "Duration (min)"
                CardioChartMetric.PACE -> "Pace (min/km)"
            }
        } else {
            when (strengthMetric) {
                StrengthChartMetric.EST_1RM -> "Est. 1RM (kg)"
                StrengthChartMetric.RELATIVE_1RM -> "Relative Strength (×BW)"
                StrengthChartMetric.DOTS -> "IPF DOTS Score"
                StrengthChartMetric.MAX_WEIGHT -> "Max Weight (kg)"
                StrengthChartMetric.SESSION_VOLUME -> "Session Volume (kg)"
                StrengthChartMetric.MAX_REPS -> "Max Reps"
                StrengthChartMetric.TOTAL_REPS -> "Total Reps"
                StrengthChartMetric.AVG_WEIGHT -> "Avg Weight (kg)"
                StrengthChartMetric.MAX_SET_VOL -> "Best Set Volume (kg)"
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (regression != null) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(8.dp))
                    .background(RepsColors.AlertSubtle)
                    .border(1.dp, RepsColors.Alert.copy(alpha = 0.5f), RoundedCornerShape(8.dp))
                    .padding(horizontal = 12.dp, vertical = 9.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TabularText(
                    text = "Down 2 sessions from 30-day peak (${formatKgOneDecimal(regression.prior30DayPeakE1rm)} kg)",
                    style = MaterialTheme.typography.labelMedium,
                    color = RepsColors.Alert,
                )
            }
        }

        // Cut-Strength Summary Pill (surfaces 1RM / BW & DOTS whenever bodyweight history exists)
        if (!isCardio && !isUnweightedBw && relativeSummary != null) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(8.dp))
                    .background(RepsColors.Surface)
                    .border(1.dp, RepsColors.Border, RoundedCornerShape(8.dp))
                    .clickable {
                        strengthMetric = if (strengthMetric == StrengthChartMetric.RELATIVE_1RM) {
                            StrengthChartMetric.DOTS
                        } else {
                            StrengthChartMetric.RELATIVE_1RM
                        }
                    }
                    .padding(horizontal = 12.dp, vertical = 9.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TabularText(
                    text = String.format(
                        Locale.US,
                        "%.2f× BW · DOTS %.0f",
                        relativeSummary.latestRelative1Rm,
                        relativeSummary.latestDots,
                    ),
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                    color = RepsColors.TextPrimary,
                )
                val relD = relativeSummary.relativeDeltaRatio
                val bwD = relativeSummary.bodyWeightDeltaKg
                val rightTag = if (relD != null && bwD != null && abs(bwD) >= 0.2) {
                    String.format(Locale.US, "%+.2f× while %+.1f kg BW", relD, bwD)
                } else {
                    String.format(Locale.US, "@ %.1f kg BW", relativeSummary.latestBodyWeightKg)
                }
                TabularText(
                    text = rightTag,
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = if (relD != null && relD >= 0.0) RepsColors.Gain else RepsColors.TextSecondary,
                )
            }
        }

        // Large 264.dp Borderless Chart Card with explicit unit title & compact side padding
        FlatCard(contentPadding = PaddingValues(horizontal = 10.dp, vertical = 12.dp)) {
            Text(
                text = chartCardTitle,
                style = MaterialTheme.typography.titleMedium,
                color = RepsColors.TextPrimary,
                modifier = Modifier.padding(horizontal = 4.dp),
            )
            Spacer(modifier = Modifier.height(8.dp))
            LazyRow(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                items(DeepDiveTimeframe.entries, key = { it.name }) { tf ->
                    FlatFilterChip(
                        label = tf.label,
                        selected = timeframe == tf,
                        onClick = { timeframe = tf },
                    )
                }
            }
            Spacer(modifier = Modifier.height(8.dp))
            LazyRow(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                if (isCardio) {
                    val options = if (isTimeOnly) listOf(CardioChartMetric.DURATION) else CardioChartMetric.entries
                    items(options, key = { it.name }) { m ->
                        QuietMetricChip(
                            label = m.label,
                            selected = cardioMetric == m,
                            onClick = { cardioMetric = m },
                            horizontalPadding = 9.dp,
                        )
                    }
                } else {
                    val strengthOptions = when {
                        isUnweightedBw -> listOf(StrengthChartMetric.MAX_REPS, StrengthChartMetric.TOTAL_REPS)
                        hasRelativeStrength -> StrengthChartMetric.entries
                        else -> StrengthChartMetric.entries.filterNot {
                            it == StrengthChartMetric.RELATIVE_1RM || it == StrengthChartMetric.DOTS
                        }
                    }
                    items(strengthOptions, key = { it.name }) { m ->
                        QuietMetricChip(
                            label = m.label,
                            selected = strengthMetric == m,
                            onClick = { strengthMetric = m },
                            horizontalPadding = 8.dp,
                        )
                    }
                }
            }
            Spacer(modifier = Modifier.height(10.dp))
            CleanLineChart(
                points = chartPoints,
                lineColor = RepsColors.Accent,
                valueFormatter = valueFormatter,
                axisFormatter = axisFormatter,
                minAxisStep = minAxisStep,
                chartHeight = 264.dp,
                deltaLabel = deltaText,
                deltaPositive = deltaPositive,
                onExpand = if (chartPoints.isNotEmpty()) ({ showFullscreenChart = true }) else null,
            )
        }

        // Actual Rep Maxes — only for weighted strength lifts (hidden for cardio & unweighted bodyweight)
        if (!isCardio && !isUnweightedBw) {
            FlatCard(contentPadding = PaddingValues(0.dp)) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 14.dp, end = 6.dp, top = 8.dp, bottom = 6.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "Actual Rep Maxes",
                        style = MaterialTheme.typography.titleMedium,
                        color = RepsColors.TextPrimary,
                    )
                    TextButton(
                        onClick = { expandAllRepMaxes = !expandAllRepMaxes },
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                    ) {
                        Text(
                            text = if (expandAllRepMaxes) "Compact" else "All 1–12RM",
                            style = MaterialTheme.typography.labelMedium,
                            color = RepsColors.Accent,
                        )
                    }
                }
                HorizontalDivider(color = RepsColors.Border, thickness = 1.dp)

                if (repMaxGrid.isEmpty()) {
                    Text(
                        text = "No sets logged in the 1–12RM range.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = RepsColors.TextMuted,
                        modifier = Modifier.padding(14.dp),
                    )
                } else {
                    val fontScale = LocalDensity.current.fontScale
                    val colsPerRow = when {
                        expandAllRepMaxes -> 3
                        fontScale > 1.12f -> minOf(repMaxGrid.size, 3)
                        repMaxGrid.size <= 4 -> repMaxGrid.size
                        else -> 3
                    }
                    val rows = repMaxGrid.chunked(colsPerRow)
                    rows.forEachIndexed { rowIdx, rowEntries ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(IntrinsicSize.Min),
                        ) {
                            rowEntries.forEachIndexed { colIdx, entry ->
                                val shortDate = entry.date?.let { raw ->
                                    runCatching { LocalDate.parse(raw).format(dateFormatter) }.getOrDefault(raw)
                                } ?: " "
                                Column(
                                    modifier = Modifier
                                        .weight(1f)
                                        .fillMaxHeight()
                                        .padding(vertical = 10.dp, horizontal = 6.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(2.dp),
                                ) {
                                    Text(
                                        text = "${entry.repTarget}RM",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = RepsColors.TextMuted,
                                    )
                                    TabularText(
                                        text = entry.weightKg?.let { "${formatKgCompact(it)} kg" } ?: "—",
                                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                                        color = if (entry.weightKg != null) RepsColors.TextPrimary else RepsColors.TextMuted,
                                    )
                                    TabularText(
                                        text = shortDate,
                                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                        color = RepsColors.TextMuted,
                                    )
                                }
                                if (colIdx < rowEntries.lastIndex) {
                                    VerticalDivider(color = RepsColors.Border, thickness = 1.dp)
                                }
                            }
                        }
                        if (rowIdx < rows.lastIndex) {
                            HorizontalDivider(color = RepsColors.Border, thickness = 1.dp)
                        }
                    }
                }
            }
        }

        // Lifetime Summary Card
        FlatCard {
            Text(
                text = "Lifetime Summary",
                style = MaterialTheme.typography.titleMedium,
                color = RepsColors.TextPrimary,
            )
            Spacer(modifier = Modifier.height(10.dp))
            if (isCardio) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    LifetimeStatItem("Sessions", lifetime.sessions.toString(), Modifier.weight(1f))
                    if (!isTimeOnly) {
                        LifetimeStatItem("Distance", "${formatDistanceCompact(lifetime.totalDistanceKm)} km", Modifier.weight(1f))
                    }
                    LifetimeStatItem("Duration", FitNotesCsv.formatDurationCompact(lifetime.totalDurationSec), Modifier.weight(1f))
                }
            } else {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    LifetimeStatItem("Sessions", intFmt.format(lifetime.sessions), Modifier.weight(1f))
                    LifetimeStatItem("Sets", intFmt.format(lifetime.totalSets), Modifier.weight(1f))
                    LifetimeStatItem("Total Reps", intFmt.format(lifetime.totalReps), Modifier.weight(1f))
                }
                Spacer(modifier = Modifier.height(10.dp))
                HorizontalDivider(color = RepsColors.Border, thickness = 1.dp)
                Spacer(modifier = Modifier.height(10.dp))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    LifetimeStatItem("Total Volume", formatTonnageCompact(lifetime.lifetimeVolumeKg), Modifier.weight(1f))
                    LifetimeStatItem("Best Set", lifetime.bestSetLabel ?: "—", Modifier.weight(1f))
                    LifetimeStatItem("Per Week", String.format(Locale.US, "%.1f", lifetime.avgSessionsPerWeek), Modifier.weight(1f))
                }
            }
        }

        // History with Search and Per-Session Tonnage
        FlatCard {
            Text(
                text = "History",
                style = MaterialTheme.typography.titleMedium,
                color = RepsColors.TextPrimary,
            )
            Spacer(modifier = Modifier.height(8.dp))
            OutlinedTextField(
                value = historyQuery,
                onValueChange = { historyQuery = it },
                placeholder = { Text("Filter date or note", color = RepsColors.TextMuted) },
                leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null, tint = RepsColors.TextMuted) },
                trailingIcon = if (historyQuery.isNotEmpty()) {
                    {
                        IconButton(onClick = { historyQuery = "" }) {
                            Icon(Icons.Rounded.Close, contentDescription = "Clear filter", tint = RepsColors.TextSecondary)
                        }
                    }
                } else {
                    null
                },
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { keyboardController?.hide() }),
                singleLine = true,
                shape = RoundedCornerShape(8.dp),
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(modifier = Modifier.height(10.dp))

            val groupedByDate = remember(setsForExercise, historyQuery) {
                val q = historyQuery.trim().lowercase()
                setsForExercise
                    .groupBy { it.date }
                    .entries
                    .sortedByDescending { it.key }
                    .filter { (date, sets) ->
                        val pretty = runCatching { LocalDate.parse(date).format(fullDateFormatter) }.getOrDefault(date)
                        q.isEmpty() ||
                            date.contains(q) ||
                            pretty.lowercase().contains(q) ||
                            sets.any { it.comment?.lowercase()?.contains(q) == true }
                    }
            }

            if (groupedByDate.isEmpty()) {
                Text("No matching sessions.", style = MaterialTheme.typography.bodyMedium, color = RepsColors.TextMuted)
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    groupedByDate.take(30).forEachIndexed { sessionIdx, (date, sets) ->
                        val parsed = runCatching { LocalDate.parse(date) }.getOrNull()
                        val prettyDate = when {
                            parsed == null -> date
                            parsed.year == today.year -> parsed.format(dateFormatter)
                            else -> parsed.format(fullDateFormatter)
                        }
                        val sessionVol = sets.sumOf { (it.weightKg ?: 0.0) * (it.reps ?: 0) }
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(6.dp))
                                .then(
                                    if (parsed != null && onOpenDateInLog != null) {
                                        Modifier.clickable { onOpenDateInLog(parsed, exercise.id) }
                                    } else {
                                        Modifier
                                    },
                                )
                                .padding(vertical = 2.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                TabularText(
                                    prettyDate,
                                    MaterialTheme.typography.labelMedium,
                                    color = if (parsed != null && onOpenDateInLog != null) RepsColors.Accent else RepsColors.TextSecondary,
                                )
                                if (sessionVol > 0.0) {
                                    TabularText(
                                        formatKgWithCommas(sessionVol),
                                        MaterialTheme.typography.labelSmall,
                                        color = RepsColors.TextMuted,
                                    )
                                }
                            }
                            sets.forEachIndexed { idx, set ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    val desc = when {
                                        set.reps != null && exercise.type == ExerciseType.BODYWEIGHT_REPS && (set.weightKg ?: 0.0) > 0.0 ->
                                            "${idx + 1}. Bodyweight + ${formatKgCompact(set.weightKg!!)} kg × ${set.reps}"
                                        set.reps != null && (set.weightKg ?: 0.0) > 0.0 ->
                                            "${idx + 1}. ${formatKgCompact(set.weightKg!!)} kg × ${set.reps}"
                                        set.reps != null -> "${idx + 1}. Bodyweight × ${set.reps}"
                                        else -> {
                                            val d = set.distance?.takeIf { it > 0.0 }?.let { "${formatDistanceCompact(it)} ${set.distanceUnit.orEmpty()}".trim() }
                                            val t = set.durationSec?.let(FitNotesCsv::formatDurationCompact)
                                            "${idx + 1}. " + listOfNotNull(d, t).joinToString(" · ")
                                        }
                                    }
                                    TabularText(
                                        text = desc,
                                        style = MaterialTheme.typography.titleMedium.copy(
                                            fontSize = 17.sp,
                                            fontWeight = FontWeight.SemiBold,
                                        ),
                                        color = RepsColors.TextPrimary,
                                    )
                                    if (set.isE1rmPr || set.isWeightPr || set.isRepPr) {
                                        val isCardioOrTimed = exercise.type == ExerciseType.DISTANCE_TIME ||
                                            exercise.type == ExerciseType.TIME
                                        val tag = when {
                                            set.isE1rmPr -> "1RM PR"
                                            set.isWeightPr -> if (isCardioOrTimed) "Dist PR" else "Weight PR"
                                            else -> if (isCardioOrTimed) "Time PR" else "Rep PR"
                                        }
                                        FlatPrTag(label = tag)
                                    }
                                }
                                if (!set.comment.isNullOrBlank()) {
                                    Text(
                                        text = set.comment,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = RepsColors.TextMuted,
                                    )
                                }
                            }
                        }
                        if (sessionIdx < groupedByDate.lastIndex && sessionIdx < 29) {
                            HorizontalDivider(color = RepsColors.Border, thickness = 1.dp)
                        }
                    }
                }
            }
        }
    }

    if (showFullscreenChart) {
        val metricTitle = if (isCardio) cardioMetric.label else strengthMetric.label
        val isPace = isCardio && cardioMetric == CardioChartMetric.PACE
        val fsKpis = if (chartPoints.isNotEmpty() && periodDelta != null) {
            listOf(
                "Start" to valueFormatter(chartPoints.first().value),
                (if (isPace) "Fastest" else "Peak") to valueFormatter(if (isPace) periodDelta.minValue else periodDelta.bestValue),
                "Avg" to valueFormatter(periodDelta.avgValue),
                "Sessions" to chartPoints.size.toString(),
            )
        } else {
            emptyList()
        }
        FullscreenChartDialog(
            title = exercise.name,
            subtitle = "$metricTitle · ${timeframe.label}",
            kpis = fsKpis,
            onDismiss = { showFullscreenChart = false },
            controlsContent = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                        items(DeepDiveTimeframe.entries, key = { it.name }) { tf ->
                            FlatFilterChip(
                                label = tf.label,
                                selected = timeframe == tf,
                                onClick = { timeframe = tf },
                            )
                        }
                    }
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        if (isCardio) {
                            val options = if (isTimeOnly) listOf(CardioChartMetric.DURATION) else CardioChartMetric.entries
                            items(options, key = { it.name }) { m ->
                                QuietMetricChip(
                                    label = m.label,
                                    selected = cardioMetric == m,
                                    onClick = { cardioMetric = m },
                                    horizontalPadding = 8.dp,
                                )
                            }
                        } else {
                            items(StrengthChartMetric.entries, key = { it.name }) { m ->
                                QuietMetricChip(
                                    label = m.label,
                                    selected = strengthMetric == m,
                                    onClick = { strengthMetric = m },
                                    horizontalPadding = 8.dp,
                                )
                            }
                        }
                    }
                }
            },
            footerContent = if (chartPoints.isNotEmpty()) {
                {
                    FlatCard(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(0.dp),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text(
                                text = "All Sessions (${chartPoints.size})",
                                style = MaterialTheme.typography.labelSmall,
                                color = RepsColors.TextMuted,
                            )
                            Text(metricTitle, style = MaterialTheme.typography.labelSmall, color = RepsColors.TextMuted)
                        }
                        HorizontalDivider(color = RepsColors.Border, thickness = 1.dp)
                        val reversedPoints = chartPoints.asReversed()
                        LazyColumn(modifier = Modifier.fillMaxSize()) {
                            itemsIndexed(reversedPoints, key = { i, pt -> "${pt.epochDay ?: pt.xLabel}_$i" }) { idx, pt ->
                                val sessionDateLabel = pt.epochDay?.let { epoch ->
                                    val d = LocalDate.ofEpochDay(epoch)
                                    if (d.year == today.year) d.format(dateFormatter) else d.format(fullDateFormatter)
                                } ?: pt.xLabel
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 12.dp, vertical = 8.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        TabularText(sessionDateLabel, MaterialTheme.typography.bodySmall, color = RepsColors.TextPrimary)
                                        if (pt.detailLabel.isNotBlank()) {
                                            TabularText(pt.detailLabel, MaterialTheme.typography.bodySmall, color = RepsColors.TextMuted)
                                        }
                                    }
                                    TabularText(
                                        text = valueFormatter(pt.value),
                                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                                        color = RepsColors.TextPrimary,
                                    )
                                }
                                if (idx < reversedPoints.lastIndex) {
                                    HorizontalDivider(color = RepsColors.Border, thickness = 1.dp)
                                }
                            }
                        }
                    }
                }
            } else {
                null
            },
        ) { fullHeight ->
            CleanLineChart(
                points = chartPoints,
                lineColor = RepsColors.Accent,
                valueFormatter = valueFormatter,
                axisFormatter = axisFormatter,
                minAxisStep = minAxisStep,
                chartHeight = fullHeight,
                deltaLabel = fullscreenDeltaText,
                deltaPositive = deltaPositive,
                emptyMessage = "No sessions in this timeframe.",
                showHeader = false,
            )
        }
    }
}

@Composable
private fun LifetimeStatItem(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(label, style = MaterialTheme.typography.labelSmall, color = RepsColors.TextMuted, maxLines = 1)
        TabularText(
            text = value,
            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
            color = RepsColors.TextPrimary,
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ExercisePickerModal(
    exercises: List<ExerciseEntity>,
    allSets: List<WorkoutSetWithExercise>,
    selectedExerciseId: Long,
    onDismiss: () -> Unit,
    onSelect: (ExerciseEntity) -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var query by remember { mutableStateOf("") }
    var selectedCategory by remember { mutableStateOf<String?>(null) }
    val sessionsByEx = remember(allSets) {
        allSets.groupBy { it.exercise.id }.mapValues { (_, list) -> list.map { it.set.date }.distinct().size }
    }
    val filtered = remember(exercises, query, selectedCategory, sessionsByEx) {
        val q = query.trim().lowercase()
        exercises
            .filter { ex ->
                val catOk = selectedCategory == null || ex.category.equals(selectedCategory, ignoreCase = true)
                val qOk = q.isEmpty() || ex.name.lowercase().contains(q) || ex.category.lowercase().contains(q)
                catOk && qOk
            }
            .sortedWith(
                compareByDescending<ExerciseEntity> { (sessionsByEx[it.id] ?: 0) > 0 }
                    .thenByDescending { sessionsByEx[it.id] ?: 0 }
                    .thenBy { it.name.lowercase(Locale.ROOT) },
            )
    }

    val keyboardController = LocalSoftwareKeyboardController.current
    RepsModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clearFocusOnTap()
                .navigationBarsPadding()
                .imePadding()
                .padding(bottom = 20.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(
                text = "Select Exercise",
                style = MaterialTheme.typography.headlineSmall,
                color = RepsColors.TextPrimary,
                modifier = Modifier.padding(horizontal = 16.dp),
            )
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                placeholder = { Text("Search exercises", color = RepsColors.TextMuted) },
                leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                trailingIcon = if (query.isNotEmpty()) {
                    {
                        IconButton(onClick = { query = "" }) {
                            Icon(Icons.Rounded.Close, contentDescription = "Clear search", tint = RepsColors.TextSecondary)
                        }
                    }
                } else {
                    null
                },
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { keyboardController?.hide() }),
                singleLine = true,
                shape = RoundedCornerShape(8.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
            )
            LazyRow(
                modifier = Modifier.fillMaxWidth(),
                contentPadding = PaddingValues(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                item(key = "stats_pick_all") {
                    FlatFilterChip(label = "All", selected = selectedCategory == null, onClick = { selectedCategory = null })
                }
                items(MuscleGroupColors.StandardCategories, key = { it }) { cat ->
                    FlatFilterChip(
                        label = cat,
                        selected = selectedCategory == cat,
                        onClick = { selectedCategory = if (selectedCategory == cat) null else cat },
                    )
                }
            }
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f, fill = false)
                    .padding(horizontal = 16.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(RepsColors.Canvas)
                    .border(1.dp, RepsColors.Border, RoundedCornerShape(8.dp)),
            ) {
                items(filtered, key = { it.id }) { ex ->
                    val count = sessionsByEx[ex.id] ?: 0
                    val isCurrent = ex.id == selectedExerciseId
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(if (isCurrent) RepsColors.SurfaceRaised else RepsColors.Canvas)
                            .clickable { onSelect(ex) }
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = ex.name,
                                style = MaterialTheme.typography.bodyLarge,
                                color = if (isCurrent) RepsColors.Accent else RepsColors.TextPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = if (count == 0) "${ex.category} · Not logged" else if (count == 1) "${ex.category} · 1 session" else "${ex.category} · $count sessions",
                                style = MaterialTheme.typography.bodySmall,
                                color = RepsColors.TextMuted,
                            )
                        }
                    }
                    HorizontalDivider(color = RepsColors.Border, thickness = 1.dp)
                }
            }
        }
    }
}

@Composable
private fun CutBlockIntelligenceCard(
    intel: com.cutstepssync.domain.analytics.CutBlockIntelligence,
) {
    FlatCard(contentPadding = PaddingValues(12.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "Block Signals",
                style = MaterialTheme.typography.titleSmall,
                color = RepsColors.TextPrimary,
            )
            TabularText(
                text = intel.windowLabel,
                style = MaterialTheme.typography.labelSmall,
                color = RepsColors.TextMuted,
            )
        }
        Spacer(modifier = Modifier.height(6.dp))

        val chips = buildList {
            intel.weightDeltaKg?.let { delta ->
                val rate = intel.weeklyRateKg?.let { String.format(Locale.US, " (%+.2f/wk)", it) }.orEmpty()
                add(String.format(Locale.US, "BW %+.1f kg%s", delta, rate))
            }
            if (intel.evaluatedLiftsCount > 0) {
                val pct = intel.avgRelStrengthPctDelta?.let { String.format(Locale.US, " · %+.1f%%", it) }.orEmpty()
                add("${intel.retainedLiftsCount}/${intel.evaluatedLiftsCount} lifts held Rel. 1RM$pct")
            }
            intel.avgSleepHours?.let { sl ->
                add(String.format(Locale.US, "Sleep %.1fh avg", sl))
            }
            intel.avgCaloriesKcal?.let { kcal ->
                val prot = intel.avgProteinGrams?.let { String.format(Locale.US, " · %.0fg P", it) }.orEmpty()
                add("$kcal kcal$prot")
            }
        }

        if (chips.isNotEmpty()) {
            @OptIn(ExperimentalLayoutApi::class)
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                chips.forEach { label ->
                    TabularText(
                        text = label,
                        style = MaterialTheme.typography.labelSmall,
                        color = RepsColors.TextPrimary,
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(RepsColors.SurfaceRaised)
                            .border(1.dp, RepsColors.Border, RoundedCornerShape(6.dp))
                            .padding(horizontal = 8.dp, vertical = 4.dp),
                    )
                }
            }
        }

        intel.sleepPerformanceNote?.let { note ->
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = note,
                style = MaterialTheme.typography.bodySmall,
                color = RepsColors.TextSecondary,
            )
        }
        intel.fatigueNote?.let { note ->
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = note,
                style = MaterialTheme.typography.bodySmall,
                color = RepsColors.Alert,
            )
        }
    }
}
