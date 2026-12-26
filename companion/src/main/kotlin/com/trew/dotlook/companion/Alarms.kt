package com.trew.dotlook.companion

import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import com.trew.dotlook.core.Act
import com.trew.dotlook.core.R
import com.trew.dotlook.core.Timers
import com.trew.dotlook.core.goAsync
import com.trew.dotlook.core.pref
import com.trew.dotlook.core.settings
import com.trew.dotlook.core.timeFormat
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.json.JSONArray
import org.json.JSONObject
import java.time.Instant
import java.time.ZoneId
import java.time.ZonedDateTime

/**
 * [minute] of the day and [days] as bits, Monday = 1. No days means once: then [at] is the exact time.
 * A [reminder] shows a notification instead of ringing.
 */
data class Alarm(
    val id: Int, val minute: Int, val days: Int = 0, val label: String = "", val on: Boolean = true, val sound: String = "",
    val vibrate: Boolean = true, val snooze: Int = 10, val at: Long = 0, val snoozed: Long = 0, val reminder: Boolean = false,
) {
    /** Next time it rings, in milliseconds, or null. */
    fun next(now: ZonedDateTime): Long? {
        val time = now.toInstant().toEpochMilli()
        if (!on) return null
        val regular = if (days == 0) at.takeIf { it > time } else (0L..7L).firstNotNullOfOrNull { d -> occurrence(now, d).takeIf { it.isAfter(now) && days shr (it.dayOfWeek.value - 1) and 1 == 1 } }?.toInstant()?.toEpochMilli()
        return listOfNotNull(regular, snoozed.takeIf { it > time }).minOrNull()
    }

    /** For an alarm that rings once: the next time this hour comes round. */
    fun aimed(now: ZonedDateTime): Alarm = if (days != 0 || reminder) this else copy(at = (0L..1L).map { occurrence(now, it) }.first { it.isAfter(now) }.toInstant().toEpochMilli())

    // atZone moves a time that does not exist (clock change in spring) forward, so the alarm still rings.
    private fun occurrence(now: ZonedDateTime, plusDays: Long) = now.toLocalDate().plusDays(plusDays).atTime(minute / 60, minute % 60).atZone(now.zone)

    fun json(): JSONObject = JSONObject().put("id", id).put("minute", minute).put("days", days).put("label", label).put("on", on).put("sound", sound).put("vibrate", vibrate)
        .put("snooze", snooze).put("at", at).put("snoozed", snoozed).put("reminder", reminder)

    companion object {
        fun parse(text: String): List<Alarm> = runCatching { JSONArray(text).let { a -> (0 until a.length()).mapNotNull { i -> runCatching {
            val o = a.getJSONObject(i)
            Alarm(o.getInt("id"), o.getInt("minute").coerceIn(0, 1439), o.optInt("days"), o.optString("label"), o.optBoolean("on"), o.optString("sound"), o.optBoolean("vibrate", true),
                o.optInt("snooze", 10).coerceIn(1, 60), o.optLong("at"), o.optLong("snoozed"), o.optBoolean("reminder"))
        }.getOrNull() } } }.getOrDefault(emptyList())
    }
}

object Alarms {
    val LIST = pref("alarms", "[]")
    /** Volume rises over 20 seconds. */
    val GENTLE = pref("alarm_gentle", true)
    internal const val RING = "com.trew.dotlook.RING"
    private val lock = Mutex()

    fun all(c: Context) = Alarm.parse(c.settings.now(LIST))

