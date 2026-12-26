package com.trew.dotlook

import android.app.WallpaperManager
import android.content.Context
import android.graphics.Canvas
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.core.graphics.createBitmap
import com.trew.dotlook.automation.Preset
import com.trew.dotlook.automation.Presets
import com.trew.dotlook.core.*
import com.trew.dotlook.design.*
import com.trew.dotlook.sounds.DotSound
import com.trew.dotlook.sounds.sounds
import com.trew.dotlook.wallpapers.OriginalDialog
import com.trew.dotlook.wallpapers.Pattern
import com.trew.dotlook.wallpapers.WallPrefs
import com.trew.dotlook.wallpapers.wallpapers
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.withResumed
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import com.trew.dotlook.core.R as Core

private const val WALLPAPER = "WALLPAPER"
private const val SOUNDS = "SOUNDS"
private const val BOTH = WallpaperManager.FLAG_SYSTEM or WallpaperManager.FLAG_LOCK

/** Changes the whole phone in one go. Every change is listed first and can be left out. */
object Transform {
    /** What the "Full" mode switches on: the same list, so both do the same. */
    val FEATURES = Preset.BUILT_IN.first().let { full -> Feature.entries.filter { full.values[it.switch.name] == "b:true" } }

    /** Error text per part, null for success. Kept outside the screen: a new wallpaper makes Android rebuild it. */
    val results = MutableStateFlow<Map<String, String?>?>(null)
    val busy = MutableStateFlow(false)

    fun permissions(parts: Set<String>): List<Permission> {
        val features = FEATURES.filter { it.name in parts }
        return (features.flatMap { it.needs } +
            listOfNotNull(Permission.MODIFY_SETTINGS.takeIf { SOUNDS in parts }) +
            // The emergency exit is a notification, and One UI puts apps to sleep that are not exempt.
            if (features.any { it.overlay }) listOf(Permission.NOTIFICATIONS, Permission.BATTERY) else emptyList()).distinct()
    }

    fun start(c: Context, parts: Set<String>, palette: Palette, dot: Float, size: Pair<Int, Int>) {
        if (busy.value) return
        busy.value = true
        AppScope.launch {
            val done = LinkedHashMap<String, String?>()
            suspend fun part(name: String, block: suspend () -> Unit) { if (name in parts) done[name] = runCatching { block() }.exceptionOrNull()?.let { it.message ?: it.javaClass.simpleName } }
            // Through the "Full" mode, so "Go back to before" on the modes page undoes it as well.
            val chosen = FEATURES.filter { it.name in parts }
            if (chosen.isNotEmpty()) Presets.apply(c, Preset.BUILT_IN.first().copy(values = chosen.associate { it.switch.name to "b:true" }))
            chosen.forEach { done[it.name] = null }
            part(SOUNDS) { listOf(DotSound.RELAY, DotSound.PIP, DotSound.DAWN).forEach { c.sounds.assign(it) } }
            part(WALLPAPER) {
                val picture = withContext(Dispatchers.Default) { createBitmap(size.first, size.second).also { Pattern.SPHERE.paint(Canvas(it), size.first, size.second, palette, dot, c.settings.now(WallPrefs.SEED)) } }
                c.wallpapers.apply(picture, BOTH)
            }
            results.value = done; busy.value = false
        }
    }
}

