package com.trew.dotlook

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.graphics.createBitmap
import com.trew.dotlook.core.Pref
import com.trew.dotlook.core.SettingsStore
import com.trew.dotlook.core.asState
import com.trew.dotlook.core.pref
import com.trew.dotlook.core.rememberSettings
import com.trew.dotlook.design.*
import com.trew.dotlook.glyph.GlyphPrefs
import com.trew.dotlook.keyboard.KeyboardPrefs
import com.trew.dotlook.launcher.HomePrefs
import com.trew.dotlook.overlays.ClockStyle
import com.trew.dotlook.overlays.OverlayPrefs
import com.trew.dotlook.wallpapers.Pattern
import com.trew.dotlook.wallpapers.WallColors
import kotlinx.coroutines.launch
import org.json.JSONObject
import com.trew.dotlook.core.R as Core

/** A complete look: colours, dots, glass and the style of clocks, bars and keys. It only changes how DotLook draws, never which features are on. */
class Style(val title: Int, val sum: Int, val glyph: String, val accent: Int, values: List<Pair<String, String>>) {
    /** Everything a style may touch goes back to its default first, so nothing of the style before is left over. */
    val values: Map<String, String> = KEYS.associateWith { "x:" } + values

    companion object {
        val KEYS: Set<String> = (Look.ALL + listOf(Look.THEME, OverlayPrefs.BAR_STYLE, OverlayPrefs.VOL_STYLE, OverlayPrefs.CHARGE_STYLE, OverlayPrefs.PILL_STYLE, OverlayPrefs.LOCK_STYLE, OverlayPrefs.SAVER_CLOCK,
            OverlayPrefs.CLOCK_ACCENT, OverlayPrefs.TILE_SHAPE, OverlayPrefs.TILE_DOTS, OverlayPrefs.TILE_ACCENT, GlyphPrefs.COLOR, GlyphPrefs.HALO, HomePrefs.INDICATOR, HomePrefs.DOCK_PLATE, HomePrefs.LABEL_DOTS, KeyboardPrefs.STYLE, KeyboardPrefs.ROUND)).map { it.name }.toSet()

        private infix fun <T : Any> Pref<T>.at(v: T) = name to (when (v) { is Boolean -> "b:"; is Int -> "i:"; is Float -> "f:"; else -> "s:" } + v)
        private fun make(title: Int, sum: Int, glyph: String, accent: Long, vararg v: Pair<String, String>) = Style(title, sum, glyph, accent.toInt(), v.toList() + (Look.ACCENT at accent.toInt()))

        val ALL = listOf(
            Style(Core.string.st_original, Core.string.st_original_sum, "glyph", Look.ACCENT.default, emptyList()),
            make(Core.string.st_liquid, Core.string.st_liquid_sum, "wave", 0xFF3478F6, Look.THEME at Look.DARK, Look.GLASS at Glass.LIQUID, Look.GLASS_TINT at 0.35f, Look.GLASS_BEND at 0.8f, Look.GLASS_RIM at 0.9f, Look.GLASS_TILT at true, Look.BACKDROP at 1, Look.AURA at 0.7f, Look.RADIUS at 32,
                OverlayPrefs.VOL_STYLE at 1, OverlayPrefs.CHARGE_STYLE at 2, OverlayPrefs.PILL_STYLE at 1, OverlayPrefs.TILE_SHAPE at 1, HomePrefs.DOCK_PLATE at true, KeyboardPrefs.STYLE at 3, KeyboardPrefs.ROUND at 16, OverlayPrefs.LOCK_STYLE at ClockStyle.RING.ordinal, OverlayPrefs.SAVER_CLOCK at ClockStyle.RING.ordinal),
            make(Core.string.st_frost, Core.string.st_frost_sum, "cloud", 0xFFE5322D, Look.THEME at Look.LIGHT, Look.GLASS at Glass.FROSTED, Look.GLASS_TINT at 0.5f, Look.GLASS_COLOR at 2, Look.AURA at 0.35f, HomePrefs.DOCK_PLATE at true, KeyboardPrefs.STYLE at 3, OverlayPrefs.BAR_STYLE at 3, OverlayPrefs.VOL_STYLE at 1),
            make(Core.string.st_terminal, Core.string.st_terminal_sum, "bolt", 0xFF43F58A, Look.THEME at Look.OLED, Look.SHAPE at Dots.SQUARE, Look.GLOW at 0.6f, Look.GHOST at true, Look.BACKDROP at 4, Look.RADIUS at 4, Look.OUTLINE at 2,
                OverlayPrefs.BAR_STYLE at 1, OverlayPrefs.VOL_STYLE at 2, OverlayPrefs.CHARGE_STYLE at 1, OverlayPrefs.PILL_STYLE at 2, OverlayPrefs.TILE_SHAPE at 2, OverlayPrefs.TILE_DOTS at true, OverlayPrefs.TILE_ACCENT at true, OverlayPrefs.CLOCK_ACCENT at true, OverlayPrefs.LOCK_STYLE at ClockStyle.BINARY.ordinal, OverlayPrefs.SAVER_CLOCK at ClockStyle.BINARY.ordinal,
                HomePrefs.INDICATOR at 2, HomePrefs.LABEL_DOTS at true, KeyboardPrefs.STYLE at 1, KeyboardPrefs.ROUND at 2),
            make(Core.string.st_blueprint, Core.string.st_blueprint_sum, "grid", 0xFF00C2D1, Look.THEME at Look.DARK, Look.SHAPE at Dots.PLUS, Look.BACKDROP at 2, Look.AURA at 0.25f, Look.OUTLINE at 1, Look.RADIUS at 10,
                OverlayPrefs.BAR_STYLE at 4, OverlayPrefs.VOL_STYLE at 3, OverlayPrefs.CHARGE_STYLE at 1, OverlayPrefs.LOCK_STYLE at ClockStyle.GRID.ordinal, OverlayPrefs.SAVER_CLOCK at ClockStyle.GRID.ordinal, HomePrefs.INDICATOR at 1, KeyboardPrefs.STYLE at 1, KeyboardPrefs.ROUND at 6),
            make(Core.string.st_neon, Core.string.st_neon_sum, "sparkle", 0xFFFF4F9A, Look.THEME at Look.OLED, Look.GLOW at 1f, Look.BACKDROP at 1, Look.AURA at 0.8f, Look.GLASS at Glass.CLEAR, Look.GLASS_COLOR at 1, Look.GLASS_TINT at 0.4f,
                OverlayPrefs.CLOCK_ACCENT at true, OverlayPrefs.TILE_ACCENT at true, OverlayPrefs.CHARGE_STYLE at 2, OverlayPrefs.LOCK_STYLE at ClockStyle.STACK.ordinal, GlyphPrefs.COLOR at 3, GlyphPrefs.HALO at true, KeyboardPrefs.STYLE at 3),
            make(Core.string.st_paper, Core.string.st_paper_sum, "note", 0xFFE5322D, Look.THEME at Look.LIGHT, Look.BACKDROP at 1, Look.OUTLINE at 1, Look.RADIUS at 14, Look.DOT at 0.7f, OverlayPrefs.LOCK_STYLE at ClockStyle.DIAL.ordinal, OverlayPrefs.SAVER_CLOCK at ClockStyle.DIAL.ordinal, OverlayPrefs.BAR_STYLE at 2, KeyboardPrefs.STYLE at 2),
        )

        /** The owner's own look from before the first style, so trying a few of them never loses it. */
        internal val BEFORE = pref("look_before", "")

        suspend fun apply(store: SettingsStore, style: Style) {
            if (store.now(BEFORE).isEmpty()) store.set(BEFORE, store.export(KEYS).toString())
            store.import(JSONObject(style.values))
        }

        suspend fun undo(store: SettingsStore) {
            val old = runCatching { JSONObject(store.now(BEFORE)) }.getOrNull() ?: return
            store.import(old); store.set(BEFORE, "")
        }
    }
}

