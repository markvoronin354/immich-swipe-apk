package com.markvoronin.immichswipe.feature.swipe.components

import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.indication
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.LocalContentColor
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.kyant.backdrop.Backdrop
import com.markvoronin.immichswipe.ui.theme.floating
import com.markvoronin.immichswipe.ui.theme.isNeumorphic

/** A button's normal size, the 48dp minimum touch target: a 28dp icon with 10dp around it. */
internal val SwipeActionButtonSize = 48.dp

/** A button's size at [percent] of the normal one, as set in the settings. */
internal fun actionButtonSize(percent: Int): Dp = SwipeActionButtonSize * (percent / 100f)

/** The space between a neumorphic button, smaller to leave more of the photo in sight, and the edge of its touch target. */
internal val SolidButtonInset = 6.dp

/** The 24dp icons are drawn 20dp in a normal-size neumorphic button. */
private const val SolidIconScale = 20f / 24f

/** The 24dp icons are drawn 28dp in a normal-size button. */
private const val IconScale = 28f / 24f

/** The side of the card's round buttons; `ActionButtonsOverlay` shrinks it when a corner's buttons wouldn't fit. */
internal val LocalSwipeActionButtonSize = compositionLocalOf<Dp> { SwipeActionButtonSize }

/** True when the button sits in a pill with its neighbours, which draws the glass; the button then has none of its own. */
internal val LocalSwipeActionButtonMerged = compositionLocalOf { false }

@Composable
fun SwipeActionIconButton(
    backdrop: Backdrop,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    onLongClick: (() -> Unit)? = null,
    onClick: () -> Unit,
    content: @Composable () -> Unit
) {
    val size = LocalSwipeActionButtonSize.current
    val merged = LocalSwipeActionButtonMerged.current
    if (isNeumorphic()) {
        val interactionSource = remember { MutableInteractionSource() }
        Box(
            contentAlignment = Alignment.Center,
            modifier = modifier
                .size(size)
                .combinedClickable(interactionSource, indication = null, enabled = enabled, onLongClick = onLongClick, onClick = onClick)
                .padding(SolidButtonInset)
                .then(if (merged) Modifier else Modifier.floating(CircleShape))
                .clip(CircleShape)
                .indication(interactionSource, LocalIndication.current)
        ) {
            CompositionLocalProvider(LocalContentColor provides badgeContentColor(isOnCard = true)) {
                ScaledIcon(size, SolidIconScale, content)
            }
        }
        return
    }
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .size(size)
            .then(if (merged) Modifier else Modifier.glassCircle(backdrop))
            .clip(if (merged) RectangleShape else CircleShape)
            .combinedClickable(
                enabled = enabled,
                onClick = onClick,
                onLongClick = onLongClick
            )
    ) {
        CompositionLocalProvider(LocalContentColor provides Color.White) {
            ScaledIcon(size, IconScale, content)
        }
    }
}

/** The icon grows and shrinks with its button. It does so through the density, as stretching it would blur it. */
@Composable
private fun ScaledIcon(buttonSize: Dp, scale: Float, content: @Composable () -> Unit) {
    val density = LocalDensity.current
    Box(modifier = Modifier.scale(scale)) {
        CompositionLocalProvider(
            LocalDensity provides Density(density.density * (buttonSize / SwipeActionButtonSize), density.fontScale),
            content = content
        )
    }
}
