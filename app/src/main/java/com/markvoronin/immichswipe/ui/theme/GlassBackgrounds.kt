package com.markvoronin.immichswipe.ui.theme

import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.ImageBitmapConfig
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.markvoronin.immichswipe.core.GlassBackground
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sign
import kotlin.math.sin
import kotlin.random.Random

/*
 * What lies on the page behind the glass. Positions are fractions of the page, and strengths multiply how strong the
 * lights of the GlassColors are by themselves. Some text is on the page itself, so everything here is soft or faint enough
 * for it to stay readable, which GlassBackgroundsTest checks.
 */

/** The background of the glass style. */
internal val LocalGlassBackground = compositionLocalOf { GlassBackground.GLOW }

// How strong a light is on the way from its center to its rim. A bell curve, as a plain fade has a visible tip and edge.
private val Bell = listOf(0f to 1f, 0.25f to 0.78f, 0.5f to 0.36f, 0.75f to 0.09f, 1f to 0f)

// Like a light that is out of focus: even, a little brighter towards the rim, with a soft edge.
private val Blurred = listOf(0f to 0.72f, 0.5f to 0.8f, 0.72f to 1f, 0.86f to 0.5f, 1f to 0f)
private val VeryBlurred = listOf(0f to 0.9f, 0.4f to 1f, 0.7f to 0.55f, 0.88f to 0.14f, 1f to 0f)

/** A round light in the color of [GlassColors.lights] number [hue]. The [radius] is a fraction of the page's [reach]. */
internal class PageLight(
    val x: Float,
    val y: Float,
    val radius: Float,
    val hue: Int,
    val strength: Float = 1f,
    val falloff: List<Pair<Float, Float>> = Bell
)

internal val GlowLights = listOf(PageLight(0.88f, 0.2f, 0.4f, 0), PageLight(0f, 0.43f, 0.46f, 1), PageLight(0.5f, 0.66f, 0.42f, 2))

// Gathered in two opposite corners, the way street lights are in a photo, from large and faint to small and clear.
internal val BokehLights = listOf(
    PageLight(0.98f, 0.1f, 0.42f, 0, 0.8f, VeryBlurred),
    PageLight(0.7f, 0.03f, 0.17f, 1, 0.65f, Blurred),
    PageLight(0.93f, 0.27f, 0.13f, 2, 0.7f, Blurred),
    PageLight(0.74f, 0.17f, 0.055f, 1, 0.6f, Blurred),
    PageLight(0.03f, 0.9f, 0.46f, 2, 0.85f, VeryBlurred),
    PageLight(0.36f, 0.95f, 0.2f, 1, 0.8f, Blurred),
    PageLight(0.07f, 0.7f, 0.15f, 1, 0.75f, Blurred),
    PageLight(0.3f, 0.8f, 0.07f, 0, 0.85f, Blurred),
    PageLight(0.97f, 0.62f, 0.2f, 1, 0.6f, VeryBlurred)
)

/** What sizes are relative to: the width of a phone, but less on a wide window, where that would be too much. */
private val Size.reach: Float get() = min(width, height * 0.75f)

private fun GlassColors.light(hue: Int, strength: Float): Color = lights[hue].let { it.copy(alpha = (it.alpha * strength).coerceAtMost(1f)) }

/** A curtain of light that hangs down to a wavy line and fades out above it. */
internal class AuroraRibbon(
    private val base: Float,
    private val sway: Float,
    private val height: Float,
    private val phase: Float,
    val hue: Int,
    val strength: Float
) {
    /** The part of the ribbon at one [x]: its light at a fraction of the page's height. */
    fun at(x: Float): List<Pair<Float, Float>> {
        val angle = x * FullTurn
        val line = base + sway * (sin(angle * 0.8f + phase) + 0.35f * sin(angle * 1.9f + phase * 2))
        val top = line - height * (0.8f + 0.2f * sin(angle * 1.3f + phase))
        val folds = 0.72f + 0.18f * sin(angle * 2.3f + phase) + 0.1f * sin(angle * 5.1f + phase * 3)
        val above = line - top
        return listOf(
            top to 0f,
            top + above * 0.4f to 0.22f * folds,
            top + above * 0.75f to 0.65f * folds,
            line to folds,
            line + AuroraHem * 0.4f to 0.45f * folds,
            line + AuroraHem to 0f
        )
    }
}

