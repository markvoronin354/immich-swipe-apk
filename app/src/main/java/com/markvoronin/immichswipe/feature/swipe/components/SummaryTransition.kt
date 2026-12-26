package com.markvoronin.immichswipe.feature.swipe.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.tween
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.lerp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionOnScreen
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.lerp
import androidx.compose.ui.unit.toSize
import com.markvoronin.immichswipe.feature.duplicates.components.RoundRectClip
import com.markvoronin.immichswipe.feature.duplicates.components.rectAround
import com.markvoronin.immichswipe.ui.theme.LocalGlassColors
import com.markvoronin.immichswipe.ui.theme.LocalReliefColors
import com.markvoronin.immichswipe.ui.theme.RimWidth
import com.markvoronin.immichswipe.ui.theme.faceBrush
import com.markvoronin.immichswipe.ui.theme.reliefLayer
import com.markvoronin.immichswipe.ui.theme.rimBrush
import com.markvoronin.immichswipe.ui.theme.solidBase
import kotlinx.coroutines.flow.first

internal val HeaderPillCorner = 22.dp
internal val SyncButtonCorner = 16.dp
private val SummaryCorner = 28.dp

// Size of the popup, relative to its final one, that it grows from when there is nothing on screen to grow out of.
private const val UNANCHORED_SCALE = 0.85f

// Unlike the theme's springs, which are fastest right after the tap: gathers speed, then takes its time to settle.
private val SummaryEasing = CubicBezierEasing(0.4f, 0f, 0.1f, 1f)
private const val OPEN_MILLIS = 550
private const val CLOSE_MILLIS = 450

/** How far [value] is on its way from [start] to [end], from 0 to 1. */
internal fun ramp(value: Float, start: Float, end: Float): Float = ((value - start) / (end - start)).coerceIn(0f, 1f)

/** Something that opens the summary popup when tapped, and turns into it. */
@Stable
internal class SummarySource(val corner: Dp) {
    /** On screen; null while it isn't shown. */
    var bounds by mutableStateOf<Rect?>(null)
}

/** Turns what was tapped into the summary popup and back. They are in different windows, so both use screen coordinates. */
@Stable
class SummaryTransition(isOpen: Boolean) {
    internal val pill = SummarySource(HeaderPillCorner)
    internal val syncButton = SummarySource(SyncButtonCorner)

    // 0 is the source, 1 the popup.
    private val presence = Animatable(if (isOpen) 1f else 0f)

    /** Whether the popup is on screen, which it still is while closing. */
    var isPresent by mutableStateOf(isOpen)
        private set

    /** What the popup came from; null when that is gone, or was never known. */
    internal var source by mutableStateOf<SummarySource?>(null)
        private set
    // Kept for the whole flight, as a sync may remove its button halfway through.
    private var sourceBounds by mutableStateOf<Rect?>(null)

    internal var panelBounds by mutableStateOf<Rect?>(null)

    internal val scrimAlpha: Float get() = presence.value.coerceIn(0f, 1f)

    // Solid while still about as big as its source, or it would show as a halo around the bright button.
    internal val panelAlpha: Float get() = ramp(presence.value, 0f, 0.03f)
    internal val contentAlpha: Float get() = ramp(presence.value, 0.15f, 0.85f)
    internal val progress: Float get() = presence.value

    // The popup covers its source first; only then does the source go away, shadow and all.
    internal fun alphaOf(source: SummarySource): Float =
        if (source === this.source) 1f - ramp(presence.value, 0.1f, 0.35f) else 1f

    /** Called when [source] is tapped, right before the popup opens. */
    internal fun startFrom(source: SummarySource) {
        this.source = source
        sourceBounds = source.bounds
    }

    internal suspend fun open() {
        isPresent = true
        // The popup's first frame is its slowest: the animation starts after it, instead of skipping its beginning.
        snapshotFlow { panelBounds }.first { it != null }
        withFrameNanos { }
        presence.animateTo(1f, tween(OPEN_MILLIS, easing = SummaryEasing))
    }

    internal suspend fun close() {
        sourceBounds = source?.bounds
        if (sourceBounds == null) source = null
        presence.animateTo(0f, tween(CLOSE_MILLIS, easing = SummaryEasing))
        panelBounds = null
        source = null
        isPresent = false
    }

