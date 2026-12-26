package com.trew.dotlook.companion

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.MediaPlayer
import android.media.RingtoneManager
import android.media.ToneGenerator
import android.net.Uri
import android.os.Bundle
import android.os.IBinder
import android.os.PowerManager
import android.os.VibrationAttributes
import android.os.VibrationEffect
import android.os.Vibrator
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.app.NotificationCompat
import com.trew.dotlook.core.AppScope
import com.trew.dotlook.core.Occasion
import com.trew.dotlook.core.R
import com.trew.dotlook.core.Signal
import com.trew.dotlook.core.Signals
import com.trew.dotlook.core.settings
import com.trew.dotlook.core.timeFormat
import com.trew.dotlook.design.*
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.cancelChildren
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import java.time.LocalTime

/** What is ringing. [id] is the alarm, or [Alarms.TIMER_ID]. */
data class Ringing(val id: Int, val label: String, val snooze: Int)

/** Plays the alarm in a foreground service, so it goes on when the screen is off or the page is closed. */
class RingService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var player: MediaPlayer? = null
    private var tone: ToneGenerator? = null
    private var focus: AudioFocusRequest? = null
    private val audio by lazy { getSystemService(AudioManager::class.java) }
    private val vibrator by lazy { getSystemService(Vibrator::class.java) }
    private val wake by lazy { getSystemService(PowerManager::class.java).newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "dotlook:alarm") }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val now = state.value
        when (intent?.action) {
            STOP -> finish()
            SNOOZE -> { if (now != null && now.snooze > 0) AppScope.launch { Alarms.snooze(applicationContext, now.id) }; finish() }
            else -> intent?.let { begin(it.getIntExtra("id", 0)) } ?: finish()
        }
        return START_NOT_STICKY
    }

    private fun begin(id: Int) {
        val alarm = Alarms.all(this).find { it.id == id }
        val timer = id == Alarms.TIMER_ID
        val r = Ringing(id, if (timer) getString(R.string.timer_done) else alarm?.label?.ifEmpty { null } ?: getString(R.string.alarm), if (timer) 0 else alarm?.snooze ?: 10)
        startForeground(NOTE, notification(r), ServiceInfo.FOREGROUND_SERVICE_TYPE_SYSTEM_EXEMPTED)
        state.value = r; Signals.alarm.value = true
        if (timer) Signals.send(Signal(Occasion.TIMER, packageName))
        silence()
        if (!wake.isHeld) wake.acquire(LIMIT + 5_000)
        if (timer || alarm?.vibrate != false) vibrator.vibrate(VibrationEffect.createWaveform(longArrayOf(0, 500, 300, 500, 900), 0), VibrationAttributes.createForUsage(VibrationAttributes.USAGE_ALARM))
        // During a call only the vibration and the page tell about the alarm, so the call stays usable.
        if (audio.mode == AudioManager.MODE_NORMAL || audio.mode == AudioManager.MODE_RINGTONE) sound(alarm?.sound.orEmpty())
        scope.launch { delay(LIMIT); Alarms.notify(this@RingService, id, getString(R.string.alarm_missed) + ": " + r.label, System.currentTimeMillis()); finish() }
    }

    private fun sound(chosen: String) {
        val attributes = AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM).setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build()
        focus = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT).setAudioAttributes(attributes).build().also { audio.requestAudioFocus(it) }
        val gentle = settings.now(Alarms.GENTLE)
        // A chosen sound can disappear (deleted file, SD card), and an alarm must never be silent because of that.
        for (uri in listOfNotNull(chosen.ifEmpty { null }?.let(Uri::parse), RingtoneManager.getActualDefaultRingtoneUri(this, RingtoneManager.TYPE_ALARM), RingtoneManager.getValidRingtoneUri(this))) {
            val p = MediaPlayer()
            try {
                p.setAudioAttributes(attributes); p.setDataSource(this, uri); p.isLooping = true; p.prepare()
                p.setVolume(if (gentle) 0.08f else 1f, if (gentle) 0.08f else 1f); p.start(); player = p
                if (gentle) scope.launch { for (i in 1..40) { delay(500); val v = 0.08f + 0.92f * i / 40; runCatching { p.setVolume(v, v) } } }
                return
            } catch (_: Exception) { p.release() }
        }
        tone = runCatching { ToneGenerator(AudioManager.STREAM_ALARM, 100).apply { startTone(ToneGenerator.TONE_SUP_RINGTONE) } }.getOrNull()
    }

    private fun silence() {
        scope.coroutineContext.cancelChildren()
        player?.release(); player = null; tone?.release(); tone = null
        vibrator.cancel(); focus?.let(audio::abandonAudioFocusRequest); focus = null
    }

    private fun finish() { silence(); state.value = null; Signals.alarm.value = false; if (wake.isHeld) wake.release(); stopForeground(STOP_FOREGROUND_REMOVE); stopSelf() }
    override fun onDestroy() { silence(); scope.cancel(); state.value = null; Signals.alarm.value = false; if (wake.isHeld) wake.release(); super.onDestroy() }

    private fun notification(r: Ringing): Notification {
        getSystemService(NotificationManager::class.java).createNotificationChannel(NotificationChannel("ringing", getString(R.string.ring_channel), NotificationManager.IMPORTANCE_HIGH).apply { setSound(null, null); setBypassDnd(true) })
        val page = PendingIntent.getActivity(this, 0, Intent(this, RingActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_NO_USER_ACTION), Alarms.FLAGS)
        return NotificationCompat.Builder(this, "ringing").setSmallIcon(R.drawable.ic_dots).setContentTitle(r.label).setContentText(LocalTime.now().format(timeFormat()))
            .setCategory(NotificationCompat.CATEGORY_ALARM).setPriority(NotificationCompat.PRIORITY_MAX).setVisibility(NotificationCompat.VISIBILITY_PUBLIC).setOngoing(true)
            .setContentIntent(page).setFullScreenIntent(page, true)
            .apply { if (r.snooze > 0) addAction(0, getString(R.string.snooze), command(SNOOZE)) }.addAction(0, getString(R.string.stop), command(STOP)).build()
    }

    private fun command(action: String) = PendingIntent.getService(this, 0, Intent(this, RingService::class.java).setAction(action), Alarms.FLAGS)

    companion object {
        val state = MutableStateFlow<Ringing?>(null)
        internal const val STOP = "stop"; internal const val SNOOZE = "snooze"
        private const val NOTE = 1; private const val LIMIT = 10 * 60_000L
        fun start(c: Context, id: Int) { c.startForegroundService(Intent(c, RingService::class.java).putExtra("id", id)) }
    }
}

