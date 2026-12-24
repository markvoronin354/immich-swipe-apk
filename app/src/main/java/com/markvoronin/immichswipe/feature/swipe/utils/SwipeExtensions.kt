package com.markvoronin.immichswipe.feature.swipe.utils

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.layout
import com.markvoronin.immichswipe.core.IconPosition

val MaterialGreen = Color(0xFF2E7D32)
val KeepGreen = Color(0xFF00C853)
val MaterialRed = Color(0xFFC62828)


fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

fun IconPosition.toHorizontalAlignment(): Alignment.Horizontal = when (this) {
    IconPosition.TOP_LEFT, IconPosition.BOTTOM_LEFT -> Alignment.Start
    else -> Alignment.End
}

private class ContinuousRotation(var angle: Int) {
    var target = angle.toFloat()
}

/** Animation target for a 0/90/180/270 [angle] that keeps turning clockwise when 270 wraps to 0. */
@Composable
fun rememberContinuousRotation(angle: Int): Float {
    val state = remember { ContinuousRotation(angle) }
    if (angle != state.angle) {
        val delta = angle - state.angle
        state.target += if (delta == -270) 90 else delta
        state.angle = angle
    }
    return state.target
}

// Keeps a photo grabbed around its middle from sliding along stiffly.
private const val MinTilt = 0.35f

/**
 * How a dragged photo tilts when held at [grabY] of its [height]: 1 at the top edge down to -1 at the bottom edge, where
 * it swings the other way like a real print.
 */
fun tiltFactor(grabY: Float, height: Float): Float {
    if (height <= 0f) return 1f
    val factor = (1f - 2f * grabY / height).coerceIn(-1f, 1f)
    return if (factor >= 0f) factor.coerceAtLeast(MinTilt) else factor.coerceAtMost(-MinTilt)
}

fun Modifier.rotateLayout(rotation: Int) = layout { measurable, constraints ->
    val isRotated = (rotation % 180) != 0
    val newConstraints = if (isRotated) {
        androidx.compose.ui.unit.Constraints(
            minWidth = constraints.minHeight,
            maxWidth = constraints.maxHeight,
            minHeight = constraints.minWidth,
            maxHeight = constraints.maxWidth,
        )
    } else constraints
    val placeable = measurable.measure(newConstraints)
    if (isRotated) {
        layout(placeable.height, placeable.width) {
            placeable.place((placeable.height - placeable.width) / 2, (placeable.width - placeable.height) / 2)
        }
    } else {
        layout(placeable.width, placeable.height) {
            placeable.place(0, 0)
        }
    }
}
