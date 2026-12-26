package com.markvoronin.immichswipe.ui.theme

import android.graphics.Paint
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.toRect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.GraphicsLayerScope
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.takeOrElse
import androidx.compose.ui.layout.ScaleFactor
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.offset

/** How far a surface stands out of the page, or sinks into it. */
enum class ReliefDepth(internal val offset: Dp, internal val blur: Dp) {
    /** Badges and thumbnails. */
    LOW(1.5.dp, 4.dp),

    /** Buttons and chips. */
    MEDIUM(2.5.dp, 8.dp),

    /** Cards and bars. */
    HIGH(4.dp, 12.dp)
}

@Composable
@ReadOnlyComposable
fun isNeumorphic(): Boolean = LocalReliefColors.current != null

/** For the container color of a component behind which [raised] or [pressed] draws the surface. */
@Composable
@ReadOnlyComposable
fun reliefContainerColor(standard: Color): Color = if (hasOwnSurfaces()) Color.Transparent else standard

/**
 * Draws a surface behind the content: one standing out of the page in the neumorphic style, a pane in the glass style, and
 * nothing in the standard one. [face] colors it, [sunken] pushes it into the page, from 0 to 1, and [alpha] fades it.
 */
@Composable
fun Modifier.raised(
    shape: Shape,
    depth: ReliefDepth = ReliefDepth.HIGH,
    face: Color = Color.Unspecified,
    alpha: () -> Float = { 1f },
    sunken: () -> Float = { 0f }
): Modifier {
    val surfaces = rememberSurfaceFactory(face) ?: return this
    val isGlass = isGlass()
    // Nothing shows through a lit surface.
    val frost = remember(isGlass, face) { if (isGlass && face == Color.Unspecified) FrostSpot() else null }
    return (if (isGlass) frostSpot(frost) else this).drawWithCache {
        val surface = surfaces.create(shape, size, layoutDirection, this, depth)
        onDrawBehind {
            val strength = alpha().coerceIn(0f, 1f)
            frost?.run { drawFrost(surface.outline, strength) }
            with(surface) { draw(sunken().coerceIn(0f, 1f), strength) }
        }
    }
}

/** The opposite of [raised]: a surface sunk into the page, or a darker well in the glass style. */
@Composable
fun Modifier.pressed(
    shape: Shape,
    depth: ReliefDepth = ReliefDepth.HIGH,
    face: Color = Color.Unspecified
): Modifier = raised(shape, depth, face, sunken = { 1f })

/**
 * The shadow of a surface over a photo or a dimmed screen. No page catches the light there, so unlike a [raised] surface
 * it has no highlight, but its shadow falls the same way. Does nothing in the standard style.
 */
@Composable
internal fun Modifier.castShadow(shape: Shape, depth: ReliefDepth = ReliefDepth.MEDIUM): Modifier {
    val surfaces = rememberSurfaceFactory() ?: return this
    return drawWithCache {
        val surface = surfaces.create(shape, size, layoutDirection, this, depth)
        onDrawBehind { with(surface) { drawCastShadow() } }
    }
}

/**
 * Like [raised], for a surface that slides around behind the content: it is at [bounds], less [inset] on each side.
 * It is kept inside the content's own bounds, so it squashes against the ends when it overshoots. In the glass style it is
 * tinted glass whatever its [face], for content in [GlassColors.onTint].
 * [stretch] distorts what is drawn, which takes no new surface. The nearer an end, the more it does so away from it.
 */
@Composable
internal fun Modifier.raisedAt(
    shape: Shape,
    depth: ReliefDepth,
    face: Color,
    inset: Dp,
    stretch: () -> ScaleFactor,
    bounds: () -> Rect?
): Modifier {
    val surfaces = rememberSurfaceFactory(face, isTinted = true) ?: return this
    return drawWithCache {
        val limits = size.toRect().deflate(inset.toPx())
        var last: StyledSurface? = null
        onDrawBehind {
            val target = bounds()?.deflate(inset.toPx())?.intersect(limits)
            if (target != null && target.width >= 1f && target.height >= 1f) {
                val surface = last?.takeIf { it.size == target.size }
                    ?: surfaces.create(shape, target.size, layoutDirection, this, depth).also { last = it }
                val room = limits.width - target.width
                val towardsEnd = if (room > 0f) (target.left - limits.left) / room else 0.5f
                val pivot = Offset(target.width * towardsEnd, target.height / 2f)
                val (scaleX, scaleY) = stretch()
                translate(target.left, target.top) {
                    scale(scaleX, scaleY, pivot) { with(surface) { draw() } }
                }
            }
        }
    }
}

