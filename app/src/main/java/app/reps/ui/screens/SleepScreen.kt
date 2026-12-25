package app.reps.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberTimePickerState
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
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import app.reps.data.AppConfigSnapshot
import app.reps.data.db.SleepEntryEntity
import app.reps.domain.math.BodySleepMath
import app.reps.domain.model.NumberFormatters
import app.reps.domain.model.SleepSource
import app.reps.ui.components.HairlineCard
import app.reps.ui.components.SectionHeadingRow
import app.reps.ui.components.SleepBarPoint
import app.reps.ui.components.SleepTrendBarChart
import app.reps.ui.components.StatusBadge
import app.reps.ui.components.TelemetryStatCell
import app.reps.ui.theme.RepsIcons
import java.math.BigDecimal
import java.math.RoundingMode
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.Locale

private val SLEEP_DATE_FMT: DateTimeFormatter = DateTimeFormatter.ofPattern("EEE, d MMM yyyy")

/**
 * Render the Zero-Battery Automatic Sleep Tracker screen.
 *
 * Displays `UsageStats` onboarding, 7-day circular bedtime and wake averages,
 * 14d/30d bar charts vs target hours, and protected `MANUAL` overrides.
 */
@Composable
fun SleepScreen(
    today: LocalDate,
    sleepEntries: List<SleepEntryEntity>,
    config: AppConfigSnapshot,
    usageAccessGranted: Boolean,
    onOpenUsageAccessSettings: () -> Unit,
    onRescanAutoSleep: () -> Unit,
    onSaveSleepConfig: (Double, Int) -> Unit,
    onSaveManualSleep: (LocalDate, Double, String?, String?, String) -> Unit,
    onUnlockManualToAuto: (LocalDate) -> Unit,
    onDeleteSleepEntry: (LocalDate) -> Unit,
    onOpenSyncAndBackup: () -> Unit,
) {
    var chartDays by rememberSaveable { mutableIntStateOf(14) }
    var showConfigDialog by rememberSaveable { mutableStateOf(false) }
    var manualEditorDateStr by rememberSaveable { mutableStateOf<String?>(null) }
    var showNewManualDialog by rememberSaveable { mutableStateOf(false) }

    val ascEntries = remember(sleepEntries) { sleepEntries.sortedBy { it.date } }
    val entriesByDate = remember(ascEntries) { ascEntries.associateBy { it.date } }

    val sevenDaySummary = remember(ascEntries, config.sleepTargetHours, today) {
        val cutoff = today.minusDays(6)
        val recent7 = ascEntries.filter {
            val d = runCatching { LocalDate.parse(it.date) }.getOrNull() ?: return@filter false
            !d.isBefore(cutoff) && !d.isAfter(today)
        }
        val avgHours = if (recent7.isNotEmpty()) recent7.map { it.durationHours }.average() else null
        val avgBed = BodySleepMath.circularAverageHm(recent7.map { it.sleepStartHm })
        val avgWake = BodySleepMath.circularAverageHm(recent7.map { it.sleepEndHm })
        val met = recent7.count { it.durationHours + 0.01 >= config.sleepTargetHours }
        SevenDayStatsUi(avgHours, avgBed, avgWake, recent7.size, met)
    }

    val chartBars = remember(ascEntries, chartDays, today) {
        val cutoff = today.minusDays((chartDays - 1).toLong())
        ascEntries.mapNotNull { row ->
            val d = runCatching { LocalDate.parse(row.date) }.getOrNull() ?: return@mapNotNull null
            if (d.isBefore(cutoff) || d.isAfter(today)) return@mapNotNull null
            val windowLabel = if (!row.sleepStartHm.isNullOrBlank() && !row.sleepEndHm.isNullOrBlank()) {
                "${row.sleepStartHm}–${row.sleepEndHm}"
            } else {
                ""
            }
            SleepBarPoint(
                date = d,
                hours = row.durationHours,
                source = SleepSource.fromToken(row.source),
                bedWakeLabel = windowLabel,
            )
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
                .padding(start = 16.dp, end = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text("Sleep Tracker", style = MaterialTheme.typography.titleLarge)
            Row(verticalAlignment = Alignment.CenterVertically) {
                TextButton(onClick = { showNewManualDialog = true }) {
                    Icon(RepsIcons.Plus, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Log Night")
                }
                IconButton(onClick = onOpenSyncAndBackup) {
                    Icon(
                        RepsIcons.Sync,
                        contentDescription = "Sync and backup",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }

        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (!usageAccessGranted) {
                item {
                    HairlineCard(
                        borderColor = MaterialTheme.colorScheme.primary,
                    ) {
                        Text(
                            text = "Enable Zero-Battery Automatic Sleep",
                            style = MaterialTheme.typography.titleMedium,
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = "Reps estimates bedtime and wake time passively from Android screen-off and alarm logs (20:00 → 14:00) paired with Health Connect steps, and backfills your past 7 nights on first grant.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Spacer(Modifier.height(10.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(onClick = onOpenUsageAccessSettings) {
                                Text("Grant Usage Access")
                            }
                            OutlinedButton(onClick = onRescanAutoSleep) {
                                Text("Check Again")
                            }
                        }
                    }
                }
            }

            item {
                HairlineCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        TelemetryStatCell(
                            label = "7d Avg",
                            value = sevenDaySummary.avgHours?.let {
                                NumberFormatters.formatHoursAndMinutes(it)
                            } ?: "—",
                            valueColor = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.weight(1.1f),
                        )
                        TelemetryStatCell(
                            label = "Bedtime",
                            value = sevenDaySummary.circularBedHm ?: "—",
                            modifier = Modifier.weight(1f),
                        )
                        TelemetryStatCell(
                            label = "Wake",
                            value = sevenDaySummary.circularWakeHm ?: "—",
                            modifier = Modifier.weight(1f),
                        )
                        TelemetryStatCell(
                            label = "Target",
                            value = if (sevenDaySummary.nightsCount == 0) {
                                "—"
                            } else {
                                "${sevenDaySummary.targetMet}/${sevenDaySummary.nightsCount}"
                            },
                            valueColor = if (sevenDaySummary.nightsCount == 0) {
                                MaterialTheme.colorScheme.onSurface
                            } else if (sevenDaySummary.targetMet > 0) {
                                MaterialTheme.colorScheme.tertiary
                            } else {
                                MaterialTheme.colorScheme.onSurface
                            },
                            modifier = Modifier.weight(0.9f),
                        )
                    }

                    Spacer(Modifier.height(10.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "Target ${NumberFormatters.formatDecimal(config.sleepTargetHours, minDecimals = 1, maxDecimals = 2)} h · Fall-asleep +${config.fallAsleepOffsetMinutes} min",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.weight(1f),
                        )
                        Row {
                            if (usageAccessGranted) {
                                TextButton(onClick = onRescanAutoSleep) { Text("Scan") }
                            }
                            TextButton(onClick = { showConfigDialog = true }) { Text("Target") }
                        }
                    }
                }
            }

            item {
                HairlineCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("Sleep Trend", style = MaterialTheme.typography.titleMedium)
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            FilterChip(
                                selected = chartDays == 14,
                                onClick = { chartDays = 14 },
                                label = { Text("14d") },
                            )
                            FilterChip(
                                selected = chartDays == 30,
                                onClick = { chartDays = 30 },
                                label = { Text("30d") },
                            )
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    SleepTrendBarChart(
                        bars = chartBars,
                        targetHours = config.sleepTargetHours,
                    )
                }
            }

            item {
                SectionHeadingRow(title = "Nightly Log (${sleepEntries.size})")
            }

            if (sleepEntries.isEmpty()) {
                item {
                    HairlineCard {
                        Text(
                            text = if (usageAccessGranted) {
                                "No overnight sleep blocks detected yet — tap 'Scan' above after waking or 'Log Night' to record a night manually."
                            } else {
                                "Grant Usage Access above for automatic 7-day sleep backfill or tap 'Log Night' to enter a night manually."
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            } else {
                items(sleepEntries, key = { it.date }) { entry ->
                    val parsedDate = remember(entry.date) {
                        runCatching { LocalDate.parse(entry.date) }.getOrNull()
                    }
                    val isManual = entry.source.equals("MANUAL", ignoreCase = true)

                    HairlineCard {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    Text(
                                        text = parsedDate?.format(SLEEP_DATE_FMT) ?: entry.date,
                                        style = MaterialTheme.typography.titleSmall,
                                    )
                                    StatusBadge(
                                        text = if (isManual) "MANUAL (Locked)" else "AUTO",
                                        containerColor = if (isManual) {
                                            MaterialTheme.colorScheme.primaryContainer
                                        } else {
                                            MaterialTheme.colorScheme.secondaryContainer
                                        },
                                        contentColor = if (isManual) {
                                            MaterialTheme.colorScheme.onPrimaryContainer
                                        } else {
                                            MaterialTheme.colorScheme.onSecondaryContainer
                                        },
                                    )
                                }

                                Spacer(Modifier.height(4.dp))
                                val windowText = if (!entry.sleepStartHm.isNullOrBlank() && !entry.sleepEndHm.isNullOrBlank()) {
                                    " · ${entry.sleepStartHm} → ${entry.sleepEndHm}"
                                } else {
                                    ""
                                }
                                val hmReadable = NumberFormatters.formatHoursAndMinutes(entry.durationHours)
                                Text(
                                    text = "${NumberFormatters.formatDecimal(entry.durationHours, minDecimals = 1, maxDecimals = 2)} h ($hmReadable)$windowText",
                                    style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold),
                                )

                                if (entry.notes.isNotBlank()) {
                                    Text(
                                        text = entry.notes,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }

                            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                IconButton(onClick = { manualEditorDateStr = entry.date }) {
                                    Icon(
                                        RepsIcons.Edit,
                                        contentDescription = "Edit ${entry.date} sleep",
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                IconButton(onClick = { parsedDate?.let(onDeleteSleepEntry) }) {
                                    Icon(
                                        RepsIcons.Trash,
                                        contentDescription = "Delete ${entry.date} sleep",
                                        tint = MaterialTheme.colorScheme.error,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showConfigDialog) {
        var targetText by rememberSaveable(config.sleepTargetHours) {
            mutableStateOf(NumberFormatters.formatDecimal(config.sleepTargetHours, minDecimals = 1, maxDecimals = 2))
        }
        var offsetText by rememberSaveable(config.fallAsleepOffsetMinutes) {
            mutableStateOf(config.fallAsleepOffsetMinutes.toString())
        }
        val validTarget = targetText.trim().toDoubleOrNull()?.takeIf { it in 3.0..14.0 }
        val validOffset = offsetText.trim().toIntOrNull()?.takeIf { it in 0..60 }

        AlertDialog(
            onDismissRequest = { showConfigDialog = false },
            title = { Text("Sleep Target & Auto Offset") },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    OutlinedTextField(
                        value = targetText,
                        onValueChange = { targetText = it },
                        label = { Text("Nightly sleep target (3–14 h, e.g. 7.5)") },
                        isError = validTarget == null,
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedTextField(
                        value = offsetText,
                        onValueChange = { offsetText = it },
                        label = { Text("Fall-asleep offset (0–60 min)") },
                        isError = validOffset == null,
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            },
            confirmButton = {
                Button(
                    enabled = validTarget != null && validOffset != null,
                    onClick = {
                        if (validTarget != null && validOffset != null) {
                            onSaveSleepConfig(validTarget, validOffset)
                            showConfigDialog = false
                        }
                    },
                ) {
                    Text("Save")
                }
            },
            dismissButton = {
                TextButton(onClick = { showConfigDialog = false }) { Text("Cancel") }
            },
        )
    }

    if (showNewManualDialog || manualEditorDateStr != null) {
        val initialDateStr = manualEditorDateStr ?: today.toString()
        ManualSleepDialog(
            today = today,
            initialDateStr = initialDateStr,
            entriesByDate = entriesByDate,
            usageAccessGranted = usageAccessGranted,
            onDismiss = {
                showNewManualDialog = false
                manualEditorDateStr = null
            },
            onUnlockToAuto = { date ->
                onUnlockManualToAuto(date)
                showNewManualDialog = false
                manualEditorDateStr = null
            },
            onSave = { date, hours, startHm, endHm, notes ->
                onSaveManualSleep(date, hours, startHm, endHm, notes)
                showNewManualDialog = false
                manualEditorDateStr = null
            },
        )
    }
}

private data class SevenDayStatsUi(
    val avgHours: Double?,
    val circularBedHm: String?,
    val circularWakeHm: String?,
    val nightsCount: Int,
    val targetMet: Int,
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ManualSleepDialog(
    today: LocalDate,
    initialDateStr: String,
    entriesByDate: Map<String, SleepEntryEntity>,
    usageAccessGranted: Boolean,
    onDismiss: () -> Unit,
    onUnlockToAuto: (LocalDate) -> Unit,
    onSave: (LocalDate, Double, String?, String?, String) -> Unit,
) {
    var dateText by rememberSaveable(initialDateStr) { mutableStateOf(initialDateStr) }
    val matched = entriesByDate[dateText.trim()]
    var startHm by rememberSaveable(dateText) { mutableStateOf(matched?.sleepStartHm ?: "23:30") }
    var endHm by rememberSaveable(dateText) { mutableStateOf(matched?.sleepEndHm ?: "07:00") }
    var hoursText by rememberSaveable(dateText) {
        mutableStateOf(
            matched?.durationHours?.let { NumberFormatters.formatDecimal(it, minDecimals = 1, maxDecimals = 2) } ?: "7.5",
        )
    }
    var notesText by rememberSaveable(dateText) { mutableStateOf(matched?.notes.orEmpty()) }
    var showDatePicker by remember { mutableStateOf(false) }
    var pickingBedOrWake by remember { mutableStateOf<String?>(null) }

    fun recomputeHoursFromWindow(s: String, e: String) {
        val st = NumberFormatters.parseLocalTimeFlexible(s) ?: return
        val et = NumberFormatters.parseLocalTimeFlexible(e) ?: return
        val sMin = st.hour * 60 + st.minute
        val eMin = et.hour * 60 + et.minute
        val diffMin = if (eMin >= sMin) eMin - sMin else (1440 - sMin) + eMin
        if (diffMin in 15..1200) {
            val h = BigDecimal.valueOf(diffMin / 60.0).setScale(2, RoundingMode.HALF_UP).toDouble()
            hoursText = NumberFormatters.formatDecimal(h, minDecimals = 1, maxDecimals = 2)
        }
    }

    val parsedDate = runCatching { LocalDate.parse(dateText.trim()) }.getOrNull()
    val validDate = parsedDate != null && !parsedDate.isAfter(today.plusDays(1))
    val parsedHours = hoursText.trim().toDoubleOrNull()?.takeIf { it in 0.25..20.0 }
    val normalizedBed = NumberFormatters.normalizeHm(startHm)
    val normalizedWake = NumberFormatters.normalizeHm(endHm)
    val validBed = startHm.trim().isEmpty() || normalizedBed != null
    val validWake = endHm.trim().isEmpty() || normalizedWake != null
    val canUnlockToAuto = matched?.source.equals("MANUAL", ignoreCase = true) && usageAccessGranted

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (matched == null) "Log Manual Sleep" else "Override Sleep (MANUAL)") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(
                    text = "Saving marks this night MANUAL so automatic inference will never overwrite it.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    FilterChip(
                        selected = dateText.trim() == today.toString(),
                        onClick = { dateText = today.toString() },
                        label = { Text("Today") },
                    )
                    FilterChip(
                        selected = dateText.trim() == today.minusDays(1).toString(),
                        onClick = { dateText = today.minusDays(1).toString() },
                        label = { Text("Yesterday") },
                    )
                    TextButton(onClick = { showDatePicker = true }) {
                        Text("Pick Date")
                    }
                }

                OutlinedTextField(
                    value = dateText,
                    onValueChange = { dateText = it },
                    label = { Text("Wake Date (YYYY-MM-DD)") },
                    isError = dateText.isNotBlank() && !validDate,
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = startHm,
                        onValueChange = {
                            startHm = it
                            recomputeHoursFromWindow(it, endHm)
                        },
                        label = { Text("Bed (HH:mm)") },
                        isError = !validBed,
                        trailingIcon = {
                            TextButton(onClick = { pickingBedOrWake = "bed" }) {
                                Text("Clock")
                            }
                        },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Text),
                        modifier = Modifier.weight(1f),
                    )
                    OutlinedTextField(
                        value = endHm,
                        onValueChange = {
                            endHm = it
                            recomputeHoursFromWindow(startHm, it)
                        },
                        label = { Text("Wake (HH:mm)") },
                        isError = !validWake,
                        trailingIcon = {
                            TextButton(onClick = { pickingBedOrWake = "wake" }) {
                                Text("Clock")
                            }
                        },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Text),
                        modifier = Modifier.weight(1f),
                    )
                }
                OutlinedTextField(
                    value = hoursText,
                    onValueChange = { hoursText = it },
                    label = { Text("Sleep Duration (hours)") },
                    isError = parsedHours == null,
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = notesText,
                    onValueChange = { notesText = it },
                    label = { Text("Notes (optional)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                if (canUnlockToAuto && parsedDate != null) {
                    TextButton(onClick = { onUnlockToAuto(parsedDate) }) {
                        Text("Unlock & Re-run Automatic Detection")
                    }
                }
            }
        },
        confirmButton = {
            Button(
                enabled = validDate && parsedHours != null && validBed && validWake,
                onClick = {
                    if (parsedDate != null && validDate && parsedHours != null && validBed && validWake) {
                        onSave(
                            parsedDate,
                            parsedHours,
                            normalizedBed,
                            normalizedWake,
                            notesText,
                        )
                    }
                },
            ) {
                Text("Save Manual")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        },
    )

    if (showDatePicker) {
        val initialMillis = (parsedDate ?: today)
            .atStartOfDay(ZoneOffset.UTC)
            .toInstant()
            .toEpochMilli()
        val pickerState = rememberDatePickerState(initialSelectedDateMillis = initialMillis)
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        pickerState.selectedDateMillis?.let { millis ->
                            val chosen = Instant.ofEpochMilli(millis).atZone(ZoneOffset.UTC).toLocalDate()
                            dateText = chosen.toString()
                        }
                        showDatePicker = false
                    },
                ) {
                    Text("OK")
                }
            },
            dismissButton = {
                TextButton(onClick = { showDatePicker = false }) { Text("Cancel") }
            },
        ) {
            DatePicker(state = pickerState)
        }
    }

    pickingBedOrWake?.let { mode ->
        val currentRaw = if (mode == "bed") startHm else endHm
        val fallback = if (mode == "bed") LocalTime.of(23, 30) else LocalTime.of(7, 0)
        val parsedLocal = NumberFormatters.parseLocalTimeFlexible(currentRaw) ?: fallback
        val tpState = rememberTimePickerState(
            initialHour = parsedLocal.hour,
            initialMinute = parsedLocal.minute,
            is24Hour = true,
        )
        AlertDialog(
            onDismissRequest = { pickingBedOrWake = null },
            title = { Text(if (mode == "bed") "Bedtime" else "Wake Time") },
            text = { TimePicker(state = tpState) },
            confirmButton = {
                TextButton(
                    onClick = {
                        val chosenHm = String.format(Locale.US, "%02d:%02d", tpState.hour, tpState.minute)
                        if (mode == "bed") {
                            startHm = chosenHm
                            recomputeHoursFromWindow(chosenHm, endHm)
                        } else {
                            endHm = chosenHm
                            recomputeHoursFromWindow(startHm, chosenHm)
                        }
                        pickingBedOrWake = null
                    },
                ) {
                    Text("OK")
                }
            },
            dismissButton = {
                TextButton(onClick = { pickingBedOrWake = null }) { Text("Cancel") }
            },
        )
    }
}
