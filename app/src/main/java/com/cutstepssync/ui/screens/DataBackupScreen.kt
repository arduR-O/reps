package com.cutstepssync.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.cutstepssync.PersistedSyncState
import com.cutstepssync.WebhookClient
import com.cutstepssync.data.CsvImportSummary
import com.cutstepssync.data.UniversalImportSummary
import com.cutstepssync.data.fitnotes.SqliteImportSummary
import com.cutstepssync.ui.components.CustomNumericValueDialog
import com.cutstepssync.ui.components.FlatCard
import com.cutstepssync.ui.components.TabularText
import com.cutstepssync.ui.components.formatKgCompact
import com.cutstepssync.ui.theme.RepsColors
import com.cutstepssync.ui.theme.RepsIcons
import com.cutstepssync.ui.theme.RepsPaletteId
import com.cutstepssync.ui.theme.RepsPalettes
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import java.util.Locale
import kotlin.math.abs

@Composable
fun DataBackupScreen(
    persistedSyncState: PersistedSyncState?,
    isImporting: Boolean,
    csvImportSummary: CsvImportSummary?,
    sqliteImportSummary: SqliteImportSummary?,
    universalImportSummary: UniversalImportSummary?,
    onBack: () -> Unit,
    onDismissCsvImportSummary: () -> Unit,
    onDismissSqliteImportSummary: () -> Unit,
    onDismissUniversalImportSummary: () -> Unit,
    onImportSmartCsv: () -> Unit,
    onExportAllCsvZip: () -> Unit,
    onImportAllCsvZip: () -> Unit,
    onImportWorkoutsCsv: () -> Unit,
    onExportWorkoutsCsv: () -> Unit,
    onImportTemplatesCsv: () -> Unit,
    onExportTemplatesCsv: () -> Unit,
    onImportExercisesCsv: () -> Unit,
    onExportExercisesCsv: () -> Unit,
    onImportBodyCsv: () -> Unit,
    onExportBodyCsv: () -> Unit,
    onExportFitNotesBodyCsv: () -> Unit = onExportBodyCsv,
    onImportConfigCsv: () -> Unit,
    onExportConfigCsv: () -> Unit,
    onImportFitNotesSqlite: () -> Unit,
    onExportRawDb: () -> Unit,
    onSetBarbellWeightKg: (Double) -> Unit,
    onSetSleepTargetHours: (Double) -> Unit,
    onSetThemePaletteId: (String) -> Unit = {},
    onSetWebhookConfig: (String?, String?) -> Unit,
    modifier: Modifier = Modifier,
) {
    var showWebhookDialog by remember { mutableStateOf(false) }
    var showCustomBarDialog by remember { mutableStateOf(false) }
    var showCustomSleepTargetDialog by remember { mutableStateOf(false) }
    var expandCsvDatasets by remember { mutableStateOf(false) }
    var formatGuideTab by remember { mutableStateOf<CsvFormatTab?>(null) }

    val barWeight = persistedSyncState?.barbellWeightKg ?: 20.0
    val sleepTarget = persistedSyncState?.sleepTargetHours ?: 7.5
    val activePaletteId = RepsPaletteId.fromId(persistedSyncState?.themePaletteId)
    val webhookUrl = persistedSyncState?.webhookUrl ?: WebhookClient.DEFAULT_ENDPOINT_URL
    val webhookToken = persistedSyncState?.webhookToken ?: WebhookClient.DEFAULT_TOKEN
    val barPresets = listOf(20.0, 15.0, 10.0)
    val isCustomBar = barPresets.none { abs(barWeight - it) < 0.01 }
    val sleepPresets = listOf(7.0, 7.5, 8.0)
    val isCustomSleep = sleepPresets.none { abs(sleepTarget - it) < 0.05 }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(RepsColors.Canvas),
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
                text = "Data & Settings",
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
            // Daily-use Configuration placed first so settings sit immediately above the fold
            FlatCard {
                Text(
                    text = "Settings",
                    style = MaterialTheme.typography.titleMedium,
                    color = RepsColors.TextPrimary,
                )
                Spacer(modifier = Modifier.height(10.dp))

                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Appearance", style = MaterialTheme.typography.titleSmall, color = RepsColors.TextPrimary)
                    RepsPaletteId.entries.chunked(2).forEach { pair ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            pair.forEach { paletteId ->
                                val palette = RepsPalettes.forId(paletteId)
                                val selected = paletteId == activePaletteId
                                Row(
                                    modifier = Modifier
                                        .weight(1f)
                                        .heightIn(min = 44.dp)
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(if (selected) RepsColors.SurfaceRaised else RepsColors.Canvas)
                                        .border(
                                            width = if (selected) 1.5.dp else 1.dp,
                                            color = if (selected) RepsColors.Accent else RepsColors.Border,
                                            shape = RoundedCornerShape(8.dp),
                                        )
                                        .clickable { onSetThemePaletteId(paletteId.id) }
                                        .padding(horizontal = 10.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .size(width = 20.dp, height = 16.dp)
                                            .clip(RoundedCornerShape(4.dp))
                                            .border(1.dp, RepsColors.BorderStrong, RoundedCornerShape(4.dp)),
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .weight(1f)
                                                .fillMaxSize()
                                                .background(palette.canvas),
                                        )
                                        Box(
                                            modifier = Modifier
                                                .weight(1f)
                                                .fillMaxSize()
                                                .background(palette.accent),
                                        )
                                    }
                                    Text(
                                        text = paletteId.label,
                                        style = MaterialTheme.typography.labelMedium.copy(
                                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                                        ),
                                        color = if (selected) RepsColors.TextPrimary else RepsColors.TextSecondary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))
                HorizontalDivider(color = RepsColors.Border, thickness = 1.dp)
                Spacer(modifier = Modifier.height(12.dp))

                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Barbell Weight", style = MaterialTheme.typography.titleSmall, color = RepsColors.TextPrimary)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        barPresets.forEach { kg ->
                            FlatFilterChip(
                                label = "${formatKgCompact(kg)} kg",
                                selected = abs(barWeight - kg) < 0.01,
                                onClick = { onSetBarbellWeightKg(kg) },
                                modifier = Modifier.weight(1f),
                                horizontalPadding = 4.dp,
                            )
                        }
                        FlatFilterChip(
                            label = if (isCustomBar) "${formatKgCompact(barWeight)} kg" else "Custom",
                            selected = isCustomBar,
                            onClick = { showCustomBarDialog = true },
                            modifier = Modifier.weight(1f),
                            horizontalPadding = 4.dp,
                        )
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))
                HorizontalDivider(color = RepsColors.Border, thickness = 1.dp)
                Spacer(modifier = Modifier.height(12.dp))

                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Sleep Target", style = MaterialTheme.typography.titleSmall, color = RepsColors.TextPrimary)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        sleepPresets.forEach { hrs ->
                            FlatFilterChip(
                                label = String.format(Locale.US, "%.1f h", hrs),
                                selected = abs(sleepTarget - hrs) < 0.05,
                                onClick = { onSetSleepTargetHours(hrs) },
                                modifier = Modifier.weight(1f),
                                horizontalPadding = 4.dp,
                            )
                        }
                        FlatFilterChip(
                            label = if (isCustomSleep) String.format(Locale.US, "%.1f h", sleepTarget) else "Custom",
                            selected = isCustomSleep,
                            onClick = { showCustomSleepTargetDialog = true },
                            modifier = Modifier.weight(1f),
                            horizontalPadding = 4.dp,
                        )
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))
                HorizontalDivider(color = RepsColors.Border, thickness = 1.dp)
                Spacer(modifier = Modifier.height(10.dp))

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { showWebhookDialog = true }
                        .padding(vertical = 2.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Sync Webhook", style = MaterialTheme.typography.titleSmall, color = RepsColors.TextPrimary)
                        val webhookStatus = when {
                            webhookUrl.isBlank() -> "Not configured"
                            webhookUrl == WebhookClient.DEFAULT_ENDPOINT_URL &&
                                webhookToken == WebhookClient.DEFAULT_TOKEN -> "Configured (default)"
                            else -> "Custom endpoint configured"
                        }
                        Text(
                            text = webhookStatus,
                            style = MaterialTheme.typography.bodySmall,
                            color = RepsColors.TextMuted,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Text("Edit", style = MaterialTheme.typography.labelLarge, color = RepsColors.Accent)
                }
            }

            // Backup & Restore — safe Export primary, mutating Import/Restore secondary with explicit merge copy
            FlatCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "Backup & Restore",
                        style = MaterialTheme.typography.titleMedium,
                        color = RepsColors.TextPrimary,
                    )
                    TextButton(
                        onClick = { formatGuideTab = CsvFormatTab.TEMPLATES },
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                    ) {
                        Icon(
                            imageVector = RepsIcons.HelpOutline,
                            contentDescription = null,
                            tint = RepsColors.Accent,
                            modifier = Modifier.size(16.dp),
                        )
                        Spacer(modifier = Modifier.size(4.dp))
                        Text("CSV Format Guide", color = RepsColors.Accent, fontWeight = FontWeight.Medium)
                    }
                }
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "One ZIP with all datasets. Workouts & body merge; matching template names update.",
                    style = MaterialTheme.typography.bodySmall,
                    color = RepsColors.TextMuted,
                )
                Spacer(modifier = Modifier.height(10.dp))
                OutlinedButton(
                    onClick = onExportAllCsvZip,
                    shape = RoundedCornerShape(8.dp),
                    border = BorderStroke(1.dp, RepsColors.Accent.copy(alpha = 0.75f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(46.dp),
                ) {
                    Text("Export All (.zip)", color = RepsColors.Accent, fontWeight = FontWeight.SemiBold)
                }
                Spacer(modifier = Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    OutlinedButton(
                        onClick = onImportSmartCsv,
                        enabled = !isImporting,
                        border = BorderStroke(1.dp, RepsColors.BorderStrong),
                        shape = RoundedCornerShape(8.dp),
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 44.dp),
                    ) {
                        Text(
                            text = if (isImporting) "Importing..." else "Import Any CSV",
                            color = RepsColors.TextPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    OutlinedButton(
                        onClick = onImportAllCsvZip,
                        enabled = !isImporting,
                        border = BorderStroke(1.dp, RepsColors.BorderStrong),
                        shape = RoundedCornerShape(8.dp),
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 44.dp),
                    ) {
                        Text(
                            text = "Restore (.zip)",
                            color = RepsColors.TextPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }

            // Individual CSV Datasets collapsed by default (progressive disclosure over 10 admin buttons)
            FlatCard(contentPadding = PaddingValues(0.dp)) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { expandCsvDatasets = !expandCsvDatasets }
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = "Individual CSV Datasets (6)",
                            style = MaterialTheme.typography.titleMedium,
                            color = RepsColors.TextPrimary,
                        )
                        Text(
                            text = "Workouts, templates, exercises, body, FitNotes body & config",
                            style = MaterialTheme.typography.bodySmall,
                            color = RepsColors.TextMuted,
                        )
                    }
                    Icon(
                        imageVector = if (expandCsvDatasets) {
                            Icons.Rounded.KeyboardArrowDown
                        } else {
                            Icons.AutoMirrored.Rounded.KeyboardArrowRight
                        },
                        contentDescription = if (expandCsvDatasets) "Collapse CSV datasets" else "Expand CSV datasets",
                        tint = RepsColors.TextSecondary,
                        modifier = Modifier.size(20.dp),
                    )
                }

                if (expandCsvDatasets) {
                    HorizontalDivider(color = RepsColors.Border, thickness = 1.dp)
                    CsvDatasetRow(
                        title = "Workouts",
                        subtitle = "FitNotes sets and notes",
                        enabled = !isImporting,
                        onImport = onImportWorkoutsCsv,
                        onExport = onExportWorkoutsCsv,
                    )
                    HorizontalDivider(color = RepsColors.Border, thickness = 1.dp)
                    CsvDatasetRow(
                        title = "Templates",
                        subtitle = "Routines and rep ranges",
                        enabled = !isImporting,
                        onImport = onImportTemplatesCsv,
                        onExport = onExportTemplatesCsv,
                    )
                    HorizontalDivider(color = RepsColors.Border, thickness = 1.dp)
                    CsvDatasetRow(
                        title = "Exercises",
                        subtitle = "Exercise list and cues",
                        enabled = !isImporting,
                        onImport = onImportExercisesCsv,
                        onExport = onExportExercisesCsv,
                    )
                    HorizontalDivider(color = RepsColors.Border, thickness = 1.dp)
                    CsvDatasetRow(
                        title = "Body & Sleep",
                        subtitle = "Weight, time, waist, and sleep",
                        enabled = !isImporting,
                        onImport = onImportBodyCsv,
                        onExport = onExportBodyCsv,
                    )
                    HorizontalDivider(color = RepsColors.Border, thickness = 1.dp)
                    CsvDatasetRow(
                        title = "FitNotes BodyTracker",
                        subtitle = "FitNotes bodyweight & waist CSV",
                        enabled = !isImporting,
                        onImport = onImportBodyCsv,
                        onExport = onExportFitNotesBodyCsv,
                    )
                    HorizontalDivider(color = RepsColors.Border, thickness = 1.dp)
                    CsvDatasetRow(
                        title = "App Settings",
                        subtitle = "Barbell, sleep goal, and sync",
                        enabled = !isImporting,
                        onImport = onImportConfigCsv,
                        onExport = onExportConfigCsv,
                    )
                }
            }

            // FitNotes Backup & Raw SQLite
            FlatCard(contentPadding = PaddingValues(0.dp)) {
                Text(
                    text = "FitNotes & Database",
                    style = MaterialTheme.typography.titleMedium,
                    color = RepsColors.TextPrimary,
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                )
                HorizontalDivider(color = RepsColors.Border, thickness = 1.dp)
                SingleActionRow(
                    title = if (isImporting) "Importing Backup..." else "Import FitNotes or Reps Backup",
                    subtitle = ".fitnotes or .db SQLite file",
                    enabled = !isImporting,
                    onClick = onImportFitNotesSqlite,
                )
                HorizontalDivider(color = RepsColors.Border, thickness = 1.dp)
                SingleActionRow(
                    title = "Export Local Database",
                    subtitle = "Full SQLite backup (.db)",
                    enabled = true,
                    onClick = onExportRawDb,
                )
            }
        }
    }

    if (formatGuideTab != null) {
        CsvFormatGuideModalSheet(
            initialTab = formatGuideTab!!,
            onDismiss = { formatGuideTab = null },
            onImportTab = { tab ->
                when (tab) {
                    CsvFormatTab.TEMPLATES -> onImportTemplatesCsv()
                    CsvFormatTab.WORKOUTS -> onImportWorkoutsCsv()
                    CsvFormatTab.EXERCISES -> onImportExercisesCsv()
                    CsvFormatTab.BODY -> onImportBodyCsv()
                    CsvFormatTab.CONFIG -> onImportConfigCsv()
                }
            },
        )
    }

    if (showCustomBarDialog) {
        CustomNumericValueDialog(
            title = "Custom Barbell Weight",
            fieldLabel = "Barbell (kg)",
            initialValueText = formatKgCompact(barWeight),
            rangeHint = "Enter between 0 and 60 kg (e.g. 18, 12.5, or 0 for sled/machine)",
            allowDecimal = true,
            validator = { it in 0.0..60.0 },
            onDismiss = { showCustomBarDialog = false },
            onConfirm = { kg ->
                onSetBarbellWeightKg(kg)
                showCustomBarDialog = false
            },
        )
    }

    if (showCustomSleepTargetDialog) {
        CustomNumericValueDialog(
            title = "Custom Sleep Target",
            fieldLabel = "Nightly Goal (hours)",
            initialValueText = String.format(Locale.US, "%.1f", sleepTarget),
            rangeHint = "Enter between 4.0 and 12.0 hours",
            allowDecimal = true,
            validator = { it in 4.0..12.0 },
            onDismiss = { showCustomSleepTargetDialog = false },
            onConfirm = { hrs ->
                onSetSleepTargetHours(hrs)
                showCustomSleepTargetDialog = false
            },
        )
    }

    if (showWebhookDialog) {
        WebhookConfigDialog(
            initialUrl = webhookUrl,
            initialToken = webhookToken,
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

    csvImportSummary?.let { summary ->
        ImportSummaryModal(
            title = "Workouts CSV Imported",
            lines = summary.toUniversalSummary().lines,
            onDismiss = onDismissCsvImportSummary,
        )
    }

    sqliteImportSummary?.let { summary ->
        ImportSummaryModal(
            title = "FitNotes Backup Imported",
            lines = listOf(
                "Sets imported: ${summary.importedSets}",
                "Duplicates skipped: ${summary.skippedDuplicateSets}",
                "Exercises created: ${summary.createdExercises}",
                "Notes & comments: ${summary.importedComments}",
                "Body entries imported: ${summary.importedBodyMetrics}",
                "Templates imported: ${summary.importedTemplates}",
                "PRs flagged: ${summary.totalPrsFlagged}",
            ),
            onDismiss = onDismissSqliteImportSummary,
        )
    }

    universalImportSummary?.let { summary ->
        ImportSummaryModal(
            title = summary.title,
            lines = summary.lines,
            onDismiss = onDismissUniversalImportSummary,
        )
    }
}

@Composable
private fun CsvDatasetRow(
    title: String,
    subtitle: String,
    enabled: Boolean,
    onImport: () -> Unit,
    onExport: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(
            modifier = Modifier
                .weight(1f)
                .padding(end = 8.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(title, style = MaterialTheme.typography.titleSmall, color = RepsColors.TextPrimary, maxLines = 1)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = RepsColors.TextMuted, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Box(
                modifier = Modifier
                    .heightIn(min = 34.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .background(RepsColors.Canvas)
                    .border(1.dp, RepsColors.BorderStrong, RoundedCornerShape(6.dp))
                    .clickable(enabled = enabled, onClick = onImport)
                    .padding(horizontal = 10.dp, vertical = 6.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = "Import",
                    style = MaterialTheme.typography.labelMedium,
                    color = if (enabled) RepsColors.TextPrimary else RepsColors.TextMuted,
                    maxLines = 1,
                )
            }
            Box(
                modifier = Modifier
                    .heightIn(min = 34.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .background(RepsColors.Canvas)
                    .border(1.dp, RepsColors.BorderStrong, RoundedCornerShape(6.dp))
                    .clickable(onClick = onExport)
                    .padding(horizontal = 10.dp, vertical = 6.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = "Export",
                    style = MaterialTheme.typography.labelMedium,
                    color = RepsColors.TextPrimary,
                    maxLines = 1,
                )
            }
        }
    }
}

@Composable
private fun SingleActionRow(
    title: String,
    subtitle: String,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                color = if (enabled) RepsColors.TextPrimary else RepsColors.TextMuted,
            )
            Text(text = subtitle, style = MaterialTheme.typography.bodySmall, color = RepsColors.TextMuted)
        }
        Icon(
            imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
            contentDescription = null,
            tint = RepsColors.TextMuted,
            modifier = Modifier.size(18.dp),
        )
    }
}