    private suspend fun edit(c: Context, change: (List<Alarm>) -> List<Alarm>) = lock.withLock {
        val before = all(c); val after = change(before)
        c.settings.set(LIST, JSONArray(after.map { it.json() }).toString())
        val alarms = c.getSystemService(AlarmManager::class.java)
        (before.map { it.id } + after.map { it.id }).toSet().forEach { alarms.cancel(ring(c, it)) }
        val now = ZonedDateTime.now()
        for (a in after) a.next(now)?.let { t ->
            // setAlarmClock is exact, wakes the phone from deep sleep and shows the alarm sign in the status bar.
            if (a.reminder) alarms.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, t, ring(c, a.id))
            else alarms.setAlarmClock(AlarmManager.AlarmClockInfo(t, PendingIntent.getActivity(c, 0, Act.companion(c, "clock"), FLAGS)), ring(c, a.id))
        }
    }

    suspend fun save(c: Context, a: Alarm) = edit(c) { list -> val fixed = a.copy(snoozed = 0).aimed(ZonedDateTime.now()); if (list.any { it.id == a.id }) list.map { if (it.id == a.id) fixed else it } else list + fixed }
    suspend fun delete(c: Context, id: Int) = edit(c) { l -> l.filter { it.id != id } }
    suspend fun snooze(c: Context, id: Int) = edit(c) { l -> l.map { if (it.id == id) it.copy(on = true, snoozed = System.currentTimeMillis() + it.snooze * 60_000L) else it } }
    fun newId(c: Context) = (all(c).maxOfOrNull { it.id } ?: 100) + 1

    /** After it rang: one-time alarms switch off, finished reminders disappear. */
    internal suspend fun rang(c: Context, id: Int) = edit(c) { l -> l.filterNot { it.id == id && it.reminder }.map { if (it.id == id) it.copy(snoozed = 0, on = it.days != 0) else it } }

    /** Android forgets alarms on a restart, and a changed clock moves them. */
    internal suspend fun restore(c: Context, clockMoved: Boolean) {
        val now = ZonedDateTime.now(); val time = System.currentTimeMillis()
        val missed = all(c).filter { it.on && it.days == 0 && it.at <= time && it.snoozed <= time }
        edit(c) { l -> l.filterNot { it.reminder && it in missed }.map { a -> if (a in missed) a.copy(on = false) else if (clockMoved && a.on && a.days == 0) a.aimed(now) else a } }
        missed.forEach { a -> notify(c, a.id, if (a.reminder) a.label else c.getString(R.string.alarm_missed), a.at) }
        if (Timers.timerRunning(c.settings)) Timers.startTimer(c)
        else if (c.settings.now(Timers.TIMER_END) != "0") { notify(c, TIMER_ID, c.getString(R.string.timer_done), c.settings.now(Timers.TIMER_END).toLongOrNull() ?: time); Timers.resetTimer(c) }
    }

    fun notify(c: Context, id: Int, text: String, time: Long) {
        val m = c.getSystemService(NotificationManager::class.java)
        m.createNotificationChannel(NotificationChannel("reminders", c.getString(R.string.reminders), NotificationManager.IMPORTANCE_HIGH))
        m.notify(id, NotificationCompat.Builder(c, "reminders").setSmallIcon(R.drawable.ic_dots).setContentTitle(text).setContentText(Instant.ofEpochMilli(time).atZone(ZoneId.systemDefault()).format(c.timeFormat()))
            .setCategory(NotificationCompat.CATEGORY_REMINDER).setAutoCancel(true).setContentIntent(PendingIntent.getActivity(c, 1, Act.companion(c, "clock"), FLAGS)).build())
    }

    private fun ring(c: Context, id: Int) = PendingIntent.getBroadcast(c, id, Intent(RING).setClass(c, AlarmReceiver::class.java).putExtra("id", id), FLAGS)
    internal const val FLAGS = PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
    internal const val TIMER_ID = 2

    internal suspend fun receive(c: Context, i: Intent) = when (i.action) {
        RING -> {
            val id = i.getIntExtra("id", 0)
            val a = all(c).find { it.id == id }
            if (a != null) { if (a.reminder) notify(c, id, a.label, System.currentTimeMillis()) else RingService.start(c, id); rang(c, id) } else Unit
        }
        Timers.ACTION_DONE -> { RingService.start(c, TIMER_ID); Timers.resetTimer(c) }
        else -> restore(c, i.action == Intent.ACTION_TIME_CHANGED || i.action == Intent.ACTION_TIMEZONE_CHANGED)
    }
}

class AlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action in EXPECTED) goAsync(context) { Alarms.receive(context.applicationContext, intent) }
    }
    private companion object { val EXPECTED = setOf(Alarms.RING, Timers.ACTION_DONE, Intent.ACTION_BOOT_COMPLETED, Intent.ACTION_MY_PACKAGE_REPLACED, Intent.ACTION_TIME_CHANGED, Intent.ACTION_TIMEZONE_CHANGED) }
}
