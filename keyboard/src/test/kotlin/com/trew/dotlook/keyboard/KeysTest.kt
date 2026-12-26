package com.trew.dotlook.keyboard

import org.junit.Assert.*
import org.junit.Test

class KeysTest {
    @Test fun everyPageCanDeleteAndGoBackToLetters() {
        for (page in Page.entries) for (both in listOf(true, false)) {
            val keys = Keys.rows(page, spanish = true, numbers = false, bothLanguages = both).flatten()
            assertTrue(page.name, keys.any { it.act == Act.DELETE } && keys.any { it.act == Act.ENTER } && keys.any { it.act == Act.SPACE })
            if (page != Page.LETTERS && page != Page.NUMBERS) assertTrue(page.name, keys.any { it.act == Act.LETTERS })
            assertEquals("no double keys on $page", keys.size, keys.toSet().size)
        }
    }

    @Test fun spanishHasItsLetters() {
        fun letters(es: Boolean) = Keys.rows(Page.LETTERS, es, numbers = false, bothLanguages = true).flatten().map { it.text }
        assertTrue("ñ" in letters(true)); assertFalse("ñ" in letters(false))
        assertEquals("Á", Keys.variants("a", upper = true, numbers = true).first())
        assertEquals("ñ", Keys.variants("n", upper = false, numbers = true).single())
        assertEquals(listOf("1", "0"), listOf("q", "p").map { Keys.variants(it, upper = false, numbers = false).first() })
        assertTrue(Keys.variants("q", upper = false, numbers = true).isEmpty())
        assertEquals("ß", Keys.shown("ß", true))
    }

    @Test fun shiftAndDoubleSpace() {
        assertEquals(Shift.LOCK, Keys.tapShift(Keys.tapShift(Shift.OFF, false), true))
        assertEquals(Shift.OFF, Keys.tapShift(Shift.ONCE, false)); assertEquals(Shift.OFF, Keys.tapShift(Shift.LOCK, true))
        assertTrue(Keys.endsSentence("a ")); assertFalse(Keys.endsSentence(". ")); assertFalse(Keys.endsSentence("  ")); assertFalse(Keys.endsSentence(null))
    }
}
