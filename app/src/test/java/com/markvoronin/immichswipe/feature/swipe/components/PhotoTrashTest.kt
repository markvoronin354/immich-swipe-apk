package com.markvoronin.immichswipe.feature.swipe.components

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PhotoTrashTest {

    @Test
    fun `a few thumbnails follow each other at a fixed pace`() {
        assertEquals(0L, trashStaggerStep(0))
        assertEquals(0L, trashStaggerStep(1))
        assertEquals(30L, trashStaggerStep(2))
        assertEquals(30L, trashStaggerStep(9))
    }

    @Test
    fun `the last of many thumbnails doesn't wait longer`() {
        for (count in 2..60) assertTrue(trashStaggerStep(count) * (count - 1) <= 240L)
    }
}
