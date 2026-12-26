package com.trew.dotlook.design

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class GlassTest {
    @Test fun everyMixStaysInRange() {
        for (style in Glass.FROSTED..Glass.LIQUID) for (tint in 0..10) for (bend in 0..10)
            assertTrue("$style $tint $bend", Glass.mix(style, tint / 10f, bend / 10f).all { it in 0f..1f })
        assertEquals("frosted glass does not bend", 0f, Glass.mix(Glass.FROSTED, 0.5f, 1f)[1])
    }

    @Test fun noDotShapeLeavesItsCell() {
        for (shape in Dots.ROUND..Dots.DASH) assertTrue(Dots.bars(shape).all { (w, h) -> w in 0.1f..1f && h in 0.1f..1f })
    }

    @Test fun resetKnowsEverySettingOnce() {
        assertEquals(Look.ALL.size, Look.ALL.map { it.name }.toSet().size)
        assertTrue("the theme has its own choice", Look.THEME !in Look.ALL)
    }
}
