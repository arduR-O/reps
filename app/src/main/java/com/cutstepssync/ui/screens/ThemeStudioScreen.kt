package com.cutstepssync.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.cutstepssync.ui.components.FlatCard
import com.cutstepssync.ui.components.FlatPrTag
import com.cutstepssync.ui.components.RepsSegmentedControl
import com.cutstepssync.ui.components.TabularText
import com.cutstepssync.ui.theme.AmbientThemeBackdrop
import com.cutstepssync.ui.theme.CircadianClock
import com.cutstepssync.ui.theme.CircadianPhase
import com.cutstepssync.ui.theme.WeatherAtmosphere
import com.cutstepssync.ui.theme.CompanionCosmeticId
import com.cutstepssync.ui.theme.CompanionEventKind
import com.cutstepssync.ui.theme.CompanionExerciseStyle
import com.cutstepssync.ui.theme.CompanionMilestoneStatus
import com.cutstepssync.ui.theme.CompanionMood
import com.cutstepssync.ui.theme.GymCompanionBadge
import com.cutstepssync.ui.theme.GymCompanionId
import com.cutstepssync.ui.theme.LocalCompanionDirector
import com.cutstepssync.ui.theme.LocalWorldEventState
import com.cutstepssync.ui.theme.RepsColors
import com.cutstepssync.ui.theme.RepsHaptics
import com.cutstepssync.ui.theme.RepsPalette
import com.cutstepssync.ui.theme.RepsPaletteId
import com.cutstepssync.ui.theme.RepsPalettes
import com.cutstepssync.ui.theme.RepsThemeCategory
import com.cutstepssync.ui.theme.ThemeMotionLevel
import kotlinx.coroutines.delay

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ThemeStudioScreen(
    activePaletteId: RepsPaletteId,
    activeMotionLevel: ThemeMotionLevel,
    activeCompanionId: GymCompanionId,
    onSelectPalette: (RepsPaletteId) -> Unit,
    onSelectMotionLevel: (ThemeMotionLevel) -> Unit,
    onSelectCompanion: (GymCompanionId) -> Unit,
    activeCosmeticId: CompanionCosmeticId = CompanionCosmeticId.NONE,
    milestoneStatus: CompanionMilestoneStatus? = null,
    onSelectCosmetic: (CompanionCosmeticId) -> Unit = {},
    gyroParallaxEnabled: Boolean = false,
    onToggleGyroParallax: (Boolean) -> Unit = {},
    circadianSkyEnabled: Boolean = false,
    onToggleCircadianSky: (Boolean) -> Unit = {},
    liveWeatherCity: String = "",
    cachedWeatherAtmosphere: WeatherAtmosphere = WeatherAtmosphere.CLEAR,
    cachedWeatherTempC: Float? = null,
    onSaveWeatherCity: (String) -> Unit = {},
    onResetAppearance: (() -> Unit)? = null,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val worldEvents = LocalWorldEventState.current
    val director = LocalCompanionDirector.current
    val activePalette = remember(activePaletteId) {
        RepsPalettes.forId(activePaletteId)
    }
    var selectedCategory by rememberSaveable { mutableStateOf(RepsThemeCategory.ALL) }
    var previewMood by remember { mutableStateOf(CompanionMood.IDLE) }
    var previewExerciseStyle by remember { mutableStateOf(CompanionExerciseStyle.BENCH) }
    var previewTriggerNonce by remember { mutableIntStateOf(0) }
    var previewWalkNonce by remember { mutableIntStateOf(0) }
    var isPreviewWalking by remember { mutableStateOf(false) }
    var previewCircadianOverride by remember { mutableStateOf<CircadianPhase?>(null) }
    var weatherCityDraft by remember(liveWeatherCity) { mutableStateOf(liveWeatherCity) }
    var lastSelectedCompanion by rememberSaveable {
        mutableStateOf(
            if (activeCompanionId != GymCompanionId.NONE) activeCompanionId.id else GymCompanionId.IRON_CAT.id,
        )
    }
    LaunchedEffect(activeCompanionId) {
        if (activeCompanionId != GymCompanionId.NONE) {
            lastSelectedCompanion = activeCompanionId.id
        }
    }

    // Apply live or previewed circadian state immediately onto the Theme Studio preview stage!
    androidx.compose.runtime.DisposableEffect(previewCircadianOverride, circadianSkyEnabled) {
        val overridePhase = previewCircadianOverride
        if (overridePhase != null) {
            val st = CircadianClock.previewFor(overridePhase)
            worldEvents.circadianWarmth = st.warmthFactor
            worldEvents.circadianNight = st.nightDepth
        } else if (circadianSkyEnabled) {
            val st = CircadianClock.compute()
            worldEvents.circadianWarmth = st.warmthFactor
            worldEvents.circadianNight = st.nightDepth
        } else {
            worldEvents.circadianWarmth = 0f
            worldEvents.circadianNight = 0f
        }
        onDispose {
            if (circadianSkyEnabled) {
                val st = CircadianClock.compute()
                worldEvents.circadianWarmth = st.warmthFactor
                worldEvents.circadianNight = st.nightDepth
            } else {
                worldEvents.circadianWarmth = 0f
                worldEvents.circadianNight = 0f
            }
        }
    }

    LaunchedEffect(previewTriggerNonce) {
        if (previewTriggerNonce > 0) {
            delay(1800L)
            previewMood = CompanionMood.IDLE
        }
    }

    LaunchedEffect(previewWalkNonce) {
        if (previewWalkNonce > 0) {
            isPreviewWalking = true
            delay(1700L)
            isPreviewWalking = false
        }
    }

    val filteredThemePairs = remember(selectedCategory) {
        RepsPaletteId.CURATED_ENTRIES
            .filter { it.matchesCategory(selectedCategory) }
            .chunked(2)
    }

    val selectableCompanions = remember {
        GymCompanionId.entries.filter { it != GymCompanionId.NONE }
    }

    val isAnimatedActive = activePaletteId.isAnimated

    val isCustomized = activePaletteId != RepsPaletteId.CARBON ||
        activeCompanionId != GymCompanionId.NONE ||
        activeCosmeticId != CompanionCosmeticId.NONE ||
        gyroParallaxEnabled ||
        circadianSkyEnabled ||
        liveWeatherCity.isNotBlank() ||
        (isAnimatedActive && activeMotionLevel != ThemeMotionLevel.SUBTLE)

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
                    text = "Themes & Companions",
                    style = MaterialTheme.typography.titleLarge,
                    color = RepsColors.TextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (isCustomized) {
                TextButton(
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        if (onResetAppearance != null) {
                            onResetAppearance()
                        } else {
                            onSelectPalette(RepsPaletteId.CARBON)
                            onSelectCompanion(GymCompanionId.NONE)
                            onSelectCosmetic(CompanionCosmeticId.NONE)
                            onSelectMotionLevel(ThemeMotionLevel.SUBTLE)
                            onToggleGyroParallax(false)
                            onToggleCircadianSky(false)
                            onSaveWeatherCity("")
                        }
                    },
                ) {
                    Text(
                        text = "Reset",
                        style = MaterialTheme.typography.labelLarge,
                        color = RepsColors.Accent,
                    )
                }
            }
        }
        HorizontalDivider(color = RepsColors.Border, thickness = 1.dp)

        // LazyColumn disposes offscreen preview & swatches cleanly (zero offscreen clocks)
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item(key = "live_preview") {
                LiveThemePreviewCard(
                    palette = activePalette,
                    motionLevel = activeMotionLevel,
                    companionId = activeCompanionId,
                    cosmeticId = activeCosmeticId,
                    mood = previewMood,
                    exerciseStyle = previewExerciseStyle,
                    forceWalkingPreview = isPreviewWalking,
                    showReactiveButtons = isAnimatedActive || activeCompanionId != GymCompanionId.NONE,
                    onStageTap = { frac ->
                        worldEvents.triggerTouchRipple(frac)
                    },
                    onTestWalk = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        previewMood = CompanionMood.IDLE
                        previewWalkNonce++
                    },
                    onTestSet = {
                        RepsHaptics.performSetSaved(context)
                        val styles = CompanionExerciseStyle.entries
                        previewExerciseStyle = styles[(previewExerciseStyle.ordinal + 1) % styles.size]
                        previewMood = CompanionMood.LOGGED_SET
                        director.emit(CompanionEventKind.SET_LOGGED, exerciseStyle = previewExerciseStyle, worldEvents = worldEvents)
                        previewTriggerNonce++
                    },
                    onTestPr = {
                        RepsHaptics.performPrCelebration(context)
                        previewMood = CompanionMood.PR_CELEBRATION
                        director.emit(CompanionEventKind.PR_HIT, worldEvents = worldEvents)
                        previewTriggerNonce++
                    },
                )
            }

            // 5-up Pixel Companion Strip + Earned Milestone Gear
            item(key = "companion_strip") {
                FlatCard(contentPadding = PaddingValues(12.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(2.dp),
                        ) {
                            Text(
                                text = "Gym Companion",
                                style = MaterialTheme.typography.titleSmall,
                                color = RepsColors.TextPrimary,
                            )
                            Text(
                                text = activeCompanionId.tagline,
                                style = MaterialTheme.typography.labelSmall,
                                color = RepsColors.TextSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        val isCompanionOn = activeCompanionId != GymCompanionId.NONE
                        Switch(
                            checked = isCompanionOn,
                            onCheckedChange = { enabled ->
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                if (enabled) {
                                    val restored = GymCompanionId.fromId(lastSelectedCompanion)
                                        .takeIf { it != GymCompanionId.NONE }
                                        ?: GymCompanionId.IRON_CAT
                                    onSelectCompanion(restored)
                                } else {
                                    onSelectCompanion(GymCompanionId.NONE)
                                }
                            },
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = RepsColors.OnAccent,
                                checkedTrackColor = RepsColors.Accent,
                                uncheckedThumbColor = RepsColors.TextMuted,
                                uncheckedTrackColor = RepsColors.Canvas,
                                uncheckedBorderColor = RepsColors.BorderStrong,
                            ),
                        )
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        selectableCompanions.forEach { comp ->
                            val selected = comp == activeCompanionId
                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(if (selected) RepsColors.SurfaceRaised else RepsColors.Canvas.copy(alpha = 0.72f))
                                    .border(
                                        width = if (selected) 1.5.dp else 1.dp,
                                        color = if (selected) RepsColors.Accent else RepsColors.Border,
                                        shape = RoundedCornerShape(10.dp),
                                    )
                                    .clickable {
                                        RepsHaptics.performPetTap(context)
                                        onSelectCompanion(comp)
                                    }
                                    .padding(horizontal = 3.dp, vertical = 7.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                GymCompanionBadge(
                                    companionId = comp,
                                    mood = CompanionMood.IDLE,
                                    width = 42.dp,
                                    height = 42.dp,
                                    animate = false,
                                    showThemeAccessory = false,
                                    clickable = false,
                                    registerAsInlineAnchor = false,
                                    cosmeticId = CompanionCosmeticId.NONE,
                                )
                                Text(
                                    text = comp.shortLabel,
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                                    ),
                                    color = if (selected) RepsColors.Accent else RepsColors.TextPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }

                    // Retroactive Milestone Gear strip (only shown when a companion is active)
                    if (activeCompanionId != GymCompanionId.NONE) {
                        Spacer(modifier = Modifier.height(10.dp))
                        HorizontalDivider(color = RepsColors.Border, thickness = 1.dp)
                        Spacer(modifier = Modifier.height(8.dp))
                        val unlockedSet = milestoneStatus?.unlocked ?: setOf(CompanionCosmeticId.NONE)
                        val totalUnlockable = CompanionCosmeticId.entries.count { it != CompanionCosmeticId.NONE }
                        val unlockedCount = unlockedSet.count { it != CompanionCosmeticId.NONE }
                        val gearHeaderSummary = if (activeCosmeticId != CompanionCosmeticId.NONE) {
                            milestoneStatus?.progressLabel(activeCosmeticId) ?: "$unlockedCount of $totalUnlockable unlocked"
                        } else if (unlockedCount == totalUnlockable) {
                            "All $totalUnlockable unlocked ✓"
                        } else {
                            "$unlockedCount of $totalUnlockable unlocked"
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = "Milestone Gear",
                                style = MaterialTheme.typography.labelMedium,
                                color = RepsColors.TextPrimary,
                            )
                            Text(
                                text = gearHeaderSummary,
                                style = MaterialTheme.typography.labelSmall,
                                color = RepsColors.TextSecondary,
                                textAlign = TextAlign.End,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f),
                            )
                        }
                        Spacer(modifier = Modifier.height(6.dp))
                        val orderedGear = remember(unlockedSet) {
                            listOf(CompanionCosmeticId.NONE) +
                                CompanionCosmeticId.entries
                                    .filter { it != CompanionCosmeticId.NONE }
                                    .sortedByDescending { it in unlockedSet }
                        }
                        FlowRow(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            orderedGear.forEach { gear ->
                                val unlocked = gear in unlockedSet
                                val selected = gear == activeCosmeticId
                                Row(
                                    modifier = Modifier
                                        .heightIn(min = 44.dp)
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(
                                            when {
                                                selected -> RepsColors.AccentSubtle
                                                unlocked -> RepsColors.Canvas.copy(alpha = 0.72f)
                                                else -> RepsColors.Canvas.copy(alpha = 0.38f)
                                            },
                                        )
                                        .border(
                                            width = if (selected) 1.25.dp else 1.dp,
                                            color = when {
                                                selected -> RepsColors.Accent
                                                unlocked -> RepsColors.Border
                                                else -> RepsColors.Border.copy(alpha = 0.55f)
                                            },
                                            shape = RoundedCornerShape(8.dp),
                                        )
                                        .clickable(enabled = unlocked) {
                                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            onSelectCosmetic(gear)
                                        }
                                        .padding(horizontal = 9.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                                ) {
                                    if (!unlocked) {
                                        Icon(
                                            imageVector = Icons.Rounded.Lock,
                                            contentDescription = "Locked",
                                            tint = RepsColors.TextMuted,
                                            modifier = Modifier.size(12.dp),
                                        )
                                    }
                                    Column {
                                        Text(
                                            text = gear.label,
                                            style = MaterialTheme.typography.labelSmall.copy(
                                                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                                            ),
                                            color = when {
                                                selected -> RepsColors.Accent
                                                unlocked -> RepsColors.TextPrimary
                                                else -> RepsColors.TextMuted
                                            },
                                        )
                                        Text(
                                            text = when {
                                                gear == CompanionCosmeticId.NONE -> "Default"
                                                selected -> "Equipped"
                                                unlocked -> "Unlocked"
                                                else -> gear.requirementLabel
                                            },
                                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp),
                                            color = if (selected) RepsColors.Accent.copy(alpha = 0.85f) else RepsColors.TextMuted,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Motion & 3D Depth Parallax card
            if (isAnimatedActive || activeCompanionId != GymCompanionId.NONE) {
                item(key = "motion_control") {
                    FlatCard(contentPadding = PaddingValues(12.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = "Motion",
                                style = MaterialTheme.typography.titleSmall,
                                color = RepsColors.TextPrimary,
                            )
                            Text(
                                text = if (isAnimatedActive) activePaletteId.label else activeCompanionId.label,
                                style = MaterialTheme.typography.labelSmall,
                                color = RepsColors.TextSecondary,
                                textAlign = TextAlign.End,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f),
                            )
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                        RepsSegmentedControl(
                            options = ThemeMotionLevel.entries,
                            selected = activeMotionLevel,
                            labelFor = { it.label },
                            onSelect = onSelectMotionLevel,
                        )
                        if (isAnimatedActive && activeMotionLevel != ThemeMotionLevel.OFF) {
                            Spacer(modifier = Modifier.height(10.dp))
                            HorizontalDivider(color = RepsColors.Border, thickness = 1.dp)
                            Spacer(modifier = Modifier.height(8.dp))
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(6.dp))
                                    .clickable {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        onToggleGyroParallax(!gyroParallaxEnabled)
                                    },
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
                                    Text(
                                        text = "3D Tilt Parallax",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = RepsColors.TextPrimary,
                                    )
                                    Text(
                                        text = "Gyroscope depth shift · zero battery when off",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = RepsColors.TextSecondary,
                                    )
                                }
                                Switch(
                                    checked = gyroParallaxEnabled,
                                    onCheckedChange = { enabled ->
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        onToggleGyroParallax(enabled)
                                    },
                                    colors = SwitchDefaults.colors(
                                        checkedThumbColor = RepsColors.OnAccent,
                                        checkedTrackColor = RepsColors.Accent,
                                        uncheckedThumbColor = RepsColors.TextMuted,
                                        uncheckedTrackColor = RepsColors.Canvas,
                                        uncheckedBorderColor = RepsColors.BorderStrong,
                                    ),
                                )
                            }
                        }
                    }
                }
            }

            // Real-Time Circadian Sky & Zero-Permission Live Weather Coupling (opt-in!)
            item(key = "circadian_weather_control") {
                FlatCard(contentPadding = PaddingValues(12.dp)) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(6.dp))
                            .clickable {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                val next = !circadianSkyEnabled
                                if (!next) previewCircadianOverride = null
                                onToggleCircadianSky(next)
                            },
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
                            Text(
                                text = "Live Circadian Sky",
                                style = MaterialTheme.typography.labelMedium,
                                color = RepsColors.TextPrimary,
                            )
                            Text(
                                text = "Dawn, Golden Hour & midnight lighting from local clock",
                                style = MaterialTheme.typography.labelSmall,
                                color = RepsColors.TextSecondary,
                            )
                        }
                        Switch(
                            checked = circadianSkyEnabled,
                            onCheckedChange = { enabled ->
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                if (!enabled) previewCircadianOverride = null
                                onToggleCircadianSky(enabled)
                            },
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = RepsColors.OnAccent,
                                checkedTrackColor = RepsColors.Accent,
                                uncheckedThumbColor = RepsColors.TextMuted,
                                uncheckedTrackColor = RepsColors.Canvas,
                                uncheckedBorderColor = RepsColors.BorderStrong,
                            ),
                        )
                    }
                    if (circadianSkyEnabled) {
                        Spacer(modifier = Modifier.height(8.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            listOf(null to "Live", CircadianPhase.DAWN to "Dawn", CircadianPhase.GOLDEN_HOUR to "Golden", CircadianPhase.NIGHT to "Night")
                                .forEach { (phase, label) ->
                                    val sel = previewCircadianOverride == phase
                                    Box(
                                        modifier = Modifier
                                            .weight(1f)
                                            .heightIn(min = 32.dp)
                                            .clip(RoundedCornerShape(7.dp))
                                            .background(if (sel) RepsColors.AccentSubtle else RepsColors.Canvas)
                                            .border(
                                                width = 1.dp,
                                                color = if (sel) RepsColors.Accent else RepsColors.Border,
                                                shape = RoundedCornerShape(7.dp),
                                            )
                                            .clickable {
                                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                previewCircadianOverride = phase
                                            },
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Text(
                                            text = label,
                                            style = MaterialTheme.typography.labelSmall.copy(
                                                fontWeight = if (sel) FontWeight.SemiBold else FontWeight.Medium,
                                            ),
                                            color = if (sel) RepsColors.Accent else RepsColors.TextSecondary,
                                            maxLines = 1,
                                        )
                                    }
                                }
                        }
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                    HorizontalDivider(color = RepsColors.Border, thickness = 1.dp)
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "Live Weather Sky (Optional)",
                            style = MaterialTheme.typography.labelMedium,
                            color = RepsColors.TextPrimary,
                        )
                        if (liveWeatherCity.isNotBlank()) {
                            val tempDesc = cachedWeatherTempC?.let { "${it.toInt()}°C · " }.orEmpty()
                            Text(
                                text = "$tempDesc${cachedWeatherAtmosphere.label}",
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                color = RepsColors.Accent,
                            )
                        }
                    }
                    Text(
                        text = "Zero location permissions · city syncs rain/snow mist (3h cache)",
                        style = MaterialTheme.typography.labelSmall,
                        color = RepsColors.TextSecondary,
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        androidx.compose.material3.OutlinedTextField(
                            value = weatherCityDraft,
                            onValueChange = { weatherCityDraft = it.take(40) },
                            placeholder = { Text("City (e.g. Bengaluru)", style = MaterialTheme.typography.bodySmall) },
                            singleLine = true,
                            textStyle = MaterialTheme.typography.bodySmall.copy(color = RepsColors.TextPrimary),
                            colors = androidx.compose.material3.OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = RepsColors.Accent,
                                unfocusedBorderColor = RepsColors.BorderStrong,
                                focusedContainerColor = RepsColors.InputSurface,
                                unfocusedContainerColor = RepsColors.InputSurface,
                            ),
                            modifier = Modifier.weight(1f),
                        )
                        Box(
                            modifier = Modifier
                                .heightIn(min = 44.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(RepsColors.AccentSubtle)
                                .border(1.dp, RepsColors.Accent.copy(alpha = 0.55f), RoundedCornerShape(8.dp))
                                .clickable {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    onSaveWeatherCity(weatherCityDraft.trim())
                                }
                                .padding(horizontal = 12.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = if (weatherCityDraft.isBlank() && liveWeatherCity.isNotBlank()) "Clear" else "Sync",
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                color = RepsColors.Accent,
                            )
                        }
                    }
                }
            }

            // Theme Category Filter
            item(key = "category_filter") {
                LazyRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    items(RepsThemeCategory.entries, key = { it.name }) { cat ->
                        val count = RepsPaletteId.CURATED_ENTRIES.count { it.matchesCategory(cat) }
                        FlatFilterChip(
                            label = "${cat.label} ($count)",
                            selected = selectedCategory == cat,
                            onClick = { selectedCategory = cat },
                        )
                    }
                }
            }

            // 2-column living-world gallery grid (12 curated themes; static thumbnails -> zero offscreen clocks)
            items(
                items = filteredThemePairs,
                key = { pair -> pair.joinToString("_") { it.id } },
            ) { pair ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    pair.forEach { id ->
                        ThemeSwatchCard(
                            paletteId = id,
                            selected = id == activePaletteId,
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onSelectPalette(id)
                            },
                            modifier = Modifier.weight(1f),
                        )
                    }
                    if (pair.size == 1) {
                        Spacer(modifier = Modifier.weight(1f))
                    }
                }
            }

            item(key = "bottom_spacer") {
                Spacer(modifier = Modifier.height(14.dp))
            }
        }
    }
}

