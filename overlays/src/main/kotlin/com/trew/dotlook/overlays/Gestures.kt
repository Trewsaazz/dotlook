package com.trew.dotlook.overlays

import android.content.Context
import android.graphics.Rect
import android.view.Gravity
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.trew.dotlook.core.Act
import com.trew.dotlook.core.Feature
import com.trew.dotlook.core.Overlay
import com.trew.dotlook.core.Pref
import com.trew.dotlook.core.Scene
import com.trew.dotlook.core.asState
import com.trew.dotlook.core.settings
import com.trew.dotlook.design.*
import kotlin.math.abs
import com.trew.dotlook.core.R as Core

private fun Context.run(pref: Pref<String>) {
    Feedback.get(this).play(Tick.TAP)
    val act = Act.entries.find { it.name == settings.now(pref) } ?: return
    if (!act.run(this)) Toast.makeText(this, getString(Core.string.needs_service), Toast.LENGTH_SHORT).show()
}

/** Small bar at the bottom: tap, hold, or swipe to either side. */
class NavPill(private val context: Context) : Overlay {
    override val feature = Feature.NAV_PILL
    private var window: OverlayWindow? = null

    override fun start() {
        val d = context.resources.displayMetrics.density
        val s = context.settings
        window = OverlayWindow(context, OverlayWindow.params(((s.now(OverlayPrefs.PILL_WIDTH) + 24) * d).toInt(), (26 * d).toInt(), Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL).apply { y = (s.now(OverlayPrefs.PILL_BOTTOM) * d).toInt() }) {
            val label = stringResource(Core.string.f_nav_pill)
            Box(Modifier.fillMaxSize().semantics { contentDescription = label; onClick { context.run(OverlayPrefs.PILL_TAP); true } }
                .pointerInput(Unit) { detectTapGestures(onTap = { context.run(OverlayPrefs.PILL_TAP) }, onLongPress = { context.run(OverlayPrefs.PILL_HOLD) }) }
                .pointerInput(Unit) { var way = 0f; detectDragGestures(onDragStart = { way = 0f }, onDragEnd = { if (abs(way) > 60) context.run(if (way < 0) OverlayPrefs.PILL_LEFT else OverlayPrefs.PILL_RIGHT) }) { c, by -> c.consume(); way += by.x } }, Alignment.Center) {
                PillFace()
            }
        }
    }

    override fun scene(scene: Scene) { if (scene.clear && !scene.fullscreen) window?.show() else window?.hide() }
    override fun stop() { window?.hide(); window = null }
}

@Composable
private fun PillFace() {
    val look = Dot.look
    val style by OverlayPrefs.PILL_STYLE.asState(); val scale by OverlayPrefs.PILL_SIZE.asState(); val plate by OverlayPrefs.PILL_PLATE.asState()
    val alpha by OverlayPrefs.PILL_ALPHA.asState(); val accent by OverlayPrefs.PILL_ACCENT.asState()
    val middle = if (accent) look.accent else look.text
    val back = Modifier.fillMaxWidth().padding(horizontal = 12.dp).height(12.dp * scale).alpha(alpha).then(if (!plate) Modifier else if (look.glass != null) Modifier.sheet(pill = true) else Modifier.clip(CircleShape).background(look.background.copy(alpha = 0.8f)))
    Row(back.padding(horizontal = 6.dp), if (style == 3) Arrangement.Center else Arrangement.SpaceBetween, Alignment.CenterVertically) {
        when (style) {
            1 -> Box(Modifier.weight(1f).height(4.dp * scale).clip(CircleShape).background(middle))
            2 -> repeat(5) { Box(Modifier.size(14.dp, 3.dp * scale).clip(CircleShape).background(if (it == 2) middle else look.text)) }
            3 -> Box(Modifier.size(7.dp * scale).clip(CircleShape).background(middle))
            else -> repeat(9) { Box(Modifier.size(4.dp * scale).clip(CircleShape).background(if (it == 4) middle else look.text)) }
        }
    }
}

/** Two thin strips at the sides. Swiping inwards runs an action. Their height is limited so Back keeps working elsewhere. */
class EdgeGestures(private val context: Context) : Overlay {
    override val feature = Feature.EDGE_GESTURES
    private var windows: List<OverlayWindow> = emptyList()

    override fun start() {
        val m = context.resources.displayMetrics; val s = context.settings
        // Android gives up its Back gesture on at most 200 dp per side.
        val h = (m.heightPixels * s.now(OverlayPrefs.EDGE_HEIGHT)).coerceAtMost(200 * m.density).toInt()
        windows = listOf(Gravity.START to OverlayPrefs.EDGE_LEFT, Gravity.END to OverlayPrefs.EDGE_RIGHT).filter { s.now(it.second) != Act.NONE.name }.map { (side, pref) ->
            OverlayWindow(context, OverlayWindow.params((18 * m.density).toInt(), h, Gravity.TOP or side).apply { y = (m.heightPixels * s.now(OverlayPrefs.EDGE_TOP)).toInt() }) {
                val view = LocalView.current
                LaunchedEffect(view) { view.systemGestureExclusionRects = listOf(Rect(0, 0, 200, h)) }
                Box(Modifier.fillMaxSize().pointerInput(Unit) {
                    var way = 0f
                    detectDragGestures(onDragStart = { way = 0f }, onDragEnd = { if (abs(way) > 90) context.run(pref) }) { c, by -> c.consume(); way += by.x }
                }, if (side == Gravity.START) Alignment.CenterStart else Alignment.CenterEnd) {
                    Box(Modifier.width(3.dp).height(36.dp).clip(CircleShape).background(Dot.look.text.copy(alpha = OverlayPrefs.EDGE_SHOW.asState().value)))
                }
            }
        }
    }

    override fun scene(scene: Scene) { windows.forEach { if (scene.clear && !scene.fullscreen) it.show() else it.hide() } }
    override fun stop() { windows.forEach { it.hide() }; windows = emptyList() }
}
