package com.markvoronin.immichswipe.feature.common

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.markvoronin.immichswipe.ui.theme.reliefLayer

private const val STAGGER_MILLIS = 50
private const val RISE_MILLIS = 520
private val RiseDistance = 28.dp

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
