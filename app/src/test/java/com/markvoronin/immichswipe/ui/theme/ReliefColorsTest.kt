package com.markvoronin.immichswipe.ui.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import com.markvoronin.immichswipe.core.AppPalette
import com.markvoronin.immichswipe.core.PaletteStyle
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ReliefColorsTest {

    private val palettes = AppPalette.entries - AppPalette.WALLPAPER

    private fun scheme(palette: AppPalette, dark: Boolean) =
        palette.colorScheme(dark, AppPalette.DEFAULT_CUSTOM_SEED, PaletteStyle.BALANCED).neumorphic(dark)

    private fun contrast(a: Color, b: Color): Float {
        val (light, dark) = listOf(a.luminance(), b.luminance()).sortedDescending()
        return (light + 0.05f) / (dark + 0.05f)
    }

    @Test
    fun `withTone sets the lightness, from black to white`() {
        assertEquals(80f, Color(0xFF4D5E8F).withTone(80f).tone, 0.5f)
        assertEquals(Color.Black, Color.Gray.withTone(-10f))
        assertEquals(100f, Color.Gray.withTone(120f).tone, 0.5f)
    }

    @Test
    fun `every surface of the neumorphic scheme has the same color`() {
        val scheme = scheme(AppPalette.OCEAN, dark = false)

        val surfaces = with(scheme) {
            listOf(
                surface, surfaceVariant, surfaceBright, surfaceDim, surfaceContainerLowest, surfaceContainerLow,
                surfaceContainer, surfaceContainerHigh, surfaceContainerHighest, surfaceTint
            )
        }
        surfaces.forEach { assertEquals(scheme.background, it) }
    }

    @Test
    fun `the highlight is lighter and the shadow darker than the surface in every palette`() {
        for (palette in palettes) for (dark in listOf(false, true)) {
            val base = scheme(palette, dark).background
            val relief = reliefColors(base, dark)

            assertTrue("$palette dark=$dark", relief.highlight.tone > relief.faceStart.tone)
            assertTrue("$palette dark=$dark", relief.faceStart.tone > base.tone)
            assertTrue("$palette dark=$dark", base.tone > relief.faceEnd.tone)
            assertTrue("$palette dark=$dark", relief.faceEnd.tone > relief.shadow.tone)
        }
    }

    @Test
    fun `text stays readable on raised and pressed surfaces in every palette`() {
        for (palette in palettes) for (dark in listOf(false, true)) {
            val scheme = scheme(palette, dark)
            val relief = reliefColors(scheme.background, dark)

            for (surface in listOf(relief.faceStart, scheme.background, relief.faceEnd)) {
                for (text in listOf(scheme.onSurface, scheme.onSurfaceVariant)) {
                    assertTrue("$palette dark=$dark ${contrast(text, surface)}", contrast(text, surface) >= 4.5f)
                }
            }
        }
    }
}
