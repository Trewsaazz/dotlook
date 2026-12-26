package com.trew.dotlook.widgets

import androidx.annotation.StringRes
import com.trew.dotlook.core.R

/** When a widget has to be drawn again. */
enum class Refresh { MINUTE, QUARTER, EVENT }

/** Extra choice offered on the configuration screen. */
enum class Option { NONE, ZONE, DATE, PHOTO, CONTACTS }

enum class WidgetKind(
    @param:StringRes val title: Int, val glyph: String, val refresh: Refresh, val option: Option = Option.NONE,
    val zones: List<String> = emptyList(), // touch areas, left to right; empty means the whole widget is one button
) {
    DIGITAL(R.string.wi_digital, "clock", Refresh.MINUTE),
    ANALOGUE(R.string.wi_analogue, "clock", Refresh.MINUTE),
    WORLD(R.string.wi_world, "world", Refresh.MINUTE, Option.ZONE),
    DATE(R.string.wi_date, "calendar", Refresh.QUARTER),
    MONTH(R.string.wi_month, "calendar", Refresh.QUARTER),
    EVENT(R.string.wi_event, "bell", Refresh.QUARTER),
    ALARM(R.string.wi_alarm, "alarm", Refresh.QUARTER),
    WEATHER(R.string.wi_weather, "partly", Refresh.QUARTER),
    BATTERY(R.string.wi_battery, "battery", Refresh.QUARTER),
    DEVICES(R.string.wi_devices, "headphones", Refresh.QUARTER),
    MUSIC(R.string.wi_music, "music", Refresh.EVENT, zones = listOf("previous", "play", "next")),
    STEPS(R.string.wi_steps, "steps", Refresh.QUARTER),
    SCREEN(R.string.wi_screen, "device", Refresh.QUARTER),
    STORAGE(R.string.wi_storage, "storage", Refresh.QUARTER),
    COUNTDOWN(R.string.wi_countdown, "gift", Refresh.QUARTER, Option.DATE),
    TIMER(R.string.wi_timer, "timer", Refresh.EVENT, zones = listOf("timer_toggle", "timer_reset")),
    STOPWATCH(R.string.wi_stopwatch, "stopwatch", Refresh.EVENT, zones = listOf("watch_toggle", "watch_reset")),
    PHOTO(R.string.wi_photo, "photo", Refresh.EVENT, Option.PHOTO),
    COMPASS(R.string.wi_compass, "compass", Refresh.EVENT),
    CONTACTS(R.string.wi_contacts, "contacts", Refresh.EVENT, Option.CONTACTS, zones = listOf("contact_0", "contact_1", "contact_2", "contact_3")),
    TOGGLES(R.string.wi_toggles, "sliders", Refresh.EVENT, zones = listOf("torch", "rotate", "dnd", "internet")),
    QUOTE(R.string.wi_quote, "quote", Refresh.QUARTER),
}
