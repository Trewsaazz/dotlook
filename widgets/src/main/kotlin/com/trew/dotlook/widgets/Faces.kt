package com.trew.dotlook.widgets

import android.app.AlarmManager
import android.content.Context
import android.graphics.BitmapFactory
import android.graphics.BitmapShader
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.hardware.Sensor
import android.text.format.DateFormat
import com.trew.dotlook.core.DeviceInfo
import com.trew.dotlook.core.MediaHub
import com.trew.dotlook.core.Permission
import com.trew.dotlook.core.R
import com.trew.dotlook.core.data
import com.trew.dotlook.core.gb
import com.trew.dotlook.core.pref
import com.trew.dotlook.core.settings
import com.trew.dotlook.revert.dndOn
import com.trew.dotlook.revert.rotationOn
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.time.temporal.WeekFields
import java.util.Locale
import kotlin.math.max
import kotlin.math.min

fun Context.timeFormat(): DateTimeFormatter = DateTimeFormatter.ofPattern(if (DateFormat.is24HourFormat(this)) "HH:mm" else "h:mm", Locale.getDefault())
private fun day(pattern: String): DateTimeFormatter = DateTimeFormatter.ofPattern(DateFormat.getBestDateTimePattern(Locale.getDefault(), pattern), Locale.getDefault())
private fun String.cap() = replaceFirstChar { it.uppercase() }

object WidgetState {
    val HEADING = pref("compass_heading", -1)
    val TORCH = pref("torch_on", false) // last state seen by the torch callback
}

