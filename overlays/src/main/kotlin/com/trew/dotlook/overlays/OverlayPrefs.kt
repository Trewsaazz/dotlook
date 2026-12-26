package com.trew.dotlook.overlays

import com.trew.dotlook.core.pref

object OverlayPrefs {
    // status bar
    val BAR_CLOCK = pref("bar_clock", true); val BAR_ICONS = pref("bar_icons", true)
    val BAR_BATTERY = pref("bar_battery", true); val BAR_SIGNAL = pref("bar_signal", false); val BAR_WIFI = pref("bar_wifi", false); val BAR_SPEED = pref("bar_speed", false)
    val BAR_LANDSCAPE = pref("bar_landscape", false)
    /** Width in dp at the right end that always stays Samsung's: privacy dots, battery, and the way to the original panel. */
    val BAR_RESERVE = pref("bar_reserve", 110)
    val BAR_OFF_APPS = pref("bar_off_apps", "")
    val BAR_SECONDS = pref("bar_seconds", false); val BAR_DATE = pref("bar_date", false); val BAR_ACCENT = pref("bar_accent", false)
    /** See [BatteryMark]. */
    val BAR_STYLE = pref("bar_battery_style", 0)
    val BAR_BLACK = pref("bar_black", false); val BAR_STRAIGHT = pref("bar_straight", false); val BAR_MAX = pref("bar_max", 4); val BAR_SIZE = pref("bar_size", 1f)
    // panel
    val TILES = pref("panel_tiles", "WIFI:2,BLUETOOTH:2,TORCH:1,SOUND:1,DND:1,ROTATE:1,DATA:2,SCREENSHOT:1,LOCK:1")
    val PANEL_COLUMNS = pref("panel_columns", 4)
    val PANEL_HISTORY = pref("panel_history", true)
    /** 0 as set under appearance, 1 round, 2 square */
    val TILE_SHAPE = pref("tile_shape", 0); val TILE_HEIGHT = pref("tile_height", 62); val TILE_GAP = pref("tile_gap", 8)
    val TILE_NAMES = pref("tile_names", false); val TILE_ACCENT = pref("tile_accent", false); val TILE_DOTS = pref("tile_dots", false)
    /** 0 normal, 1 large, 2 date only */
    val PANEL_CLOCK = pref("panel_clock", 0); val PANEL_SLIDERS = pref("panel_sliders", true); val PANEL_MEDIA = pref("panel_media", true)
    // volume panel: 0 dots, 1 bar, 2 wedge, 3 ring
    val VOL_STYLE = pref("vol_style", 0); val VOL_LEFT = pref("vol_left", false); val VOL_PLACE = pref("vol_place", 0f)
    val VOL_NUMBER = pref("vol_number", true); val VOL_SIZE = pref("vol_size", 1f); val VOL_SECONDS = pref("vol_seconds", 2.2f)
    // charging, low battery and power menu
    val CHARGE_STYLE = pref("charge_style", 0); val CHARGE_SECONDS = pref("charge_seconds", 2.6f); val CHARGE_TIME = pref("charge_time", false)
    val LOW_LEVEL = pref("low_level", 15); val LOW_SECONDS = pref("low_seconds", 4); val POWER_GRID = pref("power_grid", false)
    // popups
    val POPUP_ALL = pref("popup_all", false); val POPUP_SECONDS = pref("popup_seconds", 5); val POPUP_QUIET = pref("popup_quiet", ""); val POPUP_BOTTOM = pref("popup_bottom", false); val POPUP_WIDTH = pref("popup_width", 1f)
    // pill and edges
    val PILL_TAP = pref("pill_tap", "HOME"); val PILL_HOLD = pref("pill_hold", "RECENTS"); val PILL_LEFT = pref("pill_left", "BACK"); val PILL_RIGHT = pref("pill_right", "PANEL")
    val PILL_WIDTH = pref("pill_width", 120); val PILL_BOTTOM = pref("pill_bottom", 18)
    /** 0 dots, 1 line, 2 dashes, 3 single dot */
    val PILL_STYLE = pref("pill_style", 0); val PILL_SIZE = pref("pill_size", 1f); val PILL_ALPHA = pref("pill_alpha", 1f); val PILL_PLATE = pref("pill_plate", true); val PILL_ACCENT = pref("pill_accent", true)
    val EDGE_LEFT = pref("edge_left", "NOTIFICATIONS"); val EDGE_RIGHT = pref("edge_right", "PANEL")
    val EDGE_TOP = pref("edge_top", 0.3f); val EDGE_HEIGHT = pref("edge_height", 0.2f); val EDGE_SHOW = pref("edge_show", 0.35f)
    // screen saver and lock clock
    val SAVER_STYLE = pref("saver_style", 0); val LOCK_MEDIA = pref("lock_media", true)
    val SAVER_CLOCK = pref("saver_clock", 0); val LOCK_STYLE = pref("lock_style", 0); val CLOCK_SIZE = pref("clock_size", 1f); val CLOCK_ACCENT = pref("clock_accent", false)
    val CLOCK_DATE = pref("clock_date", true); val CLOCK_BATTERY = pref("clock_battery", true); val LOCK_WEATHER = pref("lock_weather", true); val LOCK_NOTICES = pref("lock_notices", true)
    val SAVER_LIGHT = pref("saver_brightness", 1f)
}
