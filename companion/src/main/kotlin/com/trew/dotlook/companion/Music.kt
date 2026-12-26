package com.trew.dotlook.companion

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.ContentUris
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ServiceInfo
import android.graphics.Bitmap
import android.graphics.drawable.Icon
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.MediaMetadata
import android.media.MediaPlayer
import android.media.session.MediaSession
import android.media.session.PlaybackState
import android.net.Uri
import android.os.IBinder
import android.os.PowerManager
import android.provider.MediaStore
import android.util.Size
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.trew.dotlook.core.Act
import com.trew.dotlook.core.Permission
import com.trew.dotlook.core.R
import com.trew.dotlook.core.asClock
import com.trew.dotlook.design.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.withContext

data class Track(val id: Long, val title: String, val artist: String, val album: String, val length: Long) {
    val uri: Uri get() = ContentUris.withAppendedId(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, id)
}

enum class Repeat { OFF, ALL, ONE }

/** The play order. [order] holds positions in [tracks]; [at] is a position in [order]. */
data class Queue(val tracks: List<Track> = emptyList(), val order: List<Int> = emptyList(), val at: Int = 0, val shuffle: Boolean = false, val repeat: Repeat = Repeat.OFF) {
    val current get() = order.getOrNull(at)?.let(tracks::get)

    /** [byHand]: the owner pressed next, so "repeat one" does not hold the song. Null when the music ends. */
    fun next(byHand: Boolean): Queue? = when {
        tracks.isEmpty() -> null
        repeat == Repeat.ONE && !byHand -> this
        at + 1 < order.size -> copy(at = at + 1)
        repeat != Repeat.OFF || byHand -> copy(at = 0)
        else -> null
    }
    fun previous(): Queue = copy(at = if (at > 0) at - 1 else if (repeat == Repeat.OFF) 0 else order.lastIndex.coerceAtLeast(0))

    /** The current song keeps playing; only what comes after it changes. */
    fun shuffled(on: Boolean): Queue {
        val now = order.getOrNull(at) ?: return copy(shuffle = on)
        return if (on) copy(order = listOf(now) + (tracks.indices - now).shuffled(), at = 0, shuffle = true) else copy(order = tracks.indices.toList(), at = now, shuffle = false)
    }
}

object Music {
    val queue = MutableStateFlow(Queue())
    val playing = MutableStateFlow(false)
    internal var position: (() -> Long)? = null

    fun play(c: Context, tracks: List<Track>, index: Int) {
        queue.value = Queue(tracks, tracks.indices.toList(), index, repeat = queue.value.repeat).let { if (queue.value.shuffle) it.shuffled(true) else it }
        send(c, "load")
    }
    fun send(c: Context, action: String, value: Long = 0) { val i = Intent(c, MusicService::class.java).setAction(action).putExtra("value", value); if (action == "load" || action == "play") c.startForegroundService(i) else runCatching { c.startService(i) } }

    fun all(c: Context): List<Track> = buildList<Track> {
        val col = arrayOf(MediaStore.Audio.Media._ID, MediaStore.Audio.Media.TITLE, MediaStore.Audio.Media.ARTIST, MediaStore.Audio.Media.ALBUM, MediaStore.Audio.Media.DURATION)
        c.contentResolver.query(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, col, "${MediaStore.Audio.Media.IS_MUSIC} != 0", null, null)?.use {
            while (it.moveToNext()) add(Track(it.getLong(0), it.getString(1).orEmpty(), it.getString(2).orEmpty().takeIf { a -> a != MediaStore.UNKNOWN_STRING }.orEmpty(), it.getString(3).orEmpty(), it.getLong(4)))
        }
    }.sortedWith(compareBy(java.text.Collator.getInstance()) { it.title })

    fun art(c: Context, t: Track, size: Int): Bitmap? = runCatching { c.contentResolver.loadThumbnail(t.uri, Size(size, size), null) }.getOrNull()
}

