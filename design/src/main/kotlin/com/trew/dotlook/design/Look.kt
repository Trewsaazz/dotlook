package com.trew.dotlook.design

import android.content.Context
import android.content.res.Configuration
import android.provider.Settings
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

    const val AUTO = 0
    const val LIGHT = 1
    const val DARK = 2
    const val OLED = 3

    val ACCENTS = listOf(0xFFE5322D, 0xFFFF8A00, 0xFFF2C400, 0xFF38A169, 0xFF3478F6, 0xFFF4F4F4).map { it.toInt() }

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
