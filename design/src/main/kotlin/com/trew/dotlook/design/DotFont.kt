package com.trew.dotlook.design

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import java.text.Normalizer

/** One character as rows of dots; true means the dot is lit. */
class DotChar(val rows: List<BooleanArray>) {
    val width get() = rows[0].size
}

/** The 5x7 dot font, read from assets/dotfont.txt. */
object DotFont {
    const val HEIGHT = 7
    private var chars: Map<Char, DotChar> = emptyMap()

    fun load(context: Context) {
        if (chars.isEmpty()) chars = parse(context.assets.open("dotfont.txt").bufferedReader().readLines())
    }

    internal fun parse(lines: List<String>) = lines.filter { it.length > 2 }.associate { line ->
        line[0] to DotChar(line.substring(2).split('/').map { row -> BooleanArray(row.length) { row[it] == '#' } })
    }

    internal fun use(map: Map<Char, DotChar>) { chars = map }

    /** Falls back from é to e, then to upper case. Returns null for characters the font cannot show. */
    operator fun get(c: Char): DotChar? =
        chars[c] ?: chars[Normalizer.normalize(c.toString(), Normalizer.Form.NFD)[0]] ?: chars[c.uppercaseChar()]

    /** Width of [text] in dots, with one empty column between characters and three for a space. */
    fun width(text: String): Int = text.sumOf { advance(it) }.let { if (it > 0) it - 1 else 0 }

    private fun advance(c: Char) = (if (c == ' ') 2 else get(c)?.width ?: 0) + 1

    /**
     * Draws [text] with its top left corner at [x], [y]. [pitch] is the distance between dots, [fill] how much of it a
     * dot covers (0.5 to 1). With [off], unlit dots are drawn too, like a real display.
     */
    fun draw(canvas: Canvas, text: String, x: Float, y: Float, pitch: Float, fill: Float, on: Paint, off: Paint? = null) {
        val r = pitch * fill / 2
        var left = x
        for (c in text) {
            get(c)?.let { ch ->
                ch.rows.forEachIndexed { j, row ->
                    row.forEachIndexed { i, lit ->
                        val paint = if (lit) on else off
                        if (paint != null) canvas.drawCircle(left + (i + 0.5f) * pitch, y + (j + 0.5f) * pitch, r, paint)
                    }
                }
            }
            left += advance(c) * pitch
        }
    }
}