/** Plays the queue. Its media session is what headphones, the lock screen and the DotLook panel control. */
class MusicService : Service() {
    private var player: MediaPlayer? = null
    private var ready = false
    private var wanted = false // should play as soon as possible; also remembers a pause caused by a phone call
    private var failures = 0
    private lateinit var session: MediaSession
    private val audio by lazy { getSystemService(AudioManager::class.java) }
    private val attributes = AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build()
    private val focus by lazy { AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN).setAudioAttributes(attributes).setOnAudioFocusChangeListener { change ->
        when (change) {
            AudioManager.AUDIOFOCUS_GAIN -> { player?.setVolume(1f, 1f); if (wanted) start() }
            AudioManager.AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK -> player?.setVolume(0.25f, 0.25f)
            AudioManager.AUDIOFOCUS_LOSS_TRANSIENT -> { val again = wanted; pause(); wanted = again }
            AudioManager.AUDIOFOCUS_LOSS -> pause()
        }
    }.build() }
    private val unplugged = object : BroadcastReceiver() { override fun onReceive(c: Context, i: Intent) = pause() } // headphones removed

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        getSystemService(NotificationManager::class.java).createNotificationChannel(NotificationChannel("music", getString(R.string.wi_music), NotificationManager.IMPORTANCE_LOW))
        session = MediaSession(this, "DotLook").apply {
            setCallback(object : MediaSession.Callback() {
                override fun onPlay() = start(); override fun onPause() = pause(); override fun onStop() = close()
                override fun onSkipToNext() = skip(true); override fun onSkipToPrevious() = back(); override fun onSeekTo(pos: Long) = seek(pos)
            })
            isActive = true
        }
        ContextCompat.registerReceiver(this, unplugged, IntentFilter(AudioManager.ACTION_AUDIO_BECOMING_NOISY), ContextCompat.RECEIVER_NOT_EXPORTED)
        Music.position = { if (ready) runCatching { player?.currentPosition?.toLong() }.getOrNull() ?: 0 else 0 }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            "load" -> { failures = 0; load() }
            "play" -> start(); "pause" -> pause(); "next" -> skip(true); "previous" -> back(); "close" -> close()
            "seek" -> seek(intent.getLongExtra("value", 0))
            else -> close()
        }
        return START_NOT_STICKY
    }

    private fun load() {
        val t = Music.queue.value.current ?: return close()
        wanted = true; ready = false
        player?.release()
        front()
        player = MediaPlayer().apply {
            setAudioAttributes(attributes); setWakeMode(this@MusicService, PowerManager.PARTIAL_WAKE_LOCK)
            setOnPreparedListener { ready = true; failures = 0; if (wanted) this@MusicService.start() else publish() } // plain start() would be the player's own
            setOnCompletionListener { skip(false) }
            setOnErrorListener { _, _, _ -> failed(); true }
            try { setDataSource(this@MusicService, t.uri); prepareAsync() } catch (_: Exception) { failed() }
        }
        publish()
    }

    /** Skips a broken or deleted file, but gives up when the whole queue is unreadable. */
    private fun failed() { ready = false; if (++failures >= Music.queue.value.tracks.size) close() else skip(true) }

    private fun start() {
        wanted = true
        if (player == null) return load()
        if (!ready) return
        if (audio.requestAudioFocus(focus) != AudioManager.AUDIOFOCUS_REQUEST_GRANTED) { wanted = false; return publish() }
        player?.start(); Music.playing.value = true; front(); publish()
    }

    private fun pause() {
        wanted = false
        if (ready) runCatching { player?.pause() }
        Music.playing.value = false; publish()
        stopForeground(STOP_FOREGROUND_DETACH) // the notification stays and can now be swiped away
    }

    private fun skip(byHand: Boolean) { val q = Music.queue.value.next(byHand); if (q == null) { seek(0); pause() } else { Music.queue.value = q; load() } }
    private fun back() { if ((Music.position?.invoke() ?: 0) > 4_000) seek(0) else { Music.queue.value = Music.queue.value.previous(); load() } }
    private fun seek(ms: Long) { if (ready) player?.seekTo(ms, MediaPlayer.SEEK_CLOSEST); publish() }
    private fun close() { wanted = false; Music.playing.value = false; stopForeground(STOP_FOREGROUND_REMOVE); getSystemService(NotificationManager::class.java).cancel(NOTE); stopSelf() }

    private fun publish() {
        val t = Music.queue.value.current ?: return
        session.setMetadata(MediaMetadata.Builder().putString(MediaMetadata.METADATA_KEY_TITLE, t.title).putString(MediaMetadata.METADATA_KEY_ARTIST, t.artist).putString(MediaMetadata.METADATA_KEY_ALBUM, t.album)
            .putLong(MediaMetadata.METADATA_KEY_DURATION, t.length).putBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART, art(t)).build())
        session.setPlaybackState(PlaybackState.Builder().setActions(PlaybackState.ACTION_PLAY or PlaybackState.ACTION_PAUSE or PlaybackState.ACTION_PLAY_PAUSE or PlaybackState.ACTION_SKIP_TO_NEXT or
            PlaybackState.ACTION_SKIP_TO_PREVIOUS or PlaybackState.ACTION_SEEK_TO or PlaybackState.ACTION_STOP)
            .setState(if (Music.playing.value) PlaybackState.STATE_PLAYING else PlaybackState.STATE_PAUSED, Music.position?.invoke() ?: 0, 1f).build())
        if (player != null) getSystemService(NotificationManager::class.java).notify(NOTE, notification())
    }

    private var artOf: Pair<Long, Bitmap?>? = null
    private fun art(t: Track): Bitmap? = (artOf?.takeIf { it.first == t.id } ?: (t.id to Music.art(this, t, 512)).also { artOf = it }).second

    // Android refuses to start the foreground state from the background in rare cases; the music then pauses instead of crashing.
    private fun front() { try { startForeground(NOTE, notification(), ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK) } catch (e: IllegalStateException) { android.util.Log.w("DotLook", "music service not in front", e); Music.playing.value = false } }

    private fun notification(): Notification {
        val t = Music.queue.value.current
        fun button(icon: Int, label: Int, action: String, code: Int) = Notification.Action.Builder(Icon.createWithResource(this, icon), getString(label), PendingIntent.getService(this, code, Intent(this, MusicService::class.java).setAction(action), Alarms.FLAGS)).build()
        return Notification.Builder(this, "music").setSmallIcon(R.drawable.ic_dots).setContentTitle(t?.title ?: getString(R.string.wi_music)).setContentText(t?.artist).setLargeIcon(t?.let(::art))
            .setContentIntent(PendingIntent.getActivity(this, 4, Act.companion(this, "music"), Alarms.FLAGS)).setDeleteIntent(PendingIntent.getService(this, 5, Intent(this, MusicService::class.java).setAction("close"), Alarms.FLAGS))
            .addAction(button(android.R.drawable.ic_media_previous, R.string.previous, "previous", 1))
            .addAction(if (Music.playing.value) button(android.R.drawable.ic_media_pause, R.string.pause, "pause", 2) else button(android.R.drawable.ic_media_play, R.string.play, "play", 3))
            .addAction(button(android.R.drawable.ic_media_next, R.string.next, "next", 4))
            .setStyle(Notification.MediaStyle().setMediaSession(session.sessionToken).setShowActionsInCompactView(0, 1, 2)).setVisibility(Notification.VISIBILITY_PUBLIC).build()
    }

    override fun onDestroy() {
        unregisterReceiver(unplugged); audio.abandonAudioFocusRequest(focus); session.release(); player?.release(); player = null
        Music.playing.value = false; Music.position = null; super.onDestroy()
    }

    private companion object { const val NOTE = 4 }
}

