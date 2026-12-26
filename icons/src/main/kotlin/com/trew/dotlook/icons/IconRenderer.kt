package com.trew.dotlook.icons

import com.trew.dotlook.design.dot
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.drawable.AdaptiveIconDrawable
import android.graphics.drawable.Drawable
import android.os.Build
import androidx.core.graphics.createBitmap
import com.trew.dotlook.core.SettingsStore
import com.trew.dotlook.core.asSet
import com.trew.dotlook.core.pref
import com.trew.dotlook.design.DotFont
import com.trew.dotlook.design.Glyphs
import com.trew.dotlook.design.Look
import com.trew.dotlook.design.Palette
import dagger.hilt.android.qualifiers.ApplicationContext
import java.time.LocalDate
import java.time.LocalTime
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.cos
import kotlin.math.sin

object IconPrefs {
    /** 0 all apps, 1 only apps DotLook has a drawing for, 2 off: every app keeps its own icon. */
    val USE = pref("icon_use", 0)
    val STYLE = pref("icon_style", 0) // IconStyle ordinal
    val BACK = pref("icon_back", 0) // IconBack ordinal
    val ROUND = pref("icon_round", 1f) // 1 = circle, 0 = square
    val SCALE = pref("icon_scale", 1f)
    /** Per-app choices as "package:glyph"; the glyph "original" keeps the app's own icon. */
    val OVERRIDES = pref("icon_overrides", "")
    const val ORIGINAL = "original"

    fun overrides(text: String): Map<String, String> =
        text.asSet().mapNotNull { e -> e.split(':').takeIf { it.size == 2 }?.let { it[0] to it[1] } }.toMap()

    /**
     * What to draw for an app: a glyph name, [ORIGINAL], or null to turn its own icon into the DotLook style.
     * A choice for one app always wins. DotLook's own tools share one app icon, so they keep their drawings.
     */
    fun glyph(pkg: String, use: Int, chosen: String?, drawn: String?): String? = when {
        chosen != null -> chosen
        pkg.startsWith("com.trew.dotlook") -> drawn
        use == 2 || use == 1 && drawn == null -> ORIGINAL
        else -> drawn
    }
}

enum class IconStyle { LINE, DOTS, BOLD }
enum class IconBack { DARK, LIGHT, OUTLINE, NONE }

/** Everything that changes how icons look. When it is equal, cached icons are still valid. */
data class IconLook(val style: IconStyle, val back: IconBack, val round: Float, val scale: Float, val dot: Float, val palette: Palette, val overrides: Map<String, String>, val use: Int = 0)

@Singleton
class IconRenderer @Inject constructor(@param:ApplicationContext private val context: Context, private val store: SettingsStore) {
    /** package -> glyph name, from assets/iconmap.tsv */
    private val known: Map<String, String> by lazy {
        context.assets.open("iconmap.tsv").bufferedReader().useLines { l -> l.map { it.split('\t') }.filter { it.size == 2 }.associate { it[0] to it[1] } } + TOOLS
    }


    fun look() = IconLook(
        IconStyle.entries[store.now(IconPrefs.STYLE).coerceIn(0, 2)], IconBack.entries[store.now(IconPrefs.BACK).coerceIn(0, 3)],
        store.now(IconPrefs.ROUND), store.now(IconPrefs.SCALE), store.now(Look.DOT), Look.palette(context, store),
        IconPrefs.overrides(store.now(IconPrefs.OVERRIDES)), store.now(IconPrefs.USE),
    )

    fun glyphFor(pkg: String): String? = known[pkg]
    private fun pick(pkg: String, look: IconLook) = IconPrefs.glyph(pkg, look.use, look.overrides[pkg], known[pkg])
    fun isDynamic(pkg: String, look: IconLook = look()) = pick(pkg, look).let { it == "clock" || it == "calendar" }

