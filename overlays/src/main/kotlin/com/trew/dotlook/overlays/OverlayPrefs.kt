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
    // panel
    val TILES = pref("panel_tiles", "WIFI:2,BLUETOOTH:2,TORCH:1,SOUND:1,DND:1,ROTATE:1,DATA:2,SCREENSHOT:1,LOCK:1")
    val PANEL_COLUMNS = pref("panel_columns", 4)
    val PANEL_HISTORY = pref("panel_history", true)
    // popups
    val POPUP_ALL = pref("popup_all", false); val POPUP_SECONDS = pref("popup_seconds", 5); val POPUP_QUIET = pref("popup_quiet", "")
    // pill and edges
    val PILL_TAP = pref("pill_tap", "HOME"); val PILL_HOLD = pref("pill_hold", "RECENTS"); val PILL_LEFT = pref("pill_left", "BACK"); val PILL_RIGHT = pref("pill_right", "PANEL")
    val PILL_WIDTH = pref("pill_width", 120); val PILL_BOTTOM = pref("pill_bottom", 18)
    val EDGE_LEFT = pref("edge_left", "NOTIFICATIONS"); val EDGE_RIGHT = pref("edge_right", "PANEL")
    val EDGE_TOP = pref("edge_top", 0.3f); val EDGE_HEIGHT = pref("edge_height", 0.2f)
    // screen saver and lock clock
    val SAVER_STYLE = pref("saver_style", 0); val LOCK_MEDIA = pref("lock_media", true)
}
