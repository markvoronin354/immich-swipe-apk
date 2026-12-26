package com.markvoronin.immichswipe.ui.theme

import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogWindowProvider
import androidx.core.graphics.createBitmap
import androidx.core.graphics.scale
import com.markvoronin.immichswipe.BuildConfig
import com.markvoronin.immichswipe.core.AppLogger
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * THROWAWAY: the experiments of phase 0 of the glass style, to be removed in phase 1. All off unless a debug build is
 * started with `adb shell am start --activity-single-top --es spike photo,dialog,fab -n <package>/<MainActivity>`.
 */
internal object GlassSpike {
    var photo by mutableStateOf(false)
        private set
    var dialog by mutableStateOf(false)
        private set
    var fab by mutableStateOf(false)
        private set
    var openDialogs by mutableIntStateOf(0)

    /** Whether [intent] was only there to set the experiments. */
    fun readFrom(intent: Intent?): Boolean {
        val names = intent?.getStringExtra("spike")?.takeIf { BuildConfig.DEBUG }?.split(",") ?: return false
        photo = "photo" in names
        dialog = "dialog" in names
        fab = "fab" in names
        return true
    }
}

/** The rim of a pane, brightest where the light comes from. */
internal val SpikeRim = Brush.linearGradient(
    0f to Color.White.copy(alpha = 0.55f),
    0.32f to Color.White.copy(alpha = 0.13f),
    0.65f to Color.White.copy(alpha = 0.08f),
    1f to Color.White.copy(alpha = 0.32f)
)

/** The light on the face of a pane. */
internal val SpikeFace = Brush.linearGradient(
    0f to Color.White.copy(alpha = 0.17f),
    0.6f to Color.White.copy(alpha = 0.065f),
    1f to Color.White.copy(alpha = 0.09f)
)

/** A translucent pane over [base], with a 1dp rim inside its edge. */
internal fun Modifier.spikePane(shape: Shape, base: Color): Modifier = drawWithCache {
    val outline = shape.createOutline(size, layoutDirection, this)
    onDrawBehind {
        drawOutline(outline, base)
        drawOutline(outline, SpikeFace)
        drawOutline(outline, SpikeRim, style = Stroke(1.dp.toPx()))
    }
}

/** Blurs the main window's content while a dialog using [SpikeDialogEffect] is open. */
@Composable
internal fun Modifier.spikeBlurBehindDialogs(): Modifier {
    if (!GlassSpike.dialog) return this
    val amount = animateFloatAsState(if (GlassSpike.openDialogs > 0) 1f else 0f, tween(250), label = "dialogBlur")
    return graphicsLayer {
        val radius = 16.dp.toPx() * amount.value
        renderEffect = if (radius > 0.5f) BlurEffect(radius, radius, TileMode.Clamp) else null
    }
}

/** To be called inside a dialog: reports it as open, and dims less than usual, as the blur sets it apart already. */
@Composable
internal fun SpikeDialogEffect() {
    if (!GlassSpike.dialog) return
    val view = LocalView.current
    DisposableEffect(view) {
        GlassSpike.openDialogs++
        (view.parent as? DialogWindowProvider)?.window?.setDimAmount(0.35f)
        onDispose { GlassSpike.openDialogs-- }
    }
}

private const val FrostScale = 12

/** Keeps [surfaces] supplied with a blurred copy of the card: [photo] turned by [rotation], on [cardColor]. */
@Composable
internal fun SpikeFrost(surfaces: FloatingSurfaces?, photo: Bitmap?, rotation: Int, corner: Float, cardColor: Color) {
    if (surfaces == null) return
    val page = surfaces.pageSize
    LaunchedEffect(surfaces, photo, rotation, corner, cardColor, page) {
        surfaces.frost = if (photo == null || page == IntSize.Zero) {
            null
        } else {
            withContext(Dispatchers.Default) {
                val start = System.nanoTime()
                frostedCard(photo, rotation, page, corner, cardColor.toArgb()).asImageBitmap().also {
                    AppLogger.d("GlassSpike", "Frosted ${photo.width}x${photo.height} in ${(System.nanoTime() - start) / 1_000_000f} ms")
                }
            }
        }
    }
}