/** Draws one widget. Suspends because some values come from sensors or the database. */
suspend fun Face.drawKind(kind: WidgetKind, now: LocalDateTime = LocalDateTime.now()) {
    val dp = density
    fun str(id: Int, vararg a: Any) = context.getString(id, *a)
    when (kind) {
        WidgetKind.DIGITAL -> {
            val time = now.format(context.timeFormat()); val date = now.format(day("EEEEdMMMM")).cap()
            val low = h > 85 * dp
            big(time, w / 2, if (low) h * 0.43f else h / 2, w - 2 * pad, if (low) h * 0.5f else h * 0.6f)
            if (low) small(date, w / 2, h - pad * 0.9f, 14f, ax = 0.5f)
            spoken = "$time, $date"
        }
        WidgetKind.ANALOGUE -> { analogue(w / 2, h / 2, min(w, h) / 2 - pad * 0.7f, now.hour, now.minute); spoken = now.format(context.timeFormat()) }
        WidgetKind.WORLD -> {
            val zone = runCatching { ZoneId.of(config.option) }.getOrDefault(ZoneId.of("Asia/Tokyo"))
            val there = ZonedDateTime.now(zone)
            val name = config.title.ifBlank { zone.id.substringAfterLast('/').replace('_', ' ') }
            val hours = (there.offset.totalSeconds - ZonedDateTime.now().offset.totalSeconds) / 3600f
            small(name, pad, pad + 13 * dp, 15f, palette.text, weight = 550)
            big(there.format(context.timeFormat()), pad, h / 2 + 4 * dp, w - 2 * pad, h * 0.32f, ax = 0f)
            small((if (hours >= 0) "+" else "") + (if (hours % 1f == 0f) hours.toInt() else hours) + " h  " + there.format(day("EEE")).cap(), pad, h - pad, 13f)
            if (there.hour !in 7..19) glyph("moon", w - pad - 16 * dp, pad, 16 * dp, accent)
            spoken = "$name, ${there.format(context.timeFormat())}"
        }
        WidgetKind.DATE -> {
            small(now.format(day("EEEE")).cap(), pad, pad + 13 * dp, 15f, accent, weight = 550)
            big(now.dayOfMonth.toString(), pad, h * 0.55f, w - 2 * pad, h * 0.42f, ax = 0f)
            small(now.format(day("MMMMyyyy")).cap(), pad, h - pad, 13f)
            spoken = now.format(day("EEEEdMMMMyyyy"))
        }
        WidgetKind.MONTH -> month(now.toLocalDate())
        WidgetKind.EVENT -> {
            val events = DeviceInfo.events(context) ?: return message("calendar", str(R.string.wi_need_calendar))
            val e = events.firstOrNull() ?: return message("calendar", str(R.string.wi_no_events))
            val zone = ZoneId.systemDefault()
            val begin = Instant.ofEpochMilli(e.begin).atZone(zone)
            val days = ChronoUnit.DAYS.between(now.toLocalDate(), begin.toLocalDate()).toInt()
            val date = when { days <= 0 -> str(R.string.today); days == 1 -> str(R.string.tomorrow); else -> begin.format(day("EEEdMMM")).cap() }
            val time = if (e.allDay) str(R.string.all_day) else begin.format(context.timeFormat())
            canvas.drawCircle(pad + 4 * dp, pad + 8 * dp, 4 * dp, paint(accent))
            small(date, pad + 16 * dp, pad + 13 * dp, 14f, weight = 550)
            if (e.allDay) small(time, w - pad, pad + 13 * dp, 14f, ax = 1f) else big(time, w - pad, pad + 8 * dp, w * 0.4f, 17 * dp, ax = 1f)
            val lines = ((h - pad * 2 - 40 * dp) / (18 * 1.35f * dp)).toInt().coerceIn(1, 3)
            val y = paragraph(e.title, pad, pad + 44 * dp, w - 2 * pad, 18f, lines)
            if (e.place.isNotBlank() && y + 22 * dp < h) small(e.place, pad, y + 21 * dp)
            spoken = "$date $time, ${e.title}"
        }
        WidgetKind.ALARM -> {
            val next = context.getSystemService(AlarmManager::class.java).nextAlarmClock
                ?: return message("alarm", str(R.string.wi_no_alarm))
            val at = Instant.ofEpochMilli(next.triggerTime).atZone(ZoneId.systemDefault())
            val g = min(h * 0.4f, 30 * dp)
            glyph("alarm", pad, h / 2 - g / 2, g, accent)
            big(at.format(context.timeFormat()), pad + g + 8 * dp, if (h > 80 * dp) h * 0.45f else h / 2, w - 2 * pad - g - 8 * dp, h * 0.36f, ax = 0f)
            if (h > 80 * dp) small(at.format(day("EEEdMMM")).cap(), pad + g + 8 * dp, h - pad)
            spoken = str(R.string.wi_alarm) + " " + at.format(day("EEEEHHmm"))
        }
        WidgetKind.WEATHER -> weather()
        WidgetKind.BATTERY -> {
            val b = DeviceInfo.battery(context)
            val r = min(w, h) / 2 - pad * 0.8f
            ring(b.level / 100f, w / 2, h / 2, r, color = if (b.level <= 15) accent else palette.text)
            big("${b.level}", w / 2, h / 2, r * 1.25f, r * 0.62f)
            if (b.charging) glyph("bolt", w / 2 - 8 * dp, h / 2 + r * 0.48f, 16 * dp, accent)
            spoken = str(R.string.battery_n, b.level)
        }
        WidgetKind.DEVICES -> {
            if (!Permission.NEARBY.granted(context)) return message("bluetooth", str(R.string.wi_need_nearby))
            val phone = DeviceInfo.battery(context).level
            val all = listOf(Triple(str(R.string.this_phone), phone, "device")) + DeviceInfo.devices(context).map { Triple(it.name, it.level, it.glyph) }
            val shown = all.take(if (w > 200 * dp) 4 else 2)
            val cell = (w - pad) / max(shown.size, 2)
            shown.forEachIndexed { i, (name, level, icon) ->
                val x = pad * 0.5f + cell * (i + 0.5f); val r = min(h * 0.32f, cell * 0.36f)
                ring(level / 100f, x, h * 0.42f, r, 24, if (level <= 15) accent else palette.text)
                glyph(icon, x - r * 0.45f, h * 0.42f - r * 0.45f, r * 0.9f)
                small("$level %", x, h - pad * 0.7f, 12f, ax = 0.5f, maxW = cell)
                spoken += "$name $level %. "
            }
        }
        WidgetKind.MUSIC -> music()
        WidgetKind.STEPS -> {
            val n = DeviceInfo.steps(context) ?: return message("steps", str(if (Permission.STEPS.granted(context)) R.string.wi_no_sensor else R.string.wi_need_steps))
            glyph("steps", pad, pad, 22 * dp, accent)
            big("$n", pad, h * 0.55f, w - 2 * pad, h * 0.3f, ax = 0f)
            meter(n / 10_000f, pad, h - pad - 4 * dp, w - 2 * pad, 12)
            spoken = str(R.string.steps_n, n)
        }
        WidgetKind.SCREEN -> {
            val (minutes, apps) = DeviceInfo.screenTime(context) ?: return message("device", str(R.string.wi_need_usage))
            small(str(R.string.wi_screen), pad, pad + 12 * dp)
            big("${minutes / 60}:%02d".format(minutes % 60), pad, h * 0.42f, w - 2 * pad, h * 0.26f, ax = 0f)
            val top = apps.firstOrNull()?.second?.coerceAtLeast(1) ?: 1
            apps.take(3).forEachIndexed { i, (_, m) -> meter(m / top.toFloat(), pad, h * 0.68f + i * h * 0.095f, w - 2 * pad, 14, if (i == 0) accent else palette.text) }
            spoken = str(R.string.wi_screen) + " ${minutes / 60} h ${minutes % 60} min"
        }
        WidgetKind.STORAGE -> {
            val rows = listOf(str(R.string.storage) to DeviceInfo.storage(context), "RAM" to DeviceInfo.ram(context))
            rows.forEachIndexed { i, (name, v) ->
                val y = h * (0.36f + i * 0.42f)
                small(name, pad, y - 7 * dp, 12.5f)
                small("${v.first.gb()} / ${v.second.gb()} GB", w - pad, y - 7 * dp, 12.5f, palette.text, ax = 1f)
                val part = v.first.toFloat() / v.second
                meter(part, pad, y + 4 * dp, w - 2 * pad, (w / (9 * dp)).toInt().coerceIn(10, 40), if (part > 0.9f) accent else palette.text)
                spoken += "$name ${(part * 100).toInt()} %. "
            }
        }
        WidgetKind.COUNTDOWN -> {
            val date = runCatching { LocalDate.parse(config.option) }.getOrNull() ?: return message("gift", str(R.string.wi_pick_date))
            val n = ChronoUnit.DAYS.between(now.toLocalDate(), date).toInt()
            small(config.title.ifBlank { date.format(day("dMMMM")) }, pad, pad + 13 * dp, 14f, palette.text, weight = 550)
            big("${kotlin.math.abs(n)}", pad, h * 0.55f, w - 2 * pad, h * 0.38f, if (n == 0) accent else palette.text, ax = 0f)
            small(str(if (n >= 0) R.string.days_left else R.string.days_ago), pad, h - pad)
            spoken = "${config.title} $n " + str(R.string.days_left)
        }
        WidgetKind.TIMER, WidgetKind.STOPWATCH -> { // the running digits are a Chronometer on top, see FaceWidget
            val running = if (kind == WidgetKind.TIMER) com.trew.dotlook.core.Timers.timerRunning(context.settings) else com.trew.dotlook.core.Timers.watchRunning(context.settings)
            small(str(kind.title), w / 2, pad + 12 * dp, ax = 0.5f)
            val g = min(26 * dp, h * 0.2f)
            glyph(if (running) "pause" else "play", w * 0.25f - g / 2, h - pad - g, g, accent); glyph("restart", w * 0.75f - g / 2, h - pad - g, g)
            spoken = str(kind.title)
        }
        WidgetKind.PHOTO -> {
            val photo = config.option.takeIf { it.isNotEmpty() }?.let { BitmapFactory.decodeFile(it) } ?: return message("photo", str(R.string.wi_pick_photo))
            val s = max(w / photo.width, h / photo.height)
            val p = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply {
                shader = BitmapShader(photo, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP).apply { setLocalMatrix(Matrix().apply { setScale(s, s); postTranslate((w - photo.width * s) / 2, (h - photo.height * s) / 2) }) }
            }
            val r = context.settings.now(com.trew.dotlook.design.Look.RADIUS) * dp * config.round
            canvas.drawRoundRect(RectF(0f, 0f, w, h), r, r, p); photo.recycle()
            spoken = config.title.ifBlank { str(R.string.wi_photo) }
        }
        WidgetKind.COMPASS -> {
            val heading = DeviceInfo.readSensor(context, Sensor.TYPE_ROTATION_VECTOR)?.let(DeviceInfo::heading)?.toInt()
                ?.also { context.settings.set(WidgetState.HEADING, it) } ?: context.settings.now(WidgetState.HEADING)
            val r = min(w, h) / 2 - pad * 0.8f
            for (i in 0 until 36) polar(w / 2, h / 2, r, i / 36f - max(heading, 0) / 360f) { x, y -> canvas.drawCircle(x, y, if (i % 9 == 0) 3.4f * dp else 1.6f * dp, paint(if (i == 0) accent else if (i % 9 == 0) palette.text else palette.dim)) }
            big(if (heading < 0) "--" else "$heading°", w / 2, h / 2, r * 1.2f, r * 0.42f)
            small(str(R.string.tap_update), w / 2, h / 2 + r * 0.62f, 10.5f, ax = 0.5f, maxW = r * 1.3f)
            spoken = str(R.string.wi_compass) + " $heading°"
        }
        WidgetKind.CONTACTS -> {
            val list = Contact.parse(config.option)
            if (list.isEmpty()) return message("contacts", str(R.string.wi_pick_contacts))
            val cell = w / list.size
            list.forEachIndexed { i, c ->
                val r = min(h * 0.27f, cell * 0.36f); val x = cell * (i + 0.5f)
                canvas.drawCircle(x, h * 0.41f, r, paint(palette.raised))
                big(c.name.trim().take(1).uppercase().ifEmpty { "?" }, x, h * 0.41f, r, r * 0.95f)
                small(c.name.substringBefore(' '), x, h - pad * 0.7f, 12f, palette.text, ax = 0.5f, maxW = cell * 0.9f)
            }
            spoken = list.joinToString { it.name }
        }
        WidgetKind.TOGGLES -> {
            val states = listOf(
                "torch" to context.settings.now(WidgetState.TORCH), "rotate" to context.rotationOn,
                "dnd" to context.dndOn, "wifi" to false,
            )
            val cell = w / 4
            states.forEachIndexed { i, (g, on) ->
                val r = min(h * 0.34f, cell * 0.38f); val x = cell * (i + 0.5f)
                canvas.drawCircle(x, h / 2, r, paint(if (on) palette.text else palette.raised))
                glyph(g, x - r * 0.52f, h / 2 - r * 0.52f, r * 1.04f, if (on) palette.background else palette.text)
            }
            spoken = str(R.string.wi_toggles)
        }
        WidgetKind.QUOTE -> {
            val quotes = context.resources.getStringArray(com.trew.dotlook.widgets.R.array.quotes)
            val q = quotes[now.toLocalDate().toEpochDay().mod(quotes.size)]
            glyph("quote", pad, pad * 0.9f, 22 * dp, accent)
            val size = if (w > 230 * dp) 18f else 14.5f
            paragraph(q, pad, pad + 26 * dp + size * dp, w - 2 * pad, size, ((h - pad * 2 - 26 * dp) / (size * 1.35f * dp)).toInt().coerceIn(1, 6))
            spoken = q
        }
    }
}

