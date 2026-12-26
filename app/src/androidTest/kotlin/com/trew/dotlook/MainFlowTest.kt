package com.trew.dotlook

import android.content.Intent
import android.provider.Settings
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.trew.dotlook.core.*
import com.trew.dotlook.revert.*
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import com.trew.dotlook.core.R as Core

/** Runs on a device. It does not leave anything changed, but Gradle uninstalls the app afterwards: see TESTING.md. */
@RunWith(AndroidJUnit4::class)
class MainFlowTest {
    @get:Rule val rule = createEmptyComposeRule()
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private fun text(id: Int) = context.getString(id)

    private fun open(route: String?, check: () -> Unit) {
        val intent = Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_CLEAR_TASK or Intent.FLAG_ACTIVITY_NEW_TASK)
        ActivityScenario.launch<MainActivity>(route?.let { intent.putExtra("route", it) } ?: intent).use { rule.waitForIdle(); check() }
    }
    private fun tap(id: Int) { rule.onAllNodes(hasText(text(id)) and hasClickAction() and !hasSetTextAction()).onFirst().performClick(); rule.waitForIdle() }
    private fun journal() = runBlocking { context.revertEngine.open().map { it.target to it.applied } }

    @Test fun firstStartExplainsAndChangesNothing() {
        val before = context.settings.now(ONBOARDED); val changes = journal(); val on = Feature.entries.map { context.settings.now(it.switch) }
        context.settings.put(ONBOARDED, false)
        try {
            open(null) {
                rule.onNodeWithText(text(Core.string.wel_1_text)).assertExists()
                repeat(3) { tap(Core.string.next) }
                tap(Core.string.wel_alone)
                rule.onNodeWithText(text(Core.string.search_dotlook)).assertExists()
            }
            assertEquals(changes, journal()); assertEquals(on, Feature.entries.map { context.settings.now(it.switch) })
        } finally { context.settings.put(ONBOARDED, before) }
    }

    @Test fun searchOpensAPage() = open("home") {
        rule.onAllNodes(hasSetTextAction()).onFirst().performTextInput(text(Core.string.wallpapers))
        rule.waitForIdle(); tap(Core.string.wallpapers)
        rule.onAllNodes(hasSetTextAction()).assertCountEquals(0)
    }

    /** Every page opens, and everything that can be touched has a name for TalkBack. */
    @Test fun everyPageOpensAndEveryControlHasAName() {
        val nameless = ArrayList<String>(); var seen = 0
        val pages = listOf("home", "welcome", "transform", "health", "battery", "compat", "saver", "systemlook", "goodlock", "automation", "look", "glass", "styles", "icons", "widgets",
            "wallpapers", "sounds", "permissions", "revert", "uninstall") + Category.entries.map { "category/${it.name}" } + Feature.entries.map { "feature/${it.name}" }
        for (page in pages) open(page) {
            // A page may load for a moment, and lists only create what is visible, so scroll through it.
            repeat(4) {
                rule.onAllNodes(hasClickAction() or hasSetTextAction() or SemanticsMatcher.keyIsDefined(SemanticsActions.SetProgress)).fetchSemanticsNodes()
                    .onEach { seen++ }.filter { it.name().isBlank() }.forEach { nameless += "$page ${it.boundsInRoot}" }
                rule.onAllNodes(hasScrollAction()).fetchSemanticsNodes().firstOrNull() ?: return@open
                rule.onAllNodes(hasScrollAction()).onFirst().performTouchInput { swipeUp(durationMillis = 80) }
                rule.waitForIdle()
            }
        }
        assertEquals(emptyList<String>(), nameless.distinct())
        assertTrue("looked at only $seen controls", seen > 500)
    }

    private fun SemanticsNode.name(): String = config.getOrNull(SemanticsProperties.ContentDescription).orEmpty().joinToString() +
        config.getOrNull(SemanticsProperties.Text).orEmpty().joinToString { it.text } + config.getOrNull(SemanticsProperties.EditableText)?.text.orEmpty()

    /** A real Android setting, changed twice through the journal and then put back. */
    @Test fun aRealSettingComesBack() = runBlocking {
        assumeTrue("needs \"modify system settings\"", Settings.System.canWrite(context))
        val key = Settings.System.SCREEN_OFF_TIMEOUT
        fun now() = Settings.System.getString(context.contentResolver, key)
        val original = now(); val engine = context.revertEngine; val target = context.revertTargets.setting(Table.SYSTEM, key)
        assumeTrue("already changed by the owner", engine.open().none { it.target == target.id })
        engine.apply(Owner.entries.first(), target, "61000"); engine.apply(Owner.entries.first(), target, "62000")
        assertEquals("62000", now())
        val row = engine.open().single { it.target == target.id }
        assertEquals(original, row.original)
        assertTrue(engine.revert(row.id).single().ok)
        assertEquals(original, now())
        assertTrue(engine.open().none { it.target == target.id })
    }
}
