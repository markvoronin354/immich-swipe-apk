package com.markvoronin.immichswipe.feature.duplicates.components

import android.content.Context
import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import coil3.imageLoader
import coil3.request.ImageRequest
import coil3.request.allowHardware
import coil3.toBitmap
import com.markvoronin.immichswipe.domain.model.Asset
import com.markvoronin.immichswipe.ui.theme.toViewerBackdrop
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.max
import kotlin.math.roundToInt

// Ends up far smaller, but this is as little as it takes to look like the photo.
private const val LoadedSize = 256

/** A dark, blurred copy of the photo, or of a video's thumbnail, behind it. Moving on to another one, it fades over. */
@Composable
internal fun PhotoBackdrop(asset: Asset, baseUrl: String, alpha: () -> Float, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val fadeSpec = MaterialTheme.motionScheme.slowEffectsSpec<Float>()
    val fade = remember { Animatable(1f) }
    var previous by remember { mutableStateOf<ImageBitmap?>(null) }
    var current by remember { mutableStateOf<ImageBitmap?>(null) }
    LaunchedEffect(asset.id, baseUrl) {
        val next = loadBackdrop(context, "$baseUrl/api/assets/${asset.id}/thumbnail?format=WEBP&size=preview")
        fade.snapTo(0f)
        previous = current
        current = next
        fade.animateTo(1f, fadeSpec)
        previous = null
    }
    Spacer(
        modifier.fillMaxSize().drawBehind {
            val progress = fade.value.coerceIn(0f, 1f)
            // Stays whole below the next one, for the black page not to show through halfway. Without a next one, it fades away.
            previous?.let { drawCover(it, alpha() * if (current == null) 1f - progress else 1f) }
            current?.let { drawCover(it, alpha() * progress) }
        }
    )
}

/** Null if there is no such image, or no connection. */
private suspend fun loadBackdrop(context: Context, url: String): ImageBitmap? {
    val request = ImageRequest.Builder(context).data(url).size(LoadedSize).allowHardware(false).build()
    val photo = context.imageLoader.execute(request).image ?: return null
    return withContext(Dispatchers.Default) { photo.toBitmap().toViewerBackdrop() }
}

/** Fills everything with the middle of the [image]. */
private fun DrawScope.drawCover(image: ImageBitmap, alpha: Float) {
    val scale = max(size.width / image.width, size.height / image.height)
    val covered = IntSize((image.width * scale).roundToInt(), (image.height * scale).roundToInt())
    val start = IntOffset(((size.width - covered.width) / 2).roundToInt(), ((size.height - covered.height) / 2).roundToInt())
    drawImage(image, dstOffset = start, dstSize = covered, alpha = alpha.coerceIn(0f, 1f), filterQuality = FilterQuality.High)
}
