package com.cutstepssync.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.cutstepssync.ui.theme.RepsColors
import java.text.NumberFormat
import java.util.Locale

/** Flat dark utility container with a solid 1.dp hairline border and zero decorative shadows or gradients. */
@Composable
fun FlatCard(
    modifier: Modifier = Modifier,
    containerColor: Color = RepsColors.Surface,
    borderColor: Color = RepsColors.Border,
    shape: Shape = RoundedCornerShape(10.dp),
    contentPadding: PaddingValues = PaddingValues(14.dp),
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(
        modifier = modifier
            .clip(shape)
            .background(containerColor, shape)
            .border(width = 1.dp, color = borderColor, shape = shape)
            .padding(contentPadding),
        content = content,
    )
}

/** Numeric text rendered with tabular figures (`tnum`) so columns and values never jitter. */
@Composable
fun TabularText(
    text: String,
    style: TextStyle,
    modifier: Modifier = Modifier,
    color: Color = RepsColors.TextPrimary,
    maxLines: Int = 1,
    textAlign: TextAlign? = null,
) {
    Text(
        text = text,
        style = style.copy(fontFeatureSettings = "tnum"),
        color = color,
        maxLines = maxLines,
        textAlign = textAlign,
        overflow = TextOverflow.Ellipsis,
        modifier = modifier,
    )
}

/** Compact flat PR badge without shimmer, glow, or decorative icons. */
@Composable
fun FlatPrTag(
    label: String,
    modifier: Modifier = Modifier,
) {
    Text(
        text = label,
        style = MaterialTheme.typography.labelSmall.copy(
            fontWeight = FontWeight.SemiBold,
            fontSize = 10.sp,
            fontFeatureSettings = "tnum",
        ),
        color = RepsColors.Accent,
        maxLines = 1,
        modifier = modifier
            .clip(RoundedCornerShape(4.dp))
            .background(RepsColors.AccentSubtle)
            .border(1.dp, RepsColors.Accent.copy(alpha = 0.55f), RoundedCornerShape(4.dp))
            .padding(horizontal = 6.dp, vertical = 2.dp),
    )
}

/** Dismiss keyboard and clear focus when tapping empty non-interactive background areas. */
fun Modifier.clearFocusOnTap(): Modifier = composed {
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current
    pointerInput(focusManager, keyboardController) {
        detectTapGestures(onTap = {
            focusManager.clearFocus(force = false)
            keyboardController?.hide()
        })
    }
}

/**
 * Shared flush 48.dp direct numeric input with external label and select-all-on-focus so tapping
 * a pre-filled weight or rep count replaces it cleanly without repeated Backspace taps.
 */
