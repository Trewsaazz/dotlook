package com.trew.dotlook.design

import android.content.Context
import android.content.res.Configuration
import android.provider.Settings
import androidx.core.graphics.ColorUtils
import com.trew.dotlook.core.SettingsStore
import com.trew.dotlook.core.pref

/** Appearance settings shared by every module. */
object Look {
    val THEME = pref("look_theme", 0)
    val ACCENT = pref("look_accent", 0xFFE5322D.toInt())
    val DOT = pref("look_dot", 0.82f)
    val DENSITY = pref("look_density", 1f)
    val RADIUS = pref("look_radius", 26)
    val OPACITY = pref("look_opacity", 1f)
    val MOTION = pref("look_motion", 1f)
    val CONTRAST = pref("look_contrast", false)

    // Added later. Every default keeps the look from before.
    val SHAPE = pref("look_shape", Dots.ROUND)
    val GLOW = pref("look_glow", 0f)
    /** Shows the unlit dots behind numbers, like an old display. */
    val GHOST = pref("look_ghost", false)
    /** 0 plain, 1 dots, 2 lines, 3 crosses, 4 scan lines */
    val BACKDROP = pref("look_backdrop", 0)
    val AURA = pref("look_aura", 0f)
    /** 0 none, 1 thin, 2 accent */
    val OUTLINE = pref("look_outline", 0)

    val GLASS = pref("glass_style", Glass.OFF)
    val GLASS_TINT = pref("glass_tint", 0.45f); val GLASS_BLUR = pref("glass_blur", 60); val GLASS_RIM = pref("glass_rim", 0.7f); val GLASS_BEND = pref("glass_bend", 0.6f)
    /** 0 neutral, 1 accent, 2 cool, 3 warm */
    val GLASS_COLOR = pref("glass_color", 0)
    val GLASS_TEXTURE = pref("glass_texture", false); val GLASS_TILT = pref("glass_tilt", false)
    val GLASS_APP = pref("glass_app", true); val GLASS_PANEL = pref("glass_panel", true); val GLASS_POPUP = pref("glass_popup", true); val GLASS_HOME = pref("glass_home", true)
    fun glassIn(place: GlassPlace) = when (place) { GlassPlace.PANEL -> GLASS_PANEL; GlassPlace.POPUP -> GLASS_POPUP; GlassPlace.HOME -> GLASS_HOME; else -> GLASS_APP }

    /** All of the above except the theme, for "reset" and for complete styles. */
    val ALL = listOf(ACCENT, DOT, DENSITY, RADIUS, OPACITY, MOTION, CONTRAST, SHAPE, GLOW, GHOST, BACKDROP, AURA, OUTLINE, GLASS, GLASS_TINT, GLASS_BLUR, GLASS_RIM, GLASS_BEND, GLASS_COLOR, GLASS_TEXTURE, GLASS_TILT, GLASS_APP, GLASS_PANEL, GLASS_POPUP, GLASS_HOME)

    const val AUTO = 0
    const val LIGHT = 1
    const val DARK = 2
    const val OLED = 3

    val ACCENTS = listOf(0xFFE5322D, 0xFFFF8A00, 0xFFF2C400, 0xFF38A169, 0xFF3478F6, 0xFFF4F4F4, 0xFF00C2D1, 0xFF8E5CF7, 0xFFFF4F9A, 0xFFB6FF2E, 0xFF00B894, 0xFFFFB454).map { it.toInt() }

    fun isDark(context: Context, store: SettingsStore) = when (store.now(THEME)) {
        LIGHT -> false
        AUTO -> context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK == Configuration.UI_MODE_NIGHT_YES
        else -> true
    }

    fun palette(context: Context, store: SettingsStore): Palette =
        palette(isDark(context, store), store.now(THEME) == OLED, store.now(ACCENT), store.now(CONTRAST))

    fun palette(dark: Boolean, oled: Boolean, accent: Int, contrast: Boolean): Palette = if (dark) Palette(
        dark = true,
        background = if (oled) 0xFF000000.toInt() else 0xFF0D0D0D.toInt(),
        surface = if (oled) 0xFF0E0E0E.toInt() else 0xFF191919.toInt(),
        raised = if (oled) 0xFF1B1B1B.toInt() else 0xFF262626.toInt(),
        line = if (contrast) 0xFF8A8A8A.toInt() else 0xFF343434.toInt(),
        text = 0xFFF4F4F4.toInt(),
        dim = if (contrast) 0xFFD0D0D0.toInt() else 0xFF9A9A9A.toInt(),
        accent = accent,
    ) else Palette(
        dark = false,
        background = 0xFFEDEDEB.toInt(),
        surface = 0xFFFAFAF9.toInt(),
        raised = 0xFFE0E0DD.toInt(),
        line = if (contrast) 0xFF6A6A6A.toInt() else 0xFFCFCFCC.toInt(),
        text = 0xFF111111.toInt(),
        dim = if (contrast) 0xFF333333.toInt() else 0xFF5F5F5D.toInt(),
        accent = if (accent == 0xFFF4F4F4.toInt()) 0xFF111111.toInt() else accent,
    )

    /** Colour on the hue circle; [strong] from pale to full. Always bright enough to stand out on dark pages. */
    fun hue(degrees: Float, strong: Float): Int = readable(android.graphics.Color.HSVToColor(floatArrayOf(degrees.coerceIn(0f, 360f), 0.25f + 0.7f * strong.coerceIn(0f, 1f), 0.95f)))

    /** Mixes in white until [color] can be read on black. Pure blue is the usual case. */
    fun readable(color: Int): Int {
        var c = color; var step = 0
        while (ColorUtils.calculateLuminance(c) < 0.16 && step < 10) c = ColorUtils.blendARGB(color, 0xFFFFFFFF.toInt(), ++step * 0.1f)
        return c
    }

    fun reducedMotion(context: Context) =
        Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f
}

/** Colours as plain ints, so canvas code (widgets, wallpapers) and Compose share them. */
data class Palette(
    val dark: Boolean,
    val background: Int,
    val surface: Int,
    val raised: Int,
    val line: Int,
    val text: Int,
    val dim: Int,
    val accent: Int,
)
