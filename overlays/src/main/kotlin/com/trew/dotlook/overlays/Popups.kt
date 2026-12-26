package com.trew.dotlook.overlays

import android.app.Notification
import android.app.NotificationManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.os.PowerManager
import android.view.Gravity
import android.view.KeyEvent
import android.view.ViewConfiguration
import android.view.WindowManager.LayoutParams
import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.trew.dotlook.core.Act
import com.trew.dotlook.core.DeviceInfo
import com.trew.dotlook.core.Feature
import com.trew.dotlook.core.Occasion
import com.trew.dotlook.core.Overlay
import com.trew.dotlook.core.Scene
import com.trew.dotlook.core.ShellOp
import com.trew.dotlook.core.ShellState
import com.trew.dotlook.core.Signal
import com.trew.dotlook.core.Signals
import com.trew.dotlook.core.asSet
import com.trew.dotlook.core.dotCore
import com.trew.dotlook.core.settings
import com.trew.dotlook.design.*
import com.trew.dotlook.revert.controls
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import com.trew.dotlook.core.R as Core

/** Rounded card with a thin outline, so it also stands out from a background of the same colour. */
@Composable
internal fun Modifier.plate(color: Color) = clip(Dot.look.shape()).background(color).border(1.dp, Dot.look.line, Dot.look.shape())

/** Fades and slides its content in once. */
@Composable
private fun Arrive(from: Int, content: @Composable () -> Unit) {
    val p = remember { Animatable(0f) }
    val look = Dot.look
    LaunchedEffect(Unit) { p.animateTo(1f, look.move(220)) }
    Box(Modifier.graphicsLayer { alpha = p.value; translationY = (1 - p.value) * from * density }) { content() }
}

/**
 * Cards for new notifications. Samsung shows its own popup for apps whose popup is on, and switching that off for the
 * whole phone could hide incoming calls. So this shows cards for apps that Samsung does not pop up, unless the owner wants both.
 */
class HeadsUp(private val context: DotService, private val scope: CoroutineScope) : Overlay {
    override val feature = Feature.HEADS_UP
    private var job: Job? = null; private var timer: Job? = null
    private var shown by mutableStateOf<Notice?>(null)
    private var scene = Scene()
    private val window = OverlayWindow(context, OverlayWindow.params().apply { y = context.statusBarHeight() }) {
        val n = shown ?: return@OverlayWindow
        Box(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp).semantics { liveRegion = LiveRegionMode.Polite }.pointerInput(n.key) {
            detectVerticalDragGestures { change, dy -> change.consume(); if (dy < -8) hide() }
        }, Alignment.TopCenter) { key(n.key) { Arrive(-30) { Box(Modifier.widthIn(max = 520.dp).plate(Dot.look.surface)) { NoticeCard(n) { NoticeHub.open(it, n); hide() } } } } }
    }

    override fun start() { job = scope.launch { NoticeHub.fresh.collect { if (wanted(it)) show(it) } } }

    private fun wanted(n: Notice): Boolean {
        val s = context.settings
        if (!scene.clear || context.panel.progress.value > 0f || n.pkg in s.now(OverlayPrefs.POPUP_QUIET).asSet() || n.pkg == scene.app) return false
        if (n.category in setOf(Notification.CATEGORY_CALL, Notification.CATEGORY_ALARM, Notification.CATEGORY_TRANSPORT, Notification.CATEGORY_SERVICE)) return false
        if (context.getSystemService(NotificationManager::class.java).currentInterruptionFilter > NotificationManager.INTERRUPTION_FILTER_ALL) return false
        return n.importance == NotificationManager.IMPORTANCE_DEFAULT || n.importance > NotificationManager.IMPORTANCE_DEFAULT && s.now(OverlayPrefs.POPUP_ALL)
    }

    private fun show(n: Notice) {
        shown = n; window.show(); timer?.cancel()
        timer = scope.launch { delay(context.settings.now(OverlayPrefs.POPUP_SECONDS) * 1000L); hide() }
    }

    private fun hide() { timer?.cancel(); window.hide(); shown = null }
    override fun scene(scene: Scene) { this.scene = scene; if (!scene.clear) hide() }
    override fun stop() { job?.cancel(); hide() }
}

