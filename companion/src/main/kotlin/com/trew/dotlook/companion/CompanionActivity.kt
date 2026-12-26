package com.trew.dotlook.companion

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.annotation.StringRes
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.trew.dotlook.core.R
import com.trew.dotlook.design.DotTheme

/** The small apps that belong to DotLook. The enum name in the form "Clock" is also the name of the manifest alias. */
enum class Tool(@param:StringRes val title: Int, val glyph: String) {
    CLOCK(R.string.wi_clock_app, "clock"), WEATHER(R.string.wi_weather, "cloud"), CALCULATOR(R.string.t_calculator, "calculator"),
    NOTES(R.string.wi_notes, "note"), RECORDER(R.string.t_recorder, "wave"), MUSIC(R.string.wi_music, "music"),
    COMPASS(R.string.wi_compass, "compass"), GALLERY(R.string.t_gallery, "photo"), CAPTURE(R.string.a_capture, "sparkle"),
    ;
    val link = name.lowercase()

    companion object {
        /** Gives every tool its own entry in the app list, or takes them away. Changes nothing outside DotLook. */
        fun separate(c: Context, on: Boolean) = entries.forEach {
            c.packageManager.setComponentEnabledSetting(alias(c, it), if (on) PackageManager.COMPONENT_ENABLED_STATE_ENABLED else PackageManager.COMPONENT_ENABLED_STATE_DEFAULT, PackageManager.DONT_KILL_APP)
        }
        fun isSeparate(c: Context) = c.packageManager.getComponentEnabledSetting(alias(c, CLOCK)) == PackageManager.COMPONENT_ENABLED_STATE_ENABLED
        private fun alias(c: Context, t: Tool) = ComponentName(c.packageName, "com.trew.dotlook.companion." + t.link.replaceFirstChar { it.uppercase() })
    }
}

/** Opens the tool named in "dotlook:notes/3", or in the alias that was started. */
class CompanionActivity : ComponentActivity() {
    private var link by mutableStateOf("")
    private var opened by mutableIntStateOf(0)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        read(intent)
        opened = savedInstanceState?.getInt("opened") ?: 0 // part of the key that saved screen state is found by
        setContent { DotTheme { key(opened) {
            val arg = link.substringAfter('/', "")
            when (link.substringBefore('/')) {
                "weather" -> WeatherApp(::finish)
                "calculator" -> CalculatorApp(::finish)
                "notes" -> NotesApp(false, arg, ::finish)
                "todo" -> NotesApp(true, arg, ::finish)
                "recorder" -> RecorderApp(::finish)
                "music" -> MusicApp(::finish)
                "compass" -> CompassApp(::finish)
                "gallery" -> GalleryApp(::finish)
                "capture" -> CaptureApp(::finish)
                else -> ClockApp(arg, ::finish)
            }
        } } }
    }

    override fun onSaveInstanceState(outState: Bundle) { super.onSaveInstanceState(outState); outState.putInt("opened", opened) }
    override fun onNewIntent(intent: Intent) { super.onNewIntent(intent); read(intent); opened++ }

    private fun read(i: Intent) { link = i.data?.takeIf { it.scheme == "dotlook" }?.schemeSpecificPart ?: i.component?.shortClassName?.substringAfterLast('.')?.lowercase().orEmpty() }
}
