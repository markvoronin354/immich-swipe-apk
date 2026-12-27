package com.markvoronin.immichswipe.feature.swipe.components

import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideIn
import androidx.compose.animation.slideOut
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import com.markvoronin.immichswipe.core.IconPosition

/** How a card's controls come and go when a long press hides them: they slide past the card's edge, to where [away] says. */
@Composable
internal fun controlsSlideIn(away: (IntSize) -> IntOffset): EnterTransition =
    slideIn(MaterialTheme.motionScheme.slowSpatialSpec(), away)

@Composable
internal fun controlsSlideOut(away: (IntSize) -> IntOffset): ExitTransition =
    slideOut(MaterialTheme.motionScheme.slowSpatialSpec(), away)

@Composable
internal fun controlsFadeIn(): EnterTransition = fadeIn(MaterialTheme.motionScheme.slowEffectsSpec())

@Composable
internal fun controlsFadeOut(): ExitTransition = fadeOut(MaterialTheme.motionScheme.slowEffectsSpec())

/** For a pill near the card's top or bottom edge. Twice its height takes it past the edge with the space between them. */
internal fun pastEdge(size: IntSize, atTop: Boolean) = IntOffset(0, if (atTop) -2 * size.height else 2 * size.height)

/** For the buttons in a [corner], of [size] together: off to the side, or up or down if that is the shorter way for a row. */
internal fun pastCorner(size: IntSize, corner: IconPosition, isRtl: Boolean): IntOffset {
    val atTop = corner == IconPosition.TOP_LEFT || corner == IconPosition.TOP_RIGHT
    val atStart = corner == IconPosition.TOP_LEFT || corner == IconPosition.BOTTOM_LEFT
    return if (size.width > size.height) {
        IntOffset(0, if (atTop) -size.height else size.height)
    } else {
        IntOffset(if (atStart != isRtl) -size.width else size.width, 0)
    }
}
