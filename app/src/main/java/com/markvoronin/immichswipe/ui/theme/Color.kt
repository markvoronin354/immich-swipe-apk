package com.markvoronin.immichswipe.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance

val Blue80 = Color(0xFFA8C7FA)
val BlueGrey80 = Color(0xFFBCC7DB)
val LightBlue80 = Color(0xFFD6BEE4)

val Blue40 = Color(0xff24558e)
val BlueGrey40 = Color(0xFF535F70)
val LightBlue40 = Color(0xFF6B5778)

val VirtualGold = Color(0xFFAF9A56)

/** The lightness status colors need on glass to be readable at both ends of a pane. */
internal fun glassStatusTone(dark: Boolean) = if (dark) 83.5f else 39f

/** [VirtualGold], with more contrast on the neumorphic style's darker light surfaces and on glass. */
@Composable
@ReadOnlyComposable
fun virtualGold(): Color = if (isNeumorphic() || isGlass()) VirtualGold.asStatus(light = 43f, dark = 77f) else VirtualGold

private val UnsyncedAmber = Color(0xFFFFA726)

/** For text about changes that aren't synced yet: worth noticing, but not an error. */
@Composable
@ReadOnlyComposable
fun unsyncedAmber(): Color = UnsyncedAmber.asStatus(light = 42f, dark = 77f)

/** The badge for unsynced changes on top of a photo, the same in every theme. */
val UnsyncedBadge = UnsyncedAmber.withTone(24f)
val OnUnsyncedBadge = UnsyncedAmber.withTone(85f)

/** Fills the check badge of a completed album. For text, use [completedGreen]. */
val CompletedGreen = Color(0xFF388E3C)

/** [CompletedGreen] at a lightness that small text stays readable in, on light and dark surfaces. */
@Composable
@ReadOnlyComposable
fun completedGreen(): Color = CompletedGreen.asStatus(light = 38f, dark = 77f)

/** For the title of a section with an [accent] color. On glass only the dot before it has that, as light means state there. */
@Composable
@ReadOnlyComposable
fun sectionTitleColor(accent: Color = MaterialTheme.colorScheme.primary): Color =
    if (isGlass()) MaterialTheme.colorScheme.onSurface else accent

/** The error color for something filled with it. The one for text is too pale on glass to look like a warning. */
@Composable
@ReadOnlyComposable
fun errorFill(): Color = when {
    !isGlass() -> MaterialTheme.colorScheme.error
    MaterialTheme.colorScheme.background.luminance() > 0.5f -> GlassErrorLight
    else -> GlassErrorDark
}

internal val GlassErrorLight = Color(0xFFC62F37)
internal val GlassErrorDark = Color(0xFFFF6D6D)

/** A fixed status color, made readable for text in the glass style. */
@Composable
@ReadOnlyComposable
fun Color.asText(): Color =
    if (isGlass()) readableAt(glassStatusTone(dark = MaterialTheme.colorScheme.background.luminance() <= 0.5f)) else this

/** A fixed status color, made to stand out as an icon in the glass style, where it needs less contrast than text. */
@Composable
@ReadOnlyComposable
fun Color.asIcon(): Color = when {
    !isGlass() -> this
    MaterialTheme.colorScheme.background.luminance() > 0.5f -> readableAt(tone.coerceAtMost(46f))
    else -> readableAt(tone.coerceAtLeast(64f))
}

/** This color at the lightness that suits the theme: [light], [dark], or [glassStatusTone] on glass. */
@Composable
@ReadOnlyComposable
private fun Color.asStatus(light: Float, dark: Float): Color {
    val isDark = MaterialTheme.colorScheme.background.luminance() <= 0.5f
    return if (isGlass()) readableAt(glassStatusTone(isDark)) else withTone(if (isDark) dark else light)
}
