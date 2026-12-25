package app.reps.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.health.connect.client.PermissionController
import app.reps.BuildConfig
import app.reps.data.AppConfigSnapshot
import app.reps.data.AppThemeMode
import app.reps.data.db.DailyStepsCacheEntity
import app.reps.data.db.SyncStreamStatusEntity
import app.reps.data.health.HealthConnectAvailability
import app.reps.data.health.HealthConnectGateway
import app.reps.data.sync.AppsScriptTemplate
import app.reps.domain.csv.CsvFormatKind
import app.reps.domain.csv.CsvSchemas
import app.reps.domain.model.SyncRunState
import app.reps.domain.model.SyncStream
import app.reps.ui.components.FullScreenModal
import app.reps.ui.components.HairlineCard
import app.reps.ui.components.SectionHeadingRow
import app.reps.ui.components.StatusBadge
import app.reps.ui.theme.RepsIcons
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter

private val TIMESTAMP_FMT: DateTimeFormatter = DateTimeFormatter.ofPattern("d MMM HH:mm:ss")

/**
 * Render the Sync, Health Connect, FitNotes Migration, and Backup screen.
 *
 * Manages Google Apps Script webhook credentials, per-stream status inspection,
 * Health Connect permissions, SQLite/CSV/ZIP portability, and theme selection.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SyncAndBackupScreen(
    today: LocalDate,
    config: AppConfigSnapshot,
    syncStatuses: List<SyncStreamStatusEntity>,
    recentSteps: List<DailyStepsCacheEntity>,
    healthConnectAvailability: HealthConnectAvailability,
    healthConnectReadStepsGranted: Boolean,
    isBusy: Boolean,
    onBack: () -> Unit,
    onRefreshPermissions: () -> Unit,
    onSaveWebhookConfig: (String, String) -> Unit,
    onToggleWriteExercise: (Boolean) -> Unit,
    onToggleWriteWeight: (Boolean) -> Unit,
    onSaveAndSyncAll: (String, String) -> Unit,
    onSaveAndSyncStream: (SyncStream, String, String) -> Unit,
    onImportFitNotesSqlite: (android.net.Uri) -> Unit,
    onImportCsvUri: (android.net.Uri, CsvFormatKind?) -> Unit,
    onExportCsvUri: (CsvFormatKind, android.net.Uri) -> Unit,
    onExportZipUri: (android.net.Uri) -> Unit,
    onRestoreZipUri: (android.net.Uri) -> Unit,
    onExportRawDbUri: (android.net.Uri) -> Unit,
    onSelectTheme: (AppThemeMode) -> Unit,
    onShowToast: (String) -> Unit,
) {
    val context = LocalContext.current
    var urlInput by rememberSaveable(config.webhookUrl) { mutableStateOf(config.webhookUrl) }
    var tokenInput by rememberSaveable(config.webhookToken) { mutableStateOf(config.webhookToken) }
    var showTokenPlain by rememberSaveable { mutableStateOf(false) }

    var inspectedStreamName by rememberSaveable { mutableStateOf<String?>(null) }
    var showCsvGuide by rememberSaveable { mutableStateOf(false) }
    var pendingCsvExportKindName by rememberSaveable { mutableStateOf<String?>(null) }

    val fitNotesDbLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri != null) onImportFitNotesSqlite(uri)
    }

    val importAnyCsvLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri != null) onImportCsvUri(uri, null)
    }

    val exportCsvLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/csv"),
    ) { uri ->
        val kind = pendingCsvExportKindName?.let { name ->
            runCatching { CsvFormatKind.valueOf(name) }.getOrNull()
        }
        if (uri != null && kind != null) {
            onExportCsvUri(kind, uri)
        }
        pendingCsvExportKindName = null
    }

    val exportZipLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/zip"),
    ) { uri ->
        if (uri != null) onExportZipUri(uri)
    }

    val restoreZipLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri != null) onRestoreZipUri(uri)
    }

    val exportRawDbLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/octet-stream"),
    ) { uri ->
        if (uri != null) onExportRawDbUri(uri)
    }

    val hcStepsPermissionLauncher = rememberLauncherForActivityResult(
        contract = PermissionController.createRequestPermissionResultContract(),
    ) { _ ->
        onRefreshPermissions()
    }

    val hcWriteExerciseLauncher = rememberLauncherForActivityResult(
        contract = PermissionController.createRequestPermissionResultContract(),
    ) { granted ->
        val ok = HealthConnectGateway.WRITE_EXERCISE_PERMISSION in granted
        onToggleWriteExercise(ok)
        onRefreshPermissions()
    }

    val hcWriteWeightLauncher = rememberLauncherForActivityResult(
        contract = PermissionController.createRequestPermissionResultContract(),
    ) { granted ->
        val ok = HealthConnectGateway.WRITE_WEIGHT_PERMISSION in granted
        onToggleWriteWeight(ok)
        onRefreshPermissions()
    }

    val statusByStream = remember(syncStatuses) { syncStatuses.associateBy { it.stream } }
    val inspectedStatus = inspectedStreamName?.let { statusByStream[it] }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 52.dp)
                .padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onBack) {
                Icon(RepsIcons.ChevronLeft, contentDescription = "Back")
            }
            Text(
                text = "Sync, Health Connect & Backup",
                style = MaterialTheme.typography.titleLarge,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }

        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(14.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            item {
                HairlineCard {
                    SectionHeadingRow(title = "Google Apps Script Webhook Sync")
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = "4-hour periodic WorkManager sync pulls LLM-logged weights from your Common Sheet and pushes Health Connect steps, workouts CSV, and sleep.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(10.dp))

                    OutlinedTextField(
                        value = urlInput,
                        onValueChange = { urlInput = it },
                        label = { Text("Webhook URL (/exec)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(
                        value = tokenInput,
                        onValueChange = { tokenInput = it },
                        label = { Text("Webhook Secret Token") },
                        singleLine = true,
                        visualTransformation = if (showTokenPlain) VisualTransformation.None else PasswordVisualTransformation(),
                        trailingIcon = {
                            TextButton(onClick = { showTokenPlain = !showTokenPlain }) {
                                Text(if (showTokenPlain) "Hide" else "Show")
                            }
                        },
                        modifier = Modifier.fillMaxWidth(),
                    )

                    Spacer(Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = { onSaveWebhookConfig(urlInput, tokenInput) },
                            modifier = Modifier.weight(1f),
                        ) {
                            Text("Save Endpoint")
                        }
                        if (config.hasBuildDefaultWebhook) {
                            OutlinedButton(
                                onClick = {
                                    urlInput = BuildConfig.DEFAULT_WEBHOOK_URL
                                    tokenInput = BuildConfig.DEFAULT_WEBHOOK_TOKEN
                                    onSaveWebhookConfig(urlInput, tokenInput)
                                },
                            ) {
                                Text("Reset Default")
                            }
                        }
                    }

                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            enabled = !isBusy && urlInput.isNotBlank(),
                            onClick = { onSaveAndSyncAll(urlInput, tokenInput) },
                            modifier = Modifier.weight(1f),
                        ) {
                            Icon(RepsIcons.Sync, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Sync All Now")
                        }
                        OutlinedButton(
                            onClick = {
                                copyToClipboard(context, "Reps Apps Script Code.gs", AppsScriptTemplate.CODE_GS)
                                onShowToast("Copied Apps Script (Code.gs) to clipboard")
                            },
                        ) {
                            Icon(RepsIcons.Copy, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Copy Code.gs")
                        }
                    }

                    Spacer(Modifier.height(12.dp))
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    Spacer(Modifier.height(10.dp))
                    Text(
                        text = "Per-Stream Status (tap stream name to inspect raw HTTP response)",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(8.dp))

                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        SyncStream.entries.forEach { stream ->
                            val row = statusByStream[stream.name]
                            val stateEnum = runCatching { SyncRunState.valueOf(row?.state ?: "IDLE") }
                                .getOrDefault(SyncRunState.IDLE)
                            Surface(
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(8.dp),
                                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(10.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Column(
                                        modifier = Modifier
                                            .weight(1f)
                                            .clickable(enabled = row != null) {
                                                inspectedStreamName = stream.name
                                            }
                                            .padding(vertical = 2.dp),
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        ) {
                                            Text(stream.title, style = MaterialTheme.typography.titleSmall)
                                            StatusBadge(
                                                text = when (stateEnum) {
                                                    SyncRunState.SUCCESS -> "Synced"
                                                    SyncRunState.FAILED -> "Failed"
                                                    SyncRunState.SYNCING -> "Syncing..."
                                                    SyncRunState.IDLE -> "Idle"
                                                },
                                                containerColor = when (stateEnum) {
                                                    SyncRunState.SUCCESS -> MaterialTheme.colorScheme.tertiaryContainer
                                                    SyncRunState.FAILED -> MaterialTheme.colorScheme.errorContainer
                                                    else -> MaterialTheme.colorScheme.surfaceVariant
                                                },
                                                contentColor = when (stateEnum) {
                                                    SyncRunState.SUCCESS -> MaterialTheme.colorScheme.onTertiaryContainer
                                                    SyncRunState.FAILED -> MaterialTheme.colorScheme.onErrorContainer
                                                    else -> MaterialTheme.colorScheme.onSurfaceVariant
                                                },
                                            )
                                        }
                                        if (row != null && row.lastAttemptEpochMs > 0L) {
                                            val ts = Instant.ofEpochMilli(row.lastAttemptEpochMs)
                                                .atZone(ZoneId.systemDefault())
                                                .format(TIMESTAMP_FMT)
                                            val codeStr = if (row.httpCode > 0) "HTTP ${row.httpCode} · " else ""
                                            Text(
                                                text = "$codeStr$ts" +
                                                    if (row.errorMessage.isNotBlank()) " · ${row.errorMessage}" else "",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = if (stateEnum == SyncRunState.FAILED) {
                                                    MaterialTheme.colorScheme.error
                                                } else {
                                                    MaterialTheme.colorScheme.onSurfaceVariant
                                                },
                                            )
                                        }
                                    }
                                    TextButton(
                                        enabled = !isBusy && urlInput.isNotBlank(),
                                        onClick = { onSaveAndSyncStream(stream, urlInput, tokenInput) },
                                    ) {
                                        Text("Run")
                                    }
                                }
                            }
                        }
                    }
                }
            }

            item {
                HairlineCard {
                    SectionHeadingRow(title = "Android Health Connect")
                    Spacer(Modifier.height(6.dp))

                    val todayStr = today.toString()
                    val yesterdayStr = today.minusDays(1).toString()
                    val todaySteps = recentSteps.firstOrNull { it.date == todayStr }?.steps
                    val yesterdaySteps = recentSteps.firstOrNull { it.date == yesterdayStr }?.steps

                    when (healthConnectAvailability) {
                        HealthConnectAvailability.UNAVAILABLE -> {
                            Text(
                                text = "Health Connect is not installed or unavailable on this device.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        HealthConnectAvailability.UPDATE_REQUIRED -> {
                            Text(
                                text = "Health Connect provider update required on this device.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.error,
                            )
                        }
                        HealthConnectAvailability.AVAILABLE -> {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = if (healthConnectReadStepsGranted) {
                                            "Steps Permission Granted"
                                        } else {
                                            "Read Yesterday & Today Steps"
                                        },
                                        style = MaterialTheme.typography.titleSmall,
                                    )
                                    Text(
                                        text = "Today: ${todaySteps ?: "—"} steps · Yesterday: ${yesterdaySteps ?: "—"} steps",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                if (!healthConnectReadStepsGranted) {
                                    Button(
                                        onClick = {
                                            runCatching {
                                                hcStepsPermissionLauncher.launch(HealthConnectGateway.STEP_READ_PERMISSIONS)
                                            }.onFailure {
                                                onShowToast("Unable to open Health Connect permissions")
                                            }
                                        },
                                    ) {
                                        Text("Grant Steps")
                                    }
                                }
                            }

                            Spacer(Modifier.height(10.dp))
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                            Spacer(Modifier.height(8.dp))

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("Write Workouts on Finish", style = MaterialTheme.typography.titleSmall)
                                    Text(
                                        text = "Requests WRITE_EXERCISE only when toggled on; writes ExerciseSessionRecord.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                Switch(
                                    checked = config.healthConnectWriteExercise,
                                    onCheckedChange = { wantEnabled ->
                                        if (wantEnabled) {
                                            runCatching {
                                                hcWriteExerciseLauncher.launch(
                                                    setOf(HealthConnectGateway.WRITE_EXERCISE_PERMISSION),
                                                )
                                            }.onFailure {
                                                onShowToast("Could not request WRITE_EXERCISE")
                                            }
                                        } else {
                                            onToggleWriteExercise(false)
                                        }
                                    },
                                )
                            }

                            Spacer(Modifier.height(8.dp))

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("Write Weight Updates", style = MaterialTheme.typography.titleSmall)
                                    Text(
                                        text = "Requests WRITE_WEIGHT only when toggled on; mirrors synced/saved WeightRecord.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                Switch(
                                    checked = config.healthConnectWriteWeight,
                                    onCheckedChange = { wantEnabled ->
                                        if (wantEnabled) {
                                            runCatching {
                                                hcWriteWeightLauncher.launch(
                                                    setOf(HealthConnectGateway.WRITE_WEIGHT_PERMISSION),
                                                )
                                            }.onFailure {
                                                onShowToast("Could not request WRITE_WEIGHT")
                                            }
                                        } else {
                                            onToggleWriteWeight(false)
                                        }
                                    },
                                )
                            }
                        }
                    }
                }
            }

            item {
                HairlineCard {
                    SectionHeadingRow(
                        title = "Data & FitNotes Migration",
                        trailing = {
                            TextButton(onClick = { showCsvGuide = true }) {
                                Text("CSV Guide")
                            }
                        },
                    )
                    Spacer(Modifier.height(6.dp))

                    Button(
                        enabled = !isBusy,
                        onClick = { fitNotesDbLauncher.launch(arrayOf("*/*")) },
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Icon(RepsIcons.Upload, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Import .fitnotes SQLite Backup")
                    }

                    Spacer(Modifier.height(8.dp))
                    OutlinedButton(
                        enabled = !isBusy,
                        onClick = { importAnyCsvLauncher.launch(arrayOf("text/*", "*/*")) },
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Icon(RepsIcons.Upload, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Import Any CSV (Smart Auto-Detect)")
                    }

                    Spacer(Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            enabled = !isBusy,
                            onClick = { exportZipLauncher.launch("Reps_FullBackup_$today.zip") },
                            modifier = Modifier.weight(1f),
                        ) {
                            Text("Export Full ZIP")
                        }
                        OutlinedButton(
                            enabled = !isBusy,
                            onClick = { restoreZipLauncher.launch(arrayOf("application/zip", "*/*")) },
                            modifier = Modifier.weight(1f),
                        ) {
                            Text("Restore ZIP")
                        }
                    }

                    Spacer(Modifier.height(8.dp))
                    OutlinedButton(
                        enabled = !isBusy,
                        onClick = { exportRawDbLauncher.launch("reps_$today.db") },
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Icon(RepsIcons.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Export Raw SQLite (.db)")
                    }

                    Spacer(Modifier.height(12.dp))
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = "Export Individual CSV Datasets",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(6.dp))

                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        CsvFormatKind.entries.forEach { kind ->
                            OutlinedButton(
                                enabled = !isBusy,
                                onClick = {
                                    pendingCsvExportKindName = kind.name
                                    exportCsvLauncher.launch(kind.fileName)
                                },
                            ) {
                                Text(kind.displayName.removeSuffix(" CSV"))
                            }
                        }
                    }
                }
            }

            item {
                HairlineCard {
                    SectionHeadingRow(title = "Appearance")
                    Spacer(Modifier.height(8.dp))
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        AppThemeMode.entries.forEach { mode ->
                            FilterChip(
                                selected = config.themeMode == mode,
                                onClick = { onSelectTheme(mode) },
                                label = { Text(mode.label) },
                            )
                        }
                    }
                }
            }
        }
    }

    inspectedStatus?.let { st ->
        AlertDialog(
            onDismissRequest = { inspectedStreamName = null },
            title = { Text("${st.stream} · Response") },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = "State: ${st.state} · HTTP ${st.httpCode}",
                        style = MaterialTheme.typography.labelLarge,
                    )
                    if (st.errorMessage.isNotBlank()) {
                        Text(
                            text = st.errorMessage,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error,
                        )
                    }
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        shape = RoundedCornerShape(8.dp),
                    ) {
                        Text(
                            text = st.rawResponse.ifBlank { "(no response captured yet)" },
                            style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(10.dp),
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    copyToClipboard(context, "Webhook Response", st.rawResponse)
                    onShowToast("Copied raw response")
                    inspectedStreamName = null
                }) {
                    Text("Copy Body")
                }
            },
            dismissButton = {
                TextButton(onClick = { inspectedStreamName = null }) { Text("Close") }
            },
        )
    }

    if (showCsvGuide) {
        CsvFormatGuideModal(
            onCopySample = { label, sample ->
                copyToClipboard(context, label, sample)
                onShowToast("Copied $label sample CSV")
            },
            onDismiss = { showCsvGuide = false },
        )
    }
}

