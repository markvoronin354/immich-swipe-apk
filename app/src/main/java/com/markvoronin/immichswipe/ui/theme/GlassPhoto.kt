package com.markvoronin.immichswipe.ui.theme

import android.graphics.Bitmap
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import com.markvoronin.immichswipe.core.util.rgb
import kotlin.math.abs
import kotlin.math.min
import kotlin.math.roundToInt

/** The user's own photo as a page behind the glass, in the brightness that each theme needs. */
@Immutable
class GlassPhoto(val light: Side, val dark: Side) {
    /** The [page] is what the photo comes down to as a gradient, for what lies on it to have its colors. */
    @Immutable
    class Side(val image: ImageBitmap, val page: List<Color>)
}

/** The [photo] while the app is [darkness] of the way from the light theme to the dark one. */
@Immutable
internal class PagePhoto(val photo: GlassPhoto, val darkness: Float, val palettePage: List<Color>)

/** Set in the glass style once there is a photo, also while another background is chosen. */
internal val LocalPagePhoto = compositionLocalOf<PagePhoto?> { null }

/** Prepares this photo, which is already blurred. Takes too long for the main thread. */
internal fun Bitmap.toGlassPhoto(): GlassPhoto {
    val photo = IntArray(width * height)
    getPixels(photo, 0, width, 0, 0, width, height)
    val levels = photoLevels(photo)
    fun side(isDark: Boolean) = glassSide(IntArray(photo.size) { photo[it].asBackdrop(isDark, levels) }, width, height)
    return GlassPhoto(light = side(isDark = false), dark = side(isDark = true))
}

private fun glassSide(pixels: IntArray, width: Int, height: Int): GlassPhoto.Side {
    val image = Bitmap.createBitmap(pixels, width, height, Bitmap.Config.ARGB_8888).asImageBitmap()
    return GlassPhoto.Side(image, photoPage(pixels, width, height).map { Color(it) })
}

/** The average colors of the photo's upper part, all of it, and its lower part, as far as a phone shows it. */
internal fun photoPage(pixels: IntArray, width: Int, height: Int): List<Int> {
    val shown = (height / 2).coerceIn(1, width)
    val columns = ((width - shown) / 2) until ((width + shown) / 2)
    fun average(rows: IntRange): Int {
        var red = 0L
        var green = 0L
        var blue = 0L
        for (y in rows) for (x in columns) {
            val pixel = pixels[y * width + x]
            red += pixel shr 16 and 0xFF
            green += pixel shr 8 and 0xFF
            blue += pixel and 0xFF
        }
        val count = rows.count() * columns.count()
        return rgb((red / count).toInt(), (green / count).toInt(), (blue / count).toInt())
    }
    val part = (height / 3).coerceAtLeast(1)
    return listOf(average(0 until part), average(0 until height), average(height - part until height))
}

private val Int.brightness: Float
    get() = (0.2126f * (this shr 16 and 0xFF) + 0.7152f * (this shr 8 and 0xFF) + 0.0722f * (this and 0xFF)) / 255f

// The least difference between a photo's darkest and brightest parts that is stretched, for a plain wall to stay one.
private const val LeastSpread = 0.35f

/** How bright the darkest and the brightest parts of a photo are, leaving out a few pixels at both ends. */
internal fun photoLevels(pixels: IntArray): ClosedFloatingPointRange<Float> {
    val sorted = FloatArray(pixels.size) { pixels[it].brightness }.apply { sort() }
    val low = sorted[(sorted.size * 0.02f).toInt()]
    val high = sorted[(sorted.size * 0.98f).toInt().coerceAtMost(sorted.lastIndex)]
    val missing = (LeastSpread - (high - low)).coerceAtLeast(0f)
    return low - missing / 2..high + missing / 2
}

/** The range of brightness a photo is squeezed into, about that of the page itself, and the most color it keeps. */
private class BackdropRange(val start: Float, val end: Float, val colorfulness: Float, val maxTint: Float)

private val DarkBackdrop = BackdropRange(0.05f, 0.27f, 0.6f, 0.2f)
private val LightBackdrop = BackdropRange(0.84f, 0.98f, 0.5f, 0.12f)

/**
 * This color of a photo with the given [levels] at a brightness that text is readable on. The darkest and brightest parts
 * end up within a narrow range, where they still differ, and keep some of their color.
 */
internal fun Int.asBackdrop(isDark: Boolean, levels: ClosedFloatingPointRange<Float> = 0f..1f): Int {
    val range = if (isDark) DarkBackdrop else LightBackdrop
    val brightness = brightness
    val position = ((brightness - levels.start) / (levels.endInclusive - levels.start)).coerceIn(0f, 1f)
    val target = range.start + (range.end - range.start) * position
    val tints = listOf(16, 8, 0).map { (this shr it and 0xFF) / 255f - brightness }
    val strength = min(range.colorfulness, range.maxTint / tints.maxOf { abs(it) }.coerceAtLeast(0.001f))
    val (red, green, blue) = tints.map { ((target + it * strength) * 255f).roundToInt().coerceIn(0, 255) }
    return rgb(red, green, blue)
}