private fun Face.analogue(cx: Float, cy: Float, r: Float, hour: Int, minute: Int) {
    val count = if (config.style == WidgetConfig.DISPLAY) 60 else 12
    if (config.style != WidgetConfig.TEXT) for (i in 0 until count) polar(cx, cy, r, i / count.toFloat()) { x, y ->
        val main = i % (count / 4) == 0
        canvas.drawCircle(x, y, r * if (main) 0.045f else if (count == 60) 0.014f else 0.024f, paint(if (main) palette.text else palette.dim))
    } else canvas.drawCircle(cx, cy, r, paint(palette.line).apply { style = Paint.Style.STROKE; strokeWidth = r * 0.03f })
    fun hand(turn: Float, length: Float, width: Float) = polar(cx, cy, r * length, turn) { x, y ->
        canvas.drawLine(cx, cy, x, y, paint(palette.text).apply { strokeWidth = r * width; strokeCap = Paint.Cap.ROUND })
    }
    hand((hour % 12 + minute / 60f) / 12, 0.48f, 0.13f)
    hand(minute / 60f, 0.76f, 0.07f)
    canvas.drawCircle(cx, cy, r * 0.075f, paint(accent))
}

private fun Face.month(today: LocalDate) {
    val first = WeekFields.of(Locale.getDefault()).firstDayOfWeek
    val start = today.withDayOfMonth(1).let { it.minusDays(((it.dayOfWeek.value - first.value + 7) % 7).toLong()) }
    val weeks = (ChronoUnit.DAYS.between(start, today.withDayOfMonth(today.lengthOfMonth())) / 7 + 1).toInt()
    val head = 24 * density
    small(today.format(day("MMMMyyyy")).cap(), pad, pad + 13 * density, 15f, weight = 600, color = palette.text)
    val cw = (w - 2 * pad) / 7; val ch = (h - 2 * pad - head) / (weeks + 1)
    val size = (min(cw, ch) * 0.46f / density).coerceIn(8f, 15f)
    for (i in 0 until 7 * (weeks + 1)) {
        val x = pad + cw * (i % 7 + 0.5f); val y = pad + head + ch * (i / 7 + 0.5f)
        val base = y + size * density * 0.36f
        if (i < 7) { small(start.plusDays(i.toLong()).format(DateTimeFormatter.ofPattern("EEEEE", Locale.getDefault())), x, base, size, ax = 0.5f); continue }
        val d = start.plusDays(i - 7L)
        if (d.month != today.month) { canvas.drawCircle(x, y, 1.3f * density, paint(palette.line)); continue }
        if (d == today) canvas.drawCircle(x, y, min(cw, ch) * 0.47f, paint(accent))
        small("${d.dayOfMonth}", x, base, size, if (d == today) 0xFFFFFFFF.toInt() else palette.text, ax = 0.5f)
    }
    spoken = today.format(day("EEEEdMMMMyyyy"))
}

