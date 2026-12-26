package com.trew.dotlook.core

import androidx.annotation.StringRes
import com.trew.dotlook.core.Permission.*

enum class Category(@param:StringRes val title: Int, val glyph: String) {
    HOME(R.string.cat_home, "home"),
    SYSTEM(R.string.cat_system, "sliders"),
    LIGHT(R.string.cat_light, "glyph"),
    LOOK(R.string.cat_look, "palette"),
    SOUND(R.string.cat_sound, "wave"),
    TOOLS(R.string.cat_tools, "widget"),
}

/**
 * Every part of DotLook that can be switched on or off by itself.
 * [needs] must be granted for the feature to work; [overlay] features are the ones safe mode turns off.
 */
enum class Feature(
    val category: Category,
    @param:StringRes val title: Int,
    @param:StringRes val summary: Int,
    val glyph: String,
    val needs: List<Permission> = emptyList(),
    val overlay: Boolean = false,
    onByDefault: Boolean = false,
) {
    LAUNCHER(Category.HOME, R.string.f_launcher, R.string.f_launcher_sum, "home", listOf(HOME_ROLE)),
    PANEL(Category.SYSTEM, R.string.f_panel, R.string.f_panel_sum, "sliders", listOf(ACCESSIBILITY, NOTIFICATION_ACCESS), overlay = true),
    HEADS_UP(Category.SYSTEM, R.string.f_heads_up, R.string.f_heads_up_sum, "message", listOf(ACCESSIBILITY, NOTIFICATION_ACCESS), overlay = true),
    STATUS_BAR(Category.SYSTEM, R.string.f_status_bar, R.string.f_status_bar_sum, "signal", listOf(ACCESSIBILITY), overlay = true),
    VOLUME(Category.SYSTEM, R.string.f_volume, R.string.f_volume_sum, "volume", listOf(ACCESSIBILITY), overlay = true),
    POWER_MENU(Category.SYSTEM, R.string.f_power, R.string.f_power_sum, "power", listOf(ACCESSIBILITY), overlay = true),
    CHARGING(Category.SYSTEM, R.string.f_charging, R.string.f_charging_sum, "bolt", listOf(ACCESSIBILITY), overlay = true),
    LOW_BATTERY(Category.SYSTEM, R.string.f_low_battery, R.string.f_low_battery_sum, "battery", listOf(ACCESSIBILITY), overlay = true),
    NAV_PILL(Category.SYSTEM, R.string.f_nav_pill, R.string.f_nav_pill_sum, "remove", listOf(ACCESSIBILITY), overlay = true),
    EDGE_GESTURES(Category.SYSTEM, R.string.f_edge, R.string.f_edge_sum, "back", listOf(ACCESSIBILITY), overlay = true),
    LOCK_CLOCK(Category.SYSTEM, R.string.f_lock_clock, R.string.f_lock_clock_sum, "clock", listOf(ACCESSIBILITY, NOTIFICATIONS, FULL_SCREEN)),
    GLYPH_EDGE(Category.LIGHT, R.string.f_glyph_edge, R.string.f_glyph_edge_sum, "glyph", listOf(ACCESSIBILITY), overlay = true),
    GLYPH_TORCH(Category.LIGHT, R.string.f_glyph_torch, R.string.f_glyph_torch_sum, "torch", listOf(ACCESSIBILITY, NOTIFICATION_ACCESS)),
    FLIP_SILENCE(Category.LIGHT, R.string.f_flip, R.string.f_flip_sum, "dnd", listOf(ACCESSIBILITY, DND)),
    MONOCHROME(Category.LOOK, R.string.f_mono, R.string.f_mono_sum, "moon", listOf(SECURE_SETTINGS)),
    UI_SOUNDS(Category.SOUND, R.string.f_ui_sounds, R.string.f_ui_sounds_sum, "wave"),
    HAPTICS(Category.SOUND, R.string.f_haptics, R.string.f_haptics_sum, "vibrate", onByDefault = true),
    WEATHER(Category.TOOLS, R.string.f_weather, R.string.f_weather_sum, "cloud"),
    AUTOMATION(Category.TOOLS, R.string.f_automation, R.string.f_automation_sum, "refresh"),
    ;

    val switch = pref("feature_${name.lowercase()}", onByDefault)
}
