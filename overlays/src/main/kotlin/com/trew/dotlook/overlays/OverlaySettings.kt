package com.trew.dotlook.overlays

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
val OVERLAY_SETTINGS = setOf(Feature.PANEL, Feature.HEADS_UP, Feature.STATUS_BAR, Feature.VOLUME, Feature.POWER_MENU, Feature.NAV_PILL, Feature.EDGE_GESTURES, Feature.LOCK_CLOCK)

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
                note(Core.string.radio_note)
                excluded()
            }
            Feature.HEADS_UP -> {
                note(Core.string.popup_how)
                item { NavRow(stringResource(Core.string.popup_samsung), glyph = "bell") { context.openSafely(Intent("android.settings.NOTIFICATION_SETTINGS")) } }
                item { PrefSwitch(stringResource(Core.string.popup_all), OverlayPrefs.POPUP_ALL, stringResource(Core.string.popup_all_sum)) }
                item { PrefIntSlider(stringResource(Core.string.popup_seconds), OverlayPrefs.POPUP_SECONDS, 2..12) { "$it s" } }
                item { AppSetRow(stringResource(Core.string.popup_quiet), OverlayPrefs.POPUP_QUIET) }
                excluded()
            }
            Feature.STATUS_BAR -> {
                note(Core.string.bar_how)
                item { PrefSwitch(stringResource(Core.string.bar_clock), OverlayPrefs.BAR_CLOCK) }
                item { PrefSwitch(stringResource(Core.string.bar_icons), OverlayPrefs.BAR_ICONS) }
                item { SectionTitle(stringResource(Core.string.bar_right)) }
                item { PrefSwitch(stringResource(Core.string.wi_battery), OverlayPrefs.BAR_BATTERY) }
                item { PrefSwitch(stringResource(Core.string.bar_signal), OverlayPrefs.BAR_SIGNAL) }
                item { PrefSwitch(stringResource(Core.string.s_wifi), OverlayPrefs.BAR_WIFI) }
                item { PrefSwitch(stringResource(Core.string.bar_speed), OverlayPrefs.BAR_SPEED) }
                item { PrefIntSlider(stringResource(Core.string.bar_reserve), OverlayPrefs.BAR_RESERVE, 80..170) { "$it dp" } }
                note(Core.string.bar_quickstar)
                item { PrefSwitch(stringResource(Core.string.bar_landscape), OverlayPrefs.BAR_LANDSCAPE) }
                item { AppSetRow(stringResource(Core.string.bar_off_apps), OverlayPrefs.BAR_OFF_APPS) }
                excluded()
                item { Rebuild(feature, OverlayPrefs.BAR_RESERVE.asState().value) }
            }
            Feature.VOLUME -> { note(Core.string.volume_how); excluded() }
            Feature.POWER_MENU -> { note(Core.string.power_how); item { NavRow(stringResource(Core.string.open_power), glyph = "power") { Act.POWER.run(context) } } }
            Feature.NAV_PILL -> {
                note(Core.string.pill_how)
                item { ActRow(Core.string.pill_tap, OverlayPrefs.PILL_TAP, acts) }; item { ActRow(Core.string.pill_hold, OverlayPrefs.PILL_HOLD, acts) }
                item { ActRow(Core.string.pill_left, OverlayPrefs.PILL_LEFT, acts) }; item { ActRow(Core.string.pill_right, OverlayPrefs.PILL_RIGHT, acts) }
                item { PrefIntSlider(stringResource(Core.string.width), OverlayPrefs.PILL_WIDTH, 80..200) { "$it dp" } }
                item { PrefIntSlider(stringResource(Core.string.pill_bottom), OverlayPrefs.PILL_BOTTOM, 0..60) { "$it dp" } }
                item { Rebuild(feature, OverlayPrefs.PILL_WIDTH.asState().value to OverlayPrefs.PILL_BOTTOM.asState().value) }
            }
            Feature.EDGE_GESTURES -> {
                note(Core.string.edge_how)
                item { ActRow(Core.string.edge_left, OverlayPrefs.EDGE_LEFT, acts) }; item { ActRow(Core.string.edge_right, OverlayPrefs.EDGE_RIGHT, acts) }
                item { PrefSlider(stringResource(Core.string.edge_top), OverlayPrefs.EDGE_TOP, 0.1f..0.7f) }
                item { PrefSlider(stringResource(Core.string.edge_height), OverlayPrefs.EDGE_HEIGHT, 0.08f..0.25f) }
                item { Rebuild(feature, listOf(OverlayPrefs.EDGE_TOP.asState().value, OverlayPrefs.EDGE_HEIGHT.asState().value, OverlayPrefs.EDGE_LEFT.asState().value, OverlayPrefs.EDGE_RIGHT.asState().value)) }
            }
            Feature.LOCK_CLOCK -> { note(Core.string.lock_how); item { PrefSwitch(stringResource(Core.string.lock_media), OverlayPrefs.LOCK_MEDIA) } }
            else -> Unit
        }
    }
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
        item { DotButton(stringResource(Core.string.saver_choose), glyph = "settings") { context.openSafely(Intent(Settings.ACTION_DREAM_SETTINGS)) } }
    }
}
