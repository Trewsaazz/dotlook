package com.trew.dotlook.design

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.File

class DotFontTest {
    private val font = DotFont.parse(File("src/main/assets/dotfont.txt").readLines())

    @Before fun setUp() = DotFont.use(font)

    @Test fun everyCharacterHasSevenEvenRows() = font.forEach { (c, ch) ->
        assertEquals("rows of $c", 7, ch.rows.size)
        assertTrue("uneven rows in $c", ch.rows.all { it.size == ch.width })
    }

    @Test fun coversDigitsLettersAndSpanish() {
        for (c in ('0'..'9') + ('A'..'Z') + ('a'..'z') + "áéíóúüñÑ:%°.,-+/".toList()) assertNotNull("missing $c", DotFont[c])
        assertNull(DotFont['漢'])
    }

    @Test fun widthCountsGapsBetweenCharactersOnly() {
        assertEquals(5, DotFont.width("8"))
        assertEquals(5 + 1 + 1 + 1 + 5, DotFont.width("8:8"))
        assertEquals(0, DotFont.width(""))
    }

    @Test fun wavHeaderMatchesTheSamples() {
        val samples = Synth.render(listOf(Note(0f, 0.1f, 440f)))
        val wav = Synth.wav(samples)
        assertEquals(44 + samples.size * 2, wav.size)
        assertEquals("RIFF", String(wav, 0, 4))
        assertTrue(samples.any { it > 1000 })
    }
}