    /** Where the popup starts, on screen. */
    internal fun startBounds(panel: Rect): Rect =
        sourceBounds ?: rectAround(panel.center, panel.width * UNANCHORED_SCALE, panel.height * UNANCHORED_SCALE)

    internal fun startCorner(): Dp = source?.corner ?: SummaryCorner
}

/** On what opens the popup, outside of everything it draws. */
@Composable
internal fun Modifier.summarySource(transition: SummaryTransition, source: SummarySource): Modifier {
    DisposableEffect(source) { onDispose { source.bounds = null } }
    return this
        .onGloballyPositioned { source.bounds = Rect(it.positionOnScreen(), it.size.toSize()) }
        .reliefLayer { alpha = transition.alphaOf(source) }
}

/**
 * On the popup's content: draws the panel behind it, which grows out of its source and uncovers the content. A glass one
 * shows some of the screen behind it, more if that [isBlurredBehind].
 */
@Composable
internal fun Modifier.summaryPanel(transition: SummaryTransition, isBlurredBehind: Boolean): Modifier {
    val glass = LocalGlassColors.current
    val pillColor = LocalReliefColors.current?.let { lerp(it.faceStart, it.faceEnd, 0.5f) }
        ?: CardDefaults.cardColors().containerColor
    val syncButtonColor = MaterialTheme.colorScheme.primary
    val panelColor = glass?.solidBase(isBlurredBehind) ?: MaterialTheme.colorScheme.surfaceContainerLow

    fun sourceColor(): Color = when (transition.source) {
        transition.pill -> if (glass != null) panelColor else pillColor
        transition.syncButton -> syncButtonColor
        else -> panelColor
    }

    // The panel in the content's coordinates, which are as wide as the panel at any time.
    fun panelHeight(size: Size): Float {
        val panel = transition.panelBounds ?: return size.height
        val current = lerp(transition.startBounds(panel), panel, transition.progress)
        return current.height * size.width / current.width
    }

    fun panelScale(size: Size): Float {
        val panel = transition.panelBounds ?: return 1f
        return lerp(transition.startBounds(panel), panel, transition.progress).width / size.width
    }

    return this
        .onGloballyPositioned { transition.panelBounds = Rect(it.positionOnScreen(), it.size.toSize()) }
        .graphicsLayer {
            val panel = transition.panelBounds
            if (panel == null || size.width <= 0f) {
                alpha = 0f
                return@graphicsLayer
            }
            val current = lerp(transition.startBounds(panel), panel, transition.progress)
            val scale = panelScale(size)
            transformOrigin = TransformOrigin(0f, 0f)
            scaleX = scale
            scaleY = scale
            translationX = current.left - panel.left
            translationY = current.top - panel.top
            // Glass that comes out of glass fades over from it. Both at full strength would be too bright.
            alpha = if (glass != null && transition.source !== transition.syncButton) ramp(transition.progress, 0f, 0.2f) else transition.panelAlpha
            val corner = lerp(transition.startCorner(), SummaryCorner, transition.progress)
            shape = RoundRectClip(Rect(Offset.Zero, Size(size.width, panelHeight(size))), corner.toPx() / scale)
            clip = true
        }
        .drawBehind {
            val panelSize = Size(size.width, panelHeight(size))
            // Done early, so the content doesn't show up on the color of the button.
            val change = ramp(transition.progress, 0f, 0.35f)
            drawRect(color = lerp(sourceColor(), panelColor, change), size = panelSize)
            if (glass != null) {
                drawRect(faceBrush(glass, panelSize), size = panelSize, alpha = change)
                // Half of it is clipped away with everything else outside the panel.
                val corner = lerp(transition.startCorner(), SummaryCorner, transition.progress).toPx() / panelScale(size)
                val rim = Stroke(RimWidth.toPx() * 2 / panelScale(size))
                drawRoundRect(rimBrush(glass, panelSize), size = panelSize, cornerRadius = CornerRadius(corner), alpha = change, style = rim)
            }
        }
        .graphicsLayer { alpha = transition.contentAlpha }
}