    /**
     * Icon for [pkg]. [original] is only loaded when there is no drawing for the app, because loading is slow.
     * Never throws: an unreadable icon becomes the generic app glyph.
     */
    fun render(pkg: String, size: Int, look: IconLook = look(), original: () -> Drawable?): Bitmap {
        val out = createBitmap(size, size)
        val canvas = Canvas(out)
        val glyph = pick(pkg, look)
        if (glyph == IconPrefs.ORIGINAL) {
            original()?.apply { setBounds(0, 0, size, size); draw(canvas) }
            return out
        }
        val front = plate(canvas, size.toFloat(), look)
        when {
            glyph == "clock" -> clock(canvas, size.toFloat(), front, look)
            glyph == "calendar" -> calendar(canvas, size.toFloat(), front, look)
            glyph != null && Glyphs[glyph] != null -> glyph(canvas, glyph, size.toFloat(), front, look)
            else -> themed(canvas, runCatching(original).getOrNull(), size, front, look)
        }
        return out
    }

    /** Draws a glyph icon without an app, for folders, settings and previews. */
    fun glyph(name: String, size: Int, look: IconLook = look()): Bitmap = createBitmap(size, size).also {
        val canvas = Canvas(it)
        glyph(canvas, name, size.toFloat(), plate(canvas, size.toFloat(), look), look)
    }

    /** Draws the background shape and returns the colour to draw on it. */
    private fun plate(canvas: Canvas, size: Float, look: IconLook): Int {
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        val edge = size * 0.02f
        val radius = size / 2 * look.round.coerceIn(0.2f, 1f)
        val box = RectF(edge, edge, size - edge, size - edge)
        return when (look.back) {
            IconBack.DARK -> { paint.color = DARK; canvas.drawRoundRect(box, radius, radius, paint); LIGHT }
            IconBack.LIGHT -> { paint.color = LIGHT; canvas.drawRoundRect(box, radius, radius, paint); DARK }
            IconBack.OUTLINE -> {
                paint.color = look.palette.text; paint.style = Paint.Style.STROKE; paint.strokeWidth = size * 0.022f
                box.inset(edge, edge); canvas.drawRoundRect(box, radius, radius, paint); look.palette.text
            }
            IconBack.NONE -> look.palette.text
        }
    }

    private fun share(look: IconLook) = if (look.back == IconBack.NONE) 0.8f else 0.54f

    private fun glyph(canvas: Canvas, name: String, size: Float, color: Int, look: IconLook) {
        val inner = size * share(look)
        val at = (size - inner) / 2
        when (look.style) {
            IconStyle.LINE -> Glyphs.draw(canvas, name, at, at, inner, color)
            IconStyle.BOLD -> Glyphs.draw(canvas, name, at, at, inner, color, weight = 2.7f)
            IconStyle.DOTS -> Glyphs.drawDots(canvas, name, at, at, inner, paint(color), look.dot)
        }
    }