private suspend fun Face.weather() {
    val source = context.data.weather()
    val error = source.refresh()
    val wx = source.now() ?: return message("cloud", error ?: context.getString(R.string.wx_offline))
    val dp = density
    val g = min(h * 0.44f, 64 * dp)
    val top = if (h > 120 * dp && wide) h * 0.34f else h * 0.4f
    glyph(wx.glyph, w - pad - g, top - g / 2, g)
    big("${wx.temp}°", pad, top, w - 2.4f * pad - g, min(h * 0.36f, 60 * dp), ax = 0f)
    if (wide && h > 120 * dp) {
        val days = wx.days.filter { it.date >= LocalDate.now() }.take(5)
        days.forEachIndexed { i, d ->
            val x = pad + (w - 2 * pad) / days.size * (i + 0.5f)
            small(d.date.format(day("EEE")).cap(), x, h - pad - 38 * dp, 11.5f, ax = 0.5f)
            glyph(Weather(d.code), x - 9 * dp, h - pad - 34 * dp, 18 * dp)
            small("${d.max}° ${d.min}°", x, h - pad * 0.7f, 11.5f, palette.text, ax = 0.5f)
        }
    } else {
        val today = wx.days.firstOrNull()
        small(wx.place, pad, h - pad - 17 * dp, 12.5f, palette.text)
        small(context.getString(com.trew.dotlook.core.Weather.label(wx.code)) + today?.let { "  ${it.max}° ${it.min}°" }.orEmpty(), pad, h - pad, 12.5f)
    }
    spoken = "${wx.place}, ${wx.temp}°, " + context.getString(com.trew.dotlook.core.Weather.label(wx.code))
}

