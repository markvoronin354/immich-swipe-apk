package com.markvoronin.immichswipe.feature.swipe.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.sin
import kotlin.random.Random

private const val PIECE_COUNT = 70
private const val DURATION_SECONDS = 1.6f
private const val FADE_START = 0.6f

// In dp per second (squared): the drag stops the burst quickly, then gravity takes over.
private const val DRAG = 3.2f
private const val GRAVITY = 420f

private class ConfettiPiece(random: Random) {
    // Mostly upwards, up to 80 degrees to either side.
    private val angle = (-90f + (random.nextFloat() * 2 - 1) * 80f) * PI.toFloat() / 180f
    private val speed = 250f + random.nextFloat() * 750f
    val width = 6f + random.nextFloat() * 5f
    val height = if (random.nextFloat() < 0.35f) width else width * 0.55f
    val isRound = height == width
    val colorIndex = random.nextInt(Int.MAX_VALUE)
    val startRotation = random.nextFloat() * 360f
    val spin = (random.nextFloat() * 2 - 1) * 540f
    val tumble = 6f + random.nextFloat() * 8f

    /** Offset from the origin in dp, [t] seconds after the burst. */
    fun offsetAt(t: Float): Offset {
        val travelled = speed * (1 - exp(-DRAG * t)) / DRAG
        return Offset(cos(angle) * travelled, sin(angle) * travelled + GRAVITY * t * t / 2)
    }
}

/**
 * One burst of confetti from [originInRoot], which falls and fades out. It starts once the origin is known,
 * takes no touches, and draws nothing when system animations are off.
 */
@Composable
internal fun ConfettiBurst(originInRoot: () -> Offset?, modifier: Modifier = Modifier) {
    val scheme = MaterialTheme.colorScheme
    val colors = remember(scheme) { listOf(scheme.primary, scheme.secondary, scheme.tertiary, scheme.primaryContainer) }
    val pieces = remember { Random.Default.let { random -> List(PIECE_COUNT) { ConfettiPiece(random) } } }
    var canvasInRoot by remember { mutableStateOf(Offset.Zero) }

    // Plain clock time, not a motionScheme spring: the physics above already shapes the movement.
    val progress = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        progress.animateTo(1f, tween((DURATION_SECONDS * 1000).toInt(), easing = LinearEasing))
    }

    Canvas(modifier.onGloballyPositioned { canvasInRoot = it.positionInRoot() }) {
        val now = progress.value
        if (now <= 0f || now >= 1f) return@Canvas
        val origin = (originInRoot() ?: return@Canvas) - canvasInRoot
        val seconds = now * DURATION_SECONDS
        val alpha = ((1f - now) / (1f - FADE_START)).coerceAtMost(1f)

        pieces.forEach { piece ->
            val center = origin + piece.offsetAt(seconds) * density
            val size = Size(piece.width.dp.toPx(), piece.height.dp.toPx())
            withTransform({
                translate(center.x, center.y)
                rotate(piece.startRotation + piece.spin * seconds, pivot = Offset.Zero)
                // Seen edge-on and flat in turn, as if it tumbles.
                scale(1f, abs(cos(piece.tumble * seconds)).coerceAtLeast(0.15f), pivot = Offset.Zero)
            }) {
                drawRoundRect(
                    color = colors[piece.colorIndex % colors.size],
                    topLeft = Offset(-size.width / 2, -size.height / 2),
                    size = size,
                    cornerRadius = CornerRadius(if (piece.isRound) size.width / 2 else 1.dp.toPx()),
                    alpha = alpha
                )
            }
        }
    }
}
