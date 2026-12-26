package com.trew.dotlook.overlays

import android.accessibilityservice.AccessibilityService
import android.app.KeyguardManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.res.Configuration
import android.media.AudioManager
import android.view.KeyEvent
import android.view.WindowInsets
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import android.view.accessibility.AccessibilityWindowInfo
import androidx.compose.runtime.MonotonicFrameClock
import androidx.compose.ui.platform.AndroidUiDispatcher
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.trew.dotlook.core.Act
import com.trew.dotlook.core.EmergencyReceiver
import com.trew.dotlook.core.Feature
import com.trew.dotlook.core.Overlay
import com.trew.dotlook.core.Scene
import com.trew.dotlook.core.Scenes
import com.trew.dotlook.core.Sensitive
import com.trew.dotlook.core.asSet
import com.trew.dotlook.core.dotCore
import com.trew.dotlook.core.settings
import com.trew.dotlook.glyph.EdgeLight
import com.trew.dotlook.glyph.FlipSilence
import com.trew.dotlook.glyph.TorchLight
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import java.io.FileDescriptor
import java.io.PrintWriter
import com.trew.dotlook.core.R as Core

/**
 * Draws all overlays. It reads the name of the app in front and whether the focused field is a password.
 * It never reads, stores or sends text from the screen.
 */
