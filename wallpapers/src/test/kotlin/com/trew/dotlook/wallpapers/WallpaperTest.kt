package com.trew.dotlook.wallpapers

import android.graphics.Canvas
import androidx.core.graphics.createBitmap
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.trew.dotlook.design.Look
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], application = android.app.Application::class)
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

    @Test fun everyColourSchemeIsReadable() {
        fun light(c: Int) = listOf(16 to 0.2126, 8 to 0.7152, 0 to 0.0722).sumOf { (shift, part) -> ((c shr shift and 255) / 255.0).let { if (it <= 0.03928) it / 12.92 else Math.pow((it + 0.055) / 1.055, 2.4) } * part }
        fun contrast(a: Int, b: Int) = (maxOf(light(a), light(b)) + 0.05) / (minOf(light(a), light(b)) + 0.05)
        for (scheme in WallColors.entries) for (accent in Look.ACCENTS) for (dark in listOf(true, false)) {
            val p = scheme.of(Look.palette(dark, false, accent, false))
            assertTrue("$scheme ${accent.toUInt().toString(16)} ${contrast(p.background, p.text)}", contrast(p.background, p.text) > 3)
        }
    }

    /** Draws every pattern, at the limits of the density slider too. */
    @Test fun everyPatternDraws() {
        for (p in Pattern.entries) for (scale in listOf(0.6f, 1f, 1.6f)) p.paint(Canvas(createBitmap(90, 195)), 90, 195, Look.palette(true, false, Look.ACCENTS[0], false), 0.8f, 3, 1.5f, scale)
    }
}