/** A [shape] in [color], which also stands out in the neumorphic style and is lit in the glass style. */
@Composable
fun Modifier.raisedBackground(color: Color, shape: Shape, depth: ReliefDepth = ReliefDepth.LOW): Modifier =
    if (hasOwnSurfaces()) raised(shape, depth, color) else background(color, shape)

/** A [shape] in [color], or one sunk into the page in the neumorphic and glass styles. */
@Composable
fun Modifier.pressedBackground(color: Color, shape: Shape, depth: ReliefDepth = ReliefDepth.MEDIUM): Modifier =
    if (hasOwnSurfaces()) pressed(shape, depth) else background(color, shape)

/** The space between the tiles of a group. Neumorphic and glass tiles need room for their shadows. */
@Composable
@ReadOnlyComposable
fun tileGap(): Dp = if (hasOwnSurfaces()) 12.dp else 3.dp

/**
 * Widens a scrolling container by [reliefInset] on both sides, so the edges it clips at leave the shadows of its items
 * whole. To be put back as the content padding.
 */
@Composable
fun Modifier.reliefBleed(): Modifier {
    val inset = reliefInset()
    if (inset == 0.dp) return this
    return layout { measurable, constraints ->
        val extra = (inset * 2).roundToPx()
        val placeable = measurable.measure(constraints.offset(horizontal = extra))
        layout(placeable.width - extra, placeable.height) { placeable.place(-extra / 2, 0) }
    }
}

/** A [graphicsLayer] for raised content: once translucent, a layer cuts the shadows reaching out of its bounds. */
@Composable
internal fun Modifier.reliefLayer(block: GraphicsLayerScope.() -> Unit): Modifier {
    if (!hasOwnSurfaces()) return graphicsLayer(block)
    return layout { measurable, constraints ->
        val inset = LayerInset.roundToPx()
        val placeable = measurable.measure(constraints.offset(horizontal = inset * 2, vertical = inset * 2))
        layout(placeable.width - inset * 2, placeable.height - inset * 2) { placeable.place(-inset, -inset) }
    }.graphicsLayer(block).padding(LayerInset)
}

private val LayerInset = 24.dp

private const val CastShadowAlpha = 0.4f
private const val GlassShadowAlpha = 0.22f

/** The room the shadows of raised items need at the edges of a scrolling container. */
@Composable
@ReadOnlyComposable
fun reliefInset(): Dp = if (hasOwnSurfaces()) 12.dp else 0.dp

/** The shape of a tile that is [connected] to its neighbours in the standard style only. */
@Composable
@ReadOnlyComposable
fun tileShape(connected: Shape): Shape = if (hasOwnSurfaces()) RoundedCornerShape(20.dp) else connected

/** 1 while [interactionSource] is pressed, 0 otherwise, animated between the two. */
@Composable
internal fun animateSunken(interactionSource: InteractionSource, isHeldDown: Boolean = false): State<Float> {
    val isPressed by interactionSource.collectIsPressedAsState()
    return animateFloatAsState(
        targetValue = if (isPressed || isHeldDown) 1f else 0f,
        animationSpec = MaterialTheme.motionScheme.fastEffectsSpec(),
        label = "sunken"
    )
}

/** Everything a relief is painted with. Only the face and what is thrown into it follow the face's color. */
internal class ReliefPalette(colors: ReliefColors, face: Color = Color.Unspecified) {
    val faceStart: Color
    val faceEnd: Color
    val sunkenFace: Color
    val outerHighlight = tintPaint(colors.highlight)
    val outerShadow = tintPaint(colors.shadow)
    val castShadow = tintPaint(Color.Black)
    val innerHighlight: Paint
    val innerShadow: Paint

