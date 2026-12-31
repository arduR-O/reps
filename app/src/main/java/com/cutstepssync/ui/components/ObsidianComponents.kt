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
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SheetState
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.DialogWindowProvider
import androidx.core.view.WindowCompat
import com.cutstepssync.ui.theme.RepsColors
import java.text.NumberFormat
import java.util.Locale

/**
 * Shared dark-mode modal bottom sheet that always stays cleanly below the Android status bar
 * (keeping top-right close buttons 100% tappable) and forces light-on-dark system bar icons
 * even when the device is in system Light Mode.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RepsModalBottomSheet(
    onDismissRequest: () -> Unit,
    modifier: Modifier = Modifier,
    sheetState: SheetState? = null,
    sheetGesturesEnabled: Boolean = true,
    content: @Composable ColumnScope.() -> Unit,
) {
    val resolvedSheetState = sheetState ?: rememberModalBottomSheetState(
        skipPartiallyExpanded = true,
        confirmValueChange = { target -> sheetGesturesEnabled || target != SheetValue.Hidden },
    )
    val blockDownwardSheetDrag = remember {
        object : NestedScrollConnection {
            override fun onPostScroll(
                consumed: Offset,
                available: Offset,
                source: NestedScrollSource,
            ): Offset = Offset(0f, available.y)

            override suspend fun onPostFling(consumed: Velocity, available: Velocity): Velocity =
                Velocity(0f, available.y)
        }
    }
    ModalBottomSheet(
        onDismissRequest = onDismissRequest,
        sheetState = resolvedSheetState,
        containerColor = RepsColors.Surface,
        modifier = modifier.statusBarsPadding().padding(top = 8.dp),
        dragHandle = if (sheetGesturesEnabled) {
            {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 10.dp, bottom = 6.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Box(
                        modifier = Modifier
                            .size(width = 36.dp, height = 4.dp)
                            .clip(RoundedCornerShape(2.dp))
                            .background(RepsColors.BorderStrong),
                    )
                }
            }
        } else {
            { Spacer(modifier = Modifier.height(14.dp)) }
        },
    ) {
        val view = LocalView.current
        val isLightTheme = RepsColors.IsLight
        SideEffect {
            val dialogWindow = (view.parent as? DialogWindowProvider)?.window
            if (dialogWindow != null) {
                val controller = WindowCompat.getInsetsController(dialogWindow, view)
                controller.isAppearanceLightStatusBars = isLightTheme
                controller.isAppearanceLightNavigationBars = isLightTheme
            }
        }
        if (sheetGesturesEnabled) {
            content()
        } else {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .nestedScroll(blockDownwardSheetDrag),
                content = content,
            )
        }
    }
}

/** Flat utility container with lightly frosted glass on atmospheric themes and crisp hairline border. */
@Composable
fun FlatCard(
    modifier: Modifier = Modifier,
    containerColor: Color = RepsColors.CardSurface,
    borderColor: Color = RepsColors.Border,
    shape: Shape = RoundedCornerShape(12.dp),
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
    accentColor: Color = RepsColors.PrAccent,
    containerColor: Color = RepsColors.PrAccentSubtle,
) {
    Text(
        text = label,
        style = MaterialTheme.typography.labelSmall.copy(
            fontWeight = FontWeight.SemiBold,
            fontSize = 10.sp,
            fontFeatureSettings = "tnum",
        ),
        color = accentColor,
        maxLines = 1,
        modifier = modifier
            .clip(RoundedCornerShape(4.dp))
            .background(containerColor)
            .border(1.dp, accentColor.copy(alpha = 0.55f), RoundedCornerShape(4.dp))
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
    onEnterPressed: (() -> Unit)? = null,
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
                .onPreviewKeyEvent { keyEvent ->
                    if (onEnterPressed != null && (keyEvent.key == Key.Enter || keyEvent.key == Key.NumPadEnter)) {
                        if (keyEvent.type == KeyEventType.KeyUp) {
                            onEnterPressed.invoke()
                        }
                        true
                    } else {
                        false
                    }
                }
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
 * Matching top-labeled flat dark text input (for names, notes, cues) so dialogs and sheets
 * never mix floating-label Material boxes with top-labeled numeric fields.
 */
@Composable
fun LabeledTextBox(
    label: String,
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    placeholder: String = "",
    isError: Boolean = false,
    singleLine: Boolean = true,
    minLines: Int = 1,
    maxLines: Int = if (singleLine) 1 else 4,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
    keyboardActions: KeyboardActions = KeyboardActions.Default,
) {
    var focused by remember { mutableStateOf(false) }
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
            value = value,
            onValueChange = onValueChange,
            singleLine = singleLine,
            minLines = minLines,
            maxLines = maxLines,
            textStyle = MaterialTheme.typography.bodyLarge.copy(
                color = RepsColors.TextPrimary,
                fontWeight = FontWeight.Normal,
            ),
            cursorBrush = SolidColor(RepsColors.Accent),
            keyboardOptions = keyboardOptions,
            keyboardActions = keyboardActions,
            modifier = Modifier
                .fillMaxWidth()
                .onFocusChanged { focused = it.isFocused },
            decorationBox = { innerTextField ->
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = if (singleLine) 48.dp else 76.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(RepsColors.InputSurface)
                        .border(1.dp, borderColor, RoundedCornerShape(8.dp))
                        .padding(horizontal = 12.dp, vertical = if (singleLine) 0.dp else 10.dp),
                    contentAlignment = if (singleLine) Alignment.CenterStart else Alignment.TopStart,
                ) {
                    if (value.isEmpty() && placeholder.isNotEmpty()) {
                        Text(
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
                    .background(if (isSelected) RepsColors.AccentSubtle else Color.Transparent)
                    .then(
                        if (isSelected) {
                            Modifier.border(1.1.dp, RepsColors.Accent.copy(alpha = 0.72f), RoundedCornerShape(6.dp))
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

/** Compact KPI cell with strong arm's-length tabular hierarchy. */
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
            .clip(RoundedCornerShape(10.dp))
            .background(RepsColors.Surface)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = RepsColors.TextMuted,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        TabularText(
            text = value,
            style = MaterialTheme.typography.displaySmall.copy(
                fontSize = 24.sp,
                lineHeight = 28.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = (-0.4).sp,
            ),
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

/** Focused numeric input dialog for custom user settings (barbell weight, sleep target, fall-asleep offset). */
@Composable
fun CustomNumericValueDialog(
    title: String,
    fieldLabel: String,
    initialValueText: String,
    rangeHint: String,
    allowDecimal: Boolean,
    validator: (Double) -> Boolean,
    onDismiss: () -> Unit,
    onConfirm: (Double) -> Unit,
) {
    var text by remember(initialValueText) { mutableStateOf(initialValueText) }
    val parsed = remember(text, allowDecimal) {
        val cleaned = text.replace(',', '.').trim()
        if (allowDecimal) {
            cleaned.toDoubleOrNull()?.takeIf { it.isFinite() && validator(it) }
        } else {
            cleaned.toIntOrNull()?.toDouble()?.takeIf { validator(it) }
        }
    }
    val showError = text.isNotBlank() && parsed == null

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = RepsColors.Surface,
        title = {
            Text(text = title, style = MaterialTheme.typography.titleMedium, color = RepsColors.TextPrimary)
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                LabeledNumericBox(
                    label = fieldLabel,
                    value = text,
                    onValueChange = { text = it },
                    isError = showError,
                    keyboardOptions = KeyboardOptions(
                        keyboardType = if (allowDecimal) KeyboardType.Decimal else KeyboardType.Number,
                        imeAction = ImeAction.Done,
                    ),
                    keyboardActions = KeyboardActions(
                        onDone = { if (parsed != null) onConfirm(parsed) },
                    ),
                    onEnterPressed = { if (parsed != null) onConfirm(parsed) },
                )
                Text(
                    text = rangeHint,
                    style = MaterialTheme.typography.bodySmall,
                    color = if (showError) RepsColors.Alert else RepsColors.TextMuted,
                )
            }
        },
        confirmButton = {
            TextButton(
                enabled = parsed != null,
                onClick = { parsed?.let(onConfirm) },
            ) {
                Text(
                    text = "Save",
                    color = if (parsed != null) RepsColors.Accent else RepsColors.TextMuted,
                    fontWeight = FontWeight.Bold,
                )
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel", color = RepsColors.TextSecondary)
            }
        },
    )
}
