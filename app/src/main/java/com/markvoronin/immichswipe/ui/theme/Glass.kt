package com.markvoronin.immichswipe.ui.theme

import android.graphics.Paint
import android.os.Build
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.toRect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.kyant.backdrop.Backdrop
import com.kyant.backdrop.BackdropEffectScope
import com.kyant.backdrop.backdrops.LayerBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import com.kyant.backdrop.drawBackdrop
import com.kyant.backdrop.effects.blur
import com.kyant.backdrop.effects.colorControls

/**
 * Whether this phone can blur what is behind the glass. Without it, a pane that would need blur is nearly solid. Turned
 * off inside a dialog that covers the screen, as only the main window can be blurred.
 */
val LocalBlurSupported = compositionLocalOf { Build.VERSION.SDK_INT >= Build.VERSION_CODES.S }

/** How much of the page's color is under a pane with sharp or busy content behind it, and under one with blurred content. */
internal const val SolidBaseAlpha = 0.97f
internal const val BlurredBaseAlpha = 0.84f

/** The same under a pane that has blurred content right behind it and only an icon on it. */
private const val FrostedBaseAlpha = 0.35f
internal const val ReadableBaseAlpha = 0.6f

/** Android 8 gets the shadow around a pane wrong if the pane is in a layer of its own, and leaves scraps of it at the corners. */
private val CanCutOutShadow = Build.VERSION.SDK_INT >= Build.VERSION_CODES.P

internal val RimWidth = 1.dp
private val FrostBlur = 16.dp

/** The shadow below a pane: it reaches [blur] far, [offset] lower than the pane itself. */
private class PaneShadow(val offset: Dp, val blur: Dp, val strength: Float)

private val ReliefDepth.shadow: PaneShadow
    get() = when (this) {
        ReliefDepth.LOW -> PaneShadow(1.5.dp, 5.dp, 0.6f)
        ReliefDepth.MEDIUM -> PaneShadow(3.dp, 10.dp, 0.8f)
        ReliefDepth.HIGH -> PaneShadow(7.dp, 18.dp, 1f)
    }

/**
 * Everything a pane is painted with. With a [face] color it isn't glass but a lit surface, glowing in that color.
 * With a [base] color, it hides more of what is behind it. If it [isTinted], the glass itself is colored. Without
 * [hasRim], the light on its edge is left for the caller to draw.
 */
internal class GlassPalette(
    val colors: GlassColors,
    val face: Color = Color.Unspecified,
    val base: Color = Color.Unspecified,
    val isTinted: Boolean = false,
    val hasRim: Boolean = true
) {
    val isLit = face != Color.Unspecified
    val shadow: Paint = tintPaint(colors.shadow)
    val halo: Paint? = if (isLit) tintPaint(face.copy(alpha = face.alpha * colors.haloAlpha)) else null
}

/** The glass counterpart of [Relief]: a see-through pane over the page, a lit surface, or, once sunken, a well. */
internal class GlassPane(
    shape: Shape,
    size: Size,
    layoutDirection: LayoutDirection,
    density: Density,
    private val depth: ReliefDepth,
    private val palette: GlassPalette
) : StyledSurface(shape, size, layoutDirection, density) {
    private val colors = palette.colors
    private val shadowOffset = with(density) { depth.shadow.offset.toPx() }
    private val shadowTile by lazy(LazyThreadSafetyMode.NONE) { outerTile(with(density) { depth.shadow.blur.toPx() }) }

    private val fill = if (palette.isLit) {
        Brush.verticalGradient(listOf(lerp(palette.face, Color.White, 0.1f), palette.face), startY = 0f, endY = size.height)
    } else if (palette.isTinted) {
        SolidColor(colors.tint)
    } else if (depth == ReliefDepth.HIGH) {
        faceBrush(colors, size)
    } else {
        glassGradient(size, 0f to colors.inner.first(), 1f to colors.inner.last())
    }
    private val rim by lazy(LazyThreadSafetyMode.NONE) { rimBrush(colors, size) }

    /** The pane with its shadow. */
    val area = with(density) { size.toRect().inflate((depth.shadow.offset + depth.shadow.blur * 2).toPx()) }
    val path: Path get() = outlinePath

    override fun DrawScope.draw(sunken: Float, alpha: Float) {
        if (alpha <= 0f || size.width < 1f || size.height < 1f) return
        if (sunken < 1f) drawPane((1f - sunken) * alpha)
        if (sunken > 0f) {
            drawOutline(outline, if (palette.isLit) lerp(palette.face, Color.Black, 0.03f) else colors.well, alpha = sunken * alpha)
        }
    }

    private fun DrawScope.drawPane(alpha: Float) {
        val halo = palette.halo.takeIf { depth != ReliefDepth.LOW }
        if (halo != null) drawTile(shadowTile, 0f, 0f, halo, alpha) else if (CanCutOutShadow) drawShadowAround(alpha)
        if (palette.base != Color.Unspecified) drawOutline(outline, palette.base, alpha = alpha)
        drawOutline(outline, fill, alpha = alpha)
        val rimAlpha = when {
            palette.isLit || !palette.hasRim -> 0f
            palette.isTinted -> 0.5f // On a color, light stands out more.
            depth == ReliefDepth.LOW -> 0.7f
            else -> 1f
        }
        if (rimAlpha > 0f) drawRim(alpha * rimAlpha)
    }

    /** Left out behind the pane itself, where it would show through. */
    fun DrawScope.drawShadowAround(alpha: Float = 1f) = clipPath(outlinePath, ClipOp.Difference) {
        drawTile(shadowTile, shadowOffset / 3, shadowOffset, palette.shadow, alpha * depth.shadow.strength)
    }

    override fun DrawScope.drawCastShadow() {
        if (CanCutOutShadow) drawShadowAround()
    }

    fun DrawScope.drawFace() = drawOutline(outline, fill)

    /** For a pane that is part of a larger one, the light runs across that one, which lies at [whole] seen from this one. */
    fun DrawScope.drawRim(alpha: Float = 1f, whole: Rect? = null) {
        val width = RimWidth.toPx()
        if (whole != null) {
            // The brush starts where the canvas does, so the canvas moves to the larger pane and the outline back.
            val outlineInWhole = Path().apply { addPath(outlinePath, -whole.topLeft) }
            translate(whole.left, whole.top) {
                clipPath(outlineInWhole) { drawPath(outlineInWhole, rimBrush(colors, whole.size), alpha, Stroke(width * 2)) }
            }
            return
        }
        val radius = (outline as? Outline.Rounded)?.let { cornerRadius() }
        if (radius != null) {
            val inset = Offset(width / 2, width / 2)
            val pane = this@GlassPane.size
            val inner = Size((pane.width - width).coerceAtLeast(0f), (pane.height - width).coerceAtLeast(0f))
            drawRoundRect(rim, inset, inner, CornerRadius((radius - width / 2).coerceAtLeast(0f)), alpha, Stroke(width))
        } else {
            clipPath(outlinePath) { drawOutline(outline, rim, alpha, Stroke(width * 2)) }
        }
    }
}

