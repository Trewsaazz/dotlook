package com.trew.dotlook.keyboard

import android.inputmethodservice.InputMethodService
import android.os.SystemClock
import android.text.InputType
import android.view.KeyEvent
import android.view.View
import android.view.WindowInsetsController
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.ComposeView
import com.trew.dotlook.core.AppScope
import com.trew.dotlook.core.settings
import com.trew.dotlook.design.ComposeOwner
import com.trew.dotlook.design.DotTheme
import kotlinx.coroutines.launch

/**
 * Types what is pressed and nothing else: no word list, no history, no log and no network.
 * The only text ever read back is the two characters before the cursor, to turn a double space into a full stop.
 */
class DotKeyboard : InputMethodService() {
    private val owner = ComposeOwner()
    var page by mutableStateOf(Page.LETTERS); private set
    var shift by mutableStateOf(Shift.OFF); private set
    var enter by mutableStateOf("enter"); private set
    var corner by mutableStateOf(","); private set
    private var secret = false
    private var ownShift = false // the owner pressed shift, so automatic capitals wait for the next letter
    private var shiftAt = 0L
    private var spaceAt = 0L

    override fun onCreateInputView(): View {
        // Compose looks for these owners at the top of the window. An activity sets them itself, a service does not.
        window.window?.decorView?.let(owner::attach)
        owner.resume()
        return ComposeView(this).apply { setContent { DotTheme { KeyboardUi(this@DotKeyboard) } } }
    }

    override fun onDestroy() { owner.destroy(); super.onDestroy() }

    /** The large text box Android shows in landscape would hide the app. */
    override fun onEvaluateFullscreenMode() = false

    override fun onStartInputView(info: EditorInfo, restarting: Boolean) {
        super.onStartInputView(info, restarting)
        val kind = info.inputType and InputType.TYPE_MASK_CLASS; val variation = info.inputType and InputType.TYPE_MASK_VARIATION
        val text = kind == InputType.TYPE_CLASS_TEXT
        secret = text && variation in SECRET || kind == InputType.TYPE_CLASS_NUMBER && variation == InputType.TYPE_NUMBER_VARIATION_PASSWORD
        if (!restarting || kind != InputType.TYPE_CLASS_TEXT) page = if (kind == InputType.TYPE_CLASS_NUMBER || kind == InputType.TYPE_CLASS_PHONE || kind == InputType.TYPE_CLASS_DATETIME) Page.NUMBERS else Page.LETTERS
        corner = when {
            text && (variation == InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS || variation == InputType.TYPE_TEXT_VARIATION_WEB_EMAIL_ADDRESS) -> "@"
            text && variation == InputType.TYPE_TEXT_VARIATION_URI -> "/"
            else -> ","
        }
        enter = when (action(info)) {
            EditorInfo.IME_ACTION_SEARCH -> "search"; EditorInfo.IME_ACTION_SEND -> "send"; EditorInfo.IME_ACTION_DONE -> "check"
            EditorInfo.IME_ACTION_GO, EditorInfo.IME_ACTION_NEXT -> "forward"; else -> "enter"
        }
        if (!restarting) { shift = Shift.OFF; ownShift = false }
        capitals()
    }

    override fun onUpdateSelection(oldStart: Int, oldEnd: Int, start: Int, end: Int, from: Int, to: Int) {
        super.onUpdateSelection(oldStart, oldEnd, start, end, from, to)
        capitals()
    }

    private fun action(info: EditorInfo) = if (info.imeOptions and EditorInfo.IME_FLAG_NO_ENTER_ACTION != 0) EditorInfo.IME_ACTION_NONE else info.imeOptions and EditorInfo.IME_MASK_ACTION

    private fun capitals() {
        if (shift == Shift.LOCK || ownShift) return
        val type = currentInputEditorInfo?.inputType ?: 0
        val wanted = !secret && settings.now(KeyboardPrefs.CAPS) && type and InputType.TYPE_MASK_CLASS == InputType.TYPE_CLASS_TEXT && (currentInputConnection?.getCursorCapsMode(type) ?: 0) != 0
        shift = if (wanted) Shift.ONCE else Shift.OFF
    }

    fun type(text: String) {
        currentInputConnection?.commitText(text, 1)
        spaceAt = 0; ownShift = false
        if (shift == Shift.ONCE) shift = Shift.OFF
    }

    fun press(act: Act) {
        when (act) {
            Act.SHIFT -> { val now = SystemClock.uptimeMillis(); shift = Keys.tapShift(shift, now - shiftAt < 400); shiftAt = now; ownShift = true }
            Act.DELETE -> sendDownUpKeyEvents(KeyEvent.KEYCODE_DEL) // the app deletes, so a selection or a joined emoji goes as a whole
            Act.LETTERS -> { page = Page.LETTERS; capitals() }
            Act.SYMBOLS -> page = Page.SYMBOLS
            Act.MORE -> page = Page.MORE
            Act.EMOJI -> page = if (page == Page.EMOJI) Page.LETTERS else Page.EMOJI
            Act.LANGUAGE -> settings.let { s -> AppScope.launch { s.set(KeyboardPrefs.NOW, if (s.now(KeyboardPrefs.NOW) == "es") "en" else "es") } }
            Act.SPACE -> space()
            Act.ENTER -> currentInputEditorInfo?.let { info ->
                // Fields with an action (search, send, next) get it; the others get a new line.
                when (action(info)) { EditorInfo.IME_ACTION_NONE, EditorInfo.IME_ACTION_UNSPECIFIED -> sendKeyChar('\n'); else -> currentInputConnection?.performEditorAction(action(info)) }
            }
        }
    }

    private fun space() {
        val now = SystemClock.uptimeMillis(); val ic = currentInputConnection ?: return
        if (!secret && now - spaceAt < 700 && settings.now(KeyboardPrefs.PERIOD) && Keys.endsSentence(ic.getTextBeforeCursor(2, 0))) {
            ic.beginBatchEdit(); ic.deleteSurroundingText(1, 0); ic.commitText(". ", 1); ic.endBatchEdit(); spaceAt = 0
        } else { ic.commitText(" ", 1); spaceAt = now }
        ownShift = false
        if (page == Page.SYMBOLS || page == Page.MORE) page = Page.LETTERS
    }

    fun barIcons(dark: Boolean) { window.window?.insetsController?.setSystemBarsAppearance(if (dark) WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS else 0, WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS) }
    fun move(steps: Int) = repeat(kotlin.math.abs(steps)) { sendDownUpKeyEvents(if (steps < 0) KeyEvent.KEYCODE_DPAD_LEFT else KeyEvent.KEYCODE_DPAD_RIGHT) }
    fun paste() { currentInputConnection?.performContextMenuAction(android.R.id.paste) }
    fun pickKeyboard() = getSystemService(InputMethodManager::class.java).showInputMethodPicker()

    private companion object {
        val SECRET = setOf(InputType.TYPE_TEXT_VARIATION_PASSWORD, InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD, InputType.TYPE_TEXT_VARIATION_WEB_PASSWORD)
    }
}
