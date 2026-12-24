package com.cutstepssync.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitLongPressOrCancellation
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyListItemInfo
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.changedToUpIgnoreConsumed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalViewConfiguration
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.cutstepssync.ui.theme.RepsColors
import com.cutstepssync.ui.theme.RepsIcons
import kotlinx.coroutines.delay
import kotlin.math.abs

/**
 * Vertical drag-to-reorder controller for [LazyColumn]s (Template Builder, Day Queue Manager,
 * and Templates List). Tracks item pixel translation in window coordinates (immune to
 * graphicsLayer / layout-swap coordinate shifts), swaps live across neighbor centers, fires
 * haptic ticks, and auto-scrolls when dragging near the viewport edges.
 */
@Stable
class VerticalReorderState(
    val lazyListState: LazyListState,
    private val onMove: (fromKey: Any, toKey: Any) -> Unit,
    private val onDragEndCallback: () -> Unit,
    private val haptic: HapticFeedback,
    private val autoScrollEdgePx: Float,
    private val maxScrollStepPx: Float,
) {
    var draggingKey by mutableStateOf<Any?>(null)
        private set
    var draggingOffsetY by mutableFloatStateOf(0f)
        private set
    internal var autoScrollVelocity by mutableFloatStateOf(0f)
        private set

    // Prevent firing duplicate swaps for the same item before LazyColumn finishes laying out the swap.
    private var pendingSwapFromIndex: Int = -1
    private var pendingSwapTargetKey: Any? = null

    val isDragging: Boolean get() = draggingKey != null

    fun startDrag(key: Any) {
        draggingKey = key
        draggingOffsetY = 0f
        autoScrollVelocity = 0f
        pendingSwapFromIndex = -1
        pendingSwapTargetKey = null
        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
    }

    fun dragBy(deltaY: Float) {
        val activeKey = draggingKey ?: return
        draggingOffsetY += deltaY
        checkSwapAndScroll(activeKey)
    }

    fun endDrag() {
        val wasDragging = draggingKey != null
        if (wasDragging) {
            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        }
        draggingKey = null
        draggingOffsetY = 0f
        autoScrollVelocity = 0f
        pendingSwapFromIndex = -1
        pendingSwapTargetKey = null
        if (wasDragging) {
            onDragEndCallback()
        }
    }

    internal fun onAutoScrolled(consumedPx: Float) {
        val activeKey = draggingKey ?: return
        if (consumedPx != 0f) {
            draggingOffsetY += consumedPx
            checkSwapAndScroll(activeKey)
        }
    }

    private fun checkSwapAndScroll(activeKey: Any) {
        val layoutInfo = lazyListState.layoutInfo
        val visible = layoutInfo.visibleItemsInfo
        val current = visible.firstOrNull { it.key == activeKey } ?: return

        if (pendingSwapFromIndex != -1 && current.index != pendingSwapFromIndex) {
            pendingSwapFromIndex = -1
            pendingSwapTargetKey = null
        }

        val draggedTop = current.offset + draggingOffsetY
        val draggedBottom = draggedTop + current.size
        val draggedCenter = draggedTop + current.size / 2f

        val viewportStart = layoutInfo.viewportStartOffset.toFloat()
        val viewportEnd = layoutInfo.viewportEndOffset.toFloat()
        autoScrollVelocity = when {
            draggedTop < viewportStart + autoScrollEdgePx && lazyListState.canScrollBackward -> {
                val ratio = ((viewportStart + autoScrollEdgePx - draggedTop) / autoScrollEdgePx).coerceIn(0.15f, 1f)
                -maxScrollStepPx * ratio
            }
            draggedBottom > viewportEnd - autoScrollEdgePx && lazyListState.canScrollForward -> {
                val ratio = ((draggedBottom - (viewportEnd - autoScrollEdgePx)) / autoScrollEdgePx).coerceIn(0.15f, 1f)
                maxScrollStepPx * ratio
            }
            else -> 0f
        }

        val target: LazyListItemInfo? = if (draggingOffsetY > 0f) {
            visible
                .filter { it.index > current.index }
                .lastOrNull { draggedCenter > it.offset + it.size / 2f }
        } else if (draggingOffsetY < 0f) {
            visible
                .filter { it.index < current.index }
                .firstOrNull { draggedCenter < it.offset + it.size / 2f }
        } else {
            null
        }

        if (target != null && target.key != activeKey) {
            if (current.index == pendingSwapFromIndex && target.key == pendingSwapTargetKey) {
                return
            }
            val firstIdx = lazyListState.firstVisibleItemIndex
            val firstOffset = lazyListState.firstVisibleItemScrollOffset
            val offsetDelta = if (target.index > current.index) {
                (target.offset + target.size - current.size - current.offset).toFloat()
            } else {
                (target.offset - current.offset).toFloat()
            }
            pendingSwapFromIndex = current.index
            pendingSwapTargetKey = target.key
            onMove(activeKey, target.key)
            // Keep scroll anchor stable when swapping with index 0 in a LazyColumn.
            if (current.index == firstIdx || target.index == firstIdx) {
                lazyListState.requestScrollToItem(firstIdx, firstOffset)
            }
            draggingOffsetY -= offsetDelta
            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        }
    }
}

