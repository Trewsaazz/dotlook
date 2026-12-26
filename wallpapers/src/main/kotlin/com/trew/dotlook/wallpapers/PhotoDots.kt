package com.trew.dotlook.wallpapers

import com.trew.dotlook.design.dot
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ImageDecoder
import android.graphics.Paint
import android.net.Uri
import androidx.core.graphics.createBitmap
import androidx.core.graphics.scale
import com.trew.dotlook.design.Palette

enum class DotMode { HALFTONE, MATRIX, SHADES }

/** Turns a photo into dots. */
object PhotoDots {
    /** Loads and crops [uri] so it fills [w] x [h]. ImageDecoder also applies the photo's rotation. */
    fun load(context: Context, uri: Uri, w: Int, h: Int): Bitmap {
        val full = ImageDecoder.decodeBitmap(ImageDecoder.createSource(context.contentResolver, uri)) { d, info, _ ->
            d.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
            val s = maxOf(w.toFloat() / info.size.width, h.toFloat() / info.size.height)
            if (s < 1) d.setTargetSize((info.size.width * s).toInt().coerceAtLeast(w), (info.size.height * s).toInt().coerceAtLeast(h))
        }
        val s = maxOf(w.toFloat() / full.width, h.toFloat() / full.height)
        val big = full.scale((full.width * s).toInt().coerceAtLeast(w), (full.height * s).toInt().coerceAtLeast(h))
        return Bitmap.createBitmap(big, (big.width - w) / 2, (big.height - h) / 2, w, h)
    }

    /** [across]: dots per row. [contrast]: 0.5 to 2. */
    fun convert(photo: Bitmap, mode: DotMode, across: Int, contrast: Float, invert: Boolean, fill: Float, palette: Palette): Bitmap {
        val p = photo.width.toFloat() / across
        val down = (photo.height / p).toInt()
        val small = photo.scale(across, down)
        val px = IntArray(across * down).also { small.getPixels(it, 0, across, 0, 0, across, down) }
        val light = tones(FloatArray(px.size) { Color.luminance(px[it]) }, contrast, invert != !palette.dark)
        val on = if (mode == DotMode.MATRIX) dither(light, across) else light
        val out = createBitmap(photo.width, photo.height)
        val canvas = Canvas(out).apply { drawColor(palette.background) }
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = palette.text }
        on.forEachIndexed { i, v ->
            if (mode == DotMode.SHADES) paint.alpha = (v * 255).toInt()
            val r = p / 2 * fill * if (mode == DotMode.HALFTONE) kotlin.math.sqrt(v) else if (v > 0f) 1f else 0f
            if (r > 0.3f) canvas.dot((i % across + 0.5f) * p, (i / across + 0.5f) * p, r, paint)
        }
        return out
    }

    /** Stretches the brightness range to 0..1, then applies contrast around the middle. */
    internal fun tones(light: FloatArray, contrast: Float, invert: Boolean): FloatArray {
        // sqrt: luminance is linear light, eyes see dark tones brighter than that.
        val seen = FloatArray(light.size) { kotlin.math.sqrt(light[it]) }
        val sorted = seen.sortedArray()
        val low = sorted[sorted.size / 50]; val high = sorted[sorted.size - 1 - sorted.size / 50]
        val range = (high - low).coerceAtLeast(0.05f)
        return FloatArray(seen.size) {
            val v = (((seen[it] - low) / range - 0.5f) * contrast + 0.5f).coerceIn(0f, 1f)
            if (invert) 1 - v else v
        }
    }

    /** Floyd-Steinberg: every dot is on or off, and the rounding error moves to its neighbours. */
    internal fun dither(light: FloatArray, across: Int): FloatArray {
        val v = light.copyOf()
        for (i in v.indices) {
            val x = i % across
            val on = if (v[i] >= 0.5f) 1f else 0f
            val err = v[i] - on
            v[i] = on
            if (x + 1 < across) v[i + 1] += err * 7 / 16
            if (i + across < v.size) {
                if (x > 0) v[i + across - 1] += err * 3 / 16
                v[i + across] += err * 5 / 16
                if (x + 1 < across) v[i + across + 1] += err / 16
            }
        }
        return v
    }
}
