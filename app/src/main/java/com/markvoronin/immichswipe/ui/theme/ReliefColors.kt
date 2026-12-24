package com.markvoronin.immichswipe.ui.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.colorspace.ColorSpaces
import androidx.compose.ui.graphics.lerp

private const val LightBaseTone = 92.7f
private const val DarkBaseTone = 17.5f

/**
 * What the neumorphic style draws its surfaces with. The light comes from the top left: a raised surface throws
 * [shadow] to the bottom right and catches [highlight] at the top left, a pressed one the other way around.
 */
@Immutable
data class ReliefColors(
    val highlight: Color,
    val shadow: Color,
    val faceStart: Color,
    val faceEnd: Color
)

/** Set while the neumorphic style is on; null in the standard style. */
val LocalReliefColors = compositionLocalOf<ReliefColors?> { null }

/** This color at another CIELAB lightness (0 to 100), with its hue kept. */
internal fun Color.withTone(tone: Float): Color {
    val lab = convert(ColorSpaces.CieLab)
    return Color(tone.coerceIn(0f, 100f), lab.green, lab.blue, lab.alpha, ColorSpaces.CieLab).convert(ColorSpaces.Srgb)
}

internal val Color.tone: Float
    get() = convert(ColorSpaces.CieLab).red

/**
 * The same palette on a single surface tone, which leaves room for a highlight above it and a shadow below it. Text
 * and outlines move up one step, as the light tone is darker, and the dark one lighter, than the standard background.
 */
internal fun ColorScheme.neumorphic(dark: Boolean): ColorScheme {
    val base = surfaceContainerHigh.withTone(if (dark) DarkBaseTone else LightBaseTone)
    return copy(
        background = base,
        surface = base,
        surfaceVariant = base,
        surfaceBright = base,
        surfaceDim = base,
        surfaceContainerLowest = base,
        surfaceContainerLow = base,
        surfaceContainer = base,
        surfaceContainerHigh = base,
        surfaceContainerHighest = base,
        surfaceTint = base, // Tonal elevation leaves the surface tone as it is.
        outline = onSurfaceVariant,
        outlineVariant = outline
    )
}

internal fun reliefColors(base: Color, dark: Boolean) = if (dark) {
    ReliefColors(
        highlight = base.withTone(DarkBaseTone + 8f),
        shadow = base.withTone(DarkBaseTone - 10f),
        faceStart = base.withTone(DarkBaseTone + 3f),
        faceEnd = base.withTone(DarkBaseTone - 2f)
    )
} else {
    ReliefColors(
        highlight = Color.White,
        shadow = base.withTone(LightBaseTone - 14f),
        faceStart = base.withTone(LightBaseTone + 2.5f),
        faceEnd = base.withTone(LightBaseTone - 2.5f)
    )
}

internal fun lerp(start: ReliefColors, stop: ReliefColors, fraction: Float) = ReliefColors(
    highlight = lerp(start.highlight, stop.highlight, fraction),
    shadow = lerp(start.shadow, stop.shadow, fraction),
    faceStart = lerp(start.faceStart, stop.faceStart, fraction),
    faceEnd = lerp(start.faceEnd, stop.faceEnd, fraction)
)
