package com.trew.dotlook.companion

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.media.MediaPlayer
import android.media.MediaRecorder
import android.net.Uri
import android.os.IBinder
import android.provider.MediaStore
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.app.NotificationCompat
import com.trew.dotlook.core.*
import com.trew.dotlook.core.R
import com.trew.dotlook.design.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import com.trew.dotlook.core.R as Core

data class Recording(val uri: Uri, val name: String, val time: Long, val length: Long)

/** [since] is when the running part started, [before] what was recorded earlier; both in milliseconds. */
data class RecordState(val since: Long = 0, val before: Long = 0, val paused: Boolean = false) {
    fun length(now: Long = System.currentTimeMillis()) = before + if (paused || since == 0L) 0 else now - since
}

/** Records to Recordings/DotLook. A foreground service, because Android stops the microphone of hidden apps otherwise. */
class RecordService : Service() {
    private var recorder: MediaRecorder? = null
    private var uri: Uri? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val s = state.value
        when (intent?.action) {
            "stop" -> finish()
            "pause" -> if (s != null) runCatching {
                if (s.paused) { recorder?.resume(); state.value = s.copy(since = System.currentTimeMillis(), paused = false) }
                else { recorder?.pause(); state.value = RecordState(0, s.length(), true) }
            }
            else -> if (s == null) begin()
        }
        return START_NOT_STICKY
    }

    private fun begin() {
        getSystemService(NotificationManager::class.java).createNotificationChannel(NotificationChannel("recorder", getString(R.string.t_recorder), NotificationManager.IMPORTANCE_LOW))
        val open = PendingIntent.getActivity(this, 3, Act.companion(this, "recorder"), Alarms.FLAGS)
        val stop = PendingIntent.getService(this, 0, Intent(this, RecordService::class.java).setAction("stop"), Alarms.FLAGS)
        try {
            startForeground(3, NotificationCompat.Builder(this, "recorder").setSmallIcon(R.drawable.ic_dots).setContentTitle(getString(R.string.recording)).setOngoing(true).setUsesChronometer(true)
                .setContentIntent(open).addAction(0, getString(R.string.stop), stop).build(), ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE)
            val name = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH.mm.ss")) + ".m4a"
            uri = contentResolver.insert(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, ContentValues().apply {
                put(MediaStore.Audio.Media.DISPLAY_NAME, name); put(MediaStore.Audio.Media.MIME_TYPE, "audio/mp4"); put(MediaStore.Audio.Media.RELATIVE_PATH, FOLDER); put(MediaStore.Audio.Media.IS_PENDING, 1)
            })
            recorder = MediaRecorder(this).apply {
                setAudioSource(MediaRecorder.AudioSource.MIC); setOutputFormat(MediaRecorder.OutputFormat.MPEG_4); setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
                setAudioEncodingBitRate(128_000); setAudioSamplingRate(44_100)
                contentResolver.openFileDescriptor(uri!!, "w")!!.use { setOutputFile(it.fileDescriptor); prepare() }
                setOnErrorListener { _, _, _ -> finish() }
                start()
            }
            level = { recorder?.maxAmplitude ?: 0 }
            state.value = RecordState(System.currentTimeMillis())
        } catch (e: Exception) { error.value = e.message ?: e.javaClass.simpleName; finish(false) }
    }

    private fun finish(keep: Boolean = true) {
        // stop() throws when nothing was recorded yet; then there is no usable file either.
        val good = recorder != null && runCatching { recorder?.stop() }.isSuccess && keep
        recorder?.release(); recorder = null; level = null
        uri?.let { if (good) contentResolver.update(it, ContentValues().apply { put(MediaStore.Audio.Media.IS_PENDING, 0) }, null, null) else contentResolver.delete(it, null, null) }
        uri = null; state.value = null; saved.value++
        stopForeground(STOP_FOREGROUND_REMOVE); stopSelf()
    }

    override fun onDestroy() { if (recorder != null) finish(); super.onDestroy() }

    companion object {
        const val FOLDER = "Recordings/DotLook/"
        val state = MutableStateFlow<RecordState?>(null)
        val saved = MutableStateFlow(0)
        val error = MutableStateFlow<String?>(null)
        internal var level: (() -> Int)? = null
        fun send(c: Context, action: String) { error.value = null; val i = Intent(c, RecordService::class.java).setAction(action); if (action == "start") c.startForegroundService(i) else c.startService(i) }

        fun list(c: Context): List<Recording> = buildList {
            val col = arrayOf(MediaStore.Audio.Media._ID, MediaStore.Audio.Media.DISPLAY_NAME, MediaStore.Audio.Media.DATE_ADDED, MediaStore.Audio.Media.DURATION)
            c.contentResolver.query(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, col, "${MediaStore.Audio.Media.RELATIVE_PATH} = ?", arrayOf(FOLDER), "${MediaStore.Audio.Media.DATE_ADDED} DESC")?.use {
                while (it.moveToNext()) add(Recording(ContentUris.withAppendedId(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, it.getLong(0)), it.getString(1).orEmpty(), it.getLong(2) * 1000, it.getLong(3)))
            }
        }
    }
}

