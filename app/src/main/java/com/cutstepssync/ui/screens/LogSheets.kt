package com.cutstepssync.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.cutstepssync.data.csv.FitNotesCsv
import com.cutstepssync.data.db.ExerciseEntity
import com.cutstepssync.data.db.ExerciseType
import com.cutstepssync.data.db.TemplateEntity
import com.cutstepssync.data.db.TemplateExerciseEntity
import com.cutstepssync.data.db.TemplateWithExercises
import com.cutstepssync.data.db.WorkoutSetEntity
import com.cutstepssync.data.db.WorkoutSetWithExercise
import com.cutstepssync.domain.analytics.SessionTonnageSummary
import com.cutstepssync.domain.analytics.WorkoutAnalytics
import com.cutstepssync.ui.QueuedExerciseSlot
import com.cutstepssync.ui.components.BarbellPlateVisual
import com.cutstepssync.ui.components.FlatPrTag
import com.cutstepssync.ui.components.LabeledNumericBox
import com.cutstepssync.ui.components.TabularText
import com.cutstepssync.ui.components.formatDistanceCompact
import com.cutstepssync.ui.components.formatKgCompact
import com.cutstepssync.ui.components.formatKgOneDecimal
import com.cutstepssync.ui.theme.MuscleGroupColors
import com.cutstepssync.ui.theme.RepsColors
import com.cutstepssync.ui.theme.RepsIcons
import java.text.NumberFormat
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

private const val DEFAULT_TEMPLATE_COLOR = "#F5A623"

@Composable
private fun SheetDragHandle() {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 6.dp, bottom = 6.dp),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .width(36.dp)
                .height(4.dp)
                .clip(RoundedCornerShape(2.dp))
                .background(RepsColors.BorderStrong),
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TemplatesModalSheet(
    templates: List<TemplateWithExercises>,
    canSaveToday: Boolean,
    isToday: Boolean = true,
    onDismiss: () -> Unit,
    onSelectTemplate: (TemplateWithExercises) -> Unit,
    onCreateNew: () -> Unit,
    onEditTemplate: (TemplateWithExercises) -> Unit,
    onDeleteTemplate: (TemplateEntity) -> Unit,
    onSaveTodayAsTemplate: () -> Unit,
    onImportTemplatesCsv: () -> Unit = {},
    onExportTemplatesCsv: () -> Unit = {},
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = RepsColors.Surface,
    ) {
        TemplatesSheetContent(
            templates = templates,
            canSaveToday = canSaveToday,
            isToday = isToday,
            onDismiss = onDismiss,
            onSelectTemplate = onSelectTemplate,
            onCreateNew = onCreateNew,
            onEditTemplate = onEditTemplate,
            onDeleteTemplate = onDeleteTemplate,
            onSaveTodayAsTemplate = onSaveTodayAsTemplate,
            onImportTemplatesCsv = onImportTemplatesCsv,
            onExportTemplatesCsv = onExportTemplatesCsv,
        )
    }
}

@Composable
fun TemplatesSheetContent(
    templates: List<TemplateWithExercises>,
    canSaveToday: Boolean,
    onSelectTemplate: (TemplateWithExercises) -> Unit,
    onCreateNew: () -> Unit,
    onEditTemplate: (TemplateWithExercises) -> Unit,
    onDeleteTemplate: (TemplateEntity) -> Unit,
    onSaveTodayAsTemplate: () -> Unit,
    modifier: Modifier = Modifier,
    isToday: Boolean = true,
    onDismiss: () -> Unit = {},
    onImportTemplatesCsv: () -> Unit = {},
    onExportTemplatesCsv: () -> Unit = {},
) {
    val shortDateFmt = remember { DateTimeFormatter.ofPattern("MMM d", Locale.US) }
    var templatePendingDelete by remember { mutableStateOf<TemplateEntity?>(null) }
    var headerMenuExpanded by remember { mutableStateOf(false) }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .padding(bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        SheetDragHandle()

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "Templates",
                style = MaterialTheme.typography.headlineSmall,
                color = RepsColors.TextPrimary,
            )
            Row(
                horizontalArrangement = Arrangement.spacedBy(2.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TextButton(onClick = onCreateNew) {
                    Text("+ New", color = RepsColors.Accent, fontWeight = FontWeight.SemiBold)
                }
                Box {
                    IconButton(
                        onClick = { headerMenuExpanded = true },
                        modifier = Modifier.size(36.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.MoreVert,
                            contentDescription = "Templates options",
                            tint = RepsColors.TextSecondary,
                        )
                    }
                    DropdownMenu(
                        expanded = headerMenuExpanded,
                        onDismissRequest = { headerMenuExpanded = false },
                        containerColor = RepsColors.SurfaceRaised,
                    ) {
                        DropdownMenuItem(
                            text = { Text("Import Templates CSV") },
                            onClick = {
                                headerMenuExpanded = false
                                onImportTemplatesCsv()
                            },
                        )
                        DropdownMenuItem(
                            text = { Text("Export Templates CSV") },
                            enabled = templates.isNotEmpty(),
                            onClick = {
                                headerMenuExpanded = false
                                onExportTemplatesCsv()
                            },
                        )
                    }
                }
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier.size(36.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "Close templates",
                        tint = RepsColors.TextSecondary,
                    )
                }
            }
        }

        if (templates.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(8.dp))
                    .background(RepsColors.Canvas)
                    .border(1.dp, RepsColors.Border, RoundedCornerShape(8.dp))
                    .padding(16.dp),
            ) {
                Text(
                    text = "No templates saved.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = RepsColors.TextMuted,
                )
            }
        } else {
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f, fill = false),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                items(templates, key = { it.template.id }) { tpl ->
                    val ordered = tpl.orderedItems
                    var menuExpanded by remember(tpl.template.id) { mutableStateOf(false) }
                    val lastUsedFormatted = tpl.template.lastUsedDate?.let { raw ->
                        runCatching { LocalDate.parse(raw).format(shortDateFmt) }.getOrDefault(raw)
                    }

                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .background(RepsColors.Canvas)
                            .border(1.dp, RepsColors.Border, RoundedCornerShape(8.dp))
                            .clickable { onSelectTemplate(tpl) }
                            .padding(start = 14.dp, end = 12.dp, top = 10.dp, bottom = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        // Top row: full-width template title + isolated overflow menu (Delete safely out of reach)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 34.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(2.dp),
                            ) {
                                Text(
                                    text = tpl.template.name,
                                    style = MaterialTheme.typography.titleMedium,
                                    color = RepsColors.TextPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                val countText = if (ordered.size == 1) "1 exercise" else "${ordered.size} exercises"
                                TabularText(
                                    text = countText + (lastUsedFormatted?.let { " · Last used $it" } ?: ""),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = RepsColors.TextMuted,
                                )
                            }
                            Box {
                                IconButton(
                                    onClick = { menuExpanded = true },
                                    modifier = Modifier.size(34.dp),
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.MoreVert,
                                        contentDescription = "Template actions",
                                        tint = RepsColors.TextSecondary,
                                        modifier = Modifier.size(18.dp),
                                    )
                                }
                                DropdownMenu(
                                    expanded = menuExpanded,
                                    onDismissRequest = { menuExpanded = false },
                                    containerColor = RepsColors.SurfaceRaised,
                                ) {
                                    DropdownMenuItem(
                                        text = { Text("Edit Template") },
                                        onClick = {
                                            menuExpanded = false
                                            onEditTemplate(tpl)
                                        },
                                    )
                                    DropdownMenuItem(
                                        text = { Text("Delete", color = RepsColors.Alert) },
                                        onClick = {
                                            menuExpanded = false
                                            templatePendingDelete = tpl.template
                                        },
                                    )
                                }
                            }
                        }

                        if (ordered.isNotEmpty()) {
                            Spacer(modifier = Modifier.height(6.dp))
                            HorizontalDivider(color = RepsColors.Border, thickness = 1.dp)
                            Spacer(modifier = Modifier.height(6.dp))
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                ordered.take(5).forEach { item ->
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Text(
                                            text = item.exercise.name,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = RepsColors.TextSecondary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f),
                                        )
                                        Spacer(modifier = Modifier.width(10.dp))
                                        TabularText(
                                            text = item.templateExercise.formatTargetScheme(item.exercise.type),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = RepsColors.TextMuted,
                                        )
                                    }
                                }
                                if (ordered.size > 5) {
                                    Text(
                                        text = "+${ordered.size - 5} more",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = RepsColors.TextMuted,
                                    )
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(8.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 36.dp)
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(RepsColors.Surface)
                                    .border(1.dp, RepsColors.BorderStrong, RoundedCornerShape(6.dp))
                                    .clickable { onEditTemplate(tpl) }
                                    .padding(horizontal = 12.dp, vertical = 6.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = "Edit",
                                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Medium),
                                    color = RepsColors.TextPrimary,
                                )
                            }
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 36.dp)
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(RepsColors.AccentSubtle)
                                    .border(1.dp, RepsColors.Accent.copy(alpha = 0.75f), RoundedCornerShape(6.dp))
                                    .clickable { onSelectTemplate(tpl) }
                                    .padding(horizontal = 12.dp, vertical = 6.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = "Load",
                                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                    color = RepsColors.Accent,
                                )
                            }
                        }
                    }
                }
            }
        }

        if (canSaveToday) {
            OutlinedButton(
                onClick = onSaveTodayAsTemplate,
                shape = RoundedCornerShape(8.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(44.dp),
            ) {
                Icon(RepsIcons.BookmarkAdd, contentDescription = null, tint = RepsColors.TextSecondary, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text(if (isToday) "Save Today as Template" else "Save Day as Template", color = RepsColors.TextPrimary)
            }
        }
    }

    templatePendingDelete?.let { target ->
        AlertDialog(
            onDismissRequest = { templatePendingDelete = null },
            containerColor = RepsColors.Surface,
            title = { Text("Delete \"${target.name}\"?") },
            text = {
                Text(
                    text = "This removes the template permanently. Logged workouts are not affected.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = RepsColors.TextSecondary,
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        onDeleteTemplate(target)
                        templatePendingDelete = null
                    },
                ) {
                    Text("Delete", color = RepsColors.Alert)
                }
            },
            dismissButton = {
                TextButton(onClick = { templatePendingDelete = null }) { Text("Cancel") }
            },
        )
    }
}

