package com.markvoronin.immichswipe.ui.theme

import androidx.compose.foundation.background
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.State
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.toSize

/**
 * The surfaces [floating] over a photo and the page behind it. Their relief is painted on that page, so the photo covers
 * it and it only shows beside the photo. It fades with the surfaces, by [alpha].
 */
@Stable
internal class FloatingSurfaces(val alpha: State<Float>) {
    private val placed = mutableStateMapOf<Any, FloatingSurface>()
    private var page: LayoutCoordinates? = null

    val all: Collection<FloatingSurface> get() = placed.values

    /** For the page, which the surfaces are positioned in. */
    val pageModifier = Modifier.onPlaced { page = it }

    fun place(key: Any, shape: Shape, coordinates: LayoutCoordinates) {
        val page = page?.takeIf { it.isAttached } ?: return
        placed[key] = FloatingSurface(shape, Rect(page.localPositionOf(coordinates, Offset.Zero), coordinates.size.toSize()))
    }

    fun remove(key: Any) {
        placed.remove(key)
    }
}

internal data class FloatingSurface(val shape: Shape, val bounds: Rect)

internal val LocalFloatingSurfaces = compositionLocalOf<FloatingSurfaces?> { null }

/** Paints the light and shadow of the [surfaces] floating above, on their page or on anything that covers all of it. */
@Composable
internal fun Modifier.reliefOf(surfaces: FloatingSurfaces?): Modifier {
    val colors = LocalReliefColors.current
    if (colors == null || surfaces == null) return this
    val palette = remember(colors) { ReliefPalette(colors) }
    return drawWithCache {
        val reliefs = surfaces.all.map { (shape, bounds) ->
            bounds.topLeft to Relief(shape, bounds.size, layoutDirection, this, ReliefDepth.MEDIUM, palette)
        }
        onDrawBehind {
            reliefs.forEach { (position, relief) ->
                translate(position.x, position.y) { with(relief) { drawSurroundings(surfaces.alpha.value.coerceIn(0f, 1f)) } }
            }
        }
    }
}

/**
 * A neumorphic surface over a photo. There is no page to light up there, so it throws a plain shadow instead. Beside the
 * photo it also stands out of the page, with the relief that [reliefOf] paints there.
 */
@Composable
internal fun Modifier.floating(shape: Shape): Modifier {
    val colors = LocalReliefColors.current ?: return this
    return trackedBy(LocalFloatingSurfaces.current, shape)
        .shadow(8.dp, shape)
        .background(Brush.linearGradient(listOf(colors.faceStart, colors.faceEnd)), shape)
}

@Composable
private fun Modifier.trackedBy(surfaces: FloatingSurfaces?, shape: Shape): Modifier {
    if (surfaces == null) return this
    val key = remember { Any() }
    DisposableEffect(surfaces) { onDispose { surfaces.remove(key) } }
    return onGloballyPositioned { surfaces.place(key, shape, it) }
}
