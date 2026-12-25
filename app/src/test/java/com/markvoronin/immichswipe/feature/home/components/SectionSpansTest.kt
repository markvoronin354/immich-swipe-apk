package com.markvoronin.immichswipe.feature.home.components

import org.junit.Assert.assertEquals
import org.junit.Test

class SectionSpansTest {

    private fun header(top: Float, topGap: Float = 0f) = SectionItem(isHeader = true, top = top, bottom = top + 50f, topGap = topGap)
    private fun row(top: Float) = SectionItem(isHeader = false, top = top, bottom = top + 100f)

    @Test
    fun `a header and its rows share one span, without the gap above the header`() {
        val spans = sectionSpans(
            visible = listOf(header(0f), row(50f), row(150f), header(250f, topGap = 10f), row(300f)),
            goesOnBelow = false,
            overshoot = 64f
        )

        assertEquals(listOf(SectionSpan(0f, 250f), SectionSpan(260f, 400f)), spans)
    }

    @Test
    fun `a collapsed section is as tall as its header`() {
        val spans = sectionSpans(listOf(header(0f), header(50f)), goesOnBelow = false, overshoot = 64f)

        assertEquals(listOf(SectionSpan(0f, 50f), SectionSpan(50f, 100f)), spans)
    }

    @Test
    fun `a section that goes on past the visible items reaches out of sight`() {
        val spans = sectionSpans(listOf(row(-20f), row(80f)), goesOnBelow = true, overshoot = 64f)

        assertEquals(listOf(SectionSpan(-84f, 244f)), spans)
    }

    @Test
    fun `an empty list has no spans`() {
        assertEquals(emptyList<SectionSpan>(), sectionSpans(emptyList(), goesOnBelow = true, overshoot = 64f))
    }
}