@Composable
fun MusicApp(onBack: () -> Unit) {
    val context = LocalContext.current
    var asking by remember { mutableStateOf(false) }
    val allowed = onEachResume(asking) { Permission.AUDIO.granted(it) }
    val tracks by produceState<List<Track>?>(null, allowed) { value = if (allowed) withContext(Dispatchers.IO) { Music.all(context) } else null }
    val queue by Music.queue.collectAsState(); val playing by Music.playing.collectAsState()
    var query by rememberSaveable { mutableStateOf("") }
    var large by rememberSaveable { mutableStateOf(false) }
    val now = queue.current
    DotScreen(stringResource(R.string.wi_music), onBack, footer = if (now == null) null else ({ Player(now, queue, playing, large) { large = !large } })) {
        if (!allowed) { item { DotEmpty("music", stringResource(R.string.p_audio_why), stringResource(R.string.allow)) { asking = true } }; return@DotScreen }
        if (tracks?.isEmpty() == true) item { DotEmpty("music", stringResource(R.string.music_none)) }
        if (!tracks.isNullOrEmpty()) item { DotField(query, { query = it }, stringResource(R.string.search), glyph = "search") }
        val shown = tracks.orEmpty().filter { t -> query.isBlank() || listOf(t.title, t.artist, t.album).any { it.contains(query.trim(), true) } }
        items(shown.size, { shown[it].id }) { i ->
            val t = shown[i]; val on = t.id == now?.id
            DotRow(t.title, Modifier.press { if (on) Music.send(context, if (playing) "pause" else "play") else Music.play(context, shown, i) }, listOf(t.artist, t.length.asClock()).filter { it.isNotEmpty() }.joinToString(" · "), if (on) (if (playing) "pause" else "play") else "music")
        }
    }
    if (asking) PermissionDialog(Permission.AUDIO) { asking = false }
}