    init {
        // A colored face gets its own light and shade: the page's white would wash it out.
        val tone = face.takeOrElse { Color.Black }.tone
        val isColored = face != Color.Unspecified
        faceStart = if (isColored) face.withTone(tone + 4f) else colors.faceStart
        faceEnd = if (isColored) face.withTone(tone - 5f) else colors.faceEnd
        sunkenFace = if (isColored) face else lerp(faceStart, faceEnd, 0.5f)
        innerHighlight = if (isColored) tintPaint(face.withTone(tone + 12f)) else outerHighlight
        innerShadow = if (isColored) tintPaint(face.withTone(tone - 22f)) else outerShadow
    }
}

/** A surface of the neumorphic style, standing out of the page or sunk into it. */
internal class Relief(
    shape: Shape,
    size: Size,
    layoutDirection: LayoutDirection,
    density: Density,
    depth: ReliefDepth,
    private val palette: ReliefPalette
) : StyledSurface(shape, size, layoutDirection, density) {
    private val offset = with(density) { depth.offset.toPx() }
    private val blur = with(density) { depth.blur.toPx() }

    /** The surface with everything it throws around itself. */
    val area = size.toRect().inflate(offset + blur * 2)

    private val outer by lazy(LazyThreadSafetyMode.NONE) { outerTile(blur) }
    private val innerShadow by lazy(LazyThreadSafetyMode.NONE) { inner(offset) }
    private val innerHighlight by lazy(LazyThreadSafetyMode.NONE) { inner(-offset) }
    private val raisedFace = Brush.linearGradient(
        colors = listOf(palette.faceStart, palette.faceEnd),
        start = Offset.Zero,
        end = Offset(size.width, size.height)
    )

    private fun inner(offset: Float): ReliefTile {
        val radius = cornerRadius()
        return if (radius != null) {
            ReliefTiles.inner(size.width, size.height, radius, blur, offset)
        } else {
            ReliefTiles.inner(androidPath(), size.width, size.height, blur, offset)
        }
    }

    override fun DrawScope.draw(sunken: Float, alpha: Float) {
        if (alpha <= 0f || size.width < 1f || size.height < 1f) return
        if (sunken < 1f) {
            drawSurroundings((1f - sunken) * alpha)
            drawOutline(outline, raisedFace, alpha = alpha)
        }
        if (sunken > 0f) {
            drawOutline(outline, palette.sunkenFace, alpha = sunken * alpha)
            drawTile(innerHighlight, 0f, palette.innerHighlight, sunken * alpha)
            drawTile(innerShadow, 0f, palette.innerShadow, sunken * alpha)
        }
    }

    /** Only the light and the shadow that the raised surface throws around itself. */
    fun DrawScope.drawSurroundings(alpha: Float = 1f) {
        drawTile(outer, -offset, palette.outerHighlight, alpha)
        drawTile(outer, offset, palette.outerShadow, alpha)
    }

    override fun DrawScope.drawCastShadow() = drawTile(outer, offset, palette.castShadow, CastShadowAlpha)

    /** The highlight of [drawSurroundings], left out behind the surface itself. */
    fun DrawScope.drawHighlightAround(alpha: Float) = clipPath(outlinePath, ClipOp.Difference) {
        drawTile(outer, -offset, palette.outerHighlight, alpha)
    }

    /** A lighter cast shadow, as dark as the one on the page, left out behind the surface itself as it may be see-through. */
    fun DrawScope.drawShadowAround() = clipPath(outlinePath, ClipOp.Difference) {
        drawTile(outer, offset, palette.castShadow, GlassShadowAlpha)
    }

    fun DrawScope.drawFace(brush: Brush) = drawOutline(outline, brush)

    /** A line of [width] along the inside of the surface's edge. */
    fun DrawScope.drawRim(brush: Brush, width: Dp) = clipPath(outlinePath) {
        drawOutline(outline, brush, style = Stroke(width.toPx() * 2))
    }

    private fun DrawScope.drawTile(tile: ReliefTile, offset: Float, paint: Paint, alpha: Float) =
        drawTile(tile, offset, offset, paint, alpha)
}
