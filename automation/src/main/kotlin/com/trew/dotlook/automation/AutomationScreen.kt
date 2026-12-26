package com.trew.dotlook.automation

import android.annotation.SuppressLint
import android.bluetooth.BluetoothManager
import android.content.Context
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.trew.dotlook.core.AppScope
import com.trew.dotlook.core.Feature
import com.trew.dotlook.core.Permission
import com.trew.dotlook.core.asState
import com.trew.dotlook.design.*
import com.trew.dotlook.icons.AppPicker
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import com.trew.dotlook.core.R as Core

@Composable
fun presetName(p: Preset) = if (p.title != 0) stringResource(p.title) else p.name

/** Presets, the rules that switch them, and setup files. */
@Composable
fun AutomationScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val customText by Presets.custom.asState()
    val presets = remember(customText) { Preset.BUILT_IN + Presets.parse(customText) }
    val resources = LocalResources.current
    val chosenMode by Presets.OWNER.active.asState(); val ruleMode by Presets.RULE.active.asState()
    val active = ruleMode.ifEmpty { chosenMode }
    val rulesText by Rules.LIST.asState()
    val rules = remember(rulesText) { Rules.parse(rulesText) }
    var chosen by remember { mutableStateOf<Preset?>(null) }
    var naming by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf<Rule?>(null) }
    var message by remember { mutableStateOf<String?>(null) }
    var incoming by remember { mutableStateOf<String?>(null) }
    val failed = stringResource(Core.string.setup_bad)
    val saved = stringResource(Core.string.setup_saved)

    val save = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null) scope.launch(Dispatchers.IO) {
            message = runCatching { context.contentResolver.openOutputStream(uri, "wt")!!.use { it.write(Presets.export(context).toByteArray()) }; saved }.getOrDefault(failed)
        }
    }
    val load = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) scope.launch(Dispatchers.IO) {
            // A setup file is a few kilobytes; stop reading long before a wrong file could fill the memory.
            val text = runCatching { context.contentResolver.openInputStream(uri)!!.use { it.readNBytes(1_000_000) }.decodeToString() }.getOrNull()
            withContext(Dispatchers.Main) { if (text == null) message = failed else incoming = text }
        }
    }

    DotScreen(stringResource(Core.string.f_automation), onBack) {
        item { SectionTitle(stringResource(Core.string.presets)) }
        presets.forEach { p -> item(key = p.id) {
            NavRow(presetName(p), if (p.id == active) stringResource(Core.string.preset_active) else null, p.glyph, badge = p.id == active) { chosen = p }
        } }
        if (active.isNotEmpty()) item { DotButton(stringResource(Core.string.preset_undo), Modifier.fillMaxWidth(), "undo") { AppScope.launch { Presets.undo(context) } } }
        item { DotButton(stringResource(Core.string.preset_save), Modifier.fillMaxWidth(), "add", primary = false) { naming = true } }

        item { SectionTitle(stringResource(Core.string.rules)) }
        item { FeatureRow(Feature.AUTOMATION) }
        item { DotText(stringResource(Core.string.rules_how), style = Type.small, color = Dot.look.dim) }
        rules.forEachIndexed { i, r -> item(key = "r${r.id}") {
            NavRow(ruleText(context, r), "${i + 1}. " + (presets.find { it.id == r.preset }?.let { presetName(it) } ?: stringResource(Core.string.none)) + if (r.on) "" else ". " + stringResource(Core.string.off), r.trigger.glyph) { editing = r }
        } }
        item { DotButton(stringResource(Core.string.rule_add), Modifier.fillMaxWidth(), "add", primary = false) { editing = Rule("r${System.currentTimeMillis()}", Trigger.TIME, "1320-420", "NIGHT") } }

        item { SectionTitle(stringResource(Core.string.setup_file)) }
        item { DotText(stringResource(Core.string.setup_how), style = Type.small, color = Dot.look.dim) }
        message?.let { item { DotText(it, color = Dot.look.accent) } }
        item { NavRow(stringResource(Core.string.setup_export), glyph = "upload") { save.launch("dotlook-setup.json") } }
        item { NavRow(stringResource(Core.string.setup_import), glyph = "download") { load.launch(arrayOf("application/json", "text/*", "application/octet-stream")) } }
    }

    chosen?.let { p -> PresetDialog(p, onDelete = { AppScope.launch { Presets.delete(context, p.id) }; chosen = null }, onDismiss = { chosen = null }) { AppScope.launch { Presets.apply(context, p) }; chosen = null } }
    if (naming) DotDialog({ naming = false }, stringResource(Core.string.preset_save)) {
        var name by remember { mutableStateOf("") }
        DotField(name, { name = it.take(40) }, stringResource(Core.string.name))
        DotButton(stringResource(Core.string.save), Modifier.fillMaxWidth(), enabled = name.isNotBlank()) { AppScope.launch { Presets.save(context, name.trim()) }; naming = false }
    }
    editing?.let { r -> RuleDialog(r, presets, rules, { editing = null }) { list -> AppScope.launch { Rules.store(context, list) }; editing = null } }
    incoming?.let { text -> ConfirmDialog(stringResource(Core.string.setup_import), stringResource(Core.string.setup_warn), stringResource(Core.string.setup_import), onDismiss = { incoming = null }) {
        incoming = null
        scope.launch { message = Presets.import(context, text)?.let { resources.getString(Core.string.setup_done, it) } ?: failed }
    } }
}

