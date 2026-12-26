package com.trew.dotlook.glyph

import com.trew.dotlook.core.Occasion
import com.trew.dotlook.core.Signal
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PatternTest {
    @Test fun textRoundTripAndLimits() {
        for (p in Pattern.BUILT_IN) assertEquals(p, Pattern.parse(p.text()))
        assertEquals(Pattern.MIN_MS, Pattern.parse("Fast|5|ff.0")!!.ms)
        assertEquals(Pattern.MAX_FRAMES, Pattern.parse("Long|200|" + List(50) { "1" }.joinToString("."))!!.frames.size)
        for (bad in listOf("", "x", "|200|1", "a|b|1", "a|200|zz")) assertNull(bad, Pattern.parse(bad))
    }

    /** Safety rule: no zone lights up more than three times in any second, for any allowed pattern. */
    @Test fun neverFlashesFasterThanThreeTimesASecond() {
        val worst = Pattern("Worst", Pattern.MIN_MS, listOf(0xFF, 0))
        for (p in Pattern.BUILT_IN + worst) for (zone in 0 until Pattern.ZONES) for (start in 0L until p.length step 40) {
            val on = (0L..1000L step 10).map { p.light(zone, start + it) > 0.5f }
            assertTrue("${p.name} zone $zone", on.zipWithNext().count { (a, b) -> !a && b } <= 3)
        }
        for (steps in TorchLight.PATTERNS) {
            // Repeat the pattern and count the switch-ons in every one second window.
            var t = 0; val ons = ArrayList<Int>()
            repeat(6) { steps.forEachIndexed { i, ms -> if (i % 2 == 0) ons += t; t += ms }; t += TorchLight.PAUSE }
            assertTrue(ons.all { a -> ons.count { it in a until a + 1000 } <= 3 })
        }
    }

    @Test fun personBeatsAppBeatsOccasion() {
        val rules = GlyphPrefs.rules("NOTIFICATION=Rise\napp:com.whatsapp=Chase\nperson:Ana=Sides")
        fun pick(pkg: String, vararg who: String) = GlyphPrefs.choose(Signal(Occasion.NOTIFICATION, pkg, who.toList()), rules, "").name
        assertEquals("Sides", pick("com.whatsapp", "Ana")); assertEquals("Chase", pick("com.whatsapp", "Leo")); assertEquals("Rise", pick("x"))
        assertEquals("Pulse", GlyphPrefs.choose(Signal(Occasion.NOTIFICATION), mapOf("NOTIFICATION" to "Deleted"), "").name)
        assertEquals("own pattern wins over a built-in one of the same name", 333, GlyphPrefs.choose(Signal(Occasion.NOTIFICATION), mapOf("NOTIFICATION" to "Scan"), "Scan|333|1.0").ms)
        assertEquals(Pattern.BUILT_IN.size, Pattern.BUILT_IN_TITLES.size)
        assertEquals("app:a=B", GlyphPrefs.with("app:a=A\nCALL=C", "CALL", null).let { GlyphPrefs.with(it, "app:a", "B") })
    }

    @Test fun quietHoursPassMidnight() {
        assertEquals(listOf(23, 0, 6), listOf(23, 0, 6, 7, 12, 22).filter { GlyphPrefs.quiet(it, 23, 7) })
        assertEquals(listOf(13), listOf(12, 13, 15).filter { GlyphPrefs.quiet(it, 13, 15) }); assertFalse(GlyphPrefs.quiet(5, 5, 5))
    }
}