@Composable
private fun LiveThemePreviewCard(
    palette: RepsPalette,
    motionLevel: ThemeMotionLevel,
    companionId: GymCompanionId,
    cosmeticId: CompanionCosmeticId,
    mood: CompanionMood,
    exerciseStyle: CompanionExerciseStyle,
    forceWalkingPreview: Boolean,
    showReactiveButtons: Boolean,
    onStageTap: (Offset) -> Unit,
    onTestWalk: () -> Unit,
    onTestSet: () -> Unit,
    onTestPr: () -> Unit,
) {
    val shape = RoundedCornerShape(14.dp)
    val isTall = palette.id.isAnimated
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = if (isTall) 186.dp else 132.dp)
            .clip(shape)
            .background(palette.canvas)
            .border(1.dp, palette.borderStrong, shape)
            .pointerInput(Unit) {
                detectTapGestures { pos ->
                    if (size.width > 0 && size.height > 0) {
                        onStageTap(Offset(pos.x / size.width, pos.y / size.height))
                    }
                }
            },
    ) {
        AmbientThemeBackdrop(
            palette = palette,
            motionLevel = motionLevel,
            previewMode = true,
            modifier = Modifier.matchParentSize(),
        )
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = "Incline Dumbbell Bench",
                        style = MaterialTheme.typography.titleMedium,
                        color = palette.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        TabularText(
                            text = "4 × 8–10",
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                            color = palette.accent,
                            modifier = Modifier
                                .clip(RoundedCornerShape(4.dp))
                                .background(palette.accentSubtle)
                                .border(1.dp, palette.accent.copy(alpha = 0.45f), RoundedCornerShape(4.dp))
                                .padding(horizontal = 5.dp, vertical = 1.dp),
                        )
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(4.dp))
                                .background(palette.gainSubtle)
                                .border(1.dp, palette.gain.copy(alpha = 0.50f), RoundedCornerShape(4.dp))
                                .padding(horizontal = 5.dp, vertical = 1.dp),
                        ) {
                            Text("4/4 ✓", style = MaterialTheme.typography.labelSmall, color = palette.gain)
                        }
                        Text(
                            text = palette.id.label,
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Medium),
                            color = palette.textPrimary.copy(alpha = 0.88f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier
                                .clip(RoundedCornerShape(4.dp))
                                .background(palette.surface.copy(alpha = if (palette.isLight) 0.78f else 0.68f))
                                .padding(horizontal = 5.dp, vertical = 1.dp),
                        )
                    }
                }
                if (companionId != GymCompanionId.NONE) {
                    Box(
                        modifier = Modifier.padding(top = 6.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        GymCompanionBadge(
                            companionId = companionId,
                            mood = mood,
                            width = 56.dp,
                            height = 60.dp,
                            showThemeAccessory = true,
                            exerciseStyle = exerciseStyle,
                            cosmeticId = cosmeticId,
                            wanderRange = 18.dp,
                            forceWalkingPreview = forceWalkingPreview,
                            registerAsInlineAnchor = false,
                        )
                    }
                }
            }

            if (isTall) {
                Spacer(modifier = Modifier.height(14.dp))
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(8.dp))
                    .background(palette.surface.copy(alpha = if (palette.isLight) 0.90f else 0.84f))
                    .border(1.dp, palette.border, RoundedCornerShape(8.dp))
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    TabularText("1", MaterialTheme.typography.bodySmall, color = palette.textMuted)
                    TabularText("30 kg × 9", MaterialTheme.typography.titleMedium, color = palette.textPrimary)
                }
                FlatPrTag(
                    label = "1RM PR",
                    accentColor = palette.prAccent,
                    containerColor = palette.prAccentSubtle,
                )
            }

            if (showReactiveButtons) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    if (companionId != GymCompanionId.NONE) {
                        Box(
                            modifier = Modifier
                                .weight(0.85f)
                                .heightIn(min = 38.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(palette.surface.copy(alpha = 0.90f))
                                .border(1.dp, palette.borderStrong, RoundedCornerShape(8.dp))
                                .clickable(onClick = onTestWalk)
                                .padding(vertical = 8.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                "Walk",
                                style = MaterialTheme.typography.labelMedium,
                                color = palette.textPrimary,
                            )
                        }
                    }
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 38.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(palette.surface.copy(alpha = 0.90f))
                            .border(1.dp, palette.borderStrong, RoundedCornerShape(8.dp))
                            .clickable(onClick = onTestSet)
                            .padding(vertical = 8.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            "Preview Set",
                            style = MaterialTheme.typography.labelMedium,
                            color = palette.textPrimary,
                        )
                    }
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 38.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(palette.accent)
                            .clickable(onClick = onTestPr)
                            .padding(vertical = 8.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            "Preview PR",
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                            color = palette.onAccent,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ThemeSwatchCard(
    paletteId: RepsPaletteId,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = RepsPalettes.forId(paletteId)
    val shape = RoundedCornerShape(10.dp)
    val isClassicStatic = !paletteId.hasAtmosphericBackdrop
    Column(
        modifier = modifier
            .clip(shape)
            .background(if (selected) RepsColors.SurfaceRaised else RepsColors.Surface)
            .border(
                width = if (selected) 1.5.dp else 1.dp,
                color = if (selected) RepsColors.Accent else RepsColors.Border,
                shape = shape,
            )
            .clickable(onClick = onClick)
            .padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        // Static 76dp illustrated postcard frame (Live preview above animates the active theme)
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(76.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(palette.canvas)
                .border(1.dp, palette.borderStrong, RoundedCornerShape(8.dp)),
        ) {
            AmbientThemeBackdrop(
                palette = palette,
                motionLevel = ThemeMotionLevel.OFF,
                previewMode = true,
                modifier = Modifier.matchParentSize(),
            )
            if (isClassicStatic) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(6.dp)
                        .align(Alignment.TopCenter),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(5.dp))
                            .background(palette.surface)
                            .border(0.75.dp, palette.borderStrong, RoundedCornerShape(5.dp))
                            .padding(horizontal = 6.dp, vertical = 5.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(2.5.dp)) {
                            Box(
                                modifier = Modifier
                                    .width(42.dp)
                                    .height(3.dp)
                                    .clip(RoundedCornerShape(2.dp))
                                    .background(palette.textPrimary.copy(alpha = 0.85f)),
                            )
                            Box(
                                modifier = Modifier
                                    .width(26.dp)
                                    .height(2.5.dp)
                                    .clip(RoundedCornerShape(2.dp))
                                    .background(palette.textSecondary.copy(alpha = 0.65f)),
                            )
                        }
                        Box(
                            modifier = Modifier
                                .width(20.dp)
                                .height(9.dp)
                                .clip(RoundedCornerShape(3.dp))
                                .background(palette.accent),
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .height(10.dp)
                                .clip(RoundedCornerShape(3.dp))
                                .background(palette.surfaceRaised)
                                .border(0.5.dp, palette.border, RoundedCornerShape(3.dp)),
                        )
                        Box(
                            modifier = Modifier
                                .width(24.dp)
                                .height(10.dp)
                                .clip(RoundedCornerShape(3.dp))
                                .background(palette.accentSubtle)
                                .border(0.5.dp, palette.accent.copy(alpha = 0.5f), RoundedCornerShape(3.dp)),
                        )
                    }
                }
            } else {
                Row(
                    modifier = Modifier
                        .padding(6.dp)
                        .align(Alignment.TopStart)
                        .clip(RoundedCornerShape(5.dp))
                        .background(palette.surface.copy(alpha = if (palette.isLight) 0.86f else 0.78f))
                        .border(0.75.dp, palette.border, RoundedCornerShape(5.dp))
                        .padding(horizontal = 5.dp, vertical = 3.5.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Box(
                            modifier = Modifier
                                .width(26.dp)
                                .height(2.5.dp)
                                .clip(RoundedCornerShape(2.dp))
                                .background(palette.textPrimary.copy(alpha = 0.82f)),
                        )
                        Box(
                            modifier = Modifier
                                .width(16.dp)
                                .height(2.dp)
                                .clip(RoundedCornerShape(2.dp))
                                .background(palette.textSecondary.copy(alpha = 0.65f)),
                        )
                    }
                    Box(
                        modifier = Modifier
                            .width(13.dp)
                            .height(7.dp)
                            .clip(RoundedCornerShape(3.dp))
                            .background(palette.accent),
                    )
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 6.dp, vertical = 5.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Bottom,
            ) {
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .background(palette.surface.copy(alpha = 0.78f))
                        .padding(horizontal = 5.dp, vertical = 3.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(modifier = Modifier.size(6.5.dp).clip(CircleShape).background(palette.accent))
                    Box(modifier = Modifier.size(6.dp).clip(CircleShape).background(palette.prAccent))
                    Box(modifier = Modifier.size(6.dp).clip(CircleShape).background(palette.gain))
                }
                val badgeText = when {
                    paletteId.isAnimated && paletteId.isLight -> "Live · Light"
                    paletteId.isAnimated -> "Live"
                    paletteId.isLight -> "Light"
                    else -> null
                }
                if (badgeText != null) {
                    Text(
                        text = badgeText,
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp, fontWeight = FontWeight.SemiBold),
                        color = palette.accent,
                        modifier = Modifier
                            .clip(RoundedCornerShape(5.dp))
                            .background(palette.surface.copy(alpha = 0.86f))
                            .border(0.75.dp, palette.accent.copy(alpha = 0.35f), RoundedCornerShape(5.dp))
                            .padding(horizontal = 5.dp, vertical = 1.dp),
                    )
                }
            }
        }

        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = paletteId.label,
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = RepsColors.TextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                if (selected) {
                    Icon(
                        imageVector = Icons.Rounded.Check,
                        contentDescription = "Selected theme",
                        tint = RepsColors.Accent,
                        modifier = Modifier.size(15.dp),
                    )
                }
            }
            Text(
                text = paletteId.subtitle,
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.5.sp),
                color = RepsColors.TextSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}
