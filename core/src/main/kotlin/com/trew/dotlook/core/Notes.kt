package com.trew.dotlook.core

import android.content.Context
import android.content.Intent
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.Upsert
import dagger.Module
import dagger.Provides
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.flow.Flow
import javax.inject.Singleton

@Entity(tableName = "notes")
data class Note(@PrimaryKey(autoGenerate = true) val id: Long = 0, val text: String, val time: Long, val pinned: Boolean = false)

@Entity(tableName = "todos")
data class Todo(@PrimaryKey(autoGenerate = true) val id: Long = 0, val text: String, val done: Boolean = false, val time: Long)

/** Notes and to-dos, shared by the notes app, quick capture and the widgets. */
@Dao
interface NotesDao {
    @Query("SELECT * FROM notes ORDER BY pinned DESC, time DESC") fun notes(): Flow<List<Note>>
    @Query("SELECT * FROM notes WHERE id = :id") suspend fun note(id: Long): Note?
    @Upsert suspend fun save(note: Note): Long
    @Query("DELETE FROM notes WHERE id = :id") suspend fun deleteNote(id: Long)
    @Query("SELECT * FROM todos ORDER BY done, time DESC") fun todos(): Flow<List<Todo>>
    @Upsert suspend fun save(todo: Todo): Long
    @Query("UPDATE todos SET done = NOT done WHERE id = :id") suspend fun toggle(id: Long)
    @Query("DELETE FROM todos WHERE id = :id") suspend fun deleteTodo(id: Long)
    @Query("DELETE FROM todos WHERE done") suspend fun clearDone()
}

@Database(entities = [Note::class, Todo::class], version = 1, exportSchema = false)
abstract class NotesDb : RoomDatabase() { abstract fun dao(): NotesDao }

@Module
@InstallIn(SingletonComponent::class)
object NotesModule {
    @Provides @Singleton
    fun db(@ApplicationContext c: Context): NotesDb = Room.databaseBuilder(c, NotesDb::class.java, "notes.db").build()
    @Provides fun dao(db: NotesDb): NotesDao = db.dao()
}

@EntryPoint
@InstallIn(SingletonComponent::class)
interface DataEntryPoint {
    fun notes(): NotesDao
    fun weather(): WeatherSource
}

val Context.data: DataEntryPoint get() = EntryPointAccessors.fromApplication(applicationContext, DataEntryPoint::class.java)

/** Tells the widgets that something changed, without this module knowing about widgets. */
object DataEvents {
    const val ACTION = "com.trew.dotlook.DATA"
    const val MUSIC = "music"
    const val NOTES = "notes"
    const val WEATHER = "weather"
    const val TIMER = "timer"
    fun send(context: Context, kind: String) =
        context.sendBroadcast(Intent(ACTION).setPackage(context.packageName).putExtra("kind", kind))
}
