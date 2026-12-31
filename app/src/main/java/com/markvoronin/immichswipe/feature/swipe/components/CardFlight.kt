package com.markvoronin.immichswipe.feature.swipe.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.animation.core.Easing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.TweenSpec
import androidx.compose.animation.core.tween
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.sign
import kotlin.math.sqrt

// How a card that was let go of speeds up, in pixels per second squared. Lower is softer.
private const val FlightAcceleration = 25_000f

// In pixels per second. Keeps the hardest flicks visible.
internal const val MaxLaunchSpeed = 8_000f

/**
 * A flight over [distance] pixels that starts at [launchSpeed] and speeds up steadily from there, so a slowly released
 * card glides off and a flicked one keeps its pace.
 */
internal fun flightSpec(distance: Float, launchSpeed: Float): TweenSpec<Float> {
    if (distance <= 0f) return tween(0)
    val endSpeed = sqrt(launchSpeed * launchSpeed + 2f * FlightAcceleration * distance)
    val seconds = (endSpeed - launchSpeed) / FlightAcceleration
    // The part of the way the card would cover without speeding up.
    val coasted = (launchSpeed * seconds / distance).coerceIn(0f, 1f)
    return tween((seconds * 1000f).roundToInt(), easing = Easing { it * (coasted + (1f - coasted) * it) })
}

/** The flight of a card at [from] to [target], let go of with [velocity]. Moving away from the target counts as standing still. */
internal fun flightSpec(from: Float, target: Float, velocity: Float): TweenSpec<Float> {
    val way = target - from
    return flightSpec(abs(way), launchSpeed = (velocity * sign(way)).coerceIn(0f, MaxLaunchSpeed))
}

/**
 * Flies a released card off [along] one axis to [target], starting at the [velocity] it was let go of with. With [across]
 * given, it also drifts on along the other axis, never faster than it was launched so it can't change direction.
 */
internal suspend fun flyOff(
    along: Animatable<Float, AnimationVector1D>,
    target: Float,
    velocity: Float,
    across: Animatable<Float, AnimationVector1D>? = null,
    acrossVelocity: Float = 0f
) {
    val launchSpeed = (velocity * sign(target - along.value)).coerceIn(0f, MaxLaunchSpeed)
    val spec = flightSpec(along.value, target, velocity)
    coroutineScope {
        if (across != null) {
            val drift = acrossVelocity.coerceIn(-launchSpeed, launchSpeed) * spec.durationMillis / 1000f
            launch { across.animateTo(across.value + drift, tween(spec.durationMillis, easing = LinearEasing)) }
        }
        along.animateTo(target, spec)
    }
}
