package com.trew.dotlook.wallpapers

import android.graphics.RadialGradient
import android.graphics.Shader
import androidx.core.graphics.ColorUtils
import com.trew.dotlook.design.DotFont
import com.trew.dotlook.design.dot
import android.graphics.Canvas
import android.graphics.Paint
import androidx.annotation.StringRes
import com.trew.dotlook.core.R
import com.trew.dotlook.design.Glyphs
import com.trew.dotlook.design.Look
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
class Brush(val canvas: Canvas, val w: Float, val h: Float, val palette: Palette, val fill: Float, val seed: Int, val t: Float, val scale: Float = 1f) {
    private val text = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = palette.text }
    val accent = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = palette.accent }
    val unit = min(w, h)
    /** Dots below this are left out. Small previews need a lower limit, or fine patterns would look empty there. */
    private val tiny = min(0.4f, unit * 0.00037f)

    fun dot(x: Float, y: Float, r: Float, alpha: Float = 1f) {
        if (r < tiny || alpha < 0.02f) return
        text.alpha = (alpha.coerceIn(0f, 1f) * 255).toInt()
        canvas.dot(x, y, r, text)
    }

    /** Calls [draw] for each cell of a grid with [across] columns: centre x, centre y, cell size. */
    inline fun grid(across: Int, draw: (Float, Float, Float) -> Unit) {
        val count = (across * scale).toInt().coerceAtLeast(2)
        val p = w / count
        var y = p / 2
        while (y < h + p) { for (i in 0 until count) draw((i + 0.5f) * p, y, p); y += p }
    }

    /** Dotted line between two points, in steps of [gap]. */
    fun line(x1: Float, y1: Float, x2: Float, y2: Float, gap: Float, r: Float, alpha: Float = 1f) {
        val n = (hypot(x2 - x1, y2 - y1) / gap).toInt().coerceAtLeast(1)
        for (i in 0..n) dot(x1 + (x2 - x1) * i / n, y1 + (y2 - y1) * i / n, r, alpha)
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
            if (ring == 6) canvas.dot(x, y, unit * 0.022f, accent) else dot(x, y, unit * (0.010f + 0.009f * rnd(ring + 20)))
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
            if (n == 34) canvas.dot(x, y, step * 0.42f, accent) else dot(x, y, step * 0.42f * fill * (0.25f + 0.75f * pulse))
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
        grid(9) { x, y, p -> if (n++ == spot) canvas.dot(x, y, p * 0.17f, accent) else dot(x, y, p * 0.05f, 0.8f) }
    }),
    BLOCKS(R.string.w_blocks, {
        val p = w / 4
        for (j in 0..(h / p).toInt()) for (i in 0 until 4) {
            val n = j * 4 + i; val cx = (i + 0.5f) * p; val cy = (j + 0.5f) * p
            when ((rnd(n) * 5).toInt()) {
                0 -> dot(cx, cy, p * 0.44f)
                1 -> for (a in 0 until 5) for (b in 0 until 5) dot(cx + (a - 2) * p * 0.18f, cy + (b - 2) * p * 0.18f, p * 0.06f)
                2 -> for (k in 0 until 28) { val a = k * 2 * PI / 28; dot(cx + (p * 0.4f * cos(a)).toFloat(), cy + (p * 0.4f * sin(a)).toFloat(), p * 0.028f) }
                3 -> if (rnd(n + 7) > 0.8f) canvas.dot(cx, cy, p * 0.2f, accent) else dot(cx, cy, p * 0.05f)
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
        canvas.dot(w * 0.72f, h * 0.24f, unit * 0.03f, accent)
    }),
    CIRCUIT(R.string.w_circuit, {
        val p = w / (15 * scale).toInt().coerceAtLeast(6); val ways = arrayOf(1 to 0, 1 to 1, 0 to 1, -1 to 1, -1 to 0, -1 to -1, 0 to -1, 1 to -1)
        val cols = (w / p).toInt(); val rows = (h / p).toInt()
        for (n in 0 until (cols * rows / 11)) {
            var x = (rnd(n) * cols).toInt(); var y = (rnd(n + 500) * rows).toInt(); var way = (rnd(n + 900) * 8).toInt()
            dot((x + 0.5f) * p, (y + 0.5f) * p, p * 0.2f)
            for (step in 0 until 2 + (rnd(n + 77) * 3).toInt()) {
                val long = 1 + (rnd(n * 7 + step) * 3).toInt(); val nx = x + ways[way].first * long; val ny = y + ways[way].second * long
                line((x + 0.5f) * p, (y + 0.5f) * p, (nx + 0.5f) * p, (ny + 0.5f) * p, p * 0.17f, p * 0.045f, 0.7f)
                x = nx; y = ny; way = (way + if (rnd(n * 3 + step) > 0.5f) 1 else 7) % 8
            }
            if (n % 17 == 3) canvas.dot((x + 0.5f) * p, (y + 0.5f) * p, p * (0.17f + 0.05f * sin(t * 2 + n)), accent) else dot((x + 0.5f) * p, (y + 0.5f) * p, p * 0.13f)
        }
    }),
    RADAR(R.string.w_radar, {
        val cx = w / 2; val cy = h * 0.46f; val sweep = seed * 1.3f + t * 0.7f
        for (ring in 1..11) {
            val r = unit * 0.042f * ring; val count = ring * 12
            for (i in 0 until count) {
                val a = (2 * PI * i / count).toFloat(); val behind = ((sweep - a) / (2 * PI).toFloat()).mod(1f)
                dot(cx + r * cos(a), cy + r * sin(a), unit * (0.0028f + 0.0062f * fill * (1 - behind * 2.2f).coerceAtLeast(0f)), if (ring % 4 == 3) 0.9f else 0.6f)
            }
        }
        for (k in 0 until 4) { val a = rnd(k) * 6.283f; val r = unit * (0.12f + 0.3f * rnd(k + 9)); val x = cx + r * cos(a); val y = cy + r * sin(a); if (k == 0) canvas.dot(x, y, unit * 0.017f, accent) else dot(x, y, unit * 0.011f) }
        line(0f, cy, w, cy, unit * 0.016f, unit * 0.0016f, 0.6f); line(cx, 0f, cx, h, unit * 0.016f, unit * 0.0016f, 0.6f)
    }),
    TERMINAL(R.string.w_terminal, {
        val pitch = w / (110 * scale); val chars = "0123456789ABCDEF:+-/.%"; val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = palette.text }
        val rows = (h / (pitch * 11)).toInt()
        for (j in 0..rows) {
            var x = pitch * 4; val long = w * (0.25f + 0.7f * rnd(j * 3 + 1)); var i = 0
            while (x < long) {
                val c = chars[(rnd(j * 41 + i + (t * 0.7f).toInt() * if (j % 5 == 0) 13 else 0) * chars.length).toInt()].toString()
                paint.alpha = (45 + 170 * rnd(j * 17 + i / 4)).toInt()
                if (rnd(j * 29 + i) > 0.12f) DotFont.draw(canvas, c, x, (j * 11 + 5) * pitch, pitch, fill, paint)
                x += (DotFont.width(c) + 1) * pitch; i++
            }
            if (j == rows / 2) for (a in 0 until 4) for (b in 0 until 7) canvas.dot(x + a * pitch, (j * 11 + 5.5f + b) * pitch, pitch * 0.45f, accent)
        }
    }),
    TOPO(R.string.w_topo, {
        grid(74) { x, y, p ->
            val u = x / unit * 3.2f; val v = y / unit * 3.2f
            val n = sin(u + seed) + sin(v * 0.9f - seed * 1.7f) + sin((u + v) * 0.7f + t * 0.1f) + 0.6f * sin(hypot(u - 1.5f, v - 3f) * 1.8f)
            val level = (n + 4) * 2.1f; val near = abs(level - Math.round(level))
            if (near < 0.13f) dot(x, y, p / 2 * fill * (1 - near * 3), if (Math.round(level) % 4 == 0) 1f else 0.55f)
        }
    }),
    HELIX(R.string.w_helix, {
        val rows = 58; val cx = w / 2
        for (j in 0..rows) {
            val y = h * j / rows; val a = j * 0.24f + seed + t * 0.4f; val x = sin(a) * unit * 0.27f; val z = cos(a)
            if (j % 2 == 0) line(cx - x, y, cx + x, y, unit * 0.026f, unit * 0.0028f, 0.5f)
            dot(cx + x, y, unit * (0.011f + 0.007f * z), 0.55f + 0.45f * z)
            if (j == 24) canvas.dot(cx - x, y, unit * 0.017f, accent) else dot(cx - x, y, unit * (0.011f - 0.007f * z), 0.55f - 0.45f * z)
        }
    }),
    STARS(R.string.w_stars, {
        val all = List(46) { Triple(rnd(it) * w, rnd(it + 100) * h, rnd(it + 200)) }
        all.forEachIndexed { n, (x, y, s) ->
            all.withIndex().filter { it.index != n }.sortedBy { hypot(it.value.first - x, it.value.second - y) }.take(if (s > 0.45f) 2 else 1).forEach { (_, to) -> line(x, y, to.first, to.second, unit * 0.017f, unit * 0.0017f, 0.55f) }
            if (n == 7) canvas.dot(x, y, unit * 0.016f, accent) else dot(x, y, unit * (0.005f + 0.011f * s * s) * (1 + 0.15f * sin(t + n)))
        }
    }),
    CODE(R.string.w_code, {
        val cols = (44 * scale).toInt(); val p = w / cols
        for (i in 0 until cols) {
            val on = rnd(i) > 0.42f; val top = h * (0.18f + 0.26f * rnd(i + 60) + 0.015f * sin(t + i)); val end = h * (0.86f - 0.24f * rnd(i + 120))
            var y = top; while (y < end) { if (on) dot((i + 0.5f) * p, y, p / 2 * fill) else dot((i + 0.5f) * p, y, p * 0.07f, 0.5f); y += p }
            if (i == cols * 2 / 3) canvas.dot((i + 0.5f) * p, top - p * 1.6f, p * 0.55f, accent)
        }
    }),
    TUNNEL(R.string.w_tunnel, {
        for (k in 0 until 17) {
            val d = (k + (t * 0.25f).mod(1f)) / 17f; val s = unit * 0.05f + h * 0.62f * d * d; val a = d * 1.5f + seed * 0.4f; val c = cos(a); val n = sin(a)
            val at = listOf(-1f to -1f, 1f to -1f, 1f to 1f, -1f to 1f, -1f to -1f).map { (x, y) -> w / 2 + (x * c - y * n) * s to h * 0.48f + (x * n + y * c) * s }
            at.zipWithNext { p, q -> line(p.first, p.second, q.first, q.second, unit * (0.012f + 0.03f * d), unit * (0.002f + 0.006f * d), 0.35f + 0.65f * d) }
        }
        canvas.dot(w / 2, h * 0.48f, unit * 0.014f, accent)
    }),
    /** Glass balls on a dot grid. Each one enlarges the dots under it, like a real lens. */
    LENS(R.string.w_lens, {
        val balls = List(4) { Triple(w * (0.18f + 0.64f * rnd(it + 3)) + unit * 0.02f * sin(t * 0.4f + it), h * (0.14f + 0.235f * it + 0.06f * rnd(it + 30)), unit * (0.13f + 0.13f * rnd(it + 60))) }
        grid(34) { x, y, p ->
            if (balls.none { hypot(x - it.first, y - it.second) < it.third }) dot(x, y, p * 0.13f, 0.6f)
        }
        balls.forEachIndexed { n, (cx, cy, r) -> glassBall(cx, cy, r, w / (34 * scale), n == 1) }
    }),
    /** Drops that melt into each other. */
    DROPS(R.string.w_drops, {
        val all = List(8) { Triple(w * (0.12f + 0.76f * rnd(it)) + unit * 0.05f * sin(t * 0.3f + it * 2), h * (0.1f + 0.8f * rnd(it + 40)) + unit * 0.05f * cos(t * 0.25f + it), unit * (0.09f + 0.12f * rnd(it + 80))) }
        grid(58) { x, y, p ->
            var f = 0f; var gx = 0f; var gy = 0f
            for ((cx, cy, r) in all) { val dx = x - cx; val dy = y - cy; val d = dx * dx + dy * dy + 1; val v = r * r / d; f += v; gx += v * dx / d; gy += v * dy / d }
            if (f < 1) dot(x, y, p * 0.07f, 0.45f)
            else {
                val rim = (1 - (f - 1) * 1.6f).coerceIn(0f, 1f); val long = hypot(gx, gy).coerceAtLeast(1e-9f)
                val lit = ((-gx * 0.5f - gy * 0.86f) / long).coerceIn(-1f, 1f) // light from the top left
                dot(x, y, p / 2 * fill * (0.18f + rim * (0.3f + 0.6f * max(lit, -lit * 0.45f))))
            }
        }
    }),
    LEVELS(R.string.w_levels, {
        val cols = (16 * scale).toInt().coerceAtLeast(4); val p = w / cols; val step = p * 0.42f; val base = h * 0.8f
        for (i in 0 until cols) {
            val u = i / (cols - 1f); val v = abs(sin(u * 5 + seed + t * 0.8f) * 0.6f + sin(u * 11 - seed + t * 1.3f) * 0.4f)
            val n = (h * 0.5f / step * (0.08f + 0.92f * v)).toInt()
            for (j in 0..n) for (k in -1..1) if (j == n && i == cols / 3) canvas.dot((i + 0.5f + k * 0.27f) * p, base - j * step, p * 0.11f, accent) else dot((i + 0.5f + k * 0.27f) * p, base - j * step, p * 0.11f, if (j == n) 1f else 0.35f + 0.5f * j / n)
            for (k in -1..1) dot((i + 0.5f + k * 0.27f) * p, base + step * 1.6f, p * 0.05f, 0.5f)
        }
    }),
    ;

    fun paint(canvas: Canvas, w: Int, h: Int, palette: Palette, fill: Float, seed: Int = 1, t: Float = 0f, scale: Float = 1f) {
        canvas.drawColor(palette.background)
        Brush(canvas, w.toFloat(), h.toFloat(), palette, fill, seed, t, scale).draw()
    }
}