@Composable
fun rememberVerticalReorderState(
    lazyListState: LazyListState,
    onDragEnd: () -> Unit = {},
    onMove: (fromKey: Any, toKey: Any) -> Unit,
): VerticalReorderState {
    val haptic = LocalHapticFeedback.current
    val density = LocalDensity.current
    val currentOnMove by rememberUpdatedState(onMove)
    val currentOnDragEnd by rememberUpdatedState(onDragEnd)
    val state = remember(lazyListState, haptic, density) {
        VerticalReorderState(
            lazyListState = lazyListState,
            onMove = { f, t -> currentOnMove(f, t) },
            onDragEndCallback = { currentOnDragEnd() },
            haptic = haptic,
            autoScrollEdgePx = with(density) { 64.dp.toPx() },
            maxScrollStepPx = with(density) { 14.dp.toPx() },
        )
    }

    LaunchedEffect(state.isDragging) {
        while (state.isDragging) {
            val v = state.autoScrollVelocity
            if (v != 0f) {
                val consumed = lazyListState.scrollBy(v)
                state.onAutoScrolled(consumed)
            }
            delay(16L)
        }
    }

    return state
}

/** Visual translation + subtle lift for an item participating in [VerticalReorderState]. */
fun Modifier.verticalReorderItem(
    state: VerticalReorderState,
    key: Any,
): Modifier {
    val isDragging = state.draggingKey == key
    return this
        .zIndex(if (isDragging) 2f else 0f)
        .graphicsLayer {
            translationY = if (isDragging) state.draggingOffsetY else 0f
            scaleX = if (isDragging) 1.015f else 1f
            scaleY = if (isDragging) 1.015f else 1f
        }
}

/**
 * Immediate touch drag handle (zero long-press delay) for vertical reorder lists.
 * Tracks finger movement in window coordinates so graphicsLayer translation and LazyColumn
 * item swaps never create coordinate-frame jitter or feedback loops.
 */
@Composable
fun DragHandleButton(
    state: VerticalReorderState,
    itemKey: Any,
    contentDescription: String,
    modifier: Modifier = Modifier,
) {
    val isDragging = state.draggingKey == itemKey
    var coordinates by remember { mutableStateOf<LayoutCoordinates?>(null) }

    Box(
        modifier = modifier
            .size(48.dp)
            .semantics(mergeDescendants = true) {
                this.contentDescription = contentDescription
            }
            .onGloballyPositioned { coordinates = it }
            .pointerInput(itemKey, state) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    down.consume()
                    val startCoords = coordinates
                    var lastWindowY = if (startCoords != null && startCoords.isAttached) {
                        startCoords.localToWindow(down.position).y
                    } else {
                        down.position.y
                    }
                    state.startDrag(itemKey)
                    try {
                        while (true) {
                            val event = awaitPointerEvent(PointerEventPass.Main)
                            val change = event.changes.firstOrNull { it.id == down.id } ?: break
                            if (change.changedToUpIgnoreConsumed() || !change.pressed) {
                                change.consume()
                                break
                            }
                            val curCoords = coordinates
                            val nowWindowY = if (curCoords != null && curCoords.isAttached) {
                                curCoords.localToWindow(change.position).y
                            } else {
                                change.position.y
                            }
                            val deltaY = nowWindowY - lastWindowY
                            lastWindowY = nowWindowY
                            change.consume()
                            if (deltaY != 0f) {
                                state.dragBy(deltaY)
                            }
                        }
                    } finally {
                        state.endDrag()
                    }
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = RepsIcons.DragHandle,
            contentDescription = null,
            tint = if (isDragging) RepsColors.Accent else RepsColors.TextMuted,
            modifier = Modifier.size(20.dp),
        )
    }
}

