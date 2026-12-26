package com.markvoronin.immichswipe.ui.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.luminance
import com.markvoronin.immichswipe.core.AppPalette
import com.markvoronin.immichswipe.core.PaletteStyle
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

// Wallpaper colors come from the system; the custom seeds stand in for how far those can go.
private val seeds = listOf(AppPalette.DEFAULT_CUSTOM_SEED, 0xFFFFEB3B.toInt(), 0xFFFF0000.toInt(), 0xFF00FFFF.toInt()) +
    (0 until 360 step 15).map { hue -> Tone.at(hue.toDouble(), 0.3, 60.0) }
internal val glassTestPalettes: List<Pair<String, (Boolean) -> ColorScheme>> =
    (AppPalette.entries - AppPalette.WALLPAPER - AppPalette.CUSTOM).map { palette ->
        palette.name to { dark: Boolean -> palette.colorScheme(dark, 0, PaletteStyle.BALANCED) }
    } + PaletteStyle.entries.flatMap { style ->
        seeds.map { seed ->
            "$style ${Integer.toHexString(seed)}" to { dark: Boolean -> AppPalette.CUSTOM.colorScheme(dark, seed, style) }
        }
    }

internal fun contrast(a: Color, b: Color): Float {
    val (light, dark) = listOf(a.luminance(), b.luminance()).sortedDescending()
    return (light + 0.05f) / (dark + 0.05f)
}

class GlassColorsTest {

    private fun forEachPalette(check: (name: String, scheme: ColorScheme, colors: GlassColors, dark: Boolean) -> Unit) {
        for ((name, palette) in glassTestPalettes) for (dark in listOf(false, true)) {
            check("$name dark=$dark", palette(dark).glass(dark), glassColors(palette(dark), dark), dark)
        }
    }

    /** The page alone, and with each of its lights at full strength. */
    private fun GlassColors.backdrops() = page + page.flatMap { page -> lights.map { it.compositeOver(page) } }

    /** Everything text can lie on. The lights are never behind the brightest corner of a pane, which is at the top left. */
    private fun GlassColors.surfaces(): List<Color> =
        backdrops() + page.map { face.first().compositeOver(it) } + backdrops().flatMap { backdrop ->
            val pane = face.drop(1).map { it.compositeOver(backdrop) }
            pane + pane.map { well.compositeOver(it) }
        }

    private val unreadable = mutableListOf<String>()

    private fun checkReadable(name: String, text: Color, surfaces: List<Color>) {
        val worst = surfaces.minBy { contrast(text, it) }
        if (contrast(text, worst) < 4.5f) unreadable += "$name: ${contrast(text, worst)} on tone ${worst.tone}"
    }

    @After
    fun `nothing was unreadable`() = assertEquals("", unreadable.joinToString("\n"))

    @Test
    fun `text and status colors stay readable everywhere on glass in every palette`() = forEachPalette { name, scheme, colors, dark ->
        val surfaces = colors.surfaces()
        checkReadable("$name text", scheme.onSurface, surfaces)
        checkReadable("$name secondary text", scheme.onSurfaceVariant, surfaces)
        checkReadable("$name primary", scheme.primary, surfaces)
        checkReadable("$name error", scheme.error, surfaces)
        for (status in listOf(VirtualGold, CompletedGreen, Color(0xFFFFA726))) {
            checkReadable("$name status", status.readableAt(glassStatusTone(dark)), surfaces)
        }
    }

    @Test
    fun `text stays readable on a dialog over any photo`() = forEachPalette { name, scheme, colors, dark ->
        // The photo is blurred and dimmed behind the dialog. The nearly solid pane may have it sharp and at full strength.
        fun panes(behind: Color, alpha: Float) = colors.face.map { it.compositeOver(colors.page[1].copy(alpha = alpha).compositeOver(behind)) }
        val dimmedWhite = Color.Black.copy(alpha = BlurredDim).compositeOver(Color.White)
        val surfaces = panes(if (dark) dimmedWhite else Color.Black, BlurredBaseAlpha) + panes(if (dark) Color.White else Color.Black, SolidBaseAlpha)
        checkReadable("$name text", scheme.onSurface, surfaces)
        checkReadable("$name secondary text", scheme.onSurfaceVariant, surfaces)
        checkReadable("$name primary", scheme.primary, surfaces)
        checkReadable("$name error", scheme.error, surfaces)
    }

