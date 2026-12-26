package com.trew.dotlook.overlays

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import android.content.Intent
import android.provider.Settings
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import com.trew.dotlook.core.Act
import com.trew.dotlook.core.Feature
import com.trew.dotlook.core.Sensitive
import com.trew.dotlook.core.asState
import com.trew.dotlook.core.rememberSettings
import com.trew.dotlook.design.*
import com.trew.dotlook.icons.AppSetRow
import com.trew.dotlook.core.R as Core

/** Features of this module that have something to adjust. */
val OVERLAY_SETTINGS = setOf(Feature.PANEL, Feature.HEADS_UP, Feature.STATUS_BAR, Feature.VOLUME, Feature.POWER_MENU, Feature.NAV_PILL, Feature.EDGE_GESTURES, Feature.LOCK_CLOCK, Feature.CHARGING, Feature.LOW_BATTERY)

@Composable
fun OverlaySettings(feature: Feature, onBack: () -> Unit) {
    val context = LocalContext.current
    val acts = Act.entries.toList()
    DotScreen(stringResource(feature.title), onBack) {
        item { FeatureRow(feature) }
        fun note(text: Int) = item { DotText(stringResource(text), color = Dot.look.dim) }
        when (feature) {
            Feature.PANEL -> {
                note(Core.string.panel_how)
                item { NavRow(stringResource(Core.string.open_panel), glyph = "sliders") { Act.PANEL.run(context) } }
                item { PrefIntSlider(stringResource(Core.string.columns), OverlayPrefs.PANEL_COLUMNS, 3..6) }
                item { PrefSwitch(stringResource(Core.string.history), OverlayPrefs.PANEL_HISTORY, stringResource(Core.string.history_sum)) }
                item { SectionTitle(stringResource(Core.string.look)) }
                item { PrefChoice(stringResource(Core.string.tile_shape), OverlayPrefs.TILE_SHAPE, listOf(0 to stringResource(Core.string.shape_look), 1 to stringResource(Core.string.shape_round), 2 to stringResource(Core.string.shape_square))) }
                item { PrefIntSlider(stringResource(Core.string.edge_height), OverlayPrefs.TILE_HEIGHT, 48..84) { "$it dp" } }
                item { PrefIntSlider(stringResource(Core.string.gap), OverlayPrefs.TILE_GAP, 4..16) { "$it dp" } }
                item { PrefSwitch(stringResource(Core.string.tile_names), OverlayPrefs.TILE_NAMES) }
                item { PrefSwitch(stringResource(Core.string.tile_accent), OverlayPrefs.TILE_ACCENT) }
                item { PrefSwitch(stringResource(Core.string.tile_dots), OverlayPrefs.TILE_DOTS) }
                item { PrefChoice(stringResource(Core.string.bar_clock), OverlayPrefs.PANEL_CLOCK, listOf(0 to stringResource(Core.string.size_normal), 1 to stringResource(Core.string.size_large), 2 to stringResource(Core.string.none))) }
                item { PrefSwitch(stringResource(Core.string.panel_sliders), OverlayPrefs.PANEL_SLIDERS) }
                item { PrefSwitch(stringResource(Core.string.panel_media), OverlayPrefs.PANEL_MEDIA) }
                note(Core.string.radio_note)
                excluded()
            }
            Feature.HEADS_UP -> {
                note(Core.string.popup_how)
                item { NavRow(stringResource(Core.string.popup_samsung), glyph = "bell") { context.openSafely(Intent("android.settings.NOTIFICATION_SETTINGS")) } }
                item { PrefSwitch(stringResource(Core.string.popup_all), OverlayPrefs.POPUP_ALL, stringResource(Core.string.popup_all_sum)) }
                item { PrefIntSlider(stringResource(Core.string.popup_seconds), OverlayPrefs.POPUP_SECONDS, 2..12) { "$it s" } }
                item { PrefSwitch(stringResource(Core.string.popup_bottom), OverlayPrefs.POPUP_BOTTOM) }
                item { PrefSlider(stringResource(Core.string.width), OverlayPrefs.POPUP_WIDTH, 0.7f..1f) }
                item { AppSetRow(stringResource(Core.string.popup_quiet), OverlayPrefs.POPUP_QUIET) }
                excluded()
            }
            Feature.STATUS_BAR -> {
                note(Core.string.bar_how)
                item { PrefSwitch(stringResource(Core.string.bar_clock), OverlayPrefs.BAR_CLOCK) }
                item { PrefSwitch(stringResource(Core.string.bar_seconds), OverlayPrefs.BAR_SECONDS, stringResource(Core.string.bar_seconds_sum)) }
                item { PrefSwitch(stringResource(Core.string.wi_date), OverlayPrefs.BAR_DATE) }
                item { PrefSwitch(stringResource(Core.string.bar_accent), OverlayPrefs.BAR_ACCENT) }
                item { PrefSwitch(stringResource(Core.string.bar_icons), OverlayPrefs.BAR_ICONS) }
                item { PrefIntSlider(stringResource(Core.string.bar_max), OverlayPrefs.BAR_MAX, 1..8) { "$it" } }
                item { SectionTitle(stringResource(Core.string.bar_right)) }
                item { PrefSwitch(stringResource(Core.string.wi_battery), OverlayPrefs.BAR_BATTERY) }
                item { PrefPick(stringResource(Core.string.bar_battery_style), OverlayPrefs.BAR_STYLE, listOf(0 to stringResource(Core.string.bat_number), 1 to stringResource(Core.string.bat_percent), 2 to stringResource(Core.string.icon_dots), 3 to stringResource(Core.string.ck_ring), 4 to stringResource(Core.string.bat_cell))) }
                item { PrefSwitch(stringResource(Core.string.bar_signal), OverlayPrefs.BAR_SIGNAL) }
                item { PrefSwitch(stringResource(Core.string.s_wifi), OverlayPrefs.BAR_WIFI) }
                item { PrefSwitch(stringResource(Core.string.bar_speed), OverlayPrefs.BAR_SPEED) }
                item { PrefIntSlider(stringResource(Core.string.bar_reserve), OverlayPrefs.BAR_RESERVE, 80..170) { "$it dp" } }
                note(Core.string.bar_quickstar)
                item { SectionTitle(stringResource(Core.string.look)) }
                item { PrefSlider(stringResource(Core.string.size), OverlayPrefs.BAR_SIZE, 0.8f..1.2f) }
                item { PrefSwitch(stringResource(Core.string.bar_black), OverlayPrefs.BAR_BLACK) }
                item { PrefSwitch(stringResource(Core.string.bar_straight), OverlayPrefs.BAR_STRAIGHT) }
                item { PrefSwitch(stringResource(Core.string.bar_landscape), OverlayPrefs.BAR_LANDSCAPE) }
                item { AppSetRow(stringResource(Core.string.bar_off_apps), OverlayPrefs.BAR_OFF_APPS) }
                excluded()
                item { Rebuild(feature, OverlayPrefs.BAR_RESERVE.asState().value) }
            }
            Feature.VOLUME -> {
                note(Core.string.volume_how)
                item { PrefChoice(stringResource(Core.string.wi_style), OverlayPrefs.VOL_STYLE, listOf(0 to stringResource(Core.string.icon_dots), 1 to stringResource(Core.string.vol_bar), 2 to stringResource(Core.string.vol_wedge), 3 to stringResource(Core.string.ck_ring))) }
                item { PrefChoice(stringResource(Core.string.side), OverlayPrefs.VOL_LEFT, listOf(false to stringResource(Core.string.side_right), true to stringResource(Core.string.side_left))) }
                item { PrefSlider(stringResource(Core.string.vol_place), OverlayPrefs.VOL_PLACE, -0.3f..0.3f) }
                item { PrefSlider(stringResource(Core.string.size), OverlayPrefs.VOL_SIZE, 0.8f..1.4f) }
                item { PrefSwitch(stringResource(Core.string.vol_number), OverlayPrefs.VOL_NUMBER) }
                item { PrefSlider(stringResource(Core.string.vol_seconds), OverlayPrefs.VOL_SECONDS, 1f..5f) { "%.1f s".format(it) } }
                excluded()
            }
            Feature.CHARGING -> {
                item { PrefChoice(stringResource(Core.string.wi_style), OverlayPrefs.CHARGE_STYLE, listOf(0 to stringResource(Core.string.ck_ring), 1 to stringResource(Core.string.bat_cell), 2 to stringResource(Core.string.w_waves), 3 to stringResource(Core.string.bat_number))) }
                item { DotCard { androidx.compose.foundation.layout.Box(Modifier.fillMaxWidth().padding(vertical = 14.dp), Alignment.Center) { ChargeFace(OverlayPrefs.CHARGE_STYLE.asState().value, 0.72f, 72) } } }
                item { PrefSlider(stringResource(Core.string.popup_seconds), OverlayPrefs.CHARGE_SECONDS, 1.5f..8f) { "%.1f s".format(it) } }
                item { PrefSwitch(stringResource(Core.string.charge_time), OverlayPrefs.CHARGE_TIME, stringResource(Core.string.charge_time_sum)) }
            }
            Feature.LOW_BATTERY -> {
                item { PrefIntSlider(stringResource(Core.string.low_level), OverlayPrefs.LOW_LEVEL, 10..40) { "$it %" } }
                item { PrefIntSlider(stringResource(Core.string.popup_seconds), OverlayPrefs.LOW_SECONDS, 2..12) { "$it s" } }
            }
            Feature.POWER_MENU -> { note(Core.string.power_how); item { NavRow(stringResource(Core.string.open_power), glyph = "power") { Act.POWER.run(context) } }; item { PrefSwitch(stringResource(Core.string.power_grid), OverlayPrefs.POWER_GRID) } }
            Feature.NAV_PILL -> {
                note(Core.string.pill_how)
                item { ActRow(Core.string.pill_tap, OverlayPrefs.PILL_TAP, acts) }; item { ActRow(Core.string.pill_hold, OverlayPrefs.PILL_HOLD, acts) }
                item { ActRow(Core.string.pill_left, OverlayPrefs.PILL_LEFT, acts) }; item { ActRow(Core.string.pill_right, OverlayPrefs.PILL_RIGHT, acts) }
                item { PrefIntSlider(stringResource(Core.string.width), OverlayPrefs.PILL_WIDTH, 80..200) { "$it dp" } }
                item { PrefIntSlider(stringResource(Core.string.pill_bottom), OverlayPrefs.PILL_BOTTOM, 0..60) { "$it dp" } }
                item { PrefChoice(stringResource(Core.string.wi_style), OverlayPrefs.PILL_STYLE, listOf(0 to stringResource(Core.string.icon_dots), 1 to stringResource(Core.string.pill_line), 2 to stringResource(Core.string.pill_dashes), 3 to stringResource(Core.string.pill_single))) }
                item { PrefSlider(stringResource(Core.string.thickness), OverlayPrefs.PILL_SIZE, 0.7f..1.6f) }
                item { PrefSlider(stringResource(Core.string.visible), OverlayPrefs.PILL_ALPHA, 0.2f..1f) }
                item { PrefSwitch(stringResource(Core.string.pill_plate), OverlayPrefs.PILL_PLATE) }
                item { PrefSwitch(stringResource(Core.string.pill_accent), OverlayPrefs.PILL_ACCENT) }
                item { Rebuild(feature, OverlayPrefs.PILL_WIDTH.asState().value to OverlayPrefs.PILL_BOTTOM.asState().value) }
            }
            Feature.EDGE_GESTURES -> {
                note(Core.string.edge_how)
                item { ActRow(Core.string.edge_left, OverlayPrefs.EDGE_LEFT, acts) }; item { ActRow(Core.string.edge_right, OverlayPrefs.EDGE_RIGHT, acts) }
                item { PrefSlider(stringResource(Core.string.edge_top), OverlayPrefs.EDGE_TOP, 0.1f..0.7f) }
                item { PrefSlider(stringResource(Core.string.edge_height), OverlayPrefs.EDGE_HEIGHT, 0.08f..0.25f) }
                item { PrefSlider(stringResource(Core.string.edge_show), OverlayPrefs.EDGE_SHOW, 0f..1f) }
                item { Rebuild(feature, listOf(OverlayPrefs.EDGE_TOP.asState().value, OverlayPrefs.EDGE_HEIGHT.asState().value, OverlayPrefs.EDGE_LEFT.asState().value, OverlayPrefs.EDGE_RIGHT.asState().value)) }
            }
            Feature.LOCK_CLOCK -> {
                note(Core.string.lock_how)
                clock(OverlayPrefs.LOCK_STYLE)
                item { PrefSwitch(stringResource(Core.string.lock_media), OverlayPrefs.LOCK_MEDIA) }
                item { PrefSwitch(stringResource(Core.string.wi_weather), OverlayPrefs.LOCK_WEATHER) }
                item { PrefSwitch(stringResource(Core.string.bar_icons), OverlayPrefs.LOCK_NOTICES) }
            }
            else -> Unit
        }
    }
}

