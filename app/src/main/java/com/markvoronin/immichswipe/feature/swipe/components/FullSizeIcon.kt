package com.markvoronin.immichswipe.feature.swipe.components

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.absoluteOffset
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Hd
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.outlined.Hd
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.AbsoluteAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.markvoronin.immichswipe.R

private val LockSize = 13.dp

// How far the lock sticks out of the icon's corner, so the letters stay readable.
private val LockOverhang = 5.dp
private val LockCutoutRadius = 7.5.dp

/** The full-resolution button's icon: outlined when off, filled when on, and with a lock in its corner when it stays on. */
@Composable
internal fun FullSizeIcon(
    isFullSize: Boolean,
    isLocked: Boolean,
    contentDescription: String?,
    modifier: Modifier = Modifier
) {
    val lockScale by animateFloatAsState(
        targetValue = if (isLocked) 1f else 0f,
        animationSpec = MaterialTheme.motionScheme.defaultSpatialSpec(),
        label = "FullSizeLock"
    )
    Box(modifier) {
        Crossfade(
            targetState = isFullSize || isLocked,
            animationSpec = MaterialTheme.motionScheme.defaultEffectsSpec(),
            label = "FullSizeIcon",
            // The lock gets a clear edge around it, whatever is behind the button.
            modifier = Modifier
                .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
                .drawWithContent {
                    drawContent()
                    val lockCenter = LockOverhang.toPx() - LockSize.toPx() / 2
                    drawCircle(
                        color = Color.Black,
                        radius = LockCutoutRadius.toPx() * lockScale.coerceAtLeast(0f),
                        center = Offset(size.width + lockCenter, size.height + lockCenter),
                        blendMode = BlendMode.DstOut
                    )
                }
        ) { isFilled ->
            Icon(
                imageVector = if (isFilled) Icons.Default.Hd else Icons.Outlined.Hd,
                contentDescription = contentDescription,
                modifier = Modifier.size(24.dp)
            )
        }
        if (isLocked || lockScale > 0f) {
            Icon(
                imageVector = Icons.Default.Lock,
                contentDescription = if (isLocked) stringResource(R.string.cd_full_size_locked) else null,
                modifier = Modifier
                    .align(AbsoluteAlignment.BottomRight)
                    .absoluteOffset(LockOverhang, LockOverhang)
                    .size(LockSize)
                    .graphicsLayer {
                        scaleX = lockScale
                        scaleY = lockScale
                    }
            )
        }
    }
}