/** Render the interactive CSV Format Guide with 1-tap copyable sample payloads. */
@Composable
fun CsvFormatGuideModal(
    onCopySample: (String, String) -> Unit,
    onDismiss: () -> Unit,
) {
    val entries = remember { CsvSchemas.formatGuideEntries() }

    FullScreenModal(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier.fillMaxSize(),
        ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    IconButton(onClick = onDismiss) {
                        Icon(RepsIcons.Close, contentDescription = "Close CSV format guide")
                    }
                    Text("CSV Format Guide", style = MaterialTheme.typography.titleLarge)
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                LazyColumn(
                    modifier = Modifier.weight(1f),
                    contentPadding = PaddingValues(14.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    items(entries, key = { it.kind.name }) { entry ->
                        HairlineCard {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = entry.kind.displayName,
                                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                    modifier = Modifier.weight(1f),
                                )
                                OutlinedButton(
                                    onClick = { onCopySample(entry.kind.displayName, entry.sampleCsv) },
                                ) {
                                    Icon(RepsIcons.Copy, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Copy Sample")
                                }
                            }
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = entry.summary,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Spacer(Modifier.height(8.dp))
                            Surface(
                                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                shape = RoundedCornerShape(8.dp),
                            ) {
                                Text(
                                    text = entry.sampleCsv,
                                    style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(10.dp),
                                )
                            }
                        }
                    }
                }
            }
        }
}

private fun copyToClipboard(context: Context, label: String, text: String) {
    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return
    clipboard.setPrimaryClip(ClipData.newPlainText(label, text))
}