private fun Weather(code: Int) = com.trew.dotlook.core.Weather.glyph(code)

private fun Face.music() {
    if (!Permission.NOTIFICATION_ACCESS.granted(context)) return message("music", context.getString(R.string.wi_need_listener))
    val m = MediaHub.now(context)
    val dp = density
    val low = h > 100 * dp
    val g = min(h * 0.26f, 30 * dp)
    val y = if (low) h - pad - g else h / 2 - g / 2
    if (low) {
        val art = min(h * 0.42f, 60 * dp)
        // Album art as dots keeps the widget monochrome.
        val cells = 16
        if (m?.art != null) {
            val s = android.graphics.Bitmap.createScaledBitmap(if (m.art!!.config == android.graphics.Bitmap.Config.HARDWARE) m.art!!.copy(android.graphics.Bitmap.Config.ARGB_8888, false) else m.art!!, cells, cells, true)
            val p = art / cells
            for (j in 0 until cells) for (i in 0 until cells) {
                val v = kotlin.math.sqrt(android.graphics.Color.luminance(s.getPixel(i, j))).let { if (palette.dark) it else 1 - it }
                canvas.drawCircle(pad + (i + 0.5f) * p, pad + (j + 0.5f) * p, p / 2 * fill * (0.15f + 0.85f * v), paint(palette.text))
            }
        } else glyph("music", pad, pad, art, palette.dim)
        val x = pad + art + 14 * dp
        small(m?.title?.ifBlank { null } ?: context.getString(R.string.nothing_playing), x, pad + art * 0.42f, 16f, palette.text, maxW = w - x - pad, weight = 600)
        small(m?.artist.orEmpty(), x, pad + art * 0.42f + 20 * dp, 13f, maxW = w - x - pad)
    }
    listOf("previous", if (m?.playing == true) "pause" else "play", "next").forEachIndexed { i, icon ->
        glyph(icon, w / 3 * (i + 0.5f) - g / 2, y, g, if (i == 1) accent else palette.text)
    }
    spoken = m?.let { "${it.title}, ${it.artist}" } ?: context.getString(R.string.nothing_playing)
}

data class Contact(val name: String, val uri: String) {
    companion object {
        /** Stored as one contact per line: name, tab, address book link. */
        fun parse(text: String) = text.lines().mapNotNull { l -> l.split('\t').takeIf { it.size == 2 }?.let { Contact(it[0], it[1]) } }.take(4)
        fun join(list: List<Contact>) = list.joinToString("\n") { it.name.replace('\t', ' ') + "\t" + it.uri }
    }
}
