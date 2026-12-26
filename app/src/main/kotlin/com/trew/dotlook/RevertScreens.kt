package com.trew.dotlook

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.trew.dotlook.automation.Presets
import com.trew.dotlook.core.AppScope
import com.trew.dotlook.core.Category
import com.trew.dotlook.core.Feature
import com.trew.dotlook.core.rememberSettings
import com.trew.dotlook.core.settings
import com.trew.dotlook.design.*
import com.trew.dotlook.revert.Backup
import com.trew.dotlook.revert.Change
import com.trew.dotlook.revert.ManualStep
import com.trew.dotlook.revert.Outcome
import com.trew.dotlook.revert.Owner
import com.trew.dotlook.systemlook.Dark
import com.trew.dotlook.systemlook.SystemLook
import com.trew.dotlook.wallpapers.WallPrefs
import com.trew.dotlook.revert.Status
import kotlinx.coroutines.launch
import java.text.DateFormat
import java.util.Date
import com.trew.dotlook.core.R as Core

/** Human name of a journal target such as "setting:global:window_animation_scale". */
@Composable
internal fun Change.label(): String = when {
    target == "sound:1" -> stringResource(Core.string.t_ringtone)
    target == "sound:2" -> stringResource(Core.string.t_notification)
    target == "sound:4" -> stringResource(Core.string.t_alarm)
    target == "wallpaper:1" -> stringResource(Core.string.t_wall_home)
    target == "wallpaper:2" -> stringResource(Core.string.t_wall_lock)
    target == "night" -> stringResource(Core.string.o_dark_mode)
    target == "dnd" -> stringResource(Core.string.dnd)
    target == "ringer" -> stringResource(Core.string.t_sound)
    target.startsWith("volume:") -> stringResource(if (target == "volume:3") Core.string.media_volume else Core.string.t_volume)
    target == "radio:wifi" -> stringResource(Core.string.s_wifi)
    target == "radio:data" -> stringResource(Core.string.t_data)
    target == "radio:bluetooth" -> stringResource(Core.string.s_bluetooth)
    target.endsWith(":accelerometer_rotation") -> stringResource(Core.string.rotation)
    ":screen_brightness" in target -> stringResource(Core.string.brightness)
    ":accessibility_display_daltonizer" in target -> stringResource(Core.string.t_colour)
    target.endsWith("animation_scale") || target.endsWith("animator_duration_scale") -> stringResource(Core.string.o_animations) + ": " + target.substringAfterLast(':').substringBefore('_')
    else -> target.substringAfterLast(':').replace('_', ' ')
}

@Composable
private fun ChangeRow(c: Change, onClick: (() -> Unit)? = null) {
    val ok = c.status == Status.RESTORED
    val state = when (c.status) {
        Status.RESTORED -> stringResource(if (c.exact) Core.string.st_restored else Core.string.st_default)
        Status.FAILED -> stringResource(Core.string.st_failed) + ": " + c.note
        else -> stringResource(Core.string.st_changed, DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT).format(Date(c.time)))
    }
    DotRow(c.label(), if (onClick != null) Modifier.press(onClick = onClick) else Modifier, stringResource(c.owner.title) + ". " + state,
        if (ok) "check" else if (c.status == Status.FAILED) "sos" else "edit") {
        if (onClick != null) GlyphIcon("undo", size = 18.dp, color = Dot.look.dim)
    }
}

/**
 * What the last restore did, read from the journal. Restoring a wallpaper makes Android rebuild the screen,
 * so results kept only in memory would be lost.
 */
private fun List<Change>.resultsSince(time: Long): List<Change>? =
    if (time == 0L) null else filter { it.time >= time && (it.status == Status.RESTORED || it.status == Status.FAILED) }

private val Change.ok get() = status == Status.RESTORED

