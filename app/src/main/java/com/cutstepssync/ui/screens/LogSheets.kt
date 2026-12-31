package com.cutstepssync.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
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
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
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
import androidx.compose.material3.SwitchDefaults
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
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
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
import com.cutstepssync.domain.analytics.WorkoutTimeAndText
import com.cutstepssync.ui.QueuedExerciseSlot
import com.cutstepssync.PersistedSyncState
import com.cutstepssync.ui.components.CustomNumericValueDialog
import com.cutstepssync.ui.components.BarbellPlateVisual
import com.cutstepssync.ui.components.iwfPlateColorForKg
import com.cutstepssync.ui.components.ContextActionItem
import com.cutstepssync.ui.theme.RepsHaptics
import com.cutstepssync.ui.components.ContextActionSheet
import com.cutstepssync.ui.components.DragHandleButton
import com.cutstepssync.ui.components.FlatPrTag
import com.cutstepssync.ui.components.LabeledNumericBox
import com.cutstepssync.ui.components.LabeledTextBox
import com.cutstepssync.ui.components.RepsModalBottomSheet
import com.cutstepssync.ui.components.TabularText
import com.cutstepssync.ui.components.clearFocusOnTap
import com.cutstepssync.ui.components.formatDistanceCompact
import com.cutstepssync.ui.components.formatKgCompact
import com.cutstepssync.ui.components.formatKgOneDecimal
import com.cutstepssync.ui.components.rememberVerticalReorderState
import com.cutstepssync.ui.components.verticalReorderContainer
import com.cutstepssync.ui.components.verticalReorderItem
import com.cutstepssync.ui.theme.MuscleGroupColors
import com.cutstepssync.ui.theme.RepsColors
import com.cutstepssync.ui.theme.RepsIcons
import java.text.NumberFormat
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

private const val DEFAULT_TEMPLATE_COLOR = "#F5A623"

