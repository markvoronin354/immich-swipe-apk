package com.markvoronin.immichswipe.ui.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.ImageBitmapConfig
import androidx.compose.ui.graphics.colorspace.ColorSpaces
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.luminance
import com.markvoronin.immichswipe.core.AppPalette
import com.markvoronin.immichswipe.core.PaletteStyle
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PhotoGlassTest {

    private val photoColors = listOf(
        0xFFFFFFFF, 0xFF000000, 0xFF808080, 0xFFFF0000, 0xFF00FF00, 0xFF0000FF, 0xFFFFFF00, 0xFF00FFFF, 0xFFFF00FF
    ).map { it.toInt() }

    private fun contrast(a: Color, b: Color): Float {
        val (light, dark) = listOf(a.luminance(), b.luminance()).sortedDescending()
        return (light + 0.05f) / (dark + 0.05f)
    }

    @Test
    fun `text on the page stays readable with any photo behind it`() {
        for (palette in AppPalette.entries - AppPalette.WALLPAPER - AppPalette.CUSTOM) for (dark in listOf(false, true)) {
            val colors = palette.colorScheme(dark, 0, PaletteStyle.BALANCED)
            val text = colors.glass(dark).onSurface
            val face = glassColors(colors, dark).face
            for (photo in photoColors) {
                val page = Color(photo.asBackdrop(dark))
                for (surface in face.map { it.compositeOver(page) } + page) {
                    val name = "$palette dark=$dark ${Integer.toHexString(photo)}"
                    assertTrue("$name: ${contrast(text, surface)}", contrast(text, surface) >= 4.5f)
                }
            }
        }
    }

    @Test
    fun `icons over a photo stand out from any color`() {
        for (photo in photoColors) {
            assertTrue(contrast(Color.White, Color(photo.withinReach(isDark = true))) >= 3f)
            assertTrue(contrast(Color.Black, Color(photo.withinReach(isDark = false))) >= 3f)
        }
    }

    @Test
    fun `lighter photos stay lighter than darker ones`() {
        val greys = listOf(0xFF000000, 0xFF404040, 0xFF808080, 0xFFC0C0C0, 0xFFFFFFFF).map { it.toInt() }
        for (dark in listOf(false, true)) {
            for (change in listOf<(Int) -> Int>({ it.asBackdrop(dark) }, { it.withinReach(dark) })) {
                val changed = greys.map { change(it) and 0xFF }
                assertEquals(changed.sorted().distinct(), changed)
            }
        }
    }

    @Test
    fun `blurring leaves an even area as it is, and spreads a spot evenly`() {
        val even = IntArray(7 * 5) { 0xFF336699.toInt() }
        blur(even, 7, 5, radius = 2)
        assertTrue(even.all { it == 0xFF336699.toInt() })

        val spot = IntArray(9 * 9) { 0xFF000000.toInt() }
        spot[4 * 9 + 4] = 0xFFFFFFFF.toInt()
        blur(spot, 9, 9, radius = 1)
        fun at(x: Int, y: Int) = spot[y * 9 + x] and 0xFF
        assertTrue(at(4, 4) > at(3, 4) && at(3, 4) > at(2, 4))
        assertEquals(at(3, 4), at(5, 4))
        assertEquals(at(4, 3), at(4, 5))
        assertEquals(at(3, 4), at(4, 3))
        assertEquals(0, at(0, 0))
    }

    private class FakeImage : ImageBitmap {
        override val width = 1
        override val height = 1
        override val colorSpace = ColorSpaces.Srgb
        override val hasAlpha = false
        override val config = ImageBitmapConfig.Argb8888
        override fun readPixels(
            buffer: IntArray, startX: Int, startY: Int, width: Int, height: Int, bufferOffset: Int, stride: Int
        ) = Unit
        override fun prepareToDraw() = Unit
    }

    private fun PageBackdrop.add(image: ImageBitmap?, alpha: Float) {
        layers += PageBackdrop.Layer(image).also { runBlocking { it.alpha.snapTo(alpha) } }
    }

    @Test
    fun `a photo fades in over the one before it`() {
        val (first, second) = FakeImage() to FakeImage()
        val backdrop = PageBackdrop().apply {
            add(first, 1f)
            add(second, 0.25f)
        }
        assertEquals(listOf(first to 1f, second to 0.25f), backdrop.visibleImages())
        assertTrue(backdrop.isCovering)
    }

    @Test
    fun `leaving the photos uncovers the page again`() {
        val photo = FakeImage()
        val backdrop = PageBackdrop().apply {
            add(photo, 1f)
            add(null, 0.25f)
        }
        assertEquals(listOf(photo to 0.75f), backdrop.visibleImages())
        assertFalse(backdrop.isCovering)
    }

    @Test
    fun `the page is drawn until a photo covers it`() {
        assertFalse(PageBackdrop().isCovering)
        assertFalse(PageBackdrop().apply { add(FakeImage(), 0.9f) }.isCovering)
        assertTrue(PageBackdrop().apply { add(FakeImage(), 1f) }.isCovering)
    }
}
