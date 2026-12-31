package com.cutstepssync.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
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
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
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

private const val SWAP_COOLDOWN_MS = 100L
private const val FORWARD_CENTER_THRESHOLD = 0.42f
private const val BACKWARD_CENTER_THRESHOLD = 0.58f

/**
 * Vertical drag-to-reorder controller for [LazyColumn]s (Template Builder, Day Queue Manager,
 * and Templates List). Tracks pointer deltas in the stationary parent [LazyColumn]'s coordinate
 * space (immune to child graphicsLayer / layout-swap coordinate spikes), steps strictly one
 * neighbor at a time across center hysteresis with a swap cooldown, and auto-scrolls near edges.
 */
@Stable
class VerticalReorderState(
    val lazyListState: LazyListState,
    private val onMove: (fromKey: Any, toKey: Any) -> Unit,
    private val onDragEndCallback: () -> Unit,
    private val haptic: HapticFeedback,
    private val autoScrollEdgePx: Float,
    private val maxScrollStepPx: Float,
    private val hitSlopPx: Float,
) {
    var draggingKey by mutableStateOf<Any?>(null)
        private set
    var draggingOffsetY by mutableFloatStateOf(0f)
        private set
    internal var autoScrollVelocity by mutableFloatStateOf(0f)
        private set

    internal var containerCoords: LayoutCoordinates? = null
    private val handleCoordsByKey = LinkedHashMap<Any, LayoutCoordinates>()

    // Prevent firing duplicate swaps before LazyColumn lays out the swap, or cascading 2+ items on one twitch.
    private var pendingSwapFromIndex: Int = -1
    private var pendingSwapTargetKey: Any? = null
    private var lastSwapUptimeMs: Long = Long.MIN_VALUE
    private var latestEventUptimeMs: Long = 0L

    val isDragging: Boolean get() = draggingKey != null

    internal fun registerHandleBounds(key: Any, handleCoords: LayoutCoordinates) {
        if (isDragging) return
        handleCoordsByKey[key] = handleCoords
    }

    internal fun unregisterHandleBounds(key: Any) {
        handleCoordsByKey.remove(key)
    }

    internal fun findHandleAt(positionInContainer: Offset): Any? {
        val parent = containerCoords?.takeIf { it.isAttached } ?: return null
        for ((key, coords) in handleCoordsByKey) {
            if (!coords.isAttached) continue
            val rect = parent.localBoundingBoxOf(coords, clipBounds = false)
            if (positionInContainer.x in (rect.left - hitSlopPx)..(rect.right + hitSlopPx) &&
                positionInContainer.y in (rect.top - hitSlopPx)..(rect.bottom + hitSlopPx)
            ) {
                return key
            }
        }
        return null
    }

    fun startDrag(key: Any, uptimeMs: Long = 0L) {
        draggingKey = key
        draggingOffsetY = 0f
        autoScrollVelocity = 0f
        pendingSwapFromIndex = -1
        pendingSwapTargetKey = null
        lastSwapUptimeMs = Long.MIN_VALUE
        latestEventUptimeMs = uptimeMs
        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
    }

    fun dragBy(deltaY: Float, uptimeMs: Long = latestEventUptimeMs + 16L) {
        val activeKey = draggingKey ?: return
        latestEventUptimeMs = uptimeMs
        draggingOffsetY += deltaY
        checkSwapAndScroll(activeKey, uptimeMs)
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
        lastSwapUptimeMs = Long.MIN_VALUE
        if (wasDragging) {
            onDragEndCallback()
        }
    }

    internal fun onAutoScrolled(consumedPx: Float) {
        val activeKey = draggingKey ?: return
        if (consumedPx != 0f) {
            latestEventUptimeMs += 16L
            draggingOffsetY += consumedPx
            checkSwapAndScroll(activeKey, latestEventUptimeMs)
        }
    }

    private fun checkSwapAndScroll(activeKey: Any, uptimeMs: Long) {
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

        if (pendingSwapFromIndex != -1) return
        if (lastSwapUptimeMs != Long.MIN_VALUE && uptimeMs - lastSwapUptimeMs < SWAP_COOLDOWN_MS) return

        // Step strictly one immediate neighbor at a time using center-crossing hysteresis.
        val neighbor: LazyListItemInfo? = if (draggingOffsetY > 0f) {
            visible.firstOrNull { it.index == current.index + 1 }
                ?.takeIf { draggedCenter > it.offset + it.size * FORWARD_CENTER_THRESHOLD }
        } else if (draggingOffsetY < 0f) {
            visible.firstOrNull { it.index == current.index - 1 }
                ?.takeIf { draggedCenter < it.offset + it.size * BACKWARD_CENTER_THRESHOLD }
        } else {
            null
        }

        if (neighbor != null && neighbor.key != activeKey) {
            val firstIdx = lazyListState.firstVisibleItemIndex
            val firstOffset = lazyListState.firstVisibleItemScrollOffset
            val offsetDelta = if (neighbor.index > current.index) {
                (neighbor.offset + neighbor.size - current.size - current.offset).toFloat()
            } else {
                (neighbor.offset - current.offset).toFloat()
            }
            pendingSwapFromIndex = current.index
            pendingSwapTargetKey = neighbor.key
            lastSwapUptimeMs = uptimeMs
            onMove(activeKey, neighbor.key)
            if (current.index == firstIdx || neighbor.index == firstIdx) {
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
            autoScrollEdgePx = with(density) { 56.dp.toPx() },
            maxScrollStepPx = with(density) { 10.dp.toPx() },
            hitSlopPx = with(density) { 6.dp.toPx() },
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
 * Attach to the stationary [LazyColumn] holding [DragHandleButton] items so drag pointer deltas
 * are measured in unmoving container coordinates with zero post-swap coordinate feedback spikes.
 */
fun Modifier.verticalReorderContainer(state: VerticalReorderState): Modifier = this
    .onGloballyPositioned { state.containerCoords = it }
    .pointerInput(state) {
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
            val hitKey = state.findHandleAt(down.position) ?: return@awaitEachGesture
            down.consume()
            var lastY = down.position.y
            state.startDrag(hitKey, down.uptimeMillis)
            try {
                while (true) {
                    val event = awaitPointerEvent(PointerEventPass.Initial)
                    val change = event.changes.firstOrNull { it.id == down.id } ?: break
                    if (change.changedToUpIgnoreConsumed() || !change.pressed) {
                        change.consume()
                        break
                    }
                    val dy = change.position.y - lastY
                    lastY = change.position.y
                    change.consume()
                    if (dy != 0f) {
                        state.dragBy(dy, change.uptimeMillis)
                    }
                }
            } finally {
                state.endDrag()
            }
        }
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
 * Registers its stationary container bounds so [verticalReorderContainer] on the parent
 * [LazyColumn] drives drag tracking with zero child-swap coordinate spikes.
 */
@Composable
fun DragHandleButton(
    state: VerticalReorderState,
    itemKey: Any,
    contentDescription: String,
    modifier: Modifier = Modifier,
) {
    val isDragging = state.draggingKey == itemKey
    DisposableEffect(state, itemKey) {
        onDispose { state.unregisterHandleBounds(itemKey) }
    }

    Box(
        modifier = modifier
            .size(48.dp)
            .semantics(mergeDescendants = true) {
                this.contentDescription = contentDescription
            }
            .onGloballyPositioned { coords ->
                state.registerHandleBounds(itemKey, coords)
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

internal data class HorizontalPillRegistration(
    val coords: LayoutCoordinates,
    val onTap: () -> Unit,
    val onOpenMenu: () -> Unit,
)

/**
 * Horizontal long-press drag-to-reorder controller for the Log screen's exercise queue strip.
 * Tracks pointer deltas in the stationary parent [LazyRow]'s coordinate space (zero swap jumps)
 * and steps strictly one neighbor at a time with center-crossing hysteresis + cooldown.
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

    internal var containerCoords: LayoutCoordinates? = null
    private val itemRegistrations = LinkedHashMap<Any, HorizontalPillRegistration>()

    private var swappedSinceStart = false
    private var pendingSwapFromIndex: Int = -1
    private var pendingSwapTargetKey: Any? = null
    private var lastSwapUptimeMs: Long = Long.MIN_VALUE
    private var latestEventUptimeMs: Long = 0L

    val isDragging: Boolean get() = draggingKey != null

    internal fun registerItem(
        key: Any,
        itemCoords: LayoutCoordinates,
        onTap: () -> Unit,
        onOpenMenu: () -> Unit,
    ) {
        if (isDragging) return
        itemRegistrations[key] = HorizontalPillRegistration(
            coords = itemCoords,
            onTap = onTap,
            onOpenMenu = onOpenMenu,
        )
    }

    internal fun unregisterItem(key: Any) {
        itemRegistrations.remove(key)
    }

    internal fun findItemAt(positionInContainer: Offset): Pair<Any, HorizontalPillRegistration>? {
        val parent = containerCoords?.takeIf { it.isAttached } ?: return null
        for ((key, reg) in itemRegistrations) {
            if (!reg.coords.isAttached) continue
            val rect = parent.localBoundingBoxOf(reg.coords, clipBounds = false)
            if (positionInContainer.x in rect.left..rect.right &&
                positionInContainer.y in rect.top..rect.bottom
            ) {
                return key to reg
            }
        }
        return null
    }

    fun startDrag(key: Any, uptimeMs: Long = 0L) {
        draggingKey = key
        draggingOffsetX = 0f
        autoScrollVelocity = 0f
        swappedSinceStart = false
        pendingSwapFromIndex = -1
        pendingSwapTargetKey = null
        lastSwapUptimeMs = Long.MIN_VALUE
        latestEventUptimeMs = uptimeMs
        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
    }

    fun dragBy(deltaX: Float, uptimeMs: Long = latestEventUptimeMs + 16L) {
        val activeKey = draggingKey ?: return
        latestEventUptimeMs = uptimeMs
        draggingOffsetX += deltaX
        checkSwapAndScroll(activeKey, uptimeMs)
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
        lastSwapUptimeMs = Long.MIN_VALUE
        return didSwap
    }

    internal fun onAutoScrolled(consumedPx: Float) {
        val activeKey = draggingKey ?: return
        if (consumedPx != 0f) {
            latestEventUptimeMs += 16L
            draggingOffsetX += consumedPx
            checkSwapAndScroll(activeKey, latestEventUptimeMs)
        }
    }

    private fun checkSwapAndScroll(activeKey: Any, uptimeMs: Long) {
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

        if (pendingSwapFromIndex != -1) return
        if (lastSwapUptimeMs != Long.MIN_VALUE && uptimeMs - lastSwapUptimeMs < SWAP_COOLDOWN_MS) return

        // Step strictly one immediate neighbor at a time using center-crossing hysteresis.
        val neighbor: LazyListItemInfo? = if (draggingOffsetX > 0f) {
            visible.firstOrNull { it.index == current.index + 1 }
                ?.takeIf { draggedCenter > it.offset + it.size * FORWARD_CENTER_THRESHOLD }
        } else if (draggingOffsetX < 0f) {
            visible.firstOrNull { it.index == current.index - 1 }
                ?.takeIf { draggedCenter < it.offset + it.size * BACKWARD_CENTER_THRESHOLD }
        } else {
            null
        }

        if (neighbor != null && neighbor.key != activeKey) {
            val firstIdx = lazyListState.firstVisibleItemIndex
            val firstOffset = lazyListState.firstVisibleItemScrollOffset
            val offsetDelta = if (neighbor.index > current.index) {
                (neighbor.offset + neighbor.size - current.size - current.offset).toFloat()
            } else {
                (neighbor.offset - current.offset).toFloat()
            }
            pendingSwapFromIndex = current.index
            pendingSwapTargetKey = neighbor.key
            lastSwapUptimeMs = uptimeMs
            onMove(activeKey, neighbor.key)
            if (current.index == firstIdx || neighbor.index == firstIdx) {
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
            autoScrollEdgePx = with(density) { 44.dp.toPx() },
            maxScrollStepPx = with(density) { 9.dp.toPx() },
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
 * Attach to the stationary [LazyRow] holding [horizontalLongPressDragOrMenu] pills so long-press
 * drags track finger movement in unmoving container coordinates without post-swap jumps.
 */
@Composable
fun Modifier.horizontalReorderContainer(state: HorizontalReorderState): Modifier {
    val touchSlop = LocalViewConfiguration.current.touchSlop
    val longPressTimeoutMs = LocalViewConfiguration.current.longPressTimeoutMillis

    return this
        .onGloballyPositioned { state.containerCoords = it }
        .pointerInput(state, touchSlop, longPressTimeoutMs) {
            awaitEachGesture {
                val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Main)
                val hit = state.findItemAt(down.position) ?: return@awaitEachGesture
                val (key, reg) = hit
                val downPos = down.position
                var liftedBeforeLongPress = false
                var movedPastSlopBeforeLongPress = false
                var latestPos = downPos
                var latestUptime = down.uptimeMillis

                val finishedEarly = withTimeoutOrNull(longPressTimeoutMs) {
                    while (true) {
                        val event = awaitPointerEvent(PointerEventPass.Main)
                        val change = event.changes.firstOrNull { it.id == down.id }
                        if (change == null || change.isConsumed) {
                            movedPastSlopBeforeLongPress = true
                            break
                        }
                        latestPos = change.position
                        latestUptime = change.uptimeMillis
                        if (change.changedToUpIgnoreConsumed() || !change.pressed) {
                            change.consume()
                            liftedBeforeLongPress = true
                            break
                        }
                        if ((change.position - downPos).getDistance() > touchSlop) {
                            movedPastSlopBeforeLongPress = true
                            break
                        }
                    }
                    true
                }

                if (finishedEarly != null) {
                    if (liftedBeforeLongPress && !movedPastSlopBeforeLongPress) {
                        reg.onTap()
                    }
                    return@awaitEachGesture
                }

                var lastX = latestPos.x
                var lastY = latestPos.y
                var totalDragPx = 0f
                state.startDrag(key, latestUptime)
                var completedNormally = false
                try {
                    while (true) {
                        val event = awaitPointerEvent(PointerEventPass.Initial)
                        val change = event.changes.firstOrNull { it.id == down.id } ?: break
                        if (change.changedToUpIgnoreConsumed() || !change.pressed) {
                            change.consume()
                            completedNormally = true
                            break
                        }
                        val dx = change.position.x - lastX
                        val dy = change.position.y - lastY
                        lastX = change.position.x
                        lastY = change.position.y
                        change.consume()
                        totalDragPx += abs(dx) + abs(dy)
                        if (dx != 0f) {
                            state.dragBy(dx, change.uptimeMillis)
                        }
                    }
                } finally {
                    val didSwap = state.endDrag()
                    if (completedNormally && !didSwap && totalDragPx < touchSlop * 1.5f) {
                        reg.onOpenMenu()
                    }
                }
            }
        }
}

/**
 * Registers a pill with [horizontalReorderContainer] on the parent [LazyRow] and applies visual
 * drag translation + lift.
 */
@Composable
fun Modifier.horizontalLongPressDragOrMenu(
    state: HorizontalReorderState,
    key: Any,
    onTap: () -> Unit,
    onOpenMenu: () -> Unit,
): Modifier {
    val isDragging = state.draggingKey == key
    val currentOnTap by rememberUpdatedState(onTap)
    val currentOnOpenMenu by rememberUpdatedState(onOpenMenu)

    DisposableEffect(state, key) {
        onDispose { state.unregisterItem(key) }
    }

    return this
        .zIndex(if (isDragging) 2f else 0f)
        .graphicsLayer {
            translationX = if (isDragging) state.draggingOffsetX else 0f
            scaleX = if (isDragging) 1.04f else 1f
            scaleY = if (isDragging) 1.04f else 1f
        }
        .onGloballyPositioned { coords ->
            state.registerItem(
                key = key,
                itemCoords = coords,
                onTap = { currentOnTap() },
                onOpenMenu = { currentOnOpenMenu() },
            )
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
    RepsModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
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
            .padding(top = 6.dp, bottom = 18.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
            color = RepsColors.TextPrimary,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 10.dp),
        )
        if (!subtitle.isNullOrBlank()) {
            TabularText(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = RepsColors.TextMuted,
                maxLines = 2,
                modifier = Modifier.padding(horizontal = 10.dp),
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
