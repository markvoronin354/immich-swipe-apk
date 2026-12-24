package com.markvoronin.immichswipe.feature.swipe

import com.markvoronin.immichswipe.feature.swipe.utils.tiltFactor
import org.junit.Assert.assertEquals
import org.junit.Test

class TiltFactorTest {
    @Test
    fun `tilt weakens from the top and flips in the lower half`() {
        assertEquals(1f, tiltFactor(0f, 1000f), 0.001f)
        assertEquals(0.5f, tiltFactor(250f, 1000f), 0.001f)
        assertEquals(-0.5f, tiltFactor(750f, 1000f), 0.001f)
        assertEquals(-1f, tiltFactor(1000f, 1000f), 0.001f)
    }

    @Test
    fun `a photo held around the middle still tilts`() {
        assertEquals(0.35f, tiltFactor(499f, 1000f), 0.001f)
        assertEquals(0.35f, tiltFactor(500f, 1000f), 0.001f)
        assertEquals(-0.35f, tiltFactor(501f, 1000f), 0.001f)
    }

    @Test
    fun `positions outside the photo and an unknown height stay in range`() {
        assertEquals(1f, tiltFactor(-50f, 1000f), 0.001f)
        assertEquals(-1f, tiltFactor(1050f, 1000f), 0.001f)
        assertEquals(1f, tiltFactor(100f, 0f), 0.001f)
    }
}
