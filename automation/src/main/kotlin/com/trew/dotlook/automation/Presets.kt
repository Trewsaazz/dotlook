package com.trew.dotlook.automation

import android.app.NotificationManager
import android.content.Context
import com.trew.dotlook.core.Feature
import com.trew.dotlook.core.Permission
import com.trew.dotlook.core.R
import com.trew.dotlook.core.ShellState
import com.trew.dotlook.core.dotCore
import com.trew.dotlook.core.pref
import com.trew.dotlook.core.settings
import com.trew.dotlook.design.Look
import com.trew.dotlook.revert.controls
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.json.JSONArray
import org.json.JSONObject

/**
 * A named set of settings. [values] uses the same text form as the settings export.
 * [dnd] and [dark] are phone settings: null leaves them alone.
 */
data class Preset(val id: String, val name: String, val title: Int = 0, val glyph: String = "star", val values: Map<String, String> = emptyMap(), val dnd: Boolean? = null, val dark: Boolean? = null) {
    fun json(): JSONObject = JSONObject().put("id", id).put("name", name).put("values", JSONObject(values)).apply { dnd?.let { put("dnd", it) }; dark?.let { put("dark", it) } }

    companion object {
        private fun make(id: String, title: Int, glyph: String, on: Set<Feature>, off: Set<Feature>, dnd: Boolean? = null, dark: Boolean? = null) = Preset(id, id, title, glyph,
            on.associate { it.switch.name to "b:true" } + off.associate { it.switch.name to "b:false" }, dnd, dark)

        private val FULL_ON = setOf(Feature.LAUNCHER, Feature.PANEL, Feature.HEADS_UP, Feature.STATUS_BAR, Feature.VOLUME, Feature.POWER_MENU, Feature.CHARGING, Feature.LOW_BATTERY, Feature.LOCK_CLOCK, Feature.GLYPH_EDGE, Feature.HAPTICS)
        private val DECORATION = setOf(Feature.HEADS_UP, Feature.CHARGING, Feature.GLYPH_EDGE, Feature.GLYPH_TORCH, Feature.UI_SOUNDS)

        /** The rear flash and automation are never switched on by a preset: one needs a warning first, the other would switch itself. */
        val BUILT_IN = listOf(
            make("FULL", R.string.pre_full, "sparkle", FULL_ON, emptySet()),
            make("MINIMAL", R.string.pre_minimal, "remove", setOf(Feature.LAUNCHER, Feature.VOLUME), Feature.entries.toSet() - setOf(Feature.LAUNCHER, Feature.VOLUME, Feature.AUTOMATION, Feature.WEATHER, Feature.HAPTICS, Feature.FLIP_SILENCE)),
            make("FOCUS", R.string.pre_focus, "eye", setOf(Feature.MONOCHROME), DECORATION, dnd = true),
            make("SAVER", R.string.pre_saver, "battery", emptySet(), DECORATION + Feature.STATUS_BAR + Feature.HAPTICS).let { it.copy(values = it.values + (Look.MOTION.name to "f:0.0")) },
            make("NIGHT", R.string.pre_night, "moon", setOf(Feature.MONOCHROME), DECORATION, dnd = true, dark = true),
        )

        fun parse(o: JSONObject): Preset? = runCatching {
            val v = o.getJSONObject("values")
            Preset(o.getString("id"), o.getString("name"), values = v.keys().asSequence().associateWith { v.getString(it) }.filterKeys(::allowed), dnd = if (o.has("dnd")) o.getBoolean("dnd") else null, dark = if (o.has("dark")) o.getBoolean("dark") else null)
        }.getOrNull()

        private val STATE = listOf("safe_mode", "timer_", "watch_", "step_", "compass_", "torch_on", "widget_", "weather_cache", "weather_place", "wall_slot", "preset_", "rules_", "home_counts", "alarms", "onboarded", "dark_mode", "anim_speed", "wall_schedule", "look_before")
        /** Settings that may travel in presets and setup files. Running state, places and one-time values may not. */
        fun allowed(name: String) = STATE.none { name.startsWith(it) }
    }
}

object Presets {
    private val CUSTOM = pref("preset_custom", "[]")
    /** Which preset is on and what it replaced. A rule's preset lies on top of the owner's, so when the rule ends only its own changes go away. */
    class Layer(name: String) { val active = pref("preset_${name}active", ""); internal val undo = pref("preset_${name}undo", "") }
    val OWNER = Layer("")
    val RULE = Layer("rule_")
    private val lock = Mutex()
    val custom get() = CUSTOM

    fun parse(text: String): List<Preset> = runCatching { JSONArray(text).let { a -> (0 until a.length()).mapNotNull { Preset.parse(a.getJSONObject(it)) } } }.getOrDefault(emptyList())
    fun all(c: Context) = Preset.BUILT_IN + parse(c.settings.now(CUSTOM))