private const val FullTurn = 2f * PI.toFloat()
private const val AuroraHem = 0.07f

// It is so soft that it can be drawn this much smaller and then stretched.
private const val AuroraShrink = 8f

internal val AuroraRibbons = listOf(
    AuroraRibbon(base = 0.24f, sway = 0.05f, height = 0.26f, phase = 0.4f, hue = 2, strength = 1f),
    AuroraRibbon(base = 0.4f, sway = 0.06f, height = 0.26f, phase = 2.6f, hue = 1, strength = 1f),
    AuroraRibbon(base = 0.56f, sway = 0.04f, height = 0.2f, phase = 4.4f, hue = 0, strength = 0.75f)
)

/** A dune, which hides the ones behind it. Its crest takes on [strength] of the light's color. */
internal class Ridge(private val base: Float, private val sway: Float, private val phase: Float, val hue: Int, val strength: Float) {
    val top: Float get() = base - sway * 1.3f
    val bottom: Float get() = base + 0.26f

    /** Where the crest is at [x], as a fraction of the page's height. */
    fun at(x: Float): Float = base + sway * (sin(x * FullTurn * 0.7f + phase) + 0.3f * sin(x * FullTurn * 1.6f + phase))

    fun crest(colors: GlassColors): Color = lerp(colors.page[1], colors.lights[hue].copy(alpha = 1f), strength)

    fun foot(colors: GlassColors): Color = lerp(colors.page[2], colors.lights[hue].copy(alpha = 1f), 0.04f)
}

internal val DuneSun = PageLight(0.74f, 0.3f, 0.6f, 0, 1.15f)
internal val Ridges = listOf(
    Ridge(base = 0.46f, sway = 0.035f, phase = 0.3f, hue = 0, strength = 0.3f),
    Ridge(base = 0.58f, sway = 0.045f, phase = 2.4f, hue = 1, strength = 0.27f),
    Ridge(base = 0.71f, sway = 0.04f, phase = 4.3f, hue = 2, strength = 0.23f),
    Ridge(base = 0.84f, sway = 0.035f, phase = 5.9f, hue = 1, strength = 0.18f)
)

/** A snowflake, or a mere dot without a [turn]. The [radius] is in 1/360 of the page's [reach], so about 1dp on a phone. */
internal class Flake(val x: Float, val y: Float, val radius: Float, val strength: Float, val turn: Float?) {
    val isInMargin: Boolean get() = isInMargin(x, y)

    companion object {
        /** Whether nothing but the status bar and the space around the panes is there, so that flakes can be clearer. */
        fun isInMargin(x: Float, y: Float) = y < 0.04f || x < 0.04f || x > 0.96f
    }
}

private const val FlakeCount = 84
private const val FlakeSeed = 11
private const val FlakeUnits = 360f

// Below this size, a page is only a preview. Its flakes are larger and clearer than to scale, or there would be nothing to see.
private val PreviewReach = 160.dp
private val PreviewFlakeUnit = 0.42.dp
private const val PreviewFlakeStrength = 2.4f

internal val SnowGlow = PageLight(0.6f, 0f, 0.8f, 1, 0.5f)

/** Most of them are at the top, and closer to the sides than to the middle. */
internal val Flakes: List<Flake> by lazy {
    val random = Random(FlakeSeed)
    List(FlakeCount) { index ->
        val depth = random.nextFloat().pow(2.1f)
        val side = random.nextFloat() * 2 - 1
        val x = 0.5f + side.sign * abs(side).pow(0.6f) / 2
        val y = depth * 0.8f
        val near = random.nextFloat()
        val isDot = index % 5 < 3
        Flake(
            x = x,
            y = y,
            radius = if (isDot) 0.8f + 1.5f * near else 3.5f + 6f * near,
            strength = (if (Flake.isInMargin(x, y)) 0.14f + 0.16f * near else 0.04f + 0.03f * near) * (1f - 0.6f * depth),
            turn = if (isDot) null else random.nextFloat() * FullTurn / 6
        )
    }
}

