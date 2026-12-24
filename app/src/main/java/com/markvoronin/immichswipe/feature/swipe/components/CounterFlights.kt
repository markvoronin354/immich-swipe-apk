package com.markvoronin.immichswipe.feature.swipe.components

import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.AbsoluteAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.lerp
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp
import coil3.compose.AsyncImage
import coil3.request.CachePolicy
import coil3.request.ImageRequest
import coil3.request.crossfade
import coil3.size.Precision
import com.markvoronin.immichswipe.core.SwipeAction
import com.markvoronin.immichswipe.domain.model.Asset
import com.markvoronin.immichswipe.feature.swipe.SwipeDecision
import com.markvoronin.immichswipe.feature.swipe.SwipeUiState

private const val MAX_FLIGHTS = 3
private val FlightSize = 72.dp

/** The two counts in the swipe header. */
internal enum class HeaderCount { DELETED, KEPT }

private val SwipeDecision.headerCount: HeaderCount
    get() = if (this == SwipeDecision.DELETE) HeaderCount.DELETED else HeaderCount.KEPT

/** The count a swipe with this action adds to, or null when it doesn't sort the photo. */
internal val SwipeAction.headerCount: HeaderCount?
    get() = when (this) {
        SwipeAction.DELETE -> HeaderCount.DELETED
        SwipeAction.KEEP, SwipeAction.ARCHIVE, SwipeAction.LOCK, SwipeAction.FAVORITE -> HeaderCount.KEPT
        SwipeAction.UNDO, SwipeAction.DETAILS, SwipeAction.ALBUM, SwipeAction.RATING -> null
    }

/** One photo on its way to [target]. [start] is where it left the deck, or null for the deck's center. */
internal class CounterFlight(
    val asset: Asset,
    val target: HeaderCount,
    val rotation: Int,
    val start: Offset?,
    // False when the photo was already in this count, so its landing changes nothing.
    val isNewToCount: Boolean
)

/** The swiped photos flying from the deck into the header's counts, drawn by [CounterFlightOverlay]. */
@Stable
internal class CounterFlightState {
    var flights by mutableStateOf(emptyList<CounterFlight>())
        private set
    private val landings = mutableStateMapOf<HeaderCount, Int>()

    var overlay: LayoutCoordinates? = null
    var deck: LayoutCoordinates? = null
    val targets = HashMap<HeaderCount, LayoutCoordinates>()

    /**
     * Call right before [action] is performed on the current photo of [uiState]. [start] is where on the deck the
     * photo's center is. Undo calls back the photo it restores. Nothing flies when the setting is off, or for the
     * photo that finishes the album; its count then changes right away.
     */
    fun onAction(uiState: SwipeUiState, action: SwipeAction, start: Offset? = null) {
        if (action == SwipeAction.UNDO) {
            val undoneId = uiState.history.lastOrNull()
            flights = flights.filterNot { it.asset.id == undoneId }
            return
        }
        if (!uiState.flyingPhotosEnabled) return
        val target = action.headerCount ?: return
        val asset = uiState.currentAsset ?: return
        // The finished screen takes over after the last photo, with an animation of its own.
        val isLast = (uiState.currentIndex + 1 until uiState.assets.size).all { uiState.assets[it].id in uiState.decisions }
        if (isLast) return
        val flight = CounterFlight(
            asset = asset,
            target = target,
            rotation = uiState.getRotation(asset.id),
            start = start,
            isNewToCount = uiState.decisions[asset.id]?.headerCount != target
        )
        flights = (flights.filterNot { it.asset.id == asset.id } + flight).takeLast(MAX_FLIGHTS)
    }

    fun land(flight: CounterFlight) {
        if (flight !in flights) return
        flights = flights - flight
        landings[flight.target] = landingsIn(flight.target) + 1
    }

    /** How many photos have landed in [target] so far; the badge bumps each time it goes up. */
    fun landingsIn(target: HeaderCount): Int = landings[target] ?: 0

    /** The number to show for [count]: photos still in the air are left out until they land. */
    fun landedCount(target: HeaderCount, count: Int, decisions: Map<String, SwipeDecision>): Int =
        // The decision is checked because a flight can start just before its swipe reaches the state.
        count - flights.count { it.target == target && it.isNewToCount && decisions[it.asset.id]?.headerCount == target }
}

/** Fills a common parent of the header and the deck, above both. It takes no touches. */
@Composable
internal fun CounterFlightOverlay(state: CounterFlightState, baseUrl: String, modifier: Modifier = Modifier) {
    Box(modifier = modifier.fillMaxSize().onPlaced { state.overlay = it }) {
        state.flights.forEach { flight ->
            key(flight) {
                FlyingPhoto(flight, state, baseUrl.removeSuffix("/"), Modifier.align(AbsoluteAlignment.TopLeft))
            }
        }
    }
}

@Composable
private fun FlyingPhoto(flight: CounterFlight, state: CounterFlightState, baseUrl: String, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val spec = MaterialTheme.motionScheme.slowSpatialSpec<Float>()
    // Bounded, so the spring ends the moment it arrives instead of bouncing past the badge.
    val progress = remember { Animatable(0f).apply { updateBounds(0f, 1f) } }
    LaunchedEffect(flight) {
        progress.animateTo(1f, spec)
        state.land(flight)
    }

    Box(
        modifier = modifier
            .size(FlightSize)
            .graphicsLayer {
                val now = progress.value
                val overlay = state.overlay?.takeIf { it.isAttached }
                val deck = state.deck?.takeIf { it.isAttached }
                val target = state.targets[flight.target]?.takeIf { it.isAttached }
                if (overlay == null || deck == null || target == null) {
                    alpha = 0f
                    return@graphicsLayer
                }
                val deckBounds = overlay.localBoundingBoxOf(deck, clipBounds = false)
                val targetBounds = overlay.localBoundingBoxOf(target, clipBounds = false)

                // A swiped card has left the screen by now, so its photo comes back in from the edge it left by.
                val exit = flight.start?.let { deckBounds.topLeft + it } ?: deckBounds.center
                val start = Offset(
                    exit.x.coerceIn(0f, overlay.size.width.toFloat()),
                    exit.y.coerceIn(deckBounds.top, deckBounds.bottom)
                )
                val end = targetBounds.center
                // Sideways first, then up into the badge.
                val bend = Offset((start.x + end.x) / 2, start.y)
                val center = lerp(lerp(start, bend, now), lerp(bend, end, now), now)

                translationX = center.x - size.width / 2
                translationY = center.y - size.height / 2
                val scale = lerp(1f, targetBounds.width / size.width, now)
                scaleX = scale
                scaleY = scale
                alpha = (now * 8f).coerceAtMost(1f)
                shape = RoundedCornerShape(16.dp)
                clip = true
            }
            .background(MaterialTheme.colorScheme.surfaceContainerHighest)
    ) {
        if (baseUrl.isNotEmpty()) {
            val request = remember(flight, baseUrl) {
                ImageRequest.Builder(context)
                    .data("$baseUrl/api/assets/${flight.asset.id}/thumbnail?format=WEBP&size=preview&edited=true")
                    // The card's own image, so it is there from the first frame. Read only: a copy at this size, or a
                    // still of a GIF, must not take the card's place in the cache.
                    .memoryCacheKey("${flight.asset.id}-preview")
                    .memoryCachePolicy(CachePolicy.READ_ONLY)
                    .crossfade(false)
                    .precision(Precision.INEXACT)
                    .build()
            }
            AsyncImage(
                model = request,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer { rotationZ = flight.rotation.toFloat() }
            )
        }
    }
}
