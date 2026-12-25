package app.reps.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.activity.compose.BackHandler
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.yield
import java.util.UUID

/** Render a flat hairline-bordered card with zero drop shadow or nested elevation. */
@Composable
fun HairlineCard(
    modifier: Modifier = Modifier,
    containerColor: Color = MaterialTheme.colorScheme.surface,
    borderColor: Color = MaterialTheme.colorScheme.outlineVariant,
    contentPadding: PaddingValues = PaddingValues(14.dp),
    content: @Composable ColumnScope.() -> Unit,
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        color = containerColor,
        border = BorderStroke(1.dp, borderColor),
    ) {
        Column(
            modifier = Modifier.padding(contentPadding),
            content = content,
        )
    }
}

/**
 * Render a fixed-height 48dp input field with focus ring and select-all-on-focus.
 *
 * Selecting the prefilled value on focus lets lifters overwrite prefilled weights
 * and reps in one keystroke without manual backspacing.
 */
@Composable
fun FlushInputField(
    label: String,
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    placeholder: String = "",
    keyboardType: KeyboardType = KeyboardType.Decimal,
    imeAction: ImeAction = ImeAction.Next,
    onImeDone: () -> Unit = {},
) {
    var isFocused by remember { mutableStateOf(false) }
    var selectAllPending by remember { mutableStateOf(false) }
    var textFieldValue by remember {
        mutableStateOf(TextFieldValue(text = value, selection = TextRange(value.length)))
    }

    if (textFieldValue.text != value) {
        textFieldValue = TextFieldValue(text = value, selection = TextRange(value.length))
    }

    LaunchedEffect(isFocused) {
        if (isFocused && selectAllPending && textFieldValue.text.isNotEmpty()) {
            yield()
            if (isFocused && selectAllPending) {
                selectAllPending = false
                textFieldValue = textFieldValue.copy(selection = TextRange(0, textFieldValue.text.length))
            }
        }
    }

    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(3.dp)) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = if (isFocused) {
                MaterialTheme.colorScheme.primary
            } else {
                MaterialTheme.colorScheme.onSurfaceVariant
            },
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.clearAndSetSemantics {},
        )
        BasicTextField(
            value = textFieldValue,
            onValueChange = { incoming ->
                if (selectAllPending && incoming.text == textFieldValue.text) {
                    selectAllPending = false
                    textFieldValue = incoming.copy(selection = TextRange(0, incoming.text.length))
                } else {
                    selectAllPending = false
                    val textChanged = incoming.text != textFieldValue.text
                    textFieldValue = incoming
                    if (textChanged) {
                        onValueChange(incoming.text)
                    }
                }
            },
            singleLine = true,
            textStyle = MaterialTheme.typography.titleMedium.copy(
                color = MaterialTheme.colorScheme.onSurface,
                fontWeight = FontWeight.SemiBold,
            ),
            cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
            keyboardOptions = KeyboardOptions(
                keyboardType = keyboardType,
                imeAction = imeAction,
            ),
            keyboardActions = KeyboardActions(
                onDone = { onImeDone() },
            ),
            modifier = Modifier
                .onFocusChanged { focusState ->
                    if (!isFocused && focusState.isFocused && textFieldValue.text.isNotEmpty()) {
                        selectAllPending = true
                    } else if (!focusState.isFocused) {
                        selectAllPending = false
                        if (!textFieldValue.selection.collapsed) {
                            textFieldValue = textFieldValue.copy(
                                selection = TextRange(textFieldValue.text.length),
                            )
                        }
                    }
                    isFocused = focusState.isFocused
                }
                .semantics { contentDescription = label },
            decorationBox = { innerTextField ->
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .background(
                            color = MaterialTheme.colorScheme.surfaceContainerHigh,
                            shape = RoundedCornerShape(8.dp),
                        )
                        .border(
                            width = if (isFocused) 2.dp else 1.dp,
                            color = if (isFocused) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.outlineVariant
                            },
                            shape = RoundedCornerShape(8.dp),
                        )
                        .padding(horizontal = 10.dp, vertical = 10.dp),
                    contentAlignment = Alignment.CenterStart,
                ) {
                    if (textFieldValue.text.isEmpty() && placeholder.isNotEmpty()) {
                        Text(
                            text = placeholder,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                        )
                    }
                    innerTextField()
                }
            },
        )
    }
}

/** Render a compact semantic pill badge for PR tags, rep ranges, and provenance. */
@Composable
fun StatusBadge(
    text: String,
    containerColor: Color,
    contentColor: Color,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .background(color = containerColor, shape = RoundedCornerShape(6.dp))
            .padding(horizontal = 7.dp, vertical = 3.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            color = contentColor,
            maxLines = 1,
        )
    }
}

/** Render a compact label-and-value cell for summary telemetry strips. */
@Composable
fun TelemetryStatCell(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
    valueColor: Color = MaterialTheme.colorScheme.onSurface,
) {
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            text = value,
            style = MaterialTheme.typography.titleMedium,
            color = valueColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/** Render a section heading row with an optional trailing action slot. */
@Composable
fun SectionHeadingRow(
    title: String,
    modifier: Modifier = Modifier,
    trailing: (@Composable () -> Unit)? = null,
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onBackground,
        )
        trailing?.invoke()
    }
}

/** Hold one active full-screen modal layer hosted at the Activity root. */
class FullScreenModalEntry(
    val id: String,
    val onDismissState: State<() -> Unit>,
    val contentState: State<@Composable BoxScope.() -> Unit>,
)

/** Manage stacked full-screen modal layers inside the edge-to-edge Activity root. */
class FullScreenModalHostState {
    val entries = mutableStateListOf<FullScreenModalEntry>()
}

/** Provide the root [FullScreenModalHostState] for edge-to-edge full-screen modals. */
val LocalFullScreenModalHost = compositionLocalOf<FullScreenModalHostState?> { null }

/** Render an edge-to-edge full-screen modal padded clear of system and IME bars. */
@Composable
fun FullScreenModal(
    onDismissRequest: () -> Unit,
    content: @Composable BoxScope.() -> Unit,
) {
    val host = LocalFullScreenModalHost.current
    val dismissState = rememberUpdatedState(onDismissRequest)
    val contentState = rememberUpdatedState(content)
    val entryId = remember { UUID.randomUUID().toString() }

    if (host != null) {
        DisposableEffect(host, entryId) {
            val entry = FullScreenModalEntry(
                id = entryId,
                onDismissState = dismissState,
                contentState = contentState,
            )
            host.entries.add(entry)
            onDispose {
                host.entries.removeAll { it.id == entryId }
            }
        }
    } else {
        BackHandler(onBack = onDismissRequest)
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = MaterialTheme.colorScheme.background,
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .windowInsetsPadding(WindowInsets.safeDrawing),
                content = content,
            )
        }
    }
}
