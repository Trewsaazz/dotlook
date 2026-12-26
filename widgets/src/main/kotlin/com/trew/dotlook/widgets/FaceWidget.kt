package com.trew.dotlook.widgets

import android.app.AlarmManager
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.appwidget.AppWidgetProviderInfo
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.SystemClock
import android.provider.AlarmClock
import android.provider.CalendarContract
import android.provider.Settings
import android.util.Log
import android.view.View
import android.widget.RemoteViews
import com.trew.dotlook.core.AppScope
import com.trew.dotlook.core.DataEvents
import com.trew.dotlook.core.MediaHub
import com.trew.dotlook.core.Permission
import com.trew.dotlook.core.Timers
import com.trew.dotlook.core.Torch
import com.trew.dotlook.core.asClock
import com.trew.dotlook.core.goAsync
import com.trew.dotlook.core.pref
import com.trew.dotlook.core.settings
import com.trew.dotlook.design.DotFont
import com.trew.dotlook.design.Glyphs
import com.trew.dotlook.revert.controls
import kotlinx.coroutines.launch
import java.time.LocalDate
import kotlin.math.min
import kotlin.math.sqrt

/** Common provider for all picture widgets. */
abstract class FaceWidget(private val kind: WidgetKind) : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) = goAsync(context) {
        ids.forEach { Widgets.draw(context, kind, it) }
        Widgets.scheduleMinute(context)
    }

    override fun onAppWidgetOptionsChanged(context: Context, manager: AppWidgetManager, id: Int, options: Bundle) =
        goAsync(context) { Widgets.draw(context, kind, id) }

    override fun onDeleted(context: Context, ids: IntArray) = goAsync(context) { ids.forEach { WidgetConfig.write(context.settings, it, null) } }
}

object Widgets {
    private fun ids(c: Context, kind: WidgetKind) = AppWidgetManager.getInstance(c).getAppWidgetIds(ComponentName(c, WIDGET_CLASSES.getValue(kind)))

    suspend fun update(c: Context, which: (WidgetKind) -> Boolean) {
        for (kind in WidgetKind.entries.filter(which)) for (id in ids(c, kind)) draw(c, kind, id)
    }

