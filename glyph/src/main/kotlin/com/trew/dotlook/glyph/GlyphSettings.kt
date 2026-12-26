package com.trew.dotlook.glyph

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.trew.dotlook.core.Feature
import com.trew.dotlook.core.Occasion
import com.trew.dotlook.core.Signal
import com.trew.dotlook.core.Signals
import com.trew.dotlook.core.asPref
import com.trew.dotlook.core.asSet
import com.trew.dotlook.core.asState
import com.trew.dotlook.core.rememberSettings
import com.trew.dotlook.design.*
import com.trew.dotlook.icons.AppIcon
import com.trew.dotlook.icons.AppPicker
import kotlinx.coroutines.launch
import com.trew.dotlook.core.R as Core

@Composable
private fun title(p: Pattern): String = Pattern.BUILT_IN.indexOf(p).let { if (it >= 0) stringResource(Pattern.BUILT_IN_TITLES[it]) else p.name }

/** Small phone outline that plays a pattern. */
@Composable
private fun Preview(p: Pattern, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val time by rememberClock(remember { Look.reducedMotion(context) })
    val color = Dot.look.accent; val off = Dot.look.line
    Canvas(modifier.width(54.dp).height(96.dp)) { lights(0, 1.5f, off, null) { 1f }; lights(0, 1.5f, color, null) { p.light(zone(it), time) } }
}