@Composable
fun LabeledNumericBox(
    label: String,
    value: String,
    onValueChange: (String) -> Unit,
    keyboardOptions: KeyboardOptions,
    modifier: Modifier = Modifier,
    placeholder: String = "",
    isError: Boolean = false,
    keyboardActions: KeyboardActions = KeyboardActions.Default,
    focusRequester: FocusRequester? = null,
    selectAllOnFocus: Boolean = true,
) {
    var focused by remember { mutableStateOf(false) }
    var pendingSelectAll by remember { mutableStateOf(false) }
    var textFieldValue by remember { mutableStateOf(TextFieldValue(value, TextRange(value.length))) }
    if (textFieldValue.text != value) {
        val clampedCursor = textFieldValue.selection.end.coerceIn(0, value.length)
        textFieldValue = TextFieldValue(
            text = value,
            selection = TextRange(clampedCursor),
            composition = null,
        )
    }
    val borderColor = when {
        isError -> RepsColors.Alert
        focused -> RepsColors.Accent
        else -> RepsColors.BorderStrong
    }
    val labelColor = when {
        isError -> RepsColors.Alert
        focused -> RepsColors.Accent
        else -> RepsColors.TextSecondary
    }
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = labelColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        BasicTextField(
            value = textFieldValue,
            onValueChange = { next ->
                val effective = if (pendingSelectAll && next.text == textFieldValue.text && next.selection.collapsed) {
                    // Preserve select-all across BasicTextField's synchronous tap-up cursor placement on first focus.
                    pendingSelectAll = false
                    next.copy(selection = TextRange(0, next.text.length))
                } else {
                    if (next.text != textFieldValue.text) pendingSelectAll = false
                    next
                }
                textFieldValue = effective
                if (effective.text != value) {
                    onValueChange(effective.text)
                }
            },
            singleLine = true,
            textStyle = MaterialTheme.typography.bodyLarge.copy(
                color = RepsColors.TextPrimary,
                fontWeight = FontWeight.Medium,
                fontFeatureSettings = "tnum",
            ),
            cursorBrush = SolidColor(RepsColors.Accent),
            keyboardOptions = keyboardOptions,
            keyboardActions = keyboardActions,
            modifier = Modifier
                .fillMaxWidth()
                .then(if (focusRequester != null) Modifier.focusRequester(focusRequester) else Modifier)
                .onFocusChanged { state ->
                    val newlyFocused = state.isFocused && !focused
                    focused = state.isFocused
                    if (!state.isFocused) {
                        pendingSelectAll = false
                    } else if (newlyFocused && selectAllOnFocus && textFieldValue.text.isNotEmpty()) {
                        pendingSelectAll = true
                        textFieldValue = textFieldValue.copy(
                            selection = TextRange(0, textFieldValue.text.length),
                        )
                    }
                },
            decorationBox = { innerTextField ->
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(RepsColors.InputSurface)
                        .border(
                            width = 1.dp,
                            color = borderColor,
                            shape = RoundedCornerShape(8.dp),
                        )
                        .padding(horizontal = 12.dp),
                    contentAlignment = Alignment.CenterStart,
                ) {
                    if (value.isEmpty() && placeholder.isNotEmpty()) {
                        TabularText(
                            text = placeholder,
                            style = MaterialTheme.typography.bodyLarge,
                            color = RepsColors.TextMuted,
                        )
                    }
                    innerTextField()
                }
            },
        )
    }
}

/**
 * Tactile recessed segmented tab bar for dense analytical mode switching
 * (`Overview | Breakdown | PRs | Exercises`, timeframes, etc.).
 */
@Composable
fun <T> RepsSegmentedControl(
    options: List<T>,
    selected: T,
    labelFor: (T) -> String,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier,
) {
    val haptic = LocalHapticFeedback.current
    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 44.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(RepsColors.Surface)
            .border(1.dp, RepsColors.Border, RoundedCornerShape(8.dp))
            .padding(3.dp),
        horizontalArrangement = Arrangement.spacedBy(2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        options.forEach { option ->
            val isSelected = option == selected
            Box(
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 38.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .background(if (isSelected) RepsColors.SurfaceRaised else Color.Transparent)
                    .then(
                        if (isSelected) {
                            Modifier.border(1.dp, RepsColors.BorderStrong, RoundedCornerShape(6.dp))
                        } else {
                            Modifier
                        },
                    )
                    .clickable {
                        if (!isSelected) {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onSelect(option)
                        }
                    }
                    .padding(horizontal = 4.dp, vertical = 6.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = labelFor(option),
                    style = MaterialTheme.typography.labelMedium.copy(
                        fontSize = 12.sp,
                        fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                    ),
                    color = if (isSelected) RepsColors.Accent else RepsColors.TextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

/** Compact KPI cell for 2x2 or 3-column analytical grids without nested card bloat. */
@Composable
fun KpiMetricCell(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
    sublabel: String? = null,
    valueColor: Color = RepsColors.TextPrimary,
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(8.dp))
            .background(RepsColors.Surface)
            .border(1.dp, RepsColors.Border, RoundedCornerShape(8.dp))
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = RepsColors.TextMuted,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        TabularText(
            text = value,
            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
            color = valueColor,
        )
        if (!sublabel.isNullOrBlank()) {
            TabularText(
                text = sublabel,
                style = MaterialTheme.typography.labelSmall,
                color = RepsColors.TextSecondary,
            )
        }
    }
}

/** Format volume tonnage compactly (`12.4 t` for >= 10,000 kg, `4,820 kg` otherwise). */
fun formatTonnageCompact(kg: Double): String {
    if (!kg.isFinite() || kg <= 0.0) return "0 kg"
    return when {
        kg >= 10_000.0 -> String.format(Locale.US, "%.1f t", kg / 1000.0)
        kg >= 1000.0 -> "${NumberFormat.getIntegerInstance(Locale.US).format(kg.toInt())} kg"
        else -> "${kg.toInt()} kg"
    }
}
