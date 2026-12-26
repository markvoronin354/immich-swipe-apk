package com.markvoronin.immichswipe.ui.theme

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Rect
import android.graphics.RectF
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.unit.IntSize
import androidx.core.graphics.createBitmap
import androidx.core.graphics.scale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.min
import kotlin.math.roundToInt

/*
 * Blurred copies of the photo on a card, for the glass around it and over it. They are small, and made in software once per
 * photo, so they work on every phone and cost nothing while the card is dragged.
 */

// Just large enough to be smooth when stretched over the screen by the plain filter. The better ones take the GPU much
// longer, in every frame of a video.
private const val BackdropWidth = 96
private const val BackdropHeight = 192
private const val BackdropBlur = 9

private const val FrostScale = 12
private const val FrostBlur = 2
private const val FrostFaceAlpha = 0.08f

/** The colors of [photo], turned by [rotation], to fill a screen or a card with. Null until they are there. */
@Composable
internal fun rememberPhotoBackdrop(photo: Bitmap?, rotation: Int): State<ImageBitmap?> {
    val isDark = MaterialTheme.colorScheme.background.luminance() <= 0.5f
    return produceState<ImageBitmap?>(null, photo, rotation, isDark) {
        if (photo != null) value = withContext(Dispatchers.Default) { photoBackdrop(photo, rotation, isDark).asImageBitmap() }
    }
}

/**
 * Keeps the [surfaces] supplied with a blurred copy of the card they float over: [photo] turned by [rotation], its corners
 * rounded by [corner], on the card's [backdrop]. A video moves, so for one [photo] is null and only the backdrop is used.
 */
@Composable
internal fun FrostEffect(surfaces: FloatingSurfaces, photo: Bitmap?, backdrop: ImageBitmap?, rotation: Int, corner: Float) {
    val isDark = MaterialTheme.colorScheme.background.luminance() <= 0.5f
    val page = surfaces.pageSize
    LaunchedEffect(surfaces, photo, backdrop, rotation, corner, page, isDark) {
        val frost = if (photo == null || backdrop == null || page == IntSize.Zero) {
            backdrop
        } else {
            withContext(Dispatchers.Default) { frostedCard(photo, backdrop.asAndroidBitmap(), rotation, page, corner, isDark).asImageBitmap() }
        }
        surfaces.isFrostPartial = frost === backdrop
        surfaces.frost = frost
    }
}

/** In the glass style, a card for a photo: a pane over the photo's own colors, which hide whatever is behind the card. */
@Composable
internal fun Modifier.photoPane(shape: Shape, backdrop: ImageBitmap?, alpha: () -> Float): Modifier {
    val colors = LocalGlassColors.current ?: return this
    val palette = remember(colors) { GlassPalette(colors) }
    return drawWithCache {
        val pane = GlassPane(shape, size, layoutDirection, this, ReliefDepth.HIGH, palette)
        onDrawBehind {
            if (backdrop != null) {
                clipPath(pane.path) { drawStretched(backdrop) }
            } else {
                drawOutline(shape.createOutline(size, layoutDirection, this), colors.page[1])
            }
            with(pane) { draw(alpha = alpha()) }
        }
    }
}

/** Fills the area with a blurred [image]. */
internal fun DrawScope.drawStretched(image: ImageBitmap, alpha: Float = 1f) = drawImage(
    image = image,
    dstSize = IntSize(size.width.roundToInt(), size.height.roundToInt()),
    alpha = alpha,
    filterQuality = FilterQuality.Low
)

private fun photoBackdrop(photo: Bitmap, rotation: Int, isDark: Boolean): Bitmap {
    val isTurned = rotation % 180 != 0
    // Its shape is lost, as nothing but blurred colors is left of it.
    val width = if (isTurned) BackdropHeight else BackdropWidth
    val height = if (isTurned) BackdropWidth else BackdropHeight
    val backdrop = createBitmap(BackdropWidth, BackdropHeight)
    Canvas(backdrop).apply {
        translate(BackdropWidth / 2f, BackdropHeight / 2f)
        rotate(rotation.toFloat())
        val small = photo.shrunkTowards(width, height)
        // Transparent parts of a photo show the page.
        drawColor(if (isDark) android.graphics.Color.BLACK else android.graphics.Color.WHITE)
        drawBitmap(small, null, RectF(-width / 2f, -height / 2f, width / 2f, height / 2f), Paint(Paint.FILTER_BITMAP_FLAG))
    }
    return backdrop.blurred(BackdropBlur) { it.asBackdrop(isDark) }
}

