package com.trew.dotlook.systemlook

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.trew.dotlook.core.AppScope
import com.trew.dotlook.core.Feature
import com.trew.dotlook.core.Permission
import com.trew.dotlook.core.Scenes
import com.trew.dotlook.core.ShellState
import com.trew.dotlook.core.asSet
import com.trew.dotlook.core.dotCore
import com.trew.dotlook.core.goAsync
import com.trew.dotlook.core.pref
import com.trew.dotlook.core.settings
import com.trew.dotlook.revert.Owner
import com.trew.dotlook.revert.Table
import com.trew.dotlook.revert.revertEngine
import com.trew.dotlook.revert.revertTargets
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import java.time.LocalDateTime
import java.time.ZoneId

enum class Dark { ORIGINAL, LIGHT, DARK, SUNSET, TIMES }

/** Options that change the whole phone. All of them need the adb grant or Shizuku, and all go through the journal. */
object SystemLook {
    val MONO_EXCEPT = pref("mono_except", "com.sec.android.app.camera,com.sec.android.gallery3d,com.google.android.apps.photos")
    val DARK = pref("dark_mode", 0) // Dark ordinal
    val DARK_FROM = pref("dark_from", 21); val DARK_TO = pref("dark_to", 7)
    /** Factor in percent, or -1 for "leave as it was". */
    val SPEED = pref("anim_speed", -1)
    private val SCALES = listOf("window_animation_scale", "transition_animation_scale", "animator_duration_scale")

    /** Keeps the screen grey while the switch is on, except inside the chosen apps. */
    fun start(c: Context) {
        AppScope.launch {
            combine(c.dotCore.safeMode().running(Feature.MONOCHROME), Scenes.now.map { it.app }.distinctUntilChanged(), c.settings.flow(MONO_EXCEPT), c.dotCore.shell().state) { on, app, except, _ ->
                on && app !in except.asSet()
            }.distinctUntilChanged().collectLatest { grey -> c.dotCore.guard().run(Feature.MONOCHROME) { mono(c, grey) } }
        }
        AppScope.launch { runCatching { schedule(c) } }
    }

    private suspend fun mono(c: Context, on: Boolean) {
        if (!on) { c.revertEngine.revert(Owner.MONOCHROME); return }
        if (!Permission.SECURE_SETTINGS.granted(c)) return // the feature row already asks for it
        // Mode 0 is "monochromacy" in Android's colour correction.
        c.revertEngine.apply(Owner.MONOCHROME, c.revertTargets.setting(Table.SECURE, "accessibility_display_daltonizer"), "0")
        c.revertEngine.apply(Owner.MONOCHROME, c.revertTargets.setting(Table.SECURE, "accessibility_display_daltonizer_enabled"), "1")
    }

    /** Throws when Android does not accept it. */
    suspend fun speed(c: Context, percent: Int) {
        if (percent < 0) c.revertEngine.revert(Owner.ANIMATIONS)
        else SCALES.forEach { c.revertEngine.apply(Owner.ANIMATIONS, c.revertTargets.setting(Table.GLOBAL, it), if (percent % 100 == 0) "${percent / 100}" else "${percent / 100f}") }
        c.settings.set(SPEED, percent)
    }

    suspend fun dark(c: Context, mode: Dark) {
        c.settings.set(DARK, mode.ordinal)
        if (mode == Dark.ORIGINAL) { schedule(c); c.revertEngine.revert(Owner.DARK_MODE); return }
        schedule(c)
        applyDark(c)
    }

    internal suspend fun applyDark(c: Context) {
        val s = c.settings
        val value = when (Dark.entries[s.now(DARK).coerceIn(Dark.entries.indices)]) {
            Dark.ORIGINAL -> return
            Dark.LIGHT -> "no"; Dark.DARK -> "yes"; Dark.SUNSET -> "auto"
            Dark.TIMES -> if (isDark(LocalDateTime.now().hour, s.now(DARK_FROM), s.now(DARK_TO))) "yes" else "no"
        }
        c.revertEngine.apply(Owner.DARK_MODE, c.revertTargets.night(), value)
    }

    internal fun isDark(hour: Int, from: Int, to: Int) = if (from <= to) hour in from until to else hour >= from || hour < to

    /** Sets the alarm for the next switch, or removes it. Alarms are lost on a restart, so this also runs when the app starts. */
    suspend fun schedule(c: Context) {
        val s = c.settings
        val alarms = c.getSystemService(AlarmManager::class.java)
        val intent = PendingIntent.getBroadcast(c, 0, Intent(c, DarkAlarm::class.java), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        if (s.now(DARK) != Dark.TIMES.ordinal) { alarms.cancel(intent); return }
        val now = LocalDateTime.now()
        val next = listOf(DARK_FROM, DARK_TO).map { p -> now.toLocalDate().atTime(s.now(p), 0).let { if (it > now) it else it.plusDays(1) } }.min()
        alarms.setAndAllowWhileIdle(AlarmManager.RTC, next.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli(), intent)
        if (c.dotCore.shell().run { refresh(); state.value } == ShellState.READY) applyDark(c)
    }
}

class DarkAlarm : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) = goAsync(context) { SystemLook.schedule(context) }
}
