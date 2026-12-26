package com.markvoronin.immichswipe.ui.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import com.markvoronin.immichswipe.core.GlassBackground
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.hypot

/** That of text and status colors where the page has the color [behind], on it and on a pane over it. */
internal fun leastContrast(scheme: ColorScheme, colors: GlassColors, behind: Color, dark: Boolean): Float {
    val panes = colors.face.drop(1).map { it.compositeOver(behind) }
    val surfaces = panes + panes.map { colors.well.compositeOver(it) } + behind
    val texts = listOf(scheme.onSurface, scheme.onSurfaceVariant, scheme.primary, scheme.error, CompletedGreen.readableAt(glassStatusTone(dark)))
    // The brightest corner of a pane is too small for more than the start of a title.
    val title = contrast(scheme.onSurface, colors.face.first().compositeOver(behind))
    return minOf(title, texts.minOf { text -> surfaces.minOf { contrast(text, it) } })
}

class GlassBackgroundsTest {

    /** A color that is laid over the page at one point, for any palette. */
    private fun interface Layer {
        fun over(below: Color, colors: GlassColors): Color
    }

    private class Point(val x: Float, val y: Float, val layers: List<Layer>)

    private fun List<Pair<Float, Float>>.at(position: Float): Float {
        if (position <= first().first) return first().second
        val (from, to) = zipWithNext().firstOrNull { (_, to) -> position <= to.first } ?: return last().second
        return from.second + (to.second - from.second) * (position - from.first) / (to.first - from.first)
    }

    private fun tint(hue: Int, strength: Float) = Layer { below, colors ->
        colors.lights[hue].let { it.copy(alpha = it.alpha * strength) }.compositeOver(below)
    }

    private fun PageLight.at(x: Float, y: Float) = tint(hue, strength * falloff.at(hypot(x - this.x, (y - this.y) * PageHeight) / radius))

    private fun AuroraRibbon.at(x: Float, y: Float): Layer {
        val light = at(x)
        return tint(hue, if (y in light.first().first..light.last().first) strength * light.at(y) else 0f)
    }

    private fun Ridge.at(x: Float, y: Float) = Layer { below, colors ->
        if (y < at(x)) below else lerp(crest(colors), foot(colors), ((y - top) / (bottom - top)).coerceIn(0f, 1f))
    }

    private fun Flake.at() = Layer { below, colors -> flakeColor(colors).copy(alpha = strength).compositeOver(below) }

    private fun layers(background: GlassBackground, x: Float, y: Float): List<Layer> = when (background) {
        GlassBackground.GLOW -> GlowLights.map { it.at(x, y) }
        GlassBackground.AURORA -> AuroraRibbons.map { it.at(x, y) }
        GlassBackground.DUNES -> listOf(DuneSun.at(x, y)) + Ridges.map { it.at(x, y) }
        GlassBackground.BOKEH -> BokehLights.map { it.at(x, y) }
        GlassBackground.SNOW -> listOf(SnowGlow.at(x, y))
        GlassBackground.PHOTO -> error("Has colors of its own, which GlassPhotoTest checks")
    }

    /** All over the page, and for the snow also on every flake that text can be on. */
    private fun points(background: GlassBackground): List<Point> {
        val grid = (0..Columns).flatMap { column ->
            (0..Rows).map { row -> column / Columns.toFloat() to row / Rows.toFloat() }
        }.map { (x, y) -> Point(x, y, layers(background, x, y)) }
        if (background != GlassBackground.SNOW) return grid
        return grid + Flakes.filterNot { it.isInMargin }.map { Point(it.x, it.y, layers(background, it.x, it.y) + it.at()) }
    }

    private fun GlassColors.pageAt(x: Float, y: Float): Color {
        val position = (x * PageDirection.x + y * PageHeight * PageDirection.y) / (PageDirection.x + PageHeight * PageDirection.y)
        return if (position < PageMiddle) lerp(page[0], page[1], position / PageMiddle) else lerp(page[1], page[2], (position - PageMiddle) / (1 - PageMiddle))
    }

    @Test
    fun `text and status colors stay readable on every background in every palette`() {
        val unreadable = mutableListOf<String>()
        for (background in GlassBackground.entries - GlassBackground.PHOTO) {
            val points = points(background)
            for ((name, palette) in glassTestPalettes) for (dark in listOf(false, true)) {
                val scheme = palette(dark).glass(dark)
                val colors = glassColors(palette(dark), dark)
                val behind = points.map { point -> point.layers.fold(colors.pageAt(point.x, point.y)) { below, layer -> layer.over(below, colors) } }
                // Text is lighter than all of them in a dark theme, and darker in a light one, so only one of them matters.
                val worst = if (dark) behind.maxBy { it.luminance() } else behind.minBy { it.luminance() }
                val contrast = leastContrast(scheme, colors, worst, dark)
                if (contrast < 4.5f) unreadable += "$background $name dark=$dark: $contrast on tone ${worst.tone}"
            }
        }
        assertEquals("", unreadable.joinToString("\n"))
    }

    @Test
    fun `the aurora has its light in order from top to bottom and ends in nothing`() {
        for (ribbon in AuroraRibbons) for (step in 0..100) {
            val light = ribbon.at(step / 100f)
            assertEquals(light.map { it.first }.sorted(), light.map { it.first })
            assertEquals(0f, light.first().second)
            assertEquals(0f, light.last().second)
            assertTrue(light.all { it.second in 0f..1f })
        }
    }

    @Test
    fun `the dunes reach across the page without one hiding another`() {
        for (step in 0..100) {
            val crests = Ridges.map { it.at(step / 100f) }
            assertEquals(crests.sorted(), crests)
            Ridges.zip(crests) { ridge, crest -> assertTrue(crest in ridge.top..ridge.bottom) }
        }
    }

    @Test
    fun `flakes are on the page, mostly in its upper half, and clearest around the panes`() {
        assertTrue(Flakes.all { it.x in 0f..1f && it.y in 0f..1f })
        assertTrue(Flakes.count { it.y < 0.5f } > Flakes.size * 0.7f)
        val (margin, content) = Flakes.partition { it.isInMargin }
        assertTrue(margin.map { it.strength }.average() > content.map { it.strength }.average())
    }

    private companion object {
        /** How high a phone's page is, in widths. */
        const val PageHeight = 2.1f
        const val Columns = 24
        const val Rows = 50
    }
}
