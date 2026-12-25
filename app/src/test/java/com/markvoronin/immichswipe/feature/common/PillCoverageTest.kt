package com.markvoronin.immichswipe.feature.common

import androidx.compose.ui.geometry.Rect
import org.junit.Assert.assertEquals
import org.junit.Test

class PillCoverageTest {
    private val segment = Rect(100f, 0f, 200f, 40f)

    @Test
    fun `a pill on its segment covers all of it`() {
        assertEquals(1f, segment.coverageOf(segment), 0f)
        assertEquals(1f, Rect(50f, 0f, 250f, 40f).coverageOf(segment), 0f)
    }

    @Test
    fun `a pill sliding in covers the part it has reached`() {
        assertEquals(0.25f, Rect(25f, 0f, 125f, 40f).coverageOf(segment), 0.001f)
        // Diagonally, in a grid.
        assertEquals(0.25f, Rect(50f, -20f, 150f, 20f).coverageOf(segment), 0.001f)
    }

    @Test
    fun `a pill elsewhere covers nothing`() {
        assertEquals(0f, Rect(0f, 0f, 100f, 40f).coverageOf(segment), 0f)
        assertEquals(0f, Rect(100f, 40f, 200f, 80f).coverageOf(segment), 0f)
        assertEquals(0f, segment.coverageOf(Rect.Zero), 0f)
    }
}
