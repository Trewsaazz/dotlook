package com.trew.dotlook.core

import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey

/** One typed setting: its storage key and its default value. */
class Pref<T : Any>(internal val key: Preferences.Key<T>, val default: T) {
    val name get() = key.name
}

fun pref(name: String, default: Boolean) = Pref(booleanPreferencesKey(name), default)
fun pref(name: String, default: Int) = Pref(intPreferencesKey(name), default)
fun pref(name: String, default: Float) = Pref(floatPreferencesKey(name), default)
fun pref(name: String, default: String) = Pref(stringPreferencesKey(name), default)

/** Package lists and similar sets are stored as one comma separated string, so they export as plain text. */
fun String.asSet(): Set<String> = split(',').filterTo(LinkedHashSet()) { it.isNotBlank() }
fun Set<String>.asPref(): String = joinToString(",")