/** Replaces the volume panel. Steps aside for calls, alarms, the lock screen, cameras and other sound devices it cannot control. */
class VolumePanel(private val context: DotService, private val scope: CoroutineScope) : Overlay {
    override val feature = Feature.VOLUME
    private val audio = context.getSystemService(AudioManager::class.java)
    private var scene = Scene()
    private var repeat: Job? = null; private var timer: Job? = null
    private var open by mutableStateOf(false)
    private var level by mutableIntStateOf(0)
    private val writes = Channel<Pair<Int, Int>>(Channel.CONFLATED)
    private var writer: Job? = null
    private val window = OverlayWindow(context, OverlayWindow.params(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT, Gravity.END or Gravity.CENTER_VERTICAL)) { Arrive(0) { Body() } }

    override fun start() { writer = scope.launch { for ((stream, v) in writes) runCatching { context.controls.volume(stream, v) } } }

    override fun key(event: KeyEvent): Boolean {
        val up = event.keyCode == KeyEvent.KEYCODE_VOLUME_UP
        if (!up && event.keyCode != KeyEvent.KEYCODE_VOLUME_DOWN) return false
        if (event.action == KeyEvent.ACTION_UP) return (repeat != null).also { repeat?.cancel(); repeat = null }
        if (!mine()) return false
        if (repeat == null) repeat = scope.launch { step(up); delay(ViewConfiguration.getKeyRepeatTimeout().toLong()); while (true) { step(up); delay(70) } }
        return true
    }

    private fun mine() = scene.clear && audio.mode == AudioManager.MODE_NORMAL && context.getSystemService(PowerManager::class.java).isInteractive && Signals.ringing.value == null &&
        !audio.activePlaybackConfigurations.any { it.audioAttributes.usage == android.media.AudioAttributes.USAGE_ALARM || it.audioAttributes.usage == android.media.AudioAttributes.USAGE_NOTIFICATION_RINGTONE } &&
        // Volume keys take pictures in camera apps, and cast volume belongs to the player.
        !scene.app.contains("camera", true) && audio.getAudioDevicesForAttributes(android.media.AudioAttributes.Builder().setUsage(android.media.AudioAttributes.USAGE_MEDIA).build()).none { it.type == AudioDeviceInfo.TYPE_REMOTE_SUBMIX }

    private fun step(up: Boolean) {
        val now = if (window.isShown) level else audio.getStreamVolume(AudioManager.STREAM_MUSIC)
        set((now + if (up) 1 else -1).coerceIn(audio.getStreamMinVolume(AudioManager.STREAM_MUSIC), audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC)))
    }

    private fun set(v: Int) {
        if (v != level || !window.isShown) Feedback.get(context).play(Tick.STEP)
        level = v; writes.trySend(AudioManager.STREAM_MUSIC to v); window.show(); touch()
        Signals.send(Signal(Occasion.VOLUME, level = v / audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC).toFloat()))
    }

    private fun touch() { timer?.cancel(); timer = scope.launch { delay(if (open) 5_000 else 2_200); hide() } }
    private fun hide() { timer?.cancel(); window.hide(); open = false }
    override fun scene(scene: Scene) { this.scene = scene; if (!scene.clear) hide() }
    override fun stop() { repeat?.cancel(); repeat = null; writer?.cancel(); hide() }

    @Composable
    private fun Body() {
        val look = Dot.look
        val max = audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
        Column(Modifier.padding(12.dp).plate(look.surface).padding(12.dp), Arrangement.spacedBy(10.dp), Alignment.CenterHorizontally) {
            if (!open) {
                val text = stringResource(Core.string.media_volume)
                MatrixText("${level * 100 / max}", 12.dp, label = "$text ${level * 100 / max} %")
                // Column of dots, one per step.
                Column(Modifier.height(170.dp).width(40.dp).semantics { contentDescription = text }.pointerInput(max) {
                    detectVerticalDragGestures { c, _ -> c.consume(); set(((1 - c.position.y / size.height) * max).toInt().coerceIn(0, max)) }
                }, Arrangement.SpaceEvenly, Alignment.CenterHorizontally) {
                    for (i in max downTo 1) Box(Modifier.size(if (i <= level) 8.dp else 5.dp).clip(androidx.compose.foundation.shape.CircleShape).background(if (i == level) look.accent else if (i < level) look.text else look.line))
                }
                DotIconButton("sliders", stringResource(Core.string.options), size = 40.dp) { open = true; touch() }
            } else Column(Modifier.width(250.dp), Arrangement.spacedBy(6.dp)) {
                listOf(Triple(AudioManager.STREAM_MUSIC, "music", Core.string.media_volume), Triple(AudioManager.STREAM_RING, "phone", Core.string.v_ring),
                    Triple(AudioManager.STREAM_NOTIFICATION, "bell", Core.string.notifications), Triple(AudioManager.STREAM_ALARM, "alarm", Core.string.v_alarm)).forEach { (stream, glyph, name) ->
                    val top = audio.getStreamMaxVolume(stream)
                    var v by remember { mutableFloatStateOf(audio.getStreamVolume(stream) / top.toFloat()) }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        GlyphIcon(glyph, size = 18.dp); Spacer(Modifier.width(10.dp))
                        DotSlider(v, { v = it; if (stream == AudioManager.STREAM_MUSIC) level = Math.round(it * top); writes.trySend(stream to Math.round(it * top).coerceAtLeast(audio.getStreamMinVolume(stream))); touch() }, Modifier.weight(1f), label = stringResource(name), dots = 15)
                    }
                }
            }
        }
    }
}

