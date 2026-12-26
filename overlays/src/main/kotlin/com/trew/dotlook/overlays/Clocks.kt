package com.trew.dotlook.overlays

import android.app.KeyguardManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Bundle
import android.service.dreams.DreamService
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.trew.dotlook.core.Feature
import com.trew.dotlook.core.Overlay
import com.trew.dotlook.core.Scenes
import com.trew.dotlook.core.Signals
import com.trew.dotlook.core.asState
import com.trew.dotlook.core.cap
import com.trew.dotlook.core.data
import com.trew.dotlook.core.day
import com.trew.dotlook.core.timeFormat
import com.trew.dotlook.design.*
import com.trew.dotlook.glyph.lights
import com.trew.dotlook.glyph.rememberClock
import com.trew.dotlook.icons.icons
import com.trew.dotlook.core.R as Core

/** Clock, date and battery on black. The position moves a little every minute so nothing burns in. */
@Composable
fun BigClock(weather: Boolean, notices: Boolean, style: Int, height: Int = 74) {
    val context = LocalContext.current
    val now by rememberNow(); val battery by rememberBattery()
    val shift = now.minute
    Column(Modifier.graphicsLayer { translationX = ((shift % 7) - 3) * 5 * density; translationY = ((shift % 11) - 5) * 5 * density }, Arrangement.spacedBy(18.dp), Alignment.CenterHorizontally) {
        val size by OverlayPrefs.CLOCK_SIZE.asState(); val accent by OverlayPrefs.CLOCK_ACCENT.asState()
        ClockFace(ClockStyle.entries.getOrElse(style) { ClockStyle.LINE }, now, height.dp * size, accent)
        val below = listOfNotNull(now.format(day("EEEEdMMMM")).cap().takeIf { OverlayPrefs.CLOCK_DATE.asState().value },
            ("${battery.level} %" + if (battery.charging) " +" else "").takeIf { OverlayPrefs.CLOCK_BATTERY.asState().value }).joinToString("   ")
        if (below.isNotEmpty()) DotText(below, color = Dot.look.dim)
        if (weather) {
            val wx by produceState<com.trew.dotlook.core.Weather?>(null, now.hour) { value = runCatching { context.data.weather().now() }.getOrNull() }
            wx?.let { Row(verticalAlignment = Alignment.CenterVertically) { GlyphIcon(it.glyph, size = 30.dp, dots = true); Spacer(Modifier.width(12.dp)); MatrixText("${it.temp}°", 20.dp); Spacer(Modifier.width(12.dp)); DotText(it.place, color = Dot.look.dim) } }
        }
        if (notices) {
            val all by NoticeHub.current.collectAsState()
            // Only which apps, never what they say.
            Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) { all.filter { !it.ongoing && it.importance > 2 }.map { it.pkg }.distinct().take(6).forEach { GlyphIcon(context.icons.glyphFor(it) ?: "bell", size = 20.dp, color = Dot.look.dim) } }
        }
    }
}

/** Screen saver for charging or docking. Android starts and ends it. */
class Saver : DreamService() {
    private val owner = ComposeOwner()

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        isInteractive = false; isFullscreen = true; isScreenBright = false
        setContentView(ComposeView(this).apply {
            owner.attach(this)
            setContent { DotTheme(forceDark = true) {
                val style by OverlayPrefs.SAVER_STYLE.asState()
                val strength by OverlayPrefs.SAVER_LIGHT.asState(); val face by OverlayPrefs.SAVER_CLOCK.asState()
                Box(Modifier.fillMaxSize().background(Color.Black).graphicsLayer { alpha = strength }, Alignment.Center) {
                    if (style == 2) {
                        val time by rememberClock(true); val color = Dot.look.text
                        // One slow turn a minute, drawn a few times a second only.
                        androidx.compose.foundation.Canvas(Modifier.fillMaxSize().padding(10.dp)) { val t = time / 60_000f; lights(0, 2.4f, color, null) { turn -> val away = (turn - t).mod(1f); if (away > 0.7f) (away - 0.7f) / 0.3f * 0.7f else 0f } }
                    }
                    BigClock(weather = style == 1, notices = style != 2, face)
                }
            } }
        })
        window.decorView.let(owner::attach)
    }

    override fun onDreamingStarted() { super.onDreamingStarted(); owner.resume() }
    override fun onDetachedFromWindow() { owner.destroy(); super.onDetachedFromWindow() }
}

/** Opens [LockClockActivity] on top of the lock screen when the screen goes off, so it is there when it goes on again. */
class LockClock(private val context: Context) : Overlay {
    override val feature = Feature.LOCK_CLOCK
    private val receiver = object : BroadcastReceiver() {
        override fun onReceive(c: Context, i: Intent) {
            if (Scenes.now.value.call || Signals.ringing.value != null || Signals.alarm.value) return
            context.startActivity(Intent(context, LockClockActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_NO_ANIMATION or Intent.FLAG_ACTIVITY_NO_USER_ACTION))
        }
    }
    override fun start() { context.registerReceiver(receiver, IntentFilter(Intent.ACTION_SCREEN_OFF)) }
    override fun stop() { runCatching { context.unregisterReceiver(receiver) }; LockClockActivity.close?.invoke() }
}

/**
 * A page Android allows on top of the lock screen. The phone stays locked: swiping up only asks Android to show
 * its own unlock screen, and pressing Back or Home leads to the normal lock screen.
 */
class LockClockActivity : ComponentActivity() {
    private val receiver = object : BroadcastReceiver() { override fun onReceive(c: Context, i: Intent) = finish() }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        close = ::finish
        registerReceiver(receiver, IntentFilter(Intent.ACTION_USER_PRESENT))
        setContent { DotTheme(forceDark = true) {
            val ringing by Signals.ringing.collectAsState()
            LaunchedEffect(ringing) { if (ringing != null) finish() } // incoming calls always win
            val media by OverlayPrefs.LOCK_MEDIA.asState()
            Column(Modifier.fillMaxSize().background(Color.Black).safeDrawingPadding().pointerInput(Unit) {
                var way = 0f; detectVerticalDragGestures(onDragStart = { way = 0f }, onDragEnd = { if (way < -size.height * 0.12f) unlock() }) { c, dy -> c.consume(); way += dy }
            }.padding(24.dp), Arrangement.SpaceBetween, Alignment.CenterHorizontally) {
                Spacer(Modifier.height(10.dp))
                BigClock(OverlayPrefs.LOCK_WEATHER.asState().value, OverlayPrefs.LOCK_NOTICES.asState().value, OverlayPrefs.LOCK_STYLE.asState().value)
                Column(Modifier.widthIn(max = 480.dp), Arrangement.spacedBy(16.dp), Alignment.CenterHorizontally) {
                    if (media) MediaCard()
                    DotChip(stringResource(Core.string.unlock), false, glyph = "up") { unlock() }
                }
            }
        } }
    }

    private fun unlock() {
        val guard = getSystemService(KeyguardManager::class.java)
        if (guard.isKeyguardLocked) guard.requestDismissKeyguard(this, null) else finish()
    }

    override fun onDestroy() { unregisterReceiver(receiver); close = null; super.onDestroy() }
    companion object { internal var close: (() -> Unit)? = null }
}