@Composable
private fun PresetDialog(p: Preset, onDelete: () -> Unit, onDismiss: () -> Unit, onApply: () -> Unit) = DotDialog(onDismiss, presetName(p)) {
    var asking by remember { mutableStateOf<Permission?>(null) }
    val missing = onEachResume(asking) { Presets.missing(it, p) }
    @Composable fun names(value: String) = Feature.entries.filter { p.values[it.switch.name] == value }.map { stringResource(it.title) }.joinToString()
    val on = names("b:true"); val off = names("b:false")
    if (on.isNotEmpty()) DotText(stringResource(Core.string.on) + ": " + on, style = Type.small)
    if (off.isNotEmpty()) DotText(stringResource(Core.string.off) + ": " + off, style = Type.small, color = Dot.look.dim)
    if (p.dnd == true) DotText(stringResource(Core.string.preset_dnd), style = Type.small)
    if (p.dark == true) DotText(stringResource(Core.string.preset_dark), style = Type.small)
    if (missing.isNotEmpty()) {
        DotText(stringResource(Core.string.preset_missing), style = Type.small, color = Dot.look.accent)
        missing.forEach { m -> NavRow(stringResource(m.title), glyph = m.glyph) { asking = m } }
    }
    DotButton(stringResource(Core.string.preset_apply), Modifier.fillMaxWidth(), "check", onClick = onApply)
    if (p.title == 0) DotButton(stringResource(Core.string.delete), Modifier.fillMaxWidth(), "trash", primary = false, onClick = onDelete)
    asking?.let { PermissionDialog(it) { asking = null } }
}

