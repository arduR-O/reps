package com.cutstepssync.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.cutstepssync.BuildConfig
import com.cutstepssync.HealthConnectStatus
import com.cutstepssync.PersistedSyncState
import com.cutstepssync.SdkAvailability
import com.cutstepssync.WebhookClient
import com.cutstepssync.data.CsvImportSummary
import com.cutstepssync.data.UniversalImportSummary
import com.cutstepssync.data.fitnotes.SqliteImportSummary
import com.cutstepssync.data.sync.WriteBackPermissionStatus
import com.cutstepssync.domain.analytics.WorkoutAnalytics
import com.cutstepssync.ui.components.CustomNumericValueDialog
import com.cutstepssync.ui.components.FlatCard
import com.cutstepssync.ui.components.RepsModalBottomSheet
import com.cutstepssync.ui.components.TabularText
import com.cutstepssync.ui.components.formatKgCompact
import com.cutstepssync.ui.theme.AmbientThemeBackdrop
import com.cutstepssync.ui.theme.CompanionCosmeticId
import com.cutstepssync.ui.theme.CompanionMood
import com.cutstepssync.ui.theme.GymCompanionBadge
import com.cutstepssync.ui.theme.GymCompanionId
import com.cutstepssync.ui.theme.RepsColors
import com.cutstepssync.ui.theme.RepsIcons
import com.cutstepssync.ui.theme.RepsPalette
import com.cutstepssync.ui.theme.RepsPaletteId
import com.cutstepssync.ui.theme.RepsPalettes
import com.cutstepssync.ui.theme.ThemeMotionLevel
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import java.util.Locale
import kotlin.math.abs

