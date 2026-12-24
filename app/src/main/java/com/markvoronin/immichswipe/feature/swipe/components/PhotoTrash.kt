package com.markvoronin.immichswipe.feature.swipe.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.geometry.Rect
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.toSize
import androidx.compose.ui.util.lerp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.min
import kotlin.time.Duration.Companion.milliseconds

private const val MAX_STAGGER_STEP_MS = 30L
private const val MAX_STAGGER_TOTAL_MS = 240L

// The can comes up first, then its lid opens, then the photos jump.
private const val LID_DELAY_MS = 90L
private const val PHOTOS_DELAY_MS = 190L

// How hard a photo or the lid hits the can, as the speed at which it squashes.
private const val PHOTO_IMPACT = 2.5f
private const val LID_IMPACT = 4f

/** Pause between two photos: short, and shorter still with many of them so the last one never lags behind. */
internal fun trashStaggerStep(count: Int): Long =
    if (count <= 1) 0L else (MAX_STAGGER_TOTAL_MS / (count - 1)).coerceAtMost(MAX_STAGGER_STEP_MS)

/** One photo in the grid: a recording of what it draws, and where it is. */
@Stable
internal class TrashSource(val layer: GraphicsLayer) {
    var coordinates: LayoutCoordinates? = null
}

internal class TrashMotion(
    val can: FiniteAnimationSpec<Float>,
    val lid: FiniteAnimationSpec<Float>,
    val photo: FiniteAnimationSpec<Float>
)

@Composable
internal fun rememberTrashMotion(): TrashMotion {
    val scheme = MaterialTheme.motionScheme
    return remember(scheme) { TrashMotion(scheme.defaultSpatialSpec(), scheme.fastSpatialSpec(), scheme.slowSpatialSpec()) }
}

private class Flight(val source: TrashSource, val delayMs: Long, val turn: Float) {
    // 0 is in the grid, 1 inside the can. The bounds end the animation on arrival, without a spring's settling.
    val progress = Animatable(0f).apply { updateBounds(0f, 1f) }
}

/**
 * Throws the photos of a grid into a trash can that pops up from behind a button, and takes them out again. The grid
 * clips its items, so the can and the flying photos are drawn by [trashOverlay] on a common parent, from the
 * recordings made by [trashSource].
 */
@Stable
internal class PhotoTrashState(isEmptied: Boolean) {
    /** The grid draws nothing while this is set: its photos are in the air, or in the can. */
    var isEmptied by mutableStateOf(isEmptied)
        private set
    private var flights by mutableStateOf(emptyList<Flight>())

    // 0 is hidden behind the button, 1 standing on it.
    private val rise = Animatable(if (isEmptied) 1f else 0f).apply { updateBounds(lowerBound = 0f) }
    // 0 is shut, which ends the closing right away; opening may swing too far.
    private val lid = Animatable(0f).apply { updateBounds(lowerBound = 0f) }
    private val squash = Animatable(0f)

    val sources = HashMap<String, TrashSource>()
    var overlay: LayoutCoordinates? = null
    var grid: LayoutCoordinates? = null
    var button: LayoutCoordinates? = null

    /**
     * Throws away the photos with these [visibleIds], nearest first. The others just disappear. Photos still on
     * their way back turn around.
     */
    suspend fun throwAway(visibleIds: List<String>, motion: TrashMotion) {
        if (!isEmptied) {
            flights = createFlights(visibleIds)
            if (flights.isEmpty()) return
            isEmptied = true
        }
        if (flights.isEmpty()) return
        coroutineScope {
            val canScope = this
            launch { rise.animateTo(1f, motion.can) }
            // Not waited for: closing the lid takes over if it is still swinging.
            launch {
                pause(LID_DELAY_MS)
                lid.animateTo(1f, motion.lid)
            }
            coroutineScope {
                flights.forEach { flight ->
                    launch {
                        pause(PHOTOS_DELAY_MS + flight.delayMs)
                        flight.progress.animateTo(1f, motion.photo)
                        canScope.hit(PHOTO_IMPACT, motion)
                    }
                }
            }
            lid.animateTo(0f, motion.lid)
            hit(LID_IMPACT, motion)
        }
    }

    /** Puts the photos back in the grid, from wherever they are, and takes the can away. */
    suspend fun bringBack(motion: TrashMotion) {
        if (!isEmptied && rise.value <= 0f) return
        coroutineScope {
            if (flights.isNotEmpty()) launch { lid.animateTo(1f, motion.lid) }
            coroutineScope {
                flights.forEach { flight ->
                    launch {
                        // Those already inside wait for the lid.
                        if (flight.progress.value >= 1f) pause(LID_DELAY_MS + flight.delayMs)
                        flight.progress.animateTo(0f, motion.photo)
                    }
                }
            }
            flights = emptyList()
            isEmptied = false
            lid.animateTo(0f, motion.lid)
            hit(LID_IMPACT, motion)
            rise.animateTo(0f, motion.can)
        }
    }

    private fun CoroutineScope.hit(impact: Float, motion: TrashMotion) {
        launch { squash.animateTo(0f, motion.lid, initialVelocity = impact) }
    }