@Composable
internal fun SheetDragHandle() {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 10.dp, bottom = 6.dp),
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
    activeTemplateName: String? = null,
    hasUnloggedExercises: Boolean = false,
    hasAnyDayExercises: Boolean = canSaveToday,
    onDismiss: () -> Unit,
    onSelectTemplate: (TemplateWithExercises) -> Unit,
    onCreateNew: () -> Unit,
    onEditTemplate: (TemplateWithExercises) -> Unit,
    onDuplicateTemplate: (TemplateWithExercises) -> Unit = {},
    onDeleteTemplate: (TemplateEntity) -> Unit,
    onReorderTemplates: (List<Long>) -> Unit = {},
    onClearDayPlan: () -> Unit = {},
    onSaveTodayAsTemplate: () -> Unit,
    onImportTemplatesCsv: () -> Unit = {},
    onExportTemplatesCsv: () -> Unit = {},
    onOpenCsvFormatGuide: () -> Unit = {},
) {
    RepsModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetGesturesEnabled = false,
    ) {
        TemplatesSheetContent(
            templates = templates,
            canSaveToday = canSaveToday,
            isToday = isToday,
            activeTemplateName = activeTemplateName,
            hasUnloggedExercises = hasUnloggedExercises,
            hasAnyDayExercises = hasAnyDayExercises,
            onDismiss = onDismiss,
            onSelectTemplate = onSelectTemplate,
            onCreateNew = onCreateNew,
            onEditTemplate = onEditTemplate,
            onDuplicateTemplate = onDuplicateTemplate,
            onDeleteTemplate = onDeleteTemplate,
            onReorderTemplates = onReorderTemplates,
            onClearDayPlan = onClearDayPlan,
            onSaveTodayAsTemplate = onSaveTodayAsTemplate,
            onImportTemplatesCsv = onImportTemplatesCsv,
            onExportTemplatesCsv = onExportTemplatesCsv,
            onOpenCsvFormatGuide = onOpenCsvFormatGuide,
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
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
    activeTemplateName: String? = null,
    hasUnloggedExercises: Boolean = false,
    hasAnyDayExercises: Boolean = canSaveToday,
    onDismiss: () -> Unit = {},
    onDuplicateTemplate: (TemplateWithExercises) -> Unit = {},
    onReorderTemplates: (List<Long>) -> Unit = {},
    onClearDayPlan: () -> Unit = {},
    onImportTemplatesCsv: () -> Unit = {},
    onExportTemplatesCsv: () -> Unit = {},
    onOpenCsvFormatGuide: () -> Unit = {},
    onDraggingChange: (Boolean) -> Unit = {},
) {
    val shortDateFmt = remember { DateTimeFormatter.ofPattern("MMM d", Locale.US) }
    val haptic = LocalHapticFeedback.current
    var templatePendingDelete by remember { mutableStateOf<TemplateEntity?>(null) }
    var contextTemplate by remember { mutableStateOf<TemplateWithExercises?>(null) }
    var confirmClearPlan by remember { mutableStateOf(false) }
    var headerMenuExpanded by remember { mutableStateOf(false) }
    val expandedTemplateIds = remember { mutableStateListOf<Long>() }

    // Local working copy during active drag so cards move smoothly at 120Hz before persisting to Room.
    val orderedTemplates = remember { mutableStateListOf<TemplateWithExercises>().apply { addAll(templates) } }
    val listState = rememberLazyListState()
    var reorderCommitted by remember { mutableStateOf(false) }
    var pendingPersistedOrder by remember { mutableStateOf<List<Long>?>(null) }
    val reorderState = rememberVerticalReorderState(
        lazyListState = listState,
        onDragEnd = {
            if (reorderCommitted) {
                reorderCommitted = false
                val committedIds = orderedTemplates.map { it.template.id }
                pendingPersistedOrder = committedIds
                onReorderTemplates(committedIds)
            }
        },
        onMove = { fromKey, toKey ->
            val fromIdx = orderedTemplates.indexOfFirst { it.template.id == fromKey }
            val toIdx = orderedTemplates.indexOfFirst { it.template.id == toKey }
            if (fromIdx in orderedTemplates.indices && toIdx in orderedTemplates.indices && fromIdx != toIdx) {
                val moved = orderedTemplates.removeAt(fromIdx)
                orderedTemplates.add(toIdx, moved)
                reorderCommitted = true
            }
        },
    )

    LaunchedEffect(reorderState.isDragging) {
        onDraggingChange(reorderState.isDragging)
    }

    LaunchedEffect(pendingPersistedOrder) {
        if (pendingPersistedOrder != null) {
            kotlinx.coroutines.delay(800L)
            pendingPersistedOrder = null
        }
    }

    LaunchedEffect(templates, reorderState.isDragging, pendingPersistedOrder) {
        if (reorderState.isDragging) return@LaunchedEffect
        val pending = pendingPersistedOrder
        val incomingIds = templates.map { it.template.id }
        if (pending != null) {
            if (incomingIds == pending) {
                pendingPersistedOrder = null
                orderedTemplates.clear()
                orderedTemplates.addAll(templates)
            } else if (templates.size != orderedTemplates.size) {
                // External insert/delete arrived while awaiting reorder write; resync.
                pendingPersistedOrder = null
                orderedTemplates.clear()
                orderedTemplates.addAll(templates)
            }
            return@LaunchedEffect
        }
        orderedTemplates.clear()
        orderedTemplates.addAll(templates)
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = 16.dp)
            .padding(bottom = 20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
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
                        modifier = Modifier.size(44.dp),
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
                        DropdownMenuItem(
                            text = { Text("CSV Format Guide") },
                            onClick = {
                                headerMenuExpanded = false
                                onOpenCsvFormatGuide()
                            },
                        )
                    }
                }
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier.size(44.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "Close templates",
                        tint = RepsColors.TextSecondary,
                    )
                }
            }
        }

        // Active template / queued plan banner with 1-tap Clear right inside Templates
        if (activeTemplateName != null || hasUnloggedExercises) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(8.dp))
                    .background(RepsColors.Canvas)
                    .border(1.dp, RepsColors.BorderStrong, RoundedCornerShape(8.dp))
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = if (activeTemplateName != null) {
                            "Loaded: $activeTemplateName"
                        } else {
                            if (isToday) "Active Today's Plan" else "Active Day Plan"
                        },
                        style = MaterialTheme.typography.titleSmall,
                        color = RepsColors.TextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = "Logged sets stay saved.",
                        style = MaterialTheme.typography.bodySmall,
                        color = RepsColors.TextMuted,
                    )
                }
                if (hasUnloggedExercises || activeTemplateName != null) {
                    Spacer(modifier = Modifier.width(8.dp))
                    Box(
                        modifier = Modifier
                            .heightIn(min = 36.dp)
                            .clip(RoundedCornerShape(6.dp))
                            .background(RepsColors.Surface)
                            .border(1.dp, RepsColors.Alert.copy(alpha = 0.55f), RoundedCornerShape(6.dp))
                            .clickable { confirmClearPlan = true }
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = "Clear Plan",
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = RepsColors.Alert,
                        )
                    }
                }
            }
        }

        if (orderedTemplates.isEmpty()) {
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
                state = listState,
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f, fill = false)
                    .clipToBounds()
                    .verticalReorderContainer(reorderState),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                items(orderedTemplates, key = { it.template.id }) { tpl ->
                    val ordered = tpl.orderedItems
                    var menuExpanded by remember(tpl.template.id) { mutableStateOf(false) }
                    val isDraggingThis = reorderState.draggingKey == tpl.template.id
                    val isCurrentlyLoaded = activeTemplateName != null &&
                        activeTemplateName.equals(tpl.template.name, ignoreCase = true)
                    val isExpanded = tpl.template.id in expandedTemplateIds
                    val lastUsedFormatted = tpl.template.lastUsedDate?.let { raw ->
                        runCatching { LocalDate.parse(raw).format(shortDateFmt) }.getOrDefault(raw)
                    }

                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .then(if (!isDraggingThis) Modifier.animateItem() else Modifier)
                            .verticalReorderItem(reorderState, tpl.template.id)
                            .clip(RoundedCornerShape(8.dp))
                            .background(if (isDraggingThis) RepsColors.SurfaceRaised else RepsColors.Canvas)
                            .border(
                                width = 1.dp,
                                color = when {
                                    isDraggingThis -> RepsColors.Accent
                                    isCurrentlyLoaded -> RepsColors.Accent.copy(alpha = 0.55f)
                                    else -> RepsColors.Border
                                },
                                shape = RoundedCornerShape(8.dp),
                            )
                            .combinedClickable(
                                onClick = { onSelectTemplate(tpl) },
                                onLongClick = {
                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                    contextTemplate = tpl
                                },
                            )
                            .padding(start = 4.dp, end = 12.dp, top = 8.dp, bottom = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 44.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            DragHandleButton(
                                state = reorderState,
                                itemKey = tpl.template.id,
                                contentDescription = "Drag to reorder ${tpl.template.name}",
                            )
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(2.dp),
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    Text(
                                        text = tpl.template.name,
                                        style = MaterialTheme.typography.titleMedium,
                                        color = RepsColors.TextPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f, fill = false),
                                    )
                                    if (isCurrentlyLoaded) {
                                        FlatPrTag(label = "Active")
                                    }
                                }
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
                                    modifier = Modifier.size(44.dp),
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.MoreVert,
                                        contentDescription = "Template actions",
                                        tint = RepsColors.TextSecondary,
                                        modifier = Modifier.size(20.dp),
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
                                        text = { Text("Duplicate") },
                                        onClick = {
                                            menuExpanded = false
                                            onDuplicateTemplate(tpl)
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
                            Spacer(modifier = Modifier.height(4.dp))
                            HorizontalDivider(
                                color = RepsColors.Border,
                                thickness = 1.dp,
                                modifier = Modifier.padding(start = 10.dp),
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            val showAllInline = ordered.size <= 6
                            val shownItems = if (isExpanded || showAllInline) ordered else ordered.take(4)
                            Column(
                                modifier = Modifier.padding(start = 10.dp),
                                verticalArrangement = Arrangement.spacedBy(5.dp),
                            ) {
                                shownItems.forEach { item ->
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Text(
                                            text = item.exercise.name,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = RepsColors.TextPrimary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f),
                                        )
                                        Spacer(modifier = Modifier.width(10.dp))
                                        TabularText(
                                            text = item.templateExercise.formatTargetScheme(item.exercise.type),
                                            style = MaterialTheme.typography.labelMedium,
                                            color = RepsColors.Accent,
                                        )
                                    }
                                }
                                if (!showAllInline) {
                                    Text(
                                        text = if (isExpanded) "Show less" else "Show all ${ordered.size} exercises",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = RepsColors.TextSecondary,
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(4.dp))
                                            .clickable {
                                                if (isExpanded) {
                                                    expandedTemplateIds.remove(tpl.template.id)
                                                } else {
                                                    expandedTemplateIds.add(tpl.template.id)
                                                }
                                            }
                                            .padding(vertical = 4.dp),
                                    )
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(10.dp))
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = 10.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 44.dp)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(RepsColors.Surface)
                                    .border(1.dp, RepsColors.BorderStrong, RoundedCornerShape(8.dp))
                                    .clickable { onEditTemplate(tpl) }
                                    .padding(horizontal = 12.dp, vertical = 8.dp),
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
                                    .heightIn(min = 44.dp)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(if (isCurrentlyLoaded) RepsColors.AccentSubtle else RepsColors.Accent)
                                    .then(
                                        if (isCurrentlyLoaded) {
                                            Modifier.border(1.dp, RepsColors.Accent.copy(alpha = 0.7f), RoundedCornerShape(8.dp))
                                        } else {
                                            Modifier
                                        },
                                    )
                                    .clickable { onSelectTemplate(tpl) }
                                    .padding(horizontal = 12.dp, vertical = 8.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = if (isCurrentlyLoaded) "Reload" else "Load",
                                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                    color = if (isCurrentlyLoaded) RepsColors.Accent else RepsColors.OnAccent,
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
                    .height(48.dp),
            ) {
                Icon(RepsIcons.BookmarkAdd, contentDescription = null, tint = RepsColors.TextSecondary, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text(if (isToday) "Save Today as Template" else "Save Day as Template", color = RepsColors.TextPrimary)
            }
        }
    }

    contextTemplate?.let { tpl ->
        ContextActionSheet(
            title = tpl.template.name,
            subtitle = if (tpl.orderedItems.size == 1) "1 exercise" else "${tpl.orderedItems.size} exercises",
            onDismiss = { contextTemplate = null },
            actions = listOf(
                ContextActionItem(
                    label = if (hasAnyDayExercises) "Switch / Append Template" else "Load Template",
                    icon = RepsIcons.Layers,
                    onClick = { onSelectTemplate(tpl) },
                ),
                ContextActionItem(
                    label = "Edit Template",
                    icon = Icons.Rounded.Edit,
                    onClick = { onEditTemplate(tpl) },
                ),
                ContextActionItem(
                    label = "Duplicate Template",
                    icon = RepsIcons.ContentCopy,
                    onClick = { onDuplicateTemplate(tpl) },
                ),
                ContextActionItem(
                    label = "Delete Template",
                    icon = Icons.Rounded.Delete,
                    destructive = true,
                    onClick = { templatePendingDelete = tpl.template },
                ),
            ),
        )
    }

    if (confirmClearPlan) {
        AlertDialog(
            onDismissRequest = { confirmClearPlan = false },
            containerColor = RepsColors.Surface,
            title = { Text("Clear loaded template?") },
            text = {
                Text(
                    text = "Removes all unlogged exercises from this day. Sets you already logged are kept.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = RepsColors.TextSecondary,
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        confirmClearPlan = false
                        onClearDayPlan()
                    },
                ) {
                    Text("Clear", color = RepsColors.Alert)
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmClearPlan = false }) { Text("Cancel") }
            },
        )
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
    val supersetGroup: Int? = null,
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
    val validationHint: String?
        get() = when {
            parsedSets == null -> "Sets must be between 1 and 20."
            usesReps && parsedMinReps == null -> "Min reps must be between 1 and 100."
            usesReps && !maxValid -> "Max reps must be >= min reps (or blank)."
            else -> null
        }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TemplateBuilderModalSheet(
    existing: TemplateWithExercises?,
    exercises: List<ExerciseEntity>,
    allSets: List<WorkoutSetWithExercise> = emptyList(),
    existingTemplateNames: List<String> = emptyList(),
    onDismiss: () -> Unit,
    onCreateExercise: (String, String, ExerciseType, (ExerciseEntity) -> Unit) -> Unit,
    onSave: (Long, String, String, List<TemplateExerciseEntity>) -> Unit,
) {
    RepsModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetGesturesEnabled = false,
    ) {
        TemplateBuilderSheetContent(
            existing = existing,
            exercises = exercises,
            allSets = allSets,
            existingTemplateNames = existingTemplateNames,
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
    existingTemplateNames: List<String> = emptyList(),
    onDismiss: () -> Unit = {},
    onDraggingChange: (Boolean) -> Unit = {},
) {
    val keyboardController = LocalSoftwareKeyboardController.current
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
                        supersetGroup = item.templateExercise.supersetGroup,
                    ),
                )
            }
        }
    }
    var showAddPicker by remember { mutableStateOf(false) }
    var confirmDiscard by remember { mutableStateOf(false) }

    val initialSnapshot = remember(existing) {
        val initName = existing?.template?.name.orEmpty().trim()
        val initRows = existing?.orderedItems?.map { item ->
            "${item.exercise.id}:${item.templateExercise.targetSets}:${item.templateExercise.targetReps}:${item.templateExercise.normalizedMaxReps ?: ""}:${item.templateExercise.supersetGroup ?: ""}"
        }.orEmpty()
        initName to initRows
    }
    val hasUnsavedChanges = name.trim() != initialSnapshot.first ||
        draftItems.map { "${it.exercise.id}:${it.setsText}:${it.minRepsText}:${it.maxRepsText}:${it.supersetGroup ?: ""}" } != initialSnapshot.second

    fun requestDismiss() {
        if (hasUnsavedChanges) {
            confirmDiscard = true
        } else {
            onDismiss()
        }
    }

    BackHandler(enabled = hasUnsavedChanges && !showAddPicker) {
        confirmDiscard = true
    }

    val listState = rememberLazyListState()
    val reorderState = rememberVerticalReorderState(listState) { fromKey, toKey ->
        val fromIdx = draftItems.indexOfFirst { it.exercise.id == fromKey }
        val toIdx = draftItems.indexOfFirst { it.exercise.id == toKey }
        if (fromIdx in draftItems.indices && toIdx in draftItems.indices && fromIdx != toIdx) {
            val moved = draftItems.removeAt(fromIdx)
            draftItems.add(toIdx, moved)
        }
    }
    LaunchedEffect(reorderState.isDragging) {
        onDraggingChange(reorderState.isDragging)
    }

    val trimmedName = name.trim()
    val duplicateName = trimmedName.isNotEmpty() && existingTemplateNames.any { existingName ->
        existingName.equals(trimmedName, ignoreCase = true) &&
            !existingName.equals(existing?.template?.name.orEmpty(), ignoreCase = true)
    }
    val firstInvalidHint = draftItems.firstNotNullOfOrNull { it.validationHint }
    val allItemsValid = draftItems.isNotEmpty() && firstInvalidHint == null
    val canSave = trimmedName.isNotEmpty() && !duplicateName && allItemsValid

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clearFocusOnTap()
            .navigationBarsPadding()
            .imePadding()
            .padding(horizontal = 16.dp)
            .padding(bottom = 20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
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
                onClick = { requestDismiss() },
                modifier = Modifier.size(44.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Close,
                    contentDescription = "Close template editor",
                    tint = RepsColors.TextSecondary,
                )
            }
        }

        LabeledTextBox(
            label = "Template Name",
            value = name,
            onValueChange = { name = it },
            placeholder = "e.g. Upper A",
            isError = duplicateName,
            singleLine = true,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = { keyboardController?.hide() }),
            modifier = Modifier.fillMaxWidth(),
        )
        if (duplicateName) {
            Text(
                text = "A template named \"$trimmedName\" already exists.",
                style = MaterialTheme.typography.bodySmall,
                color = RepsColors.Alert,
            )
        }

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
            state = listState,
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f, fill = false)
                .clipToBounds()
                .verticalReorderContainer(reorderState),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            itemsIndexed(draftItems, key = { _, item -> item.exercise.id }) { idx, item ->
                val isDraggingThis = reorderState.draggingKey == item.exercise.id
                val minFocus = remember(item.exercise.id) { FocusRequester() }
                val maxFocus = remember(item.exercise.id) { FocusRequester() }

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .then(if (!isDraggingThis) Modifier.animateItem() else Modifier)
                        .verticalReorderItem(reorderState, item.exercise.id)
                        .clip(RoundedCornerShape(8.dp))
                        .background(if (isDraggingThis) RepsColors.SurfaceRaised else RepsColors.Canvas)
                        .border(
                            width = 1.dp,
                            color = if (isDraggingThis) RepsColors.Accent else RepsColors.Border,
                            shape = RoundedCornerShape(8.dp),
                        )
                        .padding(start = 4.dp, end = 6.dp, top = 8.dp, bottom = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        DragHandleButton(
                            state = reorderState,
                            itemKey = item.exercise.id,
                            contentDescription = "Drag to reorder ${item.exercise.name}",
                        )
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
                        Spacer(modifier = Modifier.width(6.dp))
                        val ssGroup = item.supersetGroup
                        val ssLabel = when (ssGroup) {
                            1 -> "SS A"
                            2 -> "SS B"
                            3 -> "SS C"
                            else -> "SS"
                        }
                        Box(
                            modifier = Modifier
                                .heightIn(min = 32.dp)
                                .clip(RoundedCornerShape(6.dp))
                                .background(if (ssGroup != null) RepsColors.AccentSubtle else RepsColors.Surface)
                                .border(
                                    width = 1.dp,
                                    color = if (ssGroup != null) RepsColors.Accent.copy(alpha = 0.65f) else RepsColors.Border,
                                    shape = RoundedCornerShape(6.dp),
                                )
                                .clickable {
                                    val nextGroup = when (ssGroup) {
                                        null -> 1
                                        1 -> 2
                                        2 -> 3
                                        else -> null
                                    }
                                    draftItems[idx] = item.copy(supersetGroup = nextGroup)
                                }
                                .padding(horizontal = 8.dp, vertical = 4.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = ssLabel,
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                color = if (ssGroup != null) RepsColors.Accent else RepsColors.TextMuted,
                                maxLines = 1,
                            )
                        }
                        IconButton(
                            onClick = { draftItems.removeAt(idx) },
                            modifier = Modifier.size(44.dp),
                        ) {
                            Icon(
                                Icons.Rounded.Close,
                                contentDescription = "Remove ${item.exercise.name}",
                                tint = RepsColors.TextMuted,
                                modifier = Modifier.size(20.dp),
                            )
                        }
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 8.dp, end = 6.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        LabeledNumericBox(
                            label = "Sets",
                            value = item.setsText,
                            onValueChange = { next ->
                                draftItems[idx] = item.copy(setsText = next.filter { it.isDigit() }.take(2))
                            },
                            isError = item.parsedSets == null,
                            keyboardOptions = KeyboardOptions(
                                keyboardType = KeyboardType.Number,
                                imeAction = if (item.usesReps) ImeAction.Next else ImeAction.Done,
                            ),
                            keyboardActions = KeyboardActions(
                                onNext = { minFocus.requestFocus() },
                                onDone = { keyboardController?.hide() },
                            ),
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
                                keyboardOptions = KeyboardOptions(
                                    keyboardType = KeyboardType.Number,
                                    imeAction = ImeAction.Next,
                                ),
                                keyboardActions = KeyboardActions(
                                    onNext = { maxFocus.requestFocus() },
                                ),
                                focusRequester = minFocus,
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
                                keyboardOptions = KeyboardOptions(
                                    keyboardType = KeyboardType.Number,
                                    imeAction = ImeAction.Done,
                                ),
                                keyboardActions = KeyboardActions(
                                    onDone = { keyboardController?.hide() },
                                ),
                                focusRequester = maxFocus,
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }
                    item.validationHint?.let { hint ->
                        Text(
                            text = hint,
                            style = MaterialTheme.typography.bodySmall,
                            color = RepsColors.Alert,
                            modifier = Modifier.padding(start = 8.dp),
                        )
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
                        supersetGroup = draft.supersetGroup,
                    )
                }
                onSave(
                    existing?.template?.id ?: 0L,
                    trimmedName,
                    existing?.template?.accentColorHex ?: DEFAULT_TEMPLATE_COLOR,
                    entities,
                )
            },
            enabled = canSave,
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

    if (confirmDiscard) {
        AlertDialog(
            onDismissRequest = { confirmDiscard = false },
            containerColor = RepsColors.Surface,
            title = { Text("Discard changes?") },
            text = {
                Text(
                    text = "Your template edits haven't been saved yet.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = RepsColors.TextSecondary,
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        confirmDiscard = false
                        onDismiss()
                    },
                ) {
                    Text("Discard", color = RepsColors.Alert, fontWeight = FontWeight.SemiBold)
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmDiscard = false }) {
                    Text("Keep Editing", color = RepsColors.TextSecondary)
                }
            },
        )
    }

    if (showAddPicker) {
        ExerciseSearchModalSheet(
            exercises = exercises,
            allSets = allSets,
            todayExerciseIds = draftItems.map { it.exercise.id }.toSet(),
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
                            text = "Add to Current Plan",
                            color = RepsColors.TextPrimary,
                            fontWeight = FontWeight.Medium,
                        )
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel", color = RepsColors.TextSecondary)
            }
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

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun DayQueueManagerModalSheet(
    entries: List<Pair<ExerciseEntity, QueuedExerciseSlot>>,
    loggedCountsByExerciseId: Map<Long, Int>,
    isToday: Boolean = true,
    onDismiss: () -> Unit,
    onMove: (Int, Int) -> Unit = { _, _ -> },
    onMoveByIds: ((Long, Long) -> Unit)? = null,
    onReplace: (ExerciseEntity) -> Unit,
    onRemove: (Long) -> Unit,
    onRemoveWithSets: ((ExerciseEntity) -> Unit)? = null,
    inlineUndoLabel: String? = null,
    onInlineUndo: (() -> Unit)? = null,
    onClearUnlogged: () -> Unit,
) {
    val haptic = LocalHapticFeedback.current
    var confirmClear by remember { mutableStateOf(false) }
    var pendingDeleteWithSets by remember { mutableStateOf<Pair<ExerciseEntity, Int>?>(null) }
    var contextEntry by remember { mutableStateOf<Pair<ExerciseEntity, Int>?>(null) }
    val listState = rememberLazyListState()

    LaunchedEffect(entries.isEmpty(), inlineUndoLabel) {
        if (entries.isEmpty() && inlineUndoLabel == null) {
            onDismiss()
        }
    }

    val orderedEntries = remember { mutableStateListOf<Pair<ExerciseEntity, QueuedExerciseSlot>>().apply { addAll(entries) } }
    val reorderState = rememberVerticalReorderState(listState) { fromKey, toKey ->
        val fromId = fromKey as? Long ?: return@rememberVerticalReorderState
        val toId = toKey as? Long ?: return@rememberVerticalReorderState
        val fromIdx = orderedEntries.indexOfFirst { it.first.id == fromId }
        val toIdx = orderedEntries.indexOfFirst { it.first.id == toId }
        if (fromIdx in orderedEntries.indices && toIdx in orderedEntries.indices && fromIdx != toIdx) {
            val moved = orderedEntries.removeAt(fromIdx)
            orderedEntries.add(toIdx, moved)
            if (onMoveByIds != null) {
                onMoveByIds(fromId, toId)
            } else {
                onMove(fromIdx, toIdx)
            }
        }
    }
    LaunchedEffect(entries, reorderState.isDragging) {
        if (!reorderState.isDragging) {
            orderedEntries.clear()
            orderedEntries.addAll(entries)
        }
    }
    RepsModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetGesturesEnabled = false,
    ) {
        val hasUnlogged = entries.any { (ex, _) -> (loggedCountsByExerciseId[ex.id] ?: 0) == 0 }
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 16.dp)
                .padding(bottom = 20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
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
                IconButton(onClick = onDismiss, modifier = Modifier.size(44.dp)) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "Close queue manager",
                        tint = RepsColors.TextSecondary,
                    )
                }
            }

            if (inlineUndoLabel != null && onInlineUndo != null) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .background(RepsColors.SurfaceRaised)
                        .border(1.dp, RepsColors.BorderStrong, RoundedCornerShape(8.dp))
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = inlineUndoLabel,
                        style = MaterialTheme.typography.bodySmall,
                        color = RepsColors.TextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    TextButton(onClick = onInlineUndo) {
                        Text("Undo", color = RepsColors.Accent, fontWeight = FontWeight.SemiBold)
                    }
                }
            }

            LazyColumn(
                state = listState,
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f, fill = false)
                    .verticalReorderContainer(reorderState),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                itemsIndexed(orderedEntries, key = { _, (ex, _) -> ex.id }) { _, (ex, slot) ->
                    val logged = loggedCountsByExerciseId[ex.id] ?: 0
                    val isDraggingThis = reorderState.draggingKey == ex.id
                    val subtitle = listOfNotNull(
                        slot.formatTargetScheme(ex.type),
                        if (logged > 0) "$logged logged" else null,
                    ).joinToString(" · ").ifEmpty { ex.category }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .then(if (!isDraggingThis) Modifier.animateItem() else Modifier)
                            .verticalReorderItem(reorderState, ex.id)
                            .clip(RoundedCornerShape(8.dp))
                            .background(if (isDraggingThis) RepsColors.SurfaceRaised else RepsColors.Canvas)
                            .border(
                                width = 1.dp,
                                color = if (isDraggingThis) RepsColors.Accent else RepsColors.Border,
                                shape = RoundedCornerShape(8.dp),
                            )
                            .combinedClickable(
                                onClick = {},
                                onLongClick = {
                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                    contextEntry = ex to logged
                                },
                            )
                            .padding(start = 2.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        DragHandleButton(
                            state = reorderState,
                            itemKey = ex.id,
                            contentDescription = "Drag to reorder ${ex.name}",
                        )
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
                                color = if (slot.formatTargetScheme(ex.type) != null) RepsColors.Accent else RepsColors.TextMuted,
                            )
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            IconButton(
                                onClick = { onReplace(ex) },
                                modifier = Modifier.size(44.dp),
                            ) {
                                Icon(
                                    imageVector = RepsIcons.SwapHoriz,
                                    contentDescription = "Replace ${ex.name}",
                                    tint = RepsColors.Accent,
                                    modifier = Modifier.size(20.dp),
                                )
                            }
                            Spacer(modifier = Modifier.width(8.dp))
                            IconButton(
                                onClick = {
                                    if (logged > 0 && onRemoveWithSets != null) {
                                        pendingDeleteWithSets = ex to logged
                                    } else if (logged == 0) {
                                        onRemove(ex.id)
                                    }
                                },
                                enabled = logged == 0 || onRemoveWithSets != null,
                                modifier = Modifier.size(44.dp),
                            ) {
                                Icon(
                                    Icons.Rounded.Delete,
                                    contentDescription = "Remove ${ex.name}",
                                    tint = if (logged == 0 || onRemoveWithSets != null) RepsColors.Alert else RepsColors.BorderStrong,
                                    modifier = Modifier.size(20.dp),
                                )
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
                        .height(48.dp),
                ) {
                    Text("Clear Unlogged Exercises", color = RepsColors.Alert)
                }
            }
        }
    }

    contextEntry?.let { (ex, logged) ->
        ContextActionSheet(
            title = ex.name,
            subtitle = if (logged > 0) "$logged sets logged" else ex.category,
            onDismiss = { contextEntry = null },
            actions = buildList {
                add(
                    ContextActionItem(
                        label = "Replace Exercise",
                        icon = RepsIcons.SwapHoriz,
                        onClick = { onReplace(ex) },
                    ),
                )
                if (logged == 0) {
                    add(
                        ContextActionItem(
                            label = "Remove from Day",
                            icon = Icons.Rounded.Delete,
                            destructive = true,
                            onClick = { onRemove(ex.id) },
                        ),
                    )
                } else if (onRemoveWithSets != null) {
                    add(
                        ContextActionItem(
                            label = "Remove Exercise & $logged Sets",
                            icon = Icons.Rounded.Delete,
                            destructive = true,
                            onClick = { pendingDeleteWithSets = ex to logged },
                        ),
                    )
                }
            },
        )
    }

    pendingDeleteWithSets?.let { (ex, count) ->
        val setWord = if (count == 1) "1 logged set" else "$count logged sets"
        AlertDialog(
            onDismissRequest = { pendingDeleteWithSets = null },
            containerColor = RepsColors.Surface,
            title = { Text("Remove ${ex.name}?") },
            text = {
                Text(
                    text = "Deletes $setWord on this day and removes ${ex.name} from the queue. You can undo right after.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = RepsColors.TextSecondary,
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        pendingDeleteWithSets = null
                        onRemoveWithSets?.invoke(ex)
                    },
                ) {
                    Text("Remove", color = RepsColors.Alert)
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingDeleteWithSets = null }) { Text("Cancel") }
            },
        )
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
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(
                        onDone = { if (trimmed.isNotEmpty()) onConfirm(trimmed, DEFAULT_TEMPLATE_COLOR) },
                    ),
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
    onSave: (name: String, category: String, type: ExerciseType, notes: String) -> Unit,
) {
    var name by remember(exercise.id) { mutableStateOf(exercise.name) }
    var category by remember(exercise.id) { mutableStateOf(exercise.category) }
    var type by remember(exercise.id) { mutableStateOf(exercise.type) }
    var notes by remember(exercise.id) { mutableStateOf(exercise.notes) }
    val allCategories = remember(exercise.category) {
        (MuscleGroupColors.StandardCategories + listOf("Other", exercise.category))
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .distinctBy { it.lowercase(Locale.ROOT) }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = RepsColors.Surface,
        title = { Text("Edit Exercise") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Exercise Name") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
                    modifier = Modifier.fillMaxWidth(),
                )
                Text("Muscle Group", style = MaterialTheme.typography.labelMedium, color = RepsColors.TextSecondary)
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    allCategories.forEach { cat ->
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
                OutlinedTextField(
                    value = notes,
                    onValueChange = { notes = it },
                    label = { Text("Form Cue / Notes") },
                    minLines = 2,
                    maxLines = 4,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = {
            TextButton(
                enabled = name.isNotBlank(),
                onClick = { onSave(name.trim(), category, type, notes.trim()) },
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
    allExercisesIncludingArchived: List<ExerciseEntity> = exercises,
    todayExerciseIds: Set<Long> = emptySet(),
    replacingExerciseName: String? = null,
    initialCategory: String? = null,
    excludedExerciseId: Long? = null,
    onDismiss: () -> Unit,
    onSelectExercise: (ExerciseEntity) -> Unit,
    onCreateExercise: (String, String, ExerciseType) -> Unit,
    onEditExercise: ((Long, String, String, ExerciseType, String) -> Unit)? = null,
    onSetExerciseArchived: ((Long, Boolean) -> Unit)? = null,
    onDeleteUnusedExercise: ((Long) -> Unit)? = null,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    RepsModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
    ) {
        ExerciseSearchSheetContent(
            exercises = exercises,
            allSets = allSets,
            allExercisesIncludingArchived = allExercisesIncludingArchived,
            todayExerciseIds = todayExerciseIds,
            replacingExerciseName = replacingExerciseName,
            initialCategory = initialCategory,
            excludedExerciseId = excludedExerciseId,
            onDismiss = onDismiss,
            onSelectExercise = onSelectExercise,
            onCreateExercise = onCreateExercise,
            onEditExercise = onEditExercise,
            onSetExerciseArchived = onSetExerciseArchived,
            onDeleteUnusedExercise = onDeleteUnusedExercise,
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
    allExercisesIncludingArchived: List<ExerciseEntity> = exercises,
    todayExerciseIds: Set<Long> = emptySet(),
    replacingExerciseName: String? = null,
    initialCategory: String? = null,
    excludedExerciseId: Long? = null,
    onDismiss: () -> Unit = {},
    onEditExercise: ((Long, String, String, ExerciseType, String) -> Unit)? = null,
    onSetExerciseArchived: ((Long, Boolean) -> Unit)? = null,
    onDeleteUnusedExercise: ((Long) -> Unit)? = null,
) {
    val keyboardController = LocalSoftwareKeyboardController.current
    val haptic = LocalHapticFeedback.current
    var query by remember { mutableStateOf("") }
    var showArchivedOnly by remember { mutableStateOf(false) }
    var selectedCategory by remember(initialCategory, exercises, excludedExerciseId) {
        val validInitial = initialCategory?.takeIf { cat ->
            MuscleGroupColors.StandardCategories.any { it.equals(cat, ignoreCase = true) }
        }
        // If replacing and this category has zero other exercises, open directly on "All" instead of a dead-end empty state.
        val hasAlternativesInCategory = validInitial != null && exercises.any { ex ->
            ex.id != excludedExerciseId && ex.category.equals(validInitial, ignoreCase = true)
        }
        mutableStateOf(if (hasAlternativesInCategory) validInitial else null)
    }
    var showCreateForm by remember { mutableStateOf(false) }
    var newName by remember { mutableStateOf("") }
    var newCategory by remember(initialCategory) { mutableStateOf(initialCategory?.takeIf { it.isNotBlank() } ?: "Chest") }
    var newType by remember { mutableStateOf(ExerciseType.WEIGHT_REPS) }
    var contextExercise by remember { mutableStateOf<ExerciseEntity?>(null) }
    var editingExercise by remember { mutableStateOf<ExerciseEntity?>(null) }

    // Pressing System Back inside "+ Create" sub-mode returns to Search instead of dismissing the whole sheet.
    BackHandler(enabled = showCreateForm) {
        showCreateForm = false
    }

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
    val availableExercises = remember(sourceExercises, excludedExerciseId) {
        if (excludedExerciseId == null) sourceExercises else sourceExercises.filterNot { it.id == excludedExerciseId }
    }

    // O(1) amortized reverse scan over already-date-sorted Room sets (avoids main-thread O(N log N) sort).
    val recentExercises = remember(availableExercises, allSets, showArchivedOnly) {
        if (showArchivedOnly) {
            emptyList()
        } else {
            val activeMap = availableExercises.associateBy { it.id }
            val result = mutableListOf<ExerciseEntity>()
            val seen = mutableSetOf<Long>()
            for (i in allSets.lastIndex downTo 0) {
                val id = allSets[i].exercise.id
                if (seen.add(id)) {
                    activeMap[id]?.let { result.add(it) }
                    if (result.size >= 4) break
                }
            }
            result
        }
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

    val showRecentSection = !showArchivedOnly && query.isBlank() && selectedCategory == null && recentExercises.isNotEmpty()
    val hasLibraryActions = onEditExercise != null || onSetExerciseArchived != null || onDeleteUnusedExercise != null

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clearFocusOnTap()
            .navigationBarsPadding()
            .imePadding()
            .padding(bottom = 20.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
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
                    modifier = Modifier.size(44.dp),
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
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                OutlinedTextField(
                    value = newName,
                    onValueChange = { newName = it },
                    label = { Text("Exercise Name") },
                    singleLine = true,
                    shape = RoundedCornerShape(8.dp),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(
                        onDone = {
                            if (newName.isNotBlank()) {
                                keyboardController?.hide()
                                onCreateExercise(newName.trim(), newCategory, newType)
                            }
                        },
                    ),
                    modifier = Modifier.fillMaxWidth(),
                )
                Text("Muscle Group", style = MaterialTheme.typography.labelMedium, color = RepsColors.TextSecondary)
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    (MuscleGroupColors.StandardCategories + "Other").distinct().forEach { cat ->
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
                    onClick = {
                        keyboardController?.hide()
                        onCreateExercise(newName.trim(), newCategory, newType)
                    },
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
                trailingIcon = if (query.isNotEmpty()) {
                    {
                        IconButton(onClick = { query = "" }) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = "Clear search",
                                tint = RepsColors.TextSecondary,
                            )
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

            val categoryRowState = rememberLazyListState()
            LaunchedEffect(selectedCategory, showArchivedOnly) {
                if (!showArchivedOnly && selectedCategory == null) {
                    categoryRowState.animateScrollToItem(0)
                } else if (selectedCategory != null) {
                    val catIdx = allCategories.indexOfFirst {
                        it.equals(selectedCategory, ignoreCase = true)
                    }
                    if (catIdx >= 0) {
                        // +1 accounts for "All" at index 0; subtract 1 to keep preceding context visible.
                        categoryRowState.animateScrollToItem(catIdx.coerceAtLeast(0))
                    }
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
                        selected = !showArchivedOnly && selectedCategory == null,
                        onClick = {
                            showArchivedOnly = false
                            selectedCategory = null
                        },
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
                    )
                }
                if (archivedExercises.isNotEmpty() && onSetExerciseArchived != null) {
                    item(key = "cat_archived") {
                        FlatFilterChip(
                            label = "Archived (${archivedExercises.size})",
                            selected = showArchivedOnly,
                            onClick = {
                                showArchivedOnly = !showArchivedOnly
                                selectedCategory = null
                            },
                        )
                    }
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
                        text = when {
                            showArchivedOnly -> "No archived exercises."
                            exercises.isEmpty() -> "No exercises yet."
                            selectedCategory != null -> "No matching exercises in $selectedCategory."
                            else -> "No matching exercises."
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
                        if (!showArchivedOnly && (query.isNotBlank() || exercises.isEmpty())) {
                            Button(
                                onClick = {
                                    if (query.isNotBlank()) newName = query.trim()
                                    showCreateForm = true
                                },
                                shape = RoundedCornerShape(8.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = RepsColors.Accent,
                                    contentColor = RepsColors.OnAccent,
                                ),
                            ) {
                                Text(
                                    text = if (query.isNotBlank()) "+ Create \"${query.trim()}\"" else "+ Create Exercise",
                                    fontWeight = FontWeight.SemiBold,
                                )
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
                                onClick = {
                                    keyboardController?.hide()
                                    onSelectExercise(ex)
                                },
                                onLongClick = if (hasLibraryActions) {
                                    {
                                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                        contextExercise = ex
                                    }
                                } else {
                                    null
                                },
                                modifier = Modifier.animateItem(),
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
                            onClick = {
                                keyboardController?.hide()
                                if (ex.isArchived && onSetExerciseArchived != null) {
                                    contextExercise = ex
                                } else {
                                    onSelectExercise(ex)
                                }
                            },
                            onLongClick = if (hasLibraryActions) {
                                {
                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                    contextExercise = ex
                                }
                            } else {
                                null
                            },
                            modifier = Modifier.animateItem(),
                        )
                        if (idx < filtered.lastIndex) {
                            HorizontalDivider(color = RepsColors.Border, thickness = 1.dp)
                        }
                    }
                }
            }
        }
    }

    contextExercise?.let { ex ->
        val loggedCount = allSets.count { it.exercise.id == ex.id }
        ContextActionSheet(
            title = ex.name,
            subtitle = "${ex.category} · $loggedCount logged sets",
            onDismiss = { contextExercise = null },
            actions = buildList {
                if (!ex.isArchived) {
                    add(
                        ContextActionItem(
                            label = if (replacingExerciseName != null) "Use as Replacement" else "Add to Day",
                            icon = Icons.Rounded.Add,
                            onClick = { onSelectExercise(ex) },
                        ),
                    )
                }
                if (onEditExercise != null) {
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
                            subtitle = if (ex.isArchived) "Show in picker again" else "Hide from picker; keep history",
                            onClick = { onSetExerciseArchived(ex.id, !ex.isArchived) },
                        ),
                    )
                }
                if (onDeleteUnusedExercise != null && loggedCount == 0) {
                    add(
                        ContextActionItem(
                            label = "Delete Exercise",
                            subtitle = "Only allowed when 0 sets are logged",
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
                onEditExercise?.invoke(ex.id, n, cat, t, notes)
                editingExercise = null
            },
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ExercisePickerRow(
    exercise: ExerciseEntity,
    inToday: Boolean,
    onClick: () -> Unit,
    onLongClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val modeCue = when (exercise.type) {
        ExerciseType.BODYWEIGHT_REPS -> " · Bodyweight"
        ExerciseType.DISTANCE_TIME -> " · Distance"
        ExerciseType.TIME -> " · Timed"
        ExerciseType.WEIGHT_REPS -> ""
    }
    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .combinedClickable(
                onClick = onClick,
                onLongClick = onLongClick,
            )
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(
            text = exercise.name,
            style = MaterialTheme.typography.bodyLarge,
            color = if (exercise.isArchived) RepsColors.TextMuted else RepsColors.TextPrimary,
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
    val haptic = LocalHapticFeedback.current
    Box(
        modifier = modifier
            .heightIn(min = 38.dp)
            .clip(RoundedCornerShape(6.dp))
            .background(if (selected) RepsColors.AccentSubtle else RepsColors.Canvas)
            .border(
                width = 1.dp,
                color = if (selected) RepsColors.Accent else RepsColors.Border,
                shape = RoundedCornerShape(6.dp),
            )
            .clickable {
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                onClick()
            }
            .padding(horizontal = horizontalPadding, vertical = 6.dp),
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
    val haptic = LocalHapticFeedback.current
    Box(
        modifier = modifier
            .heightIn(min = 38.dp)
            .clip(RoundedCornerShape(6.dp))
            .background(if (selected) RepsColors.AccentSubtle else RepsColors.Canvas)
            .border(
                width = 1.dp,
                color = if (selected) RepsColors.Accent else RepsColors.Border,
                shape = RoundedCornerShape(6.dp),
            )
            .clickable {
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                onClick()
            }
            .padding(horizontal = horizontalPadding, vertical = 6.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium.copy(
                fontSize = 12.sp,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
            ),
            color = if (selected) RepsColors.Accent else RepsColors.TextSecondary,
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
    today: LocalDate = LocalDate.now(),
    onCopyWorkoutText: (() -> Unit)? = null,
    onOpenSyncSettings: (() -> Unit)? = null,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var writeToHc by remember(hcWriteBackEnabled, hasWriteExercisePermission) {
        mutableStateOf(hcWriteBackEnabled && hasWriteExercisePermission)
    }
    val numFmt = remember { NumberFormat.getIntegerInstance(Locale.US) }
    val dateLabel = remember(date, today) {
        val fmt = DateTimeFormatter.ofPattern("EEE, MMM d", Locale.US)
        when (date) {
            today -> "Today, ${date.format(DateTimeFormatter.ofPattern("MMM d", Locale.US))}"
            today.minusDays(1) -> "Yesterday, ${date.format(DateTimeFormatter.ofPattern("MMM d", Locale.US))}"
            else -> date.format(fmt)
        }
    }

    RepsModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 16.dp)
                .padding(bottom = 20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = "Finish Workout · $dateLabel",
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
                    color = if (delta >= 0.0) RepsColors.Gain else RepsColors.TextSecondary,
                )
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(8.dp))
                    .background(RepsColors.Canvas)
                    .border(1.dp, RepsColors.Border, RoundedCornerShape(8.dp))
                    .then(
                        if (!hasWriteExercisePermission && onOpenSyncSettings != null) {
                            Modifier.clickable {
                                onDismiss()
                                onOpenSyncSettings()
                            }
                        } else {
                            Modifier
                        },
                    )
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Write to Health Connect", style = MaterialTheme.typography.titleSmall, color = RepsColors.TextPrimary)
                    Text(
                        text = if (hasWriteExercisePermission) {
                            "Saves session to Health Connect"
                        } else if (onOpenSyncSettings != null) {
                            "Tap to enable in Steps & Sync →"
                        } else {
                            "Enable write-back in Body → Steps & Sync"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = if (!hasWriteExercisePermission && onOpenSyncSettings != null) RepsColors.Accent else RepsColors.TextMuted,
                    )
                }
                Switch(
                    checked = writeToHc,
                    enabled = hasWriteExercisePermission,
                    onCheckedChange = { writeToHc = it },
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

            if (onCopyWorkoutText != null) {
                OutlinedButton(
                    onClick = onCopyWorkoutText,
                    shape = RoundedCornerShape(8.dp),
                    border = BorderStroke(1.dp, RepsColors.BorderStrong),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp),
                ) {
                    Icon(
                        imageVector = RepsIcons.ContentCopy,
                        contentDescription = null,
                        tint = RepsColors.TextSecondary,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Copy Workout as Text", color = RepsColors.TextPrimary, fontWeight = FontWeight.Medium)
                }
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

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PlateCalculatorDialog(
    targetWeightKg: Double,
    defaultBarWeightKg: Double = 20.0,
    availablePlatesKg: List<Double> = PersistedSyncState.DEFAULT_AVAILABLE_PLATES_KG,
    onSetBarbellWeightKg: ((Double) -> Unit)? = null,
    onSetAvailablePlatesKg: ((List<Double>) -> Unit)? = null,
    onApplyWeightKg: ((Double) -> Unit)? = null,
    onDismiss: () -> Unit,
) {
    var weightText by remember(targetWeightKg) { mutableStateOf(formatKgCompact(targetWeightKg)) }
    var barWeightKg by remember(defaultBarWeightKg) { mutableStateOf(defaultBarWeightKg) }
    var enabledPlates by remember(availablePlatesKg) { mutableStateOf(availablePlatesKg) }
    var showCustomBarDialog by remember { mutableStateOf(false) }

    val activeWeight = weightText.replace(',', '.').trim().toDoubleOrNull()?.takeIf { it.isFinite() && it >= 0.0 }
        ?: targetWeightKg
    val breakdown = remember(activeWeight, barWeightKg, enabledPlates) {
        WorkoutAnalytics.calculatePlates(
            targetWeightKg = activeWeight,
            barWeightKg = barWeightKg,
            availablePlatesKg = enabledPlates,
        )
    }

    RepsModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .imePadding()
                .padding(horizontal = 16.dp, vertical = 4.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TabularText(
                    text = "Plates · ${formatKgCompact(activeWeight)} kg",
                    style = MaterialTheme.typography.titleLarge,
                    color = RepsColors.TextPrimary,
                )
                IconButton(onClick = onDismiss) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "Close",
                        tint = RepsColors.TextSecondary,
                    )
                }
            }
            Box(modifier = Modifier.weight(1f, fill = false)) {
                PlateCalculatorContent(
                    weightText = weightText,
                    onWeightTextChange = { weightText = it },
                    activeWeight = activeWeight,
                    barWeightKg = barWeightKg,
                    enabledPlates = enabledPlates,
                    breakdown = breakdown,
                    onSelectBarPreset = { barOpt ->
                        barWeightKg = barOpt
                        onSetBarbellWeightKg?.invoke(barOpt)
                    },
                    onOpenCustomBar = { showCustomBarDialog = true },
                    onTogglePlate = { plate ->
                        val isOn = enabledPlates.any { kotlin.math.abs(it - plate) < 0.01 }
                        val updated = if (isOn) {
                            if (enabledPlates.size > 1) enabledPlates.filterNot { kotlin.math.abs(it - plate) < 0.01 } else enabledPlates
                        } else {
                            (enabledPlates + plate).distinct().sortedDescending()
                        }
                        enabledPlates = updated
                        onSetAvailablePlatesKg?.invoke(updated)
                    },
                )
            }
            HorizontalDivider(color = RepsColors.Border, thickness = 1.dp)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutlinedButton(
                    onClick = onDismiss,
                    modifier = Modifier
                        .weight(1f)
                        .height(44.dp),
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.dp, RepsColors.BorderStrong),
                ) {
                    Text("Close", color = RepsColors.TextSecondary)
                }
                if (onApplyWeightKg != null && activeWeight > 0.0) {
                    Button(
                        onClick = {
                            onApplyWeightKg(activeWeight)
                            onDismiss()
                        },
                        modifier = Modifier
                            .weight(1.4f)
                            .height(44.dp),
                        shape = RoundedCornerShape(10.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = RepsColors.Accent,
                            contentColor = RepsColors.OnAccent,
                        ),
                    ) {
                        Text(
                            text = "Use ${formatKgCompact(activeWeight)} kg",
                            fontWeight = FontWeight.Bold,
                        )
                    }
                }
            }
        }
    }

    if (showCustomBarDialog) {
        CustomNumericValueDialog(
            title = "Custom Barbell Weight",
            fieldLabel = "Barbell (kg)",
            initialValueText = formatKgCompact(barWeightKg),
            rangeHint = "Enter between 0 and 60 kg (e.g. 18, 12.5, or 0 for sled/machine)",
            allowDecimal = true,
            validator = { it in 0.0..60.0 },
            onDismiss = { showCustomBarDialog = false },
            onConfirm = { customKg ->
                barWeightKg = customKg
                onSetBarbellWeightKg?.invoke(customKg)
                showCustomBarDialog = false
            },
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun PlateCalculatorContent(
    weightText: String,
    onWeightTextChange: (String) -> Unit,
    activeWeight: Double,
    barWeightKg: Double,
    enabledPlates: List<Double>,
    breakdown: com.cutstepssync.domain.analytics.PlateBreakdown,
    onSelectBarPreset: (Double) -> Unit,
    onOpenCustomBar: () -> Unit,
    onTogglePlate: (Double) -> Unit,
) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val barPresets = listOf(20.0, 15.0, 10.0)
    val isCustomBar = barPresets.none { kotlin.math.abs(barWeightKg - it) < 0.01 }
    val allStandardPlates = PersistedSyncState.DEFAULT_AVAILABLE_PLATES_KG
    var showGymPlateConfig by remember { mutableStateOf(false) }
    var warmupAnchorKg by remember { mutableStateOf(activeWeight) }
    val updateWeightAndAnchor: (String) -> Unit = { nextText ->
        val parsed = nextText.replace(',', '.').trim().toDoubleOrNull()?.takeIf { it.isFinite() && it >= 0.0 }
        if (parsed != null) {
            warmupAnchorKg = parsed
        }
        onWeightTextChange(nextText)
    }
    val warmupSteps = remember(warmupAnchorKg, barWeightKg, enabledPlates) {
        WorkoutAnalytics.buildWarmupLadder(
            workingWeightKg = warmupAnchorKg,
            barWeightKg = barWeightKg,
            availablePlatesKg = enabledPlates,
        )
    }

    Column(
        modifier = Modifier.verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        LabeledNumericBox(
            label = "Target Weight (kg)",
            value = weightText,
            onValueChange = updateWeightAndAnchor,
            keyboardOptions = KeyboardOptions(
                keyboardType = KeyboardType.Decimal,
                imeAction = ImeAction.Done,
            ),
        )
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text("Barbell", style = MaterialTheme.typography.labelSmall, color = RepsColors.TextSecondary)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                barPresets.forEach { barOpt ->
                    FlatFilterChip(
                        label = "${formatKgCompact(barOpt)} kg",
                        selected = kotlin.math.abs(barWeightKg - barOpt) < 0.01,
                        onClick = { onSelectBarPreset(barOpt) },
                        modifier = Modifier.weight(1f),
                        horizontalPadding = 4.dp,
                    )
                }
                FlatFilterChip(
                    label = if (isCustomBar) "${formatKgCompact(barWeightKg)} kg ✎" else "Custom",
                    selected = isCustomBar,
                    onClick = onOpenCustomBar,
                    modifier = Modifier.weight(1f),
                    horizontalPadding = 4.dp,
                )
            }
        }
        if (activeWeight > 0.0 && activeWeight < barWeightKg) {
            Text(
                text = "Target (${formatKgCompact(activeWeight)} kg) is lighter than the ${formatKgCompact(barWeightKg)} kg bar.",
                style = MaterialTheme.typography.bodySmall,
                color = RepsColors.Alert,
            )
        } else {
            BarbellPlateVisual(
                breakdown = breakdown,
                onTapLoadedPlate = { plateKg ->
                    RepsHaptics.performPlateTap(context, 1.25)
                    val nextWeight = (activeWeight - plateKg * 2.0).coerceAtLeast(barWeightKg)
                    updateWeightAndAnchor(formatKgCompact(nextWeight))
                },
            )
        }

        // Tactile Interactive Plate Rack (tap to stack pairs onto the Olympic sleeve)
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "Tap to Load (+pair)",
                    style = MaterialTheme.typography.labelSmall,
                    color = RepsColors.TextSecondary,
                )
                if (breakdown.platesPerSide.isNotEmpty()) {
                    Text(
                        text = "Strip bar",
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = RepsColors.Accent,
                        modifier = Modifier
                            .clip(RoundedCornerShape(4.dp))
                            .clickable {
                                RepsHaptics.performPlateTap(context, 1.25)
                                updateWeightAndAnchor(formatKgCompact(barWeightKg))
                            }
                            .padding(horizontal = 4.dp, vertical = 2.dp),
                    )
                }
            }
            val rackPlates = enabledPlates.sortedDescending()
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                rackPlates.forEach { plateKg ->
                    val bumperColor = iwfPlateColorForKg(plateKg)
                    val textColor = if (plateKg == 15.0 || plateKg == 5.0) {
                        androidx.compose.ui.graphics.Color(0xFF111827)
                    } else {
                        androidx.compose.ui.graphics.Color.White
                    }
                    Box(
                        modifier = Modifier
                            .heightIn(min = 34.dp)
                            .widthIn(min = 38.dp)
                            .clip(RoundedCornerShape(7.dp))
                            .background(bumperColor)
                            .border(1.dp, RepsColors.BorderStrong.copy(alpha = 0.65f), RoundedCornerShape(7.dp))
                            .clickable {
                                RepsHaptics.performPlateTap(context, plateKg)
                                val base = maxOf(activeWeight, barWeightKg)
                                val nextWeight = (base + plateKg * 2.0).coerceAtMost(1000.0)
                                updateWeightAndAnchor(formatKgCompact(nextWeight))
                            }
                            .padding(horizontal = 6.dp, vertical = 6.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        TabularText(
                            text = "+${formatKgCompact(plateKg)}",
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                            color = textColor,
                        )
                    }
                }
            }
        }

        // 1-Tap Progressive Warmup Ladder (wraps cleanly on every phone width — zero clipping!)
        if (warmupSteps.size >= 2) {
            Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                Text(
                    text = "Warmup Ramp",
                    style = MaterialTheme.typography.labelSmall,
                    color = RepsColors.TextSecondary,
                )
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    warmupSteps.forEach { step ->
                        val isCurrent = kotlin.math.abs(activeWeight - step.weightKg) < 0.05
                        FlatFilterChip(
                            label = step.label,
                            selected = isCurrent,
                            onClick = {
                                RepsHaptics.performPlateTap(context, 5.0)
                                onWeightTextChange(formatKgCompact(step.weightKg))
                            },
                            horizontalPadding = 8.dp,
                        )
                    }
                }
            }
        }

        // Collapsible Gym Plate Inventory config
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(6.dp))
                    .clickable { showGymPlateConfig = !showGymPlateConfig }
                    .padding(vertical = 2.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "Available Gym Plates (${enabledPlates.size})",
                    style = MaterialTheme.typography.labelSmall,
                    color = RepsColors.TextSecondary,
                )
                Text(
                    text = if (showGymPlateConfig) "Hide" else "Edit",
                    style = MaterialTheme.typography.labelSmall,
                    color = RepsColors.Accent,
                )
            }
            if (showGymPlateConfig) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    allStandardPlates.take(4).forEach { plate ->
                        val isOn = enabledPlates.any { kotlin.math.abs(it - plate) < 0.01 }
                        FlatFilterChip(
                            label = if (isOn) "✓ ${formatKgCompact(plate)}" else formatKgCompact(plate),
                            selected = isOn,
                            onClick = { onTogglePlate(plate) },
                            modifier = Modifier.weight(1f),
                            horizontalPadding = 2.dp,
                        )
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    allStandardPlates.drop(4).forEach { plate ->
                        val isOn = enabledPlates.any { kotlin.math.abs(it - plate) < 0.01 }
                        FlatFilterChip(
                            label = if (isOn) "✓ ${formatKgCompact(plate)}" else formatKgCompact(plate),
                            selected = isOn,
                            onClick = { onTogglePlate(plate) },
                            modifier = Modifier.weight(1f),
                            horizontalPadding = 2.dp,
                        )
                    }
                }
            }
        }
    }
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
    RepsModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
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

private data class HistoryDisplayGroup(
    val startIndex: Int,
    val endIndex: Int,
    val representative: WorkoutSetEntity,
    val repeatCount: Int,
)

private fun groupHistorySetsForGlance(sets: List<WorkoutSetEntity>): List<HistoryDisplayGroup> {
    val groups = mutableListOf<HistoryDisplayGroup>()
    var i = 0
    while (i < sets.size) {
        val current = sets[i]
        val hasPr = current.isE1rmPr || current.isWeightPr || current.isRepPr
        val hasNote = !current.comment.isNullOrBlank()
        if (hasPr || hasNote) {
            groups.add(HistoryDisplayGroup(i + 1, i + 1, current, 1))
            i++
            continue
        }
        var j = i + 1
        while (j < sets.size) {
            val next = sets[j]
            val nextHasPr = next.isE1rmPr || next.isWeightPr || next.isRepPr
            val nextHasNote = !next.comment.isNullOrBlank()
            val sameMetrics = !nextHasPr && !nextHasNote &&
                next.weightKg == current.weightKg &&
                next.reps == current.reps &&
                next.distance == current.distance &&
                next.distanceUnit == current.distanceUnit &&
                next.durationSec == current.durationSec
            if (!sameMetrics) break
            j++
        }
        val count = j - i
        if (count >= 3) {
            groups.add(HistoryDisplayGroup(i + 1, j, current, count))
            i = j
        } else {
            for (k in i until j) {
                groups.add(HistoryDisplayGroup(k + 1, k + 1, sets[k], 1))
            }
            i = j
        }
    }
    return groups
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
    val haptic = LocalHapticFeedback.current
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
    val referenceDate = remember(excludeDate) {
        runCatching { LocalDate.parse(excludeDate) }.getOrDefault(LocalDate.now())
    }
    val currentYear = referenceDate.year

    Column(
        modifier = modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = 16.dp)
            .padding(bottom = 20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = exercise.name,
                    style = MaterialTheme.typography.headlineSmall.copy(fontSize = 19.sp, lineHeight = 24.sp),
                    color = RepsColors.TextPrimary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = "${exercise.category} · Recent Sessions",
                    style = MaterialTheme.typography.bodySmall,
                    color = RepsColors.TextMuted,
                )
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                TextButton(onClick = onOpenFullStats) {
                    Text("Stats", color = RepsColors.Accent, fontWeight = FontWeight.SemiBold)
                }
                IconButton(onClick = onDismiss, modifier = Modifier.size(44.dp)) {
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
                    .clip(RoundedCornerShape(10.dp))
                    .background(RepsColors.Canvas)
                    .border(1.dp, RepsColors.Border, RoundedCornerShape(10.dp))
                    .then(if (onEditNotes != null) Modifier.clickable(onClick = onEditNotes) else Modifier)
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("Form Cue", style = MaterialTheme.typography.labelMedium, color = RepsColors.Accent)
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
                    style = MaterialTheme.typography.bodyLarge.copy(fontSize = 14.5.sp, lineHeight = 20.sp),
                    color = RepsColors.TextPrimary,
                )
            }
        }

        if (sessions.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(RepsColors.Canvas)
                    .border(1.dp, RepsColors.Border, RoundedCornerShape(10.dp))
                    .padding(18.dp),
            ) {
                Text(
                    text = "No previous sessions logged.",
                    style = MaterialTheme.typography.bodyLarge,
                    color = RepsColors.TextMuted,
                )
            }
        } else {
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f, fill = false),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                itemsIndexed(sessions, key = { _, entry -> entry.key }) { sessionIdx, (date, sets) ->
                    val parsed = runCatching { LocalDate.parse(date) }.getOrNull()
                    val formatted = when {
                        parsed == null -> date
                        parsed.year == currentYear -> parsed.format(dateFmt)
                        else -> parsed.format(yearDateFmt)
                    }
                    val daysAgo = parsed?.let {
                        java.time.temporal.ChronoUnit.DAYS.between(it, referenceDate).toInt()
                    }
                    val relativeLabel = when {
                        daysAgo == null || daysAgo <= 0 -> null
                        daysAgo == 1 -> "1d ago"
                        daysAgo < 30 -> "${daysAgo}d ago"
                        else -> "${daysAgo / 7}w ago"
                    }
                    val sessionVol = sets.sumOf { (it.weightKg ?: 0.0) * (it.reps ?: 0) }
                    val sessionTimeWindow = remember(date, sets) {
                        WorkoutTimeAndText.formatSameDayTimeWindow(date, sets.map { it.timestamp })
                    }
                    val displayGroups = remember(sets) { groupHistorySetsForGlance(sets) }

                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(RepsColors.Canvas)
                            .border(
                                width = 1.dp,
                                color = if (sessionIdx == 0) RepsColors.BorderStrong else RepsColors.Border,
                                shape = RoundedCornerShape(12.dp),
                            ),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(if (sessionIdx == 0) RepsColors.SurfaceRaised.copy(alpha = 0.55f) else RepsColors.Canvas)
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.weight(1f),
                            ) {
                                TabularText(
                                    text = formatted,
                                    style = MaterialTheme.typography.titleMedium.copy(
                                        fontSize = 16.sp,
                                        fontWeight = FontWeight.Bold,
                                    ),
                                    color = RepsColors.TextPrimary,
                                )
                                if (sessionIdx == 0) {
                                    Text(
                                        text = "Last",
                                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                        color = RepsColors.Accent,
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(4.dp))
                                            .background(RepsColors.AccentSubtle)
                                            .padding(horizontal = 6.dp, vertical = 2.dp),
                                    )
                                }
                                val metaText = listOfNotNull(relativeLabel, sessionTimeWindow).joinToString(" · ")
                                if (metaText.isNotEmpty()) {
                                    TabularText(
                                        text = metaText,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = RepsColors.TextMuted,
                                    )
                                }
                            }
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
                                    text = volText,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = RepsColors.TextSecondary,
                                )
                            }
                        }
                        HorizontalDivider(color = RepsColors.Border, thickness = 1.dp)

                        displayGroups.forEachIndexed { grpIdx, grp ->
                            val set = grp.representative
                            val e1rmVal = if ((set.weightKg ?: 0.0) > 0.0 && (set.reps ?: 0) > 0) {
                                WorkoutAnalytics.estimate1Rm(set.weightKg!!, set.reps!!)
                            } else {
                                null
                            }
                            val label = when (exercise.type) {
                                ExerciseType.DISTANCE_TIME, ExerciseType.TIME -> {
                                    val d = set.distance?.let { "${formatDistanceCompact(it)} ${set.distanceUnit.orEmpty()}".trim() }
                                    val t = set.durationSec?.let(FitNotesCsv::formatDurationCompact)
                                    listOfNotNull(d, t).joinToString(" · ")
                                }
                                ExerciseType.BODYWEIGHT_REPS -> {
                                    val w = set.weightKg ?: 0.0
                                    if (w > 0.0) "BW + ${formatKgCompact(w)} kg × ${set.reps ?: 0}"
                                    else "Bodyweight × ${set.reps ?: 0}"
                                }
                                ExerciseType.WEIGHT_REPS -> {
                                    val w = set.weightKg ?: 0.0
                                    if (w > 0.0) "${formatKgCompact(w)} kg × ${set.reps ?: 0}"
                                    else "Bodyweight × ${set.reps ?: 0}"
                                }
                            }
                            val indexLabel = if (grp.repeatCount > 1) {
                                "${grp.startIndex}–${grp.endIndex}"
                            } else {
                                "${grp.startIndex}"
                            }

                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        onCopySetToInput(set)
                                    }
                                    .padding(horizontal = 14.dp, vertical = 14.dp),
                                verticalArrangement = Arrangement.spacedBy(5.dp),
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                                        modifier = Modifier.weight(1f),
                                    ) {
                                        TabularText(
                                            text = indexLabel,
                                            style = MaterialTheme.typography.titleSmall.copy(fontSize = 14.sp),
                                            color = RepsColors.TextMuted,
                                            modifier = Modifier.widthIn(min = 26.dp),
                                        )
                                        TabularText(
                                            text = label,
                                            style = MaterialTheme.typography.titleLarge.copy(
                                                fontSize = 20.sp,
                                                lineHeight = 24.sp,
                                                fontWeight = FontWeight.Bold,
                                                letterSpacing = (-0.3).sp,
                                            ),
                                            color = RepsColors.TextPrimary,
                                        )
                                        if (grp.repeatCount > 1) {
                                            TabularText(
                                                text = "${grp.repeatCount} sets",
                                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                                color = RepsColors.Accent,
                                                modifier = Modifier
                                                    .clip(RoundedCornerShape(4.dp))
                                                    .background(RepsColors.AccentSubtle)
                                                    .padding(horizontal = 6.dp, vertical = 2.dp),
                                            )
                                        }
                                    }

                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    ) {
                                        val isPr = set.isE1rmPr || set.isWeightPr || set.isRepPr
                                        if (isPr) {
                                            val isCardioOrTimed = exercise.type == ExerciseType.DISTANCE_TIME ||
                                                exercise.type == ExerciseType.TIME
                                            val tag = when {
                                                set.isE1rmPr -> "1RM PR"
                                                set.isWeightPr -> if (isCardioOrTimed) "Dist PR" else "Weight PR"
                                                else -> if (isCardioOrTimed) "Time PR" else "Rep PR"
                                            }
                                            FlatPrTag(label = tag)
                                        }
                                        val e1rmBit = e1rmVal?.let {
                                            if (set.isE1rmPr) "${formatKgOneDecimal(it)} kg" else "1RM ${formatKgOneDecimal(it)} kg"
                                        }
                                        val setClockBit = if (grp.repeatCount == 1 && sets.size > 1) {
                                            WorkoutTimeAndText.formatSameDayClockTime(date, set.timestamp)
                                        } else {
                                            null
                                        }
                                        val metaRight = listOfNotNull(e1rmBit, setClockBit).joinToString(" · ")
                                        if (metaRight.isNotEmpty()) {
                                            TabularText(
                                                text = metaRight,
                                                style = MaterialTheme.typography.bodySmall,
                                                color = RepsColors.TextMuted,
                                            )
                                        }
                                    }
                                }
                                if (!set.comment.isNullOrBlank()) {
                                    Text(
                                        text = set.comment,
                                        style = MaterialTheme.typography.bodyLarge.copy(fontSize = 14.sp, lineHeight = 19.sp),
                                        color = RepsColors.TextSecondary,
                                        modifier = Modifier.padding(start = 36.dp),
                                    )
                                }
                            }
                            if (grpIdx < displayGroups.lastIndex) {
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
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = RepsColors.Surface,
        title = { Text("Edit Set") },
        text = {
            EditSetDialogContent(
                set = set,
                exerciseType = exerciseType,
                onDismiss = onDismiss,
                onSave = onSave,
                onDelete = onDelete,
            )
        },
        confirmButton = {},
    )
}

