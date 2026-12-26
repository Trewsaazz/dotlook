package com.trew.dotlook

import com.trew.dotlook.automation.Preset
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class StylesTest {
    /** Otherwise "Back to my own look" would leave something of a style behind. */
    @Test fun stylesOnlyTouchWhatUndoRemembers() {
        for (s in Style.ALL) assertEquals(Style.KEYS, s.values.keys)
        assertTrue(Style.ALL.first().values.values.all { it == "x:" })
    }

    @Test fun stylesNeverSwitchFeatures() = assertTrue(Style.KEYS.none { it.startsWith("feature_") })

    @Test fun theMemoryOfTheOldLookStaysOnThisPhone() = assertFalse(Preset.allowed(Style.BEFORE.name))
}
