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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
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
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.cutstepssync.HealthConnectStatus
import com.cutstepssync.PersistedSyncState
import com.cutstepssync.SdkAvailability
import com.cutstepssync.data.db.BodyMetricEntity
import com.cutstepssync.data.sync.WriteBackPermissionStatus
import com.cutstepssync.domain.analytics.WorkoutAnalytics
import com.cutstepssync.domain.sleep.SleepInferenceEngine
import com.cutstepssync.ui.components.ChartPoint
import com.cutstepssync.ui.components.CleanLineChart
import com.cutstepssync.ui.components.ContextActionItem
import com.cutstepssync.ui.components.ContextActionSheet
import com.cutstepssync.ui.components.FlatCard
import com.cutstepssync.ui.components.FullscreenChartDialog
import com.cutstepssync.ui.components.LabeledNumericBox
import com.cutstepssync.ui.components.LabeledTextBox
import com.cutstepssync.ui.components.RepsSegmentedControl
import com.cutstepssync.ui.components.TabularText
import com.cutstepssync.ui.components.clearFocusOnTap
import com.cutstepssync.ui.components.formatKgCompact
import com.cutstepssync.ui.theme.RepsColors
import java.text.NumberFormat
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.abs

private enum class BodyChartTimeframe(val label: String, val days: Long?) {
    M1("1M", 30),
    M3("3M", 90),
    M6("6M", 180),
    ALL("All", null),
}

private enum class BodyChartMetric(val label: String) {
    WEIGHT("Weight"),
    WAIST("Waist"),
}

