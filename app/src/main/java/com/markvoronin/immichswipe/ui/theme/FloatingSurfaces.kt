package com.markvoronin.immichswipe.ui.theme

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.State
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.CacheDrawScope
import androidx.compose.ui.draw.DrawResult
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.center
import androidx.compose.ui.geometry.toRect
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.toSize

/**
 * The surfaces [floating] over a photo and the page behind it. The light they catch is painted on that page, so the photo
 * covers it and it only shows beside the photo. It fades with the surfaces, by [alpha] or by their slide's own. The page is
 * the inside of a raised card, whose rim is [rim] wide.
 */
@Stable
internal class FloatingSurfaces(val alpha: State<Float>, private val rim: Dp) {
    private val placed = mutableStateMapOf<Any, FloatingSurface>()
    private var page: LayoutCoordinates? = null
    var pageSize by mutableStateOf(IntSize.Zero)
        private set

    /** A small blurred copy of the page with its photo, which glass surfaces show. Null until then, and for a video. */
    var frost by mutableStateOf<ImageBitmap?>(null)

    /** How far the photo is zoomed in right now, for glass surfaces to show the part of it they are over. */
    var photoZoom by mutableStateOf<() -> PhotoZoom>({ PhotoZoom.None })

    val all: Collection<FloatingSurface> get() = placed.values

    /** For the page, which the surfaces are positioned in. */
    val pageModifier = Modifier.onPlaced { page = it }.onSizeChanged { pageSize = it }

    fun place(key: Any, shape: Shape, fade: EdgeFade, slide: SurfaceSlide?, coordinates: LayoutCoordinates) {
        val page = page?.takeIf { it.isAttached } ?: return
        val position = slide?.restingPosition(page, coordinates) ?: page.localPositionOf(coordinates, Offset.Zero)
        val surface = FloatingSurface(shape, Rect(position, coordinates.size.toSize()), fade, slide)
        // Everything drawn for a surface depends on it, so it's only touched for a change.
        if (placed[key] != surface) placed[key] = surface
    }

    /** Where the whole card lies, seen from the surface placed as [key], or null before that is known. */
    fun cardAround(key: Any, density: Density): Rect? {
        val position = placed[key]?.bounds?.topLeft ?: return null
        return Rect(-position, pageSize.toSize()).inflate(with(density) { rim.toPx() })
    }

    /** Where the page starts, seen from the surface placed as [key], or null before that is known. */
    fun pageOrigin(key: Any): Offset? = placed[key]?.bounds?.topLeft?.let { -it }

    fun remove(key: Any) {
        placed.remove(key)
    }
}

/** A photo drawn [scale] times as large about the center of its page, and then moved by [offset]. */
@Immutable
internal data class PhotoZoom(val scale: Float, val offset: Offset) {
    /** Where all of a page of [size] ends up. */
    fun placed(size: Size): Rect = Rect(size.center * (1f - scale) + offset, size * scale)

    companion object {
        val None = PhotoZoom(1f, Offset.Zero)
    }
}

/** [bounds] is where the surface lies at rest. If it can [slide] away, it may be somewhere else right now. */
internal data class FloatingSurface(val shape: Shape, val bounds: Rect, val fade: EdgeFade, val slide: SurfaceSlide? = null)

/**
 * For surfaces that slide away together. They are slow to draw, so they are drawn once, as they look at rest, and only
 * moved while they slide. [restModifier] is for a container that stays, and [modifier] for the one in it that slides. With
 * an [alpha], their light fades by that instead of with the other surfaces on the page.
 */
@Stable
internal class SurfaceSlide(val alpha: State<Float>? = null) {
    private var resting: LayoutCoordinates? = null
    private var sliding: LayoutCoordinates? = null

    /** How far the surfaces are from their place. */
    var offset by mutableStateOf(Offset.Zero)
        private set

    val restModifier = Modifier.onPlaced { resting = it }
    val modifier = Modifier.onPlaced { sliding = it }.onGloballyPositioned { coordinates ->
        resting?.takeIf { it.isAttached }?.let { offset = it.localPositionOf(coordinates, Offset.Zero) }
    }

    fun restingPosition(page: LayoutCoordinates, surface: LayoutCoordinates): Offset? {
        val resting = resting?.takeIf { it.isAttached } ?: return null
        val sliding = sliding?.takeIf { it.isAttached } ?: return null
        return page.localPositionOf(resting, sliding.localPositionOf(surface, Offset.Zero))
    }
}

