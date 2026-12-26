package com.markvoronin.immichswipe.ui.theme

import androidx.compose.ui.graphics.Color
import com.markvoronin.immichswipe.core.util.blur
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PhotoGlassTest {

    @Test
    fun `icons over a photo stand out from any color`() {
        for (photo in photoColors) {
            assertTrue(contrast(Color.White, Color(photo.withinReach(isDark = true))) >= 3f)
            assertTrue(contrast(Color.Black, Color(photo.withinReach(isDark = false))) >= 3f)
        }
    }

    @Test
    fun `buttons beside the photo keep the color of the card`() {
        val card = 0xFF3D4750.toInt()
        for (dark in listOf(false, true)) {
            assertEquals(card, 0x00FFFFFF.frostedOver(card, dark))
            for (photo in photoColors) {
                val icon = if (dark) Color.White else Color.Black
                assertTrue(contrast(icon, Color(photo.frostedOver(card, dark))) >= 3f)
            }
        }
    }

    @Test
    fun `lighter photos stay lighter than darker ones`() {
        val greys = listOf(0xFF000000, 0xFF404040, 0xFF808080, 0xFFC0C0C0, 0xFFFFFFFF).map { it.toInt() }
        for (dark in listOf(false, true)) {
            val changed = greys.map { it.withinReach(dark) and 0xFF }
            assertEquals(changed.sorted().distinct(), changed)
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
}