/** Full-screen page of a ringing alarm. It shows over the lock screen but never unlocks it. */
class RingActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        fun send(action: String) { startService(Intent(this, RingService::class.java).setAction(action)) }
        setContent { DotTheme(forceDark = true) {
            val r by RingService.state.collectAsState()
            LaunchedEffect(r) { if (r == null) finish() }
            BackHandler { } // leaving by accident would hide the buttons
            val look = Dot.look
            val time by rememberTicks(1_000) { LocalTime.now() }
            Column(Modifier.fillMaxSize().background(look.background).safeDrawingPadding().padding(28.dp), Arrangement.SpaceBetween, Alignment.CenterHorizontally) {
                Spacer(Modifier.height(1.dp))
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    DotRing((time.second + 1) / 60f, Modifier.size(300.dp), 60, look.accent) { MatrixText(time.format(timeFormat()), 64.dp) }
                    Spacer(Modifier.height(28.dp))
                    DotText(r?.label.orEmpty(), style = Type.display, align = TextAlign.Center, maxLines = 3)
                }
                Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    if ((r?.snooze ?: 0) > 0) DotButton(stringResource(R.string.snooze_n, r!!.snooze), Modifier.fillMaxWidth().heightIn(min = 84.dp), "moon", primary = false) { send(RingService.SNOOZE) }
                    DotButton(stringResource(R.string.stop), Modifier.fillMaxWidth().heightIn(min = 84.dp), "check", danger = true) { send(RingService.STOP) }
                }
            }
        } }
    }
}

/** A value read again every [every] milliseconds while it is on screen. */
@Composable
fun <T> rememberTicks(every: Long, running: Boolean = true, read: () -> T): State<T> {
    val current by rememberUpdatedState(read)
    return produceState(read(), every, running) { value = current(); while (running) { delay(every); value = current() } }
}
