package com.trew.dotlook.icons

import org.junit.Assert.assertEquals
import org.junit.Test

class IconUseTest {
    private fun pick(use: Int, drawn: String?, chosen: String? = null, pkg: String = "org.example") = IconPrefs.glyph(pkg, use, chosen, drawn)

    @Test fun everyModePicksTheRightIcon() {
        assertEquals("mail", pick(0, "mail")); assertEquals("restyled", null, pick(0, null))
        assertEquals("mail", pick(1, "mail")); assertEquals(IconPrefs.ORIGINAL, pick(1, null))
        assertEquals(IconPrefs.ORIGINAL, pick(2, "mail")); assertEquals(IconPrefs.ORIGINAL, pick(2, null))
    }

    @Test fun aChoiceForOneAppWins() {
        assertEquals("heart", pick(2, "mail", chosen = "heart")); assertEquals(IconPrefs.ORIGINAL, pick(0, "mail", chosen = IconPrefs.ORIGINAL))
    }

    @Test fun ownToolsStayDifferentFromEachOther() = assertEquals("clock", pick(2, "clock", pkg = "com.trew.dotlook#com.trew.dotlook.companion.Clock"))
}