/**
 * Horizontal long-press drag-to-reorder controller for the Log screen's exercise queue strip.
 * Supports BOTH:
 *  - Long-press + slide horizontally -> live drag-and-drop reorder across the strip
 *  - Long-press + lift (without sliding past touch slop) -> opens contextual options sheet
 */
@Stable
class HorizontalReorderState(
    val lazyListState: LazyListState,
    private val onMove: (fromKey: Any, toKey: Any) -> Unit,
    private val haptic: HapticFeedback,
    private val autoScrollEdgePx: Float,
    private val maxScrollStepPx: Float,
) {
    var draggingKey by mutableStateOf<Any?>(null)
        private set
    var draggingOffsetX by mutableFloatStateOf(0f)
        private set
    internal var autoScrollVelocity by mutableFloatStateOf(0f)
        private set
    private var swappedSinceStart = false
    private var pendingSwapFromIndex: Int = -1
    private var pendingSwapTargetKey: Any? = null

    val isDragging: Boolean get() = draggingKey != null

    fun startDrag(key: Any) {
        draggingKey = key
        draggingOffsetX = 0f
        autoScrollVelocity = 0f
        swappedSinceStart = false
        pendingSwapFromIndex = -1
        pendingSwapTargetKey = null
        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
    }

    fun dragBy(deltaX: Float) {
        val activeKey = draggingKey ?: return
        draggingOffsetX += deltaX
        checkSwapAndScroll(activeKey)
    }

    /** Returns `true` if a swap occurred during the gesture. */
    fun endDrag(): Boolean {
        val didSwap = swappedSinceStart
        if (draggingKey != null && didSwap) {
            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        }
        draggingKey = null
        draggingOffsetX = 0f
        autoScrollVelocity = 0f
        swappedSinceStart = false
        pendingSwapFromIndex = -1
        pendingSwapTargetKey = null
        return didSwap
    }

    internal fun onAutoScrolled(consumedPx: Float) {
        val activeKey = draggingKey ?: return
        if (consumedPx != 0f) {
            draggingOffsetX += consumedPx
            checkSwapAndScroll(activeKey)
        }
    }

    private fun checkSwapAndScroll(activeKey: Any) {
        val layoutInfo = lazyListState.layoutInfo
        val visible = layoutInfo.visibleItemsInfo
        val current = visible.firstOrNull { it.key == activeKey } ?: return

        if (pendingSwapFromIndex != -1 && current.index != pendingSwapFromIndex) {
            pendingSwapFromIndex = -1
            pendingSwapTargetKey = null
        }

        val draggedLeft = current.offset + draggingOffsetX
        val draggedRight = draggedLeft + current.size
        val draggedCenter = draggedLeft + current.size / 2f

        val viewportStart = layoutInfo.viewportStartOffset.toFloat()
        val viewportEnd = layoutInfo.viewportEndOffset.toFloat()
        autoScrollVelocity = when {
            draggedLeft < viewportStart + autoScrollEdgePx && lazyListState.canScrollBackward -> {
                val ratio = ((viewportStart + autoScrollEdgePx - draggedLeft) / autoScrollEdgePx).coerceIn(0.15f, 1f)
                -maxScrollStepPx * ratio
            }
            draggedRight > viewportEnd - autoScrollEdgePx && lazyListState.canScrollForward -> {
                val ratio = ((draggedRight - (viewportEnd - autoScrollEdgePx)) / autoScrollEdgePx).coerceIn(0.15f, 1f)
                maxScrollStepPx * ratio
            }
            else -> 0f
        }

        val target: LazyListItemInfo? = if (draggingOffsetX > 0f) {
            visible
                .filter { it.index > current.index }
                .lastOrNull { draggedCenter > it.offset + it.size / 2f }
        } else if (draggingOffsetX < 0f) {
            visible
                .filter { it.index < current.index }
                .firstOrNull { draggedCenter < it.offset + it.size / 2f }
        } else {
            null
        }

        if (target != null && target.key != activeKey) {
            if (current.index == pendingSwapFromIndex && target.key == pendingSwapTargetKey) {
                return
            }
            val firstIdx = lazyListState.firstVisibleItemIndex
            val firstOffset = lazyListState.firstVisibleItemScrollOffset
            val offsetDelta = if (target.index > current.index) {
                (target.offset + target.size - current.size - current.offset).toFloat()
            } else {
                (target.offset - current.offset).toFloat()
            }
            pendingSwapFromIndex = current.index
            pendingSwapTargetKey = target.key
            onMove(activeKey, target.key)
            if (current.index == firstIdx || target.index == firstIdx) {
                lazyListState.requestScrollToItem(firstIdx, firstOffset)
            }
            draggingOffsetX -= offsetDelta
            swappedSinceStart = true
            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        }
    }
}

