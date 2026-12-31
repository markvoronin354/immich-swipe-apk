package com.markvoronin.immichswipe.feature.common

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.markvoronin.immichswipe.ui.theme.reliefLayer

private const val STAGGER_MILLIS = 50
private const val RISE_MILLIS = 520
internal val RiseDistance = 28.dp

/** How long a cookie shape takes to turn into place: a little longer than the rows, so it is the last to settle. */
internal const val COOKIE_TURN_MILLIS = 720

// Takes its time to settle, but doesn't rush the start: the popup itself is still fading in then.
private val SettleEasing = CubicBezierEasing(0.25f, 0.4f, 0.15f, 1f)

/** 0 to 1, once, when the caller enters the screen. The higher its [index] in the cascade, the later it starts. */
@Composable
internal fun rememberCascadeProgress(index: Int, durationMillis: Int = RISE_MILLIS): State<Float> {
    val progress = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        // A popup's first frame is its slowest: starting after it keeps the beginning visible.
        withFrameNanos { }
        progress.animateTo(1f, tween(durationMillis, delayMillis = index * STAGGER_MILLIS, easing = SettleEasing))
    }
    return progress.asState()
}

/** Rises into place while fading in, a beat after the item with the previous [index]. */
@Composable
internal fun Modifier.cascadeIn(index: Int): Modifier {
    val progress = rememberCascadeProgress(index)
    return reliefLayer {
        alpha = progress.value
        translationY = (1f - progress.value) * RiseDistance.toPx()
    }
}

// Items further down than this rise together with it; they are below the screen anyway.
private const val MAX_CLOCK_INDEX = 14
private const val CLOCK_MILLIS = RISE_MILLIS + MAX_CLOCK_INDEX * STAGGER_MILLIS

/**
 * One clock for a whole cascade, for items that can enter the composition at any time, like those of a lazy list: what
 * is scrolled in after the cascade is simply there. It plays once, unless it is already [finished].
 */
@Stable
internal class CascadeClock(finished: Boolean = false) {
    private val millis = Animatable(0f)

    var isFinished by mutableStateOf(finished)
        private set

    suspend fun play() {
        if (isFinished) return
        try {
            // As in [rememberCascadeProgress].
            withFrameNanos { }
            millis.animateTo(CLOCK_MILLIS.toFloat(), tween(CLOCK_MILLIS, easing = LinearEasing))
        } finally {
            finish()
        }
    }

    /** Puts everything in its place at once. */
    fun finish() {
        isFinished = true
    }

    /** 0 to 1. The higher the [index], the later it starts. */
    fun progress(index: Int): Float {
        if (isFinished) return 1f
        val start = index.coerceAtMost(MAX_CLOCK_INDEX) * STAGGER_MILLIS
        return SettleEasing.transform(((millis.value - start) / RISE_MILLIS).coerceIn(0f, 1f))
    }
}

/** Like the other [cascadeIn], but on a shared [clock]. */
@Composable
internal fun Modifier.cascadeIn(clock: CascadeClock, index: Int): Modifier {
    if (clock.isFinished) return this
    return reliefLayer {
        val progress = clock.progress(index)
        alpha = progress
        translationY = (1f - progress) * RiseDistance.toPx()
    }
}