@Composable
fun TransformScreen(nav: Nav) {
    val context = LocalContext.current; val scope = rememberCoroutineScope(); val lifecycle = LocalLifecycleOwner.current.lifecycle
    val results by Transform.results.collectAsState(); val busy by Transform.busy.collectAsState()
    var left by rememberSaveable { mutableStateOf("") } // parts the owner unticked
    val parts = remember(left) { (listOf(WALLPAPER, SOUNDS) + Transform.FEATURES.map { it.name }).filterNot { it in left.split(',') }.toSet() }
    var queue by remember { mutableStateOf<List<Permission>?>(null) }
    var original by remember { mutableStateOf(false) }
    val look = Dot.look; val metrics = LocalResources.current.displayMetrics
    val size = minOf(metrics.widthPixels, metrics.heightPixels) to maxOf(metrics.widthPixels, metrics.heightPixels)

    fun apply() = Transform.start(context.applicationContext, parts, look.palette, look.dot, size)
    fun next(open: List<Permission>) {
        queue = null
        scope.launch {
            // Most permissions open a settings page. Go on only when the owner is back from there.
            delay(300); lifecycle.withResumed { }
            if (open.isNotEmpty()) { queue = open; return@launch }
            val settled = WALLPAPER !in parts || listOf(WallpaperManager.FLAG_SYSTEM, WallpaperManager.FLAG_LOCK).all { context.wallpapers.hasOriginal(it) || context.wallpapers.isJournaled(it) }
            if (settled) apply() else original = true
        }
    }

    val done = results
    if (done != null) return DotScreen(stringResource(Core.string.transform), { Transform.results.value = null; nav.back() }) {
        item { DotText(stringResource(Core.string.tr_done), style = Type.title) }
        done.forEach { (name, error) -> item(key = name) {
            val feature = Transform.FEATURES.find { it.name == name }
            if (feature != null) FeatureRow(feature) // says by itself when a permission is missing, and asks for it
            else DotRow(partTitle(name), summary = error?.let { stringResource(Core.string.st_failed) + ": " + it } ?: stringResource(Core.string.done), glyph = if (error == null) "check" else "sos")
        } }
        item { DotText(stringResource(Core.string.tr_undo_how), color = look.dim) }
        item { DotButton(stringResource(Core.string.done), Modifier.fillMaxWidth(), "check") { Transform.results.value = null; nav.home() } }
        item { DotButton(stringResource(Core.string.revert), Modifier.fillMaxWidth(), "undo", primary = false) { Transform.results.value = null; nav.go("revert") } }
    }

    @Composable fun Part(name: String, glyph: String, summary: String) = SwitchRow(partTitle(name), name in parts, summary, glyph) { on -> left = if (on) left.split(',').filter { it != name }.joinToString(",") else "$left,$name" }
    DotScreen(stringResource(Core.string.transform), nav.back) {
        item { DotText(stringResource(Core.string.tr_intro), color = look.dim) }
        item { BeforeAfter() }
        item { SectionTitle(stringResource(Core.string.tr_changed)) }
        item { DotText(stringResource(Core.string.tr_changed_sum), style = Type.small, color = look.dim) }
        item { Part(WALLPAPER, "wallpaper", stringResource(Core.string.tr_wall)) }
        item { Part(SOUNDS, "music", stringResource(Core.string.tr_sounds)) }
        item { SectionTitle(stringResource(Core.string.tr_drawn)) }
        item { DotText(stringResource(Core.string.tr_drawn_sum), style = Type.small, color = look.dim) }
        Transform.FEATURES.forEach { f -> item(key = f.name) { Part(f.name, f.glyph, stringResource(f.summary)) } }
        item { SectionTitle(stringResource(Core.string.tr_never)) }
        item { DotText(stringResource(Core.string.tr_never_sum), color = look.dim) }
        item { DotButton(stringResource(if (busy) Core.string.tr_busy else Core.string.tr_go), Modifier.fillMaxWidth(), "sparkle", enabled = parts.isNotEmpty() && !busy) { next(Transform.permissions(parts).filterNot { it.granted(context) }) } }
    }
    // One permission after the other. Saying no only skips the parts that need it.
    queue?.firstOrNull()?.let { p -> key(p) { PermissionDialog(p) { next(queue.orEmpty().drop(1).filterNot { it.granted(context) }) } } }
    if (original) OriginalDialog(context.wallpapers, BOTH, onDismiss = { original = false }) { original = false; apply() }
}

@Composable
private fun partTitle(name: String) = stringResource(when (name) { WALLPAPER -> Core.string.tr_wall_title; SOUNDS -> Core.string.tr_sounds_title; else -> Feature.valueOf(name).title })
