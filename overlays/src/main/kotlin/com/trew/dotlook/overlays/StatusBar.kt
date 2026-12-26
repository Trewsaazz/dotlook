package com.trew.dotlook.overlays

import android.app.NotificationManager
import android.content.Context
import android.graphics.Rect
import android.hardware.display.DisplayManager
import android.view.Display
import android.view.Gravity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.trew.dotlook.core.cap
import com.trew.dotlook.core.day
import com.trew.dotlook.core.Feature
import com.trew.dotlook.core.Overlay
import com.trew.dotlook.core.Scene
import com.trew.dotlook.core.asSet
import com.trew.dotlook.core.asState
import com.trew.dotlook.core.settings
import com.trew.dotlook.core.timeFormat
import com.trew.dotlook.design.*
import com.trew.dotlook.icons.icons

/** The camera hole at the top, or null. */
fun Context.cutout(): Rect? = getSystemService(DisplayManager::class.java).getDisplay(Display.DEFAULT_DISPLAY)?.cutout?.boundingRectTop?.takeIf { !it.isEmpty }

/**
 * Dot-style status bar. It covers the left part (clock and icons) and the space right of the camera.
 * The right end is never covered: Android shows camera, microphone and location use there.
 * Touches pass through, so swiping down works as before.
 */
class StatusBar(private val context: Context) : Overlay {
    override val feature = Feature.STATUS_BAR
    private var windows: List<OverlayWindow> = emptyList()

    override fun start() {
        val m = context.resources.displayMetrics
        val height = context.statusBarHeight()
        val hole = context.cutout()
        val gap = (6 * m.density).toInt()
        val reserve = (context.settings.now(OverlayPrefs.BAR_RESERVE) * m.density).toInt()
        val leftEnd = (hole?.left ?: (m.widthPixels / 2)) - gap
        val rightStart = (hole?.right ?: (m.widthPixels / 2)) + gap
        val rightEnd = m.widthPixels - reserve
        windows = listOfNotNull(
            OverlayWindow(context, OverlayWindow.params(leftEnd, height, touchable = false), place = GlassPlace.PLAIN) { BarTheme { Left() } },
            if (rightEnd - rightStart > 40 * m.density) OverlayWindow(context, OverlayWindow.params(rightEnd - rightStart, height, touchable = false).apply { x = rightStart }, place = GlassPlace.PLAIN) { BarTheme { Right() } } else null,
        )
    }

    override fun scene(scene: Scene) {
        val s = context.settings
        val show = scene.clear && !scene.fullscreen && (!scene.landscape || s.now(OverlayPrefs.BAR_LANDSCAPE)) && scene.app !in s.now(OverlayPrefs.BAR_OFF_APPS).asSet()
        windows.forEach { if (show) it.show() else it.hide() }
    }

    override fun stop() { windows.forEach { it.hide() }; windows = emptyList() }
}

@Composable
private fun BarTheme(content: @Composable () -> Unit) { if (OverlayPrefs.BAR_BLACK.asState().value) DotTheme(forceDark = true, place = GlassPlace.PLAIN, content = content) else content() }

/** Never see-through: Samsung's own clock and icons are right behind it. */
@Composable
private fun barColor() = if (OverlayPrefs.BAR_BLACK.asState().value) Color.Black else Dot.look.background

/** The system bar below already speaks for screen readers, so this copy stays silent. */
@Composable
private fun Pill(align: Alignment, content: @Composable RowScope.() -> Unit) = Box(Modifier.fillMaxSize().clearAndSetSemantics { }.padding(horizontal = 4.dp), align) {
    Row(Modifier.fillMaxHeight().clip(if (OverlayPrefs.BAR_STRAIGHT.asState().value) RectangleShape else CircleShape).background(barColor()).padding(horizontal = 10.dp), Arrangement.spacedBy(7.dp), Alignment.CenterVertically, content)
}

@Composable
private fun Left() {
    val clock by OverlayPrefs.BAR_CLOCK.asState(); val icons by OverlayPrefs.BAR_ICONS.asState()
    val seconds by OverlayPrefs.BAR_SECONDS.asState(); val date by OverlayPrefs.BAR_DATE.asState(); val accent by OverlayPrefs.BAR_ACCENT.asState()
    val max by OverlayPrefs.BAR_MAX.asState(); val scale by OverlayPrefs.BAR_SIZE.asState(); val straight by OverlayPrefs.BAR_STRAIGHT.asState()
    val now by rememberNow(seconds); val notices by NoticeHub.current.collectAsState()
    val context = androidx.compose.ui.platform.LocalContext.current
    // Full width, so Samsung's own clock and icons never show through beside ours.
    Row(Modifier.fillMaxSize().clearAndSetSemantics { }.clip(if (straight) RectangleShape else RoundedCornerShape(topEndPercent = 50, bottomEndPercent = 50)).background(barColor()).padding(start = 18.dp, end = 12.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
        if (clock) MatrixText(now.format(context.timeFormat()) + if (seconds) now.format(SECONDS) else "", 13.dp * scale, color = if (accent) Dot.look.accent else Dot.look.text)
        if (date) DotText(now.format(day("EEEd")).cap(), style = Type.small.copy(fontSize = 12.sp * scale), maxLines = 1)
        if (icons) {
            val pkgs = notices.filter { it.importance >= NotificationManager.IMPORTANCE_LOW }.sortedByDescending { it.time }.map { it.pkg }.distinct()
            pkgs.take(max).forEach { p -> GlyphIcon(context.icons.glyphFor(p) ?: "bell", size = 14.dp * scale) }
            if (pkgs.size > max) DotText("+${pkgs.size - max}", style = Type.small.copy(fontSize = 11.sp))
        }
    }
}

private val SECONDS = java.time.format.DateTimeFormatter.ofPattern(":ss")

@Composable
private fun Right() {
    val style by OverlayPrefs.BAR_STYLE.asState(); val scale by OverlayPrefs.BAR_SIZE.asState()
    val battery by OverlayPrefs.BAR_BATTERY.asState(); val signal by OverlayPrefs.BAR_SIGNAL.asState(); val wifi by OverlayPrefs.BAR_WIFI.asState(); val speed by OverlayPrefs.BAR_SPEED.asState()
    if (!battery && !signal && !wifi && !speed) return
    Pill(Alignment.CenterStart) {
        if (speed) { val s by rememberSpeed(); DotText(s, style = Type.small.copy(fontSize = 11.sp), maxLines = 1) }
        if (signal) { val s by rememberSignal(); s?.let { Bars(it) } }
        if (wifi) { val w by rememberWifi(); w?.let { GlyphIcon("wifi", size = 14.dp, color = if (it > 1) Dot.look.text else Dot.look.dim) } }
        if (battery) { val b by rememberBattery(); if (b.charging) GlyphIcon("bolt", size = 12.dp, color = Dot.look.accent); BatteryMark(b.level, style, 10.dp * scale) }
    }
}

/** Four columns of dots, one to four high. */
@Composable
private fun Bars(level: Int) = Row(horizontalArrangement = Arrangement.spacedBy(1.5.dp), verticalAlignment = Alignment.Bottom) {
    for (i in 1..4) Column(verticalArrangement = Arrangement.spacedBy(1.dp)) { repeat(i) { Box(Modifier.size(2.6.dp).clip(CircleShape).background(if (i <= level) Dot.look.text else Dot.look.line)) } }
}
