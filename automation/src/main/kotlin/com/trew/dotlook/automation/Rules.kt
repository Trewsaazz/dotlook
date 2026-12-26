package com.trew.dotlook.automation

import android.app.AlarmManager
import android.bluetooth.BluetoothDevice
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import androidx.core.content.ContextCompat
import com.trew.dotlook.core.AppScope
import com.trew.dotlook.core.DeviceInfo
import com.trew.dotlook.core.Feature
import com.trew.dotlook.core.R
import com.trew.dotlook.core.Scenes
import com.trew.dotlook.core.dotCore
import com.trew.dotlook.core.pref
import com.trew.dotlook.core.settings
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalDateTime
import java.time.ZoneId

enum class Trigger(val title: Int, val glyph: String) {
    TIME(R.string.tr_time, "clock"), CHARGING(R.string.tr_charging, "bolt"), BLUETOOTH(R.string.tr_bluetooth, "bluetooth"), APP(R.string.tr_app, "grid"), BATTERY(R.string.tr_battery, "battery"),
}

/** [param]: "1320-420" minutes for TIME, device address for BLUETOOTH, package for APP, percent for BATTERY. */
data class Rule(val id: String, val trigger: Trigger, val param: String, val preset: String, val on: Boolean = true)

/** What the rules look at. */
data class Facts(val minute: Int = 0, val charging: Boolean = false, val level: Int = 100, val devices: Set<String> = emptySet(), val app: String = "")

object Rules {
    val LIST = pref("rules_list", "[]")
    /** Rule whose preset is active now. Kept on disk, so a restart in the middle still ends it properly. */
    private val CURRENT = pref("rules_current", "")

    fun parse(text: String): List<Rule> = runCatching { JSONArray(text).let { a -> (0 until a.length()).mapNotNull { i -> runCatching {
        val o = a.getJSONObject(i); Rule(o.getString("id"), Trigger.valueOf(o.getString("trigger")), o.getString("param"), o.getString("preset"), o.optBoolean("on", true))
    }.getOrNull() } } }.getOrDefault(emptyList())
    suspend fun store(c: Context, list: List<Rule>) = c.settings.set(LIST, JSONArray(list.map { JSONObject().put("id", it.id).put("trigger", it.trigger.name).put("param", it.param).put("preset", it.preset).put("on", it.on) }).toString())

    fun matches(r: Rule, f: Facts): Boolean = when (r.trigger) {
        Trigger.TIME -> times(r.param)?.let { (from, to) -> if (from <= to) f.minute in from until to else f.minute >= from || f.minute < to } == true
        Trigger.CHARGING -> f.charging
        Trigger.BLUETOOTH -> r.param in f.devices
        Trigger.APP -> r.param == f.app
        Trigger.BATTERY -> !f.charging && f.level <= (r.param.toIntOrNull() ?: 0)
    }
    fun times(param: String): Pair<Int, Int>? = param.split('-').mapNotNull { it.toIntOrNull() }.takeIf { it.size == 2 }?.let { it[0] to it[1] }

    /** The first matching rule in the list wins, so the order is the priority. */
    fun choose(rules: List<Rule>, facts: Facts): Rule? = rules.firstOrNull { it.on && matches(it, facts) }

    private val tick = MutableStateFlow(0)
    private val devices = MutableStateFlow<Set<String>>(emptySet())

    /** Listens while the app process lives, which the accessibility service keeps alive. */
    fun start(c: Context) {
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(x: Context, i: Intent) {
                @Suppress("DEPRECATION") val device = i.getParcelableExtra<BluetoothDevice>(BluetoothDevice.EXTRA_DEVICE)?.address
                when (i.action) {
                    BluetoothDevice.ACTION_ACL_CONNECTED -> device?.let { devices.value += it }
                    BluetoothDevice.ACTION_ACL_DISCONNECTED -> device?.let { devices.value -= it }
                }
                tick.value++
            }
        }
        AppScope.launch {
            var registered = false
            combine(c.dotCore.safeMode().running(Feature.AUTOMATION), c.settings.flow(LIST), Scenes.now.map { it.app }.distinctUntilChanged(), devices, tick) { on, list, app, bt, _ -> Input(if (on) parse(list) else emptyList(), app, bt) }
                .collect { (rules, app, bt) ->
                    // Battery news come every few seconds while charging, so listen only when a rule needs something.
                    if (rules.any { it.on } != registered) {
                        registered = !registered
                        if (registered) ContextCompat.registerReceiver(c, receiver, IntentFilter().apply {
                            listOf(Intent.ACTION_POWER_CONNECTED, Intent.ACTION_POWER_DISCONNECTED, Intent.ACTION_SCREEN_ON, Intent.ACTION_TIME_CHANGED, Intent.ACTION_BATTERY_CHANGED,
                                BluetoothDevice.ACTION_ACL_CONNECTED, BluetoothDevice.ACTION_ACL_DISCONNECTED).forEach(::addAction)
                        }, ContextCompat.RECEIVER_EXPORTED) else c.unregisterReceiver(receiver)
                    }
                    c.dotCore.guard().run(Feature.AUTOMATION) { evaluate(c, rules, app, bt) }
                }
        }
    }

    private data class Input(val rules: List<Rule>, val app: String, val devices: Set<String>)

    private suspend fun evaluate(c: Context, rules: List<Rule>, app: String, bt: Set<String>) {
        val battery = DeviceInfo.battery(c); val now = LocalDateTime.now()
        val rule = choose(rules, Facts(now.hour * 60 + now.minute, battery.charging, battery.level, bt, app))
        val before = c.settings.now(CURRENT)
        val key = rule?.let { "${it.id}:${it.preset}" }.orEmpty()
        if (key != before) {
            if (before.isNotEmpty() && c.settings.now(Presets.ACTIVE) == before.substringAfter(':')) Presets.undo(c) // unless the owner chose something else meanwhile
            c.settings.set(CURRENT, key)
            rule?.let { r -> Presets.all(c).find { it.id == r.preset }?.let { Presets.apply(c, it) } }
        }
        alarm(c, rules, now)
    }

    private var alarm: AlarmManager.OnAlarmListener? = null

    /** Wakes up at the next start or end of a time rule. */
    private fun alarm(c: Context, rules: List<Rule>, now: LocalDateTime) {
        val alarms = c.getSystemService(AlarmManager::class.java)
        alarm?.let(alarms::cancel); alarm = null
        val next = rules.filter { it.on && it.trigger == Trigger.TIME }.flatMap { times(it.param)?.toList().orEmpty() }
            .minOfOrNull { m -> now.toLocalDate().atStartOfDay().plusMinutes(m.toLong()).let { if (it > now) it else it.plusDays(1) } } ?: return
        alarm = AlarmManager.OnAlarmListener { tick.value++ }.also {
            alarms.setWindow(AlarmManager.RTC_WAKEUP, next.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli(), 60_000, "dotlook:rules", it, null)
        }
    }
}
