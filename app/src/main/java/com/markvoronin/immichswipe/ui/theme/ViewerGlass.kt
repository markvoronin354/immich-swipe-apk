package com.markvoronin.immichswipe.ui.theme

import android.graphics.Bitmap
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.kyant.backdrop.Backdrop
import com.kyant.backdrop.BackdropEffectScope
import com.kyant.backdrop.drawBackdrop
import com.kyant.backdrop.effects.blur
import com.kyant.backdrop.effects.colorControls
import com.markvoronin.immichswipe.core.util.blur
import com.markvoronin.immichswipe.core.util.rgb
import com.markvoronin.immichswipe.core.util.shrunkTowards
import kotlin.math.roundToInt

/** The glass in a fullscreen viewer, which is dark in a light theme too, and leaves the colors to the photo. */
internal val ViewerGlassColors = GlassColors(
    page = List(3) { Color(0xFF141414) },
    lights = emptyList(),
    face = whites(0.14f, 0.065f, 0.085f),
    inner = whites(0.16f, 0.07f),
    well = Color.Black.copy(alpha = 0.3f),
    rim = whites(0.5f, 0.13f, 0.08f, 0.3f),
    shadow = Color.Black.copy(alpha = 0.34f),
    haloAlpha = 0.36f,
    tint = Color.Unspecified
)

/** Gives the controls in [content] the viewers' own glass. Changes nothing in the other styles. */
@Composable
internal fun ViewerGlass(content: @Composable () -> Unit) {
    if (isGlass()) CompositionLocalProvider(LocalGlassColors provides ViewerGlassColors, content = content) else content()
}

// How a pane evens out the photo that is blurred behind it, for white text on it.
internal const val ViewerBrightness = -0.2f
internal const val ViewerContrast = 0.6f
internal const val ViewerSaturation = 1.8f

/** How much a pane darkens the blurred photo behind it, and the media itself where that can't be blurred. */
internal const val ViewerBaseAlpha = 0.45f
internal const val ViewerCoverAlpha = 0.55f
private val ViewerBlur = 16.dp

/**
 * In the glass style, a pane over the photo that is recorded in [backdrop], which is blurred behind it. Without one it is
 * tinted dark instead. That is for videos, as they would have to be blurred again for every frame.
 */
@Composable
internal fun Modifier.viewerPane(backdrop: Backdrop?, shape: Shape): Modifier {
    if (!isGlass()) return this
    val blurred = backdrop.takeIf { LocalBlurSupported.current }
    val baseAlpha = if (blurred != null) ViewerBaseAlpha else ViewerCoverAlpha
    val palette = remember(baseAlpha) { GlassPalette(ViewerGlassColors, base = Color.Black.copy(alpha = baseAlpha)) }
    val effects: BackdropEffectScope.() -> Unit = {
        colorControls(brightness = ViewerBrightness, contrast = ViewerContrast, saturation = ViewerSaturation)
        blur(ViewerBlur.toPx())
    }
    val behind = if (blurred == null) this else drawBackdrop(blurred, shape = { shape }, highlight = null, shadow = null, effects = effects)
    return behind.drawWithCache {
        val pane = GlassPane(shape, size, layoutDirection, this, ReliefDepth.MEDIUM, palette)
        onDrawBehind { with(pane) { draw() } }
    }
}

/** For the glass style: glass in the given [tint], as strong as [alpha] says. */
@Composable
internal fun Modifier.tintedPane(shape: Shape, tint: Color, alpha: () -> Float): Modifier {
    val palette = remember(tint) { GlassPalette(ViewerGlassColors.copy(tint = tint), isTinted = true) }
    return drawWithCache {
        val pane = GlassPane(shape, size, layoutDirection, this, ReliefDepth.LOW, palette)
        onDrawBehind { with(pane) { draw(alpha = alpha().coerceIn(0f, 1f)) } }
    }
}

/** A status color as the tint of glass that white text is readable on. */
internal fun Color.asViewerTint(): Color = readableAt(47f).copy(alpha = 0.85f)

/** Lays an icon [button] of a viewer on a round pane, drawn by [pane], in the glass style. */
@Composable
internal fun OnRoundPane(pane: Modifier, size: Dp = 40.dp, button: @Composable () -> Unit) {
    if (!isGlass()) return button()
    Box(contentAlignment = Alignment.Center) {
        Box(Modifier.size(size).then(pane))
        button()
    }
}

private const val BackdropSize = 32
private const val BackdropBlur = 6

// The photo's own surroundings are kept darker than a page, for the photo to stand out from them.
private const val BackdropDim = 0.9f

/** A small, blurred and dark copy of this photo, to lie behind the photo itself. Takes too long for the main thread. */
internal fun Bitmap.toViewerBackdrop(): ImageBitmap {
    val small = shrunkTowards(BackdropSize, BackdropSize)
    val pixels = IntArray(small.width * small.height)
    small.getPixels(pixels, 0, small.width, 0, 0, small.width, small.height)
    val levels = photoLevels(pixels)
    for (i in pixels.indices) pixels[i] = pixels[i].asViewerBackdrop(levels)
    blur(pixels, small.width, small.height, BackdropBlur)
    return Bitmap.createBitmap(pixels, small.width, small.height, Bitmap.Config.ARGB_8888).asImageBitmap()
}

internal fun Int.asViewerBackdrop(levels: ClosedFloatingPointRange<Float> = 0f..1f): Int {
    val color = asBackdrop(isDark = true, levels)
    fun channel(shift: Int) = ((color shr shift and 0xFF) * BackdropDim).roundToInt()
    return rgb(channel(16), channel(8), channel(0))
}
