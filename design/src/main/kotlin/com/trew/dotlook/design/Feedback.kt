package com.trew.dotlook.design

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.SoundPool
import android.os.VibrationEffect
import android.os.VibrationEffect.Composition
import android.os.Vibrator
import android.os.VibratorManager
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import com.trew.dotlook.core.AppScope
import com.trew.dotlook.core.Feature
import com.trew.dotlook.core.settings
import kotlinx.coroutines.launch
import java.io.File

/** What happened, so touch and sound always match. */
enum class Tick(internal val note: Note, internal val primitive: Int, internal val fallback: Int, internal val strength: Float) {
    TAP(Note(0f, 0.03f, 1900f, 0.4f, 90f), Composition.PRIMITIVE_TICK, VibrationEffect.EFFECT_TICK, 0.5f),
    ON(Note(0f, 0.05f, 1500f, 0.5f, 60f), Composition.PRIMITIVE_CLICK, VibrationEffect.EFFECT_CLICK, 0.8f),
    OFF(Note(0f, 0.05f, 900f, 0.5f, 60f), Composition.PRIMITIVE_CLICK, VibrationEffect.EFFECT_TICK, 0.5f),
    STEP(Note(0f, 0.015f, 2600f, 0.25f, 160f), Composition.PRIMITIVE_LOW_TICK, VibrationEffect.EFFECT_TICK, 0.4f),
    HEAVY(Note(0f, 0.08f, 420f, 0.6f, 40f), Composition.PRIMITIVE_THUD, VibrationEffect.EFFECT_HEAVY_CLICK, 0.8f),
}

/** Plays the matching click and vibration, if the owner left them switched on. */
class Feedback private constructor(private val context: Context) {
    val vibrator: Vibrator = context.getSystemService(VibratorManager::class.java).defaultVibrator
    private val audio = context.getSystemService(AudioManager::class.java)
    private val ids = HashMap<Tick, Int>()

    private val pool by lazy {
        SoundPool.Builder().setMaxStreams(2).setAudioAttributes(
            AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build(),
        ).build().also { pool ->
            for (tick in Tick.entries) {
                val file = File(context.cacheDir, "ui_${tick.name}.wav")
                if (!file.exists()) file.writeBytes(Synth.wav(Synth.render(listOf(tick.note), tail = 0.02f)))
                ids[tick] = pool.load(file.path, 1)
            }
        }
    }

    fun play(tick: Tick) {
        val store = context.settings
        if (store.now(Feature.HAPTICS.switch)) vibrate(tick)
        if (store.now(Feature.UI_SOUNDS.switch) && audio.ringerMode == AudioManager.RINGER_MODE_NORMAL) {
            AppScope.launch { pool.play(ids[tick] ?: 0, 0.5f, 0.5f, 1, 0, 1f) }
        }
    }

    private fun vibrate(tick: Tick) {
        val effect = if (vibrator.areAllPrimitivesSupported(tick.primitive)) {
            VibrationEffect.startComposition().addPrimitive(tick.primitive, tick.strength).compose()
        } else VibrationEffect.createPredefined(tick.fallback)
        vibrator.vibrate(effect)
    }

    companion object {
        @Volatile private var instance: Feedback? = null
        fun get(context: Context): Feedback = instance ?: synchronized(this) {
            instance ?: Feedback(context.applicationContext).also { instance = it }
        }
    }
}

@Composable
fun rememberFeedback(): Feedback {
    val context = LocalContext.current
    return remember(context) { Feedback.get(context) }
}
