package app.reps.ui.screens

import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import app.reps.data.TemplateDraftItem
import app.reps.data.TemplateLoadMode
import app.reps.data.db.ExerciseEntity
import app.reps.domain.math.PlateCalculator
import app.reps.domain.math.StrengthMath
import app.reps.domain.model.ExerciseType
import app.reps.domain.model.LoggedSetRecord
import app.reps.domain.model.MuscleGroup
import app.reps.domain.model.NumberFormatters
import app.reps.domain.model.PrType
import app.reps.ui.DayTemplateUiModel
import app.reps.ui.components.FullScreenModal
import app.reps.ui.components.HairlineCard
import app.reps.ui.components.StatusBadge
import app.reps.ui.theme.RepsIcons
import java.time.format.DateTimeFormatter
import java.util.Locale

private val SESSION_DATE_FMT: DateTimeFormatter = DateTimeFormatter.ofPattern("EEE, d MMM yyyy")

/**
 * Render a full-screen searchable Exercise Picker with muscle-group filtering.
 *
 * When [onCreateOrUpdateExercise] is supplied, enables inline exercise creation
 * and places Edit and Archive actions inside a safe overflow menu.
 */
@Composable
fun ExercisePickerModal(
    title: String,
    exercises: List<ExerciseEntity>,
    onDismiss: () -> Unit,
    onPickExercise: (Long) -> Unit,
    onCreateOrUpdateExercise: ((Long?, String, String, MuscleGroup, ExerciseType, String, Boolean, (Long) -> Unit) -> Unit)? = null,
    onToggleArchive: ((Long, Boolean) -> Unit)? = null,
) {
    var query by rememberSaveable { mutableStateOf("") }
    var selectedMuscle by rememberSaveable { mutableStateOf<MuscleGroup?>(null) }
    var showArchived by rememberSaveable { mutableStateOf(false) }
    var formTarget by remember { mutableStateOf<ExerciseEntity?>(null) }
    var showCreateNew by rememberSaveable { mutableStateOf(false) }
    val canMutateLibrary = onCreateOrUpdateExercise != null

    val filtered = remember(exercises, query, selectedMuscle, showArchived) {
        val q = query.trim().lowercase(Locale.ROOT)
        exercises.filter { ex ->
            val archMatch = showArchived || !ex.isArchived
            val group = runCatching { MuscleGroup.valueOf(ex.muscleGroup) }
                .getOrElse { MuscleGroup.fromCategoryName(ex.categoryName) }
            val muscleMatch = selectedMuscle == null || group == selectedMuscle
            val textMatch = q.isEmpty() ||
                ex.name.lowercase(Locale.ROOT).contains(q) ||
                ex.categoryName.lowercase(Locale.ROOT).contains(q)
            archMatch && muscleMatch && textMatch
        }
    }

    FullScreenModal(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier.fillMaxSize(),
        ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Row(
                        modifier = Modifier.weight(1f),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        IconButton(onClick = onDismiss) {
                            Icon(RepsIcons.Close, contentDescription = "Close exercise picker")
                        }
                        Text(
                            text = title,
                            style = MaterialTheme.typography.titleLarge,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    if (canMutateLibrary) {
                        TextButton(onClick = { showCreateNew = true }) {
                            Icon(RepsIcons.Plus, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("New Exercise")
                        }
                    }
                }

                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    placeholder = { Text("Search exercises...") },
                    leadingIcon = { Icon(RepsIcons.Search, contentDescription = null) },
                    trailingIcon = {
                        if (query.isNotEmpty()) {
                            IconButton(onClick = { query = "" }) {
                                Icon(RepsIcons.Close, contentDescription = "Clear search")
                            }
                        }
                    },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp),
                )

                LazyRow(
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    item {
                        FilterChip(
                            selected = selectedMuscle == null,
                            onClick = { selectedMuscle = null },
                            label = { Text("All") },
                        )
                    }
                    items(MuscleGroup.entries) { group ->
                        FilterChip(
                            selected = selectedMuscle == group,
                            onClick = { selectedMuscle = if (selectedMuscle == group) null else group },
                            label = { Text(group.displayName) },
                        )
                    }
                    item {
                        FilterChip(
                            selected = showArchived,
                            onClick = { showArchived = !showArchived },
                            label = { Text("Archived") },
                        )
                    }
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                LazyColumn(
                    modifier = Modifier.weight(1f),
                    contentPadding = PaddingValues(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    if (filtered.isEmpty() && query.isNotBlank()) {
                        item {
                            HairlineCard {
                                Text(
                                    text = "No match for \"${query.trim()}\"",
                                    style = MaterialTheme.typography.titleMedium,
                                )
                                if (canMutateLibrary) {
                                    Spacer(Modifier.height(8.dp))
                                    Button(onClick = { showCreateNew = true }) {
                                        Text("Create \"${query.trim()}\"")
                                    }
                                }
                            }
                        }
                    }

                    items(filtered, key = { it.id }) { ex ->
                        val exType = ExerciseType.fromToken(ex.exerciseType)
                        var rowMenuExpanded by remember { mutableStateOf(false) }

                        HairlineCard {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Column(
                                    modifier = Modifier
                                        .weight(1f)
                                        .clickable { onPickExercise(ex.id) }
                                        .padding(vertical = 2.dp),
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    ) {
                                        Text(ex.name, style = MaterialTheme.typography.titleMedium)
                                        if (ex.isArchived) {
                                            StatusBadge(
                                                text = "Archived",
                                                containerColor = MaterialTheme.colorScheme.errorContainer,
                                                contentColor = MaterialTheme.colorScheme.onErrorContainer,
                                            )
                                        }
                                    }
                                    Text(
                                        text = "${ex.categoryName} · ${exType.label}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                    if (ex.formCues.isNotBlank()) {
                                        Text(
                                            text = ex.formCues,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                }

                                if (canMutateLibrary) {
                                    Box {
                                        IconButton(onClick = { rowMenuExpanded = true }) {
                                            Icon(
                                                RepsIcons.MoreVert,
                                                contentDescription = "${ex.name} options",
                                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                            )
                                        }
                                        DropdownMenu(
                                            expanded = rowMenuExpanded,
                                            onDismissRequest = { rowMenuExpanded = false },
                                        ) {
                                            DropdownMenuItem(
                                                text = { Text("Edit Exercise") },
                                                leadingIcon = { Icon(RepsIcons.Edit, contentDescription = null) },
                                                onClick = {
                                                    rowMenuExpanded = false
                                                    formTarget = ex
                                                },
                                            )
                                            if (onToggleArchive != null) {
                                                DropdownMenuItem(
                                                    text = { Text(if (ex.isArchived) "Restore Exercise" else "Archive Exercise") },
                                                    onClick = {
                                                        rowMenuExpanded = false
                                                        onToggleArchive(ex.id, !ex.isArchived)
                                                    },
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
        }

    if (showCreateNew && onCreateOrUpdateExercise != null) {
        ExerciseFormDialog(
            initial = null,
            prefillName = query.trim(),
            prefillMuscle = selectedMuscle ?: MuscleGroup.CHEST,
            onDismiss = { showCreateNew = false },
            onSave = { id, name, cat, group, type, cues, archived ->
                onCreateOrUpdateExercise(id, name, cat, group, type, cues, archived) { newId ->
                    showCreateNew = false
                    onPickExercise(newId)
                }
            },
        )
    }

    formTarget?.let { target ->
        if (onCreateOrUpdateExercise != null) {
            ExerciseFormDialog(
                initial = target,
                onDismiss = { formTarget = null },
                onSave = { id, name, cat, group, type, cues, archived ->
                    onCreateOrUpdateExercise(id, name, cat, group, type, cues, archived) {}
                    formTarget = null
                },
            )
        }
    }
}

/** Render a scrollable dialog for creating or editing an exercise definition. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ExerciseFormDialog(
    initial: ExerciseEntity?,
    prefillName: String = "",
    prefillMuscle: MuscleGroup = MuscleGroup.CHEST,
    onDismiss: () -> Unit,
    onSave: (Long?, String, String, MuscleGroup, ExerciseType, String, Boolean) -> Unit,
) {
    val formKey = initial?.id ?: -1L
    var name by rememberSaveable(formKey) { mutableStateOf(initial?.name ?: prefillName) }
    var muscleGroup by rememberSaveable(formKey) {
        mutableStateOf(
            initial?.let {
                runCatching { MuscleGroup.valueOf(it.muscleGroup) }
                    .getOrElse { _ -> MuscleGroup.fromCategoryName(it.categoryName) }
            } ?: prefillMuscle,
        )
    }
    var exerciseType by rememberSaveable(formKey) {
        mutableStateOf(initial?.let { ExerciseType.fromToken(it.exerciseType) } ?: ExerciseType.WEIGHT_REPS)
    }
    var cues by rememberSaveable(formKey) { mutableStateOf(initial?.formCues.orEmpty()) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (initial == null) "Create Exercise" else "Edit Exercise") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Exercise name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Text("Muscle group", style = MaterialTheme.typography.labelMedium)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    MuscleGroup.entries.forEach { group ->
                        FilterChip(
                            selected = muscleGroup == group,
                            onClick = { muscleGroup = group },
                            label = { Text(group.displayName) },
                        )
                    }
                }
                Text("Exercise type", style = MaterialTheme.typography.labelMedium)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    ExerciseType.entries.forEach { type ->
                        FilterChip(
                            selected = exerciseType == type,
                            onClick = { exerciseType = type },
                            label = { Text(type.label) },
                        )
                    }
                }
                OutlinedTextField(
                    value = cues,
                    onValueChange = { cues = it },
                    label = { Text("Form cues (optional)") },
                    minLines = 2,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = {
            Button(
                enabled = name.isNotBlank(),
                onClick = {
                    onSave(
                        initial?.id,
                        name.trim(),
                        muscleGroup.displayName,
                        muscleGroup,
                        exerciseType,
                        cues.trim(),
                        initial?.isArchived ?: false,
                    )
                },
            ) {
                Text("Save")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        },
    )
}

/**
 * Render the Barbell Plate Calculator modal for custom bars and gym plates.
 *
 * Supports custom bar weights (`18 kg` gym bars, `0 kg` sleds), quick target
 * adjustments, TalkBack sleeve descriptions, and 1-tap apply to the active set.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PlateCalculatorModal(
    initialTargetKg: Double,
    barbellWeightKg: Double,
    availablePlatesKg: List<Double>,
    onSaveConfig: (Double, List<Double>) -> Unit,
    onApplyWeightToSet: (Double) -> Unit,
    onDismiss: () -> Unit,
) {
    var targetText by rememberSaveable {
        mutableStateOf(NumberFormatters.formatDecimal(initialTargetKg, maxDecimals = 2))
    }
    var barText by rememberSaveable {
        mutableStateOf(NumberFormatters.formatDecimal(barbellWeightKg, maxDecimals = 2))
    }
    var showPlateInventory by rememberSaveable { mutableStateOf(false) }
    val activePlates = remember(availablePlatesKg) {
        mutableStateListOf<Double>().apply { addAll(availablePlatesKg) }
    }

    val barKg = barText.toDoubleOrNull()?.coerceAtLeast(0.0) ?: 0.0
    val targetKg = targetText.toDoubleOrNull()?.coerceAtLeast(0.0) ?: 0.0
    val loadout = remember(targetKg, barKg, activePlates.toList()) {
        PlateCalculator.calculate(targetKg, barKg, activePlates.toList())
    }

    val standardPlateCatalog = remember { listOf(25.0, 20.0, 15.0, 10.0, 5.0, 2.5, 1.25, 0.5) }
    val sleeveDescription = remember(loadout) {
        if (loadout.platesPerSide.isEmpty()) {
            "Empty ${NumberFormatters.formatDecimal(loadout.barWeightKg, maxDecimals = 2)} kilogram bar, zero plates per side"
        } else {
            val perSide = loadout.platesPerSide.joinToString(", ") {
                "${it.countPerSide} by ${NumberFormatters.formatDecimal(it.plateKg, maxDecimals = 2)} kilograms"
            }
            "Barbell sleeve showing $perSide per side for ${NumberFormatters.formatDecimal(loadout.achievedTotalKg, maxDecimals = 2)} kilograms total"
        }
    }

    FullScreenModal(
        onDismissRequest = {
            onSaveConfig(barKg, activePlates.toList())
            onDismiss()
        },
    ) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("Barbell Plate Calculator", style = MaterialTheme.typography.titleLarge)
                        IconButton(onClick = {
                            onSaveConfig(barKg, activePlates.toList())
                            onDismiss()
                        }) {
                            Icon(RepsIcons.Close, contentDescription = "Close plate calculator")
                        }
                    }
                }

                item {
                    HairlineCard {
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            OutlinedTextField(
                                value = targetText,
                                onValueChange = { targetText = it },
                                label = { Text("Target Total (kg)") },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                modifier = Modifier.weight(1f),
                            )
                            OutlinedTextField(
                                value = barText,
                                onValueChange = {
                                    barText = it
                                    it.toDoubleOrNull()?.takeIf { v -> v >= 0.0 }?.let { validBar ->
                                        onSaveConfig(validBar, activePlates.toList())
                                    }
                                },
                                label = { Text("Custom Bar (kg)") },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                modifier = Modifier.weight(1f),
                            )
                        }

                        Spacer(Modifier.height(8.dp))
                        Text(
                            text = "Quick Adjust Target",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Spacer(Modifier.height(4.dp))
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            listOf(-5.0, -2.5, 2.5, 5.0, 10.0).forEach { delta ->
                                val prefix = if (delta > 0) "+" else ""
                                OutlinedButton(
                                    onClick = {
                                        val next = (targetKg + delta).coerceAtLeast(barKg)
                                        targetText = NumberFormatters.formatDecimal(next, maxDecimals = 2)
                                    },
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                ) {
                                    Text("$prefix${NumberFormatters.formatDecimal(delta, maxDecimals = 1)} kg")
                                }
                            }
                        }

                        Spacer(Modifier.height(10.dp))
                        Text(
                            text = "Bar Presets",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            listOf(20.0, 18.0, 15.0, 10.0, 0.0).forEach { preset ->
                                val label = if (preset == 0.0) "0 kg (Sled)" else "${NumberFormatters.formatDecimal(preset)} kg"
                                FilterChip(
                                    selected = kotlin.math.abs(barKg - preset) < 0.01,
                                    onClick = {
                                        barText = NumberFormatters.formatDecimal(preset, maxDecimals = 2)
                                        onSaveConfig(preset, activePlates.toList())
                                    },
                                    label = { Text(label) },
                                )
                            }
                        }
                    }
                }

                item {
                    HairlineCard {
                        Text("Per-Side Breakdown", style = MaterialTheme.typography.titleMedium)
                        Spacer(Modifier.height(8.dp))

                        val barColor = MaterialTheme.colorScheme.outline
                        Canvas(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(86.dp)
                                .semantics { contentDescription = sleeveDescription },
                        ) {
                            val cy = size.height / 2f
                            drawRoundRect(
                                color = barColor,
                                topLeft = Offset(8.dp.toPx(), cy - 5.dp.toPx()),
                                size = Size(size.width - 16.dp.toPx(), 10.dp.toPx()),
                                cornerRadius = CornerRadius(4.dp.toPx(), 4.dp.toPx()),
                            )
                            var cursorX = 36.dp.toPx()
                            for (item in loadout.platesPerSide) {
                                val plateColor = plateVisualColor(item.plateKg)
                                val pHeight = (34f + (item.plateKg.toFloat() * 1.8f)).coerceIn(34f, 76f).dp.toPx()
                                val pWidth = (10f + (item.plateKg.toFloat() * 0.35f)).coerceIn(10f, 18f).dp.toPx()
                                repeat(item.countPerSide.coerceAtMost(8)) {
                                    if (cursorX + pWidth < size.width - 16.dp.toPx()) {
                                        drawRoundRect(
                                            color = plateColor,
                                            topLeft = Offset(cursorX, cy - pHeight / 2f),
                                            size = Size(pWidth, pHeight),
                                            cornerRadius = CornerRadius(3.dp.toPx(), 3.dp.toPx()),
                                        )
                                        cursorX += pWidth + 4.dp.toPx()
                                    }
                                }
                            }
                        }

                        Spacer(Modifier.height(8.dp))
                        if (loadout.platesPerSide.isEmpty()) {
                            Text(
                                text = "Empty bar (${NumberFormatters.formatDecimal(loadout.barWeightKg, maxDecimals = 2)} kg) — 0 plates per side.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        } else {
                            Text(
                                text = loadout.platesPerSide.joinToString("  +  ") {
                                    "${it.countPerSide} × ${NumberFormatters.formatDecimal(it.plateKg, maxDecimals = 2)} kg"
                                } + "  per side",
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.primary,
                            )
                        }

                        if (!loadout.isExact) {
                            Spacer(Modifier.height(8.dp))
                            Text(
                                text = "${NumberFormatters.formatDecimal(targetKg, maxDecimals = 2)} kg is between available plate steps.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.error,
                            )
                            Spacer(Modifier.height(6.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedButton(
                                    onClick = {
                                        targetText = NumberFormatters.formatDecimal(loadout.nearestLowerTotalKg, maxDecimals = 2)
                                    },
                                    modifier = Modifier.weight(1f),
                                ) {
                                    Text("Use ${NumberFormatters.formatDecimal(loadout.nearestLowerTotalKg, maxDecimals = 2)} kg")
                                }
                                OutlinedButton(
                                    onClick = {
                                        targetText = NumberFormatters.formatDecimal(loadout.nearestHigherTotalKg, maxDecimals = 2)
                                    },
                                    modifier = Modifier.weight(1f),
                                ) {
                                    Text("Use ${NumberFormatters.formatDecimal(loadout.nearestHigherTotalKg, maxDecimals = 2)} kg")
                                }
                            }
                        }

                        Spacer(Modifier.height(12.dp))
                        Button(
                            onClick = {
                                onSaveConfig(barKg, activePlates.toList())
                                onApplyWeightToSet(loadout.achievedTotalKg)
                            },
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text("Apply ${NumberFormatters.formatDecimal(loadout.achievedTotalKg, maxDecimals = 2)} kg to Current Set")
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
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Available Gym Plates", style = MaterialTheme.typography.titleSmall)
                                Text(
                                    text = activePlates.sortedDescending().joinToString(", ") {
                                        NumberFormatters.formatDecimal(it, maxDecimals = 2)
                                    } + " kg",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            TextButton(onClick = { showPlateInventory = !showPlateInventory }) {
                                Text(if (showPlateInventory) "Done" else "Configure")
                            }
                        }

                        if (showPlateInventory) {
                            Spacer(Modifier.height(8.dp))
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                standardPlateCatalog.forEach { denom ->
                                    val enabled = activePlates.any { kotlin.math.abs(it - denom) < 0.001 }
                                    FilterChip(
                                        selected = enabled,
                                        onClick = {
                                            if (enabled && activePlates.size > 1) {
                                                activePlates.removeAll { kotlin.math.abs(it - denom) < 0.001 }
                                            } else if (!enabled) {
                                                activePlates.add(denom)
                                            }
                                            onSaveConfig(barKg, activePlates.toList())
                                        },
                                        label = { Text("${NumberFormatters.formatDecimal(denom, maxDecimals = 2)} kg") },
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
}

private fun plateVisualColor(kg: Double): Color = when {
    kg >= 25.0 -> Color(0xFFE11D48)
    kg >= 20.0 -> Color(0xFF2563EB)
    kg >= 15.0 -> Color(0xFFEAB308)
    kg >= 10.0 -> Color(0xFF16A34A)
    kg >= 5.0 -> Color(0xFFE2E8F0)
    kg >= 2.5 -> Color(0xFF475569)
    else -> Color(0xFFF59E0B)
}

/**
 * Render the Day Templates manager modal with Replace-vs-Append conflict handling.
 *
 * Supports template creation, in-place ordering, duplication, deletion with Undo,
 * and saving the active day's workout as a reusable template.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TemplatesManagerModal(
    templates: List<DayTemplateUiModel>,
    allExercises: List<ExerciseEntity>,
    dayAlreadyHasExercises: Boolean,
    canSaveToday: Boolean,
    onDismiss: () -> Unit,
    onLoadTemplate: (Long, TemplateLoadMode) -> Unit,
    onSaveTemplate: (Long?, String, String, List<TemplateDraftItem>) -> Unit,
    onDuplicateTemplate: (Long) -> Unit,
    onMoveTemplate: (Long, Boolean) -> Unit,
    onDeleteTemplate: (Long) -> Unit,
    onCreateOrUpdateExercise: (Long?, String, String, MuscleGroup, ExerciseType, String, Boolean, (Long) -> Unit) -> Unit,
    onToggleArchiveExercise: (Long, Boolean) -> Unit,
    onSaveTodayAsTemplate: () -> Unit,
) {
    var pendingLoadTemplate by remember { mutableStateOf<DayTemplateUiModel?>(null) }
    var editorTarget by remember { mutableStateOf<DayTemplateUiModel?>(null) }
    var creatingNew by rememberSaveable { mutableStateOf(false) }

    FullScreenModal(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier.fillMaxSize(),
        ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(onClick = onDismiss) {
                            Icon(RepsIcons.Close, contentDescription = "Close templates")
                        }
                        Text("Day Templates", style = MaterialTheme.typography.titleLarge)
                    }
                    Row {
                        if (canSaveToday) {
                            TextButton(onClick = onSaveTodayAsTemplate) {
                                Text("Save Today")
                            }
                        }
                        TextButton(onClick = { creatingNew = true }) {
                            Icon(RepsIcons.Plus, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("New")
                        }
                    }
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                LazyColumn(
                    modifier = Modifier.weight(1f),
                    contentPadding = PaddingValues(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    if (templates.isEmpty()) {
                        item {
                            HairlineCard {
                                Text("No templates yet", style = MaterialTheme.typography.titleMedium)
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    text = "Create reusable day plans with target sets and rep ranges (e.g. 3 × 8–12).",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                Spacer(Modifier.height(10.dp))
                                Button(onClick = { creatingNew = true }) {
                                    Text("Create Day Template")
                                }
                            }
                        }
                    }

                    itemsIndexed(templates, key = { _, item -> item.template.id }) { idx, tmpl ->
                        HairlineCard {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = tmpl.template.name,
                                    style = MaterialTheme.typography.titleMedium,
                                    modifier = Modifier.weight(1f),
                                )
                                Spacer(Modifier.width(8.dp))
                                Button(
                                    onClick = {
                                        if (dayAlreadyHasExercises) {
                                            pendingLoadTemplate = tmpl
                                        } else {
                                            onLoadTemplate(tmpl.template.id, TemplateLoadMode.REPLACE)
                                        }
                                    },
                                ) {
                                    Text("Load")
                                }
                            }

                            Spacer(Modifier.height(6.dp))
                            tmpl.items.forEach { item ->
                                val itemType = ExerciseType.fromToken(item.exerciseType)
                                val targetLabel = if (itemType == ExerciseType.TIME || itemType == ExerciseType.DISTANCE_TIME) {
                                    NumberFormatters.pluralize(item.targetSets, "set")
                                } else if (item.repRangeMin == item.repRangeMax) {
                                    "${item.targetSets} × ${item.repRangeMin}"
                                } else {
                                    "${item.targetSets} × ${item.repRangeMin}–${item.repRangeMax}"
                                }
                                Text(
                                    text = "• ${item.exerciseName}  ($targetLabel)",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }

                            Spacer(Modifier.height(8.dp))
                            FlowRow(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalArrangement = Arrangement.Center,
                            ) {
                                Row {
                                    IconButton(
                                        enabled = idx > 0,
                                        onClick = { onMoveTemplate(tmpl.template.id, true) },
                                    ) {
                                        Icon(RepsIcons.ArrowUp, contentDescription = "Move ${tmpl.template.name} up")
                                    }
                                    IconButton(
                                        enabled = idx < templates.lastIndex,
                                        onClick = { onMoveTemplate(tmpl.template.id, false) },
                                    ) {
                                        Icon(RepsIcons.ArrowDown, contentDescription = "Move ${tmpl.template.name} down")
                                    }
                                }
                                Row {
                                    TextButton(onClick = { editorTarget = tmpl }) { Text("Edit") }
                                    TextButton(onClick = { onDuplicateTemplate(tmpl.template.id) }) { Text("Duplicate") }
                                    TextButton(onClick = { onDeleteTemplate(tmpl.template.id) }) {
                                        Text("Delete", color = MaterialTheme.colorScheme.error)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

    pendingLoadTemplate?.let { tmpl ->
        AlertDialog(
            onDismissRequest = { pendingLoadTemplate = null },
            title = { Text("Load \"${tmpl.template.name}\"") },
            text = {
                Text("This day already has exercises. Replace the day's plan or append to existing exercises?")
            },
            confirmButton = {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = {
                        val id = tmpl.template.id
                        pendingLoadTemplate = null
                        onLoadTemplate(id, TemplateLoadMode.APPEND)
                    }) {
                        Text("Append")
                    }
                    Button(onClick = {
                        val id = tmpl.template.id
                        pendingLoadTemplate = null
                        onLoadTemplate(id, TemplateLoadMode.REPLACE)
                    }) {
                        Text("Replace")
                    }
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingLoadTemplate = null }) { Text("Cancel") }
            },
        )
    }

    if (creatingNew || editorTarget != null) {
        TemplateEditorDialog(
            initial = editorTarget,
            allExercises = allExercises,
            onCreateOrUpdateExercise = onCreateOrUpdateExercise,
            onToggleArchiveExercise = onToggleArchiveExercise,
            onDismiss = {
                creatingNew = false
                editorTarget = null
            },
            onSave = { id, name, notes, items ->
                onSaveTemplate(id, name, notes, items)
                creatingNew = false
                editorTarget = null
            },
        )
    }
}

private data class EditableTemplateRow(
    val rowKey: Long,
    val exerciseId: Long,
    val setsText: String,
    val minRepsText: String,
    val maxRepsText: String,
)

@Composable
private fun TemplateEditorDialog(
    initial: DayTemplateUiModel?,
    allExercises: List<ExerciseEntity>,
    onCreateOrUpdateExercise: (Long?, String, String, MuscleGroup, ExerciseType, String, Boolean, (Long) -> Unit) -> Unit,
    onToggleArchiveExercise: (Long, Boolean) -> Unit,
    onDismiss: () -> Unit,
    onSave: (Long?, String, String, List<TemplateDraftItem>) -> Unit,
) {
    val editorKey = initial?.template?.id ?: -1L
    var name by rememberSaveable(editorKey) { mutableStateOf(initial?.template?.name.orEmpty()) }
    var notes by rememberSaveable(editorKey) { mutableStateOf(initial?.template?.notes.orEmpty()) }
    var nextRowKey by remember(editorKey) { mutableLongStateOf(1_000L) }
    val draftRows = remember(editorKey) {
        mutableStateListOf<EditableTemplateRow>().apply {
            if (initial != null) {
                initial.items.forEachIndexed { idx, item ->
                    add(
                        EditableTemplateRow(
                            rowKey = idx.toLong() + 1L,
                            exerciseId = item.exerciseId,
                            setsText = item.targetSets.toString(),
                            minRepsText = item.repRangeMin.toString(),
                            maxRepsText = item.repRangeMax.toString(),
                        ),
                    )
                }
            }
        }
    }
    var showAddExercisePicker by remember { mutableStateOf(false) }
    val exById = remember(allExercises) { allExercises.associateBy { it.id } }

    val parsedItems = draftRows.mapNotNull { row ->
        val exType = ExerciseType.fromToken(exById[row.exerciseId]?.exerciseType)
        val isTimed = exType == ExerciseType.TIME || exType == ExerciseType.DISTANCE_TIME
        val sets = row.setsText.trim().toIntOrNull()?.takeIf { it in 1..30 } ?: return@mapNotNull null
        val minR = if (isTimed) 1 else (row.minRepsText.trim().toIntOrNull()?.takeIf { it in 1..200 } ?: return@mapNotNull null)
        val maxR = if (isTimed) 1 else (row.maxRepsText.trim().toIntOrNull()?.takeIf { it in 1..200 } ?: return@mapNotNull null)
        TemplateDraftItem(
            exerciseId = row.exerciseId,
            targetSets = sets,
            repRangeMin = minR,
            repRangeMax = maxR.coerceAtLeast(minR),
        )
    }
    val allRowsValid = draftRows.isNotEmpty() && parsedItems.size == draftRows.size

    FullScreenModal(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier.fillMaxSize(),
        ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(onClick = onDismiss) {
                            Icon(RepsIcons.Close, contentDescription = "Cancel template edit")
                        }
                        Text(
                            text = if (initial == null) "New Day Template" else "Edit Template",
                            style = MaterialTheme.typography.titleLarge,
                        )
                    }
                    Button(
                        enabled = name.isNotBlank() && allRowsValid,
                        onClick = { onSave(initial?.template?.id, name, notes, parsedItems) },
                        modifier = Modifier.padding(end = 8.dp),
                    ) {
                        Text("Save")
                    }
                }

                LazyColumn(
                    modifier = Modifier.weight(1f),
                    contentPadding = PaddingValues(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    item(key = "template_header_fields") {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(
                                value = name,
                                onValueChange = { name = it },
                                label = { Text("Template Name (e.g. Upper A)") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth(),
                            )
                            OutlinedTextField(
                                value = notes,
                                onValueChange = { notes = it },
                                label = { Text("Notes (optional)") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                    }

                    itemsIndexed(draftRows, key = { _, row -> row.rowKey }) { index, row ->
                        val exEntity = exById[row.exerciseId]
                        val exName = exEntity?.name ?: "Exercise"
                        val exType = ExerciseType.fromToken(exEntity?.exerciseType)
                        val isTimed = exType == ExerciseType.TIME || exType == ExerciseType.DISTANCE_TIME
                        HairlineCard {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(exName, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                                Row {
                                    IconButton(
                                        enabled = index > 0,
                                        onClick = {
                                            val prev = draftRows[index - 1]
                                            draftRows[index - 1] = row
                                            draftRows[index] = prev
                                        },
                                    ) {
                                        Icon(RepsIcons.ArrowUp, contentDescription = "Move $exName up")
                                    }
                                    IconButton(
                                        enabled = index < draftRows.lastIndex,
                                        onClick = {
                                            val next = draftRows[index + 1]
                                            draftRows[index + 1] = row
                                            draftRows[index] = next
                                        },
                                    ) {
                                        Icon(RepsIcons.ArrowDown, contentDescription = "Move $exName down")
                                    }
                                    IconButton(onClick = { draftRows.removeAt(index) }) {
                                        Icon(
                                            RepsIcons.Trash,
                                            contentDescription = "Remove $exName",
                                            tint = MaterialTheme.colorScheme.error,
                                        )
                                    }
                                }
                            }
                            Spacer(Modifier.height(6.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedTextField(
                                    value = row.setsText,
                                    onValueChange = { v ->
                                        if (v.all { it.isDigit() } && v.length <= 2) {
                                            draftRows[index] = row.copy(setsText = v)
                                        }
                                    },
                                    label = { Text("Target Sets") },
                                    isError = row.setsText.toIntOrNull()?.let { it in 1..30 } != true,
                                    singleLine = true,
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                    modifier = Modifier.weight(1f),
                                )
                                if (!isTimed) {
                                    OutlinedTextField(
                                        value = row.minRepsText,
                                        onValueChange = { v ->
                                            if (v.all { it.isDigit() } && v.length <= 3) {
                                                draftRows[index] = row.copy(minRepsText = v)
                                            }
                                        },
                                        label = { Text("Min Reps") },
                                        isError = row.minRepsText.toIntOrNull()?.let { it in 1..200 } != true,
                                        singleLine = true,
                                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                        modifier = Modifier.weight(1f),
                                    )
                                    OutlinedTextField(
                                        value = row.maxRepsText,
                                        onValueChange = { v ->
                                            if (v.all { it.isDigit() } && v.length <= 3) {
                                                draftRows[index] = row.copy(maxRepsText = v)
                                            }
                                        },
                                        label = { Text("Max Reps") },
                                        isError = row.maxRepsText.toIntOrNull()?.let { it in 1..200 } != true,
                                        singleLine = true,
                                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                        modifier = Modifier.weight(1f),
                                    )
                                }
                            }
                        }
                    }

                    item(key = "add_template_exercise_btn") {
                        OutlinedButton(
                            onClick = { showAddExercisePicker = true },
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Icon(RepsIcons.Plus, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Add Exercise to Template")
                        }
                    }
                }
            }
        }

    if (showAddExercisePicker) {
        ExercisePickerModal(
            title = "Add to Template",
            exercises = allExercises,
            onDismiss = { showAddExercisePicker = false },
            onPickExercise = { exId ->
                nextRowKey += 1L
                draftRows += EditableTemplateRow(
                    rowKey = nextRowKey,
                    exerciseId = exId,
                    setsText = "3",
                    minRepsText = "8",
                    maxRepsText = "12",
                )
                showAddExercisePicker = false
            },
            onCreateOrUpdateExercise = onCreateOrUpdateExercise,
            onToggleArchive = onToggleArchiveExercise,
        )
    }
}

/** Render recent exercise sessions, PR badges, notes, and an Analytics shortcut. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ExerciseHistoryModal(
    exercise: ExerciseEntity,
    exerciseType: ExerciseType,
    sets: List<LoggedSetRecord>,
    onOpenFullStats: () -> Unit,
    onDismiss: () -> Unit,
) {
    val sessions = remember(sets) {
        sets.groupBy { it.date }
            .entries
            .sortedByDescending { it.key }
    }

    FullScreenModal(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier.fillMaxSize(),
        ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                        IconButton(onClick = onDismiss) {
                            Icon(RepsIcons.Close, contentDescription = "Close history")
                        }
                        Text(
                            text = "${exercise.name} · History",
                            style = MaterialTheme.typography.titleLarge,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    TextButton(onClick = onOpenFullStats) {
                        Text("Charts & Rep-Max")
                    }
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                LazyColumn(
                    modifier = Modifier.weight(1f),
                    contentPadding = PaddingValues(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    if (sessions.isEmpty()) {
                        item {
                            Text(
                                text = "No logged sessions yet for ${exercise.name}.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }

                    items(sessions, key = { it.key.toString() }) { (date, daySets) ->
                        val ordered = daySets.sortedBy { it.setOrder }
                        val top1Rm = if (exerciseType == ExerciseType.WEIGHT_REPS) {
                            ordered.maxOfOrNull { StrengthMath.epleyOneRepMax(it.weightKg ?: 0.0, it.reps ?: 0) }
                        } else {
                            null
                        }

                        HairlineCard {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(date.format(SESSION_DATE_FMT), style = MaterialTheme.typography.titleMedium)
                                if (top1Rm != null && top1Rm > 0.0) {
                                    Text(
                                        text = "Est. 1RM ${NumberFormatters.formatDecimal(top1Rm, maxDecimals = 1)} kg",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.secondary,
                                    )
                                }
                            }
                            Spacer(Modifier.height(6.dp))
                            ordered.forEachIndexed { idx, s ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 2.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(
                                        text = "${idx + 1}.  ${formatSetSummary(s)}",
                                        style = MaterialTheme.typography.bodyMedium,
                                        modifier = Modifier.weight(1f),
                                    )
                                    FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                        PrType.unpack(s.prMask).forEach { pr ->
                                            StatusBadge(
                                                text = pr.badgeLabel,
                                                containerColor = MaterialTheme.colorScheme.tertiaryContainer,
                                                contentColor = MaterialTheme.colorScheme.onTertiaryContainer,
                                            )
                                        }
                                    }
                                }
                                if (s.comment.isNotBlank()) {
                                    Text(
                                        text = "   “${s.comment}”",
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
}