private fun frostedCard(photo: Bitmap, rotation: Int, page: IntSize, corner: Float, cardColor: Int): Bitmap {
    val width = (page.width / FrostScale).coerceAtLeast(1)
    val height = (page.height / FrostScale).coerceAtLeast(1)
    val readable = if (photo.config == Bitmap.Config.HARDWARE) photo.copy(Bitmap.Config.ARGB_8888, false) else photo
    // Halved on the way down, so that small bright spots don't flicker in and out between the pixels kept.
    var small = readable
    while (min(small.width, small.height) > 4 * width) small = small.scale(small.width / 2, small.height / 2)

    val isTurned = rotation % 180 != 0
    val fit = min(
        width / (if (isTurned) small.height else small.width).toFloat(),
        height / (if (isTurned) small.width else small.height).toFloat()
    )
    val card = createBitmap(width, height)
    Canvas(card).apply {
        drawColor(cardColor)
        translate(width / 2f, height / 2f)
        rotate(rotation.toFloat())
        val bounds = RectF(-small.width * fit / 2, -small.height * fit / 2, small.width * fit / 2, small.height * fit / 2)
        clipPath(Path().apply { addRoundRect(bounds, corner / FrostScale, corner / FrostScale, Path.Direction.CW) })
        drawBitmap(small, null, bounds, Paint(Paint.FILTER_BITMAP_FLAG))
    }
    val pixels = IntArray(width * height)
    card.getPixels(pixels, 0, width, 0, 0, width, height)
    val isLight = androidx.core.graphics.ColorUtils.calculateLuminance(cardColor) > 0.5
    for (i in pixels.indices) pixels[i] = pixels[i].withinReach(isLight)
    // Three box blurs come close to a Gaussian one.
    val buffer = IntArray(pixels.size)
    repeat(3) {
        boxBlur(pixels, buffer, step = 1, lines = height, lineStep = width, length = width)
        boxBlur(buffer, pixels, step = width, lines = width, lineStep = 1, length = height)
    }
    card.setPixels(pixels, 0, width, 0, 0, width, height)
    return card
}

/**
 * Keeps a [pixel][this] dark enough for light icons, or light enough for dark ones. The further it is from the card's own
 * end of the scale, the more it is pulled back, so the photo keeps its variation: on dark, 255 becomes 116 and 30 stays 26.
 */
private fun Int.withinReach(isLight: Boolean): Int {
    fun channel(shift: Int): Int {
        val value = (this shr shift and 0xFF).let { if (isLight) 255 - it else it } / 255f
        val limited = (value / (1f + 1.2f * value) * 255f).roundToInt()
        return (if (isLight) 255 - limited else limited) shl shift
    }
    return (0xFF shl 24) or channel(16) or channel(8) or channel(0)
}

private fun boxBlur(from: IntArray, to: IntArray, step: Int, lines: Int, lineStep: Int, length: Int) {
    val radius = 2
    val count = (radius * 2 + 1).toFloat()
    for (line in 0 until lines) {
        val start = line * lineStep
        for (i in 0 until length) {
            var r = 0
            var g = 0
            var b = 0
            for (k in -radius..radius) {
                val pixel = from[start + (i + k).coerceIn(0, length - 1) * step]
                r += pixel shr 16 and 0xFF
                g += pixel shr 8 and 0xFF
                b += pixel and 0xFF
            }
            to[start + i * step] = (0xFF shl 24) or
                ((r / count).roundToInt() shl 16) or ((g / count).roundToInt() shl 8) or (b / count).roundToInt()
        }
    }
}
