package com.trew.dotlook.widgets

import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Shader
import androidx.core.graphics.ColorUtils
import com.trew.dotlook.design.dot
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.text.TextPaint
import android.text.TextUtils
import androidx.core.content.res.ResourcesCompat
import androidx.core.graphics.createBitmap
import com.trew.dotlook.core.settings
import com.trew.dotlook.design.DotFont
import com.trew.dotlook.design.Glyphs
import com.trew.dotlook.design.Look
import com.trew.dotlook.design.Palette
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin
import com.trew.dotlook.design.R as DesignR

/**
 * Drawing surface for one widget. Positions are in pixels; [u] is one hundredth of the shorter side,
 * so a face looks the same at every size.
 */
class Face(val context: Context, val w: Float, val h: Float, val density: Float, val config: WidgetConfig) {
    val bitmap: Bitmap = createBitmap(w.toInt(), h.toInt())
    val canvas = Canvas(bitmap)
    private val store = context.settings
    val palette: Palette = when (config.back) {
        WidgetConfig.DARK, WidgetConfig.CLEAR -> Look.palette(true, store.now(Look.THEME) == Look.OLED, store.now(Look.ACCENT), store.now(Look.CONTRAST))
        WidgetConfig.LIGHT -> Look.palette(false, false, store.now(Look.ACCENT), store.now(Look.CONTRAST))
        else -> Look.palette(context, store)
        // Any wallpaper can shine through glass, so small text moves closer to the main colour.
    }.let { if (config.back == WidgetConfig.GLASS) it.copy(dim = ColorUtils.blendARGB(it.dim, it.text, 0.65f)) else it }
    val u = min(w, h) / 100f
    val pad = min(w, h) * 0.12f
    val wide get() = w > h * 1.5f
    val fill = store.now(Look.DOT)
    val accent = if (!config.accent) palette.text else if (config.color != 0) config.color else palette.accent
    private val radius = min(store.now(Look.RADIUS) * density * config.round, min(w, h) / 2)
    /** What TalkBack reads. */
    var spoken = ""

    init {
        if (config.back == WidgetConfig.GLASS) glass()
        else if (config.back != WidgetConfig.CLEAR) canvas.drawRoundRect(RectF(0f, 0f, w, h), radius, radius, paint(palette.surface).apply { alpha = (config.alpha.coerceIn(0f, 1f) * 255).toInt() })
        if (config.line) edge(paint(palette.text).apply { alpha = 90 })
    }

    private fun edge(p: Paint) { p.style = Paint.Style.STROKE; p.strokeWidth = 1.2f * density; val i = p.strokeWidth / 2; canvas.drawRoundRect(RectF(i, i, w - i, h - i), radius, radius, p) }

