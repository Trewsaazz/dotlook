package com.trew.dotlook.glyph

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Rect
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.hardware.display.DisplayManager
import android.media.AudioManager
import android.os.PowerManager
import android.view.Display
import android.view.WindowManager.LayoutParams
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.drawscope.DrawScope
import com.trew.dotlook.core.AppScope
import com.trew.dotlook.core.DeviceInfo
import com.trew.dotlook.core.Feature
import com.trew.dotlook.core.Occasion
import com.trew.dotlook.core.Overlay
import com.trew.dotlook.core.Permission
import com.trew.dotlook.core.Scene
import com.trew.dotlook.core.Signal
import com.trew.dotlook.core.Signals
import com.trew.dotlook.core.Torch
import com.trew.dotlook.core.dotCore
import com.trew.dotlook.core.settings
import com.trew.dotlook.core.asState
import com.trew.dotlook.design.dot
import com.trew.dotlook.design.Dot
import com.trew.dotlook.design.Look
import com.trew.dotlook.design.OverlayWindow
import com.trew.dotlook.revert.controls
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalTime
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

/** Battery, heat, power saving and quiet hours in one question. */
fun Context.lightAllowed(o: Occasion): Boolean {
    val b = DeviceInfo.battery(this)
    return GlyphPrefs.allowed(settings, o, b.level, b.charging, b.celsius, getSystemService(PowerManager::class.java).isPowerSaveMode, LocalTime.now().hour)
}

// ---------- drawing ----------

/** Point on the outline of the screen; [turn] 0 is the top middle, going clockwise. */
private fun Size.edge(turn: Float, inset: Float): Offset {
    val w = width - 2 * inset; val h = height - 2 * inset
    var d = (turn.mod(1f)) * 2 * (w + h) + w / 2
    if (d > 2 * (w + h)) d -= 2 * (w + h)
    return when {
        d < w -> Offset(inset + d, inset); d < w + h -> Offset(inset + w, inset + d - w)
        d < 2 * w + h -> Offset(inset + w - (d - w - h), inset + h); else -> Offset(inset, inset + h - (d - 2 * w - h))
    }
}

/** Draws the light: [light] gives the brightness for a position on the outline, 0..1. */
fun DrawScope.lights(place: Int, dot: Float, color: Color, hole: Rect?, light: (Float) -> Float) = lights(place, dot, { color }, false, hole, light)

/** [color] may differ along the outline. [halo] adds a faint wide dot under each one. */
fun DrawScope.lights(place: Int, dot: Float, color: (Float) -> Color, halo: Boolean, hole: Rect?, light: (Float) -> Float) {
    fun lamp(turn: Float, a: Float, r: Float, at: Offset) { if (halo) drawCircle(color(turn).copy(alpha = a * 0.16f), r * 2.6f, at); dot(color(turn).copy(alpha = a), r, at) }
    if (place != 1 || hole == null) {
        val r = dot * density; val step = r * 3.4f
        val n = (2 * (size.width + size.height) / step).toInt()
        for (i in 0 until n) { val a = light(i / n.toFloat()); if (a > 0.02f) lamp(i / n.toFloat(), a, r, size.edge(i / n.toFloat(), r * 1.8f)) }
    }
    if (place != 0 && hole != null) {
        val r = min(hole.width(), hole.height()) / 2f + 9 * density
        val c = Offset(hole.exactCenterX(), hole.exactCenterY())
        for (i in 0 until 28) { val t = i / 28f; val a = light(t); if (a > 0.02f) lamp(t, a, 2.2f * density * dot / 3f, c + Offset((r * sin(t * 2 * PI)).toFloat(), (-r * cos(t * 2 * PI)).toFloat())) }
    }
}

fun zone(turn: Float) = (turn * Pattern.ZONES + 0.5f).toInt() % Pattern.ZONES

/** Time in ms since this first appeared, updated every frame. With reduced motion it steps slowly instead. */
@Composable
fun rememberClock(calm: Boolean): State<Long> = produceState(0L) {
    val start = withFrameMillis { it }
    while (isActive) { withFrameMillis { value = it - start }; if (calm) delay(400) }
}

private class Show(val signal: Signal, val pattern: Pattern)

