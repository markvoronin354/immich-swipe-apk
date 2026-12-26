package com.markvoronin.immichswipe.ui.theme

import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffColorFilter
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
import androidx.compose.ui.geometry.isSimple
import androidx.compose.ui.geometry.toRect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.GraphicsLayerScope
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.addOutline
import androidx.compose.ui.graphics.asAndroidPath
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.takeOrElse
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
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
fun reliefContainerColor(standard: Color): Color = if (isNeumorphic()) Color.Transparent else standard

/**
 * In the neumorphic style, draws a surface standing out of the page behind the content; does nothing in the standard
 * style. [face] colors it, [sunken] pushes it into the page, from 0 to 1, and [alpha] fades it.
 */
@Composable
fun Modifier.raised(
    shape: Shape,
    depth: ReliefDepth = ReliefDepth.HIGH,
    face: Color = Color.Unspecified,
    alpha: () -> Float = { 1f },
    sunken: () -> Float = { 0f }
): Modifier {
    val colors = LocalReliefColors.current ?: return this
    return relief(shape, remember(colors, face) { ReliefPalette(colors, face) }, depth, alpha, sunken)
}

/** The opposite of [raised]: a surface sunk into the page. */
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
    val colors = LocalReliefColors.current ?: return this
    val palette = remember(colors) { ReliefPalette(colors) }
    return drawWithCache {
        val relief = Relief(shape, size, layoutDirection, this, depth, palette)
        onDrawBehind { with(relief) { drawCastShadow() } }
    }
}

/**
 * Like [raised], for a surface that slides around behind the content: it is at [bounds], less [inset] on each side.
 * It is kept inside the content's own bounds, so it squashes against the ends when it overshoots.
 */
@Composable
internal fun Modifier.raisedAt(shape: Shape, depth: ReliefDepth, face: Color, inset: Dp, bounds: () -> Rect?): Modifier {
    val colors = LocalReliefColors.current ?: return this
    val palette = remember(colors, face) { ReliefPalette(colors, face) }
    return drawWithCache {
        val limits = size.toRect().deflate(inset.toPx())
        var relief: Relief? = null
        onDrawBehind {
            val target = bounds()?.deflate(inset.toPx())?.intersect(limits)
            if (target != null && target.width >= 1f && target.height >= 1f) {
                val surface = relief?.takeIf { it.size == target.size }
                    ?: Relief(shape, target.size, layoutDirection, this, depth, palette).also { relief = it }
                translate(target.left, target.top) { with(surface) { draw() } }
            }
        }
    }
}


/** A [shape] in [color], which also stands out in the neumorphic style. */
@Composable
fun Modifier.raisedBackground(color: Color, shape: Shape, depth: ReliefDepth = ReliefDepth.LOW): Modifier =
    if (isNeumorphic()) raised(shape, depth, color) else background(color, shape)

/** A [shape] in [color], or one sunk into the page in the neumorphic style. */
@Composable
fun Modifier.pressedBackground(color: Color, shape: Shape, depth: ReliefDepth = ReliefDepth.MEDIUM): Modifier =
    if (isNeumorphic()) pressed(shape, depth) else background(color, shape)

/** The space between the tiles of a group. Neumorphic tiles need room for their relief. */
@Composable
@ReadOnlyComposable
fun tileGap(): Dp = if (isNeumorphic()) 12.dp else 3.dp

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
    if (!isNeumorphic()) return graphicsLayer(block)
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
fun reliefInset(): Dp = if (isNeumorphic()) 12.dp else 0.dp