    /** A widget is a picture that another app shows, so it cannot blur or bend what is behind it. This is tinted glass with a lit rim. */
    private fun glass() {
        fun shade(vararg c: Int) = LinearGradient(0f, 0f, w * 0.55f, h, c, null, Shader.TileMode.CLAMP)
        fun white(a: Int) = Color.argb(a, 255, 255, 255)
        val base = (0.78f * config.alpha.coerceIn(0f, 1f) * 255).toInt()
        canvas.drawRoundRect(RectF(0f, 0f, w, h), radius, radius, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = ColorUtils.setAlphaComponent(palette.surface, base) })
        canvas.drawRoundRect(RectF(0f, 0f, w, h), radius, radius, Paint(Paint.ANTI_ALIAS_FLAG).apply { shader = shade(white(46), white(6), white(0), white(20)) })
        edge(Paint(Paint.ANTI_ALIAS_FLAG).apply { shader = shade(white(230), white(50), white(30), white(130)) })
    }

    fun paint(color: Int) = Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = color }

    /** Big text in the widget's own style, as large as fits in [maxW] x [maxH]. [ax], [ay]: 0 = left/top, 0.5 = centre, 1 = right/bottom. */
    fun big(text: String, x: Float, y: Float, maxW: Float, maxH: Float, color: Int = palette.text, ax: Float = 0.5f, ay: Float = 0.5f) {
        if (config.style == WidgetConfig.TEXT) {
            val p = text(maxH * 1.32f, color, 500)
            val width = p.measureText(text)
            if (width > maxW) p.textSize *= maxW / width
            val cap = p.textSize * 0.71f
            canvas.drawText(text, x - p.measureText(text) * ax, y + cap * (1 - ay), p)
            return
        }
        val pitch = min(maxW / DotFont.width(text).coerceAtLeast(1), maxH / DotFont.HEIGHT)
        DotFont.draw(canvas, text, x - DotFont.width(text) * pitch * ax, y - DotFont.HEIGHT * pitch * ay, pitch, fill, paint(color),
            if (config.style == WidgetConfig.DISPLAY) paint(palette.raised) else null)
    }

    /** Small label in the body font, cut with "..." if it is too long. [size] is in dp. */
    fun small(text: String, x: Float, y: Float, size: Float = 13f, color: Int = palette.dim, ax: Float = 0f, maxW: Float = w - 2 * pad, weight: Int = 450) {
        // Labels follow the font size setting, but never grow past what the widget can hold.
        val scale = context.resources.configuration.fontScale.coerceAtMost(1.35f)
        val p = text(min(size * density * scale, h * 0.24f), color, weight)
        val cut = TextUtils.ellipsize(text, p, maxW, TextUtils.TruncateAt.END).toString()
        canvas.drawText(cut, x - p.measureText(cut) * ax, y, p)
    }

    /** Paragraph that wraps at word limits. Returns the y of the last line. */
    fun paragraph(text: String, x: Float, y: Float, maxW: Float, size: Float, maxLines: Int, color: Int = palette.text): Float {
        val p = text(size * density, color, 450)
        var rest = text; var line = 0; var at = y
        while (rest.isNotEmpty() && line < maxLines) {
            var n = p.breakText(rest, true, maxW, null)
            if (n < rest.length && line < maxLines - 1) n = rest.lastIndexOf(' ', n).takeIf { it > 0 } ?: n
            val part = if (line == maxLines - 1) TextUtils.ellipsize(rest, p, maxW, TextUtils.TruncateAt.END).toString() else rest.take(n)
            canvas.drawText(part, x, at, p)
            rest = rest.drop(n).trimStart(); line++
            if (rest.isNotEmpty() && line < maxLines) at += size * density * 1.35f
        }
        return at
    }

    private fun text(px: Float, color: Int, weight: Int) = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        this.color = color; textSize = px; typeface = body(context); fontVariationSettings = "'wght' $weight"
    }

    fun glyph(name: String, x: Float, y: Float, size: Float, color: Int = palette.text) =
        if (config.style == WidgetConfig.TEXT) Glyphs.draw(canvas, name, x, y, size, color)
        else Glyphs.drawDots(canvas, name, x, y, size, paint(color), fill, if (size / density > 60) 24 else 18)

    fun meter(part: Float, x: Float, y: Float, width: Float, dots: Int, color: Int = palette.text) {
        val gap = width / dots
        for (i in 0 until dots) canvas.dot(x + gap * (i + 0.5f), y, min(gap * 0.5f, 5 * density) * fill, paint(if (i < part * dots) color else palette.line))
    }

    fun ring(part: Float, cx: Float, cy: Float, r: Float, dots: Int = 40, color: Int = palette.text) {
        val size = (Math.PI * r / dots).toFloat() * 0.78f * fill
        for (i in 0 until dots) polar(cx, cy, r, i / dots.toFloat()) { x, y -> canvas.dot(x, y, size, paint(if (i < part * dots) color else palette.line)) }
    }

    /** Point on a circle; [turn] 0 is the top, 0.25 the right. */
    inline fun polar(cx: Float, cy: Float, r: Float, turn: Float, use: (Float, Float) -> Unit) {
        val a = turn * 2 * Math.PI
        use(cx + (r * sin(a)).toFloat(), cy - (r * cos(a)).toFloat())
    }

    /** Icon with one line of help, for missing permissions or empty data. */
    fun message(glyph: String, text: String) {
        spoken = text
        val size = min(h * 0.32f, 56 * density)
        if (w > h * 1.35f) {
            glyph(glyph, pad, h / 2 - size / 2, size, palette.dim)
            paragraph(text, pad + size + 10 * density, h / 2 - 2 * density, w - pad * 1.5f - size - 10 * density, 12.5f, if (h > 90 * density) 3 else 2, palette.dim)
        } else {
            glyph(glyph, pad, pad, size, palette.dim)
            paragraph(text, pad, pad + size + 20 * density, w - pad * 1.6f, 12.5f, ((h - pad * 1.5f - size - 6 * density) / (12.5f * 1.35f * density)).toInt().coerceAtLeast(1), palette.dim)
        }
    }

    private companion object {
        private var cached: Typeface? = null
        fun body(c: Context): Typeface = cached ?: (ResourcesCompat.getFont(c, DesignR.font.geist) ?: Typeface.DEFAULT).also { cached = it }
    }
}