@Composable
fun BodySyncScreen(
    today: LocalDate,
    bodyMetrics: List<BodyMetricEntity>,
    hasUsageAccess: Boolean,
    hcStatus: HealthConnectStatus?,
    hcWriteStatus: WriteBackPermissionStatus,
    persistedSyncState: PersistedSyncState?,
    todaySteps: Long?,
    yesterdaySteps: Long?,
    todayStepsDate: String,
    yesterdayStepsDate: String,
    isSyncingSteps: Boolean,
    isSyncingWorkouts: Boolean,
    isSavingBody: Boolean,
    onSaveBodyMetric: (BodyMetricEntity, Boolean) -> Unit,
    onOpenSleepTracker: () -> Unit,
    onOpenDataBackup: () -> Unit,
    onEnableUsageAccess: () -> Unit,
    onGrantStepPermissions: () -> Unit,
    onOpenHealthConnectPlayStore: () -> Unit,
    onSyncStepsNow: () -> Unit,
    onSyncWorkoutsNow: () -> Unit,
    onToggleWriteBack: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    onOpenSyncHub: () -> Unit = onOpenDataBackup,
    onUpdateBodyCheckIn: (String, Double?, Double?, Int?) -> Unit = { date, w, wa, wt ->
        onSaveBodyMetric(BodyMetricEntity(date = date, weightKg = w, waistCm = wa, weightTimeMinutes = wt), false)
    },
    onSyncAllNow: () -> Unit = {
        onSyncStepsNow()
        onSyncWorkoutsNow()
    },
) {
    val todayKey = today.toString()
    val metricsByDate = remember(bodyMetrics) { bodyMetrics.associateBy { it.date } }
    val existingToday = metricsByDate[todayKey]
    val latestWeight = remember(bodyMetrics) { bodyMetrics.lastOrNull { it.weightKg != null }?.weightKg }
    val latestWaist = remember(bodyMetrics) { bodyMetrics.lastOrNull { it.waistCm != null }?.waistCm }

    // Preserve exact precision (e.g. 74.25 kg) and stay synced when today's row changes externally
    var weightText by remember(todayKey) {
        mutableStateOf(existingToday?.weightKg?.let(::formatKgCompact).orEmpty())
    }
    var waistText by remember(todayKey) {
        mutableStateOf(existingToday?.waistCm?.let(::formatKgCompact).orEmpty())
    }
    var lastObservedTodayWeight by remember(todayKey) { mutableStateOf(existingToday?.weightKg) }
    var lastObservedTodayWaist by remember(todayKey) { mutableStateOf(existingToday?.waistCm) }

    var chartTimeframe by rememberSaveable { mutableStateOf(BodyChartTimeframe.M3) }
    var chartMetric by rememberSaveable { mutableStateOf(BodyChartMetric.WEIGHT) }
    var showFullscreenChart by remember { mutableStateOf(false) }
    var showAllHistory by remember { mutableStateOf(false) }
    var editingBodyDate by remember { mutableStateOf<LocalDate?>(null) }
    var editingDateAdjustable by remember { mutableStateOf(false) }
    var contextBodyRecord by remember { mutableStateOf<BodyMetricEntity?>(null) }
    val waistFocus = remember { FocusRequester() }
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current
    val haptic = LocalHapticFeedback.current

    LaunchedEffect(existingToday?.weightKg, existingToday?.waistCm) {
        if (existingToday?.weightKg != lastObservedTodayWeight) {
            lastObservedTodayWeight = existingToday?.weightKg
            weightText = existingToday?.weightKg?.let(::formatKgCompact).orEmpty()
        }
        if (existingToday?.waistCm != lastObservedTodayWaist) {
            lastObservedTodayWaist = existingToday?.waistCm
            waistText = existingToday?.waistCm?.let(::formatKgCompact).orEmpty()
        }
    }

    val parsedWeight = weightText.replace(',', '.').trim().toDoubleOrNull()
        ?.takeIf { it.isFinite() && it in 20.0..350.0 }
    val parsedWaist = waistText.replace(',', '.').trim().toDoubleOrNull()
        ?.takeIf { it.isFinite() && it in 30.0..300.0 }
    val weightFieldValid = weightText.isBlank() || parsedWeight != null
    val waistFieldValid = waistText.isBlank() || parsedWaist != null

    val hasBodySaved = existingToday?.weightKg != null || existingToday?.waistCm != null
    val hasInvalidInput = !weightFieldValid || !waistFieldValid
    val inputsValid = !hasInvalidInput && (parsedWeight != null || parsedWaist != null || hasBodySaved)

    val isDirty = remember(existingToday, hasBodySaved, hasInvalidInput, weightText, waistText, parsedWeight, parsedWaist) {
        if (hasInvalidInput) return@remember true
        val existingW = existingToday?.weightKg
        val existingWa = existingToday?.waistCm
        val weightChanged = when {
            weightText.isBlank() -> existingW != null
            parsedWeight != null -> existingW == null || abs(parsedWeight - existingW) > 0.005
            else -> false
        }
        val waistChanged = when {
            waistText.isBlank() -> existingWa != null
            parsedWaist != null -> existingWa == null || abs(parsedWaist - existingWa) > 0.005
            else -> false
        }
        !hasBodySaved || weightChanged || waistChanged
    }

    fun submitTodayCheckIn() {
        if (!inputsValid || !isDirty || isSavingBody) return
        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        focusManager.clearFocus(force = false)
        keyboardController?.hide()
        onUpdateBodyCheckIn(todayKey, parsedWeight, parsedWaist, existingToday?.weightTimeMinutes)
    }

    val showWaistChart = chartMetric == BodyChartMetric.WAIST
    val maPoints = remember(bodyMetrics, showWaistChart) {
        WorkoutAnalytics.compute7DayMovingAverage(bodyMetrics) { entity ->
            if (showWaistChart) entity.waistCm else entity.weightKg
        }
    }
    val filteredMaPoints = remember(maPoints, chartTimeframe, today) {
        val days = chartTimeframe.days
        if (days == null) {
            maPoints
        } else {
            val cutoff = today.minusDays((days - 1).coerceAtLeast(0))
            maPoints.filter { !it.date.isBefore(cutoff) && !it.date.isAfter(today) }
        }
    }
    val dateFmt = remember { DateTimeFormatter.ofPattern("MMM d", Locale.US) }
    val logDateFmt = remember { DateTimeFormatter.ofPattern("EEE, MMM d", Locale.US) }
    val logYearDateFmt = remember { DateTimeFormatter.ofPattern("EEE, MMM d, yyyy", Locale.US) }
    val unit = if (showWaistChart) "cm" else "kg"

    val chartPoints = remember(filteredMaPoints, unit) {
        val singlePoint = filteredMaPoints.size <= 1
        filteredMaPoints.map { pt ->
            ChartPoint(
                xLabel = pt.date.format(dateFmt),
                value = pt.sevenDayAverage,
                secondaryDotValue = if (singlePoint) null else pt.rawValue,
                detailLabel = if (singlePoint) "" else "Daily ${String.format(Locale.US, "%.1f", pt.rawValue)} $unit",
                epochDay = pt.date.toEpochDay(),
            )
        }
    }
    val periodDelta = remember(chartPoints) {
        WorkoutAnalytics.buildChartPeriodDelta(chartPoints.map { it.value })
    }
    val deltaText = remember(periodDelta, chartPoints, filteredMaPoints, unit) {
        if (chartPoints.size == 1) return@remember "Single reading"
        if (periodDelta == null || chartPoints.size < 2) return@remember null
        val pctPart = periodDelta.percentDelta?.let { String.format(Locale.US, " (%+.1f%%)", it) }.orEmpty()
        val deltaPart = String.format(Locale.US, "%+.1f %s%s", periodDelta.absoluteDelta, unit, pctPart)
        val latestDaily = filteredMaPoints.lastOrNull()?.rawValue
        if (latestDaily != null) "$deltaPart · Daily ${String.format(Locale.US, "%.1f", latestDaily)} $unit" else deltaPart
    }
    val emptyChartMsg = if (maPoints.isNotEmpty() && chartTimeframe != BodyChartTimeframe.ALL) {
        "No readings in ${chartTimeframe.label}. Switch to All to view older entries."
    } else {
        "No body measurements logged yet."
    }
    val bodyLogRows = remember(bodyMetrics) {
        bodyMetrics.filter { it.weightKg != null || it.waistCm != null }.asReversed()
    }

    val worldEvents = com.cutstepssync.ui.theme.LocalWorldEventState.current
    Column(
        modifier = modifier
            .fillMaxSize()
            .nestedScroll(worldEvents.scrollConnection)
            .clearFocusOnTap()
            .background(RepsColors.ScreenBackground)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "Body",
                style = MaterialTheme.typography.headlineSmall,
                color = RepsColors.TextPrimary,
            )
            IconButton(
                onClick = onOpenDataBackup,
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

        // Focused 2-column Body Check-In (supports editing, clearing fields, and keyboard Done submit)
        FlatCard {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = "Check-In · ${today.format(dateFmt)}",
                        style = MaterialTheme.typography.titleMedium,
                        color = RepsColors.TextPrimary,
                    )
                    if (existingToday?.weightKg != null) {
                        val timeText = existingToday.weightTimeMinutes
                            ?.let(SleepInferenceEngine::formatMinutesOfDay)
                            ?: "Set time"
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .background(RepsColors.SurfaceRaised)
                                .border(1.dp, RepsColors.BorderStrong, RoundedCornerShape(6.dp))
                                .clickable {
                                    editingBodyDate = today
                                    editingDateAdjustable = false
                                }
                                .padding(horizontal = 7.dp, vertical = 3.dp),
                        ) {
                            TabularText(
                                text = timeText,
                                style = MaterialTheme.typography.labelSmall,
                                color = RepsColors.TextSecondary,
                            )
                        }
                    }
                }
                if (hasBodySaved && !isDirty && !hasInvalidInput) {
                    Text("Saved", style = MaterialTheme.typography.labelMedium, color = RepsColors.Gain)
                }
            }
            if (persistedSyncState?.sheetWeightPullEnabled == true) {
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = "Weight synced from Sheet · manual edits here stay local",
                    style = MaterialTheme.typography.labelSmall,
                    color = RepsColors.TextSecondary,
                )
            }
            Spacer(modifier = Modifier.height(10.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                LabeledNumericBox(
                    label = "Weight (kg)",
                    value = weightText,
                    onValueChange = { weightText = it },
                    placeholder = latestWeight?.let(::formatKgCompact).orEmpty(),
                    isError = !weightFieldValid,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal, imeAction = ImeAction.Next),
                    keyboardActions = KeyboardActions(onNext = { waistFocus.requestFocus() }),
                    modifier = Modifier.weight(1f),
                )
                LabeledNumericBox(
                    label = "Waist (cm)",
                    value = waistText,
                    onValueChange = { waistText = it },
                    placeholder = latestWaist?.let(::formatKgCompact).orEmpty(),
                    isError = !waistFieldValid,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal, imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = { submitTodayCheckIn() }),
                    focusRequester = waistFocus,
                    modifier = Modifier.weight(1f),
                )
            }

            if (!weightFieldValid || !waistFieldValid) {
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = if (!weightFieldValid) "Enter weight between 20 and 350 kg" else "Enter waist between 30 and 300 cm",
                    style = MaterialTheme.typography.bodySmall,
                    color = RepsColors.Alert,
                )
            }

            if (isDirty || !hasBodySaved) {
                Spacer(modifier = Modifier.height(10.dp))
                val clearingBoth = hasBodySaved && weightText.isBlank() && waistText.isBlank()
                Button(
                    onClick = { submitTodayCheckIn() },
                    enabled = inputsValid && !isSavingBody && isDirty,
                    shape = RoundedCornerShape(8.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (clearingBoth) RepsColors.Alert else RepsColors.Accent,
                        contentColor = RepsColors.OnAccent,
                        disabledContainerColor = RepsColors.SurfaceRaised,
                        disabledContentColor = RepsColors.TextMuted,
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(44.dp),
                ) {
                    Text(
                        text = if (clearingBoth) "Clear Today's Check-In" else "Save",
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            }
        }

        // Above-the-fold quick-access strip for Sleep & Steps/Sync so they are never buried below 20+ body rows
        val lastSleep = remember(bodyMetrics, todayKey) {
            bodyMetrics.firstOrNull { it.date == todayKey && it.sleepHours != null }
                ?: bodyMetrics.lastOrNull { it.sleepHours != null }
        }
        val numFmt = remember { NumberFormat.getIntegerInstance(Locale.US) }
        val webhookConfigured = persistedSyncState?.webhookUrl?.isNotBlank() == true
        val anySyncError = webhookConfigured && (
            persistedSyncState?.lastSyncSucceeded == false ||
                persistedSyncState?.lastWorkoutsSyncSucceeded == false ||
                persistedSyncState?.lastBodySyncSucceeded == false
            )
        val needsHcSetup = hcStatus?.availability == SdkAvailability.UPDATE_REQUIRED ||
            (hcStatus?.availability == SdkAvailability.AVAILABLE && !hcStatus.allRequiredPermissionsGranted)

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            FlatCard(
                modifier = Modifier
                    .weight(1f)
                    .clickable(onClick = onOpenSleepTracker),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 11.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("Sleep", style = MaterialTheme.typography.labelMedium, color = RepsColors.TextMuted)
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                        contentDescription = "Open Sleep Tracker",
                        tint = RepsColors.TextMuted,
                        modifier = Modifier.size(16.dp),
                    )
                }
                Spacer(modifier = Modifier.height(4.dp))
                TabularText(
                    text = lastSleep?.sleepHours?.let { String.format(Locale.US, "%.1f h", it) } ?: "—",
                    style = MaterialTheme.typography.titleLarge.copy(fontSize = 20.sp, fontWeight = FontWeight.Bold),
                    color = RepsColors.TextPrimary,
                )
                Spacer(modifier = Modifier.height(2.dp))
                TabularText(
                    text = if (lastSleep != null) {
                        val win = formatSleepWindow(lastSleep.sleepStartMinutes, lastSleep.sleepEndMinutes)
                        if (win != "—") win else if (lastSleep.sleepSource == "AUTO") "Auto" else "Manual"
                    } else if (!hasUsageAccess) {
                        "Set up Auto-Sleep"
                    } else {
                        "Tap to log"
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = RepsColors.TextSecondary,
                )
            }

            FlatCard(
                modifier = Modifier
                    .weight(1f)
                    .clickable(onClick = onOpenSyncHub),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 11.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("Steps & Sync", style = MaterialTheme.typography.labelMedium, color = RepsColors.TextMuted)
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                        contentDescription = "Open Steps and Sync",
                        tint = RepsColors.TextMuted,
                        modifier = Modifier.size(16.dp),
                    )
                }
                Spacer(modifier = Modifier.height(4.dp))
                TabularText(
                    text = todaySteps?.let { numFmt.format(it) } ?: "—",
                    style = MaterialTheme.typography.titleLarge.copy(fontSize = 20.sp, fontWeight = FontWeight.Bold),
                    color = RepsColors.TextPrimary,
                )
                Spacer(modifier = Modifier.height(2.dp))
                val syncSub = when {
                    anySyncError -> "Sync error"
                    needsHcSetup -> "Setup needed"
                    !webhookConfigured -> if (hcStatus?.availability == SdkAvailability.AVAILABLE && hcStatus.allRequiredPermissionsGranted) {
                        "Health Connect linked"
                    } else {
                        "Local only"
                    }
                    persistedSyncState?.lastSyncSucceeded == true -> "Steps today · Synced"
                    else -> "Steps today"
                }
                Text(
                    text = syncSub,
                    style = MaterialTheme.typography.labelSmall,
                    color = when {
                        anySyncError -> RepsColors.Alert
                        needsHcSetup -> RepsColors.Accent
                        else -> RepsColors.TextSecondary
                    },
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }

        // Hero 272.dp Borderless Body Trend Chart (unit once in header, compact unitless Y-axis, tighter chrome)
        val lineColor = if (showWaistChart) RepsColors.Gain else RepsColors.ChartBlue
        val valueFmt: (Double) -> String = { v -> String.format(Locale.US, "%.1f %s", v, unit) }
        FlatCard(contentPadding = PaddingValues(horizontal = 10.dp, vertical = 12.dp)) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = if (showWaistChart) "Waist Trend (cm)" else "Weight Trend (kg)",
                    style = MaterialTheme.typography.titleMedium,
                    color = RepsColors.TextPrimary,
                    modifier = Modifier.weight(1f),
                )
                Spacer(modifier = Modifier.width(8.dp))
                RepsSegmentedControl(
                    options = BodyChartMetric.entries,
                    selected = chartMetric,
                    labelFor = { it.label },
                    onSelect = { chartMetric = it },
                    modifier = Modifier.width(148.dp),
                )
            }
            Spacer(modifier = Modifier.height(8.dp))
            Row(
                modifier = Modifier.padding(horizontal = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                BodyChartTimeframe.entries.forEach { tf ->
                    FlatFilterChip(
                        label = tf.label,
                        selected = chartTimeframe == tf,
                        onClick = { chartTimeframe = tf },
                    )
                }
            }
            Spacer(modifier = Modifier.height(8.dp))
            val isMultiPoint = chartPoints.size >= 2
            val showDailyLegend = chartPoints.size in 2..90
            if (chartPoints.size == 1) {
                val single = chartPoints.first()
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 6.dp, vertical = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Text(
                        text = "Baseline recorded",
                        style = MaterialTheme.typography.labelMedium,
                        color = RepsColors.TextMuted,
                    )
                    Row(
                        verticalAlignment = Alignment.Bottom,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        TabularText(
                            text = valueFmt(single.value),
                            style = MaterialTheme.typography.displaySmall.copy(fontSize = 26.sp, fontWeight = FontWeight.Bold),
                            color = RepsColors.TextPrimary,
                        )
                        TabularText(
                            text = single.xLabel,
                            style = MaterialTheme.typography.bodySmall,
                            color = RepsColors.TextSecondary,
                            modifier = Modifier.padding(bottom = 3.dp),
                        )
                    }
                    Text(
                        text = "Log one more entry to plot your 7-day trend.",
                        style = MaterialTheme.typography.bodySmall,
                        color = RepsColors.TextMuted,
                    )
                }
            } else {
                CleanLineChart(
                    points = chartPoints,
                    lineColor = lineColor,
                    valueFormatter = valueFmt,
                    axisFormatter = null,
                    minAxisStep = 0.1,
                    chartHeight = 272.dp,
                    headlineTag = if (isMultiPoint) "7-day avg" else null,
                    deltaLabel = deltaText,
                    primaryLegendLabel = if (isMultiPoint) "7-day average" else null,
                    secondaryLegendLabel = if (showDailyLegend) "Daily reading" else null,
                    emptyMessage = emptyChartMsg,
                    onExpand = if (isMultiPoint) ({ showFullscreenChart = true }) else null,
                )
            }
        }

        // Body History / Past-Date Editing Log (matches Sleep's Nightly Log ergonomics)
        FlatCard(contentPadding = PaddingValues(0.dp)) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 14.dp, end = 6.dp, top = 6.dp, bottom = 6.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "Recent Log",
                    style = MaterialTheme.typography.titleMedium,
                    color = RepsColors.TextPrimary,
                )
                TextButton(
                    onClick = {
                        editingBodyDate = today.minusDays(1)
                        editingDateAdjustable = true
                    },
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                ) {
                    Text("Log Past Day", style = MaterialTheme.typography.labelMedium, color = RepsColors.Accent)
                }
            }
            HorizontalDivider(color = RepsColors.Border, thickness = 1.dp)

            if (bodyLogRows.isEmpty()) {
                Text(
                    text = "No weigh-ins or waist entries logged.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = RepsColors.TextMuted,
                    modifier = Modifier.padding(14.dp),
                )
            } else {
                val visibleRows = if (showAllHistory) bodyLogRows.take(60) else bodyLogRows.take(7)
                val anyHasWaist = visibleRows.any { it.waistCm != null }
                visibleRows.forEachIndexed { idx, rec ->
                    val parsedDate = runCatching { LocalDate.parse(rec.date) }.getOrNull()
                    val dayLabel = when {
                        parsedDate == null -> rec.date
                        parsedDate.year == today.year -> parsedDate.format(logDateFmt)
                        else -> parsedDate.format(logYearDateFmt)
                    }
                    @OptIn(ExperimentalFoundationApi::class)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 52.dp)
                            .combinedClickable(
                                onClick = {
                                    editingBodyDate = parsedDate ?: today
                                    editingDateAdjustable = false
                                },
                                onLongClick = {
                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                    contextBodyRecord = rec
                                },
                            )
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(2.dp),
                        ) {
                            TabularText(
                                text = dayLabel,
                                style = MaterialTheme.typography.titleSmall,
                                color = RepsColors.TextPrimary,
                            )
                            val timeLabel = rec.weightTimeMinutes?.let(SleepInferenceEngine::formatMinutesOfDay)
                            if (timeLabel != null) {
                                TabularText(
                                    text = timeLabel,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = RepsColors.TextMuted,
                                )
                            }
                        }
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            rec.weightKg?.let { w ->
                                TabularText(
                                    text = String.format(Locale.US, "%.1f kg", w),
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                                    color = RepsColors.TextPrimary,
                                )
                            }
                            if (anyHasWaist) {
                                TabularText(
                                    text = rec.waistCm?.let { String.format(Locale.US, "%.1f cm", it) } ?: "—",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = RepsColors.TextSecondary,
                                    modifier = Modifier.widthIn(min = 56.dp),
                                    textAlign = TextAlign.End,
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
                    if (idx < visibleRows.lastIndex) {
                        HorizontalDivider(color = RepsColors.Border, thickness = 1.dp)
                    }
                }
                if (bodyLogRows.size > 7) {
                    HorizontalDivider(color = RepsColors.Border, thickness = 1.dp)
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .clickable { showAllHistory = !showAllHistory }
                            .padding(vertical = 10.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = if (showAllHistory) "Show Less" else "View More (${bodyLogRows.size} entries)",
                            style = MaterialTheme.typography.labelMedium,
                            color = RepsColors.Accent,
                        )
                    }
                }
            }
        }
    }

    contextBodyRecord?.let { rec ->
        val parsed = runCatching { LocalDate.parse(rec.date) }.getOrNull()
        val label = parsed?.format(logDateFmt) ?: rec.date
        val subtitle = listOfNotNull(
            rec.weightKg?.let { "${formatKgCompact(it)} kg" },
            rec.waistCm?.let { String.format(Locale.US, "%.1f cm", it) },
        ).joinToString(" · ")
        ContextActionSheet(
            title = "Body · $label",
            subtitle = subtitle.ifEmpty { null },
            onDismiss = { contextBodyRecord = null },
            actions = listOf(
                ContextActionItem(
                    label = "Edit Entry",
                    icon = Icons.Rounded.Edit,
                    onClick = {
                        editingBodyDate = parsed ?: today
                        editingDateAdjustable = false
                    },
                ),
                ContextActionItem(
                    label = "Delete Entry",
                    icon = Icons.Rounded.Delete,
                    destructive = true,
                    onClick = { onUpdateBodyCheckIn(rec.date, null, null, null) },
                ),
            ),
        )
    }

    if (showFullscreenChart) {
        val lineColor = if (showWaistChart) RepsColors.Gain else RepsColors.ChartBlue
        val valueFmt: (Double) -> String = { v -> String.format(Locale.US, "%.1f %s", v, unit) }
        val fsKpis = if (periodDelta != null && chartPoints.isNotEmpty()) {
            val roundedDelta = (Math.round(periodDelta.latestValue * 10.0) - Math.round(chartPoints.first().value * 10.0)) / 10.0
            listOf(
                "Latest" to valueFmt(periodDelta.latestValue),
                "Low" to valueFmt(periodDelta.minValue),
                "High" to valueFmt(periodDelta.bestValue),
                "Change" to String.format(Locale.US, "%+.1f %s", roundedDelta, unit),
            )
        } else {
            emptyList()
        }
        val reversedReadings = filteredMaPoints.asReversed()
        FullscreenChartDialog(
            title = if (showWaistChart) "Waist Trend (cm)" else "Weight Trend (kg)",
            subtitle = "7-day average · ${chartTimeframe.label}",
            kpis = fsKpis,
            onDismiss = { showFullscreenChart = false },
            controlsContent = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    RepsSegmentedControl(
                        options = BodyChartMetric.entries,
                        selected = chartMetric,
                        labelFor = { it.label },
                        onSelect = { chartMetric = it },
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                        BodyChartTimeframe.entries.forEach { tf ->
                            FlatFilterChip(
                                label = tf.label,
                                selected = chartTimeframe == tf,
                                onClick = { chartTimeframe = tf },
                            )
                        }
                    }
                }
            },
            footerContent = if (reversedReadings.isNotEmpty()) {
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
                                text = "All Readings (${reversedReadings.size})",
                                style = MaterialTheme.typography.labelSmall,
                                color = RepsColors.TextMuted,
                            )
                            Text("Daily · 7-day avg", style = MaterialTheme.typography.labelSmall, color = RepsColors.TextMuted)
                        }
                        HorizontalDivider(color = RepsColors.Border, thickness = 1.dp)
                        LazyColumn(modifier = Modifier.fillMaxSize()) {
                            itemsIndexed(reversedReadings, key = { idx, pt -> "${pt.date}_$idx" }) { idx, pt ->
                                val dLabel = if (pt.date.year == today.year) {
                                    pt.date.format(dateFmt)
                                } else {
                                    pt.date.format(DateTimeFormatter.ofPattern("MMM d, yyyy", Locale.US))
                                }
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable {
                                            showFullscreenChart = false
                                            editingBodyDate = pt.date
                                            editingDateAdjustable = false
                                        }
                                        .padding(horizontal = 12.dp, vertical = 8.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    TabularText(dLabel, MaterialTheme.typography.bodySmall, color = RepsColors.TextPrimary)
                                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                        TabularText(
                                            text = "${formatKgCompact(pt.rawValue)} $unit",
                                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                                            color = RepsColors.TextPrimary,
                                        )
                                        TabularText(
                                            text = String.format(Locale.US, "%.1f %s", pt.sevenDayAverage, unit),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = lineColor,
                                        )
                                    }
                                }
                                if (idx < reversedReadings.lastIndex) {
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
                lineColor = lineColor,
                valueFormatter = valueFmt,
                axisFormatter = null,
                minAxisStep = 0.1,
                chartHeight = fullHeight,
                headlineTag = if (chartPoints.size >= 2) "7-day avg" else null,
                deltaLabel = deltaText,
                primaryLegendLabel = if (chartPoints.size >= 2) "7-day average" else null,
                secondaryLegendLabel = if (chartPoints.size in 2..90) "Daily reading" else null,
                emptyMessage = emptyChartMsg,
                showHeader = false,
            )
        }
    }

    editingBodyDate?.let { initialDate ->
        BodyEntryEditDialog(
            initialDate = initialDate,
            today = today,
            dateAdjustable = editingDateAdjustable,
            metricsByDate = metricsByDate,
            onDismiss = { editingBodyDate = null },
            onSave = { targetDate, w, wa, wt ->
                onUpdateBodyCheckIn(targetDate.toString(), w, wa, wt)
                editingBodyDate = null
            },
            onDelete = { targetDate ->
                onUpdateBodyCheckIn(targetDate.toString(), null, null, null)
                editingBodyDate = null
            },
        )
    }
}

