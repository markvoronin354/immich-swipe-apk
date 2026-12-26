package com.markvoronin.immichswipe.ui.theme

import androidx.compose.ui.graphics.Color
import org.junit.Assert.assertEquals
import org.junit.Test

/** The extremes that a photo can have. */
internal val photoColors = listOf(
    0xFFFFFFFF, 0xFF000000, 0xFF808080, 0xFFFF0000, 0xFF00FF00, 0xFF0000FF, 0xFFFFFF00, 0xFF00FFFF, 0xFFFF00FF
).map { it.toInt() }

class GlassPhotoTest {

    @Test
    fun `text and status colors stay readable on any photo in every palette`() {
        val unreadable = mutableListOf<String>()
        for ((name, palette) in glassTestPalettes) for (dark in listOf(false, true)) for (average in photoColors) {
            val page = List(3) { Color(average.asBackdrop(dark)) }
            val scheme = palette(dark).glass(dark, page)
            val colors = glassColors(palette(dark), dark, page)
            for (spot in photoColors) {
                val contrast = leastContrast(scheme, colors, Color(spot.asBackdrop(dark)), dark)
                if (contrast < 4.5f) unreadable += "$name dark=$dark ${Integer.toHexString(average)} at ${Integer.toHexString(spot)}: $contrast"
            }
        }
        assertEquals("", unreadable.take(20).joinToString("\n"))
    }

    @Test
    fun `lighter parts of a photo stay lighter than darker ones`() {
        val greys = listOf(0xFF000000, 0xFF404040, 0xFF808080, 0xFFC0C0C0, 0xFFFFFFFF).map { it.toInt() }
        for (dark in listOf(false, true)) {
            val changed = greys.map { it.asBackdrop(dark) and 0xFF }
            assertEquals(changed.sorted().distinct(), changed)
        }
    }

    @Test
    fun `a photo's own range of brightness is used in full, but a plain one isn't blown up`() {
        fun levels(vararg greys: Int) = photoLevels(IntArray(100) { greys[it * greys.size / 100] * 0x010101 })
        val dim = levels(0, 51, 102)
        assertEquals(0f, dim.start, 0.01f)
        assertEquals(0.4f, dim.endInclusive, 0.01f)
        val plain = levels(127, 128)
        assertEquals(0.35f, plain.endInclusive - plain.start, 0.01f)
        assertEquals(0.5f, (plain.start + plain.endInclusive) / 2, 0.01f)
    }

    @Test
    fun `the page has the photo's colors from top to bottom, without what is cut off at its sides`() {
        val (sky, hill, side) = listOf(0xFF0000C8, 0xFF640000, 0xFFFFFFFF).map { it.toInt() }
        val (width, height) = 12 to 6
        val pixels = IntArray(width * height) { i ->
            if (i % width !in 3..8) side else if (i / width < height / 2) sky else hill
        }
        assertEquals(listOf(sky, 0xFF320064.toInt(), hill), photoPage(pixels, width, height))
    }

    @Test
    fun `even the smallest photo has a page`() {
        val color = 0xFF123456.toInt()
        assertEquals(List(3) { color }, photoPage(intArrayOf(color), 1, 1))
        assertEquals(List(3) { color }, photoPage(IntArray(3) { color }, 3, 1))
    }
}