/** Lock, screenshot, restart and power off. Only actions that really work are offered. */
class PowerMenu(private val context: DotService) : Overlay {
    override val feature = Feature.POWER_MENU
    private val window = OverlayWindow(context, OverlayWindow.params(height = LayoutParams.MATCH_PARENT, focusable = true), onBack = ::hide) { Body() }
    fun open() = window.show()
    private fun hide() { window.hide() }
    override fun scene(scene: Scene) { if (!scene.clear) hide() }
    override fun stop() = hide()

    @Composable
    private fun Body() {
        val look = Dot.look
        val scope = rememberCoroutineScope()
        val shell = remember { context.dotCore.shell().also { it.refresh() } }
        val shellState by shell.state.collectAsState()
        var sure by remember { mutableStateOf<ShellOp?>(null) }
        fun act(a: Act) { hide(); a.run(context) }
        Box(Modifier.fillMaxSize().background(look.background.copy(alpha = 0.86f)).quietClick(::hide), Alignment.Center) {
            Arrive(20) { Column(Modifier.widthIn(max = 360.dp).padding(24.dp), Arrangement.spacedBy(10.dp)) {
                MatrixText(stringResource(Core.string.f_power), 14.dp, Modifier.padding(bottom = 10.dp))
                val op = sure
                if (op != null) {
                    DotText(stringResource(if (op == ShellOp.Reboot) Core.string.restart_sure else Core.string.off_sure), style = Type.strong)
                    DotButton(stringResource(if (op == ShellOp.Reboot) Core.string.restart else Core.string.power_off), Modifier.fillMaxWidth(), danger = true) { scope.launch { runCatching { shell.run(op) } } }
                    DotButton(stringResource(Core.string.cancel), Modifier.fillMaxWidth(), primary = false) { sure = null }
                } else {
                    NavRow(stringResource(Core.string.a_lock), glyph = "lock") { act(Act.LOCK) }
                    NavRow(stringResource(Core.string.a_screenshot), glyph = "screenshot") { act(Act.SCREENSHOT) }
                    if (shellState == ShellState.READY) {
                        NavRow(stringResource(Core.string.restart), glyph = "restart") { sure = ShellOp.Reboot }
                        NavRow(stringResource(Core.string.power_off), glyph = "power") { sure = ShellOp.PowerOff }
                    }
                    NavRow(stringResource(Core.string.samsung_power), stringResource(Core.string.samsung_power_sum), "settings") { hide(); context.performGlobalAction(android.accessibilityservice.AccessibilityService.GLOBAL_ACTION_POWER_DIALOG) }
                    NavRow(stringResource(Core.string.emergency_call), glyph = "sos") { hide(); if (!context.openSafely(Intent("com.android.phone.EmergencyDialer.DIAL"))) context.openSafely(Intent(Intent.ACTION_DIAL)) }
                }
            } }
        }
    }
}

