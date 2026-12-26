package com.markvoronin.immichswipe.ui.theme

import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffColorFilter
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.remember
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.isSimple
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.addOutline
import androidx.compose.ui.graphics.asAndroidPath
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection

/** Whether the app style draws its own surfaces, so that Material's containers, elevation and borders have to go. */
@Composable
@ReadOnlyComposable
fun hasOwnSurfaces(): Boolean = isNeumorphic() || isGlass()

/** A surface of one size in a style that draws its own: a [Relief] or a [GlassPane]. */
internal abstract class StyledSurface(shape: Shape, val size: Size, layoutDirection: LayoutDirection, density: Density) {
    val outline = shape.createOutline(size, layoutDirection, density)
    protected val outlinePath by lazy(LazyThreadSafetyMode.NONE) { Path().apply { addOutline(outline) } }

    /** Draws it raised, [sunken], or anything between. */
    abstract fun DrawScope.draw(sunken: Float = 0f, alpha: Float = 1f)

    /** A shadow on whatever is behind the surface, rather than on the page. */
    abstract fun DrawScope.drawCastShadow()

    /** The blurred outline, for shadows and glows. */
    protected fun outerTile(blur: Float): ReliefTile {
        val radius = cornerRadius()
        return if (radius != null) {
            ReliefTiles.outer(size.width, size.height, radius, blur)
        } else {
            ReliefTiles.outer(androidPath(), size.width, size.height, blur)
        }
    }

    protected fun DrawScope.drawTile(tile: ReliefTile, offsetX: Float, offsetY: Float, paint: Paint, alpha: Float) {
        paint.alpha = (alpha * 255).toInt()
        val surface = this@StyledSurface.size
        drawIntoCanvas { tile.draw(it.nativeCanvas, surface.width, surface.height, offsetX, offsetY, paint) }
    }

    /** The radius shared by all corners, or null if this isn't such a rounded rectangle. */
    protected fun cornerRadius(): Float? = when (outline) {
        is Outline.Rectangle -> 0f
        is Outline.Rounded -> outline.roundRect.topLeftCornerRadius.x.takeIf { outline.roundRect.isSimple }
        is Outline.Generic -> null
    }

    protected fun androidPath(): android.graphics.Path = when (outline) {
        is Outline.Generic -> outline.path
        is Outline.Rounded -> Path().apply { addRoundRect(outline.roundRect) }
        is Outline.Rectangle -> Path().apply { addRect(outline.rect) }
    }.asAndroidPath()
}

/** For drawing a [ReliefTile] in [color]. */
internal fun tintPaint(color: Color) = Paint(Paint.FILTER_BITMAP_FLAG).apply {
    colorFilter = PorterDuffColorFilter(color.toArgb(), PorterDuff.Mode.SRC_IN)
}

/** Makes the surfaces of the current app style, all with the same colors. */
internal fun interface SurfaceFactory {
    fun create(shape: Shape, size: Size, layoutDirection: LayoutDirection, density: Density, depth: ReliefDepth): StyledSurface
}

/**
 * For surfaces colored with [face], if given. In the glass style, one that [isTinted] is tinted glass instead. Null in the
 * standard style, where Material's components draw them.
 */
@Composable
internal fun rememberSurfaceFactory(face: Color = Color.Unspecified, isTinted: Boolean = false): SurfaceFactory? {
    val relief = LocalReliefColors.current
    val glass = LocalGlassColors.current
    return remember(relief, glass, face, isTinted) {
        when {
            relief != null -> {
                val palette = ReliefPalette(relief, face)
                SurfaceFactory { shape, size, direction, density, depth -> Relief(shape, size, direction, density, depth, palette) }
            }

            glass != null -> {
                val palette = if (isTinted) GlassPalette(glass, isTinted = true) else GlassPalette(glass, face)
                SurfaceFactory { shape, size, direction, density, depth -> GlassPane(shape, size, direction, density, depth, palette) }
            }

            else -> null
        }
    }
}