@Composable
fun StyleScreen(nav: Nav) {
    val store = rememberSettings(); val scope = rememberCoroutineScope()
    val before by Style.BEFORE.asState()
    DotScreen(stringResource(Core.string.styles), nav.back) {
        item { Box(Modifier.fillMaxWidth(), Alignment.Center) { PhonePreview(dotted = true) } }
        item { DotText(stringResource(Core.string.styles_how), color = Dot.look.dim) }
        if (before.isNotEmpty()) item { DotButton(stringResource(Core.string.styles_undo), Modifier.fillMaxWidth(), "undo") { scope.launch { Style.undo(store) } } }
        Style.ALL.forEach { s -> item(key = s.title) {
            DotRow(stringResource(s.title), Modifier.press { scope.launch { Style.apply(store, s) } }, stringResource(s.sum), s.glyph) { Box(Modifier.size(18.dp).clip(CircleShape).background(Color(s.accent))) }
        } }
        item { NavRow(stringResource(Core.string.look), stringResource(Core.string.look_sum), "brush") { nav.go("look") } }
    }
}

@Composable
fun GlassScreen(nav: Nav) {
    val style by Look.GLASS.asState(); val backdrop by Look.BACKDROP.asState(); val aura by Look.AURA.asState()
    val context = LocalContext.current; val look = Dot.look
    DotScreen(stringResource(Core.string.glass), nav.back) {
        item { GlassSample() }
        item { PrefPick(stringResource(Core.string.wi_style), Look.GLASS, listOf(Glass.OFF to stringResource(Core.string.off), Glass.FROSTED to stringResource(Core.string.gl_frosted), Glass.CLEAR to stringResource(Core.string.gl_clear), Glass.LIQUID to stringResource(Core.string.gl_liquid))) }
        if (style == Glass.OFF) { item { DotText(stringResource(Core.string.glass_how), color = look.dim) }; return@DotScreen }
        item { ContrastNote() }
        item { PrefSlider(stringResource(Core.string.gl_tint), Look.GLASS_TINT, 0.1f..0.9f) }
        if (style != Glass.FROSTED) item { PrefSlider(stringResource(Core.string.gl_bend), Look.GLASS_BEND, 0f..1f) }
        item { PrefSlider(stringResource(Core.string.gl_rim), Look.GLASS_RIM, 0f..1f) }
        item { PrefIntSlider(stringResource(Core.string.gl_blur), Look.GLASS_BLUR, 0..150) }
        if (!context.canBlur()) item { DotText(stringResource(Core.string.gl_no_blur), color = look.dim) }
        item { PrefChoice(stringResource(Core.string.color), Look.GLASS_COLOR, listOf(0 to stringResource(Core.string.gl_neutral), 1 to stringResource(Core.string.accent), 2 to stringResource(Core.string.gl_cool), 3 to stringResource(Core.string.gl_warm))) }
        item { PrefSwitch(stringResource(Core.string.gl_tilt), Look.GLASS_TILT, stringResource(Core.string.gl_tilt_sum), "device") }
        item { PrefSwitch(stringResource(Core.string.gl_texture), Look.GLASS_TEXTURE, glyph = "grid") }
        item { SectionTitle(stringResource(Core.string.gl_where)) }
        item { PrefSwitch(stringResource(Core.string.f_panel), Look.GLASS_PANEL, stringResource(Core.string.gl_panel_sum), "sliders") }
        item { PrefSwitch(stringResource(Core.string.gl_popups), Look.GLASS_POPUP, stringResource(Core.string.gl_popups_sum), "bell") }
        item { PrefSwitch(stringResource(Core.string.cat_home), Look.GLASS_HOME, stringResource(Core.string.gl_home_sum), "home") }
        item { PrefSwitch(stringResource(Core.string.gl_app), Look.GLASS_APP, stringResource(Core.string.gl_app_sum), "glyph") }
        if (backdrop == 0 && aura == 0f) item { NavRow(stringResource(Core.string.look_backdrop), stringResource(Core.string.gl_need_back), "brush") { nav.go("look") } }
        item { DotText(stringResource(Core.string.gl_limits), style = Type.small, color = look.dim) }
    }
}

