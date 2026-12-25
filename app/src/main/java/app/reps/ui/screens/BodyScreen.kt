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
import androidx.compose.foundation.lazy.LazyRow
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.reps.data.db.BodyEntryEntity
import app.reps.data.db.SyncStreamStatusEntity
import app.reps.domain.math.BodySleepMath
import app.reps.domain.math.ChartTimeframe
import app.reps.domain.math.DatedMetricPoint
import app.reps.domain.model.NumberFormatters
import app.reps.domain.model.SyncStream
import app.reps.ui.components.HairlineCard
import app.reps.ui.components.SectionHeadingRow
import app.reps.ui.components.StatusBadge
import app.reps.ui.components.TelemetryLineChart
import app.reps.ui.components.TelemetrySeriesPoint
import app.reps.ui.components.TelemetryStatCell
import app.reps.ui.theme.RepsIcons
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.Locale

private enum class BodyMetricTab(val label: String, val unit: String) {
    WEIGHT("Weight", "kg"),
    WAIST("Waist", "cm"),
}

private val BODY_DATE_FMT: DateTimeFormatter = DateTimeFormatter.ofPattern("EEE, d MMM yyyy")
private val BODY_TIMEFRAMES = listOf(
    ChartTimeframe.ONE_MONTH,
    ChartTimeframe.THREE_MONTHS,
    ChartTimeframe.SIX_MONTHS,
    ChartTimeframe.ALL,
)

/**
 * Render the Body Tracker screen with Sheet weights, check-ins, and 7d averages.
 *
 * Protects `SHEET`-owned weights by default while supporting local weigh-ins,
 * Waist (`cm`), editable `HH:mm` timestamps, notes, and moving-average charts.
 */
