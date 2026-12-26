package com.trew.dotlook.companion

import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.media.RingtoneManager
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLocale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.trew.dotlook.core.*
import com.trew.dotlook.design.*
import kotlinx.coroutines.launch
import java.time.DayOfWeek
import java.time.Duration
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.format.TextStyle
import java.util.Locale
import com.trew.dotlook.core.R as Core

private val ZONES = pref("world_zones", "")

@Composable
fun ClockApp(start: String, onBack: () -> Unit) {
    var tab by rememberSaveable { mutableIntStateOf(listOf("alarms", "world", "timer", "stopwatch").indexOf(start).coerceAtLeast(0)) }
    val context = LocalContext.current
    var editing by remember { mutableStateOf<Alarm?>(null) }
    val laps = rememberSaveable { mutableStateOf(listOf<Long>()) }
    val alarms = Alarms.LIST.asState().value.let { remember(it) { Alarm.parse(it) } }
    DotScreen(stringResource(Core.string.wi_clock_app), onBack,
        actions = { if (tab == 0) DotIconButton("add", stringResource(Core.string.add)) { editing = Alarm(0, LocalTime.now().let { (it.hour * 60 + 60) % 1440 }) } },
        footer = { DotSegmented(listOf(Core.string.alarms, Core.string.world_short, Core.string.wi_timer, Core.string.wi_stopwatch).mapIndexed { i, s -> i to stringResource(s) }, tab) { tab = it } }) {
        when (tab) {
            0 -> alarmList(alarms) { editing = it }
            1 -> world()
            2 -> item { TimerPage() }
            else -> { item { Stopwatch(laps) }; lapList(laps.value) }
        }
    }
    editing?.let { AlarmEditor(it, { editing = null }) }
    LaunchedEffect(Unit) { context.getSystemService(NotificationManager::class.java).cancel(Alarms.TIMER_ID) }
}

private fun LazyListScope.alarmList(alarms: List<Alarm>, edit: (Alarm) -> Unit) {
    item { AlarmPermissions() }
    if (alarms.isEmpty()) item { DotEmpty("alarm", stringResource(Core.string.wi_no_alarm)) }
    alarms.sortedWith(compareBy({ it.reminder }, { it.minute })).forEach { a -> item(key = a.id) {
        val context = LocalContext.current; val scope = rememberCoroutineScope()
        val at = LocalTime.of(a.minute / 60, a.minute % 60); val time = at.format(context.timeFormat())
        DotCard(Modifier.press { edit(a) }) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    MatrixText(time, 34.dp, color = if (a.on) Dot.look.text else Dot.look.dim)
                    Spacer(Modifier.height(8.dp))
                    DotText(listOfNotNull(context.amPm(at).ifEmpty { null }, a.label.ifEmpty { null }, daysText(a), if (a.on) leftText(context, a) else null).joinToString(" · "), style = Type.small, color = Dot.look.dim)
                }
                if (a.reminder) DotIconButton("trash", stringResource(Core.string.delete)) { scope.launch { Alarms.delete(context, a.id) } }
                else Box(Modifier.press { scope.launch { Alarms.save(context, a.copy(on = !a.on)) } }.padding(8.dp)) { DotSwitch(a.on, Modifier.semanticsLabel("$time ${a.label}", a.on)) }
            }
        }
    } }
    item { PrefSwitch(stringResource(Core.string.alarm_gentle), Alarms.GENTLE, stringResource(Core.string.alarm_gentle_sum)) }
    item { DotText(stringResource(Core.string.alarm_reboot_note), style = Type.small, color = Dot.look.dim) }
}

/** Both are needed for the page to appear while the screen is off. */
@Composable
private fun AlarmPermissions() {
    var asking by remember { mutableStateOf<Permission?>(null) }
    val missing = onEachResume(asking) { c -> listOf(Permission.NOTIFICATIONS, Permission.EXACT_ALARM, Permission.FULL_SCREEN).filterNot { it.granted(c) } }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) { missing.forEach { p -> NavRow(stringResource(p.title), stringResource(p.why), p.glyph, badge = true) { asking = p } } }
    asking?.let { PermissionDialog(it) { asking = null } }
}

@Composable
private fun daysText(a: Alarm): String = when (a.days) {
    0 -> if (a.reminder) stringResource(Core.string.reminder) else stringResource(Core.string.once)
    127 -> stringResource(Core.string.every_day)
    31 -> stringResource(Core.string.weekdays)
    else -> DayOfWeek.entries.filter { a.days shr (it.value - 1) and 1 == 1 }.joinToString { it.getDisplayName(TextStyle.SHORT, Locale.getDefault()).cap() }
}

private fun leftText(c: Context, a: Alarm): String? = a.next(ZonedDateTime.now())?.let { t ->
    val m = Duration.ofMillis(t - System.currentTimeMillis()).toMinutes() + 1
    c.getString(Core.string.in_time, if (m >= 1440) "${m / 1440} d ${m % 1440 / 60} h" else if (m >= 60) "${m / 60} h ${m % 60} min" else "$m min")
}

