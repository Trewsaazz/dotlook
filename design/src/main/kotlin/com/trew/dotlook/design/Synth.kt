package com.trew.dotlook.design

import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.min
import kotlin.math.sin

/** One note: start and length in seconds, pitch in hertz, how quickly it fades, and a second harmonic for colour. */
data class Note(val at: Float, val length: Float, val hz: Float, val volume: Float = 0.6f, val decay: Float = 6f, val bright: Float = 0.25f)

/** Tiny synthesiser. Every DotLook sound is computed from notes, so all of them are original. */
object Synth {
    const val RATE = 44_100

    fun render(notes: List<Note>, tail: Float = 0.05f): ShortArray {
        val seconds = notes.maxOf { it.at + it.length } + tail
        val mix = FloatArray((seconds * RATE).toInt())
        for (n in notes) {
            val start = (n.at * RATE).toInt()
            val count = min((n.length * RATE).toInt(), mix.size - start)
            for (i in 0 until count) {
                val t = i / RATE.toFloat()
                // Short fades at both ends avoid clicks.
                val edge = min(1f, min(t / 0.003f, (count - i) / (RATE * 0.004f)))
                val phase = 2 * PI * n.hz * t
                val wave = sin(phase) + n.bright * sin(2 * phase) + n.bright * 0.5 * sin(3 * phase)
                mix[start + i] += (wave * n.volume * edge * exp(-n.decay * t)).toFloat()
            }
        }
        val peak = mix.maxOf { kotlin.math.abs(it) }.coerceAtLeast(1f)
        return ShortArray(mix.size) { (mix[it] / peak * 0.9f * Short.MAX_VALUE).toInt().toShort() }
    }

    /** Wraps samples in a mono 16 bit WAV header. */
    fun wav(samples: ShortArray): ByteArray {
        val bytes = samples.size * 2
        val head = ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN)
            .put("RIFF".toByteArray()).putInt(36 + bytes).put("WAVEfmt ".toByteArray())
            .putInt(16).putShort(1).putShort(1).putInt(RATE).putInt(RATE * 2).putShort(2).putShort(16)
            .put("data".toByteArray()).putInt(bytes)
        val body = ByteBuffer.allocate(bytes).order(ByteOrder.LITTLE_ENDIAN)
        samples.forEach { body.putShort(it) }
        return ByteArrayOutputStream(44 + bytes).apply { write(head.array()); write(body.array()) }.toByteArray()
    }
}
