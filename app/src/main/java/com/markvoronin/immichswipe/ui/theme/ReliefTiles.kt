package com.markvoronin.immichswipe.ui.theme

import android.graphics.Bitmap
import android.graphics.BlurMaskFilter
import android.graphics.Canvas
import android.graphics.NinePatch
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.RectF
import android.util.LruCache
import androidx.core.graphics.createBitmap
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.abs
import kotlin.math.ceil

private const val MaxCacheBytes = 6 * 1024 * 1024

// A blur fades out within this many times its radius.
private const val BlurExtent = 1.5f

/** One blurred edge in white, tinted when drawn. It covers its shape plus [margin] pixels on each side. */
internal class ReliefTile(private val bitmap: Bitmap, private val patch: NinePatch?, private val margin: Float) {
    val byteCount: Int get() = bitmap.byteCount
    private val bounds = RectF()

    fun draw(canvas: Canvas, width: Float, height: Float, offsetX: Float, offsetY: Float, paint: Paint) {
        val left = offsetX - margin
        val top = offsetY - margin
        if (patch == null) {
            canvas.drawBitmap(bitmap, left, top, paint)
        } else {
            bounds.set(left, top, width + offsetX + margin, height + offsetY + margin)
            patch.paint = paint
            patch.draw(canvas, bounds)
        }
    }
}

/**
 * Blurring is slow and happens on the CPU, so a rounded rectangle is blurred once at the smallest size that shows all
 * of its corners, and stretched from there. Cards can then grow and shrink without blurring anything again.
 */
internal object ReliefTiles {
    private data class Key(val width: Int, val height: Int, val radius: Float, val blur: Float, val innerOffset: Float?)

    private val cache = object : LruCache<Key, ReliefTile>(MaxCacheBytes) {
        override fun sizeOf(key: Key, value: ReliefTile) = value.byteCount
    }

    /** The shadow around a rounded rectangle. */
    fun outer(width: Float, height: Float, radius: Float, blur: Float): ReliefTile {
        val key = key(width, height, radius, blur, innerOffset = null)
        return cached(key) { outer(roundRect(key), key.width, key.height, blur, stretch = true) }
    }

    /** The shadow a rounded rectangle's edge throws into it, moved by [offset] both ways. */
    fun inner(width: Float, height: Float, radius: Float, blur: Float, offset: Float): ReliefTile {
        val key = key(width, height, radius, blur, offset)
        return cached(key) { inner(roundRect(key), key.width, key.height, blur, offset, stretch = true) }
    }

    /** Like the other [outer], for any shape: neither stretched nor cached. */
    fun outer(path: Path, width: Float, height: Float, blur: Float): ReliefTile =
        outer(path, ceil(width).toInt(), ceil(height).toInt(), blur, stretch = false)

    fun inner(path: Path, width: Float, height: Float, blur: Float, offset: Float): ReliefTile =
        inner(path, ceil(width).toInt(), ceil(height).toInt(), blur, offset, stretch = false)

    private fun key(width: Float, height: Float, radius: Float, blur: Float, innerOffset: Float?): Key {
        // Past the corners and the reach of their blur, an edge looks the same all along.
        val full = 2 * ceil(radius + blur * BlurExtent + abs(innerOffset ?: 0f)).toInt() + 1
        return Key(minOf(ceil(width).toInt(), full), minOf(ceil(height).toInt(), full), radius, blur, innerOffset)
    }

    private inline fun cached(key: Key, create: () -> ReliefTile): ReliefTile =
        cache.get(key) ?: create().also { cache.put(key, it) }

    private fun roundRect(key: Key) = Path().apply {
        addRoundRect(RectF(0f, 0f, key.width.toFloat(), key.height.toFloat()), key.radius, key.radius, Path.Direction.CW)
    }

    private fun outer(path: Path, width: Int, height: Int, blur: Float, stretch: Boolean): ReliefTile {
        val margin = ceil(blur * BlurExtent).toInt()
        val bitmap = createBitmap(width + 2 * margin, height + 2 * margin)
        Canvas(bitmap).apply {
            translate(margin.toFloat(), margin.toFloat())
            drawPath(path, blurPaint(blur))
        }
        return tile(bitmap, margin, stretch)
    }

    private fun inner(path: Path, width: Int, height: Int, blur: Float, offset: Float, stretch: Boolean): ReliefTile {
        val bitmap = createBitmap(width, height)
        val reach = blur * BlurExtent + abs(offset)
        val surroundings = Path(path).apply {
            offset(offset, offset)
            addRect(-reach * 2, -reach * 2, width + reach * 2, height + reach * 2, Path.Direction.CW)
            fillType = Path.FillType.EVEN_ODD
        }
        Canvas(bitmap).apply {
            drawPath(surroundings, blurPaint(blur))
            // Cut to the shape here, where the edge comes out smooth.
            val outside = Path(path).apply { toggleInverseFillType() }
            drawPath(outside, Paint(Paint.ANTI_ALIAS_FLAG).apply { xfermode = PorterDuffXfermode(PorterDuff.Mode.CLEAR) })
        }
        return tile(bitmap, margin = 0, stretch)
    }

    private fun blurPaint(blur: Float) = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = android.graphics.Color.WHITE
        // Two thirds of a mask filter's radius is about one standard deviation, and a blur of n is one of n / 2.
        maskFilter = BlurMaskFilter((blur * 0.8f).coerceAtLeast(0.5f), BlurMaskFilter.Blur.NORMAL)
    }

    private fun tile(bitmap: Bitmap, margin: Int, stretch: Boolean): ReliefTile {
        bitmap.density = Bitmap.DENSITY_NONE
        val patch = if (stretch) NinePatch(bitmap, stretchCenter(bitmap.width / 2, bitmap.height / 2)) else null
        return ReliefTile(bitmap, patch, margin.toFloat())
    }

    /** A nine-patch chunk, in the layout of Android's Res_png_9patch, that stretches one column and one row. */
    private fun stretchCenter(x: Int, y: Int): ByteArray {
        val sections = 9
        val header = 32
        return ByteBuffer.allocate(header + Int.SIZE_BYTES * (4 + sections)).order(ByteOrder.nativeOrder()).apply {
            put(1)
            put(2)
            put(2)
            put(sections.toByte())
            position(header)
            putInt(x).putInt(x + 1)
            putInt(y).putInt(y + 1)
            repeat(sections) { putInt(1) }
        }.array()
    }
}
