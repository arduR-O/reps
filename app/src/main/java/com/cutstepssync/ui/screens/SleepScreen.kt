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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.cutstepssync.data.db.BodyMetricEntity
import com.cutstepssync.domain.sleep.SleepInferenceEngine
import com.cutstepssync.ui.components.CustomNumericValueDialog
import com.cutstepssync.ui.components.ContextActionItem
import com.cutstepssync.ui.components.ContextActionSheet
import com.cutstepssync.ui.components.FlatCard
import com.cutstepssync.ui.components.FullscreenChartDialog
import com.cutstepssync.ui.components.LabeledNumericBox
import com.cutstepssync.ui.components.SleepBarEntry
import com.cutstepssync.ui.components.SleepDurationBarChart
import com.cutstepssync.ui.components.TabularText
import com.cutstepssync.ui.theme.RepsColors
import com.cutstepssync.ui.theme.RepsIcons
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

@Composable
fun SleepTrackerScreen(
    today: LocalDate,
    bodyMetrics: List<BodyMetricEntity>,
    hasUsageAccess: Boolean,
    fallAsleepOffsetMinutes: Int,
    sleepTargetHours: Double = 7.5,
    onBack: () -> Unit,
    onOpenSettings: (() -> Unit)? = null,
    onEnableUsageAccess: () -> Unit,
    onSelectFallAsleepOffset: (Int) -> Unit,
    onSelectSleepTargetHours: (Double) -> Unit = {},
    onRecalculateAutoSleep: (() -> Unit)? = null,
    onSaveManualSleep: (date: String, hours: Double, startMinutes: Int?, endMinutes: Int?) -> Unit,
    onClearSleep: (date: String, reRunAuto: Boolean) -> Unit = { _, _ -> },
    modifier: Modifier = Modifier,
) {
    var rangeDays by rememberSaveable { mutableStateOf(14) }
    var editingDate by remember { mutableStateOf<LocalDate?>(null) }
    var editingDateAdjustable by remember { mutableStateOf(false) }
    var contextSleepRecord by remember { mutableStateOf<BodyMetricEntity?>(null) }
    var showFullscreenChart by remember { mutableStateOf(false) }
    var showAllNights by remember { mutableStateOf(false) }
    var expandSleepSettings by remember { mutableStateOf(false) }
    val haptic = LocalHapticFeedback.current

    val todayKey = today.toString()
    val metricsByDate = remember(bodyMetrics) { bodyMetrics.associateBy { it.date } }
    val sleepRecords = remember(bodyMetrics) {
        bodyMetrics.filter { it.sleepHours != null }.sortedBy { it.date }
    }
    val stats = remember(bodyMetrics, today) {
        SleepInferenceEngine.computeSummaryStats(bodyMetrics, today)
    }

    val shortDateFmt = remember { DateTimeFormatter.ofPattern("MMM d", Locale.US) }
    val logDateFmt = remember { DateTimeFormatter.ofPattern("EEE, MMM d", Locale.US) }

    val chartEntries = remember(sleepRecords, rangeDays, today) {
        val cutoff = today.minusDays(rangeDays.toLong() - 1).toString()
        sleepRecords
            .filter { it.date >= cutoff && it.date <= todayKey }
            .mapNotNull { rec ->
                val hrs = rec.sleepHours ?: return@mapNotNull null
                val parsed = runCatching { LocalDate.parse(rec.date) }.getOrNull() ?: return@mapNotNull null
                val window = formatSleepWindow(rec.sleepStartMinutes, rec.sleepEndMinutes)
                SleepBarEntry(
                    dateKey = rec.date,
                    dateLabel = parsed.format(shortDateFmt),
                    hours = hrs,
                    windowLabel = window,
                    isAuto = rec.sleepSource == "AUTO",
                )
            }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(RepsColors.ScreenBackground),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .padding(horizontal = 4.dp, vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onBack) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = "Back",
                        tint = RepsColors.TextPrimary,
                    )
                }
                Text(
                    text = "Sleep",
                    style = MaterialTheme.typography.titleLarge,
                    color = RepsColors.TextPrimary,
                )
            }
            TextButton(
                onClick = {
                    editingDate = today
                    editingDateAdjustable = true
                },
            ) {
                Text("Log Night", color = RepsColors.Accent, fontWeight = FontWeight.SemiBold)
            }
        }
        HorizontalDivider(color = RepsColors.Border, thickness = 1.dp)

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (!hasUsageAccess) {
                FlatCard(contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                text = "Automatic Sleep Detection",
                                style = MaterialTheme.typography.titleSmall,
                                color = RepsColors.TextPrimary,
                            )
                            Text(
                                text = "Infers overnight sleep from screen-off & morning steps.",
                                style = MaterialTheme.typography.bodySmall,
                                color = RepsColors.TextMuted,
                            )
                        }
                        Spacer(modifier = Modifier.width(10.dp))
                        androidx.compose.material3.OutlinedButton(
                            onClick = onEnableUsageAccess,
                            shape = RoundedCornerShape(8.dp),
                            border = androidx.compose.foundation.BorderStroke(1.dp, RepsColors.Accent.copy(alpha = 0.75f)),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                            modifier = Modifier.heightIn(min = 38.dp),
                        ) {
                            Text("Enable", color = RepsColors.Accent, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            }

            // Uniform left-aligned 3-column summary strip (leads cleanly without repeating last night 3x)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(RepsColors.Surface)
                    .border(1.dp, RepsColors.Border, RoundedCornerShape(10.dp))
                    .padding(horizontal = 14.dp, vertical = 12.dp),
            ) {
                SleepKpiCell(
                    label = "7-Day Avg",
                    value = stats.sevenDayAvgHours?.let { String.format(Locale.US, "%.1f h", it) } ?: "—",
                    modifier = Modifier.weight(1f),
                )
                SleepKpiCell(
                    label = "Avg Bedtime",
                    value = SleepInferenceEngine.formatMinutesOfDay(stats.avgBedMinutes),
                    modifier = Modifier.weight(1f),
                )
                SleepKpiCell(
                    label = "Avg Wake",
                    value = SleepInferenceEngine.formatMinutesOfDay(stats.avgWakeMinutes),
                    modifier = Modifier.weight(1f),
                )
            }

            // Nightly Duration Bar Chart (unit shown once in title, edge-to-edge plot, sticky scrub + edit)
            FlatCard(contentPadding = PaddingValues(horizontal = 10.dp, vertical = 12.dp)) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 4.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "Nightly Sleep (hours)",
                        style = MaterialTheme.typography.titleMedium,
                        color = RepsColors.TextPrimary,
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        FlatFilterChip(label = "14 Days", selected = rangeDays == 14, onClick = { rangeDays = 14 })
                        FlatFilterChip(label = "30 Days", selected = rangeDays == 30, onClick = { rangeDays = 30 })
                        if (chartEntries.isNotEmpty()) {
                            IconButton(
                                onClick = { showFullscreenChart = true },
                                modifier = Modifier.size(40.dp),
                            ) {
                                Icon(
                                    imageVector = RepsIcons.OpenInFull,
                                    contentDescription = "Expand sleep chart",
                                    tint = RepsColors.TextSecondary,
                                    modifier = Modifier.size(17.dp),
                                )
                            }
                        }
                    }
                }
                Spacer(modifier = Modifier.height(10.dp))
                SleepDurationBarChart(
                    entries = chartEntries,
                    targetHours = sleepTargetHours,
                    chartHeight = 248.dp,
                    onEditEntry = { entry ->
                        runCatching { LocalDate.parse(entry.dateKey) }.getOrNull()?.let { d ->
                            editingDate = d
                            editingDateAdjustable = false
                        }
                    },
                    onExpand = null,
                )
            }

            // Nightly Sleep Log
            FlatCard(contentPadding = PaddingValues(0.dp)) {
                Text(
                    text = "Nightly Log",
                    style = MaterialTheme.typography.titleMedium,
                    color = RepsColors.TextPrimary,
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                )
                HorizontalDivider(color = RepsColors.Border, thickness = 1.dp)

                val allNightsDesc = sleepRecords.asReversed()
                val recentNights = if (showAllNights) allNightsDesc.take(60) else allNightsDesc.take(7)
                if (recentNights.isEmpty()) {
                    Text(
                        text = "No nights logged.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = RepsColors.TextMuted,
                        modifier = Modifier.padding(14.dp),
                    )
                } else {
                    recentNights.forEachIndexed { idx, rec ->
                        val parsedDate = runCatching { LocalDate.parse(rec.date) }.getOrNull()
                        val dayLabel = parsedDate?.format(logDateFmt) ?: rec.date
                        val window = formatSleepWindow(rec.sleepStartMinutes, rec.sleepEndMinutes)
                        @OptIn(ExperimentalFoundationApi::class)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 52.dp)
                                .combinedClickable(
                                    onClick = {
                                        editingDate = parsedDate ?: today
                                        editingDateAdjustable = false
                                    },
                                    onLongClick = {
                                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                        contextSleepRecord = rec
                                    },
                                )
                                .padding(horizontal = 14.dp, vertical = 11.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                TabularText(dayLabel, MaterialTheme.typography.titleSmall, color = RepsColors.TextPrimary)
                                if (window != "—") {
                                    TabularText(window, MaterialTheme.typography.bodySmall, color = RepsColors.TextSecondary)
                                }
                            }
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                val hrs = rec.sleepHours ?: 0.0
                                val statusDotColor = when {
                                    hrs >= sleepTargetHours -> RepsColors.Gain
                                    hrs >= sleepTargetHours - 0.5 -> RepsColors.ChartBlue
                                    else -> RepsColors.Alert.copy(alpha = 0.85f)
                                }
                                Box(
                                    modifier = Modifier
                                        .size(6.dp)
                                        .clip(CircleShape)
                                        .background(statusDotColor),
                                )
                                TabularText(
                                    text = String.format(Locale.US, "%.1f h", hrs),
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                                    color = RepsColors.TextPrimary,
                                )
                                SleepSourceTag(source = rec.sleepSource)
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                                    contentDescription = null,
                                    tint = RepsColors.TextMuted,
                                    modifier = Modifier.size(16.dp),
                                )
                            }
                        }
                        if (idx < recentNights.lastIndex) {
                            HorizontalDivider(color = RepsColors.Border, thickness = 1.dp)
                        }
                    }
                    if (allNightsDesc.size > 7) {
                        HorizontalDivider(color = RepsColors.Border, thickness = 1.dp)
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .clickable { showAllNights = !showAllNights }
                                .padding(vertical = 10.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = if (showAllNights) "Show Less" else "View More (${allNightsDesc.size} nights)",
                                style = MaterialTheme.typography.labelMedium,
                                color = RepsColors.Accent,
                            )
                        }
                    }
                }
            }

            // Sleep Settings link card (navigates to Settings single source of truth; falls back inline if standalone)
            FlatCard(contentPadding = PaddingValues(0.dp)) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 52.dp)
                        .clickable {
                            if (onOpenSettings != null) {
                                onOpenSettings()
                            } else {
                                expandSleepSettings = !expandSleepSettings
                            }
                        }
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text("Sleep Settings", style = MaterialTheme.typography.titleSmall, color = RepsColors.TextPrimary)
                        TabularText(
                            text = "Target ${String.format(Locale.US, "%.1f", sleepTargetHours)} h · Fall-asleep offset $fallAsleepOffsetMinutes min",
                            style = MaterialTheme.typography.bodySmall,
                            color = RepsColors.TextMuted,
                        )
                    }
                    Icon(
                        imageVector = if (onOpenSettings == null && expandSleepSettings) {
                            Icons.Rounded.KeyboardArrowDown
                        } else {
                            Icons.AutoMirrored.Rounded.KeyboardArrowRight
                        },
                        contentDescription = if (onOpenSettings != null) {
                            "Open sleep settings"
                        } else if (expandSleepSettings) {
                            "Collapse sleep settings"
                        } else {
                            "Expand sleep settings"
                        },
                        tint = RepsColors.TextSecondary,
                        modifier = Modifier.size(20.dp),
                    )
                }

                if (onOpenSettings == null && expandSleepSettings) {
                    var showCustomTargetDialog by remember { mutableStateOf(false) }
                    var showCustomOffsetDialog by remember { mutableStateOf(false) }
                    val targetPresets = listOf(7.0, 7.5, 8.0)
                    val isCustomTarget = targetPresets.none { abs(sleepTargetHours - it) < 0.05 }
                    val offsetPresets = listOf(0, 10, 15)
                    val isCustomOffset = fallAsleepOffsetMinutes !in offsetPresets

                    HorizontalDivider(color = RepsColors.Border, thickness = 1.dp)
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(
                                text = "Sleep Target",
                                style = MaterialTheme.typography.titleSmall,
                                color = RepsColors.TextPrimary,
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                targetPresets.forEach { hrs ->
                                    FlatFilterChip(
                                        label = String.format(Locale.US, "%.1f h", hrs),
                                        selected = abs(sleepTargetHours - hrs) < 0.05,
                                        onClick = { onSelectSleepTargetHours(hrs) },
                                        modifier = Modifier.weight(1f),
                                        horizontalPadding = 4.dp,
                                    )
                                }
                                FlatFilterChip(
                                    label = if (isCustomTarget) String.format(Locale.US, "%.1f h", sleepTargetHours) else "Custom",
                                    selected = isCustomTarget,
                                    onClick = { showCustomTargetDialog = true },
                                    modifier = Modifier.weight(1f),
                                    horizontalPadding = 4.dp,
                                )
                            }
                        }
                        HorizontalDivider(color = RepsColors.Border, thickness = 1.dp)
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                text = "Fall-Asleep Offset",
                                style = MaterialTheme.typography.titleSmall,
                                color = RepsColors.TextPrimary,
                            )
                            Text(
                                text = "Added to screen-off time (subtracted from duration) for automatic sleep detection.",
                                style = MaterialTheme.typography.bodySmall,
                                color = RepsColors.TextMuted,
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                offsetPresets.forEach { mins ->
                                    FlatFilterChip(
                                        label = "$mins min",
                                        selected = fallAsleepOffsetMinutes == mins,
                                        onClick = { onSelectFallAsleepOffset(mins) },
                                        modifier = Modifier.weight(1f),
                                        horizontalPadding = 4.dp,
                                    )
                                }
                                FlatFilterChip(
                                    label = if (isCustomOffset) "$fallAsleepOffsetMinutes min" else "Custom",
                                    selected = isCustomOffset,
                                    onClick = { showCustomOffsetDialog = true },
                                    modifier = Modifier.weight(1f),
                                    horizontalPadding = 4.dp,
                                )
                            }
                            if (hasUsageAccess && onRecalculateAutoSleep != null) {
                                Spacer(modifier = Modifier.height(4.dp))
                                OutlinedButton(
                                    onClick = onRecalculateAutoSleep,
                                    shape = RoundedCornerShape(8.dp),
                                    border = BorderStroke(1.dp, RepsColors.BorderStrong),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(44.dp),
                                ) {
                                    Text(
                                        text = "Re-scan Auto-Sleep (Past 7 Days)",
                                        style = MaterialTheme.typography.labelLarge,
                                        color = RepsColors.Accent,
                                    )
                                }
                            }
                        }
                    }

                    if (showCustomTargetDialog) {
                        CustomNumericValueDialog(
                            title = "Custom Sleep Target",
                            fieldLabel = "Nightly Goal (hours)",
                            initialValueText = String.format(Locale.US, "%.1f", sleepTargetHours),
                            rangeHint = "Enter between 4.0 and 12.0 hours",
                            allowDecimal = true,
                            validator = { it in 4.0..12.0 },
                            onDismiss = { showCustomTargetDialog = false },
                            onConfirm = { hrs ->
                                onSelectSleepTargetHours(hrs)
                                showCustomTargetDialog = false
                            },
                        )
                    }

                    if (showCustomOffsetDialog) {
                        CustomNumericValueDialog(
                            title = "Custom Fall-Asleep Offset",
                            fieldLabel = "Offset (minutes)",
                            initialValueText = fallAsleepOffsetMinutes.toString(),
                            rangeHint = "Enter between 0 and 60 minutes",
                            allowDecimal = false,
                            validator = { it in 0.0..60.0 },
                            onDismiss = { showCustomOffsetDialog = false },
                            onConfirm = { mins ->
                                onSelectFallAsleepOffset(mins.toInt())
                                showCustomOffsetDialog = false
                            },
                        )
                    }
                }
            }
            Spacer(modifier = Modifier.height(16.dp))
        }
    }

    contextSleepRecord?.let { rec ->
        val parsed = runCatching { LocalDate.parse(rec.date) }.getOrNull()
        val canResetToAuto = parsed != null &&
            !parsed.isBefore(today.minusDays(7)) &&
            hasUsageAccess &&
            rec.sleepSource == "MANUAL"
        val dayLabel = parsed?.format(logDateFmt) ?: rec.date
        ContextActionSheet(
            title = "Sleep · $dayLabel",
            subtitle = String.format(Locale.US, "%.1f h · %s", rec.sleepHours ?: 0.0, rec.sleepSource),
            onDismiss = { contextSleepRecord = null },
            actions = buildList {
                add(
                    ContextActionItem(
                        label = "Edit Night",
                        icon = Icons.Rounded.Edit,
                        onClick = {
                            editingDate = parsed ?: today
                            editingDateAdjustable = false
                        },
                    ),
                )
                if (canResetToAuto) {
                    add(
                        ContextActionItem(
                            label = "Reset to Auto-Sleep",
                            onClick = { onClearSleep(rec.date, true) },
                        ),
                    )
                }
                add(
                    ContextActionItem(
                        label = "Delete Night",
                        icon = Icons.Rounded.Delete,
                        destructive = true,
                        onClick = { onClearSleep(rec.date, false) },
                    ),
                )
            },
        )
    }

    if (showFullscreenChart) {
        val avgHrs = if (chartEntries.isNotEmpty()) chartEntries.map { it.hours }.average() else 0.0
        val metDays = chartEntries.count { it.hours >= sleepTargetHours }
        val reversedEntries = chartEntries.asReversed()
        FullscreenChartDialog(
            title = "Nightly Sleep (hours)",
            subtitle = "Last $rangeDays days · Target ${String.format(Locale.US, "%.1f", sleepTargetHours)} h",
            kpis = if (chartEntries.isNotEmpty()) {
                listOf(
                    "Latest" to String.format(Locale.US, "%.1f h", chartEntries.last().hours),
                    "Average" to String.format(Locale.US, "%.1f h", avgHrs),
                    "Peak" to String.format(Locale.US, "%.1f h", chartEntries.maxOf { it.hours }),
                    "On Target" to "$metDays/${chartEntries.size}",
                )
            } else {
                emptyList()
            },
            onDismiss = { showFullscreenChart = false },
            controlsContent = {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    FlatFilterChip(label = "14 Days", selected = rangeDays == 14, onClick = { rangeDays = 14 })
                    FlatFilterChip(label = "30 Days", selected = rangeDays == 30, onClick = { rangeDays = 30 })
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
                            text = "Nights (${reversedEntries.size})",
                            style = MaterialTheme.typography.labelSmall,
                            color = RepsColors.TextMuted,
                        )
                        Text("Duration", style = MaterialTheme.typography.labelSmall, color = RepsColors.TextMuted)
                    }
                    HorizontalDivider(color = RepsColors.Border, thickness = 1.dp)
                    LazyColumn(modifier = Modifier.fillMaxSize()) {
                        itemsIndexed(reversedEntries, key = { idx, item -> "${item.dateKey}_$idx" }) { idx, entry ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        runCatching { LocalDate.parse(entry.dateKey) }.getOrNull()?.let { d ->
                                            showFullscreenChart = false
                                            editingDate = d
                                            editingDateAdjustable = false
                                        }
                                    }
                                    .padding(horizontal = 12.dp, vertical = 8.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    TabularText(entry.dateLabel, MaterialTheme.typography.bodySmall, color = RepsColors.TextPrimary)
                                    if (entry.windowLabel != "—") {
                                        TabularText(entry.windowLabel, MaterialTheme.typography.bodySmall, color = RepsColors.TextMuted)
                                    }
                                }
                                TabularText(
                                    text = String.format(Locale.US, "%.1f h", entry.hours),
                                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                                    color = if (entry.hours >= sleepTargetHours) RepsColors.Gain else RepsColors.TextPrimary,
                                )
                            }
                            if (idx < reversedEntries.lastIndex) {
                                HorizontalDivider(color = RepsColors.Border, thickness = 1.dp)
                            }
                        }
                    }
                }
            },
        ) { fullHeight ->
            SleepDurationBarChart(
                entries = chartEntries,
                targetHours = sleepTargetHours,
                chartHeight = fullHeight,
                showHeader = false,
                onEditEntry = { entry ->
                    runCatching { LocalDate.parse(entry.dateKey) }.getOrNull()?.let { d ->
                        showFullscreenChart = false
                        editingDate = d
                        editingDateAdjustable = false
                    }
                },
            )
        }
    }

    editingDate?.let { initialDate ->
        SleepEditDialog(
            initialDate = initialDate,
            today = today,
            dateAdjustable = editingDateAdjustable,
            metricsByDate = metricsByDate,
            hasUsageAccess = hasUsageAccess,
            onDismiss = { editingDate = null },
            onSave = { targetDate, hrs, startMin, endMin ->
                onSaveManualSleep(targetDate.toString(), hrs, startMin, endMin)
                editingDate = null
            },
            onDelete = { targetDate, reRunAuto ->
                onClearSleep(targetDate.toString(), reRunAuto)
                editingDate = null
            },
        )
    }
}