@Composable
fun RevertScreen(nav: Nav, deps: Deps) {
    val store = rememberSettings()
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val journal by deps.engine.journal.collectAsStateWithLifecycle(emptyList())
    val open = journal.filter { it.status != Status.RESTORED }
    var started by rememberSaveable { mutableLongStateOf(0L) }
    val results = journal.resultsSince(started)
    var busy by remember { mutableStateOf(false) }
    var sure by remember { mutableStateOf(false) }
    // AppScope: leaving the screen must not stop halfway.
    fun run(owners: Collection<Owner>, block: suspend () -> List<Outcome>) { busy = true; started = System.currentTimeMillis(); AppScope.launch { context.stopReapplying(owners); block(); busy = false } }

    DotScreen(stringResource(Core.string.revert), nav.back) {
        item { DotText(stringResource(Core.string.revert_intro), color = Dot.look.dim) }
        item {
            DotButton(stringResource(Core.string.revert_all), Modifier.fillMaxWidth(), "undo", danger = open.isNotEmpty(), enabled = open.isNotEmpty() && !busy) {
                sure = true
            }
        }
        results?.let { list ->
            item { SectionTitle(stringResource(Core.string.revert_result, list.count { it.ok }, list.count { !it.ok })) }
            list.forEach { o -> item(key = "r${o.id}") { ChangeRow(o) } }
            if (list.any { !it.ok }) item { DotText(stringResource(Core.string.revert_failed_help), color = Dot.look.dim) }
        }
        if (open.isNotEmpty()) {
            item { SectionTitle(stringResource(Core.string.revert_changed)) }
            Category.entries.filter { c -> open.any { it.owner.category == c } }.forEach { c ->
                item(key = c.name) { NavRow(stringResource(Core.string.revert_category, stringResource(c.title)), glyph = c.glyph) { run(Owner.entries.filter { it.category == c }) { deps.engine.revert(c) } } }
            }
            open.forEach { c -> item(key = "o${c.id}") { ChangeRow(c) { run(listOf(c.owner)) { deps.engine.revert(c.id) } } } }
        }
        manualSteps()
        item { SectionTitle(stringResource(Core.string.backup)) }
        item { DotText(stringResource(Core.string.backup_how), color = Dot.look.dim) }
        item {
            DotButton(stringResource(Core.string.backup_share), Modifier.fillMaxWidth(), "share", primary = false) {
                scope.launch {
                    deps.backup.onJournalChanged(deps.engine.open())
                    val uri = deps.backup.find(Backup.SCRIPT) ?: return@launch
                    context.openSafely(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain")
                        .putExtra(Intent.EXTRA_STREAM, uri).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION), null))
                }
            }
        }
        item { NavRow(stringResource(Core.string.uninstall), stringResource(Core.string.uninstall_sum), "trash") { nav.go("uninstall") } }
    }
    if (sure) ConfirmDialog(stringResource(Core.string.revert_all), stringResource(Core.string.revert_all_warn), stringResource(Core.string.revert_all), danger = true, onDismiss = { sure = false }) {
        sure = false
        run(Owner.entries) { Presets.forget(context); Feature.entries.forEach { store.set(it.switch, false) }; deps.engine.revertAll() }
    }
}

/** Schedules and switches would otherwise change the value again right after it was restored. */
internal suspend fun Context.stopReapplying(owners: Collection<Owner>) {
    if (Owner.MONOCHROME in owners) settings.set(Feature.MONOCHROME.switch, false)
    if (Owner.DARK_MODE in owners) SystemLook.dark(this, Dark.ORIGINAL)
    if (Owner.ANIMATIONS in owners) settings.set(SystemLook.SPEED, -1)
    if (Owner.WALLPAPER in owners) settings.set(WallPrefs.SCHEDULE, 0) // the worker checks this and does nothing
}

/** Steps Android only lets the owner do. Each one disappears when it is done. */
private fun androidx.compose.foundation.lazy.LazyListScope.manualSteps() = item(key = "manual") {
    val context = LocalContext.current
    val steps = onEachResume { c -> ManualStep.entries.filter { it.needed(c) } }
    if (steps.isNotEmpty()) Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        SectionTitle(stringResource(Core.string.manual_steps))
        steps.forEach { s -> NavRow(stringResource(s.title), stringResource(s.how), s.glyph) { context.openSafely(s.intent()) } }
    }
}

/** An uninstalled app cannot clean up, so this does everything first, checks it, and only then offers to uninstall. */
@Composable
fun UninstallScreen(nav: Nav, deps: Deps) {
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val store = rememberSettings()
    val journal by deps.engine.journal.collectAsStateWithLifecycle(emptyList())
    var started by rememberSaveable { mutableLongStateOf(0L) }
    val results = journal.resultsSince(started)
    val remaining = journal.count { it.status != Status.RESTORED }
    DotScreen(stringResource(Core.string.uninstall), nav.back) {
        item { DotText(stringResource(Core.string.uninstall_intro), color = Dot.look.dim) }
        item {
            DotButton(stringResource(Core.string.uninstall_step1), Modifier.fillMaxWidth(), "undo", primary = results == null) {
                val begin = System.currentTimeMillis()
                AppScope.launch {
                    context.stopReapplying(Owner.entries)
                    Presets.forget(context)
                    Feature.entries.forEach { store.set(it.switch, false) }
                    started = begin
                    deps.engine.revertAll()
                }
            }
        }
        results?.let { list ->
            item { SectionTitle(stringResource(Core.string.revert_result, list.count { it.ok }, list.count { !it.ok })) }
            list.forEach { o -> item(key = o.id) { ChangeRow(o) } }
            manualSteps()
            item {
                Spacer(Modifier.height(8.dp))
                DotText(stringResource(if (remaining == 0) Core.string.uninstall_ready else Core.string.uninstall_not_ready), style = Type.strong)
            }
            item {
                DotButton(stringResource(Core.string.uninstall_do), Modifier.fillMaxWidth(), "trash", danger = true) {
                    context.openSafely(Intent(Intent.ACTION_DELETE, Uri.fromParts("package", context.packageName, null)))
                }
            }
        }
    }
}
