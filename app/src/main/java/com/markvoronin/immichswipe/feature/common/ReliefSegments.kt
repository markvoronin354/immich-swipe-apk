package com.markvoronin.immichswipe.feature.common

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.FloatSpringSpec
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitHorizontalTouchSlopOrCancellation
import androidx.compose.foundation.gestures.horizontalDrag
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.MotionDurationScale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.input.pointer.util.addPointerInputChange
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.ScaleFactor
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.markvoronin.immichswipe.ui.theme.LocalGlassColors
import com.markvoronin.immichswipe.ui.theme.ReliefDepth
import com.markvoronin.immichswipe.ui.theme.pressed
import com.markvoronin.immichswipe.ui.theme.raisedAt
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.time.Duration.Companion.milliseconds

/** The rim of the track left around the pill. */
private val PillInset = 3.dp

/** How fast, per second, the pill has to be let go of to move on to the next segment without being halfway there. */
private val FlickSpeed = 400.dp

/** How long a segment the pill was dropped on has to become the selected one, before the pill goes back. */
private val SelectionTimeout = 500.milliseconds

/** How much longer the pill gets per pill width it is dragged in a second, and at most. */
private const val StretchPerSpeed = 0.035f
private const val MaxStretch = 0.22f

/** How much the pill grows while it is held. */
private const val HeldGrowth = 0.06f

/** The most pill widths per second the pill is thrown with. Its edges could overtake each other if it was faster. */
private const val MaxThrow = 8f

private val LocalReliefPill = staticCompositionLocalOf<ReliefPill?> { null }

/**
 * The sunken track of a neumorphic segmented control, with a pill that slides to whichever [ReliefSegment] is selected.
 * If the segments are in a single row, the pill can also be dragged to another one, which is selected on letting go.
 * [corner] is half a segment's height, for both to have round ends. It stays the same however the pill stretches, as
 * a new radius would need a new blur in every frame.
 * [content] puts the modifier it is given on the layout holding the segments, one of which should always be selected.
 */
@Composable
internal fun ReliefTrack(corner: Dp, content: @Composable (track: Modifier) -> Unit) {
    val scope = rememberCoroutineScope()
    val pill = remember { ReliefPill(scope) }
    val haptics = LocalHapticFeedback.current
    val leading = MaterialTheme.motionScheme.fastSpatialSpec<Float>()
    val trailing = MaterialTheme.motionScheme.defaultSpatialSpec<Float>()
    val track = Modifier
        .pressed(RoundedCornerShape(corner), ReliefDepth.MEDIUM)
        .onPlaced { pill.track = it }
        .dragging(pill, haptics, leading, trailing)
        .raisedAt(RoundedCornerShape(corner - PillInset), ReliefDepth.LOW, MaterialTheme.colorScheme.primary, PillInset, { pill.stretch }) { pill.bounds }
    CompositionLocalProvider(LocalReliefPill provides pill) { content(track) }
}

/** Lets the [pill] be dragged sideways. Presses beside it and vertical drags are left to the segments and the page. */
private fun Modifier.dragging(
    pill: ReliefPill,
    haptics: HapticFeedback,
    leading: FiniteAnimationSpec<Float>,
    trailing: FiniteAnimationSpec<Float>
): Modifier = pointerInput(pill, haptics, leading, trailing) {
    awaitEachGesture {
        // The segment under the finger has already consumed the press.
        val down = awaitFirstDown(requireUnconsumed = false)
        if (!pill.canBeGrabbedAt(down.position)) return@awaitEachGesture

        val tracker = VelocityTracker().apply { addPointerInputChange(down) }
        var offset = 0f
        val start = awaitHorizontalTouchSlopOrCancellation(down.id) { change, overSlop ->
            tracker.addPointerInputChange(change)
            offset = overSlop
            change.consume()
        } ?: return@awaitEachGesture

        var velocity: Float? = null
        pill.grab()
        try {
            pill.dragTo(offset)
            val finished = horizontalDrag(start.id) { change ->
                tracker.addPointerInputChange(change)
                offset += change.positionChange().x
                change.consume()
                if (pill.dragTo(offset)) haptics.performHapticFeedback(HapticFeedbackType.SegmentTick)
            }
            if (finished) {
                // Tells the tracker about a pause before letting go, which is no flick.
                currentEvent.changes.find { it.id == start.id }?.let(tracker::addPointerInputChange)
                velocity = tracker.calculateVelocity().x
            }
        } finally {
            pill.letGo(velocity, FlickSpeed.toPx(), leading, trailing)
        }
    }
}