@Composable
private fun ContrastNote() { if (Look.CONTRAST.asState().value) DotText(stringResource(Core.string.gl_contrast), color = Dot.look.dim) }

/** Two cards and a round button over a drawn wallpaper, blurred as Android would do it. */
@Composable
private fun GlassSample() = DotTheme(place = GlassPlace.SAMPLE) {
    val look = Dot.look
    val wall = remember(look.palette, look.dot, Dots.shape) { createBitmap(720, 440).also { Pattern.LENS.paint(android.graphics.Canvas(it), 720, 440, WallColors.BLACK.of(look.palette).copy(background = look.palette.background, text = look.palette.text), look.dot, 4) }.asImageBitmap() }
    Box(Modifier.fillMaxWidth().height(240.dp).clip(look.shape())) {
        Image(wall, null, Modifier.fillMaxSize().blur((look.glass?.takeIf { it.blurs }?.blur ?: 0).dp / 12), contentScale = ContentScale.Crop)
        Column(Modifier.fillMaxSize().padding(20.dp), Arrangement.spacedBy(14.dp, Alignment.CenterVertically)) {
            Row(Modifier.fillMaxWidth().sheet().padding(18.dp), Arrangement.SpaceBetween, Alignment.CenterVertically) { MatrixText("20:47", 30.dp); GlyphIcon("moon", size = 30.dp, dots = true) }
            Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                Row(Modifier.weight(1f).height(64.dp).sheet(pill = true).padding(horizontal = 20.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) { GlyphIcon("wifi"); DotText("Wi-Fi", style = Type.strong) }
                Box(Modifier.size(64.dp).sheet(pill = true), Alignment.Center) { GlyphIcon("bolt", color = look.accent) }
            }
        }
    }
}