@Composable
fun SleepSourceTag(source: String, modifier: Modifier = Modifier) {
    val isAuto = source == "AUTO"
    // Exact fixed width column keeps Nightly Log durations aligned vertically across Auto and Manual rows
    Box(
        modifier = modifier
            .width(60.dp)
            .then(
                if (isAuto) {
                    Modifier.padding(horizontal = 4.dp, vertical = 2.dp)
                } else {
                    Modifier
                        .clip(RoundedCornerShape(4.dp))
                        .background(RepsColors.SurfaceRaised)
                        .border(1.dp, RepsColors.BorderStrong, RoundedCornerShape(4.dp))
                        .padding(horizontal = 4.dp, vertical = 2.dp)
                },
            ),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = if (isAuto) "Auto" else "Manual",
            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.5.sp, fontWeight = FontWeight.Medium),
            color = if (isAuto) RepsColors.TextMuted else RepsColors.TextSecondary,
            textAlign = TextAlign.Center,
            maxLines = 1,
        )
    }
}

@Composable
private fun SleepKpiCell(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(label, style = MaterialTheme.typography.labelMedium, color = RepsColors.TextMuted)
        TabularText(
            text = value,
            style = MaterialTheme.typography.displaySmall.copy(
                fontSize = 22.sp,
                lineHeight = 26.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = (-0.3).sp,
            ),
            color = RepsColors.TextPrimary,
        )
    }
}

