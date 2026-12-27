package com.markvoronin.immichswipe.feature.swipe.components

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CardControlsStateTest {

    private val controls = CardControlsState()

    @Test
    fun `buttons that hide by themselves start hidden, without the pills`() {
        assertTrue(controls.buttonsHidden(autoHide = true))
        assertFalse(controls.buttonsHidden(autoHide = false))
        assertFalse(controls.allHidden)
    }

    @Test
    fun `a tap brings up the buttons, and the next one hides them`() {
        controls.togglePeek()
        assertFalse(controls.buttonsHidden(autoHide = true))
        controls.togglePeek()
        assertTrue(controls.buttonsHidden(autoHide = true))
    }

    @Test
    fun `a long press hides everything in both modes`() {
        controls.togglePeek()
        controls.hideAll()
        assertTrue(controls.allHidden)
        assertTrue(controls.buttonsHidden(autoHide = true))
        assertTrue(controls.buttonsHidden(autoHide = false))
    }

    @Test
    fun `everything comes back after a long press, then only the buttons go`() {
        controls.hideAll()
        controls.showAll()
        assertFalse(controls.allHidden)
        assertFalse(controls.buttonsHidden(autoHide = true))
        controls.endPeek()
        assertFalse(controls.allHidden)
        assertTrue(controls.buttonsHidden(autoHide = true))
        assertFalse(controls.buttonsHidden(autoHide = false))
    }

    @Test
    fun `a finger on the card or open details hold the buttons`() {
        controls.onTouch(true)
        assertTrue(controls.isHeld)
        controls.isPanelOpen = true
        controls.onTouch(false)
        assertTrue(controls.isHeld)
        controls.isPanelOpen = false
        assertFalse(controls.isHeld)
    }
}