    suspend fun draw(c: Context, kind: WidgetKind, id: Int) = try {
        val manager = AppWidgetManager.getInstance(c)
        val o = manager.getAppWidgetOptions(id)
        // Portrait size is min width x max height; both are 0 until the launcher has measured the widget.
        val w = o.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH).takeIf { it > 0 } ?: 160
        val h = o.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT).takeIf { it > 0 } ?: 160
        manager.updateAppWidget(id, views(c, kind, w, h, WidgetConfig.read(c.settings, id), id))
    } catch (e: IllegalArgumentException) { Log.w("DotLook", "Widget $kind not updated", e) } // removed meanwhile, or too large for this launcher

    suspend fun face(c: Context, kind: WidgetKind, wDp: Int, hDp: Int, config: WidgetConfig): Face {
        DotFont.load(c); Glyphs.load(c)
        val m = c.resources.displayMetrics
        // Android 17 refuses more than 6 bytes per screen pixel; one picture of half the screen (4 bytes each) stays far below.
        val limit = m.widthPixels.toLong() * m.heightPixels / 2f
        val scale = min(1f, sqrt(limit / (wDp * m.density * hDp * m.density)))
        val d = m.density * scale
        return Face(c, (wDp * d).coerceAtLeast(32f), (hDp * d).coerceAtLeast(32f), d, config).apply { drawKind(kind) }
    }

    private val ZONES = intArrayOf(R.id.zone0, R.id.zone1, R.id.zone2, R.id.zone3)

    /** The finished widget. Also used by our launcher, which shows these without going through the widget system. */
    suspend fun views(c: Context, kind: WidgetKind, w: Int, h: Int, config: WidgetConfig, id: Int): RemoteViews {
        val face = face(c, kind, w, h, config)
        return RemoteViews(c.packageName, R.layout.widget_face).apply {
            setImageViewBitmap(R.id.face, face.bitmap)
            setContentDescription(R.id.face, face.spoken)
            if (kind == WidgetKind.TIMER || kind == WidgetKind.STOPWATCH) chrono(c, kind, face)
            if (kind.zones.isEmpty()) tap(c, kind, config, id)?.let { setOnClickPendingIntent(R.id.face, it) }
            else {
                setViewVisibility(R.id.zones, View.VISIBLE)
                val count = if (kind == WidgetKind.CONTACTS) Contact.parse(config.option).size else kind.zones.size
                if (count == 0) setOnClickPendingIntent(R.id.face, configure(c, id, kind))
                ZONES.forEachIndexed { i, zone -> setViewVisibility(zone, if (i < count) View.VISIBLE else View.GONE) }
                kind.zones.take(count).forEachIndexed { i, action ->
                    setContentDescription(ZONES[i], if (kind == WidgetKind.CONTACTS) Contact.parse(config.option)[i].name else c.getString(actionLabel(action)))
                    setOnClickPendingIntent(ZONES[i], action(c, action, id, config))
                }
            }
        }
    }

    /** Running digits come from Android's own Chronometer view, so nothing has to wake up every second. */
    private fun RemoteViews.chrono(c: Context, kind: WidgetKind, face: Face) {
        val s = c.settings
        val down = kind == WidgetKind.TIMER
        val running = if (down) Timers.timerRunning(s) else Timers.watchRunning(s)
        val value = if (down) Timers.timerLeft(s).takeIf { it > 0 } ?: (s.now(Timers.TIMER_LENGTH) * 1000L) else Timers.watchTime(s)
        // Launchers reuse the old view, so whatever is not shown has to be hidden again.
        setViewVisibility(R.id.chrono, if (running) View.VISIBLE else View.GONE)
        setViewVisibility(R.id.still, if (running) View.GONE else View.VISIBLE)
        if (!running) { // a stopped Chronometer drifts when the launcher redraws it, so show plain text
            setTextColor(R.id.still, face.palette.text)
            setTextViewText(R.id.still, value.asClock())
            return
        }
        val base = SystemClock.elapsedRealtime() + if (down) value else -value
        setTextColor(R.id.chrono, face.palette.text)
        setChronometerCountDown(R.id.chrono, down)
        setChronometer(R.id.chrono, base, null, true)
    }

    private fun actionLabel(action: String) = when (action) {
        "previous" -> com.trew.dotlook.core.R.string.previous; "next" -> com.trew.dotlook.core.R.string.next; "play" -> com.trew.dotlook.core.R.string.play_pause
        "torch" -> com.trew.dotlook.core.R.string.torch; "rotate" -> com.trew.dotlook.core.R.string.rotation; "dnd" -> com.trew.dotlook.core.R.string.dnd
        "internet" -> com.trew.dotlook.core.R.string.internet
        "timer_reset", "watch_reset" -> com.trew.dotlook.core.R.string.reset; else -> com.trew.dotlook.core.R.string.start_pause
    }

    private const val FLAGS = PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
    private fun open(c: Context, id: Int, intent: Intent) = PendingIntent.getActivity(c, id, intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK), FLAGS)
    fun configure(c: Context, id: Int, kind: WidgetKind? = null) = open(c, id, configureIntent(c, id, kind))
    /** [kind] is only needed for widgets drawn by our launcher; the widget system knows the others. */
    fun configureIntent(c: Context, id: Int, kind: WidgetKind? = null): Intent = Intent(c, ConfigureActivity::class.java).putExtra("kind", kind?.name).setData(Uri.parse("widget:$id")).putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id)
    private fun companion(app: String) = Intent().setClassName("com.trew.dotlook", "com.trew.dotlook.companion.CompanionActivity").setData(Uri.parse("dotlook:$app"))

    private fun action(c: Context, action: String, id: Int, config: WidgetConfig): PendingIntent = when {
        action == "internet" -> open(c, id, Intent(Settings.Panel.ACTION_INTERNET_CONNECTIVITY))
        action == "dnd" && !Permission.DND.granted(c) -> open(c, id, Permission.DND.intent(c)!!)
        action == "rotate" && !Permission.MODIFY_SETTINGS.granted(c) -> open(c, id, Permission.MODIFY_SETTINGS.intent(c)!!)
        action.startsWith("contact_") -> open(c, id, Intent(Intent.ACTION_VIEW, Uri.parse(Contact.parse(config.option)[action.last().digitToInt()].uri)))
        else -> PendingIntent.getBroadcast(c, 0, Intent(c, WidgetEvents::class.java).setAction(action), FLAGS)
    }

    /** What a tap on the whole widget does. */
    private fun tap(c: Context, kind: WidgetKind, config: WidgetConfig, id: Int): PendingIntent? = when (kind) {
        WidgetKind.DIGITAL, WidgetKind.ANALOGUE, WidgetKind.ALARM -> open(c, id, Intent(AlarmClock.ACTION_SHOW_ALARMS))
        WidgetKind.WORLD -> open(c, id, companion("clock"))
        WidgetKind.DATE, WidgetKind.MONTH, WidgetKind.EVENT ->
            if (kind == WidgetKind.EVENT && !Permission.CALENDAR.granted(c)) app(c, id, "permissions")
            else open(c, id, Intent(Intent.ACTION_VIEW, CalendarContract.CONTENT_URI.buildUpon().appendPath("time").appendPath("${System.currentTimeMillis()}").build()))
        WidgetKind.WEATHER -> open(c, id, companion("weather"))
        WidgetKind.BATTERY -> open(c, id, Intent(Intent.ACTION_POWER_USAGE_SUMMARY))
        WidgetKind.DEVICES -> if (Permission.NEARBY.granted(c)) open(c, id, Intent(Settings.ACTION_BLUETOOTH_SETTINGS)) else app(c, id, "permissions")
        WidgetKind.STORAGE -> open(c, id, Intent(Settings.ACTION_INTERNAL_STORAGE_SETTINGS))
        WidgetKind.STEPS, WidgetKind.SCREEN -> app(c, id, "permissions")
        WidgetKind.COUNTDOWN, WidgetKind.PHOTO -> configure(c, id, kind)
        WidgetKind.COMPASS -> PendingIntent.getBroadcast(c, 0, Intent(c, WidgetEvents::class.java).setAction("compass"), FLAGS)
        else -> null
    }

    private fun app(c: Context, id: Int, route: String) = open(c, id, Intent().setClassName(c, "com.trew.dotlook.MainActivity").setData(Uri.parse("route:$route")).putExtra("route", route))

    /** Next update at the full minute. RTC without WAKEUP: while the phone sleeps nothing happens, and it catches up on waking. */
    fun scheduleMinute(c: Context) {
        val alarms = c.getSystemService(AlarmManager::class.java)
        val intent = PendingIntent.getBroadcast(c, 0, Intent(c, WidgetEvents::class.java).setAction(TICK), FLAGS)
        if (WidgetKind.entries.none { it.refresh != Refresh.EVENT && ids(c, it).isNotEmpty() }) { alarms.cancel(intent); return }
        val everyMinute = WidgetKind.entries.any { it.refresh == Refresh.MINUTE && ids(c, it).isNotEmpty() }
        val step = if (everyMinute) 60_000L else 15 * 60_000L
        val next = (System.currentTimeMillis() / step + 1) * step
        if (everyMinute && alarms.canScheduleExactAlarms()) alarms.setExact(AlarmManager.RTC, next, intent) else alarms.setWindow(AlarmManager.RTC, next, step / 4, intent)
    }

    const val TICK = "com.trew.dotlook.TICK"
    private val PREVIEWS = pref("widget_previews", 0)

    /** Shows real pictures in the widget list of the launcher (Android 15 and later). Once per app version. */
    suspend fun publishPreviews(c: Context, version: Int) {
        if (Build.VERSION.SDK_INT < 35 || c.settings.now(PREVIEWS) == version) return
        val manager = AppWidgetManager.getInstance(c)
        for ((kind, cls) in WIDGET_CLASSES) {
            val info = manager.installedProviders.find { it.provider.className == cls.name } ?: continue
            val d = c.resources.displayMetrics.density
            val config = WidgetConfig(option = when (kind) { WidgetKind.COUNTDOWN -> LocalDate.now().plusDays(12).toString(); WidgetKind.CONTACTS -> "Ana\tx\nLeo\tx\nMar\tx"; else -> "" })
            val views = RemoteViews(c.packageName, R.layout.widget_face).apply { setImageViewBitmap(R.id.face, face(c, kind, (info.minWidth / d).toInt(), (info.minHeight / d).toInt(), config).bitmap) }
            // Android limits how often this may be called; false means "try again later".
            if (!manager.setWidgetPreview(info.provider, AppWidgetProviderInfo.WIDGET_CATEGORY_HOME_SCREEN, views)) return
        }
        c.settings.set(PREVIEWS, version)
    }
}