@Composable
private fun SleepEditDialog(
    initialDate: LocalDate,
    today: LocalDate,
    dateAdjustable: Boolean,
    metricsByDate: Map<String, BodyMetricEntity>,
    hasUsageAccess: Boolean,
    onDismiss: () -> Unit,
    onSave: (LocalDate, Double, Int?, Int?) -> Unit,
    onDelete: (LocalDate, Boolean) -> Unit,
) {
    var selectedDate by remember(initialDate) { mutableStateOf(initialDate) }
    val existing = metricsByDate[selectedDate.toString()]
    var hoursText by remember(selectedDate) {
        mutableStateOf(existing?.sleepHours?.let { String.format(Locale.US, "%.1f", it) }.orEmpty())
    }
    var bedText by remember(selectedDate) {
        mutableStateOf(existing?.sleepStartMinutes?.let(SleepInferenceEngine::formatMinutesOfDay).orEmpty())
    }
    var wakeText by remember(selectedDate) {
        mutableStateOf(existing?.sleepEndMinutes?.let(SleepInferenceEngine::formatMinutesOfDay).orEmpty())
    }

    val parsedBed = SleepInferenceEngine.parseMinutesOfDay(bedText)
    val parsedWake = SleepInferenceEngine.parseMinutesOfDay(wakeText)
    val bedWakeEqual = parsedBed != null && parsedWake != null && parsedBed == parsedWake
    val parsedHours = hoursText.replace(',', '.').trim().toDoubleOrNull()?.takeIf { it.isFinite() && it in 0.1..24.0 }
    val derivedFromTimes = if (parsedBed != null && parsedWake != null && !bedWakeEqual) {
        SleepInferenceEngine.durationHoursBetween(parsedBed, parsedWake).takeIf { it > 0.0 }
    } else {
        null
    }
    val resolvedHours = parsedHours ?: derivedFromTimes
    val hoursValid = hoursText.isBlank() || parsedHours != null
    val bedValid = (bedText.isBlank() || parsedBed != null) && !bedWakeEqual
    val wakeValid = (wakeText.isBlank() || parsedWake != null) && !bedWakeEqual
    val canSave = resolvedHours != null && hoursValid && bedValid && wakeValid
    val hasExistingSleep = existing?.sleepHours != null

    val dialogDateLabel = remember(selectedDate, today) {
        val pattern = if (selectedDate.year == today.year) "EEE, MMM d" else "EEE, MMM d, yyyy"
        selectedDate.format(DateTimeFormatter.ofPattern(pattern, Locale.US))
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = RepsColors.Surface,
        title = {
            if (dateAdjustable) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    IconButton(
                        onClick = { selectedDate = selectedDate.minusDays(1) },
                        modifier = Modifier.size(44.dp),
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowLeft,
                            contentDescription = "Previous day",
                            tint = RepsColors.TextSecondary,
                        )
                    }
                    TabularText(
                        text = dialogDateLabel,
                        style = MaterialTheme.typography.titleMedium,
                        color = RepsColors.TextPrimary,
                    )
                    IconButton(
                        onClick = { if (selectedDate.isBefore(today)) selectedDate = selectedDate.plusDays(1) },
                        enabled = selectedDate.isBefore(today),
                        modifier = Modifier.size(44.dp),
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                            contentDescription = "Next day",
                            tint = if (selectedDate.isBefore(today)) RepsColors.TextSecondary else RepsColors.BorderStrong,
                        )
                    }
                }
            } else {
                Text("Sleep · $dialogDateLabel")
            }
        },
        text = {
            val bedFocus = remember { FocusRequester() }
            val wakeFocus = remember { FocusRequester() }
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                LabeledNumericBox(
                    label = "Duration (hours)",
                    value = hoursText,
                    onValueChange = { next ->
                        hoursText = next
                        val h = next.replace(',', '.').trim().toDoubleOrNull()?.takeIf { it.isFinite() && it in 0.1..24.0 }
                        val b = SleepInferenceEngine.parseMinutesOfDay(bedText)
                        if (h != null && b != null) {
                            val updatedWake = (b + (h * 60.0).roundToInt()) % (24 * 60)
                            wakeText = SleepInferenceEngine.formatMinutesOfDay(updatedWake)
                        }
                    },
                    isError = hoursText.isNotBlank() && parsedHours == null,
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Decimal,
                        imeAction = ImeAction.Next,
                    ),
                    keyboardActions = KeyboardActions(onNext = { bedFocus.requestFocus() }),
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    LabeledNumericBox(
                        label = "Bed (HH:mm)",
                        value = bedText,
                        onValueChange = { next ->
                            bedText = next
                            val b = SleepInferenceEngine.parseMinutesOfDay(next)
                            val w = SleepInferenceEngine.parseMinutesOfDay(wakeText)
                            if (b != null && w != null && b != w) {
                                hoursText = String.format(Locale.US, "%.1f", SleepInferenceEngine.durationHoursBetween(b, w))
                            }
                        },
                        placeholder = "23:30",
                        isError = !bedValid,
                        keyboardOptions = KeyboardOptions(
                            keyboardType = KeyboardType.Text,
                            imeAction = ImeAction.Next,
                        ),
                        keyboardActions = KeyboardActions(onNext = { wakeFocus.requestFocus() }),
                        focusRequester = bedFocus,
                        modifier = Modifier.weight(1f),
                    )
                    LabeledNumericBox(
                        label = "Wake (HH:mm)",
                        value = wakeText,
                        onValueChange = { next ->
                            wakeText = next
                            val b = SleepInferenceEngine.parseMinutesOfDay(bedText)
                            val w = SleepInferenceEngine.parseMinutesOfDay(next)
                            if (b != null && w != null && b != w) {
                                hoursText = String.format(Locale.US, "%.1f", SleepInferenceEngine.durationHoursBetween(b, w))
                            }
                        },
                        placeholder = "07:00",
                        isError = !wakeValid,
                        keyboardOptions = KeyboardOptions(
                            keyboardType = KeyboardType.Text,
                            imeAction = ImeAction.Done,
                        ),
                        focusRequester = wakeFocus,
                        modifier = Modifier.weight(1f),
                    )
                }
                val sleepError = when {
                    !hoursValid -> "Enter duration between 0.1 and 24.0 hours"
                    bedWakeEqual -> "Bed and wake times cannot be equal"
                    !bedValid || !wakeValid -> "Use 24-hour HH:mm format (e.g. 23:30)"
                    else -> null
                }
                if (sleepError != null) {
                    Text(
                        text = sleepError,
                        style = MaterialTheme.typography.bodySmall,
                        color = RepsColors.Alert,
                    )
                }
                if (hasExistingSleep && hasUsageAccess && existing?.sleepSource == "MANUAL" && !selectedDate.isBefore(today.minusDays(7))) {
                    TextButton(
                        onClick = { onDelete(selectedDate, true) },
                        contentPadding = PaddingValues(horizontal = 4.dp, vertical = 0.dp),
                    ) {
                        Text("Reset to Auto-Sleep", style = MaterialTheme.typography.labelMedium, color = RepsColors.Accent)
                    }
                }
            }
        },
        confirmButton = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (hasExistingSleep) {
                    TextButton(onClick = { onDelete(selectedDate, false) }) {
                        Text("Delete", color = RepsColors.Alert, fontWeight = FontWeight.Medium)
                    }
                } else {
                    Spacer(modifier = Modifier.width(1.dp))
                }
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    TextButton(onClick = onDismiss) {
                        Text("Cancel", color = RepsColors.TextSecondary)
                    }
                    TextButton(
                        enabled = canSave,
                        onClick = {
                            val finalHours = ((resolvedHours!! * 10.0).roundToInt() / 10.0)
                            val timesConsistent = parsedBed != null &&
                                parsedWake != null &&
                                !bedWakeEqual &&
                                derivedFromTimes != null &&
                                abs(finalHours - derivedFromTimes) <= 0.15
                            val saveBed = if (timesConsistent) parsedBed else null
                            val saveWake = if (timesConsistent) parsedWake else null
                            onSave(selectedDate, finalHours, saveBed, saveWake)
                        },
                    ) {
                        Text(
                            text = "Save",
                            color = if (canSave) RepsColors.Accent else RepsColors.TextMuted,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                }
            }
        },
    )
}

fun formatSleepWindow(startMin: Int?, endMin: Int?): String {
    if (startMin == null || endMin == null) return "—"
    return "${SleepInferenceEngine.formatMinutesOfDay(startMin)} – ${SleepInferenceEngine.formatMinutesOfDay(endMin)}"
}
