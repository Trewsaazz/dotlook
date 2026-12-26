package com.trew.dotlook.companion

import androidx.test.ext.junit.runners.AndroidJUnit4
import com.trew.dotlook.core.Calc
import org.json.JSONArray
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import java.time.ZonedDateTime

@RunWith(AndroidJUnit4::class)
class CompanionTest {
    private fun at(text: String) = ZonedDateTime.parse("$text[Europe/Madrid]")
    private fun ms(text: String) = at(text).toInstant().toEpochMilli()

    @Test fun repeatingAlarmFindsNextDay() {
        val weekdays = Alarm(1, 7 * 60, days = 31)
        assertEquals(ms("2026-12-28T07:00+01:00"), weekdays.next(at("2026-12-26T10:00+01:00"))) // Saturday to Monday
        assertEquals(ms("2026-12-28T07:00+01:00"), weekdays.next(at("2026-12-28T06:59+01:00")))
        assertEquals(ms("2026-12-29T07:00+01:00"), weekdays.next(at("2026-12-28T07:00+01:00"))) // not twice at the same minute
        val saturday = Alarm(1, 7 * 60, days = 32)
        assertEquals(ms("2027-01-02T07:00+01:00"), saturday.next(at("2026-12-26T10:00+01:00"))) // a full week
        assertNull(weekdays.copy(on = false).next(at("2026-12-26T10:00+01:00")))
    }

    @Test fun alarmSurvivesClockChange() {
        // 02:30 does not exist on 28 March 2027 in Madrid; it must ring at 03:30 instead of never.
        assertEquals(ms("2027-03-28T03:30+02:00"), Alarm(1, 150, days = 127).next(at("2027-03-28T00:00+01:00")))
        assertEquals(ms("2027-03-28T07:00+02:00"), Alarm(1, 420).aimed(at("2027-03-27T22:00+01:00")).at)
    }

    @Test fun snoozeComesFirstAndOneTimeAlarmsEnd() {
        val now = at("2026-12-26T07:01+01:00"); val soon = now.toInstant().toEpochMilli() + 600_000
        assertEquals(soon, Alarm(1, 420, days = 127, snoozed = soon).next(now))
        val once = Alarm(1, 420).aimed(at("2026-12-26T06:00+01:00"))
        assertNotNull(once.next(at("2026-12-26T06:59+01:00"))); assertNull(once.next(now))
    }

    @Test fun alarmsSurviveStorage() {
        val a = Alarm(7, 61, 5, "Té \"verde\"", true, "content://x", false, 3, 12, 34, true)
        assertEquals(listOf(a), Alarm.parse(JSONArray(listOf(a.json())).toString()))
        assertEquals(emptyList<Alarm>(), Alarm.parse("broken"))
    }

    @Test fun calculatorKeysBuildValidSums() {
        fun type(vararg keys: String) = keys.fold("") { t, k -> press(t, k) }
        assertEquals("7×2", type("7", "+", "×", "2"))
        assertEquals("0.5", type(".", "5", ".")); assertEquals("5−2", type("5", "+", "−", "2")); assertEquals("", type("×")); assertEquals("−3", type("−", "3"))
        assertEquals("(2+3)", type("( )", "2", "+", "3", "( )")); assertEquals("", type("sin", "⌫")); assertEquals("2+", type("2", "+", "cos", "⌫"))
        assertEquals(5.0, Calc.eval(type("2", "+", "3"))!!, 0.0); assertEquals(-3.0, Calc.eval(type("−", "3"))!!, 0.0)
    }

    @Test fun queueOrder() {
        val q = Queue(List(3) { Track(it.toLong(), "$it", "", "", 1) }, listOf(0, 1, 2), 2)
        assertNull(q.next(false)); assertEquals(0, q.next(true)!!.at); assertEquals(0, q.copy(repeat = Repeat.ALL).next(false)!!.at)
        assertEquals(2, q.copy(repeat = Repeat.ONE).next(false)!!.at); assertEquals(1, q.previous().at)
        val mixed = q.shuffled(true)
        assertEquals(q.current, mixed.current); assertEquals(setOf(0, 1, 2), mixed.order.toSet()); assertEquals(q.current, mixed.shuffled(false).current)
        assertNull(Queue().next(true)); assertNull(Queue().previous().current)
    }

    @Test fun compassTakesTheShortWay() { assertEquals(0f, smooth(359f, 1f, 0.5f), 0.01f); assertEquals(0f, smooth(1f, 359f, 0.5f) % 360, 0.01f) }
}
