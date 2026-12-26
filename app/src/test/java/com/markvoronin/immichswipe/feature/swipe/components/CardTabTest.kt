package com.markvoronin.immichswipe.feature.swipe.components

import androidx.compose.ui.unit.dp
import com.markvoronin.immichswipe.core.IconPosition
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CardTabTest {

    @Test
    fun `a single button runs past the two edges of its corner only`() {
        val topLeft = cardTab(IconPosition.TOP_LEFT)
        assertTrue(topLeft.start < 0.dp && topLeft.top < 0.dp)
        assertTrue(topLeft.end > 0.dp && topLeft.bottom > 0.dp)

        val bottomRight = cardTab(IconPosition.BOTTOM_RIGHT)
        assertTrue(bottomRight.end < 0.dp && bottomRight.bottom < 0.dp)
        assertTrue(bottomRight.start > 0.dp && bottomRight.top > 0.dp)
    }

    @Test
    fun `stacked buttons keep half the gap between them and share the card's side edge`() {
        val upper = cardTab(IconPosition.BOTTOM_LEFT, index = 0, count = 2, gap = 6.dp)
        val lower = cardTab(IconPosition.BOTTOM_LEFT, index = 1, count = 2, gap = 6.dp)

        assertEquals(3.dp, upper.bottom)
        assertEquals(3.dp, lower.top)
        assertTrue(upper.top > 0.dp && lower.bottom < 0.dp)
        assertTrue(upper.start < 0.dp && lower.start < 0.dp)
    }

    @Test
    fun `a row's buttons keep the gap beside them`() {
        val outer = cardTab(IconPosition.TOP_RIGHT, index = 1, count = 2, horizontal = true, gap = 6.dp)

        assertEquals(3.dp, outer.start)
        assertTrue(outer.end < 0.dp && outer.top < 0.dp && outer.bottom > 0.dp)
    }

    @Test
    fun `a tab's relief fades out only at the sides on the card's edge`() {
        val fade = cardTab(IconPosition.BOTTOM_LEFT, index = 0, count = 2, gap = 6.dp).pastEdge()

        assertTrue(fade.start > 0.dp)
        assertEquals(0.dp, fade.top)
        assertEquals(0.dp, fade.end)
        assertEquals(0.dp, fade.bottom)
    }
}