@Composable
fun rememberHorizontalReorderState(
    lazyListState: LazyListState,
    onMove: (fromKey: Any, toKey: Any) -> Unit,
): HorizontalReorderState {
    val haptic = LocalHapticFeedback.current
    val density = LocalDensity.current
    val currentOnMove by rememberUpdatedState(onMove)
    val state = remember(lazyListState, haptic, density) {
        HorizontalReorderState(
            lazyListState = lazyListState,
            onMove = { f, t -> currentOnMove(f, t) },
            haptic = haptic,
            autoScrollEdgePx = with(density) { 48.dp.toPx() },
            maxScrollStepPx = with(density) { 12.dp.toPx() },
        )
    }

    LaunchedEffect(state.isDragging) {
        while (state.isDragging) {
            val v = state.autoScrollVelocity
            if (v != 0f) {
                val consumed = lazyListState.scrollBy(v)
                state.onAutoScrolled(consumed)
            }
            delay(16L)
        }
    }

    return state
}

/**
 * Unified touch controller for horizontal queue pills:
 *  - Tap -> [onTap]
 *  - Horizontal swipe before long-press -> passes through cleanly to parent [LazyRow] scroll
 *  - Long-press + slide horizontally -> live drag-and-drop reorder in [HorizontalReorderState]
 *  - Long-press + lift (without sliding past touch slop) -> [onOpenMenu]
 *
 * Handling tap, long-press menu, and drag inside one gesture scope guarantees tap NEVER
 * double-fires when lifting after a long-press or drag-reorder.
 */
@Composable
fun Modifier.horizontalLongPressDragOrMenu(
    state: HorizontalReorderState,
    key: Any,
    onTap: () -> Unit,
    onOpenMenu: () -> Unit,
): Modifier {
    val isDragging = state.draggingKey == key
    val touchSlop = LocalViewConfiguration.current.touchSlop
    val longPressTimeoutMs = LocalViewConfiguration.current.longPressTimeoutMillis
    val currentOnTap by rememberUpdatedState(onTap)
    val currentOnOpenMenu by rememberUpdatedState(onOpenMenu)
    var coordinates by remember { mutableStateOf<LayoutCoordinates?>(null) }

    return this
        .zIndex(if (isDragging) 2f else 0f)
        .graphicsLayer {
            translationX = if (isDragging) state.draggingOffsetX else 0f
            scaleX = if (isDragging) 1.04f else 1f
            scaleY = if (isDragging) 1.04f else 1f
        }
        .onGloballyPositioned { coordinates = it }
        .pointerInput(key, state, touchSlop, longPressTimeoutMs) {
            awaitEachGesture {
                val down = awaitFirstDown(requireUnconsumed = false)
                val downPos = down.position
                var liftedBeforeLongPress = false
                var movedPastSlopBeforeLongPress = false
                var latestPos = downPos

                // Wait for longPressTimeoutMs: lift = tap, drag past slop = yield to LazyRow scroll, timeout = long-press!
                val finishedEarly = withTimeoutOrNull(longPressTimeoutMs) {
                    while (true) {
                        val event = awaitPointerEvent(PointerEventPass.Main)
                        val change = event.changes.firstOrNull { it.id == down.id }
                        if (change == null) {
                            movedPastSlopBeforeLongPress = true
                            break
                        }
                        if (change.isConsumed) {
                            movedPastSlopBeforeLongPress = true
                            break
                        }
                        latestPos = change.position
                        if (change.changedToUpIgnoreConsumed() || !change.pressed) {
                            change.consume()
                            liftedBeforeLongPress = true
                            break
                        }
                        val travel = (change.position - downPos).getDistance()
                        if (travel > touchSlop) {
                            movedPastSlopBeforeLongPress = true
                            break
                        }
                    }
                    true
                }

                if (finishedEarly != null) {
                    if (liftedBeforeLongPress && !movedPastSlopBeforeLongPress) {
                        currentOnTap()
                    }
                    return@awaitEachGesture
                }

                // Long-press timeout elapsed while finger stayed still -> enter drag/menu mode
                val startCoords = coordinates
                var lastWindow = if (startCoords != null && startCoords.isAttached) {
                    startCoords.localToWindow(latestPos)
                } else {
                    latestPos
                }
                var totalDragPx = 0f
                state.startDrag(key)
                var completedNormally = false
                try {
                    while (true) {
                        val event = awaitPointerEvent(PointerEventPass.Main)
                        val change = event.changes.firstOrNull { it.id == down.id } ?: break
                        if (change.changedToUpIgnoreConsumed() || !change.pressed) {
                            change.consume()
                            completedNormally = true
                            break
                        }
                        val curCoords = coordinates
                        val nowWindow = if (curCoords != null && curCoords.isAttached) {
                            curCoords.localToWindow(change.position)
                        } else {
                            change.position
                        }
                        val dx = nowWindow.x - lastWindow.x
                        val dy = nowWindow.y - lastWindow.y
                        lastWindow = nowWindow
                        change.consume()
                        totalDragPx += abs(dx) + abs(dy)
                        if (dx != 0f) {
                            state.dragBy(dx)
                        }
                    }
                } finally {
                    val didSwap = state.endDrag()
                    if (completedNormally && !didSwap && totalDragPx < touchSlop * 1.5f) {
                        currentOnOpenMenu()
                    }
                }
            }
        }
}

