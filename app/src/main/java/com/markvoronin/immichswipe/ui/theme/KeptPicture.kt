package com.markvoronin.immichswipe.ui.theme

import androidx.compose.ui.draw.CacheDrawScope
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.layer.CompositingStrategy
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import kotlin.math.ceil
import kotlin.math.floor

/** What [content] draws within [area], as a picture that is only made once. For what is slow to draw and stays the same. */
internal fun CacheDrawScope.kept(area: Rect, content: DrawScope.() -> Unit): GraphicsLayer {
    val left = floor(area.left)
    val top = floor(area.top)
    return obtainGraphicsLayer().apply {
        compositingStrategy = CompositingStrategy.Offscreen
        topLeft = IntOffset(left.toInt(), top.toInt())
        record(size = IntSize(ceil(area.right - left).toInt(), ceil(area.bottom - top).toInt())) {
            translate(-left, -top) { content() }
        }
    }
}