    private fun paint(color: Int) = Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = color }

    /** Live clock face: hands at the current time, accent dot in the middle. */
    private fun clock(canvas: Canvas, size: Float, color: Int, look: IconLook, time: LocalTime = LocalTime.now()) {
        val c = size / 2
        val r = size * share(look) / 2 * 1.15f
        val p = paint(color).apply { strokeWidth = size * 0.05f; strokeCap = Paint.Cap.ROUND }
        for (i in 0 until 12) {
            val a = Math.toRadians(i * 30.0)
            canvas.drawCircle(c + (r * sin(a)).toFloat(), c - (r * cos(a)).toFloat(), size * if (i % 3 == 0) 0.022f else 0.012f, p)
        }
        fun hand(turn: Double, length: Float) {
            val a = turn * 2 * Math.PI
            canvas.drawLine(c, c, c + (length * sin(a)).toFloat(), c - (length * cos(a)).toFloat(), p)
        }
        hand((time.hour % 12 + time.minute / 60.0) / 12, r * 0.5f)
        hand(time.minute / 60.0, r * 0.78f)
        canvas.drawCircle(c, c, size * 0.035f, paint(look.palette.accent))
    }

    /** Today's day number in dots, under an accent bar. */
    private fun calendar(canvas: Canvas, size: Float, color: Int, look: IconLook, date: LocalDate = LocalDate.now()) {
        val text = date.dayOfMonth.toString()
        val pitch = size * 0.36f / DotFont.HEIGHT
        val w = DotFont.width(text) * pitch
        canvas.drawRoundRect(size / 2 - size * 0.12f, size * 0.24f, size / 2 + size * 0.12f, size * 0.27f, size, size, paint(look.palette.accent))
        DotFont.draw(canvas, text, (size - w) / 2, size * 0.35f, pitch, look.dot, paint(color))
    }

    /** Apps without a drawing: use the app's own monochrome layer, or turn its picture into grey dots. */
    private fun themed(canvas: Canvas, icon: Drawable?, size: Int, color: Int, look: IconLook) {
        val adaptive = icon as? AdaptiveIconDrawable
        val mono = adaptive?.monochrome
        if (icon == null) return glyph(canvas, "grid", size.toFloat(), color, look)
        if (mono != null && look.style != IconStyle.DOTS) {
            // Adaptive layers are 108 units wide with a visible 72, so draw them larger than the plate.
            val full = (size * 1.24f).toInt()
            val at = (size - full) / 2
            mono.mutate().apply { setTint(color); setTintMode(PorterDuff.Mode.SRC_IN); setBounds(at, at, at + full, at + full); draw(canvas) }
            return
        }
        val layer = mono ?: adaptive?.foreground ?: icon
        val zoom = if (layer !== icon) 1.24f else 0.62f
        if (look.style == IconStyle.DOTS) halftone(canvas, layer, zoom, size, color, look, solid = mono != null)
        else {
            val pic = createBitmap(size, size)
            val full = (size * zoom).toInt(); val at = (size - full) / 2
            layer.setBounds(at, at, at + full, at + full); layer.draw(Canvas(pic))
            val p = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply {
                shader = BitmapShader(pic, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP)
                colorFilter = ColorMatrixColorFilter(ColorMatrix().apply { setSaturation(0f) })
            }
            canvas.drawCircle(size / 2f, size / 2f, size * 0.36f, p)
            pic.recycle()
        }
    }

    private fun halftone(canvas: Canvas, layer: Drawable, zoom: Float, size: Int, color: Int, look: IconLook, solid: Boolean) {
        val cells = 22
        val small = createBitmap(cells, cells, Bitmap.Config.ARGB_8888)
        val full = (cells * zoom).toInt(); val at = (cells - full) / 2
        layer.setBounds(at, at, at + full, at + full); layer.draw(Canvas(small))
        val pitch = size.toFloat() / cells
        val p = paint(color)
        val onLight = Color.luminance(color) < 0.5f
        for (y in 0 until cells) for (x in 0 until cells) {
            val c = small.getPixel(x, y)
            val alpha = Color.alpha(c) / 255f
            val dx = x + 0.5f - cells / 2f; val dy = y + 0.5f - cells / 2f
            if (alpha < 0.25f || dx * dx + dy * dy > cells * cells * 0.14f) continue
            val light = Color.luminance(c).let { if (onLight) 1 - it else it }
            val part = if (solid) 1f else 0.35f + 0.65f * light
            canvas.dot((x + 0.5f) * pitch, (y + 0.5f) * pitch, pitch / 2 * look.dot * part * alpha, p)
        }
        small.recycle()
    }

    private companion object {
        /** Our own entries, by activity name. */
        val TOOLS = mapOf("MainActivity" to "glyph", "companion.Clock" to "clock", "companion.Weather" to "cloud", "companion.Calculator" to "calculator", "companion.Notes" to "note", "companion.Recorder" to "wave",
            "companion.Music" to "music", "companion.Compass" to "compass", "companion.Gallery" to "photo", "companion.Capture" to "sparkle").mapKeys { "com.trew.dotlook#com.trew.dotlook.${it.key}" } + ("com.trew.dotlook" to "glyph")
        const val DARK = 0xFF121212.toInt()
        const val LIGHT = 0xFFF4F4F4.toInt()
    }
}