@Composable
fun BodyScreen(
    today: LocalDate,
    bodyEntries: List<BodyEntryEntity>,
    syncStatuses: List<SyncStreamStatusEntity>,
    webhookConfigured: Boolean,
    isBusy: Boolean,
    onPullSheetWeights: () -> Unit,
    onSaveBodyEntry: (LocalDate, Double?, String?, Double?, String, Boolean) -> Unit,
    onDeleteBodyEntry: (LocalDate) -> Unit,
    onOpenSyncAndBackup: () -> Unit,
) {
    var activeTab by rememberSaveable { mutableStateOf(BodyMetricTab.WEIGHT) }
    var timeframe by rememberSaveable { mutableStateOf(ChartTimeframe.THREE_MONTHS) }
    var editingDateStr by rememberSaveable { mutableStateOf<String?>(null) }
    var showNewCheckIn by rememberSaveable { mutableStateOf(false) }

    val ascEntries = remember(bodyEntries) { bodyEntries.sortedBy { it.date } }
    val entriesByDate = remember(ascEntries) { ascEntries.associateBy { it.date } }

    val weightMaAll = remember(ascEntries) {
        val pts = ascEntries.mapNotNull { row ->
            val w = row.weightKg ?: return@mapNotNull null
            val d = runCatching { LocalDate.parse(row.date) }.getOrNull() ?: return@mapNotNull null
            DatedMetricPoint(d, w)
        }
        BodySleepMath.compute7DayMovingAverage(pts)
    }

    val waistMaAll = remember(ascEntries) {
        val pts = ascEntries.mapNotNull { row ->
            val w = row.waistCm ?: return@mapNotNull null
            val d = runCatching { LocalDate.parse(row.date) }.getOrNull() ?: return@mapNotNull null
            DatedMetricPoint(d, w)
        }
        BodySleepMath.compute7DayMovingAverage(pts)
    }

    val maByDate = remember(weightMaAll) { weightMaAll.associateBy { it.date.toString() } }

    val chartPoints = remember(activeTab, timeframe, weightMaAll, waistMaAll, entriesByDate, today) {
        val source = if (activeTab == BodyMetricTab.WEIGHT) weightMaAll else waistMaAll
        val cutoff = timeframe.cutoffDate(today)
        source
            .filter { cutoff == null || !it.date.isBefore(cutoff) }
            .map { pt ->
                val entity = entriesByDate[pt.date.toString()]
                val sub = buildList {
                    if (activeTab == BodyMetricTab.WEIGHT && !entity?.weightTimeHm.isNullOrBlank()) {
                        add("@ ${entity?.weightTimeHm}")
                    }
                    if (!entity?.weightSource.isNullOrBlank() && activeTab == BodyMetricTab.WEIGHT) {
                        add(entity.weightSource)
                    }
                    if (!entity?.notes.isNullOrBlank()) add(entity.notes)
                }.joinToString(" · ")
                TelemetrySeriesPoint(
                    date = pt.date,
                    primaryValue = pt.rawValue,
                    secondaryValue = pt.movingAverage7d,
                    subtitle = sub,
                )
            }
    }

    val latestWeight = weightMaAll.lastOrNull()
    val latestWaist = waistMaAll.lastOrNull()
    val pullStatus = remember(syncStatuses) {
        syncStatuses.firstOrNull { it.stream == SyncStream.WEIGHTS_PULL.name }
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
            Text("Body Tracker", style = MaterialTheme.typography.titleLarge)
            Row(verticalAlignment = Alignment.CenterVertically) {
                TextButton(onClick = { showNewCheckIn = true }) {
                    Icon(RepsIcons.Plus, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Check-In")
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
            item {
                HairlineCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        TelemetryStatCell(
                            label = "Latest Weight",
                            value = latestWeight?.let {
                                "${NumberFormatters.formatDecimal(it.rawValue, maxDecimals = 2)} kg"
                            } ?: "—",
                            valueColor = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.weight(1f),
                        )
                        TelemetryStatCell(
                            label = "7-Day Avg",
                            value = latestWeight?.let {
                                "${NumberFormatters.formatDecimal(it.movingAverage7d, maxDecimals = 2)} kg"
                            } ?: "—",
                            valueColor = MaterialTheme.colorScheme.secondary,
                            modifier = Modifier.weight(1f),
                        )
                        TelemetryStatCell(
                            label = "Latest Waist",
                            value = latestWaist?.let {
                                "${NumberFormatters.formatDecimal(it.rawValue, maxDecimals = 1)} cm"
                            } ?: "—",
                            modifier = Modifier.weight(1f),
                        )
                    }

                    Spacer(Modifier.height(12.dp))
                    if (webhookConfigured) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Button(
                                enabled = !isBusy,
                                onClick = onPullSheetWeights,
                                modifier = Modifier.weight(1.1f),
                            ) {
                                Icon(RepsIcons.Sync, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    text = "Pull Weights",
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            OutlinedButton(
                                onClick = { showNewCheckIn = true },
                                modifier = Modifier.weight(0.9f),
                            ) {
                                Text(
                                    text = "Log Waist",
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                        if (pullStatus != null && pullStatus.errorMessage.isNotBlank()) {
                            Spacer(Modifier.height(6.dp))
                            Text(
                                text = pullStatus.errorMessage,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.error,
                            )
                        }
                    } else {
                        Button(
                            onClick = { showNewCheckIn = true },
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Icon(RepsIcons.Plus, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = "Log Weight / Waist",
                                maxLines = 1,
                            )
                        }
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = "Optional: configure your Google Sheet webhook in Sync & Backup to pull daily weights automatically.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }

            item {
                HairlineCard {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        BodyMetricTab.entries.forEach { tab ->
                            FilterChip(
                                selected = activeTab == tab,
                                onClick = { activeTab = tab },
                                label = { Text("${tab.label} (${tab.unit})") },
                            )
                        }
                    }
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(BODY_TIMEFRAMES) { tf ->
                            FilterChip(
                                selected = timeframe == tf,
                                onClick = { timeframe = tf },
                                label = { Text(tf.label) },
                            )
                        }
                    }
                    Spacer(Modifier.height(6.dp))
                    TelemetryLineChart(
                        points = chartPoints,
                        unitSuffix = activeTab.unit,
                        primaryLabel = "Daily",
                        secondaryLabel = "7d Avg",
                    )
                }
            }

            item {
                SectionHeadingRow(title = "Body History (${bodyEntries.size})")
            }

            if (bodyEntries.isEmpty()) {
                item {
                    HairlineCard {
                        Text(
                            text = "Pull weights from your Common Sheet, import a FitNotes backup/CSV, or log a waist check-in.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            } else {
                items(bodyEntries, key = { it.date }) { entry ->
                    val parsedDate = remember(entry.date) {
                        runCatching { LocalDate.parse(entry.date) }.getOrNull()
                    }
                    val maPoint = maByDate[entry.date]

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
                                        text = parsedDate?.format(BODY_DATE_FMT) ?: entry.date,
                                        style = MaterialTheme.typography.titleSmall,
                                    )
                                    if (entry.weightKg != null) {
                                        StatusBadge(
                                            text = entry.weightSource,
                                            containerColor = if (entry.weightSource == "SHEET") {
                                                MaterialTheme.colorScheme.secondaryContainer
                                            } else {
                                                MaterialTheme.colorScheme.surfaceContainerHigh
                                            },
                                            contentColor = if (entry.weightSource == "SHEET") {
                                                MaterialTheme.colorScheme.onSecondaryContainer
                                            } else {
                                                MaterialTheme.colorScheme.onSurfaceVariant
                                            },
                                        )
                                    }
                                }

                                Spacer(Modifier.height(4.dp))
                                Text(
                                    text = buildList {
                                        entry.weightKg?.let { w ->
                                            val ts = entry.weightTimeHm?.let { " ($it)" }.orEmpty()
                                            add("${NumberFormatters.formatDecimal(w, maxDecimals = 2)} kg$ts")
                                        }
                                        maPoint?.let { ma ->
                                            add("7d avg ${NumberFormatters.formatDecimal(ma.movingAverage7d, maxDecimals = 2)} kg")
                                        }
                                        entry.waistCm?.let { wc ->
                                            add("Waist ${NumberFormatters.formatDecimal(wc, maxDecimals = 1)} cm")
                                        }
                                    }.joinToString(" · "),
                                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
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
                                IconButton(onClick = { editingDateStr = entry.date }) {
                                    Icon(
                                        RepsIcons.Edit,
                                        contentDescription = "Edit ${entry.date} body entry",
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                IconButton(onClick = { parsedDate?.let(onDeleteBodyEntry) }) {
                                    Icon(
                                        RepsIcons.Trash,
                                        contentDescription = "Delete ${entry.date} body entry",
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

    if (showNewCheckIn || editingDateStr != null) {
        val initialDateStr = editingDateStr ?: today.toString()
        BodyEntryDialog(
            today = today,
            initialDateStr = initialDateStr,
            isNew = editingDateStr == null,
            entriesByDate = entriesByDate,
            onDismiss = {
                showNewCheckIn = false
                editingDateStr = null
            },
            onSave = { date, weight, timeHm, waist, notes, overrideSheet ->
                onSaveBodyEntry(date, weight, timeHm, waist, notes, overrideSheet)
                showNewCheckIn = false
                editingDateStr = null
            },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun BodyEntryDialog(
    today: LocalDate,
    initialDateStr: String,
    isNew: Boolean,
    entriesByDate: Map<String, BodyEntryEntity>,
    onDismiss: () -> Unit,
    onSave: (LocalDate, Double?, String?, Double?, String, Boolean) -> Unit,
) {
    val defaultNowHm = remember {
        val now = LocalTime.now()
        String.format(Locale.US, "%02d:%02d", now.hour, now.minute)
    }

    var dateText by rememberSaveable(initialDateStr) { mutableStateOf(initialDateStr) }
    val matchedEntry = entriesByDate[dateText.trim()]
    val isSheetOwnedDate = matchedEntry?.weightSource == "SHEET" && matchedEntry.weightKg != null

    var waistText by rememberSaveable(dateText) {
        mutableStateOf(matchedEntry?.waistCm?.let { NumberFormatters.formatDecimal(it, maxDecimals = 2) }.orEmpty())
    }
    var weightText by rememberSaveable(dateText) {
        mutableStateOf(matchedEntry?.weightKg?.let { NumberFormatters.formatDecimal(it, maxDecimals = 2) }.orEmpty())
    }
    var timeHmText by rememberSaveable(dateText) {
        mutableStateOf(matchedEntry?.weightTimeHm ?: defaultNowHm)
    }
    var notesText by rememberSaveable(dateText) { mutableStateOf(matchedEntry?.notes.orEmpty()) }
    var overrideSheetWeight by rememberSaveable(dateText) { mutableStateOf(false) }
    var showDatePicker by remember { mutableStateOf(false) }
    var showTimePicker by remember { mutableStateOf(false) }

    val parsedDate = runCatching { LocalDate.parse(dateText.trim()) }.getOrNull()
    val dateWithinBounds = parsedDate != null && !parsedDate.isAfter(today.plusDays(1))
    val parsedWaist = waistText.trim().toDoubleOrNull()?.takeIf { it > 0.0 }
    val parsedWeight = weightText.trim().toDoubleOrNull()?.takeIf { it > 0.0 }
    val normalizedTime = NumberFormatters.normalizeHm(timeHmText)
    val isTimeValid = timeHmText.trim().isEmpty() || normalizedTime != null
    val effectiveWeight = if (isSheetOwnedDate && !overrideSheetWeight) matchedEntry?.weightKg else parsedWeight

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (isNew) "Body Check-In" else "Edit Body Entry") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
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
                    label = { Text("Date (YYYY-MM-DD)") },
                    isError = dateText.isNotBlank() && !dateWithinBounds,
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                if (parsedDate != null && parsedDate.isAfter(today.plusDays(1))) {
                    Text(
                        text = "Date cannot be in the future.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                }

                OutlinedTextField(
                    value = waistText,
                    onValueChange = { waistText = it },
                    label = { Text("Waist (cm)") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.fillMaxWidth(),
                )

                if (isSheetOwnedDate && !overrideSheetWeight) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Sheet Weight: ${NumberFormatters.formatDecimal(matchedEntry?.weightKg ?: 0.0, maxDecimals = 2)} kg",
                                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                                color = MaterialTheme.colorScheme.secondary,
                            )
                            Text(
                                text = "Owned by Common Sheet (preserved automatically)",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        TextButton(onClick = { overrideSheetWeight = true }) {
                            Text("Override")
                        }
                    }
                } else {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = weightText,
                            onValueChange = { weightText = it },
                            label = { Text("Weight (kg · Local)") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            modifier = Modifier.weight(1.05f),
                        )
                        OutlinedTextField(
                            value = timeHmText,
                            onValueChange = { timeHmText = it },
                            label = { Text("Time (HH:mm)") },
                            isError = !isTimeValid,
                            trailingIcon = {
                                TextButton(onClick = { showTimePicker = true }) {
                                    Text("Clock")
                                }
                            },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Text),
                            modifier = Modifier.weight(1.1f),
                        )
                    }
                }

                OutlinedTextField(
                    value = notesText,
                    onValueChange = { notesText = it },
                    label = { Text("Notes (optional)") },
                    minLines = 2,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = {
            Button(
                enabled = dateWithinBounds && isTimeValid &&
                    (parsedWaist != null || effectiveWeight != null || notesText.isNotBlank()),
                onClick = {
                    if (parsedDate != null && dateWithinBounds) {
                        onSave(
                            parsedDate,
                            effectiveWeight,
                            normalizedTime,
                            parsedWaist,
                            notesText,
                            overrideSheetWeight,
                        )
                    }
                },
            ) {
                Text("Save")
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

    if (showTimePicker) {
        val parsedLocalTime = NumberFormatters.parseLocalTimeFlexible(timeHmText) ?: LocalTime.of(8, 0)
        val timePickerState = rememberTimePickerState(
            initialHour = parsedLocalTime.hour,
            initialMinute = parsedLocalTime.minute,
            is24Hour = true,
        )
        AlertDialog(
            onDismissRequest = { showTimePicker = false },
            title = { Text("Weigh-In Time") },
            text = { TimePicker(state = timePickerState) },
            confirmButton = {
                TextButton(
                    onClick = {
                        timeHmText = String.format(Locale.US, "%02d:%02d", timePickerState.hour, timePickerState.minute)
                        showTimePicker = false
                    },
                ) {
                    Text("OK")
                }
            },
            dismissButton = {
                TextButton(onClick = { showTimePicker = false }) { Text("Cancel") }
            },
        )
    }
}
