package com.trew.dotlook.companion

import android.content.Intent
import android.provider.MediaStore
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import com.trew.dotlook.core.*
import com.trew.dotlook.core.Note
import com.trew.dotlook.design.*
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import com.trew.dotlook.core.R as Core

/** One field for a thought, and one tap for what it should become. */
@Composable
fun CaptureApp(onBack: () -> Unit) {
    val context = LocalContext.current; val scope = rememberCoroutineScope()
    var text by rememberSaveable { mutableStateOf("") }
    var message by remember { mutableStateOf<String?>(null) }
    var remind by remember { mutableStateOf(false) }
    val clean = text.trim(); val saved = stringResource(Core.string.setup_saved)
    val dao = remember { context.data.notes() }
    LaunchedEffect(message) { if (message != null) { delay(2_500); message = null } }
    val service = onEachResume { Permission.ACCESSIBILITY.granted(it) }
    DotScreen(stringResource(Core.string.a_capture), onBack) {
        item { DotField(text, { text = it }, stringResource(Core.string.capture_hint), Modifier.heightIn(min = 120.dp), singleLine = false, keyboard = KeyboardOptions(KeyboardCapitalization.Sentences)) }
        item { Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            DotButton(stringResource(Core.string.note), Modifier.weight(1f), "note", enabled = clean.isNotEmpty()) { change(context) { dao.save(Note(text = clean, time = System.currentTimeMillis())) }; text = ""; message = saved }
            DotButton(stringResource(Core.string.task), Modifier.weight(1f), "todo", enabled = clean.isNotEmpty()) { change(context) { clean.lines().filter { it.isNotBlank() }.forEach { dao.save(Todo(text = it.trim(), time = System.currentTimeMillis())) } }; text = ""; message = saved }
        } }
        item { DotButton(stringResource(Core.string.reminder), Modifier.fillMaxWidth(), "bell", primary = false, enabled = clean.isNotEmpty()) { remind = true } }
        message?.let { item { DotText(it, color = Dot.look.accent) } }
        item { NavRow(stringResource(Core.string.t_recorder), glyph = "mic") { context.startActivity(Act.companion(context, "recorder")) } }
        item { NavRow(stringResource(Core.string.camera), glyph = "camera") { context.openSafely(Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA)) } }
        if (service) item { NavRow(stringResource(Core.string.a_screenshot), stringResource(Core.string.capture_shot), "screenshot") { onBack(); AppScope.launch { delay(600); Act.SCREENSHOT.run(context.applicationContext) } } }
        item { NavRow(stringResource(Core.string.wi_notes), glyph = "note") { context.startActivity(Act.companion(context, "notes")) } }
    }
    if (remind) DotDialog({ remind = false }, stringResource(Core.string.reminder)) {
        var asking by remember { mutableStateOf(false) }
        var minute by remember { mutableIntStateOf(LocalDateTime.now().plusHours(1).let { it.hour * 60 + it.minute }) }
        val allowed = onEachResume(asking) { Permission.NOTIFICATIONS.granted(it) }
        fun at(time: LocalDateTime) = scope.launch {
            Alarms.save(context, Alarm(Alarms.newId(context), time.hour * 60 + time.minute, label = clean, reminder = true, at = time.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()))
            remind = false; text = ""; message = saved
        }
        if (!allowed) NavRow(stringResource(Permission.NOTIFICATIONS.title), stringResource(Permission.NOTIFICATIONS.why), "bell", badge = true) { asking = true }
        val now = LocalDateTime.now()
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            DotChip("10 min", false) { at(now.plusMinutes(10)) }; DotChip("1 h", false) { at(now.plusHours(1)) }
            if (now.hour < 19) DotChip(stringResource(Core.string.tonight, LocalTime.of(20, 0).format(context.timeFormat())), false) { at(LocalDate.now().atTime(20, 0)) }
            DotChip(stringResource(Core.string.tomorrow_9, LocalTime.of(9, 0).run { "${format(context.timeFormat())} ${context.amPm(this)}".trim() }), false) { at(LocalDate.now().plusDays(1).atTime(9, 0)) }
        }
        TimeEditor(minute) { minute = it }
        DotButton(stringResource(Core.string.save), Modifier.fillMaxWidth(), "check") { val t = LocalDate.now().atTime(minute / 60, minute % 60); at(if (t > LocalDateTime.now()) t else t.plusDays(1)) }
        if (asking) PermissionDialog(Permission.NOTIFICATIONS) { asking = false }
    }
}
