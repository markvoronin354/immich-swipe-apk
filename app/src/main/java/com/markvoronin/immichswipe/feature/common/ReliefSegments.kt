package com.markvoronin.immichswipe.feature.common

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FiniteAnimationSpec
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.markvoronin.immichswipe.ui.theme.LocalGlassColors
import com.markvoronin.immichswipe.ui.theme.ReliefDepth
import com.markvoronin.immichswipe.ui.theme.pressed
import com.markvoronin.immichswipe.ui.theme.raisedAt
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/** The rim of the track left around the pill. */
private val PillInset = 3.dp

private val LocalReliefPill = staticCompositionLocalOf<ReliefPill?> { null }

/**
 * The sunken track of a neumorphic segmented control, with a pill that slides to whichever [ReliefSegment] is selected.
 * [corner] is half a segment's height, for both to have round ends. It stays the same however the pill stretches, as
 * a new radius would need a new blur in every frame.
 * [content] puts the modifier it is given on the layout holding the segments, one of which should always be selected.
 */
@Composable
internal fun ReliefTrack(corner: Dp, content: @Composable (track: Modifier) -> Unit) {
    val scope = rememberCoroutineScope()
    val pill = remember { ReliefPill(scope) }
    val track = Modifier
        .pressed(RoundedCornerShape(corner), ReliefDepth.MEDIUM)
        .onPlaced { pill.track = it }
        .raisedAt(RoundedCornerShape(corner - PillInset), ReliefDepth.LOW, MaterialTheme.colorScheme.primary, PillInset) { pill.bounds }
    CompositionLocalProvider(LocalReliefPill provides pill) { content(track) }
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

    var bounds by remember { mutableStateOf<Rect?>(null) }
    LaunchedEffect(selected, bounds) {
        if (selected) bounds?.let { pill.slideTo(it, leading, trailing) }
    }
    // The label turns to the pill's content color as the pill gets under it, also when it is only passing by.
    val coverage by remember(pill) { derivedStateOf { bounds?.let { pill.bounds?.coverageOf(it) } } }

    Row(
        modifier = modifier
            .onPlaced { coordinates ->
                val placed = pill.track?.localBoundingBoxOf(coordinates, clipBounds = false)
                bounds = placed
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

/** Where the pill of a [ReliefTrack] is. Its front edge is faster than its back edge, so it stretches as it slides. */
@Stable
private class ReliefPill(private val scope: CoroutineScope) {
    var track: LayoutCoordinates? = null

    private var edges by mutableStateOf<Edges?>(null)
    private var target: Rect? = null

    /** In the track's coordinates. Null until a segment is selected. */
    val bounds: Rect?
        get() = edges?.run { Rect(left.value, top.value, right.value, bottom.value) }

    fun placeFirst(bounds: Rect) {
        if (edges != null) return
        target = bounds
        edges = Edges(bounds)
    }

    fun slideTo(bounds: Rect, leading: FiniteAnimationSpec<Float>, trailing: FiniteAnimationSpec<Float>) {
        placeFirst(bounds)
        val from = target
        val edges = edges
        if (from == null || edges == null || from == bounds) return
        target = bounds
        val toRight = bounds.left > from.left
        val toBottom = bounds.top > from.top
        scope.launch { edges.left.animateTo(bounds.left, if (toRight) trailing else leading) }
        scope.launch { edges.right.animateTo(bounds.right, if (toRight) leading else trailing) }
        scope.launch { edges.top.animateTo(bounds.top, if (toBottom) trailing else leading) }
        scope.launch { edges.bottom.animateTo(bounds.bottom, if (toBottom) leading else trailing) }
    }

    private class Edges(bounds: Rect) {
        val left = Animatable(bounds.left)
        val top = Animatable(bounds.top)
        val right = Animatable(bounds.right)
        val bottom = Animatable(bounds.bottom)
    }
}

/** How much of [other] this covers, from 0 to 1. */
internal fun Rect.coverageOf(other: Rect): Float {
    if (other.isEmpty || !overlaps(other)) return 0f
    val shared = intersect(other)
    return (shared.width * shared.height / (other.width * other.height)).coerceIn(0f, 1f)
}