/** The slide that the surfaces inside take part in. */
internal val LocalSurfaceSlide = compositionLocalOf<SurfaceSlide?> { null }

/** How far in from each of its sides a surface's relief has faded out. It is whole along a side of zero. */
@Immutable
internal data class EdgeFade(val start: Dp = 0.dp, val top: Dp = 0.dp, val end: Dp = 0.dp, val bottom: Dp = 0.dp) {
    companion object {
        val None = EdgeFade()
    }
}

internal val LocalFloatingSurfaces = compositionLocalOf<FloatingSurfaces?> { null }

// Lets a little of the photo through, and still sets the content apart from the brightest and darkest ones.
private const val GlassAlpha = 0.85f

// How much a glass surface hides of a video, which there is no such copy of.
private const val VideoCoverAlpha = 0.75f

// The distance over which an [EdgeFade] takes the relief from whole to gone.
private val FadeLength = 12.dp

/** Paints the light around the [surfaces] floating above, on their page or on anything that covers all of it. */
@Composable
internal fun Modifier.reliefOf(surfaces: FloatingSurfaces?): Modifier {
    val colors = LocalReliefColors.current
    if (colors == null || surfaces == null) return this
    val palette = remember(colors) { ReliefPalette(colors) }
    return drawWithCache {
        val highlights = surfaces.all.map { surface ->
            val relief = Relief(surface.shape, surface.bounds.size, layoutDirection, this, ReliefDepth.MEDIUM, palette)
            surface to kept(relief.area) {
                faded(surface.fade, relief.area, relief.size) { with(relief) { drawHighlightAround(1f) } }
            }
        }
        onDrawBehind {
            highlights.forEach { (surface, highlight) ->
                val position = surface.bounds.topLeft + (surface.slide?.offset ?: Offset.Zero)
                highlight.alpha = (surface.slide?.alpha ?: surfaces.alpha).value.coerceIn(0f, 1f)
                translate(position.x, position.y) { drawLayer(highlight) }
            }
        }
    }
}

/**
 * A surface over a photo, in the neumorphic and glass styles. A glass one is [frosted]; a neumorphic one is slightly see-through. It throws the same shadow on the photo as on the page beside
 * it, but only the page catches light, which [reliefOf] paints there.
 *
 * With a [fade], it is a part of the card that rises out of it. Its relief gives way at those sides, and its face goes on
 * with the card's own shading, so that the two meet without a seam.
 */
@Composable
internal fun Modifier.floating(shape: Shape, fade: EdgeFade = EdgeFade.None): Modifier {
    LocalGlassColors.current?.let { return frosted(it, shape, fade) }
    val colors = LocalReliefColors.current ?: return this
    val palette = remember(colors) { ReliefPalette(colors) }
    val face = listOf(colors.faceStart, colors.faceEnd).map { it.copy(alpha = GlassAlpha) }
    val surfaces = LocalFloatingSurfaces.current
    val key = remember { Any() }
    return trackedBy(surfaces, key, shape, fade)
        .drawWithCache {
            val relief = Relief(shape, size, layoutDirection, this, ReliefDepth.MEDIUM, palette)
            val lit = surfaces?.takeIf { fade != EdgeFade.None }?.cardAround(key, this) ?: size.toRect()
            val shading = Brush.linearGradient(face, start = lit.topLeft, end = lit.bottomRight)
            drawBehind(fade, relief.area) {
                with(relief) { drawFace(shading) }
                faded(fade, relief.area, relief.size) {
                    with(relief) {
                        drawShadowAround()
                        drawRim(GlassRim, 1.dp)
                    }
                }
            }
        }
}

/**
 * A glass surface over a photo. It shows a blurred copy of the card where the card itself is, so the two line up, also while
 * the photo is zoomed in or the surface slides away. With a [fade], its rim runs into the card's own, in the same light.
 */
