package com.trew.dotlook.systemlook

import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.trew.dotlook.core.Feature
import com.trew.dotlook.core.Permission
import com.trew.dotlook.core.ShellState
import com.trew.dotlook.core.asState
import com.trew.dotlook.core.dotCore
import com.trew.dotlook.design.*
import com.trew.dotlook.icons.AppSetRow
import kotlinx.coroutines.launch
import com.trew.dotlook.core.R as Core

@Composable
fun SystemLookScreen(openGuide: () -> Unit, onBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var asking by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val secure = onEachResume(asking) { Permission.SECURE_SETTINGS.granted(it) }
    val shell by context.dotCore.shell().state.collectAsState()
    fun act(block: suspend () -> Unit) { error = null; scope.launch { try { block() } catch (e: Exception) { error = e.message ?: e.javaClass.simpleName } } }

    DotScreen(stringResource(Core.string.cat_look), onBack) {
        item { FeatureRow(Feature.MONOCHROME) }
        item { AppSetRow(stringResource(Core.string.mono_except), SystemLook.MONO_EXCEPT, stringResource(Core.string.mono_except_sum), "eye") }
        error?.let { item { DotText(stringResource(Core.string.not_changed, it), color = Dot.look.accent) } }
        item {
            val speed by SystemLook.SPEED.asState()
            DotCard {
                DotText(stringResource(Core.string.o_animations), style = Type.strong)
                Spacer(Modifier.height(10.dp))
                DotSegmented(listOf(-1 to stringResource(Core.string.original), 0 to stringResource(Core.string.off), 50 to "0.5×", 75 to "0.75×", 150 to "1.5×"), speed) { v -> if (secure || v < 0) act { SystemLook.speed(context, v) } else asking = true }
            }
        }
        item {
            val dark by SystemLook.DARK.asState()
            DotCard {
                DotText(stringResource(Core.string.o_dark_mode), style = Type.strong)
                Spacer(Modifier.height(6.dp))
                DotText(stringResource(if (shell == ShellState.READY) Core.string.dark_note else Core.string.dark_needs), style = Type.small, color = Dot.look.dim)
                Spacer(Modifier.height(12.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(Dark.ORIGINAL to Core.string.original, Dark.LIGHT to Core.string.light, Dark.DARK to Core.string.dark, Dark.SUNSET to Core.string.sunset, Dark.TIMES to Core.string.times).forEach { (mode, name) ->
                        DotChip(stringResource(name), dark == mode.ordinal) { if (shell == ShellState.READY || mode == Dark.ORIGINAL) act { SystemLook.dark(context, mode) } else asking = true }
                    }
                }
            }
        }
        item {
            val dark by SystemLook.DARK.asState()
            if (dark == Dark.TIMES.ordinal) Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                PrefIntSlider(stringResource(Core.string.from), SystemLook.DARK_FROM, 0..23) { "$it:00" }
                PrefIntSlider(stringResource(Core.string.until), SystemLook.DARK_TO, 0..23) { "$it:00" }
                val from by SystemLook.DARK_FROM.asState(); val to by SystemLook.DARK_TO.asState()
                LaunchedEffect(from, to) { kotlinx.coroutines.delay(500); runCatching { SystemLook.schedule(context) } }
            }
        }
        item { NavRow(stringResource(Core.string.lock_guide), stringResource(Core.string.lock_guide_sum), "book", onClick = openGuide) }
    }
    if (asking) PermissionDialog(Permission.SECURE_SETTINGS) { asking = false; context.dotCore.shell().refresh() }
}

/** What only Samsung's own tools can do, with the exact place to go. */
@Composable
fun GoodLockScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    DotScreen(stringResource(Core.string.lock_guide), onBack) {
        item { DotText(stringResource(Core.string.gl_intro), color = Dot.look.dim) }
        item { DotButton(stringResource(Core.string.gl_open), Modifier.fillMaxWidth(), "store") {
            val app = context.packageManager.getLaunchIntentForPackage("com.samsung.android.goodlock")
            context.openSafely(app ?: android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse("samsungapps://ProductDetail/com.samsung.android.goodlock")))
        } }
        listOf(Triple("signal", Core.string.gl_quickstar, Core.string.gl_quickstar_how), Triple("lock", Core.string.gl_lockstar, Core.string.gl_lockstar_how), Triple("clock", Core.string.gl_clockface, Core.string.gl_clockface_how),
            Triple("palette", Core.string.gl_themepark, Core.string.gl_themepark_how), Triple("home", Core.string.gl_homeup, Core.string.gl_homeup_how), Triple("volume", Core.string.gl_soundassistant, Core.string.gl_soundassistant_how),
            Triple("arrow", Core.string.gl_navstar, Core.string.gl_navstar_how), Triple("palette", Core.string.gl_palette, Core.string.gl_palette_how), Triple("power", Core.string.gl_side, Core.string.gl_side_how)).forEach { (glyph, title, how) ->
            item(key = title) { DotRow(stringResource(title), summary = stringResource(how), glyph = glyph) }
        }
    }
}
