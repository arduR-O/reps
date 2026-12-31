package com.cutstepssync.ui.screens

import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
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
import com.cutstepssync.ui.theme.CompanionMood
import com.cutstepssync.ui.theme.GymCompanionBadge
import com.cutstepssync.ui.theme.GymCompanionId
import com.cutstepssync.ui.theme.RepsColors
import com.cutstepssync.ui.theme.RepsPalette
import com.cutstepssync.ui.theme.RepsPaletteId
import com.cutstepssync.ui.theme.RepsPalettes
import com.cutstepssync.ui.theme.RepsThemeCategory
import com.cutstepssync.ui.theme.ThemeMotionLevel
import kotlinx.coroutines.delay

@Composable
fun ThemeStudioScreen(
    activePaletteId: RepsPaletteId,
    activeMotionLevel: ThemeMotionLevel,
    activeCompanionId: GymCompanionId,
    onSelectPalette: (RepsPaletteId) -> Unit,
    onSelectMotionLevel: (ThemeMotionLevel) -> Unit,
    onSelectCompanion: (GymCompanionId) -> Unit,
    onResetAppearance: (() -> Unit)? = null,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val haptic = LocalHapticFeedback.current
    val activePalette = RepsPalettes.forId(activePaletteId)
    var selectedCategory by rememberSaveable { mutableStateOf(RepsThemeCategory.ALL) }
    var previewMood by remember { mutableStateOf(CompanionMood.IDLE) }
    var previewTriggerNonce by remember { mutableIntStateOf(0) }

    LaunchedEffect(previewTriggerNonce) {
        if (previewTriggerNonce > 0) {
            delay(1600L)
            previewMood = CompanionMood.IDLE
        }
    }

    val filteredThemePairs = remember(selectedCategory) {
        val list = when (selectedCategory) {
            RepsThemeCategory.ALL -> RepsPaletteId.entries
            else -> RepsPaletteId.entries.filter { it.category == selectedCategory }
        }
        list.chunked(2)
    }

    // Only count motionLevel as customized when an animated theme is actually active
    val isCustomized = activePaletteId != RepsPaletteId.CARBON ||
        activeCompanionId != GymCompanionId.NONE ||
        (activePaletteId.isAnimated && activeMotionLevel != ThemeMotionLevel.SUBTLE)

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(RepsColors.ScreenBackground),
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
                            onSelectMotionLevel(ThemeMotionLevel.SUBTLE)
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

        // LazyColumn disposes offscreen preview & swatches cleanly (zero offscreen animations or eager 12-card cost)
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
                    mood = previewMood,
                    onTestSet = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        previewMood = CompanionMood.LOGGED_SET
                        previewTriggerNonce++
                    },
                    onTestPr = {
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        previewMood = CompanionMood.PR_CELEBRATION
                        previewTriggerNonce++
                    },
                )
            }

            // Motion Intensity card shown whenever an animated theme OR gym companion is active
            if (activePaletteId.isAnimated || activeCompanionId != GymCompanionId.NONE) {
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
                                text = if (activePaletteId.isAnimated) activePaletteId.label else activeCompanionId.label,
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
                    }
                }
            }

            // 5-up Gym Companion Strip — all 5 companions visible above the fold with zero edge clipping
            item(key = "companion_strip") {
                FlatCard(contentPadding = PaddingValues(12.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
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
                            textAlign = TextAlign.End,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        GymCompanionId.entries.forEach { comp ->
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
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        onSelectCompanion(comp)
                                    }
                                    .padding(horizontal = 4.dp, vertical = 8.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(5.dp),
                            ) {
                                Box(
                                    modifier = Modifier.height(32.dp),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    if (comp == GymCompanionId.NONE) {
                                        val iconTint = if (selected) RepsColors.Accent else RepsColors.TextMuted
                                        Canvas(modifier = Modifier.size(18.dp)) {
                                            val strokeW = 1.6.dp.toPx()
                                            val r = (size.minDimension - strokeW) / 2f
                                            drawCircle(
                                                color = iconTint,
                                                radius = r,
                                                style = Stroke(width = strokeW),
                                            )
                                            val inset = r * 0.68f
                                            drawLine(
                                                color = iconTint,
                                                start = Offset(center.x - inset, center.y + inset),
                                                end = Offset(center.x + inset, center.y - inset),
                                                strokeWidth = strokeW,
                                                cap = StrokeCap.Round,
                                            )
                                        }
                                    } else {
                                        // Only the live preview above animates continuously; chips stay calm static portraits
                                        GymCompanionBadge(
                                            companionId = comp,
                                            mood = if (selected) previewMood else CompanionMood.IDLE,
                                            width = 40.dp,
                                            height = 30.dp,
                                            animate = false,
                                            onTap = { onSelectCompanion(comp) },
                                        )
                                    }
                                }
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
                }
            }

            // Theme Category Filter
            item(key = "category_filter") {
                LazyRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    items(RepsThemeCategory.entries, key = { it.name }) { cat ->
                        val count = if (cat == RepsThemeCategory.ALL) {
                            RepsPaletteId.entries.size
                        } else {
                            RepsPaletteId.entries.count { it.category == cat }
                        }
                        FlatFilterChip(
                            label = "${cat.label} ($count)",
                            selected = selectedCategory == cat,
                            onClick = { selectedCategory = cat },
                        )
                    }
                }
            }

            // 2-column rich theme swatch grid (lazy rows, static swatches -> zero simultaneous background clocks)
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
    mood: CompanionMood,
    onTestSet: () -> Unit,
    onTestPr: () -> Unit,
) {
    val shape = RoundedCornerShape(14.dp)
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(palette.canvas)
            .border(1.dp, palette.borderStrong, shape),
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
                            style = MaterialTheme.typography.labelSmall,
                            color = palette.textMuted,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                if (companionId != GymCompanionId.NONE) {
                    GymCompanionBadge(
                        companionId = companionId,
                        mood = mood,
                        width = 48.dp,
                        height = 38.dp,
                        onTap = onTestSet,
                    )
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(8.dp))
                    .background(palette.surface.copy(alpha = if (palette.isLight) 0.92f else 0.87f))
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

            if (companionId != GymCompanionId.NONE) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 38.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(palette.surface.copy(alpha = 0.92f))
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
        // Static jewel-box 64dp cinema-frame preview (Live preview above animates the active theme)
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(64.dp)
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
                // Distinct surface & input preview strip so Carbon, Pitch OLED, and Monochrome differentiate immediately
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
                // Compact frosted mini-card tucked top-left so 70%+ of the art world stays wide open
                Row(
                    modifier = Modifier
                        .padding(6.dp)
                        .align(Alignment.TopStart)
                        .clip(RoundedCornerShape(5.dp))
                        .background(palette.surface.copy(alpha = if (palette.isLight) 0.88f else 0.80f))
                        .border(0.75.dp, palette.border, RoundedCornerShape(5.dp))
                        .padding(horizontal = 6.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(2.5.dp)) {
                        Box(
                            modifier = Modifier
                                .width(30.dp)
                                .height(3.dp)
                                .clip(RoundedCornerShape(2.dp))
                                .background(palette.textPrimary.copy(alpha = 0.82f)),
                        )
                        Box(
                            modifier = Modifier
                                .width(19.dp)
                                .height(2.5.dp)
                                .clip(RoundedCornerShape(2.dp))
                                .background(palette.textSecondary.copy(alpha = 0.65f)),
                        )
                    }
                    Box(
                        modifier = Modifier
                            .width(16.dp)
                            .height(8.dp)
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
                if (paletteId.isAnimated || paletteId.isLight) {
                    Text(
                        text = if (paletteId.isLight) "Light" else "Live",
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