@Composable
private fun BodyEntryEditDialog(
    initialDate: LocalDate,
    today: LocalDate,
    dateAdjustable: Boolean,
    metricsByDate: Map<String, BodyMetricEntity>,
    onDismiss: () -> Unit,
    onSave: (LocalDate, Double?, Double?, Int?) -> Unit,
    onDelete: (LocalDate) -> Unit,
) {
    var selectedDate by remember(initialDate) { mutableStateOf(initialDate) }
    val existing = metricsByDate[selectedDate.toString()]
    var weightText by remember(selectedDate) {
        mutableStateOf(existing?.weightKg?.let(::formatKgCompact).orEmpty())
    }
    var waistText by remember(selectedDate) {
        mutableStateOf(existing?.waistCm?.let(::formatKgCompact).orEmpty())
    }
    var weightTimeText by remember(selectedDate) {
        mutableStateOf(existing?.weightTimeMinutes?.let(SleepInferenceEngine::formatMinutesOfDay).orEmpty())
    }

    val parsedWeight = weightText.replace(',', '.').trim().toDoubleOrNull()
        ?.takeIf { it.isFinite() && it in 20.0..350.0 }
    val parsedWaist = waistText.replace(',', '.').trim().toDoubleOrNull()
        ?.takeIf { it.isFinite() && it in 30.0..300.0 }
    val parsedWeightTime = weightTimeText.trim().takeIf { it.isNotEmpty() }
        ?.let(SleepInferenceEngine::parseMinutesOfDay)
    val weightValid = weightText.isBlank() || parsedWeight != null
    val waistValid = waistText.isBlank() || parsedWaist != null
    val timeValid = weightTimeText.isBlank() || parsedWeightTime != null
    val hasExistingBody = existing?.weightKg != null || existing?.waistCm != null
    val canSave = weightValid && waistValid && timeValid && (parsedWeight != null || parsedWaist != null)

    val dateLabel = remember(selectedDate, today) {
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
                        text = dateLabel,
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
                Text("Body · $dateLabel")
            }
        },
        text = {
            val editWaistFocus = remember { FocusRequester() }
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                LabeledNumericBox(
                    label = "Weight (kg)",
                    value = weightText,
                    onValueChange = { weightText = it },
                    isError = !weightValid,
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Decimal,
                        imeAction = ImeAction.Next,
                    ),
                    keyboardActions = KeyboardActions(onNext = { editWaistFocus.requestFocus() }),
                )
                LabeledNumericBox(
                    label = "Waist (cm)",
                    value = waistText,
                    onValueChange = { waistText = it },
                    isError = !waistValid,
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Decimal,
                        imeAction = ImeAction.Done,
                    ),
                    keyboardActions = KeyboardActions(
                        onDone = { if (canSave) onSave(selectedDate, parsedWeight, parsedWaist, parsedWeightTime) },
                    ),
                    focusRequester = editWaistFocus,
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.Bottom,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    LabeledTextBox(
                        label = "Weigh-in Time (HH:mm)",
                        value = weightTimeText,
                        onValueChange = { weightTimeText = it },
                        placeholder = "07:30",
                        isError = !timeValid,
                        keyboardOptions = KeyboardOptions(
                            keyboardType = KeyboardType.Ascii,
                            imeAction = ImeAction.Done,
                        ),
                        keyboardActions = KeyboardActions(
                            onDone = { if (canSave) onSave(selectedDate, parsedWeight, parsedWaist, parsedWeightTime) },
                        ),
                        modifier = Modifier.weight(1f),
                    )
                    if (selectedDate == today) {
                        Box(
                            modifier = Modifier
                                .height(48.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(RepsColors.SurfaceRaised)
                                .border(1.dp, RepsColors.BorderStrong, RoundedCornerShape(8.dp))
                                .clickable {
                                    val now = java.time.LocalTime.now()
                                    weightTimeText = String.format(Locale.US, "%02d:%02d", now.hour, now.minute)
                                }
                                .padding(horizontal = 14.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = "Now",
                                style = MaterialTheme.typography.labelMedium,
                                color = RepsColors.Accent,
                                fontWeight = FontWeight.SemiBold,
                            )
                        }
                    }
                }
                if (!weightValid || !waistValid || !timeValid) {
                    Text(
                        text = when {
                            !weightValid -> "Enter weight between 20 and 350 kg"
                            !waistValid -> "Enter waist between 30 and 300 cm"
                            else -> "Enter time as 24h HH:mm (e.g. 07:45)"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = RepsColors.Alert,
                    )
                }
            }
        },
        confirmButton = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (hasExistingBody) {
                    TextButton(onClick = { onDelete(selectedDate) }) {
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
                        onClick = { onSave(selectedDate, parsedWeight, parsedWaist, parsedWeightTime) },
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

@Composable
fun SyncHubScreen(
    hcStatus: HealthConnectStatus?,
    hcWriteStatus: WriteBackPermissionStatus,
    persistedSyncState: PersistedSyncState?,
    todaySteps: Long?,
    yesterdaySteps: Long?,
    todayStepsDate: String,
    yesterdayStepsDate: String,
    isSyncingSteps: Boolean,
    isSyncingWorkouts: Boolean,
    onBack: () -> Unit,
    onOpenDataBackup: () -> Unit = {},
    onSetWebhookConfig: ((String?, String?) -> Unit)? = null,
    onGrantStepPermissions: () -> Unit,
    onOpenHealthConnectPlayStore: () -> Unit,
    onSyncStepsNow: () -> Unit = {},
    onSyncAllNow: () -> Unit,
    onToggleWriteBack: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    val dateFmt = remember { DateTimeFormatter.ofPattern("MMM d", Locale.US) }
    val numFmt = remember { NumberFormat.getIntegerInstance(Locale.US) }
    val todayStepLabel = runCatching { LocalDate.parse(todayStepsDate).format(dateFmt) }.getOrDefault(todayStepsDate)
    val yesterdayStepLabel = runCatching { LocalDate.parse(yesterdayStepsDate).format(dateFmt) }.getOrDefault(yesterdayStepsDate)
    var showWebhookDialog by remember { mutableStateOf(false) }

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
        ) {
            IconButton(onClick = onBack) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                    contentDescription = "Back",
                    tint = RepsColors.TextPrimary,
                )
            }
            Text(
                text = "Steps & Sync",
                style = MaterialTheme.typography.titleLarge,
                color = RepsColors.TextPrimary,
            )
        }
        HorizontalDivider(color = RepsColors.Border, thickness = 1.dp)

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            FlatCard(contentPadding = PaddingValues(0.dp)) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("Daily Steps", style = MaterialTheme.typography.titleMedium, color = RepsColors.TextPrimary)
                    if (hcStatus?.availability == SdkAvailability.AVAILABLE && hcStatus.allRequiredPermissionsGranted) {
                        Text("Health Connect linked", style = MaterialTheme.typography.labelSmall, color = RepsColors.Gain)
                    }
                }
                HorizontalDivider(color = RepsColors.Border, thickness = 1.dp)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 14.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text("Today ($todayStepLabel)", style = MaterialTheme.typography.bodySmall, color = RepsColors.TextMuted)
                        TabularText(
                            text = todaySteps?.let { numFmt.format(it) } ?: "—",
                            style = MaterialTheme.typography.displaySmall.copy(fontSize = 24.sp, fontWeight = FontWeight.Bold),
                            color = RepsColors.TextPrimary,
                        )
                    }
                    Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text("Yesterday ($yesterdayStepLabel)", style = MaterialTheme.typography.bodySmall, color = RepsColors.TextMuted)
                        TabularText(
                            text = yesterdaySteps?.let { numFmt.format(it) } ?: "—",
                            style = MaterialTheme.typography.displaySmall.copy(fontSize = 24.sp, fontWeight = FontWeight.Bold),
                            color = RepsColors.TextPrimary,
                        )
                    }
                }

                when (hcStatus?.availability) {
                    SdkAvailability.UNAVAILABLE -> {
                        HorizontalDivider(color = RepsColors.Border, thickness = 1.dp)
                        Text(
                            "Health Connect is unavailable on this device.",
                            style = MaterialTheme.typography.bodySmall,
                            color = RepsColors.Alert,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                        )
                    }
                    SdkAvailability.UPDATE_REQUIRED -> {
                        HorizontalDivider(color = RepsColors.Border, thickness = 1.dp)
                        Box(modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
                            OutlinedButton(
                                onClick = onOpenHealthConnectPlayStore,
                                shape = RoundedCornerShape(8.dp),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Text("Install / Update Health Connect")
                            }
                        }
                    }
                    SdkAvailability.AVAILABLE -> if (!hcStatus.allRequiredPermissionsGranted) {
                        HorizontalDivider(color = RepsColors.Border, thickness = 1.dp)
                        Box(modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
                            OutlinedButton(
                                onClick = onGrantStepPermissions,
                                border = androidx.compose.foundation.BorderStroke(1.dp, RepsColors.Accent.copy(alpha = 0.75f)),
                                shape = RoundedCornerShape(8.dp),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Text("Grant Health Connect Permissions", color = RepsColors.Accent, fontWeight = FontWeight.SemiBold)
                            }
                        }
                    }
                    null -> Unit
                }

                HorizontalDivider(color = RepsColors.Border, thickness = 1.dp)
                val canSyncSteps = !isSyncingSteps && hcStatus?.availability == SdkAvailability.AVAILABLE && hcStatus.hasReadSteps
                Box(modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
                    OutlinedButton(
                        onClick = onSyncStepsNow,
                        enabled = canSyncSteps,
                        border = androidx.compose.foundation.BorderStroke(
                            width = 1.dp,
                            color = if (canSyncSteps) RepsColors.BorderStrong else RepsColors.Border,
                        ),
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(44.dp),
                    ) {
                        Text(
                            text = if (isSyncingSteps) "Syncing Steps..." else "Sync Steps Now",
                            color = if (canSyncSteps) RepsColors.TextPrimary else RepsColors.TextMuted,
                            fontWeight = FontWeight.Medium,
                        )
                    }
                }

                HorizontalDivider(color = RepsColors.Border, thickness = 1.dp)
                val writeBackRequested = persistedSyncState?.healthConnectWriteBackEnabled == true
                val writeBackEffective = writeBackRequested && hcWriteStatus.allGranted
                val writeBackAvailable = hcStatus?.availability == SdkAvailability.AVAILABLE
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable(enabled = writeBackAvailable) { onToggleWriteBack(!writeBackEffective) }
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Health Connect Write-Back", style = MaterialTheme.typography.titleSmall, color = RepsColors.TextPrimary)
                        Text(
                            text = when {
                                writeBackEffective -> "Saves workouts and weigh-ins"
                                writeBackRequested && !hcWriteStatus.allGranted -> "Permission revoked — toggle to re-grant"
                                else -> "Write completed workouts and weight"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = if (writeBackRequested && !hcWriteStatus.allGranted) RepsColors.Alert else RepsColors.TextMuted,
                        )
                    }
                    Switch(
                        checked = writeBackEffective,
                        enabled = hcStatus?.availability == SdkAvailability.AVAILABLE,
                        onCheckedChange = onToggleWriteBack,
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = RepsColors.OnAccent,
                            checkedTrackColor = RepsColors.Accent,
                            uncheckedThumbColor = RepsColors.TextSecondary,
                            uncheckedTrackColor = RepsColors.InputSurface,
                            uncheckedBorderColor = RepsColors.BorderStrong,
                            disabledUncheckedThumbColor = RepsColors.TextMuted,
                            disabledUncheckedTrackColor = RepsColors.Surface,
                            disabledUncheckedBorderColor = RepsColors.Border,
                        ),
                    )
                }
            }

            val webhookUrl = persistedSyncState?.webhookUrl ?: com.cutstepssync.WebhookClient.DEFAULT_ENDPOINT_URL
            val webhookToken = persistedSyncState?.webhookToken ?: com.cutstepssync.WebhookClient.DEFAULT_TOKEN
            val webhookConfigured = webhookUrl.isNotBlank()
            FlatCard(contentPadding = PaddingValues(0.dp)) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text("Webhook Sync", style = MaterialTheme.typography.titleMedium, color = RepsColors.TextPrimary)
                        Text(
                            text = if (webhookConfigured) "Every 4 hours" else "Off · Local only",
                            style = MaterialTheme.typography.labelSmall,
                            color = RepsColors.TextMuted,
                        )
                    }
                    if (onSetWebhookConfig != null) {
                        TextButton(
                            onClick = { showWebhookDialog = true },
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                        ) {
                            Text(
                                text = if (webhookConfigured) "Edit" else "Configure",
                                style = MaterialTheme.typography.labelLarge,
                                color = RepsColors.Accent,
                            )
                        }
                    }
                }
                HorizontalDivider(color = RepsColors.Border, thickness = 1.dp)
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                ) {
                    val isAnySyncing = isSyncingSteps || isSyncingWorkouts
                    OutlinedButton(
                        onClick = {
                            if (webhookConfigured) onSyncAllNow() else showWebhookDialog = true
                        },
                        enabled = !isAnySyncing && (webhookConfigured || onSetWebhookConfig != null),
                        border = androidx.compose.foundation.BorderStroke(1.dp, RepsColors.Accent.copy(alpha = 0.7f)),
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(44.dp),
                    ) {
                        if (isAnySyncing) {
                            CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = RepsColors.Accent)
                        } else {
                            Text(
                                text = if (webhookConfigured) "Sync All Now" else "Configure Webhook",
                                color = RepsColors.Accent,
                                fontWeight = FontWeight.SemiBold,
                            )
                        }
                    }
                }
                HorizontalDivider(color = RepsColors.Border, thickness = 1.dp)
                SyncStatusLine(
                    name = "Steps",
                    timestampMs = persistedSyncState?.lastSyncTimestampMs,
                    succeeded = persistedSyncState?.lastSyncSucceeded,
                    rawResponse = persistedSyncState?.lastSyncResponse.orEmpty(),
                )
                HorizontalDivider(color = RepsColors.Border, thickness = 1.dp)
                SyncStatusLine(
                    name = "Workouts",
                    timestampMs = persistedSyncState?.lastWorkoutsSyncTimestampMs,
                    succeeded = persistedSyncState?.lastWorkoutsSyncSucceeded,
                    rawResponse = persistedSyncState?.lastWorkoutsSyncResponse.orEmpty(),
                )
                HorizontalDivider(color = RepsColors.Border, thickness = 1.dp)
                SyncStatusLine(
                    name = "Body & Sleep",
                    timestampMs = persistedSyncState?.lastBodySyncTimestampMs,
                    succeeded = persistedSyncState?.lastBodySyncSucceeded,
                    rawResponse = persistedSyncState?.lastBodySyncResponse.orEmpty(),
                )
            }
            Spacer(modifier = Modifier.height(16.dp))
        }
    }

    if (showWebhookDialog && onSetWebhookConfig != null) {
        val initialUrl = persistedSyncState?.webhookUrl ?: com.cutstepssync.WebhookClient.DEFAULT_ENDPOINT_URL
        val initialToken = persistedSyncState?.webhookToken ?: com.cutstepssync.WebhookClient.DEFAULT_TOKEN
        WebhookConfigDialog(
            initialUrl = initialUrl,
            initialToken = initialToken,
            onDismiss = { showWebhookDialog = false },
            onSave = { url, token ->
                onSetWebhookConfig(url, token)
                showWebhookDialog = false
            },
            onResetDefault = {
                onSetWebhookConfig(null, null)
                showWebhookDialog = false
            },
        )
    }
}

