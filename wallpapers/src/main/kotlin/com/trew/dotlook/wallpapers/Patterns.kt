package com.trew.dotlook.wallpapers

import android.graphics.Canvas
import android.graphics.Paint
import androidx.annotation.StringRes
import com.trew.dotlook.core.R
import com.trew.dotlook.design.Glyphs
import com.trew.dotlook.design.Palette
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

/** What a pattern draws with. [t] runs in seconds for live wallpapers; [seed] changes the composition. */
class Brush(val canvas: Canvas, val w: Float, val h: Float, val palette: Palette, val fill: Float, val seed: Int, val t: Float) {
    private val text = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = palette.text }
    val accent = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = palette.accent }
    val unit = min(w, h)

    fun dot(x: Float, y: Float, r: Float, alpha: Float = 1f) {
        if (r < 0.4f || alpha < 0.02f) return
        text.alpha = (alpha.coerceIn(0f, 1f) * 255).toInt()
        canvas.drawCircle(x, y, r, text)
    }

    /** Calls [draw] for each cell of a grid with [across] columns: centre x, centre y, cell size. */
    inline fun grid(across: Int, draw: (Float, Float, Float) -> Unit) {
        val p = w / across
        var y = p / 2
        while (y < h + p) { for (i in 0 until across) draw((i + 0.5f) * p, y, p); y += p }
    }

    fun rnd(n: Int): Float { // small repeatable pseudo random number, 0..1
        val v = sin(n * 12.9898 + seed * 78.233) * 43758.5453
        return (v - floor(v)).toFloat()
    }
}