    @Test
    fun `text stays readable on a pane that blurs any photo`() = forEachPalette { name, scheme, colors, dark ->
        // What the pane's color controls leave of a white photo in a dark theme, and of a black one in a light theme.
        val photo = if (dark) Color(0.6f, 0.6f, 0.6f) else Color(0.4f, 0.4f, 0.4f)
        val base = colors.page[1].copy(alpha = ReadableBaseAlpha).compositeOver(photo)
        checkReadable("$name text", scheme.onSurface, colors.face.map { it.compositeOver(base) })
    }

    @Test
    fun `text stays readable on lit and opaque surfaces in every palette`() = forEachPalette { name, scheme, _, dark ->
        checkReadable("$name on primary", scheme.onPrimary, listOf(scheme.primary))
        checkReadable("$name on error", scheme.onError, listOf(scheme.error, if (dark) GlassErrorDark else GlassErrorLight))
        checkReadable("$name on primary container", scheme.onPrimaryContainer, listOf(scheme.primaryContainer))
        checkReadable("$name on secondary container", scheme.onSecondaryContainer, listOf(scheme.secondaryContainer))
        checkReadable("$name on tertiary container", scheme.onTertiaryContainer, listOf(scheme.tertiaryContainer))
        checkReadable("$name on error container", scheme.onErrorContainer, listOf(scheme.errorContainer))
        val opaque = with(scheme) { listOf(background, surface, surfaceVariant, surfaceContainerLowest, surfaceContainerHighest) }
        checkReadable("$name text", scheme.onSurface, opaque)
        checkReadable("$name secondary text", scheme.onSurfaceVariant, opaque)
    }

    @Test
    fun `text stays readable on tinted glass, which stands out from the track it is in`() = forEachPalette { name, _, colors, _ ->
        val tracks = colors.backdrops().flatMap { backdrop -> colors.face.drop(1).map { colors.well.compositeOver(it.compositeOver(backdrop)) } }
        checkReadable("$name on tint", colors.onTint, tracks.map { colors.tint.compositeOver(it) })
        val least = tracks.minOf { contrast(colors.tint.compositeOver(it), it) }
        if (least < 2f) unreadable += "$name: the tint is only $least from its track"
    }

    @Test
    fun `the page gets darker away from the light, and a pane is lighter than the page`() = forEachPalette { name, _, colors, _ ->
        assertEquals(name, colors.page.sortedByDescending { it.tone }, colors.page)
        colors.page.forEach { page ->
            colors.face.forEach { assertTrue(name, it.compositeOver(page).tone > page.tone) }
        }
    }

    @Test
    fun `the page of a gray palette stays closer to gray`() {
        fun colorfulness(palette: AppPalette, dark: Boolean) =
            glassColors(palette.colorScheme(dark, 0, PaletteStyle.BALANCED), dark).page.maxOf { maxOf(it.red, it.green, it.blue) - minOf(it.red, it.green, it.blue) }

        for (dark in listOf(false, true)) {
            assertTrue("dark=$dark", colorfulness(AppPalette.MONO, dark) < colorfulness(AppPalette.OCEAN, dark) * 0.8f)
        }
    }

    @Test
    fun `lerp runs from the light glass to the dark one`() {
        val light = glassColors(AppPalette.OCEAN.colorScheme(false, 0, PaletteStyle.BALANCED), dark = false)
        val dark = glassColors(AppPalette.OCEAN.colorScheme(true, 0, PaletteStyle.BALANCED), dark = true)

        assertEquals(light.haloAlpha, lerp(light, dark, 0f).haloAlpha)
        assertEquals(dark.haloAlpha, lerp(light, dark, 1f).haloAlpha)
        assertEquals(dark.page.last().tone, lerp(light, dark, 1f).page.last().tone, 0.1f)
    }
}
