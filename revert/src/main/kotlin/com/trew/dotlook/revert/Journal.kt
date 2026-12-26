package com.trew.dotlook.revert

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.Update
import com.trew.dotlook.core.Category
import com.trew.dotlook.core.R
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.flow.Flow
import javax.inject.Singleton

/** Which part of DotLook made a change. Used to undo one feature or one category. */
enum class Owner(val category: Category, val title: Int) {
    WALLPAPER(Category.LOOK, R.string.o_wallpaper),
    SOUNDS(Category.SOUND, R.string.o_sounds),
    MONOCHROME(Category.LOOK, R.string.f_mono),
    ANIMATIONS(Category.LOOK, R.string.o_animations),
    DARK_MODE(Category.LOOK, R.string.o_dark_mode),
    PANEL(Category.SYSTEM, R.string.f_panel),
    HEADS_UP(Category.SYSTEM, R.string.f_heads_up),
    STATUS_BAR(Category.SYSTEM, R.string.f_status_bar),
    CONTROLS(Category.SYSTEM, R.string.o_controls), // switches and sliders the owner presses: rotation, volume, Wi-Fi...
}

enum class Status { PENDING, APPLIED, RESTORED, FAILED }

/**
 * One changed value outside the app. There is at most one open row per [target], and [original] is never
 * overwritten, so changing a value ten times still restores the very first one.
 */
@Entity(tableName = "changes")
data class Change(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val owner: Owner,
    val target: String,
    val original: String?, // null: the setting did not exist before
    val exact: Boolean, // false when Android did not let us read the original
    val applied: String?,
    val time: Long,
    val status: Status,
    val note: String = "",
)

@Dao
interface JournalDao {
    @Query("SELECT * FROM changes ORDER BY id DESC") fun all(): Flow<List<Change>>
    @Query("SELECT * FROM changes WHERE status != 'RESTORED' ORDER BY id DESC") suspend fun open(): List<Change>
    @Query("SELECT * FROM changes WHERE target = :target AND status != 'RESTORED' LIMIT 1") suspend fun open(target: String): Change?
    @Insert suspend fun insert(change: Change): Long
    @Update suspend fun update(change: Change)
    @Query("DELETE FROM changes WHERE id = :id") suspend fun delete(id: Long)
    @Query("DELETE FROM changes WHERE status = 'RESTORED' AND time < :before") suspend fun prune(before: Long)
}

@Database(entities = [Change::class], version = 1, exportSchema = false)
abstract class JournalDb : RoomDatabase() {
    abstract fun dao(): JournalDao
}

@Module
@InstallIn(SingletonComponent::class)
object JournalModule {
    // No destructive migration here: losing this file would mean losing the way back.
    @Provides @Singleton
    fun db(@ApplicationContext context: Context): JournalDb = Room.databaseBuilder(context, JournalDb::class.java, "journal.db").build()

    @Provides fun dao(db: JournalDb): JournalDao = db.dao()
}
