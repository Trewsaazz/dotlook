package com.trew.dotlook.core

import android.app.Notification
import androidx.annotation.StringRes
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow

enum class Occasion(@param:StringRes val title: Int, val glyph: String) {
    NOTIFICATION(R.string.notifications, "bell"), CALL(R.string.oc_call, "phone"), CHARGING(R.string.oc_charging, "bolt"), TIMER(R.string.oc_timer, "timer"),
    VOLUME(R.string.oc_volume, "volume"), MUSIC(R.string.oc_music, "music"),
}

/** [level] 0..1 for charging and volume. [people] are names or addresses, used only to pick a pattern. */
class Signal(val occasion: Occasion, val pkg: String = "", val people: List<String> = emptyList(), val level: Float = 0f)

/** Things the light patterns react to. */
object Signals {
    val events = MutableSharedFlow<Signal>(extraBufferCapacity = 8)
    val ringing = MutableStateFlow<Signal?>(null)
    /** True while a DotLook alarm or timer rings. */
    val alarm = MutableStateFlow(false)

    fun send(s: Signal) { events.tryEmit(s) }
    fun notification(pkg: String, category: String?, people: List<String>) {
        when (category) {
            Notification.CATEGORY_CALL -> ringing.value = Signal(Occasion.CALL, pkg, people)
            Notification.CATEGORY_ALARM, Notification.CATEGORY_TRANSPORT, Notification.CATEGORY_SERVICE, Notification.CATEGORY_PROGRESS -> Unit
            else -> send(Signal(Occasion.NOTIFICATION, pkg, people))
        }
    }
    fun removed(pkg: String, category: String?) { if (category == Notification.CATEGORY_CALL && ringing.value?.pkg == pkg) ringing.value = null }
}
