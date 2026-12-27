package com.markvoronin.immichswipe.feature.swipe.components

import org.junit.Assert.assertEquals
import org.junit.Test

class DeleteLightTest {

    @Test
    fun `the light gets brighter as the card is dragged, up to where letting go deletes`() {
        assertEquals(0f, deleteLightStrength(0f, flungFrom = null), 0f)
        assertEquals(0.5f, deleteLightStrength(-125f, flungFrom = null), 0f)
        assertEquals(1f, deleteLightStrength(-900f, flungFrom = null), 0f)
    }

    @Test
    fun `letting go doesn't change the light at first`() {
        assertEquals(1f, deleteLightStrength(-600f, flungFrom = -600f), 0f)
        assertEquals(0.4f, deleteLightStrength(-100f, flungFrom = -100f), 0.001f)
    }

    @Test
    fun `the light is out once the card has flown off, to either side`() {
        assertEquals(0.5f, deleteLightStrength(-1000f, flungFrom = -500f), 0.001f)
        assertEquals(0f, deleteLightStrength(-FlingDistance, flungFrom = -500f), 0f)
        assertEquals(0f, deleteLightStrength(FlingDistance, flungFrom = 500f), 0f)
    }

    @Test
    fun `a quick flick still flashes on its way out`() {
        assertEquals(0.2f, deleteLightStrength(-50f, flungFrom = -50f), 0.001f)
        assertEquals(0.86f, deleteLightStrength(-250f, flungFrom = -50f), 0.01f)
    }

    @Test
    fun `a card dragged further than it would fly has no light left`() {
        assertEquals(0f, deleteLightStrength(-1550f, flungFrom = -1550f), 0f)
    }
}