private fun Brush.glassBall(cx: Float, cy: Float, r: Float, p: Float, colored: Boolean) {
    val n = (r / p).toInt()
    for (i in -n..n) for (j in -n..n) {
        val dx = i * p; val dy = j * p; val d = hypot(dx, dy) / r
        if (d > 0.97f) continue
        val out = if (d < 0.001f) 1f else sin(d * PI.toFloat() / 2) / d // moves dots outwards, most in the middle
        dot(cx + dx * out * 0.96f, cy + dy * out * 0.96f, p * 0.27f * fill * (1.15f - d * d), 0.9f)
    }
    for (k in 0 until 72) {
        val a = k / 72f * 6.2832f; val lit = -cos(a) * 0.5f - sin(a) * 0.86f
        val x = cx + r * cos(a); val y = cy + r * sin(a); val size = unit * (0.0022f + 0.0048f * max(lit, -lit * 0.5f).coerceAtLeast(0f))
        if (colored && lit > 0.8f) canvas.dot(x, y, size, accent) else dot(x, y, size)
    }
    canvas.drawCircle(cx, cy, r, Paint(Paint.ANTI_ALIAS_FLAG).apply {
        val white = if (palette.dark) 0x2CFFFFFF else 0x55FFFFFF
        shader = RadialGradient(cx - r * 0.38f, cy - r * 0.5f, r * 1.1f, white, white and 0xFFFFFF, Shader.TileMode.CLAMP)
    })
}