internal fun flakeColor(colors: GlassColors): Color =
    if (colors.page[1].luminance() <= 0.5f) Color.White else lerp(colors.lights[1].copy(alpha = 1f), Color.Black, 0.35f)

/** The [Flakes], drawn once per size, as there are too many lines in them to draw on every frame. */
internal class SnowMask {
    private var mask: ImageBitmap? = null

    fun get(size: Size, density: Density): ImageBitmap {
        val width = size.width.toInt().coerceAtLeast(1)
        val height = size.height.toInt().coerceAtLeast(1)
        return mask?.takeIf { it.width == width && it.height == height }
            ?: density.renderImage(width, height, ImageBitmapConfig.Alpha8) { Flakes.forEach { drawFlake(it) } }.also { mask = it }
    }
}

private fun DrawScope.drawFlake(flake: Flake) {
    val isPreview = size.reach < PreviewReach.toPx()
    val unit = if (isPreview) PreviewFlakeUnit.toPx() else size.reach / FlakeUnits
    val strength = if (isPreview) flake.strength * PreviewFlakeStrength else flake.strength
    val center = Offset(size.width * flake.x, size.height * flake.y)
    val radius = flake.radius * unit
    val turn = flake.turn
    if (turn == null) {
        drawCircle(Color.Black, radius, center, strength)
        return
    }
    fun point(angle: Float, distance: Float) = center + Offset(cos(angle), sin(angle)) * (distance * radius)
    // A single path, for its lines not to add up where they cross.
    val lines = Path()
    fun line(from: Offset, to: Offset) {
        lines.moveTo(from.x, from.y)
        lines.lineTo(to.x, to.y)
    }
    repeat(6) { arm ->
        val angle = turn + arm * FullTurn / 6
        line(center, point(angle, 1f))
        line(point(angle, 0.55f), point(angle + 0.3f, 0.88f))
        line(point(angle, 0.55f), point(angle - 0.3f, 0.88f))
    }
    drawPath(lines, Color.Black, strength, Stroke(radius * 0.13f, cap = StrokeCap.Round))
}

/** The size and density of a page to draw. */
internal class PageScope(val size: Size, density: Density) : Density by density

/** Whether the [GlassBackground] has edges sharp enough for blur to make a difference. */
internal val GlassBackground.hasDetail: Boolean
    get() = this == GlassBackground.DUNES || this == GlassBackground.BOKEH || this == GlassBackground.SNOW

/** Prepares what the [background] puts on the page, to be drawn over the page's own gradient. */
internal fun PageScope.prepareBackground(
    background: GlassBackground,
    colors: GlassColors,
    snow: SnowMask,
    photo: PagePhoto?
): DrawScope.() -> Unit =
    when (background) {
        GlassBackground.GLOW -> prepareLights(GlowLights, colors)
        GlassBackground.BOKEH -> prepareLights(BokehLights, colors)
        GlassBackground.AURORA -> prepareAurora(colors)
        GlassBackground.DUNES -> prepareDunes(colors)
        GlassBackground.SNOW -> prepareSnow(colors, snow)
        GlassBackground.PHOTO -> preparePhoto(photo)
    }

private fun PageScope.prepareLights(lights: List<PageLight>, colors: GlassColors): DrawScope.() -> Unit {
    val circles = lights.map { light ->
        val color = colors.light(light.hue, light.strength)
        val center = Offset(size.width * light.x, size.height * light.y)
        val radius = (size.reach * light.radius).coerceAtLeast(1f)
        val stops = light.falloff.map { (at, share) -> at to color.copy(alpha = color.alpha * share) }.toTypedArray()
        Triple(Brush.radialGradient(*stops, center = center, radius = radius), radius, center)
    }
    return { circles.forEach { (brush, radius, center) -> drawCircle(brush, radius, center) } }
}

