package com.trew.dotlook.revert

import com.trew.dotlook.core.Category
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

/** Result of restoring one value, after reading it back. */
data class Outcome(val change: Change, val ok: Boolean, val message: String = "")

/** Called after every journal change, so the backup files always match it. */
fun interface JournalListener { suspend fun onJournalChanged(open: List<Change>) }

/**
 * The only way DotLook changes something outside itself.
 *
 * Order for a change: read the original, write it to the journal, change the value, read it back.
 * If the phone dies in between, the journal row is already on disk and [recover] sorts it out at the next start.
 */
@Singleton
class RevertEngine @Inject constructor(
    private val dao: JournalDao,
    private val targets: TargetResolver,
    private val listener: JournalListener,
) {
    private val lock = Mutex()
    val journal: Flow<List<Change>> = dao.all()
    suspend fun open() = dao.open()

    /**
     * Sets [target] to [value]. Throws when the original cannot be read or the change does not stick.
     * [original] is for targets Android will not let us read (wallpaper); then [exact] says if it is the real one.
     */
    suspend fun apply(
        owner: Owner,
        target: Target,
        value: String?,
        original: String? = null,
        originalKnown: Boolean = false,
        exact: Boolean = true,
    ) = withContext(NonCancellable) { // leaving the screen must not stop halfway
        lock.withLock {
            val existing = dao.open(target.id)
            val before = if (existing != null) existing.original else if (originalKnown) original else target.read()
            if (existing == null && !originalKnown && before == value) return@withLock // nothing to change
            val row = existing?.copy(applied = value, status = Status.PENDING, time = System.currentTimeMillis())
                ?: Change(owner = owner, target = target.id, original = before, exact = exact, applied = value,
                    time = System.currentTimeMillis(), status = Status.PENDING)
            val id = if (existing != null) row.id.also { dao.update(row) } else dao.insert(row)
            try {
                target.write(value)
                check(target.matches(value)) { "The system did not keep the new value" }
                // Back at the original value: nothing is left to undo, and a later change starts from what is true then.
                val home = existing != null && row.exact && value == row.original
                dao.update(row.copy(id = id, status = if (home) Status.RESTORED else Status.APPLIED))
                if (existing == null || home) notifyListener() // the backup holds originals, so other changes do not affect it
            } catch (e: Exception) {
                // Nothing changed and nothing was changed before: forget the row. Otherwise keep the way back.
                val untouched = existing == null && !originalKnown && runCatching { target.matches(before) }.getOrDefault(false)
                if (untouched) dao.delete(id) else dao.update(row.copy(id = id, status = Status.APPLIED, note = e.message.orEmpty()))
                notifyListener()
                throw e
            }
        }
    }

    suspend fun revertAll() = revert { true }
    suspend fun revert(category: Category) = revert { it.owner.category == category }
    suspend fun revert(owner: Owner) = revert { it.owner == owner }
    suspend fun revert(id: Long) = revert { it.id == id }

    private suspend fun revert(which: (Change) -> Boolean): List<Outcome> = withContext(NonCancellable) {
        lock.withLock { dao.open().filter(which).map { restore(it) }.also { notifyListener() } }
    }

    private suspend fun restore(change: Change): Outcome {
        val message = try {
            val target = targets.find(change.target) ?: error("Unknown target ${change.target}")
            if (!target.matches(change.original)) target.write(change.original)
            if (target.matches(change.original)) null else "The system did not accept the original value"
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            e.message ?: e.javaClass.simpleName
        }
        val done = change.copy(status = if (message == null) Status.RESTORED else Status.FAILED,
            note = message.orEmpty(), time = System.currentTimeMillis())
        dao.update(done)
        return Outcome(done, message == null, message.orEmpty())
    }

    /** Finishes rows left over from a crash or power loss in the middle of [apply]. */
    suspend fun recover() = lock.withLock {
        for (row in dao.open().filter { it.status == Status.PENDING }) {
            val unchanged = row.exact && runCatching { targets.find(row.target)?.matches(row.original) }.getOrNull() == true
            if (unchanged) dao.delete(row.id) else dao.update(row.copy(status = Status.APPLIED))
        }
        dao.prune(System.currentTimeMillis() - 90L * 24 * 3_600_000)
    }

    /** Reads every changed value again. Used by the health check to spot changes made by others or by an update. */
    suspend fun drifted(): List<Change> = dao.open().filter { row ->
        row.owner != Owner.CONTROLS && // volume and switches change all day; that is not drift

        runCatching { targets.find(row.target)?.matches(row.applied) }.getOrNull() == false
    }

    private suspend fun notifyListener() { runCatching { listener.onJournalChanged(dao.open()) } }
}
