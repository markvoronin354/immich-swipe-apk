package com.markvoronin.immichswipe.ui.theme

import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.layout.Spacer
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import kotlinx.coroutines.launch

/** What is behind the glass on an [AppPage]: its own colors, or those of the photo being shown. */
@Stable
internal class PageBackdrop {
    /** The colors of a photo, or null for the page's own. The page fades over to them. */
    var image by mutableStateOf<ImageBitmap?>(null)

    /** Those fading in, each over the ones before it. */
    val layers = mutableStateListOf<Layer>()

    class Layer(val image: ImageBitmap?) {
        val alpha = Animatable(0f)
    }

    /** Whether a photo hides the page completely, which then needn't be drawn. */
    val isCovering by derivedStateOf {
        layers.none { it.image == null } && layers.any { it.alpha.value >= 1f }
    }

    /** How visible each layer's image is, given that a layer without one uncovers the page again. */
    fun visibleImages(): List<Pair<ImageBitmap, Float>> {
        var uncovered = 0f
        return layers.asReversed().mapNotNull { layer ->
            val alpha = layer.alpha.value.coerceIn(0f, 1f)
            val visible = alpha * (1f - uncovered)
            if (layer.image == null) uncovered += (1f - uncovered) * alpha
            layer.image?.let { it to visible }
        }.asReversed()
    }
}

/** Set on an [AppPage]. */
internal val LocalPageBackdrop = compositionLocalOf<PageBackdrop?> { null }

@Composable
internal fun PageBackdropImages(backdrop: PageBackdrop, modifier: Modifier = Modifier) {
    val spec = MaterialTheme.motionScheme.slowEffectsSpec<Float>()
    LaunchedEffect(backdrop, spec) {
        snapshotFlow { backdrop.image }.collect { image ->
            if (image == backdrop.layers.lastOrNull()?.image) return@collect
            launch {
                val layer = PageBackdrop.Layer(image)
                backdrop.layers += layer
                layer.alpha.animateTo(1f, spec)
                // Everything below is covered now.
                val index = backdrop.layers.indexOf(layer)
                if (index >= 0) backdrop.layers.removeRange(0, if (image == null) index + 1 else index)
            }
        }
    }
    // In a layer of its own, so that fading it doesn't redraw what is on the page.
    Spacer(
        modifier
            .graphicsLayer()
            .drawBehind { backdrop.visibleImages().forEach { (image, alpha) -> if (alpha > 0f) drawStretched(image, alpha) } }
    )
}
