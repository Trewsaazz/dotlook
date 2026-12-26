package com.trew.dotlook.revert

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.trew.dotlook.core.Category
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
class RevertEngineTest {
    private class Fake(override val id: String, var value: String?) : Target {
        var writable = true
        var sticky = true
        var dieAfterWrite = false
        override suspend fun read() = value
        override suspend fun write(value: String?) {
            if (!writable) throw SecurityException("permission revoked")
            if (sticky) this.value = value
            if (dieAfterWrite) throw OutOfMemoryError("process killed") // an Error skips the engine's cleanup, like a real kill
        }
        override fun adb(value: String?) = "settings put global ${id.substringAfterLast(':')} ${value.orEmpty().shellQuote()}"
    }

    private val db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext<Context>(), JournalDb::class.java)
        .allowMainThreadQueries().build()
    private val a = Fake("setting:global:a", "1")
    private val b = Fake("setting:global:b", null)
    private var backups = 0
    private fun engine() = RevertEngine(db.dao(), { id -> listOf(a, b).find { it.id == id } }, { backups++ })
    private val engine = engine()

    @After fun close() = db.close()

    @Test fun keepsTheFirstOriginalAcrossSeveralChanges() = runTest {
        engine.apply(Owner.ANIMATIONS, a, "2")
        engine.apply(Owner.ANIMATIONS, a, "3")
        assertEquals("3", a.value)
        assertTrue(engine.revertAll().single().ok)
        assertEquals("1", a.value)
        assertTrue(engine.open().isEmpty())
    }

    @Test fun goingBackToTheOriginalClosesTheRow() = runTest {
        engine.apply(Owner.CONTROLS, a, "0"); engine.apply(Owner.CONTROLS, a, "1")
        assertTrue(engine.open().isEmpty())
        a.value = "5" // changed elsewhere afterwards
        engine.apply(Owner.CONTROLS, a, "7"); engine.revertAll()
        assertEquals("5", a.value)
    }

    @Test fun slidersDoNotRewriteTheBackupFiles() = runTest {
        for (i in 2..9) engine.apply(Owner.CONTROLS, a, "$i")
        assertEquals(1, backups)
    }

    @Test fun restoresSettingsThatDidNotExist() = runTest {
        engine.apply(Owner.MONOCHROME, b, "on")
        engine.revertAll()
        assertNull(b.value)
    }

    @Test fun writesNothingWhenTheValueIsAlreadyRight() = runTest {
        engine.apply(Owner.ANIMATIONS, a, "1")
        assertTrue(engine.open().isEmpty())
    }

    @Test fun revertsOneOwnerOrCategoryOnly() = runTest {
        engine.apply(Owner.ANIMATIONS, a, "2")
        engine.apply(Owner.SOUNDS, b, "x")
        engine.revert(Owner.ANIMATIONS)
        assertEquals("1", a.value); assertEquals("x", b.value)
        engine.revert(Category.SOUND)
        assertNull(b.value)
    }

    @Test fun reportsFailureAndAllowsRetry() = runTest {
        engine.apply(Owner.ANIMATIONS, a, "2")
        a.writable = false
        val failed = engine.revertAll().single()
        assertFalse(failed.ok); assertEquals("permission revoked", failed.message)
        assertEquals(Status.FAILED, engine.open().single().status)
        a.writable = true
        assertTrue(engine.revertAll().single().ok)
        assertEquals("1", a.value)
    }

    @Test fun detectsWhenTheSystemIgnoresTheOriginal() = runTest {
        engine.apply(Owner.ANIMATIONS, a, "2")
        a.sticky = false
        assertFalse(engine.revertAll().single().ok)
    }

    @Test fun refusedChangeLeavesNoRow() = runTest {
        a.writable = false
        assertTrue(runCatching { engine.apply(Owner.ANIMATIONS, a, "2") }.isFailure)
        assertTrue(engine.open().isEmpty())
    }

    @Test fun survivesBeingKilledInTheMiddleOfAChange() = runTest {
        a.dieAfterWrite = true
        assertTrue(runCatching { engine.apply(Owner.ANIMATIONS, a, "2") }.isFailure)
        assertEquals(Status.PENDING, engine.open().single().status)
        a.dieAfterWrite = false
        val afterReboot = engine()
        afterReboot.recover()
        assertEquals(Status.APPLIED, afterReboot.open().single().status)
        afterReboot.revertAll()
        assertEquals("1", a.value)
    }

    @Test fun recoverForgetsChangesThatNeverHappened() = runTest {
        db.dao().insert(Change(owner = Owner.ANIMATIONS, target = a.id, original = "1", exact = true, applied = "2", time = 0, status = Status.PENDING))
        engine.recover()
        assertTrue(engine.open().isEmpty())
    }

    @Test fun reportsValuesChangedBySomeoneElse() = runTest {
        engine.apply(Owner.ANIMATIONS, a, "2")
        assertTrue(engine.drifted().isEmpty())
        a.value = "7"
        assertEquals(a.id, engine.drifted().single().target)
    }

    @Test fun keepsHistoryAndUpdatesTheBackup() = runTest {
        engine.apply(Owner.ANIMATIONS, a, "2")
        engine.revertAll()
        assertEquals(Status.RESTORED, engine.journal.first().single().status)
        assertEquals(2, backups)
    }

    @Test fun scriptQuotesValuesSafely() = runTest {
        a.value = "it's; rm -rf /"
        engine.apply(Owner.ANIMATIONS, a, "2")
        val script = RestoreScript.build(engine.open(), { a }, "com.sec.android.app.launcher")
        // shell quoting ('\'') inside PowerShell quoting ('')
        assertTrue(script, script.contains("'settings put global a ''it''\\''''s; rm -rf /'''"))
        assertTrue(script.contains("add-role-holder android.app.role.HOME ''com.sec.android.app.launcher''"))
    }
}
