package com.trew.dotlook.sounds

import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.media.RingtoneManager
import android.net.Uri
import android.os.Environment
import android.provider.MediaStore
import androidx.annotation.StringRes
import com.trew.dotlook.core.R
import com.trew.dotlook.design.Note
import com.trew.dotlook.design.Synth
import com.trew.dotlook.revert.Owner
import com.trew.dotlook.revert.RevertEngine
import com.trew.dotlook.revert.Targets
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.pow

enum class SoundKind(val type: Int, val folder: String, val flag: String, val usage: Int, @param:StringRes val title: Int) {
    RINGTONE(RingtoneManager.TYPE_RINGTONE, Environment.DIRECTORY_RINGTONES, MediaStore.Audio.Media.IS_RINGTONE, AudioAttributes.USAGE_NOTIFICATION_RINGTONE, R.string.t_ringtone),
    NOTIFICATION(RingtoneManager.TYPE_NOTIFICATION, Environment.DIRECTORY_NOTIFICATIONS, MediaStore.Audio.Media.IS_NOTIFICATION, AudioAttributes.USAGE_NOTIFICATION, R.string.t_notification),
    ALARM(RingtoneManager.TYPE_ALARM, Environment.DIRECTORY_ALARMS, MediaStore.Audio.Media.IS_ALARM, AudioAttributes.USAGE_ALARM, R.string.t_alarm),
}

/** Pitch of a piano key: 0 is A4 (440 Hz), 12 is one octave higher. */
private fun key(n: Int) = 440f * 2f.pow(n / 12f)

/** Short score notation: "0 . 7 12" plays keys in order, "." is a rest. */
private fun line(score: String, step: Float, length: Float = step * 1.6f, at: Float = 0f, volume: Float = 0.55f, decay: Float = 7f, bright: Float = 0.2f) =
    score.split(' ').mapIndexedNotNull { i, s -> s.toIntOrNull()?.let { Note(at + i * step, length, key(it), volume, decay, bright) } }

private fun repeat(times: Int, every: Float, part: List<Note>) = (0 until times).flatMap { n -> part.map { it.copy(at = it.at + n * every) } }

/** The original DotLook sounds. File names are proper names and stay the same in every language. */
enum class DotSound(val kind: SoundKind, val label: String, val notes: () -> List<Note>) {
    RELAY(SoundKind.RINGTONE, "Relay", { repeat(3, 2.4f, line("3 . 3 10 . 15 . 10 3 . 3 8 . 12 . 8", 0.13f)) }),
    SIGNAL(SoundKind.RINGTONE, "Signal", { repeat(3, 2f, line("12 12 . 7 . 12 12 . 7 .", 0.11f, bright = 0.45f) + line("-12 . . . . -5 . . . .", 0.11f, 0.5f, volume = 0.4f, decay = 3f)) }),
    LANTERN(SoundKind.RINGTONE, "Lantern", { repeat(2, 3.6f, line("0 4 7 11 14 11 7 4 -3 0 4 7 12 7 4 0", 0.2f, 0.9f, decay = 3.5f)) }),
    TURBINE(SoundKind.RINGTONE, "Turbine", { repeat(4, 1.5f, (0..11).map { Note(it * 0.055f, 0.09f, key(-9 + it * 2), 0.5f, 12f, 0.5f) }) }),
    MODEM(SoundKind.RINGTONE, "Modem", { repeat(3, 2.2f, line("19 7 19 7 . 22 10 22 10 . 26 14", 0.09f, 0.1f, decay = 9f, bright = 0.7f)) }),
    PRISM(SoundKind.RINGTONE, "Prism", { repeat(2, 3.4f, line("12 19 24 28 24 19 12 16 19 24 31 24", 0.24f, 1.4f, volume = 0.42f, decay = 2.6f, bright = 0.08f) + line("-12 . . . . . -8 . . . . .", 0.24f, 1.5f, volume = 0.35f, decay = 2f)) }),
    PIP(SoundKind.NOTIFICATION, "Pip", { line("15 22", 0.075f, 0.16f, decay = 18f) }),
    KNOCK(SoundKind.NOTIFICATION, "Knock", { listOf(Note(0f, 0.09f, 330f, 0.8f, 45f, 0.6f), Note(0.12f, 0.12f, 247f, 0.8f, 38f, 0.6f)) }),
    DROP(SoundKind.NOTIFICATION, "Drop", { line("24 19 12", 0.055f, 0.3f, decay = 11f) }),
    ORBIT(SoundKind.NOTIFICATION, "Orbit", { line("7 14 19 26", 0.07f, 0.5f, decay = 6f, bright = 0.1f) }),
    CLACK(SoundKind.NOTIFICATION, "Clack", { listOf(Note(0f, 0.02f, 2100f, 0.7f, 150f, 0.8f), Note(0.05f, 0.03f, 1300f, 0.7f, 110f, 0.8f), Note(0.11f, 0.2f, 660f, 0.35f, 16f)) }),
    GLINT(SoundKind.NOTIFICATION, "Glint", { line("31 36", 0.09f, 0.7f, volume = 0.4f, decay = 6f, bright = 0.05f) }),
    BYTE(SoundKind.NOTIFICATION, "Byte", { line("12 . 12 24", 0.05f, 0.06f, decay = 20f, bright = 0.8f) }),
    SONAR(SoundKind.NOTIFICATION, "Sonar", { listOf(Note(0f, 1.1f, 988f, 0.55f, 4.5f, 0.05f)) }),
    DAWN(SoundKind.ALARM, "Dawn", { (0..7).flatMap { n -> line("0 7 12 16", 0.25f, 1.2f, n * 1.6f, 0.2f + n * 0.06f, 2.5f) } }),
    REVEILLE(SoundKind.ALARM, "Reveille", { repeat(6, 1.2f, line("12 12 12 . 16 .", 0.12f, 0.14f, decay = 5f, bright = 0.5f)) }),
    BEACON(SoundKind.ALARM, "Beacon", { repeat(5, 1.4f, line("7 14 19 . 7 14 19 .", 0.13f, 0.3f, volume = 0.6f, decay = 6f, bright = 0.4f)) }),
    PENDULUM(SoundKind.ALARM, "Pendulum", { repeat(8, 1f, listOf(Note(0f, 0.3f, key(3), 0.6f, 8f, 0.4f), Note(0.5f, 0.3f, key(-2), 0.6f, 8f, 0.4f))) }),
}