/** What a pane of [size] is filled with, over whatever is behind it. */
internal fun faceBrush(colors: GlassColors, size: Size): Brush {
    val (start, middle, end) = colors.face
    return glassGradient(size, 0f to start, 0.6f to middle, 1f to end)
}

/** The light on the edge of a pane of [size], brightest at the top left and picked up again at the bottom right. */
internal fun rimBrush(colors: GlassColors, size: Size): Brush {
    val stops = listOf(0f, 0.32f, 0.65f, 1f).zip(colors.rim)
    return glassGradient(size, *stops.toTypedArray())
}

/** Runs from the top left, where the light comes from, to the bottom right, at 140 degrees. */
private fun glassGradient(size: Size, vararg stops: Pair<Float, Color>): Brush =
    angledGradient(size, Offset(0.643f, 0.766f), *stops)

/** A gradient towards [direction], a vector of length 1, that is just long enough to span [size]. */
internal fun angledGradient(size: Size, direction: Offset, vararg stops: Pair<Float, Color>): Brush {
    val center = Offset(size.width / 2, size.height / 2)
    val half = direction * ((size.width * direction.x + size.height * direction.y) / 2)
    return Brush.linearGradient(*stops, start = center - half, end = center + half)
}

/** What goes under the face of a pane to keep text on it readable. Less is needed if what is behind it [isBlurred]. */
internal fun GlassColors.solidBase(isBlurred: Boolean): Color = page[1].copy(alpha = if (isBlurred) BlurredBaseAlpha else SolidBaseAlpha)

/**
 * In the glass style, a pane that text is readable on whatever is behind it, for menus and dialogs. [isBlurred] says
 * that this is blurred, so more of it can show through. Does nothing in the other styles.
 */
@Composable
internal fun Modifier.solidPane(shape: Shape, depth: ReliefDepth = ReliefDepth.HIGH, isBlurred: Boolean = false): Modifier {
    val colors = LocalGlassColors.current ?: return this
    val palette = remember(colors, isBlurred) {
        GlassPalette(colors, base = colors.solidBase(isBlurred))
    }
    return frostSpot().drawWithCache {
        val pane = GlassPane(shape, size, layoutDirection, this, depth, palette)
        onDrawBehind { with(pane) { draw() } }
    }
}

/** A surface over other content, which would show through [raised] glass. */
@Composable
internal fun Modifier.raisedOverContent(shape: Shape): Modifier = if (isGlass()) solidPane(shape) else raised(shape)

/**
 * What is recorded into the returned backdrop, for a [frostedPane] over it, or null if that wouldn't be blurred. Record
 * it with `layerBackdrop`, and only while the pane is showing, as everything in it is drawn twice.
 */
@Composable
internal fun rememberFrostBackdrop(): LayerBackdrop? {
    if (!isGlass() || !LocalBlurSupported.current) return null
    // The page isn't part of what is recorded.
    val page = MaterialTheme.colorScheme.background
    return rememberLayerBackdrop {
        drawRect(page)
        drawContent()
    }
}

/**
 * In the glass style, a pane that blurs the [backdrop] behind it, or is nearly solid without one. An [isReadable] one also
 * evens out the brightness of what is behind it, for small text.
 */
@Composable
internal fun Modifier.frostedPane(backdrop: Backdrop?, shape: Shape, isReadable: Boolean = false): Modifier {
    val colors = LocalGlassColors.current ?: return this
    if (backdrop == null) return solidPane(shape)
    val palette = remember(colors, isReadable) {
        GlassPalette(colors, base = colors.page[1].copy(alpha = if (isReadable) ReadableBaseAlpha else FrostedBaseAlpha))
    }
    val isDark = colors.page[1].luminance() <= 0.5f
    val effects: BackdropEffectScope.() -> Unit = {
        if (isReadable) colorControls(brightness = if (isDark) -0.2f else 0.2f, contrast = 0.6f, saturation = 1.2f)
        blur(FrostBlur.toPx())
    }
    return frostSpot().drawBackdrop(backdrop, shape = { shape }, highlight = null, shadow = null, effects = effects)
        .drawWithCache {
            val pane = GlassPane(shape, size, layoutDirection, this, ReliefDepth.HIGH, palette)
            onDrawBehind { with(pane) { draw() } }
        }
}
