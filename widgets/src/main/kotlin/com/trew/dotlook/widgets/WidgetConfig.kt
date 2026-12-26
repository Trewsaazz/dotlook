package com.trew.dotlook.widgets

import com.trew.dotlook.core.SettingsStore
import com.trew.dotlook.core.pref
import org.json.JSONObject

/** Appearance and options of one placed widget. */
data class WidgetConfig(
    val style: Int = DOTS,
    val back: Int = AUTO,
    val accent: Boolean = true,
    val round: Float = 1f, // 1 = corner radius from the appearance settings, 0 = square
    val option: String = "", // time zone, date, picture file or contacts, depending on the widget
    val title: String = "",
    val color: Int = 0, // own accent colour, 0 = the one from the appearance settings
    val line: Boolean = false, // thin outline
    val alpha: Float = 1f, // how solid the background is
) {
    fun json(): String = JSONObject().put("s", style).put("b", back).put("a", accent).put("r", round.toDouble()).put("o", option).put("t", title).put("c", color).put("l", line).put("p", alpha.toDouble()).toString()

    companion object {
        const val DOTS = 0; const val DISPLAY = 1; const val TEXT = 2
        const val AUTO = 0; const val DARK = 1; const val LIGHT = 2; const val CLEAR = 3; const val GLASS = 4

        private fun key(id: Int) = pref("widget_$id", "")
        fun read(store: SettingsStore, id: Int): WidgetConfig = parse(store.now(key(id)))
        suspend fun write(store: SettingsStore, id: Int, config: WidgetConfig?) = store.set(key(id), config?.json().orEmpty())

        internal fun parse(text: String): WidgetConfig = runCatching {
            val o = JSONObject(text)
            WidgetConfig(o.optInt("s"), o.optInt("b"), o.optBoolean("a", true), o.optDouble("r", 1.0).toFloat(), o.optString("o"), o.optString("t"), o.optInt("c"), o.optBoolean("l"), o.optDouble("p", 1.0).toFloat())
        }.getOrDefault(WidgetConfig())
    }
}