/** One option of a neumorphic segmented control: flat in its [ReliefTrack], until the pill slides under it. */
@Composable
internal fun ReliefSegment(
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable RowScope.() -> Unit
) {
    val pill = checkNotNull(LocalReliefPill.current) { "A ReliefSegment needs a ReliefTrack around it" }
    val scheme = MaterialTheme.colorScheme
    val leading = MaterialTheme.motionScheme.fastSpatialSpec<Float>()
    val trailing = MaterialTheme.motionScheme.defaultSpatialSpec<Float>()

    val segment = remember { PillSegment() }
    SideEffect {
        segment.selected = selected
        segment.onClick = onClick
    }
    DisposableEffect(pill, segment) {
        pill.segments += segment
        onDispose { pill.segments -= segment }
    }
    LaunchedEffect(selected, segment.bounds) {
        if (selected) segment.bounds?.let { pill.slideTo(it, leading, trailing) }
    }
    // The label turns to the pill's content color as the pill gets under it, also when it is only passing by.
    val coverage by remember(pill) { derivedStateOf { segment.bounds?.let { pill.bounds?.coverageOf(it) } } }

    Row(
        modifier = modifier
            .onPlaced { coordinates ->
                val placed = pill.track?.localBoundingBoxOf(coordinates, clipBounds = false)
                segment.bounds = placed
                // Shows the pill in the very first frame, which is too early for the effect.
                if (selected && placed != null) pill.placeFirst(placed)
            }
            // No ripple: the pill itself answers the tap.
            .selectable(selected = selected, interactionSource = null, indication = null, role = Role.RadioButton, onClick = onClick)
            .padding(horizontal = 8.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically
    ) {
        val onPill = LocalGlassColors.current?.onTint ?: scheme.onPrimary
        val color = lerp(scheme.onSurfaceVariant, onPill, coverage ?: if (selected) 1f else 0f)
        CompositionLocalProvider(LocalContentColor provides color) { content() }
    }
}

/** What the pill has to know about a [ReliefSegment] to be dropped on it. */
@Stable
private class PillSegment {
    /** In the track's coordinates. */
    var bounds by mutableStateOf<Rect?>(null)
    var selected = false
    var onClick: () -> Unit = {}
}

/**
 * Where the pill of a [ReliefTrack] is. Its front edge is faster than its back edge, so it stretches as it slides.
 * Dragging it around also makes it wobble like jelly: longer and flatter the faster it goes, and the reverse on stopping.
 */
@Stable
private class ReliefPill(private val scope: CoroutineScope) {
    var track: LayoutCoordinates? = null
    val segments = mutableListOf<PillSegment>()

    private var edges by mutableStateOf<Edges?>(null)
    private var target: Rect? = null

    /** Where the finger has dragged the pill. Null when it isn't held. */
    private var held by mutableStateOf<Rect?>(null)
    private var grabbedAt = Rect.Zero
    private var hovered: PillSegment? = null
    private var goingBack: Job? = null

    private val length = LooseSpring()
    private val growth = LooseSpring()
    private var wobbling: Job? = null

    /** In the track's coordinates. Null until a segment is selected. */
    val bounds: Rect?
        get() = held ?: edges?.run { Rect(left.value, top.value, right.value, bottom.value) }

    /** How the pill is distorted by being dragged around. */
    val stretch: ScaleFactor
        get() = ScaleFactor(1f + growth.value + length.value, 1f + growth.value - length.value * 0.6f)

    fun placeFirst(bounds: Rect) {
        if (edges != null) return
        target = bounds
        edges = Edges(bounds)
    }

    fun slideTo(
        bounds: Rect,
        leading: FiniteAnimationSpec<Float>,
        trailing: FiniteAnimationSpec<Float>,
        velocity: Float = 0f
    ) {
        if (held != null) return
        goingBack?.cancel()
        placeFirst(bounds)
        val from = target
        val edges = edges
        if (from == null || edges == null || from == bounds) return
        target = bounds
        val toRight = bounds.left > from.left
        val toBottom = bounds.top > from.top
        scope.launch { edges.left.animateTo(bounds.left, if (toRight) trailing else leading, velocity) }
        scope.launch { edges.right.animateTo(bounds.right, if (toRight) leading else trailing, velocity) }
        scope.launch { edges.top.animateTo(bounds.top, if (toBottom) trailing else leading) }
        scope.launch { edges.bottom.animateTo(bounds.bottom, if (toBottom) leading else trailing) }
    }

    /** Whether the pill is at [position], in a track with a single row. */
    fun canBeGrabbedAt(position: Offset): Boolean =
        bounds?.contains(position) == true && segments.size > 1 && segments.distinctBy { it.bounds?.top }.size == 1

    fun grab() {
        goingBack?.cancel()
        grabbedAt = bounds ?: return
        held = grabbedAt
        hovered = segmentFor(grabbedAt)
        wobble()
    }

    /** Moves the held pill [offset] away from where it was grabbed. Returns whether that brought it to another segment. */
    fun dragTo(offset: Float): Boolean {
        if (held == null) return false
        val placed = segments.mapNotNull { it.bounds }
        val furthestLeft = placed.minOf { it.left } - grabbedAt.left
        val furthestRight = (placed.maxOf { it.right } - grabbedAt.right).coerceAtLeast(furthestLeft)
        // In whole pixels, as rounding errors in its width would need a new blur in every frame.
        val moved = grabbedAt.translate(offset.coerceIn(furthestLeft, furthestRight).roundToInt().toFloat(), 0f)
        held = moved
        val before = hovered
        hovered = segmentFor(moved)
        return hovered !== before
    }

    /** Drops the pill on a segment and selects it. Without a [velocity] the drag was interrupted, and the pill goes back. */
    fun letGo(velocity: Float?, flickSpeed: Float, leading: FiniteAnimationSpec<Float>, trailing: FiniteAnimationSpec<Float>) {
        val from = held ?: return
        val origin = segments.find { it.bounds == target }
        val dropped = if (velocity == null) origin else segmentFor(from, velocity, flickSpeed)
        edges = Edges(from)
        target = from
        held = null
        val throwing = (velocity ?: 0f).coerceIn(-MaxThrow * from.width, MaxThrow * from.width)
        slideTo(dropped?.bounds ?: grabbedAt, leading, trailing, throwing)
        if (dropped != null && dropped !== origin) dropped.onClick()
        goingBack = scope.launch {
            delay(SelectionTimeout)
            segments.find { it.selected }?.bounds?.let { slideTo(it, leading, trailing) }
        }
    }

    /** Shakes the pill by its own movement, from when it is grabbed until it has come to rest again. */
    private fun wobble() {
        if (wobbling?.isActive == true) return
        wobbling = scope.launch {
            // Animations are turned off on this device.
            if (coroutineContext[MotionDurationScale]?.scaleFactor == 0f) return@launch
            var time = withFrameNanos { it }
            var last = bounds ?: return@launch
            do {
                withFrameNanos { now ->
                    val current = bounds ?: last
                    val elapsed = now - time
                    if (elapsed > 0) {
                        val speed = abs(current.center.x - last.center.x) / last.width.coerceAtLeast(1f) * 1e9f / elapsed
                        length.moveOn(target = (speed * StretchPerSpeed).coerceAtMost(MaxStretch), elapsed)
                        growth.moveOn(target = if (held != null) HeldGrowth else 0f, elapsed)
                    }
                    time = now
                    last = current
                }
            } while (held != null || !length.isAtRest || !growth.isAtRest)
            length.reset()
            growth.reset()
        }
    }

    private fun segmentFor(pill: Rect, velocity: Float = 0f, flickSpeed: Float = Float.MAX_VALUE): PillSegment? {
        val placed = segments.filter { it.bounds != null }
        return placed.getOrNull(placed.mapNotNull { it.bounds }.dropTarget(pill, velocity, flickSpeed))
    }

    private class Edges(bounds: Rect) {
        val left = Animatable(bounds.left)
        val top = Animatable(bounds.top)
        val right = Animatable(bounds.right)
        val bottom = Animatable(bounds.bottom)
    }
}

/** A value that chases a target which may change in every frame, and swings around it for a while before it rests. */
@Stable
internal class LooseSpring {
    var value by mutableFloatStateOf(0f)
        private set
    private var velocity = 0f

    /** Whether it has stopped at 0. */
    val isAtRest: Boolean
        get() = abs(value) < 0.002f && abs(velocity) < 0.02f

    fun moveOn(target: Float, elapsedNanos: Long) {
        val from = value
        value = Swing.getValueFromNanos(elapsedNanos, from, target, velocity)
        velocity = Swing.getVelocityFromNanos(elapsedNanos, from, target, velocity)
    }

    fun reset() {
        value = 0f
        velocity = 0f
    }

    private companion object {
        val Swing = FloatSpringSpec(dampingRatio = 0.3f, stiffness = 320f)
    }
}

/**
 * The index of the segment that a [pill] let go of at [velocity] belongs on: the nearest one, or from [flickSpeed] on the
 * next one in that direction. -1 if there are none.
 */
internal fun List<Rect>.dropTarget(pill: Rect, velocity: Float, flickSpeed: Float): Int {
    val distances = map { it.center.x - pill.center.x }
    val ahead = when {
        velocity >= flickSpeed -> indices.filter { distances[it] > 0f }
        velocity <= -flickSpeed -> indices.filter { distances[it] < 0f }
        else -> emptyList()
    }
    return ahead.ifEmpty { indices.toList() }.minByOrNull { abs(distances[it]) } ?: -1
}

/** How much of [other] this covers, from 0 to 1. */
internal fun Rect.coverageOf(other: Rect): Float {
    if (other.isEmpty || !overlaps(other)) return 0f
    val shared = intersect(other)
    return (shared.width * shared.height / (other.width * other.height)).coerceIn(0f, 1f)
}
