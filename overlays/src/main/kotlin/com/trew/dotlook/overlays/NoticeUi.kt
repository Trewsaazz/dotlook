package com.trew.dotlook.overlays

import android.content.Intent
import android.provider.Settings
import android.text.format.DateUtils
import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import com.trew.dotlook.design.*
import com.trew.dotlook.icons.AppIcon
import kotlinx.coroutines.launch
import kotlin.math.abs
import com.trew.dotlook.core.R as Core

/** Notifications grouped by app, newest group first. */
fun LazyListScope.notices(panel: Panel, showHistory: Boolean) {
    item(key = "noticeHead") {
        val all by NoticeHub.current.collectAsState()
        val context = LocalContext.current
        if (!NoticeHub.connected) NavRow(stringResource(Core.string.p_listener), stringResource(Core.string.p_listener_why), "bell") { panel.leave { context.openSafely(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)) } }
        else Row(Modifier.fillMaxWidth().padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            DotText(stringResource(if (all.isEmpty()) Core.string.no_notifications else Core.string.notifications), Modifier.weight(1f), Type.strong, Dot.look.dim)
            if (all.any { it.clearable }) DotChip(stringResource(Core.string.clear_all), false) { NoticeHub.clearAll() }
        }
    }
    item(key = "noticeList") {
        val all by NoticeHub.current.collectAsState()
        val groups = all.groupBy { it.pkg }.values.map { g -> g.sortedByDescending { it.time } }.sortedWith(compareBy({ it[0].importance < 3 }, { -it[0].time }))
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) { groups.forEach { g -> key(g[0].pkg) { NoticeGroup(panel, g) } } }
    }
    if (showHistory) item(key = "history") {
        val old by NoticeHub.history.collectAsState()
        var open by remember { mutableStateOf(false) }
        if (old.isNotEmpty()) Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            NavRow(stringResource(Core.string.history), stringResource(Core.string.history_sum), "clock") { open = !open }
            if (open) old.forEach { n -> Row(Modifier.fillMaxWidth().clip(Dot.look.shape(0.8f)).background(Dot.look.surface.copy(alpha = 0.6f)).padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                AppIcon(n.pkg, 24.dp); Spacer(Modifier.width(10.dp))
                Column { DotText(n.title.ifBlank { n.app }, style = Type.small, maxLines = 1); DotText(n.text, style = Type.small, color = Dot.look.dim, maxLines = 2) }
            } }
        }
    }
}

@Composable
private fun NoticeGroup(panel: Panel, list: List<Notice>) {
    var open by remember { mutableStateOf(false) }
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        (if (open) list else list.take(1)).forEach { n -> key(n.key) { NoticeCard(n) { panel.leave { NoticeHub.open(it, n) } } } }
        if (list.size > 1) DotChip(if (open) stringResource(Core.string.show_less) else stringResource(Core.string.n_more, list.size - 1), false, glyph = if (open) "up" else "down") { open = !open }
    }
}

/** One notification: tap opens it, a sideways swipe dismisses it, its own buttons and reply field work. */
@Composable
fun NoticeCard(n: Notice, onOpen: (android.content.Context) -> Unit) {
    val look = Dot.look
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val x = remember { Animatable(0f) }
    var details by remember { mutableStateOf(false) }
    var replying by remember { mutableStateOf<android.app.Notification.Action?>(null) }
    val dismissLabel = stringResource(Core.string.dismiss)
    fun gone() { NoticeHub.dismiss(n) }
    Column(
        Modifier.fillMaxWidth().graphicsLayer { translationX = x.value; alpha = 1 - (abs(x.value) / size.width).coerceIn(0f, 0.9f) }
            .draggable(rememberDraggableState { d -> if (n.clearable) scope.launch { x.snapTo(x.value + d) } }, Orientation.Horizontal, onDragStopped = { v ->
                if (abs(x.value) > 260 || abs(v) > 2200 && abs(x.value) > 60) { x.animateTo(if (x.value > 0) 1400f else -1400f, look.move(140)); gone() } else x.animateTo(0f, look.move())
            })
            .press { onOpen(context) }
            .semantics { if (n.clearable) customActions = listOf(CustomAccessibilityAction(dismissLabel) { gone(); true }) }
            .clip(look.shape()).background(look.surface).padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            AppIcon(n.pkg, 22.dp); Spacer(Modifier.width(8.dp))
            DotText(n.app + "  " + (if (System.currentTimeMillis() - n.time < 60_000) stringResource(Core.string.just_now) else DateUtils.getRelativeTimeSpanString(n.time, System.currentTimeMillis(), DateUtils.MINUTE_IN_MILLIS, DateUtils.FORMAT_ABBREV_RELATIVE)), Modifier.weight(1f), Type.small, look.dim, 1)
            DotIconButton(if (details) "up" else "down", stringResource(Core.string.options), size = 32.dp) { details = !details }
        }
        if (n.title.isNotBlank()) DotText(n.title, style = Type.strong, maxLines = if (details) 4 else 1)
        if (n.text.isNotBlank()) DotText(n.text, style = Type.small, color = look.text.copy(alpha = 0.8f), maxLines = if (details) 12 else 2)
        n.progress?.let { DotMeter(it, Modifier.padding(vertical = 4.dp)) }
        val row = replying
        if (row != null) {
            var text by remember { mutableStateOf("") }
            fun send() { if (text.isNotBlank() && NoticeHub.reply(context, row, text)) replying = null }
            DotField(text, { text = it }, row.title?.toString().orEmpty(), keyboard = KeyboardOptions(imeAction = ImeAction.Send), actions = KeyboardActions(onSend = { send() })) {
                DotIconButton("send", stringResource(Core.string.send), active = true, size = 38.dp) { send() }
            }
        } else if (n.actions.isNotEmpty()) Row(Modifier.horizontalScroll(rememberScrollState()).padding(top = 4.dp), Arrangement.spacedBy(8.dp)) {
            n.actions.forEach { a -> DotChip(a.title?.toString().orEmpty(), false) {
                if (a.remoteInputs?.any { it.allowFreeFormInput } == true) replying = a else a.actionIntent?.let { NoticeHub.send(context, it) }
            } }
        }
        if (details) Row(Modifier.horizontalScroll(rememberScrollState()).padding(top = 4.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
            if (n.clearable) listOf(15, 60, 240).forEach { m -> DotChip(if (m < 60) stringResource(Core.string.n_min, m) else stringResource(Core.string.n_hours, m / 60), false, glyph = "clock") { NoticeHub.snooze(n, m) } }
            DotChip(stringResource(Core.string.settings), false, glyph = "settings") { context.openSafely(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, n.pkg)) }
        }
    }
}
