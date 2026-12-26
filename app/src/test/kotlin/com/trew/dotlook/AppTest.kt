package com.trew.dotlook

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.trew.dotlook.core.Feature
import com.trew.dotlook.core.Permission
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], application = android.app.Application::class)
class AppTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private fun search(text: String) = find(entries(context::getString), text).map { it.title }

    @Test fun readsTheOneUiVersion() {
        assertEquals("8.0", oneUi(170_000)); assertEquals("8.5", oneUi(170_500)); assertEquals(null, oneUi(0))
    }

    @Test fun searchPutsTitlesFirstAndNeedsEveryWord() {
        assertEquals("Status bar", search("status").first())
        assertTrue("Volume panel" in search("vol pan"))
        assertEquals(emptyList<String>(), search("volume zzz")); assertEquals(emptyList<String>(), search("  "))
    }

    @Test @Config(qualifiers = "es") fun searchIgnoresAccents() = assertTrue("Animación de carga" in search("animacion"))

    @Test fun transformAsksOnlyForWhatIsChosen() {
        assertTrue(Transform.FEATURES.size > 5)
        assertEquals(listOf(Permission.MODIFY_SETTINGS), Transform.permissions(setOf("SOUNDS")))
        assertEquals(emptyList<Permission>(), Transform.permissions(setOf("WALLPAPER")))
        assertTrue(Permission.ACCESSIBILITY in Transform.permissions(setOf(Feature.STATUS_BAR.name)))
    }
}
