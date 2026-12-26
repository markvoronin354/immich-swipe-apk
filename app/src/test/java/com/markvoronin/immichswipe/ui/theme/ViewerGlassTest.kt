package com.markvoronin.immichswipe.ui.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import com.markvoronin.immichswipe.feature.duplicates.DuplicateDecision
import com.markvoronin.immichswipe.feature.duplicates.components.decisionColor
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ViewerGlassTest {
    private val decisions = listOf(DuplicateDecision.DELETE, DuplicateDecision.KEEP).associateWith { decisionColor(it).asViewerTint() }
    private val faces = ViewerGlassColors.face + ViewerGlassColors.inner

    /** What is behind the controls around a photo: the photo itself, blurred and darkened. */
    private val backdrops = photoColors.map { Color(it.asViewerBackdrop()) }
    private val panes = backdrops.flatMap { backdrop -> faces.map { it.compositeOver(backdrop) } }

    /** What the pane's color controls make of this. */
    private fun Color.evenedOut(): Color {
        val grey = 0.213f * red + 0.715f * green + 0.072f * blue
        fun channel(value: Float): Float {
            val saturated = grey + (value - grey) * ViewerSaturation
            return ((saturated - 0.5f) * ViewerContrast + 0.5f + ViewerBrightness).coerceIn(0f, 1f)
        }
        return Color(channel(red), channel(green), channel(blue))
    }

    private fun assertReadable(surface: Color, textAlpha: Float = 1f) {
        val contrast = contrast(Color.White.copy(alpha = textAlpha).compositeOver(surface), surface)
        assertTrue("$contrast at $textAlpha on tone ${surface.tone}", contrast >= 4.5f)
    }

    @Test
    fun `text around a photo stays readable whatever its colors`() {
        panes.forEach { assertReadable(it) }
        // The file size, which is right on the backdrop.
        backdrops.forEach { assertReadable(it, textAlpha = 0.8f) }
    }

    @Test
    fun `the chosen decision is readable, and stands out from the other one`() {
        for ((decision, tint) in decisions) for (track in panes.map { ViewerGlassColors.well.compositeOver(it) }) {
            val tinted = tint.compositeOver(track)
            assertReadable(tinted)
            assertTrue("$decision: ${contrast(tinted, track)} from its track", contrast(tinted, track) >= 1.5f)
        }
    }

    @Test
    fun `labels on a pane over a photo stay readable, even on white`() {
        val dimming = Color.Black.copy(alpha = ViewerBaseAlpha)
        for (photo in photoColors) for (face in faces) {
            assertReadable(face.compositeOver(dimming.compositeOver(Color(photo).evenedOut())))
        }
    }

    @Test
    fun `labels over a video stay readable, even on white`() {
        // The viewer's scrim is at least this strong behind the toolbar, and behind the pill above it.
        val scrim = Color.Black.copy(alpha = 0.25f)
        val cover = Color.Black.copy(alpha = ViewerCoverAlpha)
        for (video in photoColors) for (face in faces) {
            assertReadable(face.compositeOver(cover.compositeOver(scrim.compositeOver(Color(video)))))
        }
    }

    @Test
    fun `lighter parts of the photo behind itself stay lighter`() {
        val greys = listOf(0xFF000000, 0xFF404040, 0xFF808080, 0xFFC0C0C0, 0xFFFFFFFF).map { it.toInt().asViewerBackdrop() and 0xFF }
        assertEquals(greys.sorted().distinct(), greys)
    }
}
