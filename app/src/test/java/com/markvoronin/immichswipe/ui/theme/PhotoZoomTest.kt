package com.markvoronin.immichswipe.ui.theme

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import org.junit.Assert.assertEquals
import org.junit.Test

class PhotoZoomTest {
    private val page = Size(100f, 200f)

    @Test
    fun `a photo that is not zoomed fills its page`() {
        assertEquals(Rect(0f, 0f, 100f, 200f), PhotoZoom.None.placed(page))
    }

    @Test
    fun `zooming in keeps the center in place`() {
        assertEquals(Rect(-100f, -200f, 200f, 400f), PhotoZoom(3f, Offset.Zero).placed(page))
    }

    @Test
    fun `panning moves the zoomed photo by as much as the finger`() {
        assertEquals(Rect(-20f, -110f, 180f, 290f), PhotoZoom(2f, Offset(30f, -10f)).placed(page))
    }
}