/** Clock style with a live picture. Size, accent and the line below are shared by the lock clock and the screen saver. */
private fun LazyListScope.clock(style: com.trew.dotlook.core.Pref<Int>) {
    item(key = "clock") {
        val now by rememberNow()
        val face = ClockStyle.entries.getOrElse(style.asState().value) { ClockStyle.LINE }
        DotTheme(forceDark = true) { DotCard { androidx.compose.foundation.layout.Box(Modifier.fillMaxWidth().heightIn(min = 190.dp), Alignment.Center) { ClockFace(face, now, 46.dp * OverlayPrefs.CLOCK_SIZE.asState().value, OverlayPrefs.CLOCK_ACCENT.asState().value) } } }
    }
    item(key = "clock_style") { PrefPick(stringResource(Core.string.ck_style), style, ClockStyle.entries.map { it.ordinal to stringResource(it.title) }) }
    item(key = "clock_size") { PrefSlider(stringResource(Core.string.size), OverlayPrefs.CLOCK_SIZE, 0.7f..1.3f) }
    item(key = "clock_accent") { PrefSwitch(stringResource(Core.string.ck_accent), OverlayPrefs.CLOCK_ACCENT) }
    item(key = "clock_date") { PrefSwitch(stringResource(Core.string.wi_date), OverlayPrefs.CLOCK_DATE) }
    item(key = "clock_battery") { PrefSwitch(stringResource(Core.string.wi_battery), OverlayPrefs.CLOCK_BATTERY) }
}

