package com.trew.dotlook.design

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import androidx.core.graphics.PathParser
import androidx.core.graphics.createBitmap
import androidx.core.graphics.withSave

/** A line drawing on a 24x24 grid: [stroke] is outlined, [fill] is solid. */
class Glyph(val stroke: Path, val fill: Path)

/** All glyphs, from assets/glyphs.tsv (made by tools/glyphs.mjs). */
object Glyphs {
    private var data: Map<String, Glyph> = emptyMap()
    val names get() = data.keys

    fun load(context: Context) {
        if (data.isNotEmpty()) return
        data = context.assets.open("glyphs.tsv").bufferedReader().useLines { lines ->
            lines.map { it.split('\t') }.associate { it[0] to Glyph(path(it[1]), path(it.getOrElse(2) { "" })) }
        }
    }

    operator fun get(name: String): Glyph? = data[name]

    private fun path(d: String) = if (d.isBlank()) Path() else PathParser.createPathFromPathData(d)

    /** Smooth line version, scaled so the 24 unit grid fills [size]. */
    fun draw(canvas: Canvas, name: String, x: Float, y: Float, size: Float, color: Int, weight: Float = 1.6f) {
        val glyph = data[name] ?: return
        canvas.withSave {
            translate(x, y)
            scale(size / 24, size / 24)
            val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                this.color = color
                strokeWidth = weight
                strokeCap = Paint.Cap.ROUND
                strokeJoin = Paint.Join.ROUND
                style = Paint.Style.STROKE
            }
            drawPath(glyph.stroke, paint)
            paint.style = Paint.Style.FILL
            drawPath(glyph.fill, paint)
        }
    }

    /** Dot-matrix version: the line drawing is sampled on a [cells] x [cells] grid and each hit becomes a dot. */
    fun drawDots(canvas: Canvas, name: String, x: Float, y: Float, size: Float, paint: Paint, fill: Float, cells: Int = 18) {
        val pitch = size / cells
        sample(name, cells).forEachIndexed { i, lit ->
            if (lit) canvas.drawCircle(x + (i % cells + 0.5f) * pitch, y + (i / cells + 0.5f) * pitch, pitch * fill / 2, paint)
        }
    }

    private val samples = HashMap<String, BooleanArray>()

    @Synchronized
    private fun sample(name: String, cells: Int): BooleanArray = samples.getOrPut("$name/$cells") {
        val scale = 4
        val bmp = createBitmap(cells * scale, cells * scale, Bitmap.Config.ARGB_8888)
        draw(Canvas(bmp), name, 0f, 0f, (cells * scale).toFloat(), Color.WHITE, weight = 26f / cells)
        val px = IntArray(bmp.width * bmp.height)
        bmp.getPixels(px, 0, bmp.width, 0, 0, bmp.width, bmp.height)
        bmp.recycle()
        BooleanArray(cells * cells) { i ->
            var sum = 0
            for (dy in 0 until scale) for (dx in 0 until scale) {
                sum += px[(i / cells * scale + dy) * cells * scale + i % cells * scale + dx] ushr 24
            }
            sum > 255 * scale * scale * 0.42f
        }
    }
}