/** Light around the edge of the screen or the camera hole. Never receives touches. */
class EdgeLight(private val context: Context, private val scope: CoroutineScope) : Overlay {
    override val feature = Feature.GLYPH_EDGE
    private val jobs = ArrayList<Job>()
    private var show by mutableStateOf<Show?>(null)
    private var end: Job? = null
    private var scene = Scene()
    private val window by lazy {
        OverlayWindow(context, OverlayWindow.params(height = LayoutParams.MATCH_PARENT, touchable = false)) {
            val s = show ?: return@OverlayWindow
            val place by GlyphPrefs.PLACE.asState(); val size by GlyphPrefs.SIZE.asState()
            val hole = remember { context.getSystemService(DisplayManager::class.java).getDisplay(Display.DEFAULT_DISPLAY)?.cutout?.boundingRectTop }
            val accent = Dot.look.accent
            val choice by GlyphPrefs.COLOR.asState(); val own by GlyphPrefs.OWN.asState(); val halo by GlyphPrefs.HALO.asState(); val pace by GlyphPrefs.PACE.asState()
            val spectrum = remember { List(49) { Color(Look.hue(it * 7.5f, 1f)) } }
            val color: (Float) -> Color = { turn -> when (choice) { 1 -> Color.White; 2 -> Color(own); 3 -> spectrum[(turn.mod(1f) * 48).toInt()]; else -> if (s.signal.occasion == Occasion.CHARGING) Color.White else accent } }
            key(s) {
                val time by rememberClock(remember { Look.reducedMotion(context) })
                Canvas(Modifier.fillMaxSize()) {
                    val t = time; val slow = (t * pace.coerceIn(0.4f, 1f)).toLong()
                    // Nothing is drawn in the top right corner: Android shows camera, microphone and location use there.
                    clipRect(this.size.width - 110.dp.toPx(), 0f, this.size.width, 40.dp.toPx(), ClipOp.Difference) { lights(place, 3f * size, color, halo, hole) { turn ->
                        when (s.signal.occasion) {
                            // Fills up clockwise to the level, then fades.
                            Occasion.CHARGING, Occasion.VOLUME -> if (turn <= s.signal.level * min(1f, t / 500f)) min(1f, (FILL_MS - t) / 400f).coerceAtLeast(0f) else 0f
                            Occasion.MUSIC -> 0.15f + 0.45f * s.pattern.light(zone(turn), slow / 2)
                            else -> s.pattern.light(zone(turn), slow)
                        }
                    } }
                }
            }
        }
    }
    private val power = object : BroadcastReceiver() {
        override fun onReceive(c: Context, i: Intent) { play(Signal(Occasion.CHARGING, level = DeviceInfo.battery(c).level / 100f)) }
    }

    override fun start() {
        context.registerReceiver(power, IntentFilter(Intent.ACTION_POWER_CONNECTED))
        jobs += scope.launch { Signals.events.collect(::play) }
        // A call rings until it is answered or gone.
        jobs += scope.launch { Signals.ringing.collect { r -> if (r != null) play(r) else if (show?.signal?.occasion == Occasion.CALL) hide() } }
    }

    fun play(s: Signal) {
        if (scene.sensitive || scene.locked || !context.lightAllowed(s.occasion)) return
        if (show?.signal?.occasion == Occasion.CALL && s.occasion != Occasion.CALL) return
        val pattern = context.settings.run { GlyphPrefs.choose(s, GlyphPrefs.rules(now(GlyphPrefs.RULES)), now(GlyphPrefs.CUSTOM)) }
        end?.cancel(); show = Show(s, pattern); window.show()
        end = scope.launch {
            when (s.occasion) {
                Occasion.CALL -> delay(60_000)
                Occasion.MUSIC -> delay(20_000)
                Occasion.CHARGING, Occasion.VOLUME -> delay(FILL_MS)
                else -> {
                    val times = context.settings.now(GlyphPrefs.TIMES).let { if (it > 0) it else if (pattern.length < 1_200) 3 else 2 }
                    delay((pattern.length * times / context.settings.now(GlyphPrefs.PACE).coerceIn(0.4f, 1f)).toLong().coerceAtMost(12_000))
                }
            }
            hide()
        }
    }

    private fun hide() { end?.cancel(); window.hide(); show = null }

    override fun scene(scene: Scene) {
        val was = this.scene
        this.scene = scene
        val answered = scene.call && context.getSystemService(AudioManager::class.java).mode != AudioManager.MODE_RINGTONE
        if (scene.sensitive || scene.locked && !was.locked || answered) hide()
    }

    override fun stop() { jobs.forEach { it.cancel() }; jobs.clear(); runCatching { context.unregisterReceiver(power) }; hide() }

    private companion object { const val FILL_MS = 2_200L }
}

// ---------- rear flash ----------

/** Whether the phone lies on its screen. Shared by the flash patterns and flip to silence. */
class Posture(context: Context) : SensorEventListener {
    private val manager = context.getSystemService(SensorManager::class.java)
    private val _down = MutableStateFlow(false)
    val down: StateFlow<Boolean> = _down
    private var since = 0L