@Composable
private fun Modifier.frosted(colors: GlassColors, shape: Shape, fade: EdgeFade): Modifier {
    val palette = remember(colors) { GlassPalette(colors) }
    val surfaces = LocalFloatingSurfaces.current
    val slide = LocalSurfaceSlide.current
    val key = remember { Any() }
    return trackedBy(surfaces, key, shape, fade)
        .drawWithCache {
            val pane = GlassPane(shape, size, layoutDirection, this, ReliefDepth.MEDIUM, palette)
            val frost = surfaces?.frost
            val origin = surfaces?.pageOrigin(key)
            val card = if (fade != EdgeFade.None) surfaces?.cardAround(key, this) else null
            val cover = colors.page[1].copy(alpha = VideoCoverAlpha)
            // Drawn anew for every move, unlike the rest of the surface, which stays the same.
            val behind: (DrawScope.() -> Unit)? = if (frost != null && origin != null) {
                {
                    val zoom = surfaces.photoZoom()
                    val position = origin - (slide?.offset ?: Offset.Zero) + zoom.placed(surfaces.pageSize.toSize()).topLeft
                    clipPath(pane.path) {
                        // Zoomed out, the photo's page no longer reaches the edges of the card.
                        if (zoom.scale < 1f) drawRect(colors.face[1].compositeOver(colors.page[1]))
                        withTransform({
                            translate(position.x, position.y)
                            scale(zoom.scale, zoom.scale, pivot = Offset.Zero)
                        }) {
                            drawImage(frost, dstSize = surfaces.pageSize, filterQuality = FilterQuality.High)
                        }
                    }
                }
            } else {
                null
            }
            drawBehind(fade, pane.area, behind) {
                if (behind == null) clipPath(pane.path) { drawRect(cover) }
                with(pane) { drawFace() }
                faded(fade, pane.area, pane.size) { with(pane) { drawShadowAround() } }
                with(pane) { drawRim(whole = card) }
            }
        }
}

/**
 * Draws a surface that covers [area] behind the content, over what is [behind] it. The mask of one with a [fade] is slow to
 * draw, and there are four of those on a card, so it is kept for the card to be dragged smoothly.
 */
private fun CacheDrawScope.drawBehind(
    fade: EdgeFade,
    area: Rect,
    behind: (DrawScope.() -> Unit)? = null,
    surface: DrawScope.() -> Unit
): DrawResult {
    val kept = if (fade != EdgeFade.None) kept(area, surface) else null
    return onDrawBehind {
        behind?.invoke(this)
        if (kept != null) drawLayer(kept) else surface()
    }
}

/** Draws [content], which covers [area] around a surface of [size], through a mask that takes it out towards the sides in [fade]. */
private fun DrawScope.faded(fade: EdgeFade, area: Rect, size: Size, content: DrawScope.() -> Unit) {
    if (fade == EdgeFade.None) return content()
    val length = FadeLength.toPx()
    val isLtr = layoutDirection == LayoutDirection.Ltr
    val left = (if (isLtr) fade.start else fade.end).toPx()
    val right = (if (isLtr) fade.end else fade.start).toPx()
    val top = fade.top.toPx()
    val bottom = fade.bottom.toPx()
    val mask = listOf(Color.Transparent, Color.Black)
    fun cut(brush: Brush) = drawRect(brush, area.topLeft, area.size, blendMode = BlendMode.DstIn)

    drawIntoCanvas { it.saveLayer(area, Paint()) }
    content()
    if (left > 0f) cut(Brush.horizontalGradient(mask, startX = left, endX = left + length))
    if (top > 0f) cut(Brush.verticalGradient(mask, startY = top, endY = top + length))
    if (right > 0f) cut(Brush.horizontalGradient(mask, startX = size.width - right, endX = size.width - right - length))
    if (bottom > 0f) cut(Brush.verticalGradient(mask, startY = size.height - bottom, endY = size.height - bottom - length))
    drawIntoCanvas { it.restore() }
}

// Only at the top left, where the light comes from, and faint: an outline all around would flatten the relief.
private val GlassRim = Brush.linearGradient(listOf(Color.White.copy(alpha = 0.1f), Color.Transparent))

@Composable
private fun Modifier.trackedBy(surfaces: FloatingSurfaces?, key: Any, shape: Shape, fade: EdgeFade): Modifier {
    if (surfaces == null) return this
    val slide = LocalSurfaceSlide.current
    DisposableEffect(surfaces) { onDispose { surfaces.remove(key) } }
    return onGloballyPositioned { surfaces.place(key, shape, fade, slide, it) }
}
