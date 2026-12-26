package com.markvoronin.immichswipe.ui.theme

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color

/** What everything else in a window lies on: the background color, or the page behind the glass in the glass style. */
@Composable
fun AppPage(content: @Composable () -> Unit) {
    val dialogBackdrop = remember { DialogBackdrop() }
    val pageBackdrop = remember { PageBackdrop() }
    Surface(
        modifier = Modifier.fillMaxSize().blurredBehindDialogs(dialogBackdrop).glassPage(pageBackdrop),
        color = paneContainerColor(MaterialTheme.colorScheme.background),
        contentColor = MaterialTheme.colorScheme.onBackground
    ) {
        Box(propagateMinConstraints = true) {
            if (isGlass()) PageBackdropImages(pageBackdrop, Modifier.matchParentSize())
            CompositionLocalProvider(LocalDialogBackdrop provides dialogBackdrop, LocalPageBackdrop provides pageBackdrop, content = content)
        }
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

/** Where the lights are, as a fraction of the page, and their radius as a fraction of its width. */
private class PageLight(val x: Float, val y: Float, val radius: Float)

private val PageLights = listOf(PageLight(0.88f, 0.2f, 0.4f), PageLight(0f, 0.43f, 0.46f), PageLight(0.5f, 0.66f, 0.42f))

/** Draws the page behind the glass, unless a photo in the [backdrop] hides it. */
@Composable
internal fun Modifier.glassPage(backdrop: PageBackdrop? = null): Modifier {
    val colors = LocalGlassColors.current ?: return this
    return drawWithCache {
        // Runs at 160 degrees: down, and a little to the right.
        val (start, middle, end) = colors.page
        val page = angledGradient(size, Offset(0.342f, 0.94f), 0f to start, 0.45f to middle, 1f to end)
        val lights = PageLights.zip(colors.lights) { light, color ->
            // Stops along a bell curve, as a plain fade has a visible tip and edge.
            Brush.radialGradient(
                0f to color,
                0.25f to color.copy(alpha = color.alpha * 0.78f),
                0.5f to color.copy(alpha = color.alpha * 0.36f),
                0.75f to color.copy(alpha = color.alpha * 0.09f),
                1f to color.copy(alpha = 0f),
                center = Offset(size.width * light.x, size.height * light.y),
                radius = size.width * light.radius
            )
        }
        onDrawBehind {
            if (backdrop?.isCovering == true) return@onDrawBehind
            drawRect(page)
            lights.forEach { drawRect(it) }
        }
    }
}
