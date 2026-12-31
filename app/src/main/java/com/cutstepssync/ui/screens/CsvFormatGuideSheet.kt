package com.cutstepssync.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.cutstepssync.ui.components.RepsModalBottomSheet
import com.cutstepssync.ui.theme.RepsColors
import com.cutstepssync.ui.theme.RepsIcons

enum class CsvFormatTab(
    val label: String,
    val requiredColumns: String,
    val optionalColumns: String,
    val formatNotes: List<String>,
    val sampleCsv: String,
) {
    TEMPLATES(
        label = "Templates",
        requiredColumns = "Template, Exercise",
        optionalColumns = "Category, Exercise Type, Sort Order, Target Sets, Target Reps, Accent Color, Last Used Date, Superset Group",
        formatNotes = listOf(
            "Target Reps accepts a range like 8-12 or a single number like 10.",
            "Exercise Type: WEIGHT_REPS, BODYWEIGHT_REPS, TIME, or DISTANCE_TIME (defaults to WEIGHT_REPS).",
            "Missing exercises are created automatically.",
        ),
        sampleCsv = """
Template,Exercise,Category,Target Sets,Target Reps
Upper A,Incline DB Press,Chest,4,8-10
Upper A,Lat Pulldown,Back,3,10-12
Upper A,Skullcrusher,Triceps,3,10-12
Legs,Smith Squat,Legs,3,6-8
Legs,Romanian Deadlift,Legs,3,8-10
        """.trimIndent(),
    ),
    WORKOUTS(
        label = "Workouts",
        requiredColumns = "Date, Exercise (plus Weight/Reps or Distance/Time)",
        optionalColumns = "Category, Weight Unit, Distance Unit, Comment",
        formatNotes = listOf(
            "Uses the standard 10-column FitNotes CSV schema (or minimal Date,Exercise,Weight,Reps).",
            "Date: YYYY-MM-DD. Weight Unit: kgs or lbs (lbs auto-converts to kg).",
            "Time: H:MM:SS or MM:SS. Duplicates are skipped on re-import.",
        ),
        sampleCsv = """
Date,Exercise,Category,Weight,Weight Unit,Reps,Distance,Distance Unit,Time,Comment
2026-12-22,Flat Dumbbell Bench Press,Chest,20.0,kgs,8,,,,"Controlled eccentric"
2026-12-22,Lat Pulldown,Back,40.0,kgs,12,,,,""
2026-12-23,Running (Treadmill),Cardio,,,,3.0,km,0:18:00,"Easy pace"
        """.trimIndent(),
    ),
    EXERCISES(
        label = "Exercises",
        requiredColumns = "Exercise, Category (or Type / Notes)",
        optionalColumns = "Type, Notes, Archived",
        formatNotes = listOf(
            "Type: WEIGHT_REPS, BODYWEIGHT_REPS, TIME, or DISTANCE_TIME.",
            "Include at least Category, Type, or Notes so Smart Import auto-detects Exercises.",
            "Archived: true or false. Matching names update existing exercises without deleting sets.",
        ),
        sampleCsv = """
Exercise,Category,Type,Notes,Archived
Smith Squat,Legs,WEIGHT_REPS,"Pin 3, feet slightly forward",false
Push ups,Chest,BODYWEIGHT_REPS,"Full lockout",false
Running (Treadmill),Cardio,DISTANCE_TIME,"",false
        """.trimIndent(),
    ),
    BODY(
        label = "Body & Sleep",
        requiredColumns = "Date (plus Weight/Waist/Sleep, OR FitNotes Measurement + Value)",
        optionalColumns = "Weight Time, Waist (cm), Sleep (h), Sleep Start, Sleep End, Sleep Source, Notes, Calories (kcal), Protein (g)",
        formatNotes = listOf(
            "Supports both Reps wide CSV and FitNotes BodyTracker CSV (Date,Time,Measurement,Value,Unit,Comment).",
            "Weight Time & Sleep Start/End: 24h HH:mm (or HH:mm:ss). On multi-weigh-in FitNotes days, earliest morning wins.",
        ),
        sampleCsv = """
Date,Weight (kg),Weight Time,Waist (cm),Sleep (h),Sleep Start,Sleep End,Sleep Source,Notes
2026-12-22,76.4,07:45,82.3,7.5,23:35,07:05,MANUAL,"Morning fasted"
2026-12-23,76.2,07:50,82.2,7.4,23:40,07:05,AUTO,""
        """.trimIndent(),
    ),
    CONFIG(
        label = "Settings",
        requiredColumns = "Key, Value",
        optionalColumns = "Description",
        formatNotes = listOf(
            "Core keys: barbell_weight_kg, available_plates_kg, sleep_target_hours, sleep_fall_asleep_offset_min, hc_write_back_enabled, guided_sessions_enabled, sheet_weight_pull_enabled, live_workout_notification_enabled, webhook_url, webhook_token.",
            "Theme & companion keys: theme_palette (12 curated themes), theme_motion (off/subtle/vivid), gym_companion, companion_cosmetic, gyro_parallax_enabled, circadian_sky_enabled, live_weather_city.",
            "Webhook URL must be public HTTPS (localhost and raw IPs are rejected).",
        ),
        sampleCsv = """
Key,Value,Description
barbell_weight_kg,18.0,Gym barbell weight
available_plates_kg,"25,20,15,10,5,2.5,1.25",Enabled plate denominations
sleep_target_hours,7.5,Nightly sleep goal
sleep_fall_asleep_offset_min,10,Minutes subtracted from screen-off block
theme_palette,carbon,App color palette
hc_write_back_enabled,false,Write sessions and weight to Health Connect
        """.trimIndent(),
    ),
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CsvFormatGuideModalSheet(
    initialTab: CsvFormatTab = CsvFormatTab.TEMPLATES,
    importableTabs: Set<CsvFormatTab> = CsvFormatTab.entries.toSet(),
    onDismiss: () -> Unit,
    onImportTab: ((CsvFormatTab) -> Unit)? = null,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    RepsModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
    ) {
        CsvFormatGuideSheetContent(
            initialTab = initialTab,
            importableTabs = importableTabs,
            onDismiss = onDismiss,
            onImportTab = onImportTab,
        )
    }
}