/** Sizes are fixed when a window is made, so switch the feature off and on after a change. */
@Composable
private fun Rebuild(feature: Feature, value: Any) {
    val store = rememberSettings()
    var built by remember { mutableStateOf(value) }
    LaunchedEffect(value) {
        if (value == built) return@LaunchedEffect
        kotlinx.coroutines.delay(300) // wait until the slider rests
        built = value
        if (store.now(feature.switch)) { store.set(feature.switch, false); store.set(feature.switch, true) }
    }
}

private fun LazyListScope.excluded() = item(key = "excluded") { AppSetRow(stringResource(Core.string.excluded), Sensitive.EXCLUDED, stringResource(Core.string.excluded_sum), "shield") }

/** The screen saver is chosen in Android's settings, so it has no switch of its own. */
@Composable
fun SaverScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    DotScreen(stringResource(Core.string.saver), onBack) {
        item { DotText(stringResource(Core.string.saver_how), color = Dot.look.dim) }
        item { PrefChoice(stringResource(Core.string.wi_style), OverlayPrefs.SAVER_STYLE, listOf(0 to stringResource(Core.string.saver_clock), 1 to stringResource(Core.string.saver_weather), 2 to stringResource(Core.string.saver_light))) }
        clock(OverlayPrefs.SAVER_CLOCK)
        item { PrefSlider(stringResource(Core.string.brightness), OverlayPrefs.SAVER_LIGHT, 0.3f..1f) }
        item { DotButton(stringResource(Core.string.saver_choose), glyph = "settings") { context.openSafely(Intent(Settings.ACTION_DREAM_SETTINGS)) } }
    }
}
