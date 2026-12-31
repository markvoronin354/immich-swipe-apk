package com.markvoronin.immichswipe.feature.home.components

import androidx.compose.foundation.lazy.LazyListItemInfo
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.markvoronin.immichswipe.feature.common.RiseDistance
import com.markvoronin.immichswipe.ui.theme.FrostSpot
import com.markvoronin.immichswipe.ui.theme.ReliefDepth
import com.markvoronin.immichswipe.ui.theme.frostSpot
import com.markvoronin.immichswipe.ui.theme.isGlass
import com.markvoronin.immichswipe.ui.theme.rememberSurfaceFactory

private const val HeaderKeyPrefix = "header_"

internal fun albumHeaderKey(sectionName: String) = HeaderKeyPrefix + sectionName

/** Where a section's card starts and ends in the list, in pixels. */
internal data class SectionSpan(val top: Float, val bottom: Float)

/** One item of the list as [sectionSpans] needs it. [topGap] is the empty space above a header. */
internal data class SectionItem(val isHeader: Boolean, val top: Float, val bottom: Float, val topGap: Float = 0f)

/**
 * Groups the [visible] items, in order, into one span per section. A section that goes on above the visible items is
 * extended by [overshoot], so that its card's rounded top stays out of sight; so is the last one if [goesOnBelow].
 */
internal fun sectionSpans(visible: List<SectionItem>, goesOnBelow: Boolean, overshoot: Float): List<SectionSpan> {
    val spans = mutableListOf<SectionSpan>()
    visible.forEachIndexed { index, item ->
        if (item.isHeader || index == 0) {
            val top = if (item.isHeader) item.top + item.topGap else item.top - overshoot
            spans += SectionSpan(top, item.bottom)
        } else {
            spans[spans.lastIndex] = spans.last().copy(bottom = item.bottom)
        }
    }
    if (goesOnBelow && spans.isNotEmpty()) {
        spans[spans.lastIndex] = spans.last().let { it.copy(bottom = it.bottom + overshoot) }
    }
    return spans
}

/**
 * In the neumorphic and glass styles, draws every section of the album list as one card behind its header and rows, which
 * the list lays out as separate items. [headerGap] is the space above each header but the first. A card rises into place
 * with its first item on screen, by the [progress] of that item's index.
 */
@Composable
internal fun Modifier.reliefSections(
    state: LazyListState,
    headerGap: Dp,
    sidePadding: Dp,
    progress: (itemIndex: Int) -> Float,
): Modifier {
    val surfaces = rememberSurfaceFactory() ?: return this
    val frost = remember { FrostSpot() }
    return (if (isGlass()) frostSpot(frost) else this).drawBehind {
        val layoutInfo = state.layoutInfo
        val origin = -layoutInfo.viewportStartOffset
        fun LazyListItemInfo.toSectionItem() = SectionItem(
            isHeader = (key as? String)?.startsWith(HeaderKeyPrefix) == true,
            top = (offset + origin).toFloat(),
            bottom = (offset + origin + size).toFloat(),
            topGap = if (index == 0) 0f else headerGap.toPx()
        )

        val visible = layoutInfo.visibleItemsInfo
        val items = visible.map { it.toSectionItem() }
        // Of the first item in each span.
        val spanIndices = visible.indices.filter { it == 0 || items[it].isHeader }.map { visible[it].index }
        val spans = sectionSpans(
            visible = items,
            goesOnBelow = visible.isNotEmpty() && visible.last().index < layoutInfo.totalItemsCount - 1,
            overshoot = 64.dp.toPx()
        )
        val side = sidePadding.toPx()
        spans.forEachIndexed { i, span ->
            val shown = progress(spanIndices[i])
            val top = span.top + (1f - shown) * RiseDistance.toPx()
            val cardSize = Size(size.width - 2 * side, span.bottom - span.top)
            if (cardSize.height > 0f && shown > 0f) {
                val card = surfaces.create(RoundedCornerShape(28.dp), cardSize, layoutDirection, this, ReliefDepth.HIGH)
                translate(side, top) {
                    with(frost) { drawFrost(card.outline, alpha = shown, offset = Offset(side, top)) }
                    with(card) { draw(alpha = shown) }
                }
            }
        }
    }
}