    /** delay() ignores the system's animation speed, so it is scaled here: no waiting with animations off. */
    private suspend fun pause(millis: Long) {
        val durationScale = currentCoroutineContext()[MotionDurationScale]?.scaleFactor ?: 1f
        delay((millis * durationScale).toLong().milliseconds)
    }

    private fun createFlights(visibleIds: List<String>): List<Flight> {
        val overlay = overlay?.takeIf { it.isAttached } ?: return emptyList()
        val button = button?.takeIf { it.isAttached } ?: return emptyList()
        val can = overlay.localBoundingBoxOf(button, clipBounds = false).topCenter
        val step = trashStaggerStep(visibleIds.size)
        return visibleIds
            .mapNotNull { id ->
                val source = sources[id] ?: return@mapNotNull null
                val coordinates = source.coordinates?.takeIf { it.isAttached } ?: return@mapNotNull null
                source to overlay.localBoundingBoxOf(coordinates, clipBounds = false).center - can
            }
            .sortedBy { (_, distance) -> distance.getDistanceSquared() }
            .mapIndexed { index, (source, distance) ->
                val direction = if (distance.x < 0f) 1f else -1f
                Flight(source, delayMs = index * step, turn = direction * (50f + index * 37 % 60))
            }
    }

    fun DrawScope.drawTrash(colors: TrashCanColors) {
        if (rise.value <= 0f && flights.isEmpty()) return
        val overlay = overlay?.takeIf { it.isAttached } ?: return
        val grid = grid?.takeIf { it.isAttached } ?: return
        val button = button?.takeIf { it.isAttached } ?: return
        val buttonBounds = overlay.localBoundingBoxOf(button, clipBounds = false)
        val gridBounds = overlay.localBoundingBoxOf(grid)

        inCan(buttonBounds.topCenter) { drawTrashCanBack(colors) }
        flights.forEach { drawFlight(it, overlay, gridBounds, floor = buttonBounds.topCenter) }
        inCan(buttonBounds.topCenter) { drawTrashCanFront(colors, lid.value.coerceAtLeast(0f)) }
    }

    private fun DrawScope.inCan(floor: Offset, draw: DrawScope.() -> Unit) {
        val sunken = (1f - rise.value.coerceIn(0f, 1f)) * TrashCan.height.toPx()
        // Shooting up too far stretches the can instead of lifting it off the button.
        val stretch = rise.value.coerceAtLeast(1f)
        clipRect(bottom = floor.y) {
            withTransform({
                translate(floor.x, floor.y + sunken)
                scale(1f + squash.value, stretch * (1f - squash.value), pivot = Offset.Zero)
            }) { draw() }
        }
    }

    private fun DrawScope.drawFlight(flight: Flight, overlay: LayoutCoordinates, gridBounds: Rect, floor: Offset) {
        val progress = flight.progress.value
        val layer = flight.source.layer
        val coordinates = flight.source.coordinates
        if (progress >= 1f || layer.isReleased || coordinates?.isAttached != true) return

        val half = layer.size.toSize().center
        val start = overlay.localPositionOf(coordinates, Offset.Zero) + half
        val bodyHeight = TrashCan.bodyHeight.toPx()
        // A hop over the rim, coming down straight into the can.
        val peak = Offset(floor.x, min(start.y, floor.y - bodyHeight) - 72.dp.toPx())
        // Just deep enough to be out of sight, so the lid doesn't wait for a fall nobody sees.
        val end = Offset(floor.x, floor.y - bodyHeight * 0.6f)
        val center = lerp(lerp(start, peak, progress), lerp(peak, end, progress), progress)
        // Small enough to fit through the opening before it gets there.
        val endScale = TrashCan.width.toPx() * 0.5f / layer.size.width
        val scale = lerp(1f, endScale, (progress * 1.3f).coerceAtMost(1f))
        // Photos cut off by the grid's edge come out from under it.
        val release = (progress * 4f).coerceAtMost(1f)
        clipRect(
            top = lerp(gridBounds.top, 0f, release),
            bottom = lerp(gridBounds.bottom, floor.y, release)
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

@Composable
internal fun rememberTrashSource(state: PhotoTrashState, id: String): TrashSource {
    val layer = rememberGraphicsLayer()
    val source = remember(layer) { TrashSource(layer) }
    DisposableEffect(state, id, source) {
        state.sources[id] = source
        onDispose { state.sources.remove(id, source) }
    }
    return source
}

/** Records what the photo draws, so it can also be drawn outside the grid. */
internal fun Modifier.trashSource(source: TrashSource): Modifier = this
    .onPlaced { source.coordinates = it }
    .drawWithContent {
        source.layer.record { this@drawWithContent.drawContent() }
        drawLayer(source.layer)
    }

/** On the grid that holds the photos. */
internal fun Modifier.trashGrid(state: PhotoTrashState): Modifier = this
    .onPlaced { state.grid = it }
    .drawWithContent { if (!state.isEmptied) drawContent() }

/** On the button the can stands on. */
internal fun Modifier.trashFloor(state: PhotoTrashState): Modifier = onPlaced { state.button = it }

/** On a parent of both the grid and the button: draws the can and the flying photos above its content. */
internal fun Modifier.trashOverlay(state: PhotoTrashState, colors: TrashCanColors): Modifier = this
    .onPlaced { state.overlay = it }
    .drawWithContent {
        drawContent()
        with(state) { drawTrash(colors) }
    }