/** Colours a wallpaper is drawn in. The first one follows the appearance settings. */
enum class WallColors(@param:StringRes val title: Int, private val back: Int = 0, private val front: Int = 0, private val spot: Int = 0) {
    THEME(R.string.wc_theme), BLACK(R.string.wc_black, 0xFF000000.toInt(), 0xFFF4F4F4.toInt()), PAPER(R.string.wc_paper, 0xFFEDE8DC.toInt(), 0xFF1A1A18.toInt()),
    ACCENT(R.string.wc_accent), TINT(R.string.wc_tint, 0xFF0A0A0A.toInt()), BLUEPRINT(R.string.wc_blueprint, 0xFF0E2A5C.toInt(), 0xFFCFE2FF.toInt(), 0xFFFFD166.toInt()),
    AMBER(R.string.wc_amber, 0xFF120A00.toInt(), 0xFFFFB020.toInt(), 0xFFFFE3A3.toInt()), PHOSPHOR(R.string.wc_phosphor, 0xFF020C05.toInt(), 0xFF43F58A.toInt(), 0xFFEFFFF4.toInt()),
    ICE(R.string.wc_ice, 0xFF0B1418.toInt(), 0xFFBFEFFF.toInt(), 0xFF3FB8FF.toInt()), ;

    fun of(p: Palette): Palette = when (this) {
        THEME -> p
        ACCENT -> { val light = ColorUtils.calculateLuminance(p.accent) > 0.35; val ink = if (light) 0xFF101010.toInt() else 0xFFFFFFFF.toInt(); p.copy(dark = !light, background = p.accent, text = ink, line = ColorUtils.blendARGB(p.accent, ink, 0.35f), accent = if (light) 0xFFFFFFFF.toInt() else 0xFF101010.toInt()) }
        TINT -> p.copy(dark = true, background = back, text = Look.readable(p.accent), line = ColorUtils.blendARGB(back, Look.readable(p.accent), 0.35f), accent = 0xFFF4F4F4.toInt())
        else -> p.copy(dark = ColorUtils.calculateLuminance(back) < 0.4, background = back, text = front, line = ColorUtils.blendARGB(back, front, 0.25f), accent = if (spot != 0) spot else p.accent)
    }

    companion object { fun at(i: Int) = entries.getOrElse(i) { THEME } }
}
