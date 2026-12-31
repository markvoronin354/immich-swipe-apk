package com.markvoronin.immichswipe.feature.swipe.components

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CardFlightTest {

    @Test
    fun `the harder the flick, the shorter the flight`() {
        val durations = listOf(0f, 1000f, 3000f, 8000f).map { flightSpec(1200f, it).durationMillis }
        assertEquals(durations.sortedDescending().distinct(), durations)
        assertTrue("$durations", durations.first() in 280..340 && durations.last() in 100..150)
    }

    @Test
    fun `the card leaves at the speed it was let go of`() {
        for (speed in listOf(0f, 1000f, 3000f, 8000f)) {
            val spec = flightSpec(1200f, speed)
            val step = 0.001f
            val pixels = spec.easing.transform(step) * 1200f
            val startSpeed = pixels / (step * spec.durationMillis / 1000f)
            assertEquals(speed, startSpeed, 60f)
        }
    }

    @Test
    fun `the card never slows down and ends where it should`() {
        val easing = flightSpec(1200f, 2000f).easing
        val steps = (0..10).map { easing.transform(it / 10f) }.zipWithNext { a, b -> b - a }
        assertTrue("$steps", steps.zipWithNext().all { (a, b) -> b >= a })
        assertEquals(1f, easing.transform(1f), 0.0001f)
    }

    @Test
    fun `flights to either side are alike, and moving back counts as standing still`() {
        val right = flightSpec(from = 300f, target = 1500f, velocity = 3000f).durationMillis
        assertEquals(right, flightSpec(from = -300f, target = -1500f, velocity = -3000f).durationMillis)
        val still = flightSpec(from = 300f, target = 1500f, velocity = 0f).durationMillis
        assertEquals(still, flightSpec(from = 300f, target = 1500f, velocity = -3000f).durationMillis)
    }

    @Test
    fun `a card already out there doesn't fly`() {
        assertEquals(0, flightSpec(0f, 3000f).durationMillis)
    }
}