/** Big time with one slider for the hour, one for the minute and buttons for single minutes. */
@Composable
fun TimeEditor(minute: Int, onChange: (Int) -> Unit) = Column(horizontalAlignment = Alignment.CenterHorizontally) {
    val context = LocalContext.current
    Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
        DotIconButton("remove", stringResource(Core.string.minute_less)) { onChange((minute + 1439) % 1440) }
        val time = LocalTime.of(minute / 60, minute % 60)
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            MatrixText(time.format(context.timeFormat()), 44.dp)
            context.amPm(time).ifEmpty { null }?.let { DotText(it, style = Type.strong, color = Dot.look.accent) }
        }
        DotIconButton("add", stringResource(Core.string.minute_more)) { onChange((minute + 1) % 1440) }
    }
    Spacer(Modifier.height(12.dp))
    DotSlider((minute / 60).toFloat(), { onChange(Math.round(it) * 60 + minute % 60) }, range = 0f..23f, label = stringResource(Core.string.hour), dots = 24)
    DotSlider((minute % 60).toFloat(), { onChange(minute / 60 * 60 + Math.round(it)) }, range = 0f..59f, label = stringResource(Core.string.minute), dots = 30)
}

@Composable
private fun AlarmEditor(start: Alarm, onDismiss: () -> Unit) = DotDialog(onDismiss, stringResource(if (start.reminder) Core.string.reminder else Core.string.alarm)) {
    val context = LocalContext.current
    var a by remember { mutableStateOf(start) }
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { r ->
        r.data?.let { d -> @Suppress("DEPRECATION") val uri = d.getParcelableExtra<Uri>(RingtoneManager.EXTRA_RINGTONE_PICKED_URI); a = a.copy(sound = uri?.toString().orEmpty()) }
    }
    TimeEditor(a.minute) { a = a.copy(minute = it) }
    if (!a.reminder) Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(6.dp)) {
        DayOfWeek.entries.forEach { d ->
            val on = a.days shr (d.value - 1) and 1 == 1
            val locale = LocalLocale.current.platformLocale
            DayDot(d.getDisplayName(TextStyle.NARROW, locale), d.getDisplayName(TextStyle.FULL, locale), on) { a = a.copy(days = a.days xor (1 shl (d.value - 1))) }
        }
    }
    DotField(a.label, { a = a.copy(label = it.take(60)) }, stringResource(Core.string.name))
    if (!a.reminder) {
        val sound = remember(a.sound) { if (a.sound.isEmpty()) null else runCatching { RingtoneManager.getRingtone(context, Uri.parse(a.sound))?.getTitle(context) }.getOrNull() }
        NavRow(stringResource(Core.string.t_alarm), sound ?: stringResource(Core.string.phone_default), "music") {
            runCatching { pick.launch(Intent(RingtoneManager.ACTION_RINGTONE_PICKER).putExtra(RingtoneManager.EXTRA_RINGTONE_TYPE, RingtoneManager.TYPE_ALARM)
                .putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_SILENT, false).putExtra(RingtoneManager.EXTRA_RINGTONE_EXISTING_URI, a.sound.ifEmpty { null }?.let(Uri::parse))) }
        }
        SwitchRow(stringResource(Core.string.t_vibrate), a.vibrate) { a = a.copy(vibrate = it) }
        SliderCard(stringResource(Core.string.snooze), a.snooze.toFloat(), 1f..30f, { "${Math.round(it)} min" }) { a = a.copy(snooze = Math.round(it)) }
    }
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        if (a.id != 0) DotButton(stringResource(Core.string.delete), Modifier.weight(1f), primary = false) { AppScope.launch { Alarms.delete(context, a.id) }; onDismiss() }
        DotButton(stringResource(Core.string.save), Modifier.weight(1f)) {
            AppScope.launch {
                val at = if (a.reminder) a.copy(days = 0).let { r -> r.copy(reminder = false).aimed(ZonedDateTime.now()).copy(reminder = true) } else a
                Alarms.save(context, at.copy(id = if (a.id == 0) Alarms.newId(context) else a.id, on = true))
            }
            onDismiss()
        }
    }
}

