package com.trew.dotlook.core

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent

/**
 * One countdown timer and one stopwatch, shared by the clock app and the widgets.
 * Only the start and end times are stored, so nothing has to run while they count.
 */
object Timers {
    val TIMER_LENGTH = pref("timer_length", 5 * 60)
    val TIMER_END = pref("timer_end", "0") // wall clock milliseconds; 0 when not running
    val TIMER_LEFT = pref("timer_left", "0") // milliseconds left while paused
    val WATCH_START = pref("watch_start", "0")
    val WATCH_SAVED = pref("watch_saved", "0") // milliseconds collected before the last pause

    private fun SettingsStore.ms(p: Pref<String>) = now(p).toLongOrNull() ?: 0L
    fun timerLeft(s: SettingsStore, now: Long = System.currentTimeMillis()): Long =
        s.ms(TIMER_END).let { if (it > 0) (it - now).coerceAtLeast(0) else s.ms(TIMER_LEFT) }
    fun timerRunning(s: SettingsStore) = s.ms(TIMER_END) > System.currentTimeMillis()
    fun watchTime(s: SettingsStore, now: Long = System.currentTimeMillis()): Long =
        s.ms(WATCH_SAVED) + s.ms(WATCH_START).let { if (it > 0) now - it else 0 }
    fun watchRunning(s: SettingsStore) = s.ms(WATCH_START) > 0

    suspend fun startTimer(c: Context, millis: Long = timerLeft(c.settings).takeIf { it > 0 } ?: (c.settings.now(TIMER_LENGTH) * 1000L)) {
        val end = System.currentTimeMillis() + millis
        c.settings.set(TIMER_END, "$end"); c.settings.set(TIMER_LEFT, "0")
        val alarms = c.getSystemService(AlarmManager::class.java)
        if (alarms.canScheduleExactAlarms()) alarms.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, end, done(c))
        else alarms.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, end, done(c))
        DataEvents.send(c, DataEvents.TIMER)
    }

    suspend fun pauseTimer(c: Context) {
        c.settings.set(TIMER_LEFT, "${timerLeft(c.settings)}"); c.settings.set(TIMER_END, "0")
        c.getSystemService(AlarmManager::class.java).cancel(done(c)); DataEvents.send(c, DataEvents.TIMER)
    }

    suspend fun resetTimer(c: Context) {
        c.settings.set(TIMER_LEFT, "0"); c.settings.set(TIMER_END, "0")
        c.getSystemService(AlarmManager::class.java).cancel(done(c)); DataEvents.send(c, DataEvents.TIMER)
    }

    suspend fun toggleWatch(c: Context) {
        val s = c.settings
        if (watchRunning(s)) { s.set(WATCH_SAVED, "${watchTime(s)}"); s.set(WATCH_START, "0") } else s.set(WATCH_START, "${System.currentTimeMillis()}")
        DataEvents.send(c, DataEvents.TIMER)
    }

    suspend fun resetWatch(c: Context) { c.settings.set(WATCH_SAVED, "0"); c.settings.set(WATCH_START, "0"); DataEvents.send(c, DataEvents.TIMER) }

    /** Received by the clock app, which rings. */
    private fun done(c: Context) = PendingIntent.getBroadcast(c, 1, Intent(ACTION_DONE).setClassName(c.packageName, "com.trew.dotlook.companion.AlarmReceiver"),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)

    const val ACTION_DONE = "com.trew.dotlook.TIMER_DONE"
}

/** 3725000 -> "1:02:05"; without hours "02:05". */
fun Long.asClock(): String = (this / 1000).let { s -> if (s >= 3600) "%d:%02d:%02d".format(s / 3600, s / 60 % 60, s % 60) else "%02d:%02d".format(s / 60, s % 60) }
