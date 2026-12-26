package com.trew.dotlook.launcher

import android.appwidget.AppWidgetManager
import android.content.Context
import android.util.AtomicFile
import android.util.Log
import com.trew.dotlook.core.AppScope
import com.trew.dotlook.core.SettingsStore
import com.trew.dotlook.widgets.WidgetConfig
import com.trew.dotlook.widgets.WidgetKind
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

/** Keeps the layout in memory and in files/home.json. */
@Singleton
class HomeStore @Inject constructor(@param:ApplicationContext private val context: Context, private val apps: Apps, private val store: SettingsStore) {
    private val file = AtomicFile(File(context.filesDir, "home.json")) // writes a second file first, so a crash cannot damage it
    private val lock = Mutex()
    private val _layout = MutableStateFlow<Layout?>(null)
    val layout: StateFlow<Layout?> = _layout

    init {
        AppScope.launch {
            lock.withLock {
                _layout.value = if (!file.baseFile.exists()) starter() else try { Layout.parse(file.readFully().decodeToString()) } catch (e: Exception) {
                    Log.e("DotLook", "Home layout unreadable, kept as home.bad", e)
                    file.baseFile.copyTo(File(context.filesDir, "home.bad"), overwrite = true)
                    starter()
                }
            }
            launch {
                combine(store.flow(HomePrefs.COLS), store.flow(HomePrefs.ROWS), store.flow(HomePrefs.DOCK), ::Triple).collect { (c, r, d) ->
                    edit { if (it.cols == c && it.rows == r && it.dock == d) it else it.regrid(c, r, d) }
                }
            }
            // Apps removed while the launcher was not running.
            apps.all.collect { all -> if (all.isNotEmpty()) edit { it.clean(apps::exists) } }
        }
    }

    fun edit(change: (Layout) -> Layout) {
        AppScope.launch {
            lock.withLock {
                val old = _layout.value ?: return@withLock
                val new = change(old)
                if (new == old) return@withLock
                save(new); _layout.value = new
                for (gone in old.items - new.items.toSet()) if (new.find(gone.id) == null) forget(gone)
            }
        }
    }

    private suspend fun forget(i: Item) {
        if (i.kind == Kind.WIDGET) android.appwidget.AppWidgetHost(context, HOST).deleteAppWidgetId(i.widget)
        if (i.kind == Kind.FACE) WidgetConfig.write(store, faceId(i), null)
    }

    private fun save(l: Layout) {
        val out = file.startWrite()
        try { out.write(l.json().toByteArray()); file.finishWrite(out) } catch (e: Exception) { file.failWrite(out); throw e }
    }

    fun export(): String = _layout.value!!.json()

    /** Replaces the layout. Widgets of other apps are kept only if this phone still knows them. */
    fun import(text: String) {
        val manager = AppWidgetManager.getInstance(context)
        val new = Layout.parse(text).let { l -> l.copy(items = l.items.filter { it.kind != Kind.WIDGET || manager.getAppWidgetInfo(it.widget) != null }) }.clean(apps::exists)
        store.put(HomePrefs.COLS, new.cols); store.put(HomePrefs.ROWS, new.rows); store.put(HomePrefs.DOCK, new.dock)
        edit { new }
    }

    /** First home screen: a dot clock, the date, and the apps everybody needs. */
    private suspend fun starter(): Layout {
        apps.all.first { it.isNotEmpty() }
        var l = Layout(store.now(HomePrefs.COLS), store.now(HomePrefs.ROWS), store.now(HomePrefs.DOCK))
        l = l.drop(Item(l.nextId(), Kind.FACE, w = l.cols, h = 2, key = WidgetKind.DIGITAL.name), 0, 0, 0)
        l = l.drop(Item(l.nextId(), Kind.FACE, w = 2, h = 2, key = WidgetKind.DATE.name), 0, 0, 2)
        l = l.drop(Item(l.nextId(), Kind.FACE, w = 2, h = 2, key = WidgetKind.BATTERY.name), 0, 2, 2)
        val essential = apps.essentials()
        essential.take(l.dock).forEachIndexed { i, a -> l = l.drop(Item(l.nextId(), Kind.APP, key = a.id), DOCK, i, 0) }
        val row = listOf("com.trew.dotlook", "com.sec.android.gallery3d", "com.google.android.apps.photos", "com.android.settings", "com.android.vending", "com.whatsapp", "com.google.android.gm")
        row.mapNotNull { p -> apps.all.value.find { it.pkg == p } }.take(l.cols).forEachIndexed { i, a -> l = l.drop(Item(l.nextId(), Kind.APP, key = a.id), 0, i, l.rows - 1) }
        save(l)
        return l
    }

    companion object {
        const val HOST = 1024
        /** Our own widgets use negative ids for their settings, so they never clash with ids from Android. */
        fun faceId(i: Item) = -i.id.toInt()
    }
}
