package com.cutstepssync.ui.screens

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.cutstepssync.data.csv.FitNotesCsv
import com.cutstepssync.data.db.WorkoutSetWithExercise
import com.cutstepssync.domain.analytics.WorkoutAnalytics
import com.cutstepssync.domain.analytics.WorkoutTimeAndText
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.AnnotatedString
import com.cutstepssync.ui.components.ContextActionItem
import com.cutstepssync.ui.components.ContextActionSheet
import com.cutstepssync.ui.components.FlatCard
import com.cutstepssync.ui.components.FlatPrTag
import com.cutstepssync.ui.components.TabularText
import com.cutstepssync.ui.components.formatDistanceCompact
import com.cutstepssync.ui.components.formatKgCompact
import com.cutstepssync.ui.components.formatTonnageCompact
import com.cutstepssync.ui.theme.MuscleGroupColors
import com.cutstepssync.ui.theme.RepsColors
import com.cutstepssync.ui.theme.RepsIcons
import kotlinx.coroutines.launch
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.Locale

private const val MONTH_PAGER_CENTER = 120

@Composable
fun CalendarScreen(
    today: LocalDate,
    allSets: List<WorkoutSetWithExercise>,
    selectedDate: LocalDate,
    activeTemplateNameByDate: Map<String, String> = emptyMap(),
    onOpenInLog: (LocalDate) -> Unit,
    onOpenExerciseInLog: (LocalDate, Long) -> Unit = { date, _ -> onOpenInLog(date) },
    onOpenSettings: () -> Unit = {},
    onShowMessage: (String) -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val anchorMonthStr = rememberSaveable { YearMonth.from(today).toString() }
    val anchorMonth = remember(anchorMonthStr) { YearMonth.parse(anchorMonthStr) }
    val currentMonth = remember(today) { YearMonth.from(today) }

    val initialMonthPage = remember(anchorMonth, selectedDate) {
        (MONTH_PAGER_CENTER + ChronoUnit.MONTHS.between(anchorMonth, YearMonth.from(selectedDate)).toInt())
            .coerceIn(0, MONTH_PAGER_CENTER * 2)
    }
    val pagerState = rememberPagerState(
        initialPage = initialMonthPage,
        pageCount = { MONTH_PAGER_CENTER * 2 + 1 },
    )
    val scope = rememberCoroutineScope()
    var previewDateStr by rememberSaveable { mutableStateOf(selectedDate.toString()) }
    var lastObservedSelectedDate by rememberSaveable { mutableStateOf(selectedDate.toString()) }
    val previewDate = remember(previewDateStr) { runCatching { LocalDate.parse(previewDateStr) }.getOrDefault(today) }
    var categoryFilter by rememberSaveable { mutableStateOf<String?>(null) }
    var inspectingNotes by remember { mutableStateOf<Pair<String, List<String>>?>(null) }
    var contextDay by remember { mutableStateOf<LocalDate?>(null) }
    val haptic = LocalHapticFeedback.current
    val clipboardManager = LocalClipboardManager.current
    val allCategories = remember(allSets) {
        (MuscleGroupColors.StandardCategories + allSets.map { it.exercise.category })
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .distinctBy { it.lowercase(Locale.ROOT) }
    }

    val displayedMonth = remember(pagerState.currentPage, anchorMonth) {
        anchorMonth.plusMonths((pagerState.currentPage - MONTH_PAGER_CENTER).toLong())
    }

    // Only snap calendar month when selectedDate genuinely changes (not on config/rotation recreation)
    LaunchedEffect(selectedDate) {
        val nextKey = selectedDate.toString()
        if (nextKey != lastObservedSelectedDate) {
            lastObservedSelectedDate = nextKey
            previewDateStr = nextKey
            val targetPage = (MONTH_PAGER_CENTER + ChronoUnit.MONTHS.between(anchorMonth, YearMonth.from(selectedDate)).toInt())
                .coerceIn(0, MONTH_PAGER_CENTER * 2)
            if (pagerState.currentPage != targetPage) {
                pagerState.scrollToPage(targetPage)
            }
        }
    }

    val filteredSets = remember(allSets, categoryFilter) {
        if (categoryFilter == null) allSets
        else allSets.filter { it.exercise.category.equals(categoryFilter, ignoreCase = true) }
    }
    val setsByDate = remember(filteredSets) { filteredSets.groupBy { it.set.date } }
    val allSetsByDate = remember(allSets) { allSets.groupBy { it.set.date } }

    val monthPrefix = remember(displayedMonth) { displayedMonth.toString() }
    val monthSets = remember(filteredSets, monthPrefix) {
        filteredSets.filter { it.set.date.startsWith(monthPrefix) }
    }
    val monthSessions = remember(monthSets) { monthSets.map { it.set.date }.distinct().size }
    val monthTonnage = remember(monthSets) {
        monthSets.sumOf { (it.set.weightKg ?: 0.0) * (it.set.reps ?: 0) }
    }
    val streakWeeks = remember(allSets, today) { WorkoutAnalytics.activeWeeklyStreak(allSets, today) }

    val worldEvents = com.cutstepssync.ui.theme.LocalWorldEventState.current
    Column(
        modifier = modifier
            .fillMaxSize()
            .nestedScroll(worldEvents.scrollConnection)
            .background(RepsColors.ScreenBackground)
            .verticalScroll(rememberScrollState())
            .padding(vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        // Month Switcher Row
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = displayedMonth.format(DateTimeFormatter.ofPattern("MMMM yyyy", Locale.US)),
                style = MaterialTheme.typography.headlineSmall,
                color = RepsColors.TextPrimary,
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (displayedMonth != currentMonth) {
                    Box(
                        modifier = Modifier
                            .heightIn(min = 28.dp)
                            .clip(RoundedCornerShape(6.dp))
                            .background(RepsColors.Surface)
                            .border(1.dp, RepsColors.BorderStrong, RoundedCornerShape(6.dp))
                            .clickable {
                                previewDateStr = today.toString()
                                val todayMonthPage = (MONTH_PAGER_CENTER + ChronoUnit.MONTHS.between(anchorMonth, currentMonth).toInt())
                                    .coerceIn(0, MONTH_PAGER_CENTER * 2)
                                scope.launch { pagerState.animateScrollToPage(todayMonthPage) }
                            }
                            .padding(horizontal = 8.dp, vertical = 4.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text("Today", style = MaterialTheme.typography.labelSmall, color = RepsColors.Accent)
                    }
                    Spacer(modifier = Modifier.width(4.dp))
                }
                IconButton(
                    onClick = {
                        scope.launch {
                            pagerState.animateScrollToPage((pagerState.currentPage - 1).coerceAtLeast(0))
                        }
                    },
                    modifier = Modifier.size(38.dp),
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowLeft,
                        contentDescription = "Previous month",
                        tint = RepsColors.TextSecondary,
                    )
                }
                IconButton(
                    onClick = {
                        scope.launch {
                            pagerState.animateScrollToPage(
                                (pagerState.currentPage + 1).coerceAtMost(MONTH_PAGER_CENTER * 2),
                            )
                        }
                    },
                    modifier = Modifier.size(38.dp),
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                        contentDescription = "Next month",
                        tint = RepsColors.TextSecondary,
                    )
                }
                IconButton(
                    onClick = onOpenSettings,
                    modifier = Modifier.size(38.dp),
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

        // Edge-to-edge Muscle Filter Strip with matching 2.dp horizontal color bars (serves as live calendar legend!)
        LazyRow(
            modifier = Modifier.fillMaxWidth(),
            contentPadding = PaddingValues(horizontal = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            item(key = "cal_all") {
                CalendarMuscleChip(
                    label = "All",
                    barColor = Color.Transparent,
                    selected = categoryFilter == null,
                    onClick = { categoryFilter = null },
                )
            }
            items(allCategories, key = { it }) { cat ->
                CalendarMuscleChip(
                    label = cat,
                    barColor = MuscleGroupColors.colorFor(cat),
                    selected = categoryFilter == cat,
                    onClick = { categoryFilter = if (categoryFilter == cat) null else cat },
                )
            }
        }

        // Single-row monthly summary (equal primary contrast for month stats, labeled global streak)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(RepsColors.Surface)
                .border(1.dp, RepsColors.Border, RoundedCornerShape(8.dp))
                .padding(horizontal = 14.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            val sessLabel = if (monthSessions == 1) "1 session" else "$monthSessions sessions"
            TabularText(sessLabel, MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium), color = RepsColors.TextPrimary)
            TabularText(formatTonnageCompact(monthTonnage), MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium), color = RepsColors.TextPrimary)
            val streakLabel = if (streakWeeks == 1) "1-week streak" else "$streakWeeks-week streak"
            TabularText(streakLabel, MaterialTheme.typography.labelMedium, color = RepsColors.Accent)
        }

        // Flat Calendar Grid
        FlatCard(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp),
            contentPadding = PaddingValues(10.dp),
        ) {
            Row(modifier = Modifier.fillMaxWidth()) {
                listOf("Mon", "Tue", "Wed", "Thu", "Fri", "Sat", "Sun").forEach { day ->
                    Text(
                        text = day,
                        style = MaterialTheme.typography.labelSmall,
                        color = RepsColors.TextMuted,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
            Spacer(modifier = Modifier.height(8.dp))

            HorizontalPager(
                state = pagerState,
                modifier = Modifier.fillMaxWidth(),
            ) { page ->
                val month = anchorMonth.plusMonths((page - MONTH_PAGER_CENTER).toLong())
                MonthGrid(
                    month = month,
                    today = today,
                    selectedDate = previewDate,
                    setsByDate = setsByDate,
                    onSelectDate = { d ->
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        previewDateStr = d.toString()
                    },
                    onLongPressDate = { d ->
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        previewDateStr = d.toString()
                        contextDay = d
                    },
                )
            }
        }

        // Day Preview Card
        val previewAllSets = allSetsByDate[previewDate.toString()].orEmpty()
        DayPreviewCard(
            date = previewDate,
            today = today,
            daySets = (if (categoryFilter == null) allSetsByDate else setsByDate)[previewDate.toString()].orEmpty(),
            activeCategoryFilter = categoryFilter,
            onInspectNotes = { exName, notes -> inspectingNotes = exName to notes },
            onOpenExerciseInLog = { exId -> onOpenExerciseInLog(previewDate, exId) },
            onCopyWorkout = if (previewAllSets.isNotEmpty()) {
                {
                    val text = WorkoutTimeAndText.formatDayWorkoutAsText(
                        date = previewDate,
                        daySets = previewAllSets,
                        templateName = activeTemplateNameByDate[previewDate.toString()],
                    )
                    clipboardManager.setText(AnnotatedString(text))
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onShowMessage("Copied workout to clipboard")
                }
            } else {
                null
            },
            onOpenInLog = { onOpenInLog(previewDate) },
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp),
        )
    }

    contextDay?.let { targetDate ->
        val daySetsForContext = allSetsByDate[targetDate.toString()].orEmpty()
        val dayCount = daySetsForContext.size
        val pattern = if (targetDate.year == today.year) "EEE, MMM d" else "EEE, MMM d, yyyy"
        val title = targetDate.format(DateTimeFormatter.ofPattern(pattern, Locale.US))
        val timeWindow = WorkoutTimeAndText.formatSameDayTimeWindow(
            targetDate.toString(),
            daySetsForContext.map { it.set.timestamp },
        )
        ContextActionSheet(
            title = title,
            subtitle = listOfNotNull(
                if (dayCount == 0) "No sets logged" else "$dayCount sets logged",
                timeWindow,
            ).joinToString(" · "),
            onDismiss = { contextDay = null },
            actions = buildList {
                add(
                    ContextActionItem(
                        label = if (dayCount > 0) "Open Workout in Log" else "Log Workout on This Day",
                        icon = RepsIcons.FitnessCenter,
                        onClick = { onOpenInLog(targetDate) },
                    ),
                )
                if (dayCount > 0) {
                    add(
                        ContextActionItem(
                            label = "Copy Workout as Text",
                            icon = RepsIcons.ContentCopy,
                            onClick = {
                                val text = WorkoutTimeAndText.formatDayWorkoutAsText(
                                    date = targetDate,
                                    daySets = daySetsForContext,
                                    templateName = activeTemplateNameByDate[targetDate.toString()],
                                )
                                clipboardManager.setText(AnnotatedString(text))
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onShowMessage("Copied workout to clipboard")
                            },
                        ),
                    )
                }
            },
        )
    }

    inspectingNotes?.let { (exerciseName, notes) ->
        AlertDialog(
            onDismissRequest = { inspectingNotes = null },
            containerColor = RepsColors.Surface,
            title = { Text(exerciseName, style = MaterialTheme.typography.titleMedium) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    notes.forEach { note ->
                        Text(note, style = MaterialTheme.typography.bodyMedium, color = RepsColors.TextSecondary)
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { inspectingNotes = null }) {
                    Text("Close", color = RepsColors.Accent)
                }
            },
        )
    }
}

@Composable
private fun CalendarMuscleChip(
    label: String,
    barColor: Color,
    selected: Boolean,
    onClick: () -> Unit,
) {
    Column(
        modifier = Modifier
            .heightIn(min = 34.dp)
            .clip(RoundedCornerShape(6.dp))
            .background(if (selected) RepsColors.AccentSubtle else RepsColors.Surface)
            .border(
                width = 1.dp,
                color = if (selected) RepsColors.Accent else RepsColors.Border,
                shape = RoundedCornerShape(6.dp),
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(3.dp, Alignment.CenterVertically),
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium.copy(fontSize = 12.sp),
            color = if (selected) RepsColors.Accent else RepsColors.TextSecondary,
            maxLines = 1,
        )
        Box(
            modifier = Modifier
                .width(20.dp)
                .height(2.5.dp)
                .clip(RoundedCornerShape(1.dp))
                .background(barColor),
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun MonthGrid(
    month: YearMonth,
    today: LocalDate,
    selectedDate: LocalDate,
    setsByDate: Map<String, List<WorkoutSetWithExercise>>,
    onSelectDate: (LocalDate) -> Unit,
    onLongPressDate: (LocalDate) -> Unit = {},
) {
    val firstDay = month.atDay(1)
    val leadingBlanks = (firstDay.dayOfWeek.value - DayOfWeek.MONDAY.value + 7) % 7
    val totalDays = month.lengthOfMonth()
    val weekRows = ((leadingBlanks + totalDays + 6) / 7).coerceIn(4, 6)

    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        repeat(weekRows) { row ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                repeat(7) { col ->
                    val dayNumber = row * 7 + col - leadingBlanks + 1
                    if (dayNumber !in 1..totalDays) {
                        Spacer(modifier = Modifier.weight(1f).height(48.dp))
                    } else {
                        val date = month.atDay(dayNumber)
                        val daySets = setsByDate[date.toString()].orEmpty()
                        val groupColors = daySets
                            .map { it.exercise.category }
                            .distinct()
                            .take(4)
                            .map { MuscleGroupColors.colorFor(it) }
                        val isToday = date == today
                        val isSelected = date == selectedDate

                        val bg = when {
                            isSelected -> RepsColors.SurfaceRaised
                            daySets.isNotEmpty() -> RepsColors.Canvas
                            else -> Color.Transparent
                        }
                        val border = when {
                            isSelected -> RepsColors.Accent
                            isToday -> RepsColors.TextPrimary.copy(alpha = 0.85f)
                            daySets.isNotEmpty() -> RepsColors.Border
                            else -> Color.Transparent
                        }

                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .clip(RoundedCornerShape(6.dp))
                                .background(bg)
                                .then(
                                    if (border != Color.Transparent) {
                                        Modifier.border(1.dp, border, RoundedCornerShape(6.dp))
                                    } else {
                                        Modifier
                                    },
                                )
                                .combinedClickable(
                                    onClick = { onSelectDate(date) },
                                    onLongClick = { onLongPressDate(date) },
                                )
                                .padding(horizontal = 4.dp, vertical = 6.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.SpaceBetween,
                        ) {
                            TabularText(
                                text = dayNumber.toString(),
                                style = MaterialTheme.typography.bodySmall.copy(
                                    fontWeight = if (isSelected || isToday || daySets.isNotEmpty()) {
                                        FontWeight.SemiBold
                                    } else {
                                        FontWeight.Normal
                                    },
                                ),
                                color = when {
                                    isSelected -> RepsColors.Accent
                                    isToday -> RepsColors.TextPrimary
                                    daySets.isNotEmpty() -> RepsColors.TextPrimary
                                    else -> RepsColors.TextMuted
                                },
                            )
                            if (groupColors.isNotEmpty()) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                                ) {
                                    groupColors.forEach { barColor ->
                                        Box(
                                            modifier = Modifier
                                                .weight(1f)
                                                .height(2.5.dp)
                                                .background(barColor, RoundedCornerShape(1.dp)),
                                        )
                                    }
                                }
                            } else {
                                Spacer(modifier = Modifier.height(2.5.dp))
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DayPreviewCard(
    date: LocalDate,
    today: LocalDate,
    daySets: List<WorkoutSetWithExercise>,
    activeCategoryFilter: String? = null,
    onInspectNotes: (String, List<String>) -> Unit,
    onOpenExerciseInLog: (Long) -> Unit = {},
    onCopyWorkout: (() -> Unit)? = null,
    onOpenInLog: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val grouped = remember(daySets) { daySets.groupBy { it.exercise } }
    val dateKey = remember(date) { date.toString() }
    val dayTimeWindow = remember(dateKey, daySets) {
        WorkoutTimeAndText.formatSameDayTimeWindow(dateKey, daySets.map { it.set.timestamp })
    }
    val dateLabel = remember(date, today) {
        val pattern = if (date.year == today.year) "EEE, MMM d" else "EEE, MMM d, yyyy"
        date.format(DateTimeFormatter.ofPattern(pattern, Locale.US))
    }

    FlatCard(modifier = modifier, contentPadding = PaddingValues(14.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = dateLabel,
                    style = MaterialTheme.typography.titleMedium,
                    color = RepsColors.TextPrimary,
                )
                if (dayTimeWindow != null) {
                    TabularText(
                        text = dayTimeWindow,
                        style = MaterialTheme.typography.bodySmall,
                        color = RepsColors.TextMuted,
                    )
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (onCopyWorkout != null) {
                    IconButton(
                        onClick = onCopyWorkout,
                        modifier = Modifier.size(40.dp),
                    ) {
                        Icon(
                            imageVector = RepsIcons.ContentCopy,
                            contentDescription = "Copy workout as text",
                            tint = RepsColors.TextSecondary,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
                TextButton(onClick = onOpenInLog) {
                    Text("Open in Log", color = RepsColors.Accent, fontWeight = FontWeight.SemiBold)
                }
            }
        }

        if (grouped.isEmpty()) {
            Text(
                text = if (activeCategoryFilter != null) {
                    "No $activeCategoryFilter exercises logged"
                } else {
                    "Rest day"
                },
                style = MaterialTheme.typography.bodyMedium,
                color = RepsColors.TextMuted,
            )
        } else {
            HorizontalDivider(color = RepsColors.Border, thickness = 1.dp)
            Spacer(modifier = Modifier.height(6.dp))
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                grouped.entries.forEachIndexed { idx, (exercise, items) ->
                    val hasPr = items.any { it.set.isWeightPr || it.set.isRepPr || it.set.isE1rmPr }
                    val topSummary = formatTopSetSummary(items)
                    val comments = items.mapNotNull { it.set.comment }.distinct()
                    val catColor = MuscleGroupColors.colorFor(exercise.category)

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .clip(RoundedCornerShape(6.dp))
                            .clickable { onOpenExerciseInLog(exercise.id) }
                            .padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(2.dp),
                        ) {
                            Text(
                                text = exercise.name,
                                style = MaterialTheme.typography.titleSmall,
                                color = RepsColors.TextPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            val setWord = if (items.size == 1) "1 set" else "${items.size} sets"
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Text(
                                    text = exercise.category,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = catColor.copy(alpha = 0.90f),
                                    maxLines = 1,
                                )
                                val exStartTime = items.map { it.set.timestamp }
                                    .mapNotNull { WorkoutTimeAndText.formatSameDayClockTime(dateKey, it) }
                                    .minOrNull()
                                TabularText(
                                    text = buildString {
                                        append("· $setWord · $topSummary")
                                        if (exStartTime != null) append(" · $exStartTime")
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = RepsColors.TextSecondary,
                                    maxLines = 1,
                                )
                            }
                        }
                        if (comments.isNotEmpty() || hasPr) {
                            Spacer(modifier = Modifier.width(8.dp))
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                if (comments.isNotEmpty()) {
                                    IconButton(
                                        onClick = { onInspectNotes(exercise.name, comments) },
                                        modifier = Modifier.size(40.dp),
                                    ) {
                                        Icon(
                                            imageVector = RepsIcons.Chat,
                                            contentDescription = "View session note",
                                            tint = RepsColors.Accent,
                                            modifier = Modifier.size(16.dp),
                                        )
                                    }
                                }
                                if (hasPr) {
                                    FlatPrTag(label = "PR")
                                }
                            }
                        }
                    }
                    if (idx < grouped.size - 1) {
                        HorizontalDivider(color = RepsColors.Border, thickness = 1.dp)
                    }
                }
            }
        }
    }
}

private fun formatTopSetSummary(items: List<WorkoutSetWithExercise>): String {
    val exerciseType = items.firstOrNull()?.exercise?.type
    val weighted = items.filter { (it.set.reps ?: 0) > 0 }
    if (weighted.isNotEmpty()) {
        val top = if (exerciseType == com.cutstepssync.data.db.ExerciseType.BODYWEIGHT_REPS) {
            weighted.maxWithOrNull(compareBy({ it.set.weightKg ?: 0.0 }, { it.set.reps ?: 0 }))?.set
                ?: weighted.first().set
        } else {
            weighted.maxByOrNull {
                WorkoutAnalytics.estimate1Rm(it.set.weightKg ?: 0.0, it.set.reps ?: 0)
            }?.set ?: weighted.first().set
        }
        val w = top.weightKg ?: 0.0
        return when {
            exerciseType == com.cutstepssync.data.db.ExerciseType.BODYWEIGHT_REPS && w > 0.0 ->
                "Bodyweight + ${formatKgCompact(w)} kg × ${top.reps}"
            w > 0.0 -> "${formatKgCompact(w)} kg × ${top.reps}"
            else -> "Bodyweight × ${top.reps}"
        }
    }
    val cardio = items.last().set
    val dist = cardio.distance?.takeIf { it > 0.0 }?.let { "${formatDistanceCompact(it)} ${cardio.distanceUnit.orEmpty()}".trim() }
    val dur = cardio.durationSec?.let(FitNotesCsv::formatDurationCompact)
    return listOfNotNull(dist, dur).joinToString(" · ").ifEmpty { "Logged" }
}