private fun PageScope.prepareAurora(colors: GlassColors): DrawScope.() -> Unit {
    val width = (size.width / AuroraShrink).toInt().coerceAtLeast(1)
    val height = (size.height / AuroraShrink).toInt().coerceAtLeast(1)
    val image = renderImage(width, height) {
        AuroraRibbons.forEach { ribbon ->
            val color = colors.light(ribbon.hue, ribbon.strength)
            repeat(width) { column ->
                val stops = ribbon.at((column + 0.5f) / width)
                val start = stops.first().first
                val length = stops.last().first - start
                val gradient = stops.map { (y, share) -> (y - start) / length to color.copy(alpha = color.alpha * share) }.toTypedArray()
                drawRect(
                    Brush.verticalGradient(*gradient, startY = start * size.height, endY = (start + length) * size.height),
                    topLeft = Offset(column.toFloat(), 0f),
                    size = Size(1f, size.height)
                )
            }
        }
    }
    return {
        val area = IntSize(size.width.roundToInt(), size.height.roundToInt())
        drawImage(image, dstSize = area, filterQuality = FilterQuality.Low)
    }
}

private fun PageScope.prepareDunes(colors: GlassColors): DrawScope.() -> Unit {
    val sun = prepareLights(listOf(DuneSun), colors)
    val dunes = Ridges.map { ridge ->
        val path = Path().apply {
            moveTo(0f, size.height)
            for (step in 0..RidgeSteps) {
                val x = step / RidgeSteps.toFloat()
                lineTo(size.width * x, size.height * ridge.at(x))
            }
            lineTo(size.width, size.height)
            close()
        }
        path to Brush.verticalGradient(
            listOf(ridge.crest(colors), ridge.foot(colors)), startY = size.height * ridge.top, endY = size.height * ridge.bottom
        )
    }
    return {
        sun()
        dunes.forEach { (path, brush) -> drawPath(path, brush) }
    }
}

private const val RidgeSteps = 120

private fun PageScope.prepareSnow(colors: GlassColors, snow: SnowMask): DrawScope.() -> Unit {
    val glow = prepareLights(listOf(SnowGlow), colors)
    val mask = snow.get(size, this)
    val tint = ColorFilter.tint(flakeColor(colors))
    return {
        glow()
        drawImage(mask, colorFilter = tint)
    }
}

/** Fills the page with the middle of the [photo], or leaves it as it is without one. */
private fun PageScope.preparePhoto(photo: PagePhoto?): DrawScope.() -> Unit {
    if (photo == null || size.minDimension < 1f) return {}
    val image = photo.photo.light.image
    val scale = max(size.width / image.width, size.height / image.height)
    val shown = IntSize(
        (size.width / scale).roundToInt().coerceIn(1, image.width),
        (size.height / scale).roundToInt().coerceIn(1, image.height)
    )
    val start = IntOffset((image.width - shown.width) / 2, (image.height - shown.height) / 2)
    val area = IntSize(size.width.roundToInt(), size.height.roundToInt())
    return {
        if (photo.darkness < 1f) drawImage(photo.photo.light.image, start, shown, dstSize = area)
        if (photo.darkness > 0f) drawImage(photo.photo.dark.image, start, shown, dstSize = area, alpha = photo.darkness)
    }
}

/** An image of what [draw] draws at [drawnSize], scaled to [width] x [height]. */
internal fun Density.renderImage(
    width: Int,
    height: Int,
    config: ImageBitmapConfig = ImageBitmapConfig.Argb8888,
    drawnSize: Size = Size(width.toFloat(), height.toFloat()),
    draw: DrawScope.() -> Unit
): ImageBitmap {
    val image = ImageBitmap(width, height, config)
    val canvas = Canvas(image)
    canvas.scale(width / drawnSize.width, height / drawnSize.height)
    CanvasDrawScope().draw(this, LayoutDirection.Ltr, canvas, drawnSize, draw)
    return image
}
