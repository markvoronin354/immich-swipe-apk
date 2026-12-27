package com.markvoronin.immichswipe.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class WhatsNewTest {

    @Test
    fun `nothing is new after a fresh install`() {
        assertEquals(WHATS_NEW_RELEASE, whatsNewSeenAtStart(seen = null, usedBefore = false))
    }

    @Test
    fun `the first update from a version without news still has to show it`() {
        assertNull(whatsNewSeenAtStart(seen = null, usedBefore = true))
    }

    @Test
    fun `what was seen before is kept`() {
        assertEquals("4.0.0", whatsNewSeenAtStart(seen = "4.0.0", usedBefore = true))
        assertEquals("4.0.0", whatsNewSeenAtStart(seen = "4.0.0", usedBefore = false))
    }
}
