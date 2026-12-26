package com.markvoronin.immichswipe.feature.common

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LooseSpringTest {
    private val spring = LooseSpring()

    @Test
    fun `it swings to the other side when its target drops to 0`() {
        frames(60, target = 0.2f)
        assertEquals(0.2f, spring.value, 0.01f)

        val swings = frames(30, target = 0f)
        assertTrue("Only got to ${swings.min()}", swings.min() < -0.04f)
        assertTrue("Got to ${swings.min()}", swings.min() > -0.2f)
    }

    @Test
    fun `it comes to rest`() {
        frames(10, target = 0.2f)
        assertTrue(!spring.isAtRest)
        frames(180, target = 0f)
        assertTrue(spring.isAtRest)
    }

    @Test
    fun `a dropped frame doesn't upset it`() {
        frames(10, target = 0.2f)
        spring.moveOn(target = 0f, elapsedNanos = 2_000_000_000)
        assertEquals(0f, spring.value, 0.01f)
    }

    private fun frames(count: Int, target: Float): List<Float> = List(count) {
        spring.moveOn(target, elapsedNanos = 16_000_000)
        spring.value
    }
}
