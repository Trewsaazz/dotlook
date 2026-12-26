package com.trew.dotlook.glyph

import com.trew.dotlook.core.Occasion
import com.trew.dotlook.core.R
import com.trew.dotlook.core.SettingsStore
import com.trew.dotlook.core.Signal
import com.trew.dotlook.core.pref

/**
 * A light pattern: a list of frames, each frame says which of the eight zones around the screen are lit.
 * Zone 0 is the top middle, then clockwise. [ms] is the length of one frame.
 */
data class Pattern(val name: String, val ms: Int, val frames: List<Int>) {
    val length get() = ms * frames.size

    /** Brightness 0..1 of [zone] at [time], fading softly between frames. */
    fun light(zone: Int, time: Long): Float {
        if (frames.isEmpty()) return 0f
        val at = time.toFloat() / ms
        val i = at.toInt(); val part = at - i
        fun on(n: Int) = if (frames[n.mod(frames.size)] shr zone and 1 == 1) 1f else 0f
        return on(i) + (on(i + 1) - on(i)) * part * part * (3 - 2 * part)
    }

    fun text() = "$name|$ms|" + frames.joinToString(".") { it.toString(16) }

    companion object {
        const val ZONES = 8
        const val MAX_FRAMES = 16
        /** Never faster than three full changes per second, so nothing on screen flashes dangerously. */
        const val MIN_MS = 170

        fun parse(line: String): Pattern? {
            val p = line.split('|')
            if (p.size != 3 || p[0].isBlank()) return null
            val frames = p[2].split('.').map { it.toIntOrNull(16) ?: return null }.take(MAX_FRAMES).map { it and 0xFF }
            return Pattern(p[0], (p[1].toIntOrNull() ?: return null).coerceIn(MIN_MS, 1_500), frames)
        }

        val BUILT_IN = listOf(
            Pattern("Pulse", 420, listOf(0xFF, 0)), Pattern("Chase", 170, List(ZONES) { 1 shl it }), Pattern("Sides", 300, listOf(0b00001110, 0b11100000)),
            Pattern("Rise", 200, listOf(0b00010000, 0b00101000, 0b01000100, 0b10000010, 0b00000001, 0)), Pattern("Double", 180, listOf(0xFF, 0, 0xFF, 0, 0, 0)), Pattern("Corners", 260, listOf(0b10101010, 0b01010101)),
            Pattern("Scan", 220, listOf(0b00000001, 0b10000010, 0b01000100, 0b00101000, 0b00010000, 0b00101000, 0b01000100, 0b10000010)), Pattern("Orbit", 200, List(ZONES) { (1 shl it) or (1 shl (it + 4) % ZONES) }),
            Pattern("Fill", 180, List(ZONES) { (1 shl it + 1) - 1 } + listOf(0xFF, 0)), Pattern("Cross", 320, listOf(0b00010001, 0b01000100)),
            Pattern("Breathe", 1_100, listOf(0xFF, 0)), Pattern("Comet", 170, List(ZONES) { i -> (0..2).fold(0) { a, k -> a or (1 shl (i + k) % ZONES) } }),
        )
        val BUILT_IN_TITLES = listOf(R.string.pt_pulse, R.string.pt_chase, R.string.pt_sides, R.string.pt_rise, R.string.pt_double, R.string.pt_corners,
            R.string.pt_scan, R.string.pt_orbit, R.string.pt_fill, R.string.pt_cross, R.string.pt_breathe, R.string.pt_comet)
    }
}

object GlyphPrefs {
    /** 0 edge, 1 around the camera, 2 both */
    val PLACE = pref("glyph_place", 0)
    val SIZE = pref("glyph_size", 1f)
    val OFF = pref("glyph_off", "MUSIC") // occasions switched off
    val CUSTOM = pref("glyph_custom", "") // own patterns, one per line
    /** "CALL=Pulse", "app:com.whatsapp=Chase", "person:Ana=Rise", one per line */
    val RULES = pref("glyph_rules", "")
    val MIN_BATTERY = pref("glyph_battery", 15)
    val QUIET = pref("glyph_quiet", false); val QUIET_FROM = pref("glyph_quiet_from", 23); val QUIET_TO = pref("glyph_quiet_to", 7)
    val TORCH_DOWN = pref("glyph_torch_down", true); val TORCH_PATTERN = pref("glyph_torch_pattern", 0); val TORCH_LEVEL = pref("glyph_torch_level", 0.4f)
    /** 0 accent, 1 white, 2 own colour, 3 spectrum */
    val COLOR = pref("glyph_color", 0); val OWN = pref("glyph_own_color", 0xFF00C2D1.toInt())
    /** Only slower than the pattern itself, never faster: the flash limit must hold. */
    val PACE = pref("glyph_pace", 1f); val HALO = pref("glyph_halo", false); val TIMES = pref("glyph_times", 0)
    const val MAX_CELSIUS = 41f

    fun rules(text: String): Map<String, String> = text.lines().mapNotNull { l -> l.lastIndexOf('=').takeIf { it > 0 }?.let { l.take(it) to l.drop(it + 1) } }.toMap()
    fun with(text: String, key: String, pattern: String?) = (rules(text) - key + listOfNotNull(pattern?.let { key to it })).entries.joinToString("\n") { "${it.key}=${it.value}" }

    fun all(custom: String) = Pattern.BUILT_IN + custom.lines().mapNotNull(Pattern::parse)

    /** A rule for the person wins over one for the app, and that over the one for the occasion. */
    fun choose(s: Signal, rules: Map<String, String>, custom: String): Pattern {
        val name = s.people.firstNotNullOfOrNull { rules["person:$it"] } ?: rules["app:${s.pkg}"] ?: rules[s.occasion.name]
        // The last one wins: an own pattern stays itself when a later version brings one with the same name.
        return all(custom).findLast { it.name == name } ?: Pattern.BUILT_IN[if (s.occasion == Occasion.CALL) 1 else if (s.occasion == Occasion.TIMER) 4 else 0]
    }

    /** Quiet from 23 to 7 passes midnight. Equal hours mean never. */
    fun quiet(hour: Int, from: Int, to: Int) = if (from <= to) hour in from until to else hour >= from || hour < to

    fun allowed(store: SettingsStore, occasion: Occasion, level: Int, charging: Boolean, celsius: Float, saver: Boolean, hour: Int): Boolean =
        occasion.name !in store.now(OFF).split(',') && !saver && (charging || level > store.now(MIN_BATTERY)) && celsius < MAX_CELSIUS &&
            !(store.now(QUIET) && quiet(hour, store.now(QUIET_FROM), store.now(QUIET_TO)))
}
