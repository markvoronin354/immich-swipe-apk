package com.markvoronin.immichswipe.feature.swipe.components

import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import com.markvoronin.immichswipe.core.IconPosition
import org.junit.Assert.assertEquals
import org.junit.Test

class ControlsMotionTest {

    @Test
    fun `a button or a column leaves by the side it is on`() {
        assertEquals(IntOffset(-100, 0), pastCorner(IntSize(100, 100), IconPosition.TOP_LEFT, isRtl = false))
        assertEquals(IntOffset(100, 0), pastCorner(IntSize(100, 300), IconPosition.BOTTOM_RIGHT, isRtl = false))
    }

    @Test
    fun `a row takes the shorter way over the top or bottom`() {
        assertEquals(IntOffset(0, -100), pastCorner(IntSize(300, 100), IconPosition.TOP_RIGHT, isRtl = false))
        assertEquals(IntOffset(0, 100), pastCorner(IntSize(300, 100), IconPosition.BOTTOM_LEFT, isRtl = false))
    }

    @Test
    fun `the sides are swapped in a right-to-left layout`() {
        assertEquals(IntOffset(100, 0), pastCorner(IntSize(100, 100), IconPosition.TOP_LEFT, isRtl = true))
        assertEquals(IntOffset(-100, 0), pastCorner(IntSize(100, 100), IconPosition.TOP_RIGHT, isRtl = true))
    }

    @Test
    fun `a pill leaves by the edge it is near`() {
        assertEquals(IntOffset(0, -60), pastEdge(IntSize(200, 30), atTop = true))
        assertEquals(IntOffset(0, 60), pastEdge(IntSize(200, 30), atTop = false))
    }
}
