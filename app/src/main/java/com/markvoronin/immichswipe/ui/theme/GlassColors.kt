package com.markvoronin.immichswipe.ui.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.colorspace.ColorSpaces
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.lerp
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.min
import kotlin.math.sin

/**
 * What the glass style draws its surfaces with. A pane is a see-through [face] over the [page], with a [rim] that is
 * brightest at the top left, where the light comes from. The lists run from there to the bottom right.
 */
@Immutable
data class GlassColors(
    /** The gradient behind everything, and the soft [lights] on it. */
    val page: List<Color>,
    val lights: List<Color>,
    val face: List<Color>,
    /** For what lies on a pane, such as chips and knobs, which would get too bright with a [face] of its own. */
    val inner: List<Color>,
    /** For what is sunk into a pane, such as grooves and fields. */
    val well: Color,
    val rim: List<Color>,
    val shadow: Color,
    /** How strongly a lit surface glows in its own color. */
    val haloAlpha: Float,
    /** Laid over a [well], for what is chosen in it: the palette's own color, but still glass, with [onTint] on it. */
    val tint: Color
) {
    /** For text and icons on the [tint]. */
    val onTint: Color get() = Color.White
}

/** Set while the glass style is on; null in the other styles. */
val LocalGlassColors = compositionLocalOf<GlassColors?> { null }

@Composable
@ReadOnlyComposable
fun isGlass(): Boolean = LocalGlassColors.current != null

private val DarkPageTones = listOf(23f, 18f, 13.5f)
private val LightPageTones = listOf(95.5f, 92f, 89.5f)
private const val DarkPageChroma = 12f
private const val LightPageChroma = 8f

// An accent this colorful, or more, makes for a palette that isn't gray.
private const val VividChroma = 20f

// Neighbouring hues, for the lights to belong together in every palette.
private val LightHues = listOf(-0.8f, 0f, 0.8f)

/**
 * The same palette on glass. Every surface color becomes the opaque color that a pane has over the page, which suits
 * the components that don't draw a pane themselves. Text and status colors are readable at both ends of a pane.
 * With a [photoPage], the page has the colors of a photo instead of the palette's.
 */
internal fun ColorScheme.glass(dark: Boolean, photoPage: List<Color>? = null): ColorScheme {
    val colors = glassColors(this, dark, photoPage)
    val page = colors.page[1]
    val pane = colors.face[1].compositeOver(page)
    val raisedPane = colors.inner[1].compositeOver(pane)
    val lit = if (dark) primary.readableAt(primary.tone.coerceAtLeast(91f)) else primary.readableAt(primary.tone.coerceAtMost(36f))
    return copy(
        primary = lit,
        onPrimary = if (dark) primary.withTone(20f) else Color.White,
        primaryContainer = primary.readableAt(if (dark) 36f else 86f),
        onPrimaryContainer = primary.readableAt(if (dark) 94f else 20f),
        secondary = secondary.readableAt(if (dark) 84f else 38f),
        secondaryContainer = colors.inner[0].compositeOver(pane),
        onSecondaryContainer = if (dark) Color.White else page.withTone(14f),
        tertiary = tertiary.readableAt(if (dark) 84f else 38f),
        tertiaryContainer = tertiary.readableAt(if (dark) 36f else 86f),
        onTertiaryContainer = tertiary.readableAt(if (dark) 94f else 20f),
        error = error.readableAt(glassStatusTone(dark)),
        onError = if (dark) error.withTone(15f) else Color.White,
        errorContainer = error.readableAt(if (dark) 34f else 88f),
        onErrorContainer = error.readableAt(if (dark) 92f else 24f),
        background = page,
        onBackground = if (dark) Color.White else page.withTone(14f),
        surface = page,
        onSurface = if (dark) Color.White else page.withTone(14f),
        onSurfaceVariant = page.withTone(if (dark) 84f else 35f),
        surfaceVariant = raisedPane,
        surfaceBright = raisedPane,
        surfaceDim = page,
        surfaceContainerLowest = pane,
        surfaceContainerLow = pane,
        surfaceContainer = pane,
        surfaceContainerHigh = pane,
        surfaceContainerHighest = raisedPane,
        surfaceTint = pane, // Tonal elevation leaves the surface as it is.
        outline = page.withTone(if (dark) 84f else 35f), // Mostly used for secondary text.
        outlineVariant = page.withTone(if (dark) 64f else 54f)
    )
}

