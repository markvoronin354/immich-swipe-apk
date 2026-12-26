package com.markvoronin.immichswipe.feature.swipe.components

import android.graphics.Outline as ViewOutline
import android.view.View
import android.view.ViewOutlineProvider
import androidx.annotation.OptIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.media3.common.util.UnstableApi
import androidx.media3.ui.PlayerView
import com.markvoronin.immichswipe.feature.duplicates.components.fitRect
import com.markvoronin.immichswipe.ui.theme.hasOwnSurfaces

/** The corners of the photo itself on a card, which its card only rounds when it fills it. Square in the standard style. */
@Composable
@ReadOnlyComposable
internal fun photoCorner(): Dp = if (hasOwnSurfaces()) cardPhotoCorner() else 0.dp

/** Rounds a photo of [photoSize] by [photoCorner], where [ContentScale.Fit] puts it in these bounds. */
@Composable
internal fun Modifier.photoCorners(photoSize: Size): Modifier {
    val corner = photoCorner()
    if (corner == 0.dp || photoSize == Size.Unspecified || photoSize.isEmpty()) return this
    return clip(remember(photoSize, corner) { FittedShape(photoSize, corner) })
}

private class FittedShape(private val content: Size, private val corner: Dp) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
        val bounds = fitRect(size, content.width / content.height)
        val radius = with(density) { corner.toPx() }.coerceAtMost(bounds.minDimension / 2)
        return Outline.Rounded(RoundRect(bounds, CornerRadius(radius)))
    }
}

/** The [photoCorners] of a video: the frame around it already has its size. */
@OptIn(UnstableApi::class)
internal fun PlayerView.roundVideo(radius: Float) {
    val frame = findViewById<View>(androidx.media3.ui.R.id.exo_content_frame) ?: return
    val outline = RoundedOutline(radius)
    if (frame.outlineProvider != outline) frame.outlineProvider = outline
    frame.clipToOutline = radius > 0f
}

private data class RoundedOutline(private val radius: Float) : ViewOutlineProvider() {
    override fun getOutline(view: View, outline: ViewOutline) = outline.setRoundRect(0, 0, view.width, view.height, radius)
}