@Singleton
class SoundInstaller @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val engine: RevertEngine,
    private val targets: Targets,
) {
    private var player: MediaPlayer? = null

    /** Plays [sound] once. Only called from a visible screen, as Android 17 requires. */
    suspend fun preview(sound: DotSound) {
        val file = File(context.cacheDir, "preview_${sound.name}.wav")
        withContext(Dispatchers.Default) { if (!file.exists()) file.writeBytes(Synth.wav(Synth.render(sound.notes()))) }
        stop()
        player = MediaPlayer().apply {
            setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).build())
            setDataSource(file.path); prepare(); start()
        }
    }

    fun stop() { player?.release(); player = null }

    /** Saves the sound where Android's own sound picker finds it, and makes it the default through the journal. */
    suspend fun assign(sound: DotSound) {
        val uri = withContext(Dispatchers.IO) { find(sound) ?: insert(sound) }
        engine.apply(Owner.SOUNDS, targets.sound(sound.kind.type), uri.toString())
    }

    suspend fun current(kind: SoundKind): String? = targets.sound(kind.type).read()
    fun uriOf(sound: DotSound): String? = find(sound)?.toString()

    private val store = MediaStore.Audio.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)

    private fun find(sound: DotSound): Uri? = context.contentResolver.query(
        store, arrayOf(MediaStore.MediaColumns._ID),
        "${MediaStore.MediaColumns.DISPLAY_NAME} = ? AND ${MediaStore.MediaColumns.RELATIVE_PATH} = ?",
        arrayOf(fileName(sound), path(sound)), null,
    )?.use { if (it.moveToFirst()) ContentUris.withAppendedId(store, it.getLong(0)) else null }

    private fun insert(sound: DotSound): Uri {
        val values = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, fileName(sound))
            put(MediaStore.MediaColumns.MIME_TYPE, "audio/x-wav")
            put(MediaStore.MediaColumns.RELATIVE_PATH, path(sound))
            put(MediaStore.Audio.Media.TITLE, "DotLook ${sound.label}")
            put(sound.kind.flag, true)
            put(MediaStore.MediaColumns.IS_PENDING, 1)
        }
        val uri = checkNotNull(context.contentResolver.insert(store, values)) { "The sound could not be saved" }
        context.contentResolver.openOutputStream(uri)!!.use { it.write(Synth.wav(Synth.render(sound.notes()))) }
        context.contentResolver.update(uri, ContentValues().apply { put(MediaStore.MediaColumns.IS_PENDING, 0) }, null, null)
        return uri
    }

    private fun fileName(sound: DotSound) = "DotLook ${sound.label}.wav"
    private fun path(sound: DotSound) = "${sound.kind.folder}/DotLook/"
}
