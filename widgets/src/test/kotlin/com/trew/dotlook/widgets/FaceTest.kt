package com.trew.dotlook.widgets

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], application = android.app.Application::class)
class FaceTest {
    @Test fun configRoundTripAndDamagedText() {
        val c = WidgetConfig(2, 3, false, 0.5f, "Europe/Madrid", "Casa \"1\"")
        assertEquals(c, WidgetConfig.parse(c.json()))
        assertEquals(WidgetConfig(), WidgetConfig.parse("")); assertEquals(WidgetConfig(), WidgetConfig.parse("{broken"))
    }

    @Test fun contactsKeepOrderAndLimit() {
        val list = (1..6).map { Contact("Name\t$it", "content://x/$it") }
        val back = Contact.parse(Contact.join(list))
        assertEquals(4, back.size); assertEquals("Name 1", back[0].name); assertEquals("content://x/4", back[3].uri)
    }

    @Test fun everyKindHasAClass() = assertTrue(WidgetKind.entries.all { it in WIDGET_CLASSES })
}