@Composable
fun GlyphSettings(feature: Feature, onBack: () -> Unit) {
    val store = rememberSettings()
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val custom by GlyphPrefs.CUSTOM.asState()
    val rulesText by GlyphPrefs.RULES.asState()
    val off = GlyphPrefs.OFF.asState().value.asSet()
    val rules = GlyphPrefs.rules(rulesText)
    var choosing by remember { mutableStateOf<String?>(null) }
    var editing by remember { mutableStateOf<Pattern?>(null) }
    var addApp by remember { mutableStateOf(false) }; var addPerson by remember { mutableStateOf(false) }
    fun rule(key: String, name: String?) = store.update(GlyphPrefs.RULES) { GlyphPrefs.with(it, key, name) }

    val choice by GlyphPrefs.COLOR.asState(); val auto = stringResource(Core.string.icon_auto)
    DotScreen(stringResource(feature.title), onBack) {
        item { FeatureRow(feature) }
        if (feature == Feature.GLYPH_TORCH) {
            item { DotText(stringResource(Core.string.torch_warning), color = Dot.look.dim) }
            item { PrefSwitch(stringResource(Core.string.torch_down), GlyphPrefs.TORCH_DOWN, stringResource(Core.string.torch_down_sum)) }
            item { PrefChoice(stringResource(Core.string.pattern), GlyphPrefs.TORCH_PATTERN, listOf(0 to stringResource(Core.string.pt_pulse), 1 to stringResource(Core.string.pt_double), 2 to stringResource(Core.string.pt_slow))) }
            item { PrefSlider(stringResource(Core.string.brightness), GlyphPrefs.TORCH_LEVEL, 0.1f..1f) }
            item { DotButton(stringResource(Core.string.preview), Modifier.fillMaxWidth(), "play") { scope.launch { TorchLight.play(context, 2) } } }
        } else {
            item { PrefChoice(stringResource(Core.string.place), GlyphPrefs.PLACE, listOf(0 to stringResource(Core.string.place_edge), 1 to stringResource(Core.string.place_camera), 2 to stringResource(Core.string.place_both))) }
            item { PrefSlider(stringResource(Core.string.look_dot), GlyphPrefs.SIZE, 0.6f..2f) }
            item { PrefChoice(stringResource(Core.string.color), GlyphPrefs.COLOR, listOf(0 to stringResource(Core.string.accent), 1 to stringResource(Core.string.white), 2 to stringResource(Core.string.own), 3 to stringResource(Core.string.spectrum))) }
            if (choice == 2) item { HueCard(stringResource(Core.string.color), store.now(GlyphPrefs.OWN)) { store.put(GlyphPrefs.OWN, it) } }
            item { PrefSlider(stringResource(Core.string.speed), GlyphPrefs.PACE, 0.4f..1f) }
            item { PrefIntSlider(stringResource(Core.string.repeats), GlyphPrefs.TIMES, 0..5) { if (it == 0) auto else "$it" } }
            item { PrefSwitch(stringResource(Core.string.halo), GlyphPrefs.HALO) }
            item { SectionTitle(stringResource(Core.string.when_)) }
            Occasion.entries.forEach { o -> item(key = o.name) {
                val on = o.name !in off
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    SwitchRow(stringResource(o.title), on, if (o == Occasion.MUSIC) stringResource(Core.string.music_light_note) else null, o.glyph) { v -> store.update(GlyphPrefs.OFF) { (if (v) it.asSet() - o.name else it.asSet() + o.name).asPref() } }
                    if (on && o != Occasion.VOLUME && o != Occasion.CHARGING) {
                        val p = GlyphPrefs.choose(Signal(o), rules, custom)
                        NavRow(stringResource(Core.string.pattern), title(p)) { choosing = o.name }
                    }
                }
            } }
            item { SectionTitle(stringResource(Core.string.own_rules)) }
            rules.filterKeys { ':' in it }.forEach { (key, name) -> item(key = key) {
                val app = key.startsWith("app:")
                val label = if (app) remember(key) { runCatching { context.packageManager.run { getApplicationLabel(getApplicationInfo(key.drop(4), 0)) }.toString() }.getOrDefault(key.drop(4)) } else key.drop(7)
                DotRow(label, Modifier.press { choosing = key }, GlyphPrefs.all(custom).findLast { it.name == name }?.let { title(it) }, if (app) null else "person") {
                    if (app) AppIcon(key.drop(4), 32.dp); DotIconButton("close", stringResource(Core.string.remove), size = 40.dp) { rule(key, null) }
                }
            } }
            item { Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                DotButton(stringResource(Core.string.rule_app), Modifier.weight(1f), "add", primary = false) { addApp = true }
                DotButton(stringResource(Core.string.rule_person), Modifier.weight(1f), "person", primary = false) { addPerson = true }
            } }
            item { SectionTitle(stringResource(Core.string.own_patterns)) }
            custom.lines().mapNotNull(Pattern::parse).forEach { p -> item(key = "p${p.name}") {
                DotRow(p.name, Modifier.press { editing = p }, "${p.frames.size} × ${p.ms} ms", "edit") { DotIconButton("trash", stringResource(Core.string.delete), size = 40.dp) { store.update(GlyphPrefs.CUSTOM) { t -> t.lines().filter { Pattern.parse(it)?.name != p.name }.joinToString("\n") } } }
            } }
            item { DotButton(stringResource(Core.string.new_pattern), Modifier.fillMaxWidth(), "add") { editing = Pattern("", 260, listOf(1, 0b10, 0b100, 0b1000)) } }
        }
        item { SectionTitle(stringResource(Core.string.limits)) }
        item { DotText(stringResource(Core.string.limits_sum), color = Dot.look.dim) }
        item { PrefIntSlider(stringResource(Core.string.min_battery), GlyphPrefs.MIN_BATTERY, 5..50) { "$it %" } }
        item { PrefSwitch(stringResource(Core.string.quiet_hours), GlyphPrefs.QUIET) }
        if (store.now(GlyphPrefs.QUIET)) { item { PrefIntSlider(stringResource(Core.string.from), GlyphPrefs.QUIET_FROM, 0..23) { "$it:00" } }; item { PrefIntSlider(stringResource(Core.string.until), GlyphPrefs.QUIET_TO, 0..23) { "$it:00" } } }
    }
    choosing?.let { key -> DotDialog({ choosing = null }, stringResource(Core.string.pattern)) {
        GlyphPrefs.all(custom).forEach { p -> DotRow(title(p), Modifier.press {
            rule(key, p.name); choosing = null
            Signals.send(Signal(Occasion.entries.find { it.name == key } ?: Occasion.NOTIFICATION, key.removePrefix("app:"), listOf(key.removePrefix("person:"))))
        }) { Preview(p, Modifier.graphicsLayer { }) } }
    } }
    if (addApp) AppPicker(stringResource(Core.string.rule_app), emptySet(), { addApp = false }) { pkg -> addApp = false; rule("app:$pkg", "Chase"); choosing = "app:$pkg" }
    if (addPerson) DotDialog({ addPerson = false }, stringResource(Core.string.rule_person)) {
        var name by remember { mutableStateOf("") }
        DotText(stringResource(Core.string.rule_person_how), color = Dot.look.dim)
        DotField(name, { name = it.replace("\n", "") }, stringResource(Core.string.name))
        DotButton(stringResource(Core.string.add), Modifier.fillMaxWidth(), enabled = name.isNotBlank()) { rule("person:${name.trim()}", "Sides"); addPerson = false; choosing = "person:${name.trim()}" }
    }
    editing?.let { p -> PatternEditor(p, { editing = null }) { new ->
        store.update(GlyphPrefs.CUSTOM) { t -> (t.lines().filter { l -> Pattern.parse(l)?.name.let { it != null && it != p.name && it != new.name } } + new.text()).joinToString("\n") }; editing = null
    } }
}

