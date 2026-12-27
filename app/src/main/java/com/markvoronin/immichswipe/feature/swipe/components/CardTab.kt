package com.markvoronin.immichswipe.feature.swipe.components

import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.coerceAtLeast
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.offset
import com.markvoronin.immichswipe.core.IconPosition
import com.markvoronin.immichswipe.ui.theme.EdgeFade
import com.markvoronin.immichswipe.ui.theme.floating

/**
 * A button that is a part of a neumorphic card, growing out of its edge. Each side is the distance from the button's touch
 * target in to the tab's side, negative where the tab runs on past the card's edge. The card cuts it off there, which
 * leaves that side without a corner, a rim or a shadow, and rounds the tab in the card's own corner.
 */
@Immutable
internal data class CardTab(val start: Dp, val top: Dp, val end: Dp, val bottom: Dp)

/** The tab a button of a neumorphic card is drawn as. */
internal val LocalCardTab = compositionLocalOf { cardTab(IconPosition.TOP_LEFT) }

// Enough to hide a tab's outer corners and the shadow around them.
private val EdgeReach = 40.dp

/**
 * The tab of the button at [index] out of [count] in the stack at [corner], with [gap] between it and its neighbours. The
 * last one of a stack that [spans] the card grows out of the edge across from the corner as well.
 */
internal fun cardTab(
    corner: IconPosition,
    index: Int = 0,
    count: Int = 1,
    horizontal: Boolean = false,
    gap: Dp = 0.dp,
    spans: Boolean = false
): CardTab {
    val atTop = corner == IconPosition.TOP_LEFT || corner == IconPosition.TOP_RIGHT
    val atStart = corner == IconPosition.TOP_LEFT || corner == IconPosition.BOTTOM_LEFT
    fun side(onEdge: Boolean, hasNeighbour: Boolean) = when {
        hasNeighbour -> gap / 2
        onEdge -> -EdgeReach
        else -> SolidButtonInset
    }
    val hasPrevious = index > 0
    val hasNext = index < count - 1
    return CardTab(
        start = side(atStart || spans && horizontal, horizontal && hasPrevious),
        top = side(atTop || spans && !horizontal, !horizontal && hasPrevious),
        end = side(!atStart || spans && horizontal, horizontal && hasNext),
        bottom = side(!atTop || spans && !horizontal, !horizontal && hasNext)
    )
}

/** Draws [tab] behind the content and clips to it. The content gets the part of the tab inside the card. */
@Composable
internal fun Modifier.cardTabSurface(tab: CardTab): Modifier {
    val shape = RoundedCornerShape(cardPhotoCorner())
    return layout { measurable, constraints ->
        val start = tab.start.roundToPx()
        val top = tab.top.roundToPx()
        val horizontal = start + tab.end.roundToPx()
        val vertical = top + tab.bottom.roundToPx()
        val placeable = measurable.measure(constraints.offset(-horizontal, -vertical))
        layout(placeable.width + horizontal, placeable.height + vertical) { placeable.placeRelative(start, top) }
    }
        .floating(shape, tab.pastEdge())
        .clip(shape)
}

/** Keeps content clear of the part of a [cardTabSurface] past the card's edge. */
internal fun Modifier.insideCard(tab: CardTab): Modifier = with(tab.pastEdge()) { padding(start, top, end, bottom) }

/** How far each side runs past the card's edge, where the tab's relief has to be gone. */
internal fun CardTab.pastEdge() = EdgeFade(
    start = (-start).coerceAtLeast(0.dp),
    top = (-top).coerceAtLeast(0.dp),
    end = (-end).coerceAtLeast(0.dp),
    bottom = (-bottom).coerceAtLeast(0.dp)
)

/** Centers content in the visible part of [tab], for a button whose tab is drawn by the stack it is in. */
internal fun Modifier.centeredIn(tab: CardTab): Modifier = padding(
    start = tab.start.coerceAtLeast(0.dp),
    top = tab.top.coerceAtLeast(0.dp),
    end = tab.end.coerceAtLeast(0.dp),
    bottom = tab.bottom.coerceAtLeast(0.dp)
)
