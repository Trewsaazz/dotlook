package com.trew.dotlook.sounds

import androidx.test.ext.junit.runners.AndroidJUnit4
import com.trew.dotlook.design.Synth
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
class SoundTest {
    @Test fun everySoundIsAudibleAndHasASensibleLength() = DotSound.entries.forEach { s ->
        val samples = Synth.render(s.notes())
        val seconds = samples.size / Synth.RATE.toFloat()
        val range = if (s.kind == SoundKind.NOTIFICATION) 0.1f..1.5f else 4f..15f
        assertTrue("${s.name} lasts $seconds s", seconds in range)
        assertTrue("${s.name} is silent", samples.maxOf { it.toInt() } > 8000)
        assertTrue("${s.name} clicks at the end", kotlin.math.abs(samples.last().toInt()) < 200)
    }
}