private fun frostedCard(photo: Bitmap, backdrop: Bitmap, rotation: Int, page: IntSize, corner: Float, isDark: Boolean): Bitmap {
    val width = (page.width / FrostScale).coerceAtLeast(1)
    val height = (page.height / FrostScale).coerceAtLeast(1)
    val isTurned = rotation % 180 != 0
    val small = photo.shrunkTowards(if (isTurned) height else width, if (isTurned) width else height)
    val fit = min(
        width / (if (isTurned) small.height else small.width).toFloat(),
        height / (if (isTurned) small.width else small.height).toFloat()
    )
    val card = createBitmap(width, height)
    Canvas(card).apply {
        val paint = Paint(Paint.FILTER_BITMAP_FLAG)
        drawBitmap(backdrop, null, Rect(0, 0, width, height), paint)
        drawColor(android.graphics.Color.argb((FrostFaceAlpha * 255).toInt(), 255, 255, 255))
        translate(width / 2f, height / 2f)
        rotate(rotation.toFloat())
        val bounds = RectF(-small.width * fit / 2, -small.height * fit / 2, small.width * fit / 2, small.height * fit / 2)
        clipPath(Path().apply { addRoundRect(bounds, corner / FrostScale, corner / FrostScale, Path.Direction.CW) })
        drawBitmap(small, null, bounds, paint)
    }
    return card.blurred(FrostBlur) { it.withinReach(isDark) }
}

/** Halved on the way down to about [width] x [height], so that small bright spots don't flicker in and out between the pixels kept. */
private fun Bitmap.shrunkTowards(width: Int, height: Int): Bitmap {
    var small = if (config == Bitmap.Config.HARDWARE) copy(Bitmap.Config.ARGB_8888, false) else this
    while (small.width > 2 * width && small.height > 2 * height) small = small.scale(small.width / 2, small.height / 2)
    return small
}

/** Blurs this bitmap in place, after changing each of its colors with [transform]. */
private fun Bitmap.blurred(radius: Int, transform: (Int) -> Int): Bitmap {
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
        for (i in 0 until length) {
            var red = 0
            var green = 0
            var blue = 0
            for (k in -radius..radius) {
                val pixel = from[start + (i + k).coerceIn(0, length - 1) * step]
                red += pixel shr 16 and 0xFF
                green += pixel shr 8 and 0xFF
                blue += pixel and 0xFF
            }
            to[start + i * step] = rgb((red / count).roundToInt(), (green / count).roundToInt(), (blue / count).roundToInt())
        }
    }
}

// The range of brightness a photo is squeezed into behind the page's content, about that of the page itself.
private const val DarkBackdropStart = 0.11f
private const val DarkBackdropEnd = 0.23f
private const val LightBackdropStart = 0.85f
private const val LightBackdropEnd = 0.95f

/**
 * This color at a brightness that text is readable on. A white photo and a black one both end up within a narrow range,
 * where they still differ, and keep some of their color.
 */
internal fun Int.asBackdrop(isDark: Boolean): Int {
    val red = (this shr 16 and 0xFF) / 255f
    val green = (this shr 8 and 0xFF) / 255f
    val blue = (this and 0xFF) / 255f
    val brightness = 0.2126f * red + 0.7152f * green + 0.0722f * blue
    val start = if (isDark) DarkBackdropStart else LightBackdropStart
    val end = if (isDark) DarkBackdropEnd else LightBackdropEnd
    val target = start + (end - start) * brightness
    val colorfulness = if (isDark) 0.32f else 0.22f
    fun channel(value: Float) = ((target + (value - brightness) * colorfulness) * 255f).roundToInt().coerceIn(0, 255)
    return rgb(channel(red), channel(green), channel(blue))
}

/**
 * Keeps this color dark enough for light icons, or light enough for dark ones. The further it is from that end of the scale,
 * the more it is pulled back, so the photo keeps its variation: on dark, 255 becomes 116 and 30 stays 26.
 */
internal fun Int.withinReach(isDark: Boolean): Int {
    fun channel(shift: Int): Int {
        val value = (this shr shift and 0xFF).let { if (isDark) it else 255 - it } / 255f
        val limited = (value / (1f + 1.2f * value) * 255f).roundToInt()
        return if (isDark) limited else 255 - limited
    }
    return rgb(channel(16), channel(8), channel(0))
}

private fun rgb(red: Int, green: Int, blue: Int) = (0xFF shl 24) or (red shl 16) or (green shl 8) or blue
