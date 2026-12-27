package com.markvoronin.immichswipe.feature.swipe.components

import androidx.compose.ui.unit.dp
import com.markvoronin.immichswipe.core.ActionButtonSize
import com.markvoronin.immichswipe.core.IconPosition
import com.markvoronin.immichswipe.core.IconPosition.BOTTOM_LEFT
import com.markvoronin.immichswipe.core.IconPosition.TOP_LEFT
import com.markvoronin.immichswipe.core.IconPosition.TOP_RIGHT
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FittingButtonSizeTest {
    private fun size(counts: Map<IconPosition, Int>, horizontal: Boolean, width: Float, height: Float) =
        fittingButtonSize(counts, horizontal, width.dp, height.dp).value

    @Test
    fun `buttons that fit keep their full size`() {
        assertEquals(48f, size(mapOf(TOP_LEFT to 3, TOP_RIGHT to 2), horizontal = true, width = 344f, height = 500f), 0.01f)
        assertEquals(48f, size(emptyMap(), horizontal = true, width = 344f, height = 500f), 0.01f)
    }

    @Test
    fun `seven buttons in one row just fit a 352dp card`() {
        assertEquals(48f, size(mapOf(TOP_LEFT to 7), horizontal = true, width = 352f, height = 500f), 0.01f)
    }

    @Test
    fun `a row too long for the card shrinks its buttons`() {
        // 320 - 16 inset = 304 for seven buttons.
        assertEquals(304f / 7, size(mapOf(TOP_LEFT to 7), horizontal = true, width = 320f, height = 500f), 0.01f)
    }

    @Test
    fun `two corners along one edge share its room`() {
        // 320 - 2 x 16 inset = 288 for seven buttons.
        assertEquals(288f / 7, size(mapOf(TOP_LEFT to 4, TOP_RIGHT to 3), horizontal = true, width = 320f, height = 500f), 0.01f)
    }

    @Test
    fun `buttons never shrink below 40dp`() {
        assertEquals(40f, size(mapOf(TOP_LEFT to 7), horizontal = true, width = 200f, height = 500f), 0.01f)
    }

    @Test
    fun `the chosen size is kept while the buttons fit`() {
        val four = mapOf(TOP_LEFT to 4)
        assertEquals(72f, fittingButtonSize(four, true, 344.dp, 500.dp, full = actionButtonSize(150)).value, 0.01f)
        // 280 - 16 inset = 264 for four buttons.
        assertEquals(66f, fittingButtonSize(four, true, 280.dp, 500.dp, full = actionButtonSize(150)).value, 0.01f)
    }

    @Test
    fun `every size leaves at least a 40dp target`() {
        ActionButtonSize.RANGE.forEach { percent ->
            val size = fittingButtonSize(mapOf(TOP_LEFT to 1), true, 344.dp, 500.dp, full = actionButtonSize(percent))
            assertEquals(actionButtonSize(percent).value, size.value, 0.01f)
            assertTrue(size >= 40.dp)
        }
    }

    @Test
    fun `a stacked pair of columns shares the card's height`() {
        // 320 - 2 x 16 inset = 288 for seven buttons.
        assertEquals(288f / 7, size(mapOf(TOP_LEFT to 4, BOTTOM_LEFT to 3), horizontal = false, width = 344f, height = 320f), 0.01f)
    }

    @Test
    fun `separate buttons also need their 8dp gaps`() {
        // 360 - 16 inset - 6 x 8 gaps = 296 for seven buttons; touching, the same row would still fit at 48dp.
        assertEquals(296f / 7, fittingButtonSize(mapOf(TOP_LEFT to 7), true, 360.dp, 500.dp, separate = true).value, 0.01f)
        assertEquals(48f, size(mapOf(TOP_LEFT to 7), horizontal = true, width = 360f, height = 500f), 0.01f)
        // Across the edge there are no gaps to pay for.
        assertEquals(48f, fittingButtonSize(mapOf(TOP_LEFT to 7), true, 500.dp, 100.dp, separate = true).value, 0.01f)
    }

    @Test
    fun `a stack joins the other side when another button would not fit`() {
        assertTrue(spansCard(count = 7, across = 0, length = 334.dp, buttonSize = 45.dp))
        assertTrue(spansCard(count = 6, across = 0, length = 334.dp, buttonSize = 48.dp))
        assertFalse(spansCard(count = 5, across = 0, length = 334.dp, buttonSize = 48.dp))
    }

    @Test
    fun `a row too long even for the smallest buttons still spans the card`() {
        assertTrue(spansCard(count = 8, across = 0, length = 300.dp, buttonSize = 40.dp))
    }

    @Test
    fun `a stack leaves the other side to the buttons there`() {
        assertFalse(spansCard(count = 6, across = 1, length = 334.dp, buttonSize = 45.dp))
    }

    @Test
    fun `the corner across is on the same edge`() {
        assertEquals(TOP_RIGHT, TOP_LEFT.across(horizontal = true))
        assertEquals(BOTTOM_LEFT, TOP_LEFT.across(horizontal = false))
        IconPosition.entries.forEach { corner ->
            listOf(true, false).forEach { assertEquals(corner, corner.across(it).across(it)) }
        }
    }

    @Test
    fun `a row only needs the card's width and a column only its height`() {
        assertEquals(48f, size(mapOf(TOP_LEFT to 7), horizontal = true, width = 500f, height = 100f), 0.01f)
        assertEquals(48f, size(mapOf(TOP_LEFT to 7), horizontal = false, width = 100f, height = 500f), 0.01f)
    }
}
