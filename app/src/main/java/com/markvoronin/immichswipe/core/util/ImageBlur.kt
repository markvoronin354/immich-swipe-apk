package com.markvoronin.immichswipe.core.util

import android.graphics.Bitmap
import androidx.core.graphics.scale
import kotlin.math.roundToInt

/** Halved on the way down to about [width] x [height], so that small bright spots don't flicker in and out between the pixels kept. */
internal fun Bitmap.shrunkTowards(width: Int, height: Int): Bitmap {
    var small = if (config == Bitmap.Config.HARDWARE) copy(Bitmap.Config.ARGB_8888, false) else this
    while (small.width > 2 * width && small.height > 2 * height) small = small.scale(small.width / 2, small.height / 2)
    return small
}

/** Blurs this bitmap in place, after changing each of its colors with [transform]. */
internal fun Bitmap.blurred(radius: Int, transform: (Int) -> Int = { it }): Bitmap {
    val pixels = IntArray(width * height)
    getPixels(pixels, 0, width, 0, 0, width, height)
    for (i in pixels.indices) pixels[i] = transform(pixels[i])
    blur(pixels, width, height, radius)
    setPixels(pixels, 0, width, 0, 0, width, height)
    return this
}

/** Three box blurs, which come close to a Gaussian one. */
internal fun blur(pixels: IntArray, width: Int, height: Int, radius: Int) {
    val buffer = IntArray(pixels.size)
    repeat(3) {
        boxBlur(pixels, buffer, step = 1, lines = height, lineStep = width, length = width, radius = radius)
        boxBlur(buffer, pixels, step = width, lines = width, lineStep = 1, length = height, radius = radius)
    }
}

private fun boxBlur(from: IntArray, to: IntArray, step: Int, lines: Int, lineStep: Int, length: Int, radius: Int) {
    val count = (radius * 2 + 1).toFloat()
    for (line in 0 until lines) {
        val start = line * lineStep
        var red = 0
        var green = 0
        var blue = 0
        fun add(position: Int, sign: Int) {
            val pixel = from[start + position.coerceIn(0, length - 1) * step]
            red += sign * (pixel shr 16 and 0xFF)
            green += sign * (pixel shr 8 and 0xFF)
            blue += sign * (pixel and 0xFF)
        }
        for (k in -radius..radius) add(k, 1)
        for (i in 0 until length) {
            to[start + i * step] = rgb((red / count).roundToInt(), (green / count).roundToInt(), (blue / count).roundToInt())
            add(i - radius, -1)
            add(i + radius + 1, 1)
        }
    }
}

internal fun rgb(red: Int, green: Int, blue: Int) = (0xFF shl 24) or (red shl 16) or (green shl 8) or blue