@Composable
private fun WebhookConfigDialog(
    initialUrl: String,
    initialToken: String,
    onDismiss: () -> Unit,
    onSave: (String, String) -> Unit,
    onResetDefault: () -> Unit,
) {
    var url by remember { mutableStateOf(initialUrl) }
    var token by remember { mutableStateOf(initialToken) }
    var showToken by remember { mutableStateOf(false) }
    val tokenFocus = remember { FocusRequester() }

    val parsedUrl = url.trim().toHttpUrlOrNull()
    val host = parsedUrl?.host?.lowercase(Locale.ROOT).orEmpty()
    val isIpOrLocal = host.isEmpty() ||
        host == "localhost" ||
        host.endsWith(".local") ||
        host.all { it.isDigit() || it == '.' } ||
        host.contains(':')
    val urlValid = parsedUrl != null && parsedUrl.isHttps && host.contains('.') && !isIpOrLocal
    val tokenValid = token.trim().isNotEmpty()
    val valid = urlValid && tokenValid
    val validationHint = when {
        url.isNotBlank() && !urlValid -> "Enter a public https:// domain URL (localhost and IP addresses are blocked)."
        url.isNotBlank() && !tokenValid -> "Enter the bearer token expected by your endpoint."
        else -> null
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = RepsColors.Surface,
        title = { Text("Sync Webhook") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                OutlinedTextField(
                    value = url,
                    onValueChange = { url = it },
                    label = { Text("HTTPS Endpoint URL") },
                    placeholder = { Text("https://script.google.com/macros/s/.../exec") },
                    isError = url.isNotBlank() && !urlValid,
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Uri,
                        imeAction = ImeAction.Next,
                    ),
                    keyboardActions = KeyboardActions(
                        onNext = { tokenFocus.requestFocus() },
                    ),
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = token,
                    onValueChange = { token = it },
                    label = { Text("Token") },
                    isError = url.isNotBlank() && !tokenValid,
                    singleLine = true,
                    visualTransformation = if (showToken) VisualTransformation.None else PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Password,
                        imeAction = ImeAction.Done,
                    ),
                    keyboardActions = KeyboardActions(
                        onDone = { if (valid) onSave(url.trim(), token.trim()) },
                    ),
                    trailingIcon = {
                        IconButton(onClick = { showToken = !showToken }) {
                            Icon(
                                imageVector = if (showToken) RepsIcons.VisibilityOff else RepsIcons.Visibility,
                                contentDescription = if (showToken) "Hide token" else "Show token",
                                tint = RepsColors.TextSecondary,
                            )
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .focusRequester(tokenFocus),
                )
                if (validationHint != null) {
                    Text(
                        text = validationHint,
                        style = MaterialTheme.typography.bodySmall,
                        color = RepsColors.Alert,
                    )
                }
            }
        },
        confirmButton = {
            TextButton(enabled = valid, onClick = { onSave(url.trim(), token.trim()) }) {
                Text("Save", color = if (valid) RepsColors.Accent else RepsColors.TextMuted)
            }
        },
        dismissButton = {
            Row {
                TextButton(onClick = onResetDefault) { Text("Reset", color = RepsColors.Alert) }
                TextButton(onClick = onDismiss) { Text("Cancel") }
            }
        },
    )
}

@Composable
fun ImportSummaryModal(
    title: String,
    lines: List<String>,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = RepsColors.Surface,
        title = { Text(title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                lines.forEach { line ->
                    TabularText(
                        text = line,
                        style = MaterialTheme.typography.bodyMedium,
                        color = RepsColors.TextSecondary,
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("Close", color = RepsColors.Accent)
            }
        },
    )
}