class DotService : AccessibilityService() {
    // The frame clock lets code outside of Compose run Compose animations.
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate + AndroidUiDispatcher.Main[MonotonicFrameClock]!!)
    /** Own scope for one overlay: an exception inside is reported for that feature and does not end the app. */
    private fun scope(f: Feature) = CoroutineScope(scope.coroutineContext + SupervisorJob(scope.coroutineContext[Job]) +
        CoroutineExceptionHandler { _, e -> if (e is Exception) guard.report(f, e) else throw e })
    private val look = Channel<Unit>(Channel.CONFLATED)
    private val running = HashSet<Overlay>()
    private lateinit var overlays: List<Overlay>
    lateinit var panel: Panel private set
    lateinit var power: PowerMenu private set
    private val guard get() = dotCore.guard()
    private val keyguard by lazy { getSystemService(KeyguardManager::class.java) }
    private val audio by lazy { getSystemService(AudioManager::class.java) }

    private val receiver = object : BroadcastReceiver() {
        override fun onReceive(c: Context, i: Intent) {
            if (i.action == Intent.ACTION_CLOSE_SYSTEM_DIALOGS) panel.close()
            look.trySend(Unit)
        }
    }
    private val modes = AudioManager.OnModeChangedListener { look.trySend(Unit) }

    override fun onServiceConnected() {
        panel = Panel(this, scope(Feature.PANEL)); power = PowerMenu(this)
        overlays = listOf(StatusBar(this), panel, HeadsUp(this, scope(Feature.HEADS_UP)), VolumePanel(this, scope(Feature.VOLUME)), power,
            Charging(this, scope(Feature.CHARGING)), LowBattery(this, scope(Feature.LOW_BATTERY)), NavPill(this), EdgeGestures(this), LockClock(this),
            EdgeLight(this, scope(Feature.GLYPH_EDGE)), TorchLight(this, scope(Feature.GLYPH_TORCH)), FlipSilence(this, scope(Feature.FLIP_SILENCE)))
        Act.service = ::perform
        ContextCompat.registerReceiver(this, receiver, IntentFilter(Intent.ACTION_SCREEN_ON).apply {
            addAction(Intent.ACTION_SCREEN_OFF); addAction(Intent.ACTION_USER_PRESENT); addAction(Intent.ACTION_CLOSE_SYSTEM_DIALOGS)
        }, ContextCompat.RECEIVER_EXPORTED)
        audio.addOnModeChangedListener(mainExecutor, modes)

        // Reading windows is done at most every 60 ms and away from the main thread.
        scope.launch(Dispatchers.Default) {
            while (true) {
                look.receive(); update(); delay(60)
                // Events can arrive before the windows have finished changing, so look once more when it is quiet.
                withTimeoutOrNull(400) { look.receive(); look.trySend(Unit) } ?: update()
            }
        }
        scope.launch { Scenes.now.collect { s -> running.toList().forEach { o -> guard.run(o.feature) { o.scene(s) } } } }
        val safe = dotCore.safeMode()
        for (o in overlays) scope.launch {
            safe.running(o.feature).distinctUntilChanged().collect { on ->
                if (on) { running += o; guard.run(o.feature) { o.start(); o.scene(Scenes.now.value) } }
                else if (running.remove(o)) guard.run(o.feature) { o.stop() }
                exitNotification()
            }
        }
        scope.launch { settings.flow(Sensitive.EXCLUDED).collect { look.trySend(Unit) } }
        look.trySend(Unit)
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent) { look.trySend(Unit) }
    override fun onInterrupt() = Unit

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        // Sizes and positions change with rotation, so build the windows again.
        running.toList().forEach { o -> guard.run(o.feature) { o.stop(); o.start(); o.scene(Scenes.now.value) } }
        look.trySend(Unit)
    }

    private suspend fun update() { readScene()?.let { Scenes.now.value = it } }

    /** For `adb shell dumpsys activity service com.trew.dotlook/.overlays.DotService`. */
    override fun dump(fd: FileDescriptor, writer: PrintWriter, args: Array<out String>?) {
        writer.println("running ${running.map { it.feature }} safe mode ${dotCore.safeMode().isActive()}"); writer.println(Scenes.now.value); writer.println("errors ${guard.errors.value}")
    }

    private suspend fun readScene(): Scene? = try {
        val all = windows
        val apps = all.filter { it.type == AccessibilityWindowInfo.TYPE_APPLICATION }
        val front = apps.firstOrNull { it.isActive } ?: apps.maxByOrNull { it.layer }
        // Android hides protected windows, such as permission dialogs, from this service. So a window that cannot be
        // read counts as private. The splash screen of an app that starts cannot be read either, but it never has the focus.
        // An app that has just opened gets a moment to become readable, or our bar would blink at every start.
        val root = front?.run { root ?: run { var r: AccessibilityNodeInfo? = null; var left = 6; while (r == null && isFocused && left-- > 0) { delay(50); r = root }; r } }
        val hidden = root == null && front?.isFocused == true
        val pkg = root?.packageName?.toString() ?: Scenes.now.value.app
        val dialog = all.any { it.type == AccessibilityWindowInfo.TYPE_SYSTEM && it.isFocused } // notification shade, fingerprint prompt, USB question
        val password = findFocus(AccessibilityNodeInfo.FOCUS_INPUT)?.isPassword == true
        val m = resources.displayMetrics
        val bar = android.graphics.Rect()
        // Settings asks some permission questions itself, in a window smaller than the screen.
        front?.getBoundsInScreen(bar)
        val question = pkg == "com.android.settings" && front != null && bar.height() < m.heightPixels * 0.8f
        // The system status bar is a thin system window at the very top. It disappears in full screen apps.
        val barShown = all.any { it.type == AccessibilityWindowInfo.TYPE_SYSTEM && it.run { getBoundsInScreen(bar); bar.top <= 0 && bar.height() in 1..statusBarHeight() * 2 && bar.width() > m.widthPixels / 2 } }
        Scene(pkg, hidden || question || password || dialog || Sensitive.app(pkg, settings.now(Sensitive.EXCLUDED).asSet()), !barShown, m.widthPixels > m.heightPixels,
            keyguard.isKeyguardLocked, audio.mode != AudioManager.MODE_NORMAL)
    } catch (_: IllegalStateException) { null } catch (_: SecurityException) { null }

    // ---------- keys ----------

    private var bothSince = 0L
    private var exit: Job? = null
    private val held = HashSet<Int>()

    /** Both volume keys together for 1.5 seconds: emergency exit. Everything else is offered to the volume panel. */
    override fun onKeyEvent(event: KeyEvent): Boolean {
        val volume = event.keyCode == KeyEvent.KEYCODE_VOLUME_UP || event.keyCode == KeyEvent.KEYCODE_VOLUME_DOWN
        if (volume) {
            if (event.action == KeyEvent.ACTION_DOWN) held += event.keyCode else held -= event.keyCode
            if (held.size == 2 && exit == null) exit = scope.launch { delay(1_500); dotCore.safeMode().enter("manual") }
            else if (held.size < 2) { exit?.cancel(); exit = null }
        }
        return running.toList().any { o -> guard.run(o.feature) { o.key(event) } == true }
    }

    // ---------- actions ----------

    private fun perform(act: Act): Boolean {
        when (act) {
            Act.BACK -> performGlobalAction(GLOBAL_ACTION_BACK)
            Act.HOME -> performGlobalAction(GLOBAL_ACTION_HOME)
            Act.RECENTS -> performGlobalAction(GLOBAL_ACTION_RECENTS)
            Act.NOTIFICATIONS -> performGlobalAction(GLOBAL_ACTION_NOTIFICATIONS)
            Act.SYSTEM_PANEL -> performGlobalAction(GLOBAL_ACTION_QUICK_SETTINGS)
            Act.LOCK -> performGlobalAction(GLOBAL_ACTION_LOCK_SCREEN)
            Act.SCREENSHOT -> scope.launch { panel.close(); delay(350); performGlobalAction(GLOBAL_ACTION_TAKE_SCREENSHOT) }
            Act.POWER -> if (power in running) power.open() else performGlobalAction(GLOBAL_ACTION_POWER_DIALOG)
            Act.PANEL -> if (panel in running) panel.open() else performGlobalAction(GLOBAL_ACTION_NOTIFICATIONS)
            else -> return false
        }
        return true
    }

    /** Quiet notification with a button that removes every overlay at once. */
    private fun exitNotification() {
        val manager = getSystemService(NotificationManager::class.java)
        if (running.none { it.feature.overlay }) return manager.cancel(EXIT)
        manager.createNotificationChannel(NotificationChannel("exit", getString(Core.string.exit_channel), NotificationManager.IMPORTANCE_LOW))
        val stop = PendingIntent.getBroadcast(this, 0, Intent(this, EmergencyReceiver::class.java), PendingIntent.FLAG_IMMUTABLE)
        val open = PendingIntent.getActivity(this, 0, Intent().setClassName(this, "com.trew.dotlook.MainActivity"), PendingIntent.FLAG_IMMUTABLE)
        manager.notify(EXIT, NotificationCompat.Builder(this, "exit").setSmallIcon(Core.drawable.ic_dots).setContentTitle(getString(Core.string.exit_title))
            .setContentText(getString(Core.string.exit_text)).setOngoing(true).setSilent(true).setShowWhen(false).setContentIntent(open)
            .addAction(0, getString(Core.string.exit_do), stop).build())
    }

    override fun onDestroy() {
        Act.service = null
        if (::overlays.isInitialized) {
            overlays.forEach { o -> runCatching { o.stop() } }
            unregisterReceiver(receiver); audio.removeOnModeChangedListener(modes)
        }
        getSystemService(NotificationManager::class.java).cancel(EXIT)
        scope.cancel()
        super.onDestroy()
    }

    private companion object { const val EXIT = 1 }
}

/** Height of the status bar in pixels, at least 24 dp. */
fun Context.statusBarHeight(): Int = getSystemService(WindowManager::class.java).currentWindowMetrics.windowInsets
    .getInsetsIgnoringVisibility(WindowInsets.Type.statusBars() or WindowInsets.Type.displayCutout()).top.coerceAtLeast((24 * resources.displayMetrics.density).toInt())
