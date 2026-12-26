package com.trew.dotlook.core

import android.app.usage.UsageEvents.Event.ACTIVITY_PAUSED
import android.app.usage.UsageEvents.Event.ACTIVITY_RESUMED
import android.app.usage.UsageEvents.Event.SCREEN_NON_INTERACTIVE
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], application = android.app.Application::class)
class CoreTest {
    @get:Rule val folder = TemporaryFolder()
    private fun store() = SettingsStore(PreferenceDataStoreFactory.create { folder.newFile("${System.nanoTime()}.preferences_pb").also { it.delete() } }, CoroutineScope(Dispatchers.Default))

    @Test fun settingsSurviveExportAndImport() = runBlocking {
        val a = store(); val b = store()
        val flag = pref("flag", false); val size = pref("size", 1); val scale = pref("scale", 1f); val name = pref("name", "")
        a.set(flag, true); a.set(size, 7); a.set(scale, 2f); a.set(name, "b:not a boolean|ñ")
        a.flow(name).first { it.isNotEmpty() }
        assertEquals(4, b.import(JSONObject(a.export().toString())))
        b.flow(size).first { it == 7 }
        assertTrue(b.now(flag)); assertEquals(2f, b.now(scale)); assertEquals("b:not a boolean|ñ", b.now(name))
    }

    @Test fun importSkipsDamagedValues() = runBlocking {
        assertEquals(1, store().import(JSONObject("""{"a":"i:x","b":"zzz","c":5,"d":"b:true"}""")))
    }

    @Test fun safeModeNeedsThreeRecentCrashes() {
        val now = 1_000_000L
        assertTrue(SafeMode.tooManyCrashes(listOf(now - 1000, now - 50_000, now - 100_000), 0, now))
        assertFalse(SafeMode.tooManyCrashes(listOf(now - 1000, now - 50_000, now - 130_000), 0, now))
        assertFalse("crashes before leaving safe mode do not count", SafeMode.tooManyCrashes(listOf(now - 1000, now - 50_000, now - 100_000), now - 60_000, now))
    }

    @Test fun failingFeatureIsSwitchedOffAfterThreeErrors() = runBlocking {
        val s = store(); val guard = FeatureGuard(s)
        s.set(Feature.PANEL.switch, true); s.flow(Feature.PANEL.switch).first { it }
        repeat(2) { guard.run(Feature.PANEL) { error("broken") } }
        assertTrue(s.now(Feature.PANEL.switch))
        guard.run(Feature.PANEL) { error("broken") }
        s.flow(Feature.PANEL.switch).first { !it }
        assertEquals("broken", guard.errors.value[Feature.PANEL])
    }

    @Test fun screenTimeStopsWhenTheScreenTurnsOff() {
        val t = DeviceInfo.foreground(listOf(Triple("a", ACTIVITY_RESUMED, 100), Triple("b", ACTIVITY_RESUMED, 300), Triple("a", ACTIVITY_PAUSED, 310),
            Triple("", SCREEN_NON_INTERACTIVE, 500), Triple("a", ACTIVITY_RESUMED, 900)), 0, 1000)
        assertEquals(mapOf("a" to 300L, "b" to 200L), t)
    }

    @Test fun stepsSurviveRestartAndMidnight() {
        var (n, base) = DeviceInfo.stepsToday("", "d1", 5000); assertEquals(0, n)
        DeviceInfo.stepsToday(base, "d1", 5600).let { n = it.first; base = it.second }; assertEquals(600, n)
        DeviceInfo.stepsToday(base, "d1", 40).let { n = it.first; base = it.second }; assertEquals("restart", 640, n)
        assertEquals("new day", 0, DeviceInfo.stepsToday(base, "d2", 90).first)
    }

    @Test fun weatherAnswerIsParsed() {
        val json = """{"current":{"temperature_2m":18.6,"apparent_temperature":17.2,"relative_humidity_2m":60,"weather_code":61,"is_day":1,"wind_speed_10m":9.9},
            "hourly":{"time":["2026-12-26T00:00"],"temperature_2m":[7.4],"weather_code":[0]},
            "daily":{"time":["2026-12-26"],"weather_code":[95],"temperature_2m_max":[19.5],"temperature_2m_min":[-0.4],"precipitation_probability_max":[80]}}"""
        val w = Weather.parse(JSONObject(json), "Madrid", 5, false)
        assertEquals(19, w.temp); assertEquals("rain", w.glyph); assertEquals(0, w.days[0].min); assertEquals("storm", Weather.glyph(w.days[0].code))
    }
}
