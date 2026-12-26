package com.markvoronin.immichswipe.ui.theme

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.toRect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.layer.drawLayer
import com.markvoronin.immichswipe.core.GlassBackground

/** What everything else in a window lies on: the background color, or the page behind the glass in the glass style. */
@Composable
fun AppPage(content: @Composable () -> Unit) {
    val dialogBackdrop = remember { DialogBackdrop() }
    Surface(
        modifier = Modifier.fillMaxSize().blurredBehindDialogs(dialogBackdrop).glassPage(),
        color = paneContainerColor(MaterialTheme.colorScheme.background),
        contentColor = MaterialTheme.colorScheme.onBackground
    ) {
        CompositionLocalProvider(LocalDialogBackdrop provides dialogBackdrop, content = content)
    }
}

/** For the container color of a component behind which a pane or the page is drawn in the glass style. */
@Composable
@ReadOnlyComposable
internal fun paneContainerColor(other: Color): Color = if (isGlass()) Color.Transparent else other

/**
 * The background of a page within an [AppPage]. In the glass style it has none: the [AppPage] stays still behind the
 * pages while they slide and scroll.
 */
@Composable
fun Modifier.pageBackground(): Modifier =
    if (isGlass()) this else background(MaterialTheme.colorScheme.background)

/** Draws the page behind the glass with its [background]. */
@Composable
internal fun Modifier.glassPage(background: GlassBackground = LocalGlassBackground.current): Modifier {
    val current = LocalGlassColors.current ?: return this
    val photo = LocalPagePhoto.current
    // The colors are the photo's while it is chosen, but the previews of the other backgrounds are still in the palette's.
    val isPreview = photo != null && background != LocalGlassBackground.current && background != GlassBackground.PHOTO
    val colors = if (isPreview) current.copy(page = photo.palettePage) else current
    val snow = remember { SnowMask() }
    val frost = remember(background, colors) {
        if (!background.hasDetail) return@remember null
        PageFrost { PageScope(size, this).preparePage(background, colors, snow, photo = null)() }
    }
    return frostSource(frost).drawWithCache {
        val drawPage = PageScope(size, this).preparePage(background, colors, snow, photo)
        // It covers the screen with several gradients, which is too much for every frame of an animation on top of it.
        val page = kept(size.toRect()) { drawPage() }
        onDrawBehind { drawLayer(page) }
    }
}

private fun PageScope.preparePage(background: GlassBackground, colors: GlassColors, snow: SnowMask, photo: PagePhoto?): DrawScope.() -> Unit {
    // Runs at 160 degrees: down, and a little to the right.
    val (start, middle, end) = colors.page
    val page = angledGradient(size, PageDirection, 0f to start, PageMiddle to middle, 1f to end)
    val drawBackground = prepareBackground(background, colors, snow, photo)
    return {
        drawRect(page)
        clipRect { drawBackground() }
    }
}

internal val PageDirection = Offset(0.342f, 0.94f)
internal const val PageMiddle = 0.45f
