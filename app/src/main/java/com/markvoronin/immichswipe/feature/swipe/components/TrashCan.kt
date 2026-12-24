package com.markvoronin.immichswipe.feature.swipe.components

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.unit.dp

/** Size of the can. It is drawn standing on the origin, so everything in it has a negative y. */
internal object TrashCan {
    val width = 76.dp
    val baseWidth = 60.dp
    val bodyHeight = 78.dp
    val lidWidth = 90.dp
    val lidHeight = 10.dp
    val lidGap = 2.dp
    val handleHeight = 8.dp
    val height = bodyHeight + lidGap + lidHeight + handleHeight
}

private const val LID_OPEN_DEGREES = 108f

internal class TrashCanColors(val body: Color, val ribs: Color, val inside: Color)

@Composable
internal fun rememberTrashCanColors(): TrashCanColors {
    val scheme = MaterialTheme.colorScheme
    return remember(scheme) {
        // Something this big in the plain error color would shout. Dark themes use a paler one, which soon looks muddy.
        val isDark = scheme.surface.luminance() < 0.5f
        val body = lerp(scheme.error, scheme.surfaceContainerHigh, if (isDark) 0.15f else 0.4f)
        TrashCanColors(
            body = body,
            ribs = scheme.onError.copy(alpha = 0.4f),
            inside = lerp(body, Color.Black, 0.55f)
        )
    }
}

/** The far side of the opening. Photos go between this and [drawTrashCanFront]. */
internal fun DrawScope.drawTrashCanBack(colors: TrashCanColors) {
    val width = TrashCan.width.toPx() - 4.dp.toPx()
    drawRoundRect(
        color = colors.inside,
        topLeft = Offset(-width / 2, -TrashCan.bodyHeight.toPx() - 6.dp.toPx()),
        size = Size(width, 14.dp.toPx()),
        cornerRadius = CornerRadius(6.dp.toPx())
    )
}

/** The body and the lid, which is hinged on the right; [lidOpen] goes from 0 (closed) to 1. */
internal fun DrawScope.drawTrashCanFront(colors: TrashCanColors, lidOpen: Float) {
    val top = -TrashCan.bodyHeight.toPx()
    val halfTop = TrashCan.width.toPx() / 2
    val halfBase = TrashCan.baseWidth.toPx() / 2
    val corner = 12.dp.toPx()
    val body = Path().apply {
        moveTo(-halfTop, top)
        lineTo(halfTop, top)
        lineTo(halfBase, -corner)
        quadraticTo(halfBase, 0f, halfBase - corner, 0f)
        lineTo(corner - halfBase, 0f)
        quadraticTo(-halfBase, 0f, -halfBase, -corner)
        close()
    }
    drawPath(body, colors.body)
    for (side in -1..1) {
        drawLine(
            color = colors.ribs,
            start = Offset(side * 19.dp.toPx(), top + 18.dp.toPx()),
            end = Offset(side * 15.dp.toPx(), -16.dp.toPx()),
            strokeWidth = 5.dp.toPx(),
            cap = StrokeCap.Round
        )
    }

    val lid = Size(TrashCan.lidWidth.toPx(), TrashCan.lidHeight.toPx())
    val lidTop = top - TrashCan.lidGap.toPx() - lid.height
    val hinge = Offset(lid.width / 2 - lid.height / 2, lidTop + lid.height / 2)
    rotate(LID_OPEN_DEGREES * lidOpen, pivot = hinge) {
        val handle = Size(30.dp.toPx(), TrashCan.handleHeight.toPx())
        // Reaches down behind the lid, so only its top corners look round.
        drawRoundRect(
            color = colors.body,
            topLeft = Offset(-handle.width / 2, lidTop - handle.height),
            size = Size(handle.width, handle.height * 2),
            cornerRadius = CornerRadius(5.dp.toPx())
        )
        drawRoundRect(
            color = colors.body,
            topLeft = Offset(-lid.width / 2, lidTop),
            size = lid,
            cornerRadius = CornerRadius(lid.height / 2)
        )
    }
}