private fun LazyListScope.world() {
    item {
        val now by rememberTicks(1_000) { LocalDateTime.now() }
        val context = LocalContext.current
        DotCard { DotText(stringResource(Core.string.here), color = Dot.look.dim, style = Type.small); Spacer(Modifier.height(8.dp)); MatrixText(now.format(context.timeFormat()), 54.dp); Spacer(Modifier.height(8.dp)); DotText(now.format(day("EEEEdMMMM")).cap()) }
    }
    item {
        val store = rememberSettings(); val zones = ZONES.asState().value.split(',').filter { it.isNotEmpty() }
        val now by rememberTicks(1_000) { ZonedDateTime.now() }
        val context = LocalContext.current
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            zones.forEach { z ->
                val there = runCatching { now.withZoneSameInstant(ZoneId.of(z)) }.getOrNull() ?: return@forEach
                val diff = (there.offset.totalSeconds - now.offset.totalSeconds) / 60
                val sign = if (diff < 0) "−" else "+"
                DotRow(z.substringAfterLast('/').replace('_', ' '), summary = there.format(day("EEE")).cap() + " · $sign${Math.abs(diff) / 60}" + (if (diff % 60 != 0) ":%02d".format(Math.abs(diff) % 60) else "") + " h") {
                    MatrixText(there.format(context.timeFormat()), 24.dp); Spacer(Modifier.width(6.dp))
                    DotIconButton("close", stringResource(Core.string.remove), size = 44.dp) { store.put(ZONES, (zones - z).joinToString(",")) }
                }
            }
            ZoneSearch { z -> store.put(ZONES, (zones + z).distinct().joinToString(",")) }
        }
    }
}

@Composable
private fun TimerPage() {
    val context = LocalContext.current; val scope = rememberCoroutineScope(); val store = rememberSettings()
    val length by Timers.TIMER_LENGTH.asState(); val end by Timers.TIMER_END.asState(); val paused by Timers.TIMER_LEFT.asState()
    val running = end != "0"; val started = running || paused != "0"
    val left by rememberTicks(200, running) { Timers.timerLeft(store) }
    val shown = if (started) (if (running) left else paused.toLongOrNull() ?: 0) else length * 1000L
    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(16.dp)) {
        // Rounded up, so the last second shows 1 and not 0.
        DotRing(if (started) shown / (length * 1000f).coerceAtLeast(1f) else 1f, Modifier.widthIn(max = 340.dp).fillMaxWidth().aspectRatio(1f), 60, Dot.look.accent) { MatrixText((shown + if (running) 999 else 0).asClock(), 46.dp) }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            if (started) DotButton(stringResource(Core.string.reset), Modifier.weight(1f), "refresh", primary = false) { scope.launch { Timers.resetTimer(context) } }
            DotButton(stringResource(if (running) Core.string.pause else Core.string.start), Modifier.weight(1f), if (running) "pause" else "play") { scope.launch { if (running) Timers.pauseTimer(context) else Timers.startTimer(context) } }
        }
        if (!started) {
            FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) { listOf(1, 3, 5, 10, 15, 30, 60).forEach { m -> DotChip("$m min", length == m * 60) { store.put(Timers.TIMER_LENGTH, m * 60) } } }
            SliderCard(stringResource(Core.string.minutes), (length / 60).toFloat(), 0f..120f, { "${it.toInt()} min" }) { store.put(Timers.TIMER_LENGTH, (Math.round(it) * 60 + length % 60).coerceAtLeast(5)) }
            SliderCard(stringResource(Core.string.seconds), (length % 60).toFloat(), 0f..55f, { "${it.toInt()} s" }) { store.put(Timers.TIMER_LENGTH, (length / 60 * 60 + Math.round(it / 5) * 5).coerceAtLeast(5)) }
        }
    }
}

@Composable
private fun Stopwatch(laps: MutableState<List<Long>>) {
    val context = LocalContext.current; val scope = rememberCoroutineScope(); val store = rememberSettings()
    val since by Timers.WATCH_START.asState(); val saved by Timers.WATCH_SAVED.asState()
    val running = since != "0"
    val time by rememberTicks(40, running) { Timers.watchTime(store) }
    val shown = if (running) time else saved.toLongOrNull() ?: 0
    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(16.dp)) {
        DotRing(shown % 60_000 / 60_000f, Modifier.widthIn(max = 340.dp).fillMaxWidth().aspectRatio(1f), 60, Dot.look.accent) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) { MatrixText(shown.asClock(), 46.dp); Spacer(Modifier.height(12.dp)); MatrixText("%02d".format(shown % 1000 / 10), 22.dp, color = Dot.look.dim) }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            if (running) DotButton(stringResource(Core.string.lap), Modifier.weight(1f), "add", primary = false) { laps.value += Timers.watchTime(store) }
            else if (shown > 0) DotButton(stringResource(Core.string.reset), Modifier.weight(1f), "refresh", primary = false) { laps.value = emptyList(); scope.launch { Timers.resetWatch(context) } }
            DotButton(stringResource(if (running) Core.string.pause else Core.string.start), Modifier.weight(1f), if (running) "pause" else "play") { scope.launch { Timers.toggleWatch(context) } }
        }
    }
}

private fun LazyListScope.lapList(laps: List<Long>) = laps.indices.reversed().forEach { i -> item(key = "lap$i") {
    fun Long.text() = asClock() + ".%02d".format(this % 1000 / 10)
    DotRow(stringResource(Core.string.lap) + " ${i + 1}", summary = laps[i].text()) { DotText("+" + (laps[i] - (laps.getOrNull(i - 1) ?: 0)).text(), style = Type.strong) }
} }