    fun start() { manager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)?.let { manager.registerListener(this, it, 200_000, 1_000_000) } }
    fun stop() { manager.unregisterListener(this); _down.value = false }
    override fun onAccuracyChanged(s: Sensor?, a: Int) = Unit
    override fun onSensorChanged(e: SensorEvent) {
        val flat = e.values[2] < -8.5f
        val now = e.timestamp / 1_000_000
        if (flat == _down.value) { since = 0; return }
        if (since == 0L) since = now
        if (now - since > if (flat) 900 else 300) { _down.value = flat; since = 0 }
    }
}

/** Slow flash patterns for calls, notifications and timers. Limited to three flashes a second. */
class TorchLight(private val context: Context, private val scope: CoroutineScope) : Overlay {
    override val feature = Feature.GLYPH_TORCH
    private val jobs = ArrayList<Job>()
    private var flashing: Job? = null
    private val posture = Posture(context)

    override fun start() {
        Torch.watch(context); posture.start()
        jobs += scope.launch { Signals.events.collect { if (it.occasion == Occasion.NOTIFICATION || it.occasion == Occasion.TIMER) flash(it.occasion, 1) } }
        jobs += scope.launch { Signals.ringing.collect { if (it != null) flash(Occasion.CALL, 15) else flashing?.cancel() } }
    }

    private fun flash(o: Occasion, times: Int) {
        if (!context.lightAllowed(o) || context.settings.now(GlyphPrefs.TORCH_DOWN) && !posture.down.value || Torch.on.value || flashing?.isActive == true) return
        flashing = scope.launch { play(context, times) }
    }

    override fun stop() { jobs.forEach { it.cancel() }; jobs.clear(); flashing?.cancel(); posture.stop() }

    companion object {
        /** On and off times in ms, taking turns. */
        val PATTERNS = listOf(listOf(300, 400), listOf(170, 200, 170, 400), listOf(900, 500))
        const val PAUSE = 700

        suspend fun play(c: Context, times: Int) {
            val steps = PATTERNS[c.settings.now(GlyphPrefs.TORCH_PATTERN).coerceIn(PATTERNS.indices)]
            try {
                repeat(times) {
                    steps.forEachIndexed { i, ms -> if (!light(c, i % 2 == 0)) return; delay(ms.toLong()) }
                    delay(PAUSE.toLong())
                }
            } finally { withContext(NonCancellable) { light(c, false) } } // never leave it on
        }

        /** Dimmed on phones that allow it. False when the camera is busy. */
        private fun light(c: Context, on: Boolean): Boolean = runCatching {
            val manager = c.getSystemService(CameraManager::class.java); val id = Torch.camera(c)!!
            val max = manager.getCameraCharacteristics(id).get(CameraCharacteristics.FLASH_INFO_STRENGTH_MAXIMUM_LEVEL) ?: 1
            if (on && max > 1) manager.turnOnTorchWithStrengthLevel(id, (max * c.settings.now(GlyphPrefs.TORCH_LEVEL)).toInt().coerceIn(1, max)) else manager.setTorchMode(id, on)
        }.isSuccess
    }
}

/** Face down: Do not disturb on. Picked up again: back to what it was before. */
class FlipSilence(private val context: Context, private val scope: CoroutineScope) : Overlay {
    override val feature = Feature.FLIP_SILENCE
    private val posture = Posture(context)
    private var job: Job? = null
    private var before: Int? = null
    private var call = false

    override fun start() {
        posture.start()
        job = scope.launch { posture.down.collect { down -> context.dotCore.guard().run(feature) { change(down) } } }
    }

    private suspend fun change(down: Boolean) {
        val manager = context.getSystemService(android.app.NotificationManager::class.java)
        if (!Permission.DND.granted(context)) return
        val now = manager.currentInterruptionFilter
        if (down && before == null && !call && now == android.app.NotificationManager.INTERRUPTION_FILTER_ALL) { // already quiet: nothing to do or undo
            before = now; context.controls.dnd(android.app.NotificationManager.INTERRUPTION_FILTER_PRIORITY)
        } else if (!down) { val old = before; before = null; if (old != null && now == android.app.NotificationManager.INTERRUPTION_FILTER_PRIORITY) context.controls.dnd(old) }
    }

    override fun scene(scene: Scene) { call = scene.call }
    override fun stop() { job?.cancel(); posture.stop(); AppScope.launch { runCatching { change(false) } } } // also when the service itself ends
}
