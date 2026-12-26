package com.trew.dotlook.core

import android.util.Log
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Runs feature code so that an exception in one feature cannot take down the others.
 * After [LIMIT] failures in one process the feature is switched off and shown in the health check.
 */
@Singleton
class FeatureGuard @Inject constructor(private val settings: SettingsStore) {
    private val counts = ConcurrentHashMap<Feature, Int>()
    private val _errors = MutableStateFlow<Map<Feature, String>>(emptyMap())
    val errors: StateFlow<Map<Feature, String>> = _errors

    // "inline" copies this function into the caller, so the block may contain suspend calls or return early.
    inline fun <T> run(feature: Feature, block: () -> T): T? = try {
        block()
    } catch (e: CancellationException) {
        throw e // normal way for a coroutine to stop, not an error
    } catch (e: Exception) {
        report(feature, e)
        null
    }

    fun report(feature: Feature, e: Exception) {
        Log.e("DotLook", "Feature $feature failed", e)
        _errors.update { it + (feature to (e.message ?: e.javaClass.simpleName)) }
        if (counts.merge(feature, 1, Int::plus)!! >= LIMIT) settings.put(feature.switch, false)
    }

    fun clear(feature: Feature) {
        counts.remove(feature)
        _errors.update { it - feature }
    }

    private companion object { const val LIMIT = 3 }
}