@Composable
private fun Player(t: Track, queue: Queue, playing: Boolean, large: Boolean, onSize: () -> Unit) {
    val context = LocalContext.current; val look = Dot.look
    val art by produceState<Bitmap?>(null, t.id) { value = withContext(Dispatchers.IO) { Music.art(context, t, 800) } }
    val time by rememberTicks(500, playing) { Music.position?.invoke() ?: 0 }
    var drag by remember { mutableStateOf<Float?>(null) }
    Column(verticalArrangement = Arrangement.spacedBy(10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        if (large) {
            val shape = Modifier.widthIn(max = 260.dp).fillMaxWidth(0.66f).aspectRatio(1f).clip(look.shape())
            art?.let { Image(it.asImageBitmap(), null, shape, contentScale = ContentScale.Crop) } ?: Box(shape, Alignment.Center) { GlyphIcon("music", size = 120.dp, dots = true) }
        }
        Row(Modifier.fillMaxWidth().press(onClick = onSize, role = null), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) { DotText(t.title, style = Type.strong, maxLines = 1); if (t.artist.isNotEmpty()) DotText(t.artist, style = Type.small, color = look.dim, maxLines = 1) }
            GlyphIcon(if (large) "down" else "up", size = 20.dp, color = look.dim)
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            val at = drag?.let { (it * t.length).toLong() } ?: time
            DotText(at.asClock(), Modifier.widthIn(min = 44.dp), Type.small, look.dim)
            DotSlider(drag ?: (time / t.length.toFloat().coerceAtLeast(1f)).coerceIn(0f, 1f), { drag = it }, Modifier.weight(1f), label = stringResource(R.string.position), dots = 32, height = 32.dp) { drag?.let { Music.send(context, "seek", (it * t.length).toLong()) }; drag = null }
            DotText(t.length.asClock(), Modifier.widthIn(min = 44.dp), Type.small, look.dim, align = TextAlign.End)
        }
        Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
            DotIconButton("shuffle", stringResource(R.string.shuffle), active = queue.shuffle) { Music.queue.value = queue.shuffled(!queue.shuffle) }
            DotIconButton("previous", stringResource(R.string.previous)) { Music.send(context, "previous") }
            DotIconButton(if (playing) "pause" else "play", stringResource(R.string.play_pause), active = true, size = 64.dp) { Music.send(context, if (playing) "pause" else "play") }
            DotIconButton("next", stringResource(R.string.next)) { Music.send(context, "next") }
            DotIconButton(if (queue.repeat == Repeat.ONE) "repeat1" else "repeat", stringResource(when (queue.repeat) { Repeat.OFF -> R.string.repeat_off; Repeat.ALL -> R.string.repeat_all; Repeat.ONE -> R.string.repeat_one }), active = queue.repeat != Repeat.OFF) {
                Music.queue.value = queue.copy(repeat = Repeat.entries[(queue.repeat.ordinal + 1) % 3])
            }
        }
    }
}