/** Single item inside a touch-native contextual action bottom sheet (48dp+ row height). */
data class ContextActionItem(
    val label: String,
    val subtitle: String? = null,
    val icon: ImageVector? = null,
    val destructive: Boolean = false,
    val enabled: Boolean = true,
    val onClick: () -> Unit,
)

/**
 * Touch-native bottom action sheet triggered by press-and-hold gestures across sets,
 * exercises, templates, calendar days, and history rows.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ContextActionSheet(
    title: String,
    subtitle: String? = null,
    actions: List<ContextActionItem>,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = RepsColors.Surface,
        dragHandle = {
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
        },
    ) {
        ContextActionSheetContent(
            title = title,
            subtitle = subtitle,
            actions = actions,
            onDismiss = onDismiss,
        )
    }
}

@Composable
fun ContextActionSheetContent(
    title: String,
    subtitle: String? = null,
    actions: List<ContextActionItem>,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = 16.dp)
            .padding(bottom = 18.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
            color = RepsColors.TextPrimary,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        if (!subtitle.isNullOrBlank()) {
            TabularText(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = RepsColors.TextMuted,
                maxLines = 2,
            )
        }
        Spacer(modifier = Modifier.height(10.dp))
        HorizontalDivider(color = RepsColors.Border, thickness = 1.dp)
        Spacer(modifier = Modifier.height(4.dp))

        actions.forEachIndexed { idx, action ->
            val tint = when {
                !action.enabled -> RepsColors.TextMuted
                action.destructive -> RepsColors.Alert
                else -> RepsColors.TextPrimary
            }
            if (action.destructive && idx > 0 && !actions[idx - 1].destructive) {
                Spacer(modifier = Modifier.height(4.dp))
                HorizontalDivider(color = RepsColors.Border, thickness = 1.dp)
                Spacer(modifier = Modifier.height(4.dp))
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 52.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .clickable(enabled = action.enabled) {
                        onDismiss()
                        action.onClick()
                    }
                    .padding(horizontal = 10.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                if (action.icon != null) {
                    Icon(
                        imageVector = action.icon,
                        contentDescription = null,
                        tint = if (action.destructive) RepsColors.Alert else RepsColors.TextSecondary,
                        modifier = Modifier.size(20.dp),
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = action.label,
                        style = MaterialTheme.typography.bodyLarge.copy(
                            fontWeight = if (action.destructive) FontWeight.Medium else FontWeight.Normal,
                        ),
                        color = tint,
                    )
                    if (!action.subtitle.isNullOrBlank()) {
                        Text(
                            text = action.subtitle,
                            style = MaterialTheme.typography.bodySmall,
                            color = RepsColors.TextMuted,
                        )
                    }
                }
            }
        }
    }
}
