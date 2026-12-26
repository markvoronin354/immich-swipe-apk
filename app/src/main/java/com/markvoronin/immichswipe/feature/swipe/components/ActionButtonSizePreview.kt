package com.markvoronin.immichswipe.feature.swipe.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.RotateRight
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.dp
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import com.markvoronin.immichswipe.core.IconPosition

/** The top of a pretend photo with two of its buttons, at [percent] of their normal size. */
@Composable
internal fun ActionButtonSizePreview(percent: Int, modifier: Modifier = Modifier) {
    val scheme = MaterialTheme.colorScheme
    // The dark theme's pastel accents are toned down for the glass buttons' white icons to stand out.
    val shade = if (scheme.surface.luminance() < 0.5f) 0.35f else 0f
    val photo = listOf(scheme.primary, scheme.tertiary).map { lerp(it, Color.Black, shade) }
    val backdrop = rememberLayerBackdrop()
    Box(
        modifier = modifier
            .fillMaxWidth()
            // Fixed, so the slider below stays under the finger: the largest button and its insets.
            .height(PreviewHeight)
            .clip(RoundedCornerShape(20.dp))
            .background(Brush.linearGradient(photo))
            .padding(cornerInset())
            .clearAndSetSemantics {}
    ) {
        CompositionLocalProvider(LocalSwipeActionButtonSize provides actionButtonSize(percent)) {
            listOf(
                Triple(Icons.AutoMirrored.Filled.RotateRight, Alignment.TopStart, IconPosition.TOP_LEFT),
                Triple(Icons.Default.Fullscreen, Alignment.TopEnd, IconPosition.TOP_RIGHT)
            ).forEach { (icon, alignment, corner) ->
                CompositionLocalProvider(LocalCardTab provides cardTab(corner)) {
                    SwipeActionIconButton(backdrop, Modifier.align(alignment), enabled = false, onClick = {}) {
                        Icon(icon, contentDescription = null, modifier = Modifier.size(24.dp))
                    }
                }
            }
        }
    }
}

private val PreviewHeight = 88.dp
