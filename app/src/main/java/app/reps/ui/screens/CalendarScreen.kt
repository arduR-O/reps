package app.reps.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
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
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.reps.domain.model.LoggedSetRecord
import app.reps.domain.model.MuscleGroup
import app.reps.domain.model.NumberFormatters
import app.reps.ui.components.HairlineCard
import app.reps.ui.components.StatusBadge
import app.reps.ui.components.TelemetryStatCell
import app.reps.ui.theme.RepsIcons
import app.reps.ui.theme.muscleGroupColor
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter

private val MONTH_HEADER_FMT: DateTimeFormatter = DateTimeFormatter.ofPattern("MMMM yyyy")
private val PREVIEW_DATE_FMT: DateTimeFormatter = DateTimeFormatter.ofPattern("EEEE, d MMM yyyy")
private val WEEKDAY_LABELS = listOf("Mon", "Tue", "Wed", "Thu", "Fri", "Sat", "Sun")

/**
 * Render the monthly workout calendar with muscle-group dots and day summaries.
 *
 * Supports filtering by muscle group and jumping directly into any day's workout log.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CalendarScreen(
    today: LocalDate,
    displayedMonth: YearMonth,
    selectedDate: LocalDate,
    allSets: List<LoggedSetRecord>,
    onChangeMonth: (YearMonth) -> Unit,
    onSelectDate: (LocalDate) -> Unit,
    onOpenDayInLog: (LocalDate) -> Unit,
    onOpenSyncAndBackup: () -> Unit,
) {
    var muscleFilter by rememberSaveable { mutableStateOf<MuscleGroup?>(null) }

    val filteredSets = remember(allSets, muscleFilter) {
        if (muscleFilter == null) allSets else allSets.filter { it.muscleGroup == muscleFilter }
    }

    val setsByDate = remember(filteredSets) {
        filteredSets.groupBy { it.date }
    }

    val monthSets = remember(filteredSets, displayedMonth) {
        filteredSets.filter { YearMonth.from(it.date) == displayedMonth }
    }

    val trainedDaysInMonth = remember(monthSets) {
        monthSets.map { it.date }.distinct().size
    }
    val totalSetsInMonth = monthSets.size
    val totalVolumeTonnes = remember(monthSets) {
        monthSets.sumOf { it.volumeKg } / 1000.0
    }

    val selectedDaySets = remember(allSets, selectedDate) {
        allSets.filter { it.date == selectedDate }
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentPadding = PaddingValues(bottom = 20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 52.dp)
                    .padding(horizontal = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    IconButton(onClick = { onChangeMonth(displayedMonth.minusMonths(1)) }) {
                        Icon(RepsIcons.ChevronLeft, contentDescription = "Previous month")
                    }
                    Text(
                        text = displayedMonth.format(MONTH_HEADER_FMT),
                        style = MaterialTheme.typography.titleLarge,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    IconButton(onClick = { onChangeMonth(displayedMonth.plusMonths(1)) }) {
                        Icon(RepsIcons.ChevronRight, contentDescription = "Next month")
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    TextButton(onClick = {
                        onChangeMonth(YearMonth.from(today))
                        onSelectDate(today)
                    }) {
                        Text("Today")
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
        }

        item {
            HairlineCard(modifier = Modifier.padding(horizontal = 14.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    TelemetryStatCell(
                        label = "Trained",
                        value = trainedDaysInMonth.toString(),
                        valueColor = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.weight(1f),
                    )
                    TelemetryStatCell(
                        label = "Sets",
                        value = totalSetsInMonth.toString(),
                        modifier = Modifier.weight(1f),
                    )
                    TelemetryStatCell(
                        label = "Volume",
                        value = "${NumberFormatters.formatDecimal(totalVolumeTonnes, maxDecimals = 1)} t",
                        modifier = Modifier.weight(1f),
                    )
                    TelemetryStatCell(
                        label = "All-Time",
                        value = "${allSets.map { it.date }.distinct().size} d",
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }

        item {
            LazyRow(
                contentPadding = PaddingValues(horizontal = 14.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                item {
                    FilterChip(
                        selected = muscleFilter == null,
                        onClick = { muscleFilter = null },
                        label = { Text("All Muscles") },
                    )
                }
                items(MuscleGroup.entries) { group ->
                    FilterChip(
                        selected = muscleFilter == group,
                        onClick = { muscleFilter = if (muscleFilter == group) null else group },
                        label = { Text(group.displayName) },
                    )
                }
            }
        }

        item {
            HairlineCard(modifier = Modifier.padding(horizontal = 14.dp)) {
                Row(modifier = Modifier.fillMaxWidth()) {
                    WEEKDAY_LABELS.forEach { label ->
                        Text(
                            text = label,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
                Spacer(Modifier.height(6.dp))

                val firstOfMonth = displayedMonth.atDay(1)
                val leadingBlanks = firstOfMonth.dayOfWeek.value - 1
                val daysInMonth = displayedMonth.lengthOfMonth()
                val totalCells = ((leadingBlanks + daysInMonth + 6) / 7) * 7

                for (weekRow in 0 until (totalCells / 7)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        for (dow in 0 until 7) {
                            val cellIndex = weekRow * 7 + dow
                            val dayNumber = cellIndex - leadingBlanks + 1
                            if (dayNumber !in 1..daysInMonth) {
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(48.dp),
                                )
                            } else {
                                val cellDate = displayedMonth.atDay(dayNumber)
                                val daySets = setsByDate[cellDate].orEmpty()
                                val trainedMuscles = daySets.map { it.muscleGroup }.distinct()
                                val isSelected = cellDate == selectedDate
                                val isTodayCell = cellDate == today

                                CalendarDayCell(
                                    dayNumber = dayNumber,
                                    date = cellDate,
                                    trainedMuscles = trainedMuscles,
                                    isSelected = isSelected,
                                    isToday = isTodayCell,
                                    onClick = { onSelectDate(cellDate) },
                                    modifier = Modifier.weight(1f),
                                )
                            }
                        }
                    }
                    Spacer(Modifier.height(4.dp))
                }
            }
        }

        item {
            HairlineCard(modifier = Modifier.padding(horizontal = 14.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = selectedDate.format(PREVIEW_DATE_FMT),
                            style = MaterialTheme.typography.titleMedium,
                        )
                        val exCount = selectedDaySets.map { it.exerciseId }.distinct().size
                        val prCount = selectedDaySets.count { it.prMask != 0 }
                        Text(
                            text = if (selectedDaySets.isEmpty()) {
                                "Rest / unlogged day"
                            } else {
                                val exLabel = NumberFormatters.pluralize(exCount, "exercise")
                                val setLabel = NumberFormatters.pluralize(selectedDaySets.size, "set")
                                val prSuffix = if (prCount > 0) " · ${NumberFormatters.pluralize(prCount, "PR")}" else ""
                                "$exLabel · $setLabel$prSuffix"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Spacer(Modifier.width(8.dp))
                    Button(onClick = { onOpenDayInLog(selectedDate) }) {
                        Text(if (selectedDaySets.isEmpty()) "Log Day" else "Open Log")
                    }
                }

                if (selectedDaySets.isNotEmpty()) {
                    Spacer(Modifier.height(10.dp))
                    val muscles = selectedDaySets.map { it.muscleGroup }.distinct()
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        muscles.forEach { m ->
                            StatusBadge(
                                text = m.displayName,
                                containerColor = muscleGroupColor(m).copy(alpha = 0.2f),
                                contentColor = muscleGroupColor(m),
                            )
                        }
                    }

                    Spacer(Modifier.height(10.dp))
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    Spacer(Modifier.height(8.dp))

                    selectedDaySets.groupBy { it.exerciseId }.values.forEach { exSets ->
                        val first = exSets.first()
                        val topSet = exSets.maxByOrNull {
                            (it.weightKg ?: 0.0) * 100.0 + (it.reps ?: 0) + it.distanceMeters + (it.durationSeconds ?: 0)
                        } ?: first
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 4.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            val setCountLabel = NumberFormatters.pluralize(exSets.size, "set")
                            Text(
                                text = "${first.exerciseName} ($setCountLabel)",
                                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                                modifier = Modifier.weight(1f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = formatSetSummary(topSet),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CalendarDayCell(
    dayNumber: Int,
    date: LocalDate,
    trainedMuscles: List<MuscleGroup>,
    isSelected: Boolean,
    isToday: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val trainedDesc = if (trainedMuscles.isEmpty()) {
        "$date, rest day"
    } else {
        "$date, trained ${trainedMuscles.joinToString { it.displayName }}"
    }

    Surface(
        onClick = onClick,
        modifier = modifier
            .height(48.dp)
            .semantics { contentDescription = trainedDesc },
        shape = RoundedCornerShape(8.dp),
        color = when {
            isSelected -> MaterialTheme.colorScheme.primaryContainer
            trainedMuscles.isNotEmpty() -> MaterialTheme.colorScheme.surfaceContainerHigh
            else -> MaterialTheme.colorScheme.surface
        },
        border = when {
            isSelected -> BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary)
            isToday -> BorderStroke(1.dp, MaterialTheme.colorScheme.secondary)
            else -> null
        },
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(vertical = 4.dp, horizontal = 2.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = dayNumber.toString(),
                style = MaterialTheme.typography.labelLarge.copy(
                    fontWeight = if (trainedMuscles.isNotEmpty() || isToday) FontWeight.Bold else FontWeight.Normal,
                ),
                color = if (isSelected) {
                    MaterialTheme.colorScheme.onPrimaryContainer
                } else {
                    MaterialTheme.colorScheme.onSurface
                },
            )

            if (trainedMuscles.isNotEmpty()) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    trainedMuscles.take(4).forEach { m ->
                        Box(
                            modifier = Modifier
                                .size(6.dp)
                                .background(muscleGroupColor(m), CircleShape),
                        )
                    }
                }
            } else {
                Spacer(Modifier.height(6.dp))
            }
        }
    }
}
