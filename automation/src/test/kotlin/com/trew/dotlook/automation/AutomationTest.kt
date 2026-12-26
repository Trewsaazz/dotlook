package com.trew.dotlook.automation

import androidx.test.ext.junit.runners.AndroidJUnit4
import com.trew.dotlook.core.Feature
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class AutomationTest {
    private fun rule(t: Trigger, p: String, id: String = t.name) = Rule(id, t, p, "FULL")

    @Test fun timeRulePassesMidnight() {
        val night = rule(Trigger.TIME, "1320-420")
        assertEquals(listOf(true, true, true, false, false), listOf(1320, 1439, 0, 420, 1319).map { Rules.matches(night, Facts(minute = it)) })
        assertFalse(Rules.matches(rule(Trigger.TIME, "600-600"), Facts(minute = 600)))
        assertFalse(Rules.matches(rule(Trigger.TIME, "broken"), Facts(minute = 600)))
    }

    @Test fun firstMatchingRuleWinsAndBatteryIgnoresCharging() {
        val rules = listOf(rule(Trigger.BATTERY, "20"), rule(Trigger.APP, "a.b"), rule(Trigger.CHARGING, ""))
        assertEquals("BATTERY", Rules.choose(rules, Facts(level = 10, app = "a.b"))?.id)
        assertEquals("APP", Rules.choose(rules, Facts(level = 10, charging = true, app = "a.b"))?.id)
        assertEquals("CHARGING", Rules.choose(rules, Facts(level = 10, charging = true))?.id)
        assertNull(Rules.choose(rules.map { it.copy(on = false) }, Facts(level = 1, charging = true)))
    }

    @Test fun presetsNeverTouchFlashAutomationOrRunningState() {
        for (p in Preset.BUILT_IN) {
            assertNotEquals(p.id, "b:true", p.values[Feature.GLYPH_TORCH.switch.name])
            assertFalse(p.id, Feature.AUTOMATION.switch.name in p.values)
        }
        val evil = JSONObject("""{"id":"x","name":"X","values":{"safe_mode":"b:false","weather_place":"s:1|2|Home","look_dot":"f:0.5"}}""")
        assertEquals(setOf("look_dot"), Preset.parse(evil)!!.values.keys)
        assertNull(Preset.parse(JSONObject("{}")))
        val mine = Preset("c1", "Mío", values = mapOf("look_dot" to "f:0.5"), dnd = true)
        assertEquals(mine, Preset.parse(mine.json()))
    }
}