@Composable
internal fun EditSetDialogContent(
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
    var distText by remember(set.id) { mutableStateOf(set.distance?.takeIf { it > 0.0 }?.let(::formatDistanceCompact).orEmpty()) }
    var distUnit by remember(set.id) { mutableStateOf(set.distanceUnit?.takeIf { it.isNotBlank() } ?: "km") }
    var timeText by remember(set.id) { mutableStateOf(set.durationSec?.let(FitNotesCsv::formatDurationCompact).orEmpty()) }
    var loggedClockText by remember(set.id) {
        mutableStateOf(WorkoutTimeAndText.formatSameDayClockTime(set.date, set.timestamp).orEmpty())
    }
    var commentText by remember(set.id) { mutableStateOf(set.comment.orEmpty()) }
    val repsFocus = remember { FocusRequester() }
    val timeFocus = remember { FocusRequester() }

    val parsedClockMinutes = remember(loggedClockText) {
        WorkoutTimeAndText.parseClockMinutes(loggedClockText)
    }
    val loggedClockValid = loggedClockText.isBlank() || parsedClockMinutes != null

    val isStrength = exerciseType == ExerciseType.WEIGHT_REPS || exerciseType == ExerciseType.BODYWEIGHT_REPS
    val maxDist = if (distUnit.equals("m", ignoreCase = true) ||
        distUnit.equals("ft", ignoreCase = true) ||
        distUnit.equals("yd", ignoreCase = true)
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

    val isValid = loggedClockValid && if (isStrength) {
        weightValid && parsedReps != null
    } else if (exerciseType == ExerciseType.DISTANCE_TIME) {
        distanceValid && durationValid && ((parsedDistance ?: 0.0) > 0.0 || parsedDuration != null)
    } else {
        parsedDuration != null
    }

    fun buildUpdatedSet(): WorkoutSetEntity {
        val originalClock = WorkoutTimeAndText.formatSameDayClockTime(set.date, set.timestamp).orEmpty()
        val updatedTimestamp = when {
            loggedClockText.trim() == originalClock -> set.timestamp
            loggedClockText.isBlank() -> 0L
            parsedClockMinutes != null -> WorkoutTimeAndText.combineDateAndMinutesToEpochMs(set.date, parsedClockMinutes)
            else -> set.timestamp
        }
        return if (isStrength) {
            set.copy(
                weightKg = if (exerciseType == ExerciseType.BODYWEIGHT_REPS) (parsedWeight ?: 0.0) else parsedWeight,
                reps = parsedReps,
                comment = commentText.trim().takeIf { it.isNotEmpty() },
                timestamp = updatedTimestamp,
            )
        } else {
            val cleanDist = if (exerciseType == ExerciseType.DISTANCE_TIME) parsedDistance?.takeIf { it > 0.0 } else null
            set.copy(
                distance = cleanDist,
                distanceUnit = if (cleanDist != null) distUnit else null,
                durationSec = if (timeText.isBlank()) null else parsedDuration,
                comment = commentText.trim().takeIf { it.isNotEmpty() },
                timestamp = updatedTimestamp,
            )
        }
    }

    Column(
        modifier = Modifier.verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        if (isStrength) {
            LabeledNumericBox(
                label = if (exerciseType == ExerciseType.BODYWEIGHT_REPS) "Added Weight (kg)" else "Weight (kg)",
                value = weightText,
                onValueChange = { weightText = it },
                isError = !weightValid,
                keyboardOptions = KeyboardOptions(
                    keyboardType = KeyboardType.Decimal,
                    imeAction = ImeAction.Next,
                ),
                keyboardActions = KeyboardActions(onNext = { repsFocus.requestFocus() }),
            )
            LabeledNumericBox(
                label = "Reps",
                value = repsText,
                onValueChange = { repsText = it.filter { ch -> ch.isDigit() }.take(3) },
                isError = parsedReps == null,
                keyboardOptions = KeyboardOptions(
                    keyboardType = KeyboardType.Number,
                    imeAction = ImeAction.Done,
                ),
                keyboardActions = KeyboardActions(onDone = { if (isValid) onSave(buildUpdatedSet()) }),
                focusRequester = repsFocus,
            )
        } else {
            if (exerciseType == ExerciseType.DISTANCE_TIME) {
                LabeledNumericBox(
                    label = "Distance ($distUnit)",
                    value = distText,
                    onValueChange = { distText = it },
                    isError = !distanceValid,
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Decimal,
                        imeAction = ImeAction.Next,
                    ),
                    keyboardActions = KeyboardActions(onNext = { timeFocus.requestFocus() }),
                )
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("km", "m", "mi").forEach { unit ->
                        FlatFilterChip(
                            label = unit,
                            selected = distUnit.equals(unit, ignoreCase = true),
                            onClick = { distUnit = unit },
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }
            LabeledNumericBox(
                label = "Duration (MM:SS)",
                value = timeText,
                onValueChange = { timeText = it },
                placeholder = "0:38",
                isError = !durationValid,
                keyboardOptions = KeyboardOptions(
                    keyboardType = KeyboardType.Text,
                    imeAction = ImeAction.Done,
                ),
                keyboardActions = KeyboardActions(onDone = { if (isValid) onSave(buildUpdatedSet()) }),
                focusRequester = timeFocus,
            )
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.Bottom,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            LabeledNumericBox(
                label = "Logged Time (HH:mm)",
                value = loggedClockText,
                onValueChange = { next ->
                    val cleaned = next.filter { ch -> ch.isDigit() || ch == ':' }
                    val digitsOnly = cleaned.filter { it.isDigit() }
                    loggedClockText = when {
                        ':' in cleaned -> cleaned.take(5)
                        digitsOnly.length >= 4 -> "${digitsOnly.take(2)}:${digitsOnly.drop(2).take(2)}"
                        digitsOnly.length == 3 && loggedClockText.length < cleaned.length ->
                            "${digitsOnly.take(2)}:${digitsOnly.drop(2)}"
                        else -> digitsOnly.take(4)
                    }
                },
                placeholder = "19:15",
                isError = !loggedClockValid,
                keyboardOptions = KeyboardOptions(
                    keyboardType = KeyboardType.Number,
                    imeAction = ImeAction.Done,
                ),
                keyboardActions = KeyboardActions(onDone = { if (isValid) onSave(buildUpdatedSet()) }),
                modifier = Modifier.weight(1f),
            )
            OutlinedButton(
                onClick = {
                    val now = java.time.LocalTime.now()
                    loggedClockText = WorkoutTimeAndText.formatMinutesClock(now.hour * 60 + now.minute)
                },
                shape = RoundedCornerShape(8.dp),
                border = BorderStroke(1.dp, RepsColors.BorderStrong),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                modifier = Modifier.height(48.dp),
            ) {
                Text("Now", color = RepsColors.Accent, fontWeight = FontWeight.Medium)
            }
        }
        if (!loggedClockValid) {
            Text(
                text = "Use 24-hour HH:mm format (e.g. 07:30 or 19:15)",
                style = MaterialTheme.typography.bodySmall,
                color = RepsColors.Alert,
            )
        }
        LabeledTextBox(
            label = "Note",
            value = commentText,
            onValueChange = { commentText = it },
            placeholder = "Optional set note",
            singleLine = false,
            minLines = 2,
            maxLines = 3,
            modifier = Modifier.fillMaxWidth(),
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 4.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            TextButton(onClick = onDelete) {
                Text("Delete", color = RepsColors.Alert, fontWeight = FontWeight.Medium)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                TextButton(onClick = onDismiss) {
                    Text("Cancel", color = RepsColors.TextSecondary)
                }
                TextButton(
                    enabled = isValid,
                    onClick = { onSave(buildUpdatedSet()) },
                ) {
                    Text(
                        text = "Save",
                        color = if (isValid) RepsColors.Accent else RepsColors.TextMuted,
                        fontWeight = FontWeight.Bold,
                    )
                }
            }
        }
    }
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
            LabeledTextBox(
                label = "Note",
                value = text,
                onValueChange = { text = it },
                placeholder = "Form cue or how the set felt",
                singleLine = false,
                minLines = 2,
                maxLines = 4,
            )
        },
        confirmButton = {
            TextButton(onClick = { onSave(text) }) {
                Text("Save", color = RepsColors.Accent, fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel", color = RepsColors.TextSecondary)
            }
        },
    )
}
