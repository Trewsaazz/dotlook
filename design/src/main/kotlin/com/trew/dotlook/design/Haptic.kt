package com.trew.dotlook.design

import android.media.AudioAttributes
import android.os.VibrationAttributes
import android.os.VibrationEffect
import android.os.Vibrator
import androidx.annotation.StringRes
import com.trew.dotlook.core.R
import com.trew.dotlook.core.pref

/** Moments that can have their own light, flash and vibration pattern. */
enum class Moment(@param:StringRes val title: Int, val glyph: String, light: Int, haptic: Int) {
    NOTIFICATION(R.string.mo_notification, "bell", 1, 0),
    CALL(R.string.mo_call, "phone", 2, 0),
    CHARGING(R.string.mo_charging, "bolt", 3, 1),
    TIMER(R.string.mo_timer, "timer", 4, 5),
    VOLUME(R.string.mo_volume, "volume", 0, 0),
    MUSIC(R.string.mo_music, "music", 0, 0),
    ;

    val light = pref("light_${name.lowercase()}", light) // index into the light patterns, 0 = none
    val haptic = pref("haptic_${name.lowercase()}", haptic) // index into HapticPattern, 0 = none
}

/** Vibration patterns: pairs of (pause, buzz) milliseconds with one strength per buzz. */
enum class HapticPattern(@param:StringRes val title: Int, private val times: LongArray, private val strength: IntArray) {
    NONE(R.string.none, longArrayOf(), intArrayOf()),
    TICK(R.string.h_tick, longArrayOf(0, 25), intArrayOf(0, 160)),
    DOUBLE(R.string.h_double, longArrayOf(0, 30, 90, 30), intArrayOf(0, 180, 0, 180)),
    HEART(R.string.h_heart, longArrayOf(0, 40, 80, 70, 420, 40, 80, 70), intArrayOf(0, 110, 0, 220, 0, 110, 0, 220)),
    RISE(R.string.h_rise, longArrayOf(0, 40, 50, 40, 50, 40, 50, 60), intArrayOf(0, 60, 0, 110, 0, 170, 0, 255)),
    MORSE(R.string.h_morse, longArrayOf(0, 120, 70, 40, 70, 40), intArrayOf(0, 200, 0, 200, 0, 200)),
    ENGINE(R.string.h_engine, longArrayOf(0, 20, 30, 20, 30, 20, 30, 20, 30, 20, 30, 20), intArrayOf(0, 120, 0, 120, 0, 120, 0, 120, 0, 120, 0, 120)),
    ;

    fun play(vibrator: Vibrator) {
        if (times.isEmpty()) return
        // Marked as notification, so Android applies the owner's vibration settings and Do not disturb.
        val use = VibrationAttributes.Builder().setUsage(VibrationAttributes.USAGE_NOTIFICATION).build()
        val effect = VibrationEffect.createWaveform(times, strength, -1)
        if (android.os.Build.VERSION.SDK_INT >= 33) vibrator.vibrate(effect, use)
        else @Suppress("DEPRECATION") vibrator.vibrate(effect, AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_NOTIFICATION).build())
    }
}
