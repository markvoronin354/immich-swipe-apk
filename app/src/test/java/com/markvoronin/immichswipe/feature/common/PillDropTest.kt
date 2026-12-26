package com.markvoronin.immichswipe.feature.common

import androidx.compose.ui.geometry.Rect
import org.junit.Assert.assertEquals
import org.junit.Test

class PillDropTest {
    private val segments = List(3) { segmentAt(it * 100f) }

    @Test
    fun `a pill let go of slowly goes to the nearest segment`() {
        assertEquals(0, drop(left = 0f))
        assertEquals(0, drop(left = 45f, velocity = 399f))
        assertEquals(1, drop(left = 55f, velocity = -399f))
        assertEquals(2, drop(left = 200f))
    }

    @Test
    fun `a flicked pill goes to the next segment in that direction`() {
        assertEquals(1, drop(left = 10f, velocity = 400f))
        assertEquals(1, drop(left = 190f, velocity = -400f))
        // Past the middle one already.
        assertEquals(2, drop(left = 110f, velocity = 400f))
    }

    @Test
    fun `a pill flicked against an end stays there`() {
        assertEquals(0, drop(left = 0f, velocity = -2000f))
        assertEquals(2, drop(left = 200f, velocity = 2000f))
    }

    @Test
    fun `segments can be in any order`() {
        assertEquals(0, segments.reversed().dropTarget(segmentAt(110f), velocity = 400f, flickSpeed = 400f))
    }

    @Test
    fun `there is nowhere to go without segments`() {
        assertEquals(-1, emptyList<Rect>().dropTarget(segmentAt(0f), velocity = 0f, flickSpeed = 400f))
    }

    private fun drop(left: Float, velocity: Float = 0f) = segments.dropTarget(segmentAt(left), velocity, flickSpeed = 400f)

    private fun segmentAt(left: Float) = Rect(left, 0f, left + 100f, 40f)
}
