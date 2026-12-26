package com.trew.dotlook.revert

import android.content.Context
import android.content.Intent
import android.provider.Settings
import android.view.inputmethod.InputMethodManager
import androidx.annotation.StringRes
import com.trew.dotlook.core.Permission
import com.trew.dotlook.core.R

/** Things only the owner can undo. [needed] is checked live, so finished steps disappear. */
enum class ManualStep(@param:StringRes val title: Int, @param:StringRes val how: Int, val glyph: String, private val action: String) {
    HOME(R.string.m_home, R.string.m_home_how, "home", Settings.ACTION_HOME_SETTINGS),
    KEYBOARD(R.string.m_keyboard, R.string.m_keyboard_how, "keyboard", Settings.ACTION_INPUT_METHOD_SETTINGS),
    ACCESSIBILITY(R.string.m_accessibility, R.string.m_accessibility_how, "sliders", Settings.ACTION_ACCESSIBILITY_SETTINGS),
    LISTENER(R.string.m_listener, R.string.m_listener_how, "bell", Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS),
    SCREEN_SAVER(R.string.m_screen_saver, R.string.m_screen_saver_how, "moon", Settings.ACTION_DREAM_SETTINGS),
    ;

    fun needed(c: Context): Boolean = when (this) {
        HOME -> Permission.HOME_ROLE.granted(c)
        KEYBOARD -> c.getSystemService(InputMethodManager::class.java).enabledInputMethodList.any { it.packageName == c.packageName }
        ACCESSIBILITY -> Permission.ACCESSIBILITY.granted(c)
        LISTENER -> Permission.NOTIFICATION_ACCESS.granted(c)
        SCREEN_SAVER -> runCatching { // not readable on every Android version
            Settings.Secure.getString(c.contentResolver, "screensaver_components").orEmpty().contains(c.packageName + "/")
        }.getOrDefault(false)
    }

    fun intent() = Intent(action)

}