    private suspend fun store(c: Context, list: List<Preset>) = c.settings.set(CUSTOM, JSONArray(list.map { it.json() }).toString())
    suspend fun save(c: Context, name: String) {
        val now = c.settings.export { Preset.allowed(it) && it != Feature.AUTOMATION.switch.name }
        // Switches still at their default are not stored, so write them all.
        val values = now.keys().asSequence().associateWith { now.getString(it) } + (Feature.entries - Feature.AUTOMATION).associate { it.switch.name to "b:${c.settings.now(it.switch)}" }
        store(c, parse(c.settings.now(CUSTOM)) + Preset("c${System.currentTimeMillis()}", name, values = values))
    }
    suspend fun delete(c: Context, id: String) = store(c, parse(c.settings.now(CUSTOM)).filter { it.id != id })

    /** Applies [p] and remembers what it replaced. Applying another one keeps the first memory, so undo goes back to before both. */
    suspend fun apply(c: Context, p: Preset, layer: Layer = OWNER) = lock.withLock {
        val s = c.settings
        if (layer === OWNER) takeOff(c, RULE) // the owner's choice ends a rule's preset
        val undo = if (s.now(layer.active).isEmpty() || s.now(layer.undo).isEmpty()) JSONObject() else JSONObject(s.now(layer.undo))
        val old = s.export(p.values.keys)
        for (k in old.keys()) if (!undo.has(k)) undo.put(k, old.getString(k))
        if (p.dnd != null && !undo.has("#dnd") && Permission.DND.granted(c)) undo.put("#dnd", c.getSystemService(NotificationManager::class.java).currentInterruptionFilter)
        if (p.dark != null && !undo.has("#dark")) undo.put("#dark", c.resources.configuration.isNightModeActive)
        s.set(layer.undo, undo.toString()); s.set(layer.active, p.id) // first, so an interruption can still be undone
        s.import(JSONObject(p.values))
        system(c, p.dnd?.let { if (it) NotificationManager.INTERRUPTION_FILTER_PRIORITY else NotificationManager.INTERRUPTION_FILTER_ALL }, p.dark)
    }

    /** Takes the top preset off: the rule's if there is one, else the owner's. */
    suspend fun undo(c: Context) = lock.withLock { takeOff(c, if (c.settings.now(RULE.active).isNotEmpty()) RULE else OWNER) }
    suspend fun endRule(c: Context) = lock.withLock { takeOff(c, RULE) }

    private suspend fun takeOff(c: Context, layer: Layer) {
        val s = c.settings
        val undo = runCatching { JSONObject(s.now(layer.undo)) }.getOrNull() ?: return
        val dnd = if (undo.has("#dnd")) undo.getInt("#dnd") else null; val dark = if (undo.has("#dark")) undo.getBoolean("#dark") else null
        undo.remove("#dnd"); undo.remove("#dark")
        s.import(undo); clear(c, layer)
        system(c, dnd, dark)
    }

    /** After "restore everything" nothing may switch features back on. */
    suspend fun forget(c: Context) = lock.withLock { clear(c, RULE); clear(c, OWNER) }
    private suspend fun clear(c: Context, layer: Layer) { c.settings.set(layer.active, ""); c.settings.set(layer.undo, "") }

    /** Skips what is not permitted; the preset page lists those permissions beforehand. */
    private suspend fun system(c: Context, dnd: Int?, dark: Boolean?) {
        if (dnd != null && Permission.DND.granted(c)) runCatching { c.controls.dnd(dnd) }
        if (dark != null && c.dotCore.shell().run { refresh(); state.value } == ShellState.READY) runCatching { c.controls.dark(dark) }
    }

    /** Permissions [p] needs that are not granted yet. */
    fun missing(c: Context, p: Preset): List<Permission> =
        (Feature.entries.filter { p.values[it.switch.name] == "b:true" }.flatMap { it.needs } + listOfNotNull(Permission.DND.takeIf { p.dnd != null })).distinct().filterNot { it.granted(c) }

    // ---------- setup files ----------

    fun export(c: Context): String = JSONObject().put("app", "dotlook").put("version", 1).put("settings", c.settings.export(Preset::allowed))
        .put("presets", JSONArray(c.settings.now(CUSTOM))).put("rules", JSONArray(c.settings.now(Rules.LIST))).toString(2)

    /** Returns the number of settings, or null when this is not a setup file. Unknown and running-state keys are ignored. */
    suspend fun import(c: Context, text: String): Int? {
        val o = runCatching { JSONObject(text) }.getOrNull()?.takeIf { it.optString("app") == "dotlook" } ?: return null
        val all = o.optJSONObject("settings") ?: return null
        val values = JSONObject().apply { all.keys().asSequence().filter(Preset::allowed).forEach { put(it, all.optString(it)) } }
        // The flash needs its warning on this phone first.
        values.remove(Feature.GLYPH_TORCH.switch.name)
        val n = c.settings.import(values)
        o.optJSONArray("presets")?.let { a -> val have = parse(c.settings.now(CUSTOM)); store(c, have + parse(a.toString()).filter { p -> have.none { it.id == p.id } }) }
        o.optJSONArray("rules")?.let { a -> val have = Rules.parse(c.settings.now(Rules.LIST)); Rules.store(c, have + Rules.parse(a.toString()).filter { r -> have.none { it.id == r.id } }) }
        return n
    }
}
