package com.trew.dotlook.overlays

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ClockFaceTest {
    @Test fun binaryDigitsAddUpToTheTime() {
        fun value(bits: List<Boolean>) = bits.foldIndexed(0) { i, sum, on -> if (on) sum + (1 shl i) else sum }
        for (h in 0..23) for (m in 0..59) assertEquals(listOf(h / 10, h % 10, m / 10, m % 10), binary(h, m).map(::value))
    }

    @Test fun lowBatteryWarnsOnceAtTheChosenLevel() {
        assertTrue(LowBattery.crossed(31, 30, 30)); assertFalse(LowBattery.crossed(30, 29, 30))
        assertTrue(LowBattery.crossed(6, 5, 30)); assertTrue(LowBattery.crossed(16, 15)); assertFalse(LowBattery.crossed(16, 15, 10))
    }
}
