package com.trew.dotlook.wallpapers

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class WallpaperTest {
    @Test fun ditherKeepsTheAverageBrightness() {
        val grey = FloatArray(100 * 100) { 0.3f }
        val out = PhotoDots.dither(grey, 100)
        assertTrue(out.all { it == 0f || it == 1f })
        assertEquals(0.3f, out.average().toFloat(), 0.02f)
    }

    @Test fun tonesUseTheFullRangeAndInvert() {
        val flat = FloatArray(100) { 0.2f + it * 0.001f }
        val t = PhotoDots.tones(flat, 1f, false)
        assertEquals(0f, t.min(), 0.001f); assertEquals(1f, t.max(), 0.001f)
        assertEquals(1f, PhotoDots.tones(flat, 1f, true).first(), 0.001f)
    }

    @Test fun nightCrossesMidnight() {
        assertTrue(WallpaperApplier.isNight(23, 7, 20)); assertTrue(WallpaperApplier.isNight(3, 7, 20))
        assertFalse(WallpaperApplier.isNight(12, 7, 20)); assertFalse(WallpaperApplier.isNight(7, 7, 20))
        assertTrue(WallpaperApplier.isNight(5, 9, 2)); assertFalse(WallpaperApplier.isNight(1, 9, 2))
    }
}