@Composable
fun CsvFormatGuideSheetContent(
    initialTab: CsvFormatTab = CsvFormatTab.TEMPLATES,
    importableTabs: Set<CsvFormatTab> = CsvFormatTab.entries.toSet(),
    onDismiss: () -> Unit = {},
    onImportTab: ((CsvFormatTab) -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    var activeTab by remember(initialTab) { mutableStateOf(initialTab) }
    var copiedTab by remember { mutableStateOf<CsvFormatTab?>(null) }
    val clipboard = LocalClipboardManager.current
    val haptic = LocalHapticFeedback.current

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
                text = "CSV Format Guide",
                style = MaterialTheme.typography.headlineSmall,
                color = RepsColors.TextPrimary,
            )
            IconButton(onClick = onDismiss) {
                Icon(
                    imageVector = Icons.Rounded.Close,
                    contentDescription = "Close format guide",
                    tint = RepsColors.TextSecondary,
                )
            }
        }

        LazyRow(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            contentPadding = PaddingValues(end = 12.dp),
            modifier = Modifier.fillMaxWidth(),
        ) {
            items(CsvFormatTab.entries, key = { it.name }) { tab ->
                FlatFilterChip(
                    label = tab.label,
                    selected = tab == activeTab,
                    horizontalPadding = 10.dp,
                    onClick = {
                        activeTab = tab
                        copiedTab = null
                    },
                )
            }
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f, fill = false)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(8.dp))
                    .background(RepsColors.Canvas)
                    .border(1.dp, RepsColors.Border, RoundedCornerShape(8.dp))
                    .padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text(
                    text = "Required Columns",
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = RepsColors.Accent,
                )
                Text(
                    text = activeTab.requiredColumns,
                    style = MaterialTheme.typography.bodySmall,
                    color = RepsColors.TextPrimary,
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = "Optional Columns",
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = RepsColors.TextSecondary,
                )
                Text(
                    text = activeTab.optionalColumns,
                    style = MaterialTheme.typography.bodySmall,
                    color = RepsColors.TextMuted,
                )
                HorizontalDivider(color = RepsColors.Border, thickness = 1.dp)
                activeTab.formatNotes.forEach { note ->
                    Text(
                        text = "• $note",
                        style = MaterialTheme.typography.bodySmall,
                        color = RepsColors.TextSecondary,
                    )
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                val sampleScrollState = rememberScrollState()
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "Sample ${activeTab.label} CSV",
                        style = MaterialTheme.typography.titleSmall,
                        color = RepsColors.TextPrimary,
                    )
                    if (sampleScrollState.maxValue > 0) {
                        Text(
                            text = "Scroll →",
                            style = MaterialTheme.typography.labelSmall,
                            color = RepsColors.TextMuted,
                        )
                    }
                }
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .background(RepsColors.Canvas)
                        .border(1.dp, RepsColors.BorderStrong, RoundedCornerShape(8.dp)),
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(sampleScrollState)
                            .padding(horizontal = 12.dp, vertical = 12.dp),
                    ) {
                        Text(
                            text = activeTab.sampleCsv,
                            style = MaterialTheme.typography.bodySmall.copy(
                                fontFamily = FontFamily.Monospace,
                                fontSize = 11.5.sp,
                                lineHeight = 17.sp,
                            ),
                            color = RepsColors.TextPrimary,
                        )
                    }
                }
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            val isCopied = copiedTab == activeTab
            val canImportHere = onImportTab != null && activeTab in importableTabs
            OutlinedButton(
                onClick = {
                    clipboard.setText(AnnotatedString(activeTab.sampleCsv))
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    copiedTab = activeTab
                },
                shape = RoundedCornerShape(8.dp),
                border = BorderStroke(1.dp, if (isCopied) RepsColors.Gain else RepsColors.BorderStrong),
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 48.dp),
            ) {
                Icon(
                    imageVector = if (isCopied) Icons.Rounded.Check else RepsIcons.ContentCopy,
                    contentDescription = null,
                    tint = if (isCopied) RepsColors.Gain else RepsColors.TextPrimary,
                    modifier = Modifier.size(16.dp),
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = if (isCopied) "Sample Copied" else "Copy Sample CSV",
                    color = if (isCopied) RepsColors.Gain else RepsColors.TextPrimary,
                    fontWeight = FontWeight.Medium,
                )
            }
            if (canImportHere) {
                Button(
                    onClick = {
                        onDismiss()
                        onImportTab!!(activeTab)
                    },
                    shape = RoundedCornerShape(8.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = RepsColors.Accent,
                        contentColor = RepsColors.OnAccent,
                    ),
                    contentPadding = PaddingValues(horizontal = 18.dp),
                    modifier = Modifier.heightIn(min = 48.dp),
                ) {
                    Text("Import", fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}