/** One row per frame, one dot per zone. The preview plays the result. */
@Composable
private fun PatternEditor(start: Pattern, close: () -> Unit, save: (Pattern) -> Unit) = DotDialog(close, stringResource(Core.string.new_pattern)) {
    var name by remember { mutableStateOf(start.name) }
    var ms by remember { mutableIntStateOf(start.ms) }
    var frames by remember { mutableStateOf(start.frames) }
    val taken = Pattern.BUILT_IN.any { it.name.equals(name.trim(), true) }
    DotField(name, { name = it.filter { c -> c != '|' && c != '=' && c != '\n' }.take(20) }, stringResource(Core.string.name))
    Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(16.dp), Alignment.CenterVertically) {
        Preview(Pattern("x", ms, frames))
        DotText(stringResource(Core.string.editor_how), Modifier.weight(1f), Type.small, Dot.look.dim)
    }
    frames.forEachIndexed { f, bits -> Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
        for (z in 0 until Pattern.ZONES) {
            val on = bits shr z and 1 == 1
            val label = stringResource(Core.string.frame_zone, f + 1, z + 1)
            Box(Modifier.size(30.dp).press(role = Role.Checkbox) { frames = frames.toMutableList().also { it[f] = bits xor (1 shl z) } }.semantics { contentDescription = label; selected = on; role = Role.Checkbox }, Alignment.Center) {
                Box(Modifier.size(if (on) 20.dp else 12.dp).clip(androidx.compose.foundation.shape.CircleShape).background(if (on) Dot.look.accent else Dot.look.line))
            }
        }
        DotIconButton("close", stringResource(Core.string.remove), size = 28.dp) { if (frames.size > 1) frames = frames.toMutableList().also { it.removeAt(f) } }
    } }
    if (frames.size < Pattern.MAX_FRAMES) DotButton(stringResource(Core.string.add_frame), Modifier.fillMaxWidth(), "add", primary = false) { frames = frames + 0 }
    DotText("$ms ms", style = Type.small)
    DotSlider(ms.toFloat(), { ms = it.toInt() }, range = Pattern.MIN_MS.toFloat()..1_000f, label = stringResource(Core.string.speed))
    DotButton(stringResource(Core.string.save), Modifier.fillMaxWidth(), enabled = name.isNotBlank() && !taken) { save(Pattern(name.trim(), ms, frames)) }
}