private data class BuilderDraftItem(
    val exercise: ExerciseEntity,
    val setsText: String = "3",
    val minRepsText: String = "8",
    val maxRepsText: String = "12",
) {
    val parsedSets: Int? get() = setsText.trim().toIntOrNull()?.takeIf { it in 1..20 }
    val parsedMinReps: Int? get() = minRepsText.trim().toIntOrNull()?.takeIf { it in 1..100 }
    val parsedMaxReps: Int?
        get() = if (maxRepsText.isBlank()) {
            null
        } else {
            maxRepsText.trim().toIntOrNull()?.takeIf { it in 1..100 }
        }
    val usesReps: Boolean
        get() = exercise.type == ExerciseType.WEIGHT_REPS || exercise.type == ExerciseType.BODYWEIGHT_REPS
    val maxValid: Boolean
        get() = maxRepsText.isBlank() || (parsedMaxReps != null && (parsedMinReps == null || parsedMaxReps!! >= parsedMinReps!!))
    val isValid: Boolean
        get() = parsedSets != null && (!usesReps || (parsedMinReps != null && maxValid))
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TemplateBuilderModalSheet(
    existing: TemplateWithExercises?,
    exercises: List<ExerciseEntity>,
    allSets: List<WorkoutSetWithExercise> = emptyList(),
    onDismiss: () -> Unit,
    onCreateExercise: (String, String, ExerciseType, (ExerciseEntity) -> Unit) -> Unit,
    onSave: (Long, String, String, List<TemplateExerciseEntity>) -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = RepsColors.Surface,
    ) {
        TemplateBuilderSheetContent(
            existing = existing,
            exercises = exercises,
            allSets = allSets,
            onDismiss = onDismiss,
            onCreateExercise = onCreateExercise,
            onSave = onSave,
        )
    }
}

