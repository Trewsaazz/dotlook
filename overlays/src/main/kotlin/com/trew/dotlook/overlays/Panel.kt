package com.trew.dotlook.overlays

import android.content.Context
import android.os.SystemClock
import android.view.WindowManager.LayoutParams
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.changedToUpIgnoreConsumed
import androidx.compose.ui.input.pointer.pointerInput
import com.trew.dotlook.core.Act
import com.trew.dotlook.core.Feature
import com.trew.dotlook.core.Overlay
import com.trew.dotlook.core.Scene
import com.trew.dotlook.design.OverlayWindow
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/**
 * Control panel with tiles and notifications. It opens with a swipe down on the left two thirds of the status bar.
 * The right third is left alone, so Samsung's own panel always opens there, also if ours should fail.
 */
class Panel(private val context: Context, private val scope: CoroutineScope) : Overlay {
    override val feature = Feature.PANEL
    val progress = Animatable(0f)
    private var trigger: OverlayWindow? = null
    private var window: OverlayWindow? = null
    private var settling: Job? = null
    private var app = ""
    private var shownAt = 0L

    override fun start() {
        val m = context.resources.displayMetrics
        trigger = OverlayWindow(context, OverlayWindow.params((m.widthPixels * 0.64f).toInt(), context.statusBarHeight())) {
            Box(Modifier.fillMaxSize().pointerInput(Unit) {
                var way = 0f
                detectVerticalDragGestures(
                    onDragStart = { way = 0f; show() },
                    onDragEnd = { if (way > size.height * 1.5f) settle(true) else settle(false) },
                    onDragCancel = { settle(way > 0) }, // some systems take the finger over after a few pixels; the swipe was clear by then
                ) { change, dy -> change.consume(); way += dy; scope.launch { progress.snapTo((way / (m.heightPixels * 0.4f)).coerceIn(0f, 1f)) } }
            }.pointerInput(Unit) {
                // Right after a start the system can take the finger over before the first movement gets here.
                // It only does that for a swipe. A tap ends with a normal release, which arrives unconsumed.
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false)
                    val next = awaitPointerEvent(PointerEventPass.Initial).changes.first()
                    if (next.changedToUpIgnoreConsumed() && next.isConsumed && trigger?.isShown == true) open()
                }
            })
        }
    }

    override fun scene(scene: Scene) {
        if (scene.clear && !scene.fullscreen) trigger?.show() else trigger?.hide()
        // News about an app that opened just before the panel arrives late, and must not close it again.
        val moved = app.isNotEmpty() && scene.app != app && SystemClock.elapsedRealtime() - shownAt > 1_500
        if (window != null && (!scene.clear || moved)) close()
        app = scene.app
    }

    override fun stop() { trigger?.hide(); trigger = null; settling?.cancel(); window?.hide(); window = null; scope.launch { progress.snapTo(0f) } }

    private fun show() {
        settling?.cancel()
        if (window != null) return
        shownAt = SystemClock.elapsedRealtime()
        // Focusable, because replying to a message needs the keyboard and Back should close the panel.
        // Until the finger lifts it takes neither touches nor focus, otherwise Android would cancel the swipe that opens it.
        val params = OverlayWindow.params(height = LayoutParams.MATCH_PARENT, focusable = true).apply {
            flags = flags or HANDS_OFF
            softInputMode = LayoutParams.SOFT_INPUT_ADJUST_RESIZE
            blur(context, 60)
        }
        window = OverlayWindow(context, params, onBack = ::close, place = com.trew.dotlook.design.GlassPlace.PANEL) { PanelScreen(this) }.also { it.show() }
    }

    fun open() { show(); settle(true) }
    fun close() { if (window != null) settle(false) }

    private fun settle(open: Boolean) {
        settling?.cancel()
        if (open) window?.update { flags = flags and HANDS_OFF.inv() }
        settling = scope.launch {
            progress.animateTo(if (open) 1f else 0f, tween(240))
            if (!open) { window?.hide(); window = null }
        }
    }

    /** Closes the panel, then runs an action behind it. */
    fun leave(action: () -> Unit) { close(); action() }
    fun act(a: Act) = leave { a.run(context) }

    private companion object { const val HANDS_OFF = LayoutParams.FLAG_NOT_TOUCHABLE or LayoutParams.FLAG_NOT_FOCUSABLE }
}