/** Card in the middle of the screen that never takes touches and goes away by itself. */
private class Flash(context: Context, private val scope: CoroutineScope, private val ms: Long, content: @Composable () -> Unit) {
    private var timer: Job? = null
    private val window = OverlayWindow(context, OverlayWindow.params(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT, Gravity.CENTER, touchable = false)) { Arrive(24, content) }
    fun show() { window.show(); timer?.cancel(); timer = scope.launch { delay(ms); window.hide() } }
    fun hide() { timer?.cancel(); window.hide() }
}

class Charging(private val context: Context, scope: CoroutineScope) : Overlay {
    override val feature = Feature.CHARGING
    private var scene = Scene()
    private val card = Flash(context, scope, 2_600) {
        val battery by rememberBattery()
        val part = remember { Animatable(0f) }
        LaunchedEffect(battery.level) { part.animateTo(battery.level / 100f, androidx.compose.animation.core.tween(1_100)) }
        Box(Modifier.padding(20.dp).plate(Dot.look.background).padding(26.dp)) {
            DotRing(part.value, Modifier.size(190.dp)) { Column(horizontalAlignment = Alignment.CenterHorizontally) {
                MatrixText("${(part.value * 100).toInt()}", 38.dp, label = stringResource(Core.string.battery_n, battery.level)); Spacer(Modifier.height(12.dp)); GlyphIcon("bolt", size = 26.dp, color = Dot.look.accent, dots = true)
            } }
        }
    }
    private val receiver = object : BroadcastReceiver() { override fun onReceive(c: Context, i: Intent) { if (!scene.sensitive && !scene.call) card.show() } }
    override fun start() { context.registerReceiver(receiver, IntentFilter(Intent.ACTION_POWER_CONNECTED)) }
    override fun scene(scene: Scene) { this.scene = scene; if (scene.sensitive || scene.call) card.hide() }
    override fun stop() { runCatching { context.unregisterReceiver(receiver) }; card.hide() }
}

class LowBattery(private val context: Context, scope: CoroutineScope) : Overlay {
    override val feature = Feature.LOW_BATTERY
    private var scene = Scene()
    private var last = 100
    private val card = Flash(context, scope, 4_000) {
        val battery by rememberBattery()
        Column(Modifier.padding(20.dp).plate(Dot.look.surface).padding(22.dp).width(230.dp).semantics { liveRegion = LiveRegionMode.Polite }, Arrangement.spacedBy(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) { GlyphIcon("battery", size = 26.dp, color = Dot.look.accent); Spacer(Modifier.width(12.dp)); MatrixText("${battery.level} %", 20.dp, color = Dot.look.accent) }
            DotMeter(battery.level / 100f, color = Dot.look.accent)
            DotText(stringResource(Core.string.low_battery_text), color = Dot.look.dim, style = Type.small)
        }
    }
    private val receiver = object : BroadcastReceiver() {
        override fun onReceive(c: Context, i: Intent) {
            val b = DeviceInfo.battery(c, i)
            if (!b.charging && crossed(last, b.level) && !scene.sensitive && !scene.call) card.show()
            last = b.level
        }
    }
    override fun start() { last = DeviceInfo.battery(context).level; context.registerReceiver(receiver, IntentFilter(Intent.ACTION_BATTERY_CHANGED)) }
    override fun scene(scene: Scene) { this.scene = scene; if (scene.sensitive || scene.call) card.hide() }
    override fun stop() { runCatching { context.unregisterReceiver(receiver) }; card.hide() }

    companion object {
        /** True once when the level falls to 15 or 5 percent. */
        internal fun crossed(before: Int, now: Int) = listOf(15, 5).any { before > it && now <= it }
    }
}