@Composable
private fun SyncStatusLine(
    name: String,
    timestampMs: Long?,
    succeeded: Boolean?,
    rawResponse: String,
) {
    var showRaw by remember(name) { mutableStateOf(false) }
    val stateLabel = when (succeeded) {
        true -> "Synced"
        false -> "Error"
        null -> "—"
    }
    val stateColor = when (succeeded) {
        true -> RepsColors.Gain
        false -> RepsColors.Alert
        null -> RepsColors.TextMuted
    }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .then(if (rawResponse.isNotBlank()) Modifier.clickable { showRaw = !showRaw } else Modifier)
            .padding(horizontal = 14.dp, vertical = 11.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(name, style = MaterialTheme.typography.titleSmall, color = RepsColors.TextPrimary)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                TabularText(stateLabel, MaterialTheme.typography.labelMedium, color = stateColor)
                TabularText(formatSyncTimestamp(timestampMs), MaterialTheme.typography.bodySmall, color = RepsColors.TextMuted)
            }
        }
        if (rawResponse.isNotBlank() && (succeeded == false || showRaw)) {
            val displayMessage = remember(rawResponse) {
                com.cutstepssync.WebhookClient.summarizeDisplayMessage(rawResponse)
            }
            SelectionContainer {
                Text(
                    text = displayMessage,
                    style = MaterialTheme.typography.bodySmall.copy(
                        fontFamily = FontFamily.Monospace,
                        fontSize = 11.sp,
                    ),
                    maxLines = 4,
                    overflow = TextOverflow.Ellipsis,
                    color = if (succeeded == false) RepsColors.Alert else RepsColors.TextSecondary,
                )
            }
        }
    }
}

private fun formatSyncTimestamp(timestampMs: Long?): String {
    if (timestampMs == null) return "Never"
    val fmt = DateTimeFormatter.ofPattern("MMM d, HH:mm", Locale.US)
    return Instant.ofEpochMilli(timestampMs).atZone(ZoneId.systemDefault()).format(fmt)
}