@Composable
fun TemplateBuilderSheetContent(
    existing: TemplateWithExercises?,
    exercises: List<ExerciseEntity>,
    onCreateExercise: (String, String, ExerciseType, (ExerciseEntity) -> Unit) -> Unit,
    onSave: (Long, String, String, List<TemplateExerciseEntity>) -> Unit,
    modifier: Modifier = Modifier,
    allSets: List<WorkoutSetWithExercise> = emptyList(),
    onDismiss: () -> Unit = {},
) {
    var name by remember { mutableStateOf(existing?.template?.name.orEmpty()) }
    val draftItems = remember {
        mutableStateListOf<BuilderDraftItem>().apply {
            existing?.orderedItems?.forEach { item ->
                add(
                    BuilderDraftItem(
                        exercise = item.exercise,
                        setsText = item.templateExercise.targetSets.toString(),
                        minRepsText = item.templateExercise.targetReps.toString(),
                        maxRepsText = item.templateExercise.normalizedMaxReps?.toString().orEmpty(),
                    ),
                )
            }
        }
    }
    var showAddPicker by remember { mutableStateOf(false) }
    val allItemsValid = draftItems.isNotEmpty() && draftItems.all { it.isValid }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .padding(bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        SheetDragHandle()

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = if (existing == null) "New Template" else "Edit Template",
                style = MaterialTheme.typography.headlineSmall,
                color = RepsColors.TextPrimary,
            )
            IconButton(
                onClick = onDismiss,
                modifier = Modifier.size(36.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Close,
                    contentDescription = "Close template editor",
                    tint = RepsColors.TextSecondary,
                )
            }
        }

        OutlinedTextField(
            value = name,
            onValueChange = { name = it },
            label = { Text("Template Name") },
            singleLine = true,
            shape = RoundedCornerShape(8.dp),
            modifier = Modifier.fillMaxWidth(),
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "Exercises (${draftItems.size})",
                style = MaterialTheme.typography.titleSmall,
                color = RepsColors.TextSecondary,
            )
            TextButton(onClick = { showAddPicker = true }) {
                Text("+ Add Exercise", color = RepsColors.Accent, fontWeight = FontWeight.SemiBold)
            }
        }

        LazyColumn(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f, fill = false)
                .heightIn(max = 360.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            itemsIndexed(draftItems, key = { _, item -> item.exercise.id }) { idx, item ->
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .background(RepsColors.Canvas)
                        .border(1.dp, RepsColors.Border, RoundedCornerShape(8.dp))
                        .padding(start = 12.dp, end = 6.dp, top = 8.dp, bottom = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = item.exercise.name,
                                style = MaterialTheme.typography.titleSmall,
                                color = RepsColors.TextPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = item.exercise.category,
                                style = MaterialTheme.typography.bodySmall,
                                color = RepsColors.TextMuted,
                            )
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            IconButton(
                                onClick = {
                                    if (idx > 0) {
                                        val moved = draftItems.removeAt(idx)
                                        draftItems.add(idx - 1, moved)
                                    }
                                },
                                enabled = idx > 0,
                                modifier = Modifier.size(40.dp),
                            ) {
                                Icon(
                                    RepsIcons.ArrowUpward,
                                    contentDescription = "Move up",
                                    tint = if (idx > 0) RepsColors.TextSecondary else RepsColors.BorderStrong,
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                            IconButton(
                                onClick = {
                                    if (idx < draftItems.lastIndex) {
                                        val moved = draftItems.removeAt(idx)
                                        draftItems.add(idx + 1, moved)
                                    }
                                },
                                enabled = idx < draftItems.lastIndex,
                                modifier = Modifier.size(40.dp),
                            ) {
                                Icon(
                                    RepsIcons.ArrowDownward,
                                    contentDescription = "Move down",
                                    tint = if (idx < draftItems.lastIndex) RepsColors.TextSecondary else RepsColors.BorderStrong,
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                            Spacer(modifier = Modifier.width(8.dp))
                            IconButton(
                                onClick = { draftItems.removeAt(idx) },
                                modifier = Modifier.size(40.dp),
                            ) {
                                Icon(
                                    Icons.Rounded.Delete,
                                    contentDescription = "Remove ${item.exercise.name}",
                                    tint = RepsColors.Alert,
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                        }
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(end = 6.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        LabeledNumericBox(
                            label = "Sets",
                            value = item.setsText,
                            onValueChange = { next ->
                                draftItems[idx] = item.copy(setsText = next.filter { it.isDigit() }.take(2))
                            },
                            isError = item.parsedSets == null,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            modifier = Modifier.weight(1f),
                        )
                        if (item.usesReps) {
                            LabeledNumericBox(
                                label = "Min Reps",
                                value = item.minRepsText,
                                onValueChange = { next ->
                                    draftItems[idx] = item.copy(minRepsText = next.filter { it.isDigit() }.take(3))
                                },
                                isError = item.parsedMinReps == null,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                modifier = Modifier.weight(1f),
                            )
                            LabeledNumericBox(
                                label = "Max Reps",
                                value = item.maxRepsText,
                                onValueChange = { next ->
                                    draftItems[idx] = item.copy(maxRepsText = next.filter { it.isDigit() }.take(3))
                                },
                                placeholder = "—",
                                isError = !item.maxValid,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }
                }
            }
        }

        HorizontalDivider(color = RepsColors.Border, thickness = 1.dp)

        Button(
            onClick = {
                val entities = draftItems.mapIndexed { idx, draft ->
                    val minR = if (draft.usesReps) (draft.parsedMinReps ?: 8) else 1
                    val maxR = if (draft.usesReps) draft.parsedMaxReps?.takeIf { it > minR } else null
                    TemplateExerciseEntity(
                        templateId = existing?.template?.id ?: 0L,
                        exerciseId = draft.exercise.id,
                        sortOrder = idx,
                        targetSets = draft.parsedSets ?: 3,
                        targetReps = minR,
                        targetRepsMax = maxR,
                    )
                }
                onSave(
                    existing?.template?.id ?: 0L,
                    name.trim(),
                    existing?.template?.accentColorHex ?: DEFAULT_TEMPLATE_COLOR,
                    entities,
                )
            },
            enabled = name.isNotBlank() && allItemsValid,
            shape = RoundedCornerShape(8.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = RepsColors.Accent,
                contentColor = RepsColors.OnAccent,
                disabledContainerColor = RepsColors.SurfaceRaised,
                disabledContentColor = RepsColors.TextMuted,
            ),
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp),
        ) {
            Text("Save Template", fontWeight = FontWeight.SemiBold)
        }
    }

    if (showAddPicker) {
        ExerciseSearchModalSheet(
            exercises = exercises,
            allSets = allSets,
            onDismiss = { showAddPicker = false },
            onSelectExercise = { ex ->
                if (draftItems.none { it.exercise.id == ex.id }) {
                    draftItems.add(BuilderDraftItem(exercise = ex))
                }
                showAddPicker = false
            },
            onCreateExercise = { exName, category, type ->
                onCreateExercise(exName, category, type) { created ->
                    if (draftItems.none { it.exercise.id == created.id }) {
                        draftItems.add(BuilderDraftItem(exercise = created))
                    }
                    showAddPicker = false
                }
            },
        )
    }
}

@Composable
fun TemplateLoadModeDialog(
    templateName: String,
    hasLoggedSets: Boolean,
    isToday: Boolean = true,
    onDismiss: () -> Unit,
    onReplace: () -> Unit,
    onAppend: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = RepsColors.Surface,
        title = {
            Text(
                text = "Load $templateName?",
                style = MaterialTheme.typography.titleMedium,
                color = RepsColors.TextPrimary,
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    text = if (hasLoggedSets) {
                        "This day already has exercises. Replace swaps unlogged exercises and keeps any sets you already logged."
                    } else {
                        "This day already has exercises queued. Replace them or add this template to the end?"
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = RepsColors.TextSecondary,
                )
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = onReplace,
                        shape = RoundedCornerShape(8.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = RepsColors.Accent,
                            contentColor = RepsColors.OnAccent,
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(44.dp),
                    ) {
                        Text("Replace Current Plan", fontWeight = FontWeight.SemiBold)
                    }
                    OutlinedButton(
                        onClick = onAppend,
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(44.dp),
                    ) {
                        Text(
                            text = if (isToday) "Append to Today" else "Append to Day",
                            color = RepsColors.TextPrimary,
                            fontWeight = FontWeight.Medium,
                        )
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        },
    )
}

@Composable
fun ReplaceLoggedExerciseDialog(
    oldExerciseName: String,
    newExerciseName: String,
    loggedSetCount: Int,
    isToday: Boolean = true,
    onDismiss: () -> Unit,
    onMoveSets: () -> Unit,
    onKeepSetsAndAddNext: () -> Unit,
) {
    val setWord = if (loggedSetCount == 1) "1 set" else "$loggedSetCount sets"
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = RepsColors.Surface,
        title = {
            Text(
                text = "Replace $oldExerciseName?",
                style = MaterialTheme.typography.titleMedium,
                color = RepsColors.TextPrimary,
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    text = if (isToday) {
                        "You already logged $setWord on $oldExerciseName today."
                    } else {
                        "You already logged $setWord on $oldExerciseName on this day."
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = RepsColors.TextSecondary,
                )
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = onMoveSets,
                        shape = RoundedCornerShape(8.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = RepsColors.Accent,
                            contentColor = RepsColors.OnAccent,
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 44.dp),
                    ) {
                        Text(
                            text = "Move $setWord to $newExerciseName",
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    OutlinedButton(
                        onClick = onKeepSetsAndAddNext,
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 44.dp),
                    ) {
                        Text(
                            text = "Keep sets & add $newExerciseName next",
                            color = RepsColors.TextPrimary,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        },
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DayQueueManagerModalSheet(
    entries: List<Pair<ExerciseEntity, QueuedExerciseSlot>>,
    loggedCountsByExerciseId: Map<Long, Int>,
    isToday: Boolean = true,
    onDismiss: () -> Unit,
    onMove: (Int, Int) -> Unit,
    onReplace: (ExerciseEntity) -> Unit,
    onRemove: (Long) -> Unit,
    onClearUnlogged: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var confirmClear by remember { mutableStateOf(false) }
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = RepsColors.Surface,
    ) {
        val hasUnlogged = entries.any { (ex, _) -> (loggedCountsByExerciseId[ex.id] ?: 0) == 0 }
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            SheetDragHandle()
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = if (isToday) "Today's Exercises" else "Day's Exercises",
                    style = MaterialTheme.typography.headlineSmall,
                    color = RepsColors.TextPrimary,
                )
                IconButton(onClick = onDismiss, modifier = Modifier.size(36.dp)) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "Close queue manager",
                        tint = RepsColors.TextSecondary,
                    )
                }
            }

            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f, fill = false)
                    .heightIn(max = 380.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                itemsIndexed(entries, key = { _, (ex, _) -> ex.id }) { idx, (ex, slot) ->
                    val logged = loggedCountsByExerciseId[ex.id] ?: 0
                    val subtitle = listOfNotNull(
                        slot.formatTargetScheme(ex.type),
                        if (logged > 0) "$logged logged" else null,
                    ).joinToString(" · ").ifEmpty { ex.category }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .background(RepsColors.Canvas)
                            .border(1.dp, RepsColors.Border, RoundedCornerShape(8.dp))
                            .padding(start = 12.dp, end = 4.dp, top = 8.dp, bottom = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = ex.name,
                                style = MaterialTheme.typography.titleSmall,
                                color = RepsColors.TextPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            TabularText(
                                text = subtitle,
                                style = MaterialTheme.typography.bodySmall,
                                color = RepsColors.TextMuted,
                            )
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            IconButton(
                                onClick = { onReplace(ex) },
                                modifier = Modifier.size(38.dp),
                            ) {
                                Icon(
                                    imageVector = RepsIcons.SwapHoriz,
                                    contentDescription = "Replace ${ex.name}",
                                    tint = RepsColors.Accent,
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                            IconButton(
                                onClick = { if (idx > 0) onMove(idx, idx - 1) },
                                enabled = idx > 0,
                                modifier = Modifier.size(38.dp),
                            ) {
                                Icon(
                                    RepsIcons.ArrowUpward,
                                    contentDescription = "Move up",
                                    tint = if (idx > 0) RepsColors.TextSecondary else RepsColors.BorderStrong,
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                            IconButton(
                                onClick = { if (idx < entries.lastIndex) onMove(idx, idx + 1) },
                                enabled = idx < entries.lastIndex,
                                modifier = Modifier.size(38.dp),
                            ) {
                                Icon(
                                    RepsIcons.ArrowDownward,
                                    contentDescription = "Move down",
                                    tint = if (idx < entries.lastIndex) RepsColors.TextSecondary else RepsColors.BorderStrong,
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                            if (logged == 0) {
                                Spacer(modifier = Modifier.width(6.dp))
                                IconButton(
                                    onClick = { onRemove(ex.id) },
                                    modifier = Modifier.size(38.dp),
                                ) {
                                    Icon(
                                        Icons.Rounded.Delete,
                                        contentDescription = "Remove ${ex.name}",
                                        tint = RepsColors.Alert,
                                        modifier = Modifier.size(18.dp),
                                    )
                                }
                            }
                        }
                    }
                }
            }

            if (hasUnlogged) {
                OutlinedButton(
                    onClick = { confirmClear = true },
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(44.dp),
                ) {
                    Text("Clear Unlogged Exercises", color = RepsColors.Alert)
                }
            }
        }
    }

    if (confirmClear) {
        AlertDialog(
            onDismissRequest = { confirmClear = false },
            containerColor = RepsColors.Surface,
            title = { Text("Clear unlogged exercises?") },
            text = {
                Text(
                    text = "Exercises with logged sets will stay on this day.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = RepsColors.TextSecondary,
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        confirmClear = false
                        onClearUnlogged()
                    },
                ) {
                    Text("Clear", color = RepsColors.Alert)
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmClear = false }) { Text("Cancel") }
            },
        )
    }
}

@Composable
fun SaveTodayTemplateDialog(
    existingTemplateNames: List<String> = emptyList(),
    isToday: Boolean = true,
    onDismiss: () -> Unit,
    onConfirm: (String, String) -> Unit,
) {
    var name by remember { mutableStateOf("") }
    val trimmed = name.trim()
    val matchesExisting = trimmed.isNotEmpty() && existingTemplateNames.any { it.equals(trimmed, ignoreCase = true) }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = RepsColors.Surface,
        title = { Text(if (isToday) "Save Today as Template" else "Save Day as Template") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Template Name") },
                    singleLine = true,
                )
                if (matchesExisting) {
                    Text(
                        text = "Matches an existing template and will update it.",
                        style = MaterialTheme.typography.bodySmall,
                        color = RepsColors.Accent,
                    )
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = trimmed.isNotEmpty(),
                onClick = { onConfirm(trimmed, DEFAULT_TEMPLATE_COLOR) },
            ) {
                Text(if (matchesExisting) "Update Existing" else "Save", color = RepsColors.Accent)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        },
    )
}

@Composable
fun EditExerciseDialog(
    exercise: ExerciseEntity,
    onDismiss: () -> Unit,
    onSave: (String, String, ExerciseType) -> Unit,
) {
    var name by remember(exercise.id) { mutableStateOf(exercise.name) }
    var category by remember(exercise.id) { mutableStateOf(exercise.category) }
    var type by remember(exercise.id) { mutableStateOf(exercise.type) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = RepsColors.Surface,
        title = { Text("Edit Exercise") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Exercise Name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Text("Muscle Group", style = MaterialTheme.typography.labelMedium, color = RepsColors.TextSecondary)
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    MuscleGroupColors.StandardCategories.forEach { cat ->
                        FlatFilterChip(
                            label = cat,
                            selected = category.equals(cat, ignoreCase = true),
                            onClick = { category = cat },
                        )
                    }
                }
                Text("Type", style = MaterialTheme.typography.labelMedium, color = RepsColors.TextSecondary)
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    listOf(
                        ExerciseType.WEIGHT_REPS to "Weight & Reps",
                        ExerciseType.BODYWEIGHT_REPS to "Bodyweight",
                        ExerciseType.DISTANCE_TIME to "Distance & Time",
                        ExerciseType.TIME to "Time",
                    ).forEach { (exType, label) ->
                        FlatFilterChip(
                            label = label,
                            selected = type == exType,
                            onClick = { type = exType },
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = name.isNotBlank(),
                onClick = { onSave(name.trim(), category, type) },
            ) {
                Text("Save", color = if (name.isNotBlank()) RepsColors.Accent else RepsColors.TextMuted)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        },
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ExerciseSearchModalSheet(
    exercises: List<ExerciseEntity>,
    allSets: List<WorkoutSetWithExercise>,
    todayExerciseIds: Set<Long> = emptySet(),
    replacingExerciseName: String? = null,
    initialCategory: String? = null,
    excludedExerciseId: Long? = null,
    onDismiss: () -> Unit,
    onSelectExercise: (ExerciseEntity) -> Unit,
    onCreateExercise: (String, String, ExerciseType) -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = RepsColors.Surface,
    ) {
        ExerciseSearchSheetContent(
            exercises = exercises,
            allSets = allSets,
            todayExerciseIds = todayExerciseIds,
            replacingExerciseName = replacingExerciseName,
            initialCategory = initialCategory,
            excludedExerciseId = excludedExerciseId,
            onDismiss = onDismiss,
            onSelectExercise = onSelectExercise,
            onCreateExercise = onCreateExercise,
        )
    }
}

@Composable
fun ExerciseSearchSheetContent(
    exercises: List<ExerciseEntity>,
    allSets: List<WorkoutSetWithExercise>,
    onSelectExercise: (ExerciseEntity) -> Unit,
    onCreateExercise: (String, String, ExerciseType) -> Unit,
    modifier: Modifier = Modifier,
    todayExerciseIds: Set<Long> = emptySet(),
    replacingExerciseName: String? = null,
    initialCategory: String? = null,
    excludedExerciseId: Long? = null,
    onDismiss: () -> Unit = {},
) {
    var query by remember { mutableStateOf("") }
    var selectedCategory by remember(initialCategory) {
        val validInitial = initialCategory?.takeIf { cat ->
            MuscleGroupColors.StandardCategories.any { it.equals(cat, ignoreCase = true) }
        }
        mutableStateOf(validInitial)
    }
    var showCreateForm by remember { mutableStateOf(false) }
    var newName by remember { mutableStateOf("") }
    var newCategory by remember(initialCategory) { mutableStateOf(initialCategory?.takeIf { it.isNotBlank() } ?: "Chest") }
    var newType by remember { mutableStateOf(ExerciseType.WEIGHT_REPS) }

    val availableExercises = remember(exercises, excludedExerciseId) {
        if (excludedExerciseId == null) exercises else exercises.filterNot { it.id == excludedExerciseId }
    }

    val recentExercises = remember(availableExercises, allSets) {
        val activeMap = availableExercises.associateBy { it.id }
        allSets
            .sortedWith(compareByDescending<WorkoutSetWithExercise> { it.set.date }.thenByDescending { it.set.timestamp })
            .map { it.exercise.id }
            .distinct()
            .mapNotNull { activeMap[it] }
            .take(4)
    }

    val filtered = remember(availableExercises, query, selectedCategory) {
        val tokens = query.trim().lowercase().split(" ").filter { it.isNotBlank() }
        availableExercises
            .filter { ex ->
                val catOk = selectedCategory == null || ex.category.equals(selectedCategory, ignoreCase = true)
                val haystack = "${ex.name} ${ex.category}".lowercase()
                catOk && tokens.all { token -> haystack.contains(token) }
            }
            .sortedBy { it.name.lowercase(Locale.ROOT) }
    }

    val showRecentSection = query.isBlank() && selectedCategory == null && recentExercises.isNotEmpty()

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        SheetDragHandle()

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = when {
                        showCreateForm -> "New Exercise"
                        replacingExerciseName != null -> "Replace Exercise"
                        else -> "Exercises"
                    },
                    style = MaterialTheme.typography.headlineSmall,
                    color = RepsColors.TextPrimary,
                )
                if (!showCreateForm && replacingExerciseName != null) {
                    Text(
                        text = "Replacing $replacingExerciseName",
                        style = MaterialTheme.typography.bodySmall,
                        color = RepsColors.TextMuted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                TextButton(
                    onClick = {
                        if (!showCreateForm && query.isNotBlank()) newName = query.trim()
                        showCreateForm = !showCreateForm
                    },
                ) {
                    Text(
                        text = if (showCreateForm) "Search" else "+ Create",
                        color = RepsColors.Accent,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier.size(36.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "Close exercises",
                        tint = RepsColors.TextSecondary,
                    )
                }
            }
        }

        if (showCreateForm) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                OutlinedTextField(
                    value = newName,
                    onValueChange = { newName = it },
                    label = { Text("Exercise Name") },
                    singleLine = true,
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier.fillMaxWidth(),
                )
                Text("Muscle Group", style = MaterialTheme.typography.labelMedium, color = RepsColors.TextSecondary)
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    MuscleGroupColors.StandardCategories.forEach { cat ->
                        val selected = newCategory == cat
                        FlatFilterChip(
                            label = cat,
                            selected = selected,
                            onClick = { newCategory = cat },
                        )
                    }
                }
                Text("Type", style = MaterialTheme.typography.labelMedium, color = RepsColors.TextSecondary)
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    listOf(
                        ExerciseType.WEIGHT_REPS to "Weight & Reps",
                        ExerciseType.BODYWEIGHT_REPS to "Bodyweight",
                        ExerciseType.DISTANCE_TIME to "Distance & Time",
                        ExerciseType.TIME to "Time",
                    ).forEach { (type, label) ->
                        FlatFilterChip(
                            label = label,
                            selected = newType == type,
                            onClick = { newType = type },
                        )
                    }
                }
                Button(
                    onClick = { onCreateExercise(newName.trim(), newCategory, newType) },
                    enabled = newName.isNotBlank(),
                    shape = RoundedCornerShape(8.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = RepsColors.Accent,
                        contentColor = RepsColors.OnAccent,
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp),
                ) {
                    Text("Create Exercise", fontWeight = FontWeight.SemiBold)
                }
            }
        } else {
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                placeholder = { Text("Search exercises", color = RepsColors.TextMuted) },
                leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null, tint = RepsColors.TextMuted) },
                singleLine = true,
                shape = RoundedCornerShape(8.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
            )

            val categoryRowState = rememberLazyListState()
            LaunchedEffect(initialCategory) {
                val catIdx = MuscleGroupColors.StandardCategories.indexOfFirst {
                    it.equals(initialCategory, ignoreCase = true)
                }
                if (catIdx >= 0) {
                    // +1 for "All" item at index 0
                    categoryRowState.scrollToItem(catIdx)
                }
            }
            LazyRow(
                state = categoryRowState,
                modifier = Modifier.fillMaxWidth(),
                contentPadding = PaddingValues(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                item(key = "cat_all") {
                    FlatFilterChip(
                        label = "All",
                        selected = selectedCategory == null,
                        onClick = { selectedCategory = null },
                    )
                }
                items(MuscleGroupColors.StandardCategories, key = { it }) { cat ->
                    FlatFilterChip(
                        label = cat,
                        selected = selectedCategory == cat,
                        onClick = { selectedCategory = if (selectedCategory == cat) null else cat },
                    )
                }
            }

            if (filtered.isEmpty()) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(RepsColors.Canvas)
                        .border(1.dp, RepsColors.Border, RoundedCornerShape(8.dp))
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Text(
                        text = if (selectedCategory != null) {
                            "No matching exercises in $selectedCategory."
                        } else {
                            "No matching exercises."
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = RepsColors.TextMuted,
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (selectedCategory != null) {
                            OutlinedButton(
                                onClick = { selectedCategory = null },
                                shape = RoundedCornerShape(8.dp),
                            ) {
                                Text("Show All Muscles", color = RepsColors.TextPrimary)
                            }
                        }
                        if (query.isNotBlank()) {
                            OutlinedButton(
                                onClick = {
                                    newName = query.trim()
                                    showCreateForm = true
                                },
                                shape = RoundedCornerShape(8.dp),
                            ) {
                                Text("+ Create \"${query.trim()}\"", color = RepsColors.Accent)
                            }
                        }
                    }
                }
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f, fill = false)
                        .padding(horizontal = 16.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(RepsColors.Canvas)
                        .border(1.dp, RepsColors.Border, RoundedCornerShape(8.dp)),
                ) {
                    if (showRecentSection) {
                        item(key = "hdr_recent") {
                            Text(
                                text = "Recent",
                                style = MaterialTheme.typography.labelSmall,
                                color = RepsColors.TextMuted,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(RepsColors.SurfaceRaised)
                                    .padding(horizontal = 14.dp, vertical = 6.dp),
                            )
                            HorizontalDivider(color = RepsColors.Border, thickness = 1.dp)
                        }
                        itemsIndexed(recentExercises, key = { _, ex -> "recent_${ex.id}" }) { idx, ex ->
                            ExercisePickerRow(
                                exercise = ex,
                                inToday = ex.id in todayExerciseIds,
                                onClick = { onSelectExercise(ex) },
                            )
                            if (idx < recentExercises.lastIndex) {
                                HorizontalDivider(color = RepsColors.Border, thickness = 1.dp)
                            }
                        }
                        item(key = "hdr_all") {
                            HorizontalDivider(color = RepsColors.Border, thickness = 1.dp)
                            Text(
                                text = "All Exercises (A–Z)",
                                style = MaterialTheme.typography.labelSmall,
                                color = RepsColors.TextMuted,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(RepsColors.SurfaceRaised)
                                    .padding(horizontal = 14.dp, vertical = 6.dp),
                            )
                            HorizontalDivider(color = RepsColors.Border, thickness = 1.dp)
                        }
                    }

                    itemsIndexed(filtered, key = { _, ex -> ex.id }) { idx, ex ->
                        ExercisePickerRow(
                            exercise = ex,
                            inToday = ex.id in todayExerciseIds,
                            onClick = { onSelectExercise(ex) },
                        )
                        if (idx < filtered.lastIndex) {
                            HorizontalDivider(color = RepsColors.Border, thickness = 1.dp)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ExercisePickerRow(
    exercise: ExerciseEntity,
    inToday: Boolean,
    onClick: () -> Unit,
) {
    val modeCue = when (exercise.type) {
        ExerciseType.BODYWEIGHT_REPS -> " · Bodyweight"
        ExerciseType.DISTANCE_TIME -> " · Distance"
        ExerciseType.TIME -> " · Timed"
        ExerciseType.WEIGHT_REPS -> ""
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        // Keep every exercise name flush on one straight left baseline for effortless A–Z scanning
        Text(
            text = exercise.name,
            style = MaterialTheme.typography.bodyLarge,
            color = RepsColors.TextPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        Spacer(modifier = Modifier.width(10.dp))
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = "${exercise.category}$modeCue",
                style = MaterialTheme.typography.bodySmall,
                color = RepsColors.TextMuted,
            )
            // Fixed trailing column keeps checkmarks aligned vertically across every row
            Box(
                modifier = Modifier.width(18.dp),
                contentAlignment = Alignment.Center,
            ) {
                if (inToday) {
                    Icon(
                        imageVector = Icons.Rounded.Check,
                        contentDescription = "In today's log",
                        tint = RepsColors.Gain,
                        modifier = Modifier.size(15.dp),
                    )
                }
            }
        }
    }
}

@Composable
fun FlatFilterChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    horizontalPadding: Dp = 10.dp,
) {
    Box(
        modifier = modifier
            .heightIn(min = 32.dp)
            .clip(RoundedCornerShape(6.dp))
            .background(if (selected) RepsColors.AccentSubtle else RepsColors.Canvas)
            .border(
                width = 1.dp,
                color = if (selected) RepsColors.Accent else RepsColors.Border,
                shape = RoundedCornerShape(6.dp),
            )
            .clickable(onClick = onClick)
            .padding(horizontal = horizontalPadding, vertical = 5.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium.copy(fontSize = 12.sp),
            color = if (selected) RepsColors.Accent else RepsColors.TextSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/**
 * Quiet neutral metric chip for card-local controls so card switchers never visually collide
 * with global amber timeframe chips.
 */
@Composable
fun QuietMetricChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    horizontalPadding: Dp = 10.dp,
) {
    Box(
        modifier = modifier
            .heightIn(min = 32.dp)
            .clip(RoundedCornerShape(6.dp))
            .background(if (selected) RepsColors.SurfaceRaised else RepsColors.Canvas)
            .border(
                width = 1.dp,
                color = if (selected) RepsColors.TextSecondary.copy(alpha = 0.65f) else RepsColors.Border,
                shape = RoundedCornerShape(6.dp),
            )
            .clickable(onClick = onClick)
            .padding(horizontal = horizontalPadding, vertical = 5.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium.copy(
                fontSize = 12.sp,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
            ),
            color = if (selected) RepsColors.TextPrimary else RepsColors.TextMuted,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SessionRecapModalSheet(
    date: LocalDate,
    summary: SessionTonnageSummary,
    hcWriteBackEnabled: Boolean,
    hasWriteExercisePermission: Boolean,
    isSyncing: Boolean,
    onDismiss: () -> Unit,
    onConfirmFinish: (Boolean) -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var writeToHc by remember(hcWriteBackEnabled, hasWriteExercisePermission) {
        mutableStateOf(hcWriteBackEnabled && hasWriteExercisePermission)
    }
    val numFmt = remember { NumberFormat.getIntegerInstance(Locale.US) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = RepsColors.Surface,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = "Finish Workout · $date",
                style = MaterialTheme.typography.headlineSmall,
                color = RepsColors.TextPrimary,
            )

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(8.dp))
                    .background(RepsColors.Canvas)
                    .border(1.dp, RepsColors.Border, RoundedCornerShape(8.dp))
                    .padding(12.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                RecapStat("Sets", summary.totalSets.toString())
                RecapStat("Tonnage", "${numFmt.format(summary.totalTonnageKg.toInt())} kg")
                RecapStat("PRs", summary.prCount.toString())
            }

            summary.deltaPercentVsPrevious?.let { delta ->
                val text = String.format(Locale.US, "%+.1f%% vs previous matching session", delta)
                TabularText(
                    text = text,
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (delta >= 0.0) RepsColors.Gain else RepsColors.Alert,
                )
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(8.dp))
                    .background(RepsColors.Canvas)
                    .border(1.dp, RepsColors.Border, RoundedCornerShape(8.dp))
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Write to Health Connect", style = MaterialTheme.typography.titleSmall, color = RepsColors.TextPrimary)
                    Text(
                        text = if (hasWriteExercisePermission) "Saves session to Health Connect" else "Enable write-back in Body tab",
                        style = MaterialTheme.typography.bodySmall,
                        color = RepsColors.TextMuted,
                    )
                }
                Switch(
                    checked = writeToHc,
                    enabled = hasWriteExercisePermission,
                    onCheckedChange = { writeToHc = it },
                )
            }

            Button(
                onClick = { onConfirmFinish(writeToHc) },
                enabled = !isSyncing,
                shape = RoundedCornerShape(8.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = RepsColors.Accent,
                    contentColor = RepsColors.OnAccent,
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp),
            ) {
                if (isSyncing) {
                    CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp, color = RepsColors.OnAccent)
                } else {
                    Text("Finish Workout", fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}

@Composable
private fun RecapStat(label: String, value: String) {
    Column {
        Text(label, style = MaterialTheme.typography.bodySmall, color = RepsColors.TextMuted)
        TabularText(value, MaterialTheme.typography.titleMedium, color = RepsColors.TextPrimary)
    }
}

@Composable
fun PlateCalculatorDialog(
    targetWeightKg: Double,
    defaultBarWeightKg: Double = 20.0,
    onDismiss: () -> Unit,
) {
    var barWeightKg by remember(defaultBarWeightKg) { mutableStateOf(defaultBarWeightKg) }
    val breakdown = remember(targetWeightKg, barWeightKg) {
        WorkoutAnalytics.calculatePlates(targetWeightKg = targetWeightKg, barWeightKg = barWeightKg)
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = RepsColors.Surface,
        title = {
            Text(
                text = "Plates · ${formatKgCompact(targetWeightKg)} kg",
                style = MaterialTheme.typography.titleMedium,
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    listOf(20.0, 15.0, 10.0).forEach { barOpt ->
                        FlatFilterChip(
                            label = "${formatKgCompact(barOpt)} kg bar",
                            selected = kotlin.math.abs(barWeightKg - barOpt) < 0.01,
                            onClick = { barWeightKg = barOpt },
                        )
                    }
                }
                BarbellPlateVisual(breakdown = breakdown)
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("Close", color = RepsColors.Accent)
            }
        },
    )
}

@Composable
fun ExerciseNotesDialog(
    exerciseName: String,
    initialNotes: String,
    onDismiss: () -> Unit,
    onSave: (String) -> Unit,
) {
    var notes by remember(exerciseName, initialNotes) { mutableStateOf(initialNotes) }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = RepsColors.Surface,
        title = {
            Text(
                text = exerciseName,
                style = MaterialTheme.typography.titleMedium,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        },
        text = {
            OutlinedTextField(
                value = notes,
                onValueChange = { notes = it },
                label = { Text("Exercise Notes") },
                minLines = 3,
                maxLines = 6,
                modifier = Modifier.fillMaxWidth(),
            )
        },
        confirmButton = {
            TextButton(onClick = { onSave(notes) }) {
                Text("Save", color = RepsColors.Accent)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        },
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ExerciseHistoryModalSheet(
    exercise: ExerciseEntity,
    allSetsForExercise: List<WorkoutSetEntity>,
    excludeDate: String,
    onDismiss: () -> Unit,
    onEditNotes: () -> Unit = {},
    onCopySetToInput: (WorkoutSetEntity) -> Unit,
    onOpenFullStats: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = RepsColors.Surface,
    ) {
        ExerciseHistorySheetContent(
            exercise = exercise,
            allSetsForExercise = allSetsForExercise,
            excludeDate = excludeDate,
            onDismiss = onDismiss,
            onEditNotes = onEditNotes,
            onCopySetToInput = onCopySetToInput,
            onOpenFullStats = onOpenFullStats,
        )
    }
}

@Composable
fun ExerciseHistorySheetContent(
    exercise: ExerciseEntity,
    allSetsForExercise: List<WorkoutSetEntity>,
    excludeDate: String,
    onCopySetToInput: (WorkoutSetEntity) -> Unit,
    onOpenFullStats: () -> Unit,
    modifier: Modifier = Modifier,
    onEditNotes: (() -> Unit)? = null,
    onDismiss: () -> Unit = {},
) {
    val sessions = remember(allSetsForExercise, excludeDate) {
        allSetsForExercise
            .filter { it.date != excludeDate }
            .groupBy { it.date }
            .entries
            .sortedByDescending { it.key }
            .take(15)
    }
    val dateFmt = remember { DateTimeFormatter.ofPattern("EEE, MMM d", Locale.US) }
    val yearDateFmt = remember { DateTimeFormatter.ofPattern("EEE, MMM d, yyyy", Locale.US) }
    val currentYear = remember(excludeDate) {
        runCatching { LocalDate.parse(excludeDate).year }.getOrDefault(LocalDate.now().year)
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .padding(bottom = 20.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        SheetDragHandle()

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = exercise.name,
                    style = MaterialTheme.typography.titleLarge.copy(fontSize = 17.sp),
                    color = RepsColors.TextPrimary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = "${exercise.category} · Recent History",
                    style = MaterialTheme.typography.bodySmall,
                    color = RepsColors.TextMuted,
                )
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                TextButton(onClick = onOpenFullStats) {
                    Text("Stats", color = RepsColors.Accent, fontWeight = FontWeight.SemiBold)
                }
                IconButton(onClick = onDismiss, modifier = Modifier.size(36.dp)) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "Close history",
                        tint = RepsColors.TextSecondary,
                    )
                }
            }
        }

        if (exercise.notes.isNotBlank()) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(8.dp))
                    .background(RepsColors.Canvas)
                    .border(1.dp, RepsColors.Border, RoundedCornerShape(8.dp))
                    .then(if (onEditNotes != null) Modifier.clickable(onClick = onEditNotes) else Modifier)
                    .padding(horizontal = 12.dp, vertical = 9.dp),
                verticalArrangement = Arrangement.spacedBy(3.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("Cue", style = MaterialTheme.typography.labelSmall, color = RepsColors.TextSecondary)
                    if (onEditNotes != null) {
                        Text(
                            text = "Edit",
                            style = MaterialTheme.typography.labelMedium,
                            color = RepsColors.Accent,
                        )
                    }
                }
                Text(
                    text = exercise.notes,
                    style = MaterialTheme.typography.bodySmall,
                    color = RepsColors.TextPrimary,
                )
            }
        }

        if (sessions.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(8.dp))
                    .background(RepsColors.Canvas)
                    .border(1.dp, RepsColors.Border, RoundedCornerShape(8.dp))
                    .padding(16.dp),
            ) {
                Text(
                    text = "No previous sessions logged.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = RepsColors.TextMuted,
                )
            }
        } else {
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f, fill = false),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                items(sessions, key = { it.key }) { (date, sets) ->
                    val parsed = runCatching { LocalDate.parse(date) }.getOrNull()
                    val formatted = when {
                        parsed == null -> date
                        parsed.year == currentYear -> parsed.format(dateFmt)
                        else -> parsed.format(yearDateFmt)
                    }
                    val sessionVol = sets.sumOf { (it.weightKg ?: 0.0) * (it.reps ?: 0) }
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .background(RepsColors.Canvas)
                            .border(1.dp, RepsColors.Border, RoundedCornerShape(8.dp)),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            TabularText(formatted, MaterialTheme.typography.labelMedium, color = RepsColors.TextSecondary)
                            if (sessionVol > 0.0) {
                                val intFmt = NumberFormat.getIntegerInstance(Locale.US)
                                val rounded = kotlin.math.round(sessionVol * 10.0) / 10.0
                                val volText = if (kotlin.math.abs(rounded - rounded.toLong()) < 0.05) {
                                    "${intFmt.format(rounded.toLong())} kg"
                                } else {
                                    val whole = rounded.toLong()
                                    val tenths = (kotlin.math.round(kotlin.math.abs(rounded - whole) * 10.0).toInt()) % 10
                                    "${intFmt.format(whole)}.$tenths kg"
                                }
                                TabularText(
                                    volText,
                                    MaterialTheme.typography.labelSmall,
                                    color = RepsColors.TextMuted,
                                )
                            }
                        }
                        HorizontalDivider(color = RepsColors.Border, thickness = 1.dp)
                        sets.forEachIndexed { idx, set ->
                            val e1rmVal = if ((set.weightKg ?: 0.0) > 0.0 && (set.reps ?: 0) > 0) {
                                WorkoutAnalytics.estimate1Rm(set.weightKg!!, set.reps!!)
                            } else {
                                null
                            }
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { onCopySetToInput(set) }
                                    .padding(horizontal = 12.dp, vertical = 9.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Row(
                                    modifier = Modifier.weight(1f),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalAlignment = Alignment.Top,
                                ) {
                                    TabularText(
                                        text = "${idx + 1}",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = RepsColors.TextMuted,
                                        modifier = Modifier.widthIn(min = 22.dp),
                                    )
                                    Column(modifier = Modifier.weight(1f)) {
                                        val label = when (exercise.type) {
                                            ExerciseType.DISTANCE_TIME, ExerciseType.TIME -> {
                                                val d = set.distance?.let { "${formatDistanceCompact(it)} ${set.distanceUnit.orEmpty()}".trim() }
                                                val t = set.durationSec?.let(FitNotesCsv::formatDurationCompact)
                                                listOfNotNull(d, t).joinToString(" · ")
                                            }
                                            ExerciseType.BODYWEIGHT_REPS -> {
                                                val w = set.weightKg ?: 0.0
                                                if (w > 0.0) "Bodyweight + ${formatKgCompact(w)} kg × ${set.reps ?: 0}"
                                                else "Bodyweight × ${set.reps ?: 0}"
                                            }
                                            ExerciseType.WEIGHT_REPS -> {
                                                val w = set.weightKg ?: 0.0
                                                if (w > 0.0) "${formatKgCompact(w)} kg × ${set.reps ?: 0}"
                                                else "Bodyweight × ${set.reps ?: 0}"
                                            }
                                        }
                                        @OptIn(ExperimentalLayoutApi::class)
                                        FlowRow(
                                            verticalArrangement = Arrangement.spacedBy(4.dp),
                                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        ) {
                                            TabularText(
                                                text = label,
                                                style = MaterialTheme.typography.bodyMedium,
                                                color = RepsColors.TextPrimary,
                                                modifier = Modifier.align(Alignment.CenterVertically),
                                            )
                                            if (e1rmVal != null) {
                                                TabularText(
                                                    text = "Est. 1RM ${formatKgOneDecimal(e1rmVal)} kg",
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = RepsColors.TextMuted,
                                                    modifier = Modifier.align(Alignment.CenterVertically),
                                                )
                                            }
                                            if (set.isE1rmPr || set.isWeightPr || set.isRepPr) {
                                                val tag = when {
                                                    set.isE1rmPr -> "1RM PR"
                                                    set.isWeightPr -> "Weight PR"
                                                    else -> "Rep PR"
                                                }
                                                FlatPrTag(
                                                    label = tag,
                                                    modifier = Modifier.align(Alignment.CenterVertically),
                                                )
                                            }
                                        }
                                        if (!set.comment.isNullOrBlank()) {
                                            Spacer(modifier = Modifier.height(4.dp))
                                            Text(
                                                text = set.comment,
                                                style = MaterialTheme.typography.bodySmall,
                                                color = RepsColors.TextSecondary,
                                                maxLines = 2,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                        }
                                    }
                                }
                                Spacer(modifier = Modifier.width(10.dp))
                                Box(
                                    modifier = Modifier
                                        .heightIn(min = 32.dp)
                                        .clip(RoundedCornerShape(6.dp))
                                        .background(RepsColors.SurfaceRaised)
                                        .border(1.dp, RepsColors.BorderStrong, RoundedCornerShape(6.dp))
                                        .clickable { onCopySetToInput(set) }
                                        .padding(horizontal = 12.dp, vertical = 5.dp),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Text(
                                        text = "Use",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = RepsColors.Accent,
                                    )
                                }
                            }
                            if (idx < sets.lastIndex) {
                                HorizontalDivider(color = RepsColors.Border, thickness = 1.dp)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun EditSetDialog(
    set: WorkoutSetEntity,
    exerciseType: ExerciseType,
    onDismiss: () -> Unit,
    onSave: (WorkoutSetEntity) -> Unit,
    onDelete: () -> Unit,
) {
    var weightText by remember(set.id) {
        mutableStateOf(
            when (exerciseType) {
                ExerciseType.BODYWEIGHT_REPS -> set.weightKg?.takeIf { it > 0.0 }?.let(::formatKgCompact).orEmpty()
                else -> set.weightKg?.let(::formatKgCompact).orEmpty()
            },
        )
    }
    var repsText by remember(set.id) { mutableStateOf(set.reps?.toString().orEmpty()) }
    var distText by remember(set.id) { mutableStateOf(set.distance?.let(::formatDistanceCompact).orEmpty()) }
    var timeText by remember(set.id) { mutableStateOf(set.durationSec?.let(FitNotesCsv::formatDurationCompact).orEmpty()) }
    var commentText by remember(set.id) { mutableStateOf(set.comment.orEmpty()) }

    val isStrength = exerciseType == ExerciseType.WEIGHT_REPS || exerciseType == ExerciseType.BODYWEIGHT_REPS
    val maxDist = if (set.distanceUnit.equals("m", ignoreCase = true) ||
        set.distanceUnit.equals("ft", ignoreCase = true) ||
        set.distanceUnit.equals("yd", ignoreCase = true)
    ) 1_000_000.0 else 1000.0
    val parsedWeight = weightText.replace(',', '.').trim().toDoubleOrNull()?.takeIf { it.isFinite() && it in 0.0..1000.0 }
    val parsedReps = repsText.trim().toIntOrNull()?.takeIf { it in 1..500 }
    val parsedDistance = distText.replace(',', '.').trim().toDoubleOrNull()?.takeIf { it.isFinite() && it in 0.0..maxDist }
    val allowZeroDuration = set.durationSec == 0
    val parsedDuration = FitNotesCsv.parseDurationSeconds(timeText)
        ?.takeIf { if (allowZeroDuration) it >= 0 else it > 0 }

    val weightValid = when (exerciseType) {
        ExerciseType.BODYWEIGHT_REPS -> weightText.isBlank() || parsedWeight != null
        else -> parsedWeight != null
    }
    val distanceValid = distText.isBlank() || parsedDistance != null
    val durationValid = when (exerciseType) {
        ExerciseType.DISTANCE_TIME -> timeText.isBlank() || parsedDuration != null
        else -> parsedDuration != null
    }

    val isValid = if (isStrength) {
        weightValid && parsedReps != null
    } else if (exerciseType == ExerciseType.DISTANCE_TIME) {
        distanceValid && durationValid && ((parsedDistance ?: 0.0) > 0.0 || parsedDuration != null)
    } else {
        parsedDuration != null
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = RepsColors.Surface,
        title = { Text("Edit Set") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (isStrength) {
                    OutlinedTextField(
                        value = weightText,
                        onValueChange = { weightText = it },
                        label = { Text(if (exerciseType == ExerciseType.BODYWEIGHT_REPS) "Added Weight (kg)" else "Weight (kg)") },
                        isError = !weightValid,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                    )
                    OutlinedTextField(
                        value = repsText,
                        onValueChange = { repsText = it },
                        label = { Text("Reps") },
                        isError = parsedReps == null,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                    )
                } else {
                    if (exerciseType == ExerciseType.DISTANCE_TIME) {
                        OutlinedTextField(
                            value = distText,
                            onValueChange = { distText = it },
                            label = { Text("Distance (${set.distanceUnit ?: "km"})") },
                            isError = !distanceValid,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            singleLine = true,
                        )
                    }
                    OutlinedTextField(
                        value = timeText,
                        onValueChange = { timeText = it },
                        label = { Text("Duration (MM:SS)") },
                        isError = !durationValid,
                        singleLine = true,
                    )
                }
                OutlinedTextField(
                    value = commentText,
                    onValueChange = { commentText = it },
                    label = { Text("Note") },
                    maxLines = 3,
                )
            }
        },
        confirmButton = {
            TextButton(
                enabled = isValid,
                onClick = {
                    val updated = if (isStrength) {
                        set.copy(
                            weightKg = if (exerciseType == ExerciseType.BODYWEIGHT_REPS) (parsedWeight ?: 0.0) else parsedWeight,
                            reps = parsedReps,
                            comment = commentText.trim().takeIf { it.isNotEmpty() },
                        )
                    } else {
                        set.copy(
                            distance = if (exerciseType == ExerciseType.DISTANCE_TIME) parsedDistance else null,
                            distanceUnit = if (exerciseType == ExerciseType.DISTANCE_TIME && parsedDistance != null) {
                                set.distanceUnit ?: "km"
                            } else {
                                null
                            },
                            durationSec = if (timeText.isBlank()) null else parsedDuration,
                            comment = commentText.trim().takeIf { it.isNotEmpty() },
                        )
                    }
                    onSave(updated)
                },
            ) {
                Text("Save", color = if (isValid) RepsColors.Accent else RepsColors.TextMuted)
            }
        },
        dismissButton = {
            Row {
                TextButton(onClick = onDelete) {
                    Text("Delete", color = RepsColors.Alert)
                }
                TextButton(onClick = onDismiss) { Text("Cancel") }
            }
        },
    )
}

@Composable
fun SetCommentDialog(
    initialComment: String,
    onDismiss: () -> Unit,
    onSave: (String) -> Unit,
) {
    var text by remember { mutableStateOf(initialComment) }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = RepsColors.Surface,
        title = { Text("Set Note") },
        text = {
            OutlinedTextField(
                value = text,
                onValueChange = { text = it },
                minLines = 2,
                maxLines = 4,
            )
        },
        confirmButton = {
            TextButton(onClick = { onSave(text) }) {
                Text("Save", color = RepsColors.Accent)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        },
    )
}