/**
 * Calm, inset-grouped Settings control room:
 * - Hero live Appearance banner -> Theme Studio (all 12 palettes + 5 companions)
 * - Training (opt-in Guided Sessions toggle + unified Barbell & Plates sheet)
 * - Sleep (Nightly Target + Fall-Asleep Offset + Auto-Sleep Usage Access / Re-scan)
 * - Sync & Integrations (Steps & Sync live status + Webhook Endpoint editor)
 * - Data (dedicated Backup & Data sub-screen)
 * - 1-tap `Classic` reset in top bar whenever any enhancement is enabled
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    persistedSyncState: PersistedSyncState?,
    hcStatus: HealthConnectStatus? = null,
    hcWriteStatus: WriteBackPermissionStatus = WriteBackPermissionStatus(false, false),
    hasUsageAccess: Boolean = false,
    onBack: () -> Unit,
    onOpenThemeStudio: () -> Unit,
    onOpenSyncHub: () -> Unit,
    onOpenBackupData: () -> Unit,
    onSetGuidedSessionsEnabled: (Boolean) -> Unit = {},
    onSetLiveWorkoutNotificationEnabled: (Boolean) -> Unit = {},
    onSetBarbellWeightKg: (Double) -> Unit,
    onSetAvailablePlatesKg: (List<Double>) -> Unit = {},
    onSetSleepTargetHours: (Double) -> Unit,
    onSelectSleepOffset: (Int) -> Unit = {},
    onEnableUsageAccess: () -> Unit = {},
    onRecalculateAutoSleep: (() -> Unit)? = null,
    onSetWebhookConfig: (String?, String?) -> Unit,
    onSetSheetWeightPullEnabled: (Boolean) -> Unit = {},
    onPullSheetBodyNow: (() -> Unit)? = null,
    onResetClassicExperience: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val haptic = LocalHapticFeedback.current
    var showBarbellPlatesSheet by remember { mutableStateOf(false) }
    var showSleepTargetDialog by remember { mutableStateOf(false) }
    var showSleepOffsetDialog by remember { mutableStateOf(false) }
    var showWebhookDialog by remember { mutableStateOf(false) }

    val barWeight = persistedSyncState?.barbellWeightKg ?: 20.0
    val availablePlates = persistedSyncState?.availablePlatesKg ?: PersistedSyncState.DEFAULT_AVAILABLE_PLATES_KG
    val sleepTarget = persistedSyncState?.sleepTargetHours ?: 7.5
    val sleepOffset = persistedSyncState?.sleepFallAsleepOffsetMinutes ?: 10
    val guidedSessions = persistedSyncState?.guidedSessionsEnabled == true
    val liveWorkoutCard = persistedSyncState?.liveWorkoutNotificationEnabled == true
    val activePaletteId = RepsPaletteId.fromId(persistedSyncState?.themePaletteId)
    val activePalette = remember(activePaletteId) {
        RepsPalettes.forId(activePaletteId)
    }
    val activeMotionLevel = ThemeMotionLevel.fromId(persistedSyncState?.themeMotionLevel)
    val activeCompanionId = GymCompanionId.fromId(persistedSyncState?.gymCompanionId)
    val activeCosmeticId = CompanionCosmeticId.fromId(persistedSyncState?.companionCosmeticId)
    val gyroParallax = persistedSyncState?.gyroParallaxEnabled == true
    val circadianSky = persistedSyncState?.circadianSkyEnabled == true
    val liveWeatherCity = persistedSyncState?.liveWeatherCity.orEmpty()
    val sheetWeightPull = persistedSyncState?.sheetWeightPullEnabled == true
    val sheetPullSummary = persistedSyncState?.lastBodyPullSummary.orEmpty()
    val webhookUrl = persistedSyncState?.webhookUrl ?: WebhookClient.DEFAULT_ENDPOINT_URL
    val webhookToken = persistedSyncState?.webhookToken ?: WebhookClient.DEFAULT_TOKEN

    val isCustomized = activePaletteId != RepsPaletteId.CARBON ||
        activeCompanionId != GymCompanionId.NONE ||
        activeCosmeticId != CompanionCosmeticId.NONE ||
        gyroParallax ||
        circadianSky ||
        liveWeatherCity.isNotBlank() ||
        (activePaletteId.isAnimated && activeMotionLevel != ThemeMotionLevel.SUBTLE) ||
        guidedSessions ||
        liveWorkoutCard

    val webhookConfigured = webhookUrl.isNotBlank()
    val anySyncError = webhookConfigured && (
        persistedSyncState?.lastSyncSucceeded == false ||
            persistedSyncState?.lastWorkoutsSyncSucceeded == false ||
            persistedSyncState?.lastBodySyncSucceeded == false
        )
    val needsHcSetup = hcStatus?.availability == SdkAvailability.UPDATE_REQUIRED ||
        (hcStatus?.availability == SdkAvailability.AVAILABLE && !hcStatus.allRequiredPermissionsGranted)
    val syncDotColor = when {
        anySyncError -> RepsColors.Alert
        needsHcSetup -> RepsColors.Accent
        hcStatus?.availability == SdkAvailability.AVAILABLE &&
            hcStatus.allRequiredPermissionsGranted &&
            (!webhookConfigured || persistedSyncState?.lastSyncSucceeded == true) -> RepsColors.Gain
        else -> RepsColors.TextMuted
    }
    val syncStatusSummary = when {
        anySyncError -> "Sync error"
        needsHcSetup -> "Permissions needed"
        hcStatus?.availability == SdkAvailability.AVAILABLE && hcStatus.allRequiredPermissionsGranted -> {
            if (persistedSyncState?.healthConnectWriteBackEnabled == true && hcWriteStatus.allGranted) {
                "Health Connect · Write-back on"
            } else {
                "Health Connect linked"
            }
        }
        webhookConfigured -> "Webhook configured"
        else -> "Local only"
    }
    val webhookSummary = when {
        webhookUrl.isBlank() -> "Off · Local only"
        webhookUrl == WebhookClient.DEFAULT_ENDPOINT_URL &&
            webhookToken == WebhookClient.DEFAULT_TOKEN -> "Default endpoint · Every 4h"
        else -> "Custom endpoint"
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(RepsColors.UtilityScreenBackground),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .padding(horizontal = 4.dp, vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.weight(1f),
            ) {
                IconButton(onClick = onBack) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = "Back",
                        tint = RepsColors.TextPrimary,
                    )
                }
                Text(
                    text = "Settings",
                    style = MaterialTheme.typography.titleLarge,
                    color = RepsColors.TextPrimary,
                )
            }
            if (isCustomized && onResetClassicExperience != null) {
                TextButton(
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onResetClassicExperience()
                    },
                ) {
                    Text(
                        text = "Classic UI",
                        style = MaterialTheme.typography.labelLarge,
                        color = RepsColors.Accent,
                    )
                }
            }
        }
        HorizontalDivider(color = RepsColors.Border, thickness = 1.dp)

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp),
        ) {
            // 1. Live Appearance Banner (disposes cleanly when scrolled off-screen on 1.25x)
            item(key = "appearance_section") {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    SettingsSectionHeader("APPEARANCE")
                    AppearanceHeroBanner(
                        palette = activePalette,
                        motionLevel = activeMotionLevel,
                        companionId = activeCompanionId,
                        onClick = onOpenThemeStudio,
                    )
                }
            }

            // 2. Training (Opt-in Guided Sessions + Barbell & Plates)
            item(key = "training_section") {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    SettingsSectionHeader("TRAINING")
                    FlatCard(contentPadding = PaddingValues(0.dp)) {
                        SettingsSwitchRow(
                            icon = RepsIcons.Layers,
                            title = "Guided Sessions",
                            subtitle = "Side-by-side exercise flow by default",
                            checked = guidedSessions,
                            onCheckedChange = { enabled ->
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onSetGuidedSessionsEnabled(enabled)
                            },
                        )
                        SettingsInsetDivider()
                        SettingsSwitchRow(
                            icon = RepsIcons.FitnessCenter,
                            title = "Lockscreen Live Card",
                            subtitle = "Active lift & 1-tap Repeat Set on lockscreen",
                            checked = liveWorkoutCard,
                            onCheckedChange = { enabled ->
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onSetLiveWorkoutNotificationEnabled(enabled)
                            },
                        )
                        SettingsInsetDivider()
                        SettingsLinkRow(
                            icon = RepsIcons.Tune,
                            title = "Barbell & Plates",
                            subtitle = "${availablePlates.size} plate sizes for plate helper",
                            trailingValue = "${formatKgCompact(barWeight)} kg",
                            onClick = { showBarbellPlatesSheet = true },
                        )
                    }
                }
            }

            // 3. Sleep (Unified Target + Fall-Asleep Offset + Auto-Sleep)
            item(key = "sleep_section") {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    SettingsSectionHeader("SLEEP")
                    FlatCard(contentPadding = PaddingValues(0.dp)) {
                        SettingsLinkRow(
                            icon = RepsIcons.Bedtime,
                            title = "Nightly Target",
                            trailingValue = String.format(Locale.US, "%.1f h", sleepTarget),
                            onClick = { showSleepTargetDialog = true },
                        )
                        SettingsInsetDivider()
                        SettingsLinkRow(
                            icon = RepsIcons.History,
                            title = "Fall-Asleep Offset",
                            subtitle = "Subtracted from auto-detected sleep",
                            trailingValue = "$sleepOffset min",
                            onClick = { showSleepOffsetDialog = true },
                        )
                        SettingsInsetDivider()
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 58.dp)
                                .clickable {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    if (!hasUsageAccess) {
                                        onEnableUsageAccess()
                                    } else {
                                        onRecalculateAutoSleep?.invoke()
                                    }
                                }
                                .padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            SettingsIconBadge(icon = RepsIcons.Bedtime)
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(2.dp),
                            ) {
                                Text(
                                    text = "Auto-Sleep Detection",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = RepsColors.TextPrimary,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    text = if (hasUsageAccess) "Active · Usage Access linked" else "Needs Usage Access permission",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = RepsColors.TextMuted,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            if (hasUsageAccess && onRecalculateAutoSleep != null) {
                                Box(
                                    modifier = Modifier
                                        .heightIn(min = 38.dp)
                                        .clip(RoundedCornerShape(7.dp))
                                        .background(RepsColors.SurfaceRaised)
                                        .border(1.dp, RepsColors.BorderStrong, RoundedCornerShape(7.dp))
                                        .padding(horizontal = 10.dp, vertical = 7.dp),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Text(
                                        text = "Re-scan 7d",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = RepsColors.Accent,
                                        maxLines = 1,
                                    )
                                }
                            } else if (!hasUsageAccess) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                                ) {
                                    Text(
                                        text = "Enable",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = RepsColors.Accent,
                                    )
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                                        contentDescription = null,
                                        tint = RepsColors.TextMuted,
                                        modifier = Modifier.size(16.dp),
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // 4. Sync & Integrations
            item(key = "sync_section") {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    SettingsSectionHeader("SYNC & INTEGRATIONS")
                    FlatCard(contentPadding = PaddingValues(0.dp)) {
                        SettingsLinkRow(
                            icon = RepsIcons.CloudSync,
                            title = "Steps & Sync",
                            subtitle = syncStatusSummary,
                            statusDotColor = syncDotColor,
                            onClick = onOpenSyncHub,
                        )
                        SettingsInsetDivider()
                        SettingsLinkRow(
                            icon = RepsIcons.SwapHoriz,
                            title = "Webhook Endpoint",
                            subtitle = webhookSummary,
                            onClick = { showWebhookDialog = true },
                        )
                        SettingsInsetDivider()
                        SettingsSwitchRow(
                            icon = RepsIcons.CloudSync,
                            title = "Pull Weight & Macros from Sheet",
                            subtitle = if (sheetWeightPull && sheetPullSummary.isNotBlank()) {
                                sheetPullSummary
                            } else {
                                "Sheet owns weight/kcal · Reps owns workouts & sleep"
                            },
                            checked = sheetWeightPull,
                            onCheckedChange = onSetSheetWeightPullEnabled,
                        )
                        if (sheetWeightPull && webhookUrl.isNotBlank() && onPullSheetBodyNow != null) {
                            SettingsInsetDivider()
                            SettingsLinkRow(
                                icon = RepsIcons.SwapHoriz,
                                title = "Pull from Sheet Now",
                                subtitle = "Fetch last 60 days of weight, kcal & protein",
                                onClick = onPullSheetBodyNow,
                            )
                        }
                    }
                }
            }

            // 5. Data & Backups (pushes dedicated Backup & Data screen)
            item(key = "data_section") {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    SettingsSectionHeader("DATA")
                    FlatCard(contentPadding = PaddingValues(0.dp)) {
                        SettingsLinkRow(
                            icon = RepsIcons.Archive,
                            title = "Backup & Data",
                            subtitle = "ZIP backup, CSV import/export, FitNotes SQLite",
                            onClick = onOpenBackupData,
                        )
                    }
                }
            }

            // Quiet local-first footer
            item(key = "settings_footer") {
                Text(
                    text = "Reps ${BuildConfig.VERSION_NAME} · Local-first, on-device storage",
                    style = MaterialTheme.typography.labelSmall,
                    color = RepsColors.TextMuted,
                    textAlign = TextAlign.Center,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 2.dp, bottom = 18.dp),
                )
            }
        }
    }

    if (showBarbellPlatesSheet) {
        BarbellPlatesModalSheet(
            barbellWeightKg = barWeight,
            availablePlatesKg = availablePlates,
            onSetBarbellWeightKg = onSetBarbellWeightKg,
            onSetAvailablePlatesKg = onSetAvailablePlatesKg,
            onDismiss = { showBarbellPlatesSheet = false },
        )
    }

    if (showSleepTargetDialog) {
        SleepTargetPickerDialog(
            currentHours = sleepTarget,
            onSelect = { hrs ->
                onSetSleepTargetHours(hrs)
                showSleepTargetDialog = false
            },
            onDismiss = { showSleepTargetDialog = false },
        )
    }

    if (showSleepOffsetDialog) {
        SleepOffsetPickerDialog(
            currentMinutes = sleepOffset,
            onSelect = { mins ->
                onSelectSleepOffset(mins)
                showSleepOffsetDialog = false
            },
            onDismiss = { showSleepOffsetDialog = false },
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
}

@Composable
private fun SettingsSectionHeader(title: String) {
    Text(
        text = title,
        style = MaterialTheme.typography.labelSmall.copy(
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold,
            letterSpacing = 0.75.sp,
        ),
        color = RepsColors.TextMuted,
        modifier = Modifier.padding(start = 6.dp),
    )
}

@Composable
private fun SettingsIconBadge(icon: ImageVector) {
    Box(
        modifier = Modifier
            .size(30.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(RepsColors.SurfaceRaised)
            .border(1.dp, RepsColors.Border, RoundedCornerShape(8.dp)),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = RepsColors.TextSecondary,
            modifier = Modifier.size(16.dp),
        )
    }
}

@Composable
private fun SettingsInsetDivider() {
    HorizontalDivider(
        color = RepsColors.Border,
        thickness = 1.dp,
        modifier = Modifier.padding(start = 56.dp),
    )
}

@Composable
private fun SettingsLinkRow(
    icon: ImageVector,
    title: String,
    subtitle: String? = null,
    trailingValue: String? = null,
    statusDotColor: Color? = null,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        SettingsIconBadge(icon = icon)
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                color = RepsColors.TextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (subtitle != null) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = RepsColors.TextMuted,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            if (statusDotColor != null) {
                Box(
                    modifier = Modifier
                        .size(7.dp)
                        .clip(CircleShape)
                        .background(statusDotColor),
                )
            }
            if (trailingValue != null) {
                TabularText(
                    text = trailingValue,
                    style = MaterialTheme.typography.labelLarge,
                    color = RepsColors.TextSecondary,
                )
            }
            Icon(
                imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                contentDescription = null,
                tint = RepsColors.TextMuted,
                modifier = Modifier.size(18.dp),
            )
        }
    }
}

@Composable
private fun SettingsSwitchRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 58.dp)
            .clickable { onCheckedChange(!checked) }
            .padding(horizontal = 14.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        SettingsIconBadge(icon = icon)
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                color = RepsColors.TextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = RepsColors.TextMuted,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = RepsColors.OnAccent,
                checkedTrackColor = RepsColors.Accent,
                uncheckedThumbColor = RepsColors.TextSecondary,
                uncheckedTrackColor = RepsColors.InputSurface,
                uncheckedBorderColor = RepsColors.BorderStrong,
            ),
        )
    }
}

@Composable
private fun AppearanceHeroBanner(
    palette: RepsPalette,
    motionLevel: ThemeMotionLevel,
    companionId: GymCompanionId,
    onClick: () -> Unit,
) {
    val shape = RoundedCornerShape(12.dp)
    val metaLabel = buildString {
        append(palette.id.label)
        if (palette.id.isAnimated) {
            append(" · ${motionLevel.label}")
        }
        if (companionId != GymCompanionId.NONE) {
            append(" · ${companionId.label}")
        } else {
            append(" · ${RepsPaletteId.CURATED_ENTRIES.size} themes")
        }
    }
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 78.dp)
            .clip(shape)
            .background(palette.canvas)
            .border(1.dp, palette.borderStrong, shape)
            .clickable(onClick = onClick),
    ) {
        AmbientThemeBackdrop(
            palette = palette,
            motionLevel = motionLevel,
            previewMode = true,
            modifier = Modifier.matchParentSize(),
        )
        Box(
            modifier = Modifier
                .matchParentSize()
                .background(
                    Brush.horizontalGradient(
                        colors = listOf(
                            palette.surface.copy(alpha = if (palette.isLight) 0.90f else 0.88f),
                            palette.surface.copy(alpha = if (palette.isLight) 0.72f else 0.60f),
                            palette.surface.copy(alpha = 0.22f),
                        ),
                    ),
                ),
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .clip(RoundedCornerShape(9.dp))
                    .background(palette.accentSubtle)
                    .border(1.dp, palette.accent.copy(alpha = 0.45f), RoundedCornerShape(9.dp)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = RepsIcons.Palette,
                    contentDescription = null,
                    tint = palette.accent,
                    modifier = Modifier.size(18.dp),
                )
            }
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(3.dp),
            ) {
                Text(
                    text = "Themes & Companions",
                    style = MaterialTheme.typography.titleMedium,
                    color = palette.textPrimary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                        Box(modifier = Modifier.size(6.5.dp).clip(CircleShape).background(palette.accent))
                        Box(modifier = Modifier.size(6.5.dp).clip(CircleShape).background(palette.prAccent))
                        Box(modifier = Modifier.size(6.5.dp).clip(CircleShape).background(palette.gain))
                    }
                    Text(
                        text = metaLabel,
                        style = MaterialTheme.typography.bodySmall,
                        color = palette.textSecondary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            if (companionId != GymCompanionId.NONE) {
                GymCompanionBadge(
                    companionId = companionId,
                    mood = CompanionMood.IDLE,
                    width = 44.dp,
                    height = 44.dp,
                    animate = false,
                    onTap = onClick,
                )
            }
            Icon(
                imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                contentDescription = "Open Themes & Companions",
                tint = palette.textSecondary,
                modifier = Modifier.size(18.dp),
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun BarbellPlatesModalSheet(
    barbellWeightKg: Double,
    availablePlatesKg: List<Double>,
    onSetBarbellWeightKg: (Double) -> Unit,
    onSetAvailablePlatesKg: (List<Double>) -> Unit,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val haptic = LocalHapticFeedback.current
    var showCustomBarDialog by remember { mutableStateOf(false) }

    val barPresets = listOf(20.0, 15.0, 10.0)
    val isCustomBar = barPresets.none { abs(barbellWeightKg - it) < 0.01 }
    val allStandardPlates = PersistedSyncState.DEFAULT_AVAILABLE_PLATES_KG
    val exampleBreakdown = remember(barbellWeightKg, availablePlatesKg) {
        WorkoutAnalytics.calculatePlates(100.0, barbellWeightKg, availablePlatesKg)
    }

    RepsModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Text(
                text = "Barbell & Plates",
                style = MaterialTheme.typography.titleLarge,
                color = RepsColors.TextPrimary,
            )

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Barbell Weight (kg)",
                    style = MaterialTheme.typography.titleSmall,
                    color = RepsColors.TextPrimary,
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    barPresets.forEach { kg ->
                        FlatFilterChip(
                            label = formatKgCompact(kg),
                            selected = abs(barbellWeightKg - kg) < 0.01,
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onSetBarbellWeightKg(kg)
                            },
                            modifier = Modifier.weight(1f),
                            horizontalPadding = 4.dp,
                        )
                    }
                    FlatFilterChip(
                        label = if (isCustomBar) formatKgCompact(barbellWeightKg) else "Custom",
                        selected = isCustomBar,
                        onClick = { showCustomBarDialog = true },
                        modifier = Modifier.weight(1f),
                        horizontalPadding = 4.dp,
                    )
                }
                Text(
                    text = "Use 0 kg for plate-loaded machines or sleds.",
                    style = MaterialTheme.typography.bodySmall,
                    color = RepsColors.TextMuted,
                )
            }

            HorizontalDivider(color = RepsColors.Border, thickness = 1.dp)

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Available Plates (kg)",
                    style = MaterialTheme.typography.titleSmall,
                    color = RepsColors.TextPrimary,
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    allStandardPlates.forEach { plate ->
                        val enabled = availablePlatesKg.any { abs(it - plate) < 0.01 }
                        FlatFilterChip(
                            label = "${formatKgCompact(plate)} kg",
                            selected = enabled,
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                val updated = if (enabled) {
                                    if (availablePlatesKg.size > 1) {
                                        availablePlatesKg.filterNot { abs(it - plate) < 0.01 }
                                    } else {
                                        availablePlatesKg
                                    }
                                } else {
                                    (availablePlatesKg + plate).distinct().sortedDescending()
                                }
                                onSetAvailablePlatesKg(updated)
                            },
                        )
                    }
                }
                val perSideText = if (exampleBreakdown.platesPerSide.isEmpty()) {
                    "empty bar"
                } else {
                    exampleBreakdown.platesPerSide.joinToString(" + ") { formatKgCompact(it) } + " kg / side"
                }
                TabularText(
                    text = "Example · 100 kg = ${formatKgCompact(barbellWeightKg)} kg bar + $perSideText",
                    style = MaterialTheme.typography.bodySmall,
                    color = RepsColors.TextSecondary,
                )
            }

            Button(
                onClick = onDismiss,
                shape = RoundedCornerShape(8.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = RepsColors.Accent,
                    contentColor = RepsColors.OnAccent,
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(46.dp),
            ) {
                Text("Done", fontWeight = FontWeight.Bold)
            }
        }
    }

    if (showCustomBarDialog) {
        CustomNumericValueDialog(
            title = "Custom Barbell Weight",
            fieldLabel = "Barbell (kg)",
            initialValueText = formatKgCompact(barbellWeightKg),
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
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SleepTargetPickerDialog(
    currentHours: Double,
    onSelect: (Double) -> Unit,
    onDismiss: () -> Unit,
) {
    var showCustom by remember { mutableStateOf(false) }
    val presets = listOf(7.0, 7.5, 8.0)
    val isCustom = presets.none { abs(currentHours - it) < 0.05 }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = RepsColors.Surface,
        title = { Text("Nightly Sleep Target") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "Used for the target reference line and nightly status dots.",
                    style = MaterialTheme.typography.bodySmall,
                    color = RepsColors.TextSecondary,
                )
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    presets.forEach { hrs ->
                        FlatFilterChip(
                            label = String.format(Locale.US, "%.1f h", hrs),
                            selected = abs(currentHours - hrs) < 0.05,
                            onClick = { onSelect(hrs) },
                        )
                    }
                    FlatFilterChip(
                        label = if (isCustom) String.format(Locale.US, "%.1f h", currentHours) else "Custom",
                        selected = isCustom,
                        onClick = { showCustom = true },
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Close", color = RepsColors.TextSecondary) }
        },
    )

    if (showCustom) {
        CustomNumericValueDialog(
            title = "Custom Sleep Target",
            fieldLabel = "Nightly Goal (hours)",
            initialValueText = String.format(Locale.US, "%.1f", currentHours),
            rangeHint = "Enter between 4.0 and 12.0 hours",
            allowDecimal = true,
            validator = { it in 4.0..12.0 },
            onDismiss = { showCustom = false },
            onConfirm = { hrs ->
                showCustom = false
                onSelect(hrs)
            },
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SleepOffsetPickerDialog(
    currentMinutes: Int,
    onSelect: (Int) -> Unit,
    onDismiss: () -> Unit,
) {
    var showCustom by remember { mutableStateOf(false) }
    val presets = listOf(0, 10, 15)
    val isCustom = currentMinutes !in presets

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = RepsColors.Surface,
        title = { Text("Fall-Asleep Offset") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "Added to screen-off time (subtracted from duration) for automatic sleep detection.",
                    style = MaterialTheme.typography.bodySmall,
                    color = RepsColors.TextSecondary,
                )
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    presets.forEach { mins ->
                        FlatFilterChip(
                            label = "$mins min",
                            selected = currentMinutes == mins,
                            onClick = { onSelect(mins) },
                        )
                    }
                    FlatFilterChip(
                        label = if (isCustom) "$currentMinutes min" else "Custom",
                        selected = isCustom,
                        onClick = { showCustom = true },
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Close", color = RepsColors.TextSecondary) }
        },
    )

    if (showCustom) {
        CustomNumericValueDialog(
            title = "Custom Fall-Asleep Offset",
            fieldLabel = "Offset (minutes)",
            initialValueText = currentMinutes.toString(),
            rangeHint = "Enter between 0 and 60 minutes",
            allowDecimal = false,
            validator = { it in 0.0..60.0 },
            onDismiss = { showCustom = false },
            onConfirm = { mins ->
                showCustom = false
                onSelect(mins.toInt())
            },
        )
    }
}

/**
 * Dedicated Backup & Data sub-screen (pushed from Settings -> Backup & Data) keeping ZIP/CSV/SQLite
 * tools focused and cleanly separated from daily preferences.
 */