/** The shape of a tile that is [connected] to its neighbours in the standard style only. */
@Composable
@ReadOnlyComposable
fun tileShape(connected: Shape): Shape = if (isNeumorphic()) RoundedCornerShape(20.dp) else connected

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
    val outerHighlight = tint(colors.highlight)
    val outerShadow = tint(colors.shadow)
    val castShadow = tint(Color.Black)
    val innerHighlight: Paint
    val innerShadow: Paint

    init {
        // A colored face gets its own light and shade: the page's white would wash it out.
        val tone = face.takeOrElse { Color.Black }.tone
        val isColored = face != Color.Unspecified
        faceStart = if (isColored) face.withTone(tone + 4f) else colors.faceStart
        faceEnd = if (isColored) face.withTone(tone - 5f) else colors.faceEnd
        sunkenFace = if (isColored) face else lerp(faceStart, faceEnd, 0.5f)
        innerHighlight = if (isColored) tint(face.withTone(tone + 12f)) else outerHighlight
        innerShadow = if (isColored) tint(face.withTone(tone - 22f)) else outerShadow
    }

    private fun tint(color: Color) = Paint(Paint.FILTER_BITMAP_FLAG).apply {
        colorFilter = PorterDuffColorFilter(color.toArgb(), PorterDuff.Mode.SRC_IN)
    }
}

private fun Modifier.relief(
    shape: Shape,
    palette: ReliefPalette,
    depth: ReliefDepth,
    alpha: () -> Float,
    sunken: () -> Float
) = drawWithCache {
    val relief = Relief(shape, size, layoutDirection, this, depth, palette)
    onDrawBehind { with(relief) { draw(sunken().coerceIn(0f, 1f), alpha().coerceIn(0f, 1f)) } }
}

/** A surface of one size, ready to be drawn raised, sunken, or anything between. */
internal class Relief(
    shape: Shape,
    val size: Size,
    layoutDirection: LayoutDirection,
    density: Density,
    depth: ReliefDepth,
    private val palette: ReliefPalette
) {
    private val outline = shape.createOutline(size, layoutDirection, density)
    private val outlinePath by lazy(LazyThreadSafetyMode.NONE) { Path().apply { addOutline(outline) } }
    private val offset = with(density) { depth.offset.toPx() }
    private val blur = with(density) { depth.blur.toPx() }

    /** The surface with everything it throws around itself. */
    val area = size.toRect().inflate(offset + blur * 2)

    private val outer by lazy(LazyThreadSafetyMode.NONE) {
        val radius = outline.cornerRadius()
        if (radius != null) {
            ReliefTiles.outer(size.width, size.height, radius, blur)
        } else {
            ReliefTiles.outer(outline.androidPath(), size.width, size.height, blur)
        }
    }
    private val innerShadow by lazy(LazyThreadSafetyMode.NONE) { inner(offset) }
    private val innerHighlight by lazy(LazyThreadSafetyMode.NONE) { inner(-offset) }
    private val raisedFace = Brush.linearGradient(
        colors = listOf(palette.faceStart, palette.faceEnd),
        start = Offset.Zero,
        end = Offset(size.width, size.height)
    )

    private fun inner(offset: Float): ReliefTile {
        val radius = outline.cornerRadius()
        return if (radius != null) {
            ReliefTiles.inner(size.width, size.height, radius, blur, offset)
        } else {
            ReliefTiles.inner(outline.androidPath(), size.width, size.height, blur, offset)
        }
    }

    fun DrawScope.draw(sunken: Float = 0f, alpha: Float = 1f) {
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

    /** A shadow on whatever is behind the surface, rather than on the page. */
    fun DrawScope.drawCastShadow() = drawTile(outer, offset, palette.castShadow, CastShadowAlpha)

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

    private fun DrawScope.drawTile(tile: ReliefTile, offset: Float, paint: Paint, alpha: Float) {
        paint.alpha = (alpha * 255).toInt()
        drawIntoCanvas { tile.draw(it.nativeCanvas, this@Relief.size.width, this@Relief.size.height, offset, paint) }
    }

    /** The radius shared by all corners, or null if this isn't such a rounded rectangle. */
    private fun Outline.cornerRadius(): Float? = when (this) {
        is Outline.Rectangle -> 0f
        is Outline.Rounded -> roundRect.topLeftCornerRadius.x.takeIf { roundRect.isSimple }
        is Outline.Generic -> null
    }

    private fun Outline.androidPath(): android.graphics.Path = when (this) {
        is Outline.Generic -> path
        is Outline.Rounded -> Path().apply { addRoundRect(roundRect) }
        is Outline.Rectangle -> Path().apply { addRect(rect) }
    }.asAndroidPath()
}
