package com.markvoronin.immichswipe.ui.theme

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.IntSize
import androidx.core.graphics.createBitmap
import com.markvoronin.immichswipe.core.util.blurred
import com.markvoronin.immichswipe.core.util.rgb
import com.markvoronin.immichswipe.core.util.shrunkTowards
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.min
import kotlin.math.roundToInt

private const val FrostScale = 12
private const val FrostBlur = 2

// How much the blurred copy of the photo is dimmed, or in a light theme brightened.
private const val FrostTintAlpha = 0.2f

/** What a card for a photo has beside it. In the glass style that is the color of its pane, which nothing shows through. */
@Composable
internal fun photoCardColor(): Color {
    val colors = LocalGlassColors.current ?: return CardDefaults.cardColors().containerColor
    return colors.face[1].compositeOver(colors.page[1])
}

/**
 * Keeps the [surfaces] supplied with a blurred copy of the card they float over: [photo] turned by [rotation], its corners
 * rounded by [corner], on [cardColor]. A video moves, so there is none of it, and [photo] is null.
 *
 * The copy is small, and made in software once per photo, so it works on every phone and costs nothing while the card is
 * dragged.
 */
@Composable
internal fun FrostEffect(surfaces: FloatingSurfaces, photo: Bitmap?, cardColor: Color, rotation: Int, corner: Float) {
    val isDark = MaterialTheme.colorScheme.background.luminance() <= 0.5f
    val page = surfaces.pageSize
    LaunchedEffect(surfaces, photo, cardColor, rotation, corner, page, isDark) {
        surfaces.frost = if (photo == null || page == IntSize.Zero) {
            null
        } else {
            withContext(Dispatchers.Default) { frostedCard(photo, cardColor.toArgb(), rotation, page, corner, isDark).asImageBitmap() }
        }
    }
}

/**
 * In the glass style, a card for a photo: a pane like any other, but on the page's own color, which hides the next card.
 * Its rim is a [photoPaneRim], drawn separately.
 */
@Composable
internal fun Modifier.photoPane(shape: Shape, alpha: () -> Float): Modifier {
    val colors = LocalGlassColors.current ?: return this
    val palette = remember(colors) { GlassPalette(colors, hasRim = false) }
    return frostSpot().drawWithCache {
        val pane = GlassPane(shape, size, layoutDirection, this, ReliefDepth.HIGH, palette)
        onDrawBehind {
            drawOutline(shape.createOutline(size, layoutDirection, this), colors.page[1])
            with(pane) { draw(alpha = alpha()) }
        }
    }
}

/** The light on the edge of a [photoPane], over the content, so that neither a photo nor a button at the edge breaks it. */
@Composable
internal fun Modifier.photoPaneRim(shape: Shape, alpha: () -> Float): Modifier {
    val colors = LocalGlassColors.current ?: return this
    val palette = remember(colors) { GlassPalette(colors) }
    return drawWithCache {
        val pane = GlassPane(shape, size, layoutDirection, this, ReliefDepth.HIGH, palette)
        onDrawWithContent {
            drawContent()
            with(pane) { drawRim(alpha().coerceIn(0f, 1f)) }
        }
    }
}

private fun frostedCard(photo: Bitmap, cardColor: Int, rotation: Int, page: IntSize, corner: Float, isDark: Boolean): Bitmap {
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
        translate(width / 2f, height / 2f)
        rotate(rotation.toFloat())
        val bounds = RectF(-small.width * fit / 2, -small.height * fit / 2, small.width * fit / 2, small.height * fit / 2)
        clipPath(Path().apply { addRoundRect(bounds, corner / FrostScale, corner / FrostScale, Path.Direction.CW) })
        drawBitmap(small, null, bounds, paint)
    }
    return card.blurred(FrostBlur) { it.frostedOver(cardColor, isDark) }
}

/** This pixel of a photo as seen through a button. Where there is no photo, that is the [cardColor] as it is. */
internal fun Int.frostedOver(cardColor: Int, isDark: Boolean): Int {
    val alpha = (this ushr 24) / 255f
    if (alpha == 0f) return cardColor
    val photo = withinReach(isDark)
    val tint = if (isDark) 0f else 255f
    fun channel(shift: Int): Int {
        val tinted = (photo shr shift and 0xFF) * (1f - FrostTintAlpha) + tint * FrostTintAlpha
        return ((cardColor shr shift and 0xFF) * (1f - alpha) + tinted * alpha).roundToInt()
    }
    return rgb(channel(16), channel(8), channel(0))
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