@Composable
fun BackupDataScreen(
    isImporting: Boolean,
    csvImportSummary: CsvImportSummary? = null,
    sqliteImportSummary: SqliteImportSummary? = null,
    universalImportSummary: UniversalImportSummary? = null,
    onBack: () -> Unit,
    onDismissCsvImportSummary: () -> Unit = {},
    onDismissSqliteImportSummary: () -> Unit = {},
    onDismissUniversalImportSummary: () -> Unit = {},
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
    modifier: Modifier = Modifier,
) {
    var expandCsvDatasets by remember { mutableStateOf(false) }
    var formatGuideTab by remember { mutableStateOf<CsvFormatTab?>(null) }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(RepsColors.UtilityScreenBackground),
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
                text = "Backup & Data",
                style = MaterialTheme.typography.titleLarge,
                color = RepsColors.TextPrimary,
            )
        }
        HorizontalDivider(color = RepsColors.Border, thickness = 1.dp)

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 12.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp),
        ) {
            // 1. Full ZIP Backup & Restore
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                SettingsSectionHeader("FULL BACKUP")
                FlatCard {
                    Text(
                        text = "One ZIP containing all workouts, templates, exercises, body metrics, sleep, and settings. Restores merge workouts & body; matching template names update.",
                        style = MaterialTheme.typography.bodySmall,
                        color = RepsColors.TextSecondary,
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    Button(
                        onClick = onExportAllCsvZip,
                        shape = RoundedCornerShape(8.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = RepsColors.Accent,
                            contentColor = RepsColors.OnAccent,
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(46.dp),
                    ) {
                        Text("Export Backup (.zip)", fontWeight = FontWeight.Bold)
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    OutlinedButton(
                        onClick = onImportAllCsvZip,
                        enabled = !isImporting,
                        border = BorderStroke(1.dp, RepsColors.BorderStrong),
                        shape = RoundedCornerShape(8.dp),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 44.dp),
                    ) {
                        Text(
                            text = if (isImporting) "Importing..." else "Restore from Backup (.zip)",
                            color = RepsColors.TextPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }

            // 2. Import & Database (FitNotes, smart CSV, raw SQLite, Format Guide)
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                SettingsSectionHeader("IMPORT & DATABASE")
                FlatCard(contentPadding = PaddingValues(0.dp)) {
                    SingleActionRow(
                        title = "Import Any CSV",
                        subtitle = "Auto-detects FitNotes workouts, templates, body & settings",
                        enabled = !isImporting,
                        onClick = onImportSmartCsv,
                    )
                    HorizontalDivider(color = RepsColors.Border, thickness = 1.dp)
                    SingleActionRow(
                        title = "Import FitNotes or Reps Backup",
                        subtitle = ".fitnotes or .db SQLite file",
                        enabled = !isImporting,
                        onClick = onImportFitNotesSqlite,
                    )
                    HorizontalDivider(color = RepsColors.Border, thickness = 1.dp)
                    SingleActionRow(
                        title = "Export Local Database",
                        subtitle = "Full SQLite database (.db)",
                        enabled = true,
                        onClick = onExportRawDb,
                    )
                    HorizontalDivider(color = RepsColors.Border, thickness = 1.dp)
                    SingleActionRow(
                        title = "CSV Format Guide",
                        subtitle = "Column headers & sample rows for all imports",
                        enabled = true,
                        onClick = { formatGuideTab = CsvFormatTab.TEMPLATES },
                    )
                }
            }

            // 3. Individual CSV Files (collapsed by default)
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                SettingsSectionHeader("ADVANCED")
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
                                text = "Individual CSV Files (6)",
                                style = MaterialTheme.typography.titleSmall,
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
                            subtitle = "FitNotes bodyweight & waist format",
                            enabled = !isImporting,
                            onImport = null,
                            onExport = onExportFitNotesBodyCsv,
                        )
                        HorizontalDivider(color = RepsColors.Border, thickness = 1.dp)
                        CsvDatasetRow(
                            title = "App Settings",
                            subtitle = "Barbell, plates, sleep, theme & sync",
                            enabled = !isImporting,
                            onImport = onImportConfigCsv,
                            onExport = onExportConfigCsv,
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(16.dp))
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
    onImport: (() -> Unit)?,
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
            if (onImport != null) {
                Box(
                    modifier = Modifier
                        .heightIn(min = 38.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(RepsColors.Canvas)
                        .border(1.dp, RepsColors.BorderStrong, RoundedCornerShape(6.dp))
                        .clickable(enabled = enabled, onClick = onImport)
                        .padding(horizontal = 10.dp, vertical = 7.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = "Import",
                        style = MaterialTheme.typography.labelMedium,
                        color = if (enabled) RepsColors.TextPrimary else RepsColors.TextMuted,
                        maxLines = 1,
                    )
                }
            }
            Box(
                modifier = Modifier
                    .heightIn(min = 38.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .background(RepsColors.Canvas)
                    .border(1.dp, RepsColors.BorderStrong, RoundedCornerShape(6.dp))
                    .clickable(onClick = onExport)
                    .padding(horizontal = 10.dp, vertical = 7.dp),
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
            .heightIn(min = 56.dp)
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 11.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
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
internal fun WebhookConfigDialog(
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
    val isClearingToLocalOnly = url.isBlank() && token.isBlank()
    val valid = isClearingToLocalOnly || (urlValid && tokenValid)
    val validationHint = when {
        url.isNotBlank() && !urlValid -> "Enter a public https:// domain URL (localhost and IP addresses are blocked)."
        url.isNotBlank() && !tokenValid -> "Enter the bearer token expected by your endpoint."
        url.isBlank() && token.isNotBlank() -> "Clear the token too, or tap Local Only to disable cloud sync."
        else -> null
    }
    val hasDefaultEndpoint = WebhookClient.DEFAULT_ENDPOINT_URL.isNotBlank()
    val differsFromDefault = hasDefaultEndpoint && (
        url.trim() != WebhookClient.DEFAULT_ENDPOINT_URL ||
            token.trim() != WebhookClient.DEFAULT_TOKEN
        )

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = RepsColors.Surface,
        title = { Text("Webhook Endpoint") },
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
                } else {
                    Text(
                        text = when {
                            initialUrl.isNotBlank() || url.isNotBlank() ->
                                "Clear both fields or tap Local Only to disable cloud sync."
                            differsFromDefault ->
                                "Cloud sync is off. Enter a webhook URL above or tap Default to restore sync."
                            else ->
                                "Cloud sync is off. Enter an Apps Script webhook URL above to enable sync."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = RepsColors.TextMuted,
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
            @OptIn(ExperimentalLayoutApi::class)
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(2.dp),
                verticalArrangement = Arrangement.spacedBy(0.dp),
            ) {
                if (initialUrl.isNotBlank() || url.isNotBlank()) {
                    TextButton(onClick = { onSave("", "") }) {
                        Text("Local Only", color = RepsColors.Alert)
                    }
                }
                if (differsFromDefault) {
                    TextButton(onClick = onResetDefault) {
                        Text("Default", color = RepsColors.Accent)
                    }
                }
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
