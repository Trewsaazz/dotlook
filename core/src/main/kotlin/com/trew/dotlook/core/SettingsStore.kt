package com.trew.dotlook.core

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.datastore.core.DataStore
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStoreFile
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONObject
import javax.inject.Inject
import javax.inject.Singleton

/** All settings of the app, in one DataStore file. */
@Singleton
class SettingsStore(private val data: DataStore<Preferences>, private val scope: CoroutineScope) {

    @Inject constructor(@ApplicationContext context: Context) : this(
        PreferenceDataStoreFactory.create(
            corruptionHandler = ReplaceFileCorruptionHandler { emptyPreferences() },
            produceFile = { context.preferencesDataStoreFile("settings") },
        ),
        CoroutineScope(SupervisorJob() + Dispatchers.Default),
    )

    // The first read blocks for a few milliseconds; afterwards every read comes from memory.
    private val state: StateFlow<Preferences> =
        data.data.stateIn(scope, SharingStarted.Eagerly, runBlocking { data.data.first() })

    fun <T : Any> now(pref: Pref<T>): T = state.value[pref.key] ?: pref.default

    fun <T : Any> flow(pref: Pref<T>): Flow<T> = state.map { it[pref.key] ?: pref.default }.distinctUntilChanged()

    /** Emits whenever any setting changes. */
    val changes: Flow<Any> get() = state

    suspend fun <T : Any> set(pref: Pref<T>, value: T) {
        data.edit { it[pref.key] = value }
        // Return only when now() sees the new value. The limit covers another writer changing it again meanwhile.
        withTimeoutOrNull(500) { state.first { it[pref.key] == value } }
    }

    /** Fire and forget version for click handlers. */
    fun <T : Any> put(pref: Pref<T>, value: T) {
        scope.launch { set(pref, value) }
    }

    /** Changes a value based on its current one, without losing an update made at the same time. */
    fun <T : Any> update(pref: Pref<T>, change: (T) -> T) {
        scope.launch { data.edit { it[pref.key] = change(it[pref.key] ?: pref.default) } }
    }

    /** Everything stored, as JSON. Whole floats would come back as ints, so each value carries its type. */
    fun export(filter: (String) -> Boolean = { true }): JSONObject = JSONObject().apply {
        state.value.asMap().filterKeys { filter(it.name) }.forEach { (key, value) -> put(key.name, value.typed()) }
    }

    /** Exactly these [names]. A setting that was never changed is written as "x:", and importing that removes it again. */
    fun export(names: Set<String>): JSONObject = JSONObject().apply {
        val all = state.value.asMap().mapKeys { it.key.name }
        names.forEach { put(it, all[it]?.typed() ?: "x:") }
    }

    private fun Any.typed() = when (this) { is Boolean -> "b:$this"; is Int -> "i:$this"; is Float -> "f:$this"; else -> "s:$this" }

    /** Applies values from [json]. Unknown or damaged entries are skipped, never fatal. Returns how many were applied. */
    suspend fun import(json: JSONObject, replaceAll: Boolean = false): Int {
        var count = 0
        val done = data.edit { prefs ->
            if (replaceAll) prefs.clear()
            for (name in json.keys()) {
                val raw = json.optString(name)
                val text = raw.drop(2)
                when (raw.take(2)) {
                    "b:" -> text.toBooleanStrictOrNull()?.let { prefs[booleanPreferencesKey(name)] = it; count++ }
                    "i:" -> text.toIntOrNull()?.let { prefs[intPreferencesKey(name)] = it; count++ }
                    "f:" -> text.toFloatOrNull()?.let { prefs[floatPreferencesKey(name)] = it; count++ }
                    "x:" -> { prefs.asMap().keys.find { it.name == name }?.let { prefs.remove(it) }; count++ }
                    "s:" -> { prefs[stringPreferencesKey(name)] = text; count++ }
                }
            }
        }
        withTimeoutOrNull(500) { state.first { it == done } } // so that now() is up to date
        return count
    }
}

/** Lets composables and system-created classes reach the singletons without constructor injection. */
@EntryPoint
@InstallIn(SingletonComponent::class)
interface CoreEntryPoint {
    fun settings(): SettingsStore
    fun guard(): FeatureGuard
    fun safeMode(): SafeMode
    fun shell(): Shell
}

val Context.dotCore: CoreEntryPoint
    get() = EntryPointAccessors.fromApplication(applicationContext, CoreEntryPoint::class.java)

val Context.settings: SettingsStore get() = dotCore.settings()

@Composable
fun rememberSettings(): SettingsStore {
    val context = LocalContext.current
    return remember(context) { context.settings }
}

/** Reads a setting in Compose. The screen redraws when the value changes. */
@Composable
fun <T : Any> Pref<T>.asState(): State<T> {
    val store = rememberSettings()
    return remember(this) { store.flow(this) }.collectAsStateWithLifecycle(store.now(this))
}