/** Original generative designs. Every one is computed, so it fits any screen and can move. */
enum class Pattern(@param:StringRes val title: Int, val draw: Brush.() -> Unit) {
    SPHERE(R.string.w_sphere, {
        val cx = w / 2; val cy = h * 0.62f; val r = unit * 0.42f
        val a = seed * 0.7f + t * 0.12f
        grid(46) { x, y, p ->
            val dx = (x - cx) / r; val dy = (y - cy) / r; val d = dx * dx + dy * dy
            if (d < 1) {
                val z = sqrt(1 - d)
                val light = max(0f, dx * cos(a) * 0.75f - 0.45f * dy + z * sin(a) * 0.55f + 0.15f)
                dot(x, y, p / 2 * fill * min(1f, 0.12f + light))
            } else dot(x, y, p * 0.05f, 0.35f)
        }
    }),
    FIELD(R.string.w_field, {
        grid(30) { x, y, p ->
            val u = x / unit * 5; val v = y / unit * 5
            val n = sin(u + seed + t * 0.25f) + sin(v * 1.3f - seed * 2) + sin((u + v) * 0.8f + t * 0.18f) + sin(hypot(u - 2.5f, v - 5f) * 1.6f)
            dot(x, y, p / 2 * fill * ((n + 4) / 8).let { it * it * 1.15f }, 0.9f)
        }
    }),
    ORBIT(R.string.w_orbit, {
        val cx = w * 0.5f; val cy = h * 0.42f
        for (ring in 1..9) {
            val r = unit * 0.068f * ring * 1.45f
            val count = ring * 14
            for (i in 0 until count) {
                val a = 2 * PI * i / count + ring * seed
                dot(cx + (r * cos(a)).toFloat(), cy + (r * sin(a)).toFloat(), unit * 0.0042f, 0.75f)
            }
            val a = rnd(ring) * 2 * PI + t * 0.5f / ring
            val x = cx + (r * cos(a)).toFloat(); val y = cy + (r * sin(a)).toFloat()
            if (ring == 6) canvas.drawCircle(x, y, unit * 0.022f, accent) else dot(x, y, unit * (0.010f + 0.009f * rnd(ring + 20)))
        }
        dot(cx, cy, unit * 0.035f)
    }),
    WAVES(R.string.w_waves, {
        val rows = 34
        for (j in 0 until rows) for (i in 0..52) {
            val v = j / (rows - 1f); val u = i / 52f
            val lift = sin(u * 7 + v * 5 + seed + t * 0.35f) * sin(u * 3.1f - v * 2) * unit * 0.075f * v
            dot(u * w, h * (0.36f + 0.62f * v) + lift, unit * (0.0016f + 0.0052f * v), 0.25f + 0.75f * v)
        }
    }),
    SEED(R.string.w_seed, {
        val step = unit * 0.0235f
        for (n in 1..1100) {
            val r = step * sqrt(n.toFloat()); val a = n * 2.399963f + t * 0.02f
            val pulse = 0.5f + 0.5f * sin(r / unit * 14 - seed - t * 0.5f)
            val x = w / 2 + r * cos(a); val y = h * 0.5f + r * sin(a)
            if (n == 34) canvas.drawCircle(x, y, step * 0.42f, accent) else dot(x, y, step * 0.42f * fill * (0.25f + 0.75f * pulse))
        }
    }),
    MOIRE(R.string.w_moire, {
        val off = unit * (0.07f + 0.02f * sin(t * 0.3f))
        for (side in intArrayOf(-1, 1)) for (ring in 1..26) {
            val r = ring * unit * 0.032f; val count = (ring * 9)
            for (i in 0 until count) {
                val a = 2 * PI * i / count + seed
                dot(w / 2 + side * off + (r * cos(a)).toFloat(), h * 0.5f + side * off * 0.5f + (r * sin(a)).toFloat(), unit * 0.0034f, 0.8f)
            }
        }
    }),
    RAIN(R.string.w_rain, {
        val cols = 26
        grid(cols) { x, y, p ->
            val c = (x / p).toInt()
            val head = ((rnd(c) + t * (0.02f + 0.04f * rnd(c + 50))) % 1f) * h * 1.3f
            val d = (head - y) / (h * (0.15f + 0.35f * rnd(c + 99)))
            if (d in 0f..1f) dot(x, y, p / 2 * fill * (1 - d)) else dot(x, y, p * 0.06f, 0.35f)
        }
    }),
    GRID(R.string.w_grid, {
        val spot = 6 + (rnd(3) * 60).toInt()
        var n = 0
        grid(9) { x, y, p -> if (n++ == spot) canvas.drawCircle(x, y, p * 0.17f, accent) else dot(x, y, p * 0.05f, 0.8f) }
    }),
    BLOCKS(R.string.w_blocks, {
        val p = w / 4
        for (j in 0..(h / p).toInt()) for (i in 0 until 4) {
            val n = j * 4 + i; val cx = (i + 0.5f) * p; val cy = (j + 0.5f) * p
            when ((rnd(n) * 5).toInt()) {
                0 -> dot(cx, cy, p * 0.44f)
                1 -> for (a in 0 until 5) for (b in 0 until 5) dot(cx + (a - 2) * p * 0.18f, cy + (b - 2) * p * 0.18f, p * 0.06f)
                2 -> for (k in 0 until 28) { val a = k * 2 * PI / 28; dot(cx + (p * 0.4f * cos(a)).toFloat(), cy + (p * 0.4f * sin(a)).toFloat(), p * 0.028f) }
                3 -> if (rnd(n + 7) > 0.8f) canvas.drawCircle(cx, cy, p * 0.2f, accent) else dot(cx, cy, p * 0.05f)
                else -> for (k in 0 until 9) dot(cx, cy + (k - 4) * p * 0.1f, p * 0.035f)
            }
        }
    }),
    RIDGE(R.string.w_ridge, {
        for (line in 0 until 22) {
            val base = h * (0.34f + line * 0.026f)
            for (i in 0..90) {
                val u = i / 90f; val env = (1 - abs(u - 0.5f) * 2).coerceAtLeast(0f).let { it * it }
                val n = abs(sin(u * 19 + line * 1.7f + seed) * sin(u * 31 - line * 2.3f) + 0.5f * sin(u * 47 + line + t * 0.4f))
                dot(w * (0.1f + 0.8f * u), base - n * env * unit * 0.13f, unit * 0.0028f)
            }
        }
    }),
    GLYPHS(R.string.w_glyphs, {
        val names = listOf("sun", "moon", "cloud", "music", "star", "planet", "wave", "heart", "bolt", "sparkle", "compass", "flower")
        val p = w / 5
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = palette.line }
        for (j in 0..(h / p).toInt()) for (i in 0 until 5) {
            val n = j * 5 + i
            paint.color = if (n == 17) palette.accent else palette.line
            Glyphs.drawDots(canvas, names[(rnd(n) * names.size).toInt()], (i + 0.2f) * p, (j + 0.2f) * p, p * 0.6f, paint, fill)
        }
    }),
    HORIZON(R.string.w_horizon, {
        val cy = h * 1.12f; val r = h * 0.55f
        grid(40) { x, y, p ->
            val d = hypot(x - w / 2, y - cy) / r
            if (d < 1) dot(x, y, p / 2 * fill * ((d - 0.72f) / 0.28f).coerceIn(0f, 1f))
            else dot(x, y, p * 0.42f * (1 - (d - 1) * 5).coerceIn(0f, 1f) * 0.35f + if (rnd((x * 7 + y * 13).toInt()) > 0.985f) p * 0.08f else 0f, 0.9f)
        }
        canvas.drawCircle(w * 0.72f, h * 0.24f, unit * 0.03f, accent)
    }),
    ;

    fun paint(canvas: Canvas, w: Int, h: Int, palette: Palette, fill: Float, seed: Int = 1, t: Float = 0f) {
        canvas.drawColor(palette.background)
        Brush(canvas, w.toFloat(), h.toFloat(), palette, fill, seed, t).draw()
    }
}