@Composable
private fun RuleDialog(rule: Rule, presets: List<Preset>, rules: List<Rule>, onDismiss: () -> Unit, onSave: (List<Rule>) -> Unit) = DotDialog(onDismiss, stringResource(Core.string.rule_add)) {
    val context = LocalContext.current
    var r by remember { mutableStateOf(rule) }
    var picking by remember { mutableStateOf(false) }
    var asking by remember { mutableStateOf(false) }
    val index = rules.indexOfFirst { it.id == rule.id }
    DotText(stringResource(Core.string.rule_when), style = Type.strong)
    Trigger.entries.chunked(2).forEach { row -> Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { row.forEach { t ->
        DotChip(stringResource(t.title), r.trigger == t, glyph = t.glyph) {
            if (r.trigger != t) r = r.copy(trigger = t, param = when (t) { Trigger.TIME -> "1320-420"; Trigger.BATTERY -> "20"; else -> "" })
        }
    } } }
    when (r.trigger) {
        Trigger.TIME -> {
            val (from, to) = Rules.times(r.param) ?: (1320 to 420)
            // Quarter-hour steps are easy to hit with a finger.
            SliderCard(stringResource(Core.string.from), from / 15f, 0f..95f, { clock(from) }) { r = r.copy(param = "${it.toInt() * 15}-$to") }
            SliderCard(stringResource(Core.string.until), to / 15f, 0f..95f, { clock(to) }) { r = r.copy(param = "$from-${it.toInt() * 15}") }
        }
        Trigger.BATTERY -> SliderCard(stringResource(Core.string.tr_battery), (r.param.toIntOrNull() ?: 20).toFloat(), 5f..95f, { "${it.toInt()} %" }) { r = r.copy(param = "${it.toInt()}") }
        Trigger.APP -> NavRow(stringResource(Core.string.tr_app), appName(context, r.param).ifEmpty { null }, "grid") { picking = true }
        Trigger.BLUETOOTH -> {
            val allowed = onEachResume(asking) { Permission.NEARBY.granted(it) }
            if (!allowed) NavRow(stringResource(Permission.NEARBY.title), stringResource(Permission.NEARBY.why), "bluetooth") { asking = true }
            else paired(context).let { list ->
                if (list.isEmpty()) DotText(stringResource(Core.string.bt_none), color = Dot.look.dim)
                list.forEach { (address, name) -> DotRow(name, Modifier.press { r = r.copy(param = address) }) { if (r.param == address) GlyphIcon("check", size = 20.dp, color = Dot.look.accent) } }
            }
        }
        Trigger.CHARGING -> Unit
    }
    DotText(stringResource(Core.string.rule_then), style = Type.strong)
    presets.chunked(2).forEach { row -> Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { row.forEach { p -> DotChip(presetName(p), r.preset == p.id, glyph = p.glyph) { r = r.copy(preset = p.id) } } } }
    if (index >= 0) {
        SwitchRow(stringResource(Core.string.on), r.on) { r = r.copy(on = it) }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            if (index > 0) DotIconButton("up", stringResource(Core.string.rule_up)) { onSave(rules.toMutableList().apply { add(index - 1, removeAt(index)) }) }
            DotIconButton("trash", stringResource(Core.string.delete)) { onSave(rules - rules[index]) }
        }
    }
    val ready = r.param.isNotEmpty() || r.trigger == Trigger.CHARGING
    DotButton(stringResource(Core.string.save), Modifier.fillMaxWidth(), enabled = ready) { onSave(if (index >= 0) rules.map { if (it.id == r.id) r else it } else rules + r) }
    if (picking) AppPicker(stringResource(Core.string.tr_app), setOf(r.param), { picking = false }) { r = r.copy(param = it); picking = false }
    if (asking) PermissionDialog(Permission.NEARBY) { asking = false }
}

private fun clock(minute: Int) = "%d:%02d".format(minute / 60, minute % 60)

private fun ruleText(c: Context, r: Rule): String = c.getString(r.trigger.title) + when (r.trigger) {
    Trigger.TIME -> Rules.times(r.param)?.let { (a, b) -> " ${clock(a)} – ${clock(b)}" }.orEmpty()
    Trigger.BATTERY -> " ≤ ${r.param} %"
    Trigger.APP -> ": " + appName(c, r.param)
    Trigger.BLUETOOTH -> ": " + (paired(c).find { it.first == r.param }?.second ?: "?")
    Trigger.CHARGING -> ""
}

private fun appName(c: Context, pkg: String): String = runCatching { c.packageManager.run { getApplicationLabel(getApplicationInfo(pkg, 0)).toString() } }.getOrDefault(pkg)

@SuppressLint("MissingPermission") // checked first
private fun paired(c: Context): List<Pair<String, String>> =
    if (!Permission.NEARBY.granted(c)) emptyList()
    else c.getSystemService(BluetoothManager::class.java)?.adapter?.bondedDevices.orEmpty().map { it.address to (it.alias ?: it.name ?: it.address) }