@Composable
fun RecorderApp(onBack: () -> Unit) {
    val context = LocalContext.current; val scope = rememberCoroutineScope()
    val state by RecordService.state.collectAsState(); val saved by RecordService.saved.collectAsState(); val error by RecordService.error.collectAsState()
    var again by remember { mutableIntStateOf(0) }
    val list by produceState<List<Recording>?>(null, saved, again) { value = withContext(Dispatchers.IO) { runCatching { RecordService.list(context) }.getOrDefault(emptyList()) } }
    var asking by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf<Recording?>(null) }
    val player = remember { MediaPlayer() }
    var playing by remember { mutableStateOf<Uri?>(null) }
    var part by remember { mutableFloatStateOf(0f) }
    DisposableEffect(Unit) { onDispose { player.release() } }
    LaunchedEffect(playing) { while (playing != null) { part = runCatching { player.currentPosition / player.duration.toFloat().coerceAtLeast(1f) }.getOrDefault(0f); delay(100) } }
    fun play(r: Recording) {
        if (playing == r.uri) { runCatching { player.stop() }; playing = null; return }
        runCatching { player.reset(); player.setDataSource(context, r.uri); player.setOnCompletionListener { playing = null }; player.prepare(); player.start() }.onSuccess { playing = r.uri }
    }
    fun begin() { runCatching { player.reset() }; playing = null; RecordService.send(context, "start") }

    DotScreen(stringResource(Core.string.t_recorder), onBack) {
        item { DotCard {
            Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(18.dp)) {
                val s = state
                val length by rememberTicks(200, s != null && !s.paused) { RecordService.state.value?.length() ?: 0 }
                MatrixText((if (s == null) 0 else if (s.paused) s.before else length).asClock(), 54.dp, Modifier.padding(top = 12.dp))
                Levels(s != null && !s.paused)
                if (s == null) DotButton(stringResource(Core.string.record), Modifier.fillMaxWidth(), "record", danger = true) { if (Permission.MICROPHONE.granted(context)) begin() else asking = true }
                else Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    DotButton(stringResource(if (s.paused) Core.string.resume else Core.string.pause), Modifier.weight(1f), if (s.paused) "record" else "pause", primary = false) { RecordService.send(context, "pause") }
                    DotButton(stringResource(Core.string.stop), Modifier.weight(1f), "stop") { RecordService.send(context, "stop") }
                }
                error?.let { DotText(it, color = Dot.look.accent) }
            }
        } }
        if (list?.isEmpty() == true) item { DotText(stringResource(Core.string.rec_empty), color = Dot.look.dim) }
        list?.forEach { r -> item(key = r.uri.toString()) {
            val on = playing == r.uri
            DotCard(padding = 12) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    DotIconButton(if (on) "stop" else "play", stringResource(if (on) Core.string.stop else Core.string.play_x, r.name), active = on) { play(r) }
                    Column(Modifier.weight(1f)) {
                        DotText(r.name.removeSuffix(".m4a"), style = Type.strong, maxLines = 1)
                        if (on) DotMeter(part, Modifier.padding(top = 6.dp), 30, Dot.look.accent)
                        else DotText(r.length.asClock() + " · " + Instant.ofEpochMilli(r.time).atZone(ZoneId.systemDefault()).let { it.format(day("dMMM")) + " " + it.format(context.timeFormat()) }, style = Type.small, color = Dot.look.dim)
                    }
                    DotIconButton("more", stringResource(Core.string.edit), size = 44.dp) { editing = r }
                }
            }
        } }
        item { DotText(stringResource(Core.string.rec_folder, RecordService.FOLDER), style = Type.small, color = Dot.look.dim) }
    }
    if (asking) PermissionDialog(Permission.MICROPHONE) { asking = false }
    editing?.let { r -> DotDialog({ editing = null }, stringResource(Core.string.edit)) {
        var name by remember { mutableStateOf(r.name.removeSuffix(".m4a")) }
        // Files from an earlier installation belong to nobody, so Android refuses changes; then the list simply stays as it is.
        fun act(block: () -> Unit) { scope.launch { withContext(Dispatchers.IO) { runCatching(block) }; again++; editing = null } }
        DotField(name, { name = it.take(80) }, stringResource(Core.string.name))
        DotButton(stringResource(Core.string.save), Modifier.fillMaxWidth(), enabled = name.isNotBlank()) {
            val clean = name.trim().replace(Regex("[/\\\\:*?\"<>|]"), "-") + ".m4a"
            act { context.contentResolver.update(r.uri, ContentValues().apply { put(MediaStore.Audio.Media.DISPLAY_NAME, clean) }, null, null) }
        }
        DotButton(stringResource(Core.string.share), Modifier.fillMaxWidth(), "share", primary = false) { context.shareFile(r.uri, "audio/mp4"); editing = null }
        DotButton(stringResource(Core.string.delete), Modifier.fillMaxWidth(), "trash", danger = true) { if (playing == r.uri) { runCatching { player.stop() }; playing = null }; act { context.contentResolver.delete(r.uri, null, null) } }
    } }
}

internal fun Context.shareFile(uri: Uri, type: String) = openSafely(Intent.createChooser(Intent(Intent.ACTION_SEND).setType(type).putExtra(Intent.EXTRA_STREAM, uri).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION), null))

/** The last three seconds of loudness as columns of dots. */
@Composable
private fun Levels(on: Boolean) {
    val look = Dot.look
    val values by produceState(List(36) { 0f }, on) { while (on) { delay(80); value = value.drop(1) + (kotlin.math.sqrt((RecordService.level?.invoke() ?: 0) / 32767f)) } }
    androidx.compose.foundation.Canvas(Modifier.fillMaxWidth().height(72.dp)) {
        val gap = size.width / values.size; val rows = (size.height / gap).toInt()
        values.forEachIndexed { x, v -> for (y in 0 until rows) {
            val from = kotlin.math.abs(y - (rows - 1) / 2f) / (rows / 2f)
            drawCircle(if (from <= v) (if (x == values.lastIndex) look.accent else look.text) else look.line, gap / 2 * look.dot, androidx.compose.ui.geometry.Offset(gap * (x + 0.5f), gap * (y + 0.5f)))
        } }
    }
}
