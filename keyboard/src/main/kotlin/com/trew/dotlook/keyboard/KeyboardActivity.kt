package com.trew.dotlook.keyboard

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.provider.Settings
import android.view.inputmethod.InputMethodManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import com.trew.dotlook.core.asState
import com.trew.dotlook.design.openSafely
import com.trew.dotlook.core.rememberSettings
import com.trew.dotlook.design.*
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import com.trew.dotlook.core.R as Core

/** How to switch the keyboard on, how to leave it, and its options. */
class KeyboardActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent { DotTheme { KeyboardScreen(::finish) } }
    }
}

private fun Context.isMine(name: ComponentName?) = name == ComponentName(this, DotKeyboard::class.java)

@Composable
private fun KeyboardScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val manager = remember { context.getSystemService(InputMethodManager::class.java) }
    // The keyboard chooser is a system window over this page, so nothing tells the page about a new choice.
    val state by produceState(false to false) { while (true) { value = manager.enabledInputMethodList.any { context.isMine(it.component) } to context.isMine(manager.currentInputMethodInfo?.component); delay(500) } }
    val (enabled, chosen) = state
    var text by rememberSaveable { mutableStateOf("") }
    val es by KeyboardPrefs.SPANISH.asState(); val en by KeyboardPrefs.ENGLISH.asState(); val height by KeyboardPrefs.HEIGHT.asState()
    val store = rememberSettings(); val scope = rememberCoroutineScope()
    DotScreen(stringResource(Core.string.keyboard), onBack) {
        item { DotText(stringResource(Core.string.kb_about), color = Dot.look.dim) }
        item { NavRow(stringResource(Core.string.kb_step1), stringResource(if (enabled) Core.string.on else Core.string.kb_step1_sum), if (enabled) "check" else "keyboard", badge = !enabled) { context.openSafely(Intent(Settings.ACTION_INPUT_METHOD_SETTINGS)) } }
        item { NavRow(stringResource(Core.string.kb_step2), stringResource(if (chosen) Core.string.on else Core.string.kb_step2_sum), if (chosen) "check" else "keyboard", badge = enabled && !chosen) { manager.showInputMethodPicker() } }
        item { DotField(text, { text = it }, stringResource(Core.string.kb_try), singleLine = false) }
        item { DotText(stringResource(Core.string.kb_leave), style = Type.small, color = Dot.look.dim) }
        item { SectionTitle(stringResource(Core.string.options)) }
        // One language always stays on.
        item { SwitchRow("Español", es, enabled = en || !es) { scope.launch { store.set(KeyboardPrefs.SPANISH, it) } } }
        item { SwitchRow("English", en, enabled = es || !en) { scope.launch { store.set(KeyboardPrefs.ENGLISH, it) } } }
        item { PrefSwitch(stringResource(Core.string.kb_numbers), KeyboardPrefs.NUMBERS) }
        item { PrefSwitch(stringResource(Core.string.kb_caps), KeyboardPrefs.CAPS) }
        item { PrefSwitch(stringResource(Core.string.kb_period), KeyboardPrefs.PERIOD) }
        item { PrefSwitch(stringResource(Core.string.kb_dots), KeyboardPrefs.DOTS) }
        item { DotCard { DotText(stringResource(Core.string.kb_height), style = Type.strong); DotSegmented(listOf(44 to "S", 50 to "M", 58 to "L"), height) { scope.launch { store.set(KeyboardPrefs.HEIGHT, it) } } } }
        item { PrefChoice(stringResource(Core.string.kb_style), KeyboardPrefs.STYLE, listOf(0 to stringResource(Core.string.kb_filled), 1 to stringResource(Core.string.icon_outline), 2 to stringResource(Core.string.kb_flat), 3 to stringResource(Core.string.glass))) }
        item { PrefIntSlider(stringResource(Core.string.icon_round), KeyboardPrefs.ROUND, 0..26) { "$it dp" } }
        item { PrefSlider(stringResource(Core.string.gap), KeyboardPrefs.GAP, 0.4f..1.6f) }
        item { PrefSwitch(stringResource(Core.string.kb_accent), KeyboardPrefs.ACCENT) }
        item { DotText(stringResource(Core.string.kb_haptics), style = Type.small, color = Dot.look.dim) }
    }
}