/** Minute ticks, data changes and button presses. */
class WidgetEvents : BroadcastReceiver() {
    override fun onReceive(c: Context, intent: Intent) = goAsync(c) {
        when (val action = intent.action) {
            Widgets.TICK -> {
                val quarter = System.currentTimeMillis() / 60_000 % 15 == 0L
                Widgets.update(c) { it.refresh == Refresh.MINUTE || quarter && it.refresh == Refresh.QUARTER }
                Widgets.scheduleMinute(c)
            }
            AlarmManager.ACTION_NEXT_ALARM_CLOCK_CHANGED -> Widgets.update(c) { it == WidgetKind.ALARM }
            DataEvents.ACTION -> when (intent.getStringExtra("kind")) {
                DataEvents.MUSIC -> Widgets.update(c) { it == WidgetKind.MUSIC }
                DataEvents.TIMER -> Widgets.update(c) { it == WidgetKind.TIMER || it == WidgetKind.STOPWATCH }
                DataEvents.WEATHER -> Unit // the widget that asked for the data is already drawing it
                DataEvents.NOTES -> ListWidgets.update(c)
            }
            "previous", "play", "next" -> MediaHub.send(c, action) // the listener reports the new state afterwards
            "timer_toggle" -> if (Timers.timerRunning(c.settings)) Timers.pauseTimer(c) else Timers.startTimer(c)
            "timer_reset" -> Timers.resetTimer(c)
            "watch_toggle" -> Timers.toggleWatch(c)
            "watch_reset" -> Timers.resetWatch(c)
            "compass" -> Widgets.update(c) { it == WidgetKind.COMPASS }
            "torch", "rotate", "dnd" -> { toggle(c, action); Widgets.update(c) { it == WidgetKind.TOGGLES } }
            else -> { Widgets.update(c) { true }; Widgets.scheduleMinute(c); ListWidgets.update(c) } // boot, app update, time changed
        }
    }

    private suspend fun toggle(c: Context, what: String) {
        when (what) {
            "torch" -> {
                Torch.toggle(c); c.settings.set(WidgetState.TORCH, Torch.on.value)
            }
            "rotate" -> c.controls.toggleRotation(c)
            "dnd" -> c.controls.toggleDnd(c)
        }
    }
}

/** Convenience for settings screens. */
fun refreshAllWidgets(c: Context) { AppScope.launch { Widgets.update(c) { true }; ListWidgets.update(c) } }
