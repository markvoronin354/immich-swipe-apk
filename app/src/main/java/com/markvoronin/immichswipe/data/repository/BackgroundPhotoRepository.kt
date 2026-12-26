package com.markvoronin.immichswipe.data.repository

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import coil3.imageLoader
import coil3.request.CachePolicy
import coil3.request.ErrorResult
import coil3.request.ImageRequest
import coil3.request.SuccessResult
import coil3.request.allowHardware
import coil3.size.Precision
import coil3.size.Scale
import coil3.toBitmap
import com.markvoronin.immichswipe.core.AppLogger
import com.markvoronin.immichswipe.core.util.blurred
import com.markvoronin.immichswipe.core.util.shrunkTowards
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton

/** The user's own photo for the page behind the glass. Only a small, blurred copy of it is kept, in the app's private files. */
@Singleton
class BackgroundPhotoRepository @Inject constructor(@param:ApplicationContext private val context: Context) {
    private val file get() = File(context.filesDir, "background_photo.png")

    private val _photo = MutableStateFlow<Bitmap?>(null)

    /** Null until [load]ed, and as long as none was chosen. */
    val photo: StateFlow<Bitmap?> = _photo.asStateFlow()

    suspend fun load() {
        val saved = withContext(Dispatchers.IO) { if (file.exists()) BitmapFactory.decodeFile(file.path) else null }
        if (saved != null) _photo.compareAndSet(null, saved)
    }

    /** Replaces the photo with the one at [uri]. Returns false, and keeps the old one, if that can't be read or saved. */
    suspend fun save(uri: Uri): Boolean {
        val request = ImageRequest.Builder(context)
            .data(uri)
            .size(PhotoSize * 2)
            .scale(Scale.FILL)
            .precision(Precision.EXACT)
            .allowHardware(false)
            .memoryCachePolicy(CachePolicy.DISABLED)
            .diskCachePolicy(CachePolicy.DISABLED)
            .build()
        return when (val result = context.imageLoader.execute(request)) {
            is ErrorResult -> {
                AppLogger.e("BackgroundPhoto", "Could not read the photo", result.throwable)
                false
            }
            is SuccessResult -> try {
                _photo.value = withContext(Dispatchers.IO) { blurredCopy(result.image.toBitmap()).also { write(it) } }
                true
            } catch (e: IOException) {
                AppLogger.e("BackgroundPhoto", "Could not save the photo", e)
                false
            }
        }
    }

    private fun blurredCopy(photo: Bitmap): Bitmap {
        val small = photo.shrunkTowards(PhotoSize, PhotoSize)
        // Of a panorama, only the middle could ever be seen.
        val width = small.width.coerceAtMost(small.height * MaxAspectRatio)
        val height = small.height.coerceAtMost(small.width * MaxAspectRatio)
        val middle = Bitmap.createBitmap(small, (small.width - width) / 2, (small.height - height) / 2, width, height)
        return middle.copy(Bitmap.Config.ARGB_8888, true).blurred(PhotoBlur)
    }

    /** Never leaves a half-written file behind in place of the old one. */
    private fun write(photo: Bitmap) {
        val new = File(file.path + ".new")
        val isWritten = new.outputStream().use { photo.compress(Bitmap.CompressFormat.PNG, 100, it) }
        if (!isWritten || !new.renameTo(file)) throw IOException("The photo could not be written")
    }

    private companion object {
        /** The shorter side of the copy, in pixels. It is so blurred that more wouldn't show. */
        const val PhotoSize = 180
        const val PhotoBlur = 2
        const val MaxAspectRatio = 3
    }
}