/** The glass for the palette [scheme], as it is before [glass], over a [photoPage] if there is one. */
internal fun glassColors(scheme: ColorScheme, dark: Boolean, photoPage: List<Color>? = null): GlassColors {
    val tint = scheme.surfaceContainerHigh
    // The page takes more of the surfaces' hue than they have themselves, unless the palette is meant to be gray.
    val boost = 1f + (scheme.primary.chroma / VividChroma).coerceAtMost(1f)
    return if (dark) {
        GlassColors(
            page = photoPage ?: DarkPageTones.map { tint.pageColor(it, DarkPageChroma, boost) },
            lights = LightHues.map { scheme.primary.light(tone = 42f, chroma = 42f, turn = it).copy(alpha = 0.32f) },
            face = whites(0.14f, 0.065f, 0.085f),
            inner = whites(0.16f, 0.07f),
            well = tint.pageColor(4f, DarkPageChroma, boost).copy(alpha = 0.3f),
            rim = whites(0.5f, 0.13f, 0.08f, 0.3f),
            shadow = tint.pageColor(3f, DarkPageChroma, boost).copy(alpha = 0.34f),
            haloAlpha = 0.36f,
            tint = scheme.primary.readableAt(54f).copy(alpha = 0.7f)
        )
    } else {
        GlassColors(
            page = photoPage ?: LightPageTones.map { tint.pageColor(it, LightPageChroma, boost) },
            lights = LightHues.map { scheme.primary.light(tone = 82f, chroma = 34f, turn = it).copy(alpha = 0.4f) },
            face = whites(0.74f, 0.34f, 0.46f),
            inner = whites(0.95f, 0.45f),
            well = tint.pageColor(38f, 26f, boost).copy(alpha = 0.11f),
            rim = whites(1f, 0.55f, 0.4f, 1f),
            shadow = tint.pageColor(36f, 28f, boost).copy(alpha = 0.19f),
            haloAlpha = 0.3f,
            tint = scheme.primary.readableAt(scheme.primary.tone.coerceAtMost(36f)).copy(alpha = 0.82f)
        )
    }
}

internal fun lerp(start: GlassColors, stop: GlassColors, fraction: Float) = GlassColors(
    page = lerp(start.page, stop.page, fraction),
    lights = lerp(start.lights, stop.lights, fraction),
    face = lerp(start.face, stop.face, fraction),
    inner = lerp(start.inner, stop.inner, fraction),
    well = lerp(start.well, stop.well, fraction),
    rim = lerp(start.rim, stop.rim, fraction),
    shadow = lerp(start.shadow, stop.shadow, fraction),
    haloAlpha = start.haloAlpha + (stop.haloAlpha - start.haloAlpha) * fraction,
    tint = lerp(start.tint, stop.tint, fraction)
)

private fun lerp(start: List<Color>, stop: List<Color>, fraction: Float) =
    start.zip(stop) { a, b -> lerp(a, b, fraction) }

internal fun whites(vararg alphas: Float) = alphas.map { Color.White.copy(alpha = it) }

private val Color.chroma: Float get() = convert(ColorSpaces.CieLab).let { hypot(it.green, it.blue) }

/** A palette's surfaces are nearly gray. The page is large and lies behind glass, so it takes [boost] times their color. */
private fun Color.pageColor(tone: Float, maxChroma: Float, boost: Float): Color {
    val lab = convert(ColorSpaces.CieLab)
    val ownChroma = chroma
    val scale = if (ownChroma > 0f) min(ownChroma * boost, maxChroma) / ownChroma else 0f
    return labColor(tone, lab.green * scale, lab.blue * scale)
}

/**
 * Like [withTone], but gives up color rather than lightness where a screen can't show both, as with a light red.
 * So it is always as light, or as dark, as [tone] promises.
 */
internal fun Color.readableAt(tone: Float): Color {
    val lab = convert(ColorSpaces.CieLab)
    return generateSequence(1f) { it - 0.05f }.takeWhile { it > 0f }
        .map { labColor(tone, lab.green * it, lab.blue * it) }
        .firstOrNull { abs(it.tone - tone) < 0.5f }
        ?: labColor(tone, 0f, 0f)
}

/** This color as a light: its hue turned by [turn], in radians, and only as colorful as the palette itself. */
private fun Color.light(tone: Float, chroma: Float, turn: Float): Color {
    val lab = convert(ColorSpaces.CieLab)
    val ownChroma = this.chroma
    val scale = if (ownChroma > 0f) min(ownChroma, chroma) / ownChroma else 0f
    val a = lab.green * scale
    val b = lab.blue * scale
    return labColor(tone, a * cos(turn) - b * sin(turn), a * sin(turn) + b * cos(turn))
}

private fun labColor(tone: Float, a: Float, b: Float) = Color(tone, a, b, 1f, ColorSpaces.CieLab).convert(ColorSpaces.Srgb)
