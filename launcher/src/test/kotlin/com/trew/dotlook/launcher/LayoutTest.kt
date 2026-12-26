package com.trew.dotlook.launcher

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.robolectric.annotation.Config
import kotlin.random.Random

@RunWith(AndroidJUnit4::class) // org.json needs Robolectric
@Config(sdk = [35], application = android.app.Application::class)
class LayoutTest {
    private fun app(id: Long, name: String = "a$id") = Item(id, Kind.APP, key = name)
    private fun Layout.assertSound() {
        for (i in items) assertTrue("$i overlaps or is outside", fits(i.page, i.x, i.y, i.w, i.h, i.id))
        assertEquals(items.size, items.map { it.id }.distinct().size)
    }
    private fun Layout.allApps() = items.flatMap { if (it.kind == Kind.FOLDER) it.apps else listOf(it.key) }.sorted()

    @Test fun dropOnFreeCell() { val l = Layout().drop(app(1), 0, 2, 3); assertEquals(2 to 3, l.items[0].x to l.items[0].y) }

    @Test fun appOnAppMakesFolderAndTakingOutUndoesIt() {
        var l = Layout().drop(app(1), 0, 0, 0).drop(app(2), 0, 1, 0)
        l = l.drop(l.find(2)!!, 0, 0, 0)
        assertEquals(Kind.FOLDER, l.items.single().kind); assertEquals(listOf("a1", "a2"), l.items.single().apps)
        l = l.takeOut(1, "a2")
        assertEquals(Kind.APP, l.items.single().kind); assertEquals("a1", l.items.single().key)
    }

    @Test fun droppingAnAppOnItselfKeepsIt() { val l = Layout().drop(app(1), 0, 0, 0); assertEquals(l, l.drop(l.items[0], 0, 0, 0)) }

    @Test fun sameAppTwiceDoesNotMakeAOneAppFolder() {
        val l = Layout().drop(app(1, "x"), 0, 0, 0).drop(app(2, "x"), 0, 0, 0)
        assertEquals(Kind.APP, l.items.single().kind)
    }

    @Test fun widgetsNeverGoIntoTheDockAndFullPagesKeepItems() {
        val w = Item(1, Kind.WIDGET, w = 4, h = 6)
        var l = Layout().drop(w, 0, 0, 0)
        assertEquals(l, l.drop(l.items[0], DOCK, 0, 0))
        l = l.drop(app(2), 0, 1, 1) // page is full: the new app goes to page 1
        assertEquals(1, l.find(2)!!.page); l.assertSound()
    }

    @Test fun smallerGridMovesInsteadOfDeleting() {
        var l = Layout(5, 7, 5)
        for (n in 1L..35L) l = l.add(app(n))
        for (n in 36L..40L) l = l.drop(app(n), DOCK, (n - 36).toInt(), 0)
        val small = l.regrid(3, 4, 3)
        small.assertSound(); assertEquals(l.allApps(), small.allApps())
    }

    @Test fun enlargeNeedsRoom() {
        var l = Layout(2, 2, 3)
        for (n in 1L..4L) l = l.add(app(n))
        assertNull(l.toggleBig(1))
        assertTrue(Layout().drop(app(1), 0, 3, 5).toggleBig(1)!!.also { it.assertSound() }.items[0].big)
    }

    @Test fun cleanRemovesMissingAppsAndEmptyPages() {
        val l = Layout().drop(app(1), 2, 0, 0).drop(app(2, "gone"), 0, 0, 0).drop(Item(3, Kind.FOLDER, apps = listOf("gone", "b")), 2, 1, 1).clean { it != "gone" }
        assertEquals(listOf("a1", "b"), l.allApps()); assertEquals(1, l.pages); l.assertSound()
    }

    @Test fun jsonRoundTripAndRepair() {
        val l = Layout().drop(app(1), 0, 0, 0).drop(Item(2, Kind.FOLDER, label = "Ñ \"x\"", apps = listOf("p", "q")), DOCK, 1, 0)
        assertEquals(l.items.toSet(), Layout.parse(l.json()).items.toSet())
        Layout.parse(l.json().replace("\"page\":-1", "\"page\":0").replace("\"x\":1", "\"x\":0")).assertSound()
        assertTrue(runCatching { Layout.parse("{}") }.isFailure)
    }

    /** Thousands of random moves: nothing overlaps and no app ever disappears. */
    @Test fun randomMovesNeverLoseAnApp() {
        val r = Random(7)
        var l = Layout()
        for (n in 1L..30L) l = l.add(app(n))
        val all = l.allApps()
        repeat(4000) {
            val i = l.items.random(r)
            l = when (r.nextInt(6)) {
                0 -> l.toggleBig(i.id) ?: l
                1 -> l.regrid(r.nextInt(3, 7), r.nextInt(3, 9), r.nextInt(3, 7))
                2 -> if (i.kind == Kind.FOLDER) { val a = i.apps.random(r); val out = l.takeOut(i.id, a); out.add(Item(out.nextId(), Kind.APP, key = a)) } else l
                3 -> l.clean()
                else -> l.drop(i, r.nextInt(-1, l.pages + 1), r.nextInt(7), r.nextInt(9))
            }
            l.assertSound(); assertEquals(all, l.allApps())
        }
    }
}
