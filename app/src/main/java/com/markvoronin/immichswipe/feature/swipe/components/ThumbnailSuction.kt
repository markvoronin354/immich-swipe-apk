package com.markvoronin.immichswipe.feature.swipe.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.MotionDurationScale
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.center
import androidx.compose.ui.geometry.lerp
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.unit.toSize
import androidx.compose.ui.util.lerp
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.time.Duration.Companion.milliseconds

private const val MAX_STAGGER_STEP_MS = 30L
private const val MAX_STAGGER_TOTAL_MS = 240L
private const val END_SCALE = 0.15f

/** Pause between two thumbnails: short, and shorter still with many of them so the last one never lags behind. */
internal fun suctionStaggerStep(count: Int): Long =
    if (count <= 1) 0L else (MAX_STAGGER_TOTAL_MS / (count - 1)).coerceAtMost(MAX_STAGGER_STEP_MS)

/** One thumbnail in the grid: a recording of what it draws, and where it is. */
@Stable
internal class SuctionSource(val layer: GraphicsLayer) {
    var coordinates: LayoutCoordinates? = null
}

private class Flight(val source: SuctionSource, val delayMs: Long, val turn: Float) {
    // 0 is in the grid, 1 inside the button.
    val progress = Animatable(0f)
}

/**
 * Moves the thumbnails of a grid into a button and back. The grid clips its items, so the flying ones are drawn
 * by [suctionOverlay] on a common parent, from the recordings made by [suctionSource].
 */
@Stable
internal class ThumbnailSuctionState(isEmptied: Boolean) {
    /** The grid draws nothing while this is set: its thumbnails are on their way, or inside the button. */
    var isEmptied by mutableStateOf(isEmptied)
        private set
    private var flights by mutableStateOf(emptyList<Flight>())

    val sources = HashMap<String, SuctionSource>()
    var overlay: LayoutCoordinates? = null
    var grid: LayoutCoordinates? = null
    var button: LayoutCoordinates? = null

    /**
     * Sends the thumbnails with these [visibleIds] into the button, nearest first. The others just disappear.
     * Thumbnails still on their way back turn around.
     */
    suspend fun suckIn(visibleIds: List<String>, spec: FiniteAnimationSpec<Float>) {
        if (!isEmptied) {
            flights = createFlights(visibleIds)
            isEmptied = true
        }
        // delay() ignores the system's animation speed, so scale it here: no stagger with animations off.
        val durationScale = currentCoroutineContext()[MotionDurationScale]?.scaleFactor ?: 1f
        coroutineScope {
            flights.forEach { flight ->
                launch {
                    delay((flight.delayMs * durationScale).toLong().milliseconds)
                    flight.progress.animateTo(1f, spec)
                }
            }
        }
    }

    /** Puts the thumbnails back in the grid, from wherever they are. */
    suspend fun bringBack(spec: FiniteAnimationSpec<Float>) {
        coroutineScope {
            flights.forEach { flight -> launch { flight.progress.animateTo(0f, spec) } }
        }
        flights = emptyList()
        isEmptied = false
    }

    private fun createFlights(visibleIds: List<String>): List<Flight> {
        val overlay = overlay?.takeIf { it.isAttached } ?: return emptyList()
        val target = button?.takeIf { it.isAttached } ?: return emptyList()
        val targetCenter = overlay.localBoundingBoxOf(target, clipBounds = false).center
        val step = suctionStaggerStep(visibleIds.size)
        return visibleIds
            .mapNotNull { id ->
                val source = sources[id] ?: return@mapNotNull null
                val coordinates = source.coordinates?.takeIf { it.isAttached } ?: return@mapNotNull null
                source to overlay.localBoundingBoxOf(coordinates, clipBounds = false).center - targetCenter
            }
            .sortedBy { (_, distance) -> distance.getDistanceSquared() }
            .mapIndexed { index, (source, distance) ->
                val direction = if (distance.x < 0f) 1f else -1f
                Flight(source, delayMs = index * step, turn = direction * (50f + index * 37 % 60))
            }
    }

    fun DrawScope.drawFlights() {
        if (flights.isEmpty()) return
        val overlay = overlay?.takeIf { it.isAttached } ?: return
        val grid = grid?.takeIf { it.isAttached } ?: return
        val button = button?.takeIf { it.isAttached } ?: return
        val gridBounds = overlay.localBoundingBoxOf(grid)
        val buttonBounds = overlay.localBoundingBoxOf(button, clipBounds = false)

        flights.forEach { flight ->
            val progress = flight.progress.value.coerceIn(0f, 1f)
            val layer = flight.source.layer
            val coordinates = flight.source.coordinates
            if (progress >= 1f || layer.isReleased || coordinates?.isAttached != true) return@forEach

            val half = layer.size.toSize().center
            val start = overlay.localPositionOf(coordinates, Offset.Zero) + half
            // Squared, so a thumbnail lifts off slowly and then rushes in.
            val center = lerp(start, buttonBounds.center, progress * progress)
            val scale = lerp(1f, END_SCALE, progress)
            // Thumbnails cut off by the grid's edge come out from under it, and all of them vanish at the button's.
            val release = (progress * 4f).coerceAtMost(1f)
            clipRect(
                top = lerp(gridBounds.top, 0f, release),
                bottom = lerp(gridBounds.bottom, buttonBounds.top, release)
            ) {
                withTransform({
                    translate(center.x - half.x, center.y - half.y)
                    rotate(flight.turn * progress, pivot = half)
                    scale(scale, scale, pivot = half)
                }) {
                    drawLayer(layer)
                }
            }
        }
    }
}

@Composable
internal fun rememberSuctionSource(state: ThumbnailSuctionState, id: String): SuctionSource {
    val layer = rememberGraphicsLayer()
    val source = remember(layer) { SuctionSource(layer) }
    DisposableEffect(state, id, source) {
        state.sources[id] = source
        onDispose { state.sources.remove(id, source) }
    }
    return source
}

/** Records what the thumbnail draws, so it can also be drawn outside the grid. */
internal fun Modifier.suctionSource(source: SuctionSource): Modifier = this
    .onPlaced { source.coordinates = it }
    .drawWithContent {
        source.layer.record { this@drawWithContent.drawContent() }
        drawLayer(source.layer)
    }

/** On the grid that holds the thumbnails. */
internal fun Modifier.suctionGrid(state: ThumbnailSuctionState): Modifier = this
    .onPlaced { state.grid = it }
    .drawWithContent { if (!state.isEmptied) drawContent() }

/** On the button the thumbnails disappear into. */
internal fun Modifier.suctionTarget(state: ThumbnailSuctionState): Modifier = onPlaced { state.button = it }

/** On a parent of both the grid and the button: draws the flying thumbnails above its content. */
internal fun Modifier.suctionOverlay(state: ThumbnailSuctionState): Modifier = this
    .onPlaced { state.overlay = it }
    .drawWithContent {
        drawContent()
        with(state) { drawFlights() }
    }
