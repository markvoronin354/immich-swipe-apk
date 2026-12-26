package com.markvoronin.immichswipe.ui.theme

import android.graphics.Matrix
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.ImageShader
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.node.GlobalPositionAwareModifierNode
import androidx.compose.ui.node.LayoutAwareModifierNode
import androidx.compose.ui.node.ModifierNodeElement
import androidx.compose.ui.node.TraversableNode
import androidx.compose.ui.node.findNearestAncestor
import androidx.compose.ui.node.requireLayoutCoordinates
import androidx.compose.ui.platform.InspectorInfo
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.toSize
import com.markvoronin.immichswipe.core.util.blurred
import com.markvoronin.immichswipe.core.util.shrunkTowards
import kotlin.math.roundToInt

/*
 * What makes the glass frosted: a pane on the page shows the page's background blurred. The background stands still, so
 * it is blurred only once, and each pane draws the part that is behind it. A pane on another pane has nothing to blur.
 */

/** The blurred page of one background in one set of colors. [draw] is given the size of the page and draws it sharp. */
internal class PageFrost(private val draw: DrawScope.() -> Unit) {
    private var image: ImageBitmap? = null
    private var pageSize = Size.Zero

    fun image(size: Size, density: Density): ImageBitmap =
        image?.takeIf { pageSize == size } ?: density.blurredPage(size).also {
            image = it
            pageSize = size
        }

    private fun Density.blurredPage(size: Size): ImageBitmap {
        val width = (size.width / RenderShrink).roundToInt().coerceAtLeast(1)
        val height = (size.height / RenderShrink).roundToInt().coerceAtLeast(1)
        val page = renderImage(width, height, drawnSize = size, draw = draw).asAndroidBitmap()
        val small = page.shrunkTowards((width / 2.5f).toInt(), (height / 2.5f).toInt())
        // Three box blurs of radius r are about as soft as a Gaussian one of r + 0.5.
        val radius = (FrostSoftness.toPx() * small.width / size.width - 0.5f).roundToInt().coerceAtLeast(1)
        return small.blurred(radius).asImageBitmap()
    }
}

private const val RenderShrink = 4f
private val FrostSoftness = 10.dp

/** Where a pane is on the page, for it to draw the blurred page behind itself. */
internal class FrostSpot {
    private var page by mutableStateOf<PageNode?>(null)
    private var position by mutableStateOf(Offset.Zero)

    fun update(page: PageNode?, position: Offset) {
        this.page = page
        this.position = position
    }

    /** Fills the [outline], which is at [offset] in what this was put on. Draws nothing if there is nothing to blur. */
    fun DrawScope.drawFrost(outline: Outline, alpha: Float = 1f, offset: Offset = Offset.Zero) {
        val page = page ?: return
        val frost = page.frost ?: return
        if (alpha <= 0f || page.size.width == 0 || page.size.height == 0) return
        val image = frost.image(page.size.toSize(), this)
        val shader = ImageShader(image)
        shader.setLocalMatrix(Matrix().apply {
            setScale(page.size.width / image.width.toFloat(), page.size.height / image.height.toFloat())
            postTranslate(-position.x - offset.x, -position.y - offset.y)
        })
        drawOutline(outline, ShaderBrush(shader), alpha)
    }
}

private object GlassLayer

/** Marks what is drawn here as the page for the panes on it, with the [frost] they show, if any. */
internal fun Modifier.frostSource(frost: PageFrost?): Modifier = this then PageElement(frost)

/** Marks what is drawn here as a pane, and keeps the [spot] up to date if it needs one. */
internal fun Modifier.frostSpot(spot: FrostSpot? = null): Modifier = this then PaneElement(spot)

private data class PageElement(val frost: PageFrost?) : ModifierNodeElement<PageNode>() {
    override fun create() = PageNode(frost)

    override fun update(node: PageNode) {
        node.frost = frost
    }

    override fun InspectorInfo.inspectableProperties() {
        name = "frostSource"
    }
}

internal class PageNode(frost: PageFrost?) : Modifier.Node(), TraversableNode, LayoutAwareModifierNode {
    override val traverseKey: Any get() = GlassLayer
    var frost by mutableStateOf(frost)
    var size by mutableStateOf(IntSize.Zero)
        private set

    override fun onRemeasured(size: IntSize) {
        this.size = size
    }
}

private data class PaneElement(val spot: FrostSpot?) : ModifierNodeElement<PaneNode>() {
    override fun create() = PaneNode(spot)

    override fun update(node: PaneNode) {
        node.spot = spot
    }

    override fun InspectorInfo.inspectableProperties() {
        name = "frostSpot"
    }
}

private class PaneNode(var spot: FrostSpot?) : Modifier.Node(), TraversableNode, GlobalPositionAwareModifierNode {
    override val traverseKey: Any get() = GlassLayer

    override fun onGloballyPositioned(coordinates: LayoutCoordinates) {
        val spot = spot ?: return
        // Not the page if there is another pane in between. None at all in a dialog, which is a window of its own.
        val page = findNearestAncestor(GlassLayer) as? PageNode
        spot.update(page, page?.requireLayoutCoordinates()?.localPositionOf(coordinates, Offset.Zero) ?: Offset.Zero)
    }

    override fun onDetach() {
        spot?.update(null, Offset.Zero)
    }
}
