package com.trew.dotlook.core

import android.app.ActivityManager
import android.app.ApplicationExitInfo
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Turns off everything drawn over other apps, after repeated crashes or on request.
 * The feature switches keep their values, so leaving safe mode brings the setup back.
 */
@Singleton
class SafeMode @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val settings: SettingsStore,
) {
    val active: Flow<Boolean> = settings.flow(ACTIVE)
    fun isActive() = settings.now(ACTIVE)

    /** True while [feature] should be running. */
    fun running(feature: Feature): Flow<Boolean> =
        combine(settings.flow(feature.switch), active) { on, safe -> on && !(safe && feature.overlay) }

    fun isRunning(feature: Feature) = settings.now(feature.switch) && !(isActive() && feature.overlay)

    suspend fun enter(reason: String) {
        settings.set(REASON, reason)
        settings.set(ACTIVE, true)
    }

    suspend fun leave() {
        settings.set(SINCE, System.currentTimeMillis().toString()) // older crashes no longer count
        settings.set(ACTIVE, false)
    }

    /** Called on every process start. Android keeps the exit reasons, including native crashes and freezes. */
    suspend fun checkCrashes(now: Long = System.currentTimeMillis()) {
        if (isActive()) return
        // While an update is being installed Android may start the process before its files are ready, which looks like a crash.
        val updated = context.packageManager.getPackageInfo(context.packageName, 0).lastUpdateTime + 5_000
        val since = maxOf(settings.now(SINCE).toLongOrNull() ?: 0L, updated)
        val exits = context.getSystemService(ActivityManager::class.java)
            .getHistoricalProcessExitReasons(context.packageName, 0, 10)
            .filter { it.reason in BAD }.map { it.timestamp }
        if (tooManyCrashes(exits, since, now)) enter("crashes")
    }

    companion object {
        val ACTIVE = pref("safe_mode", false)
        val REASON = pref("safe_mode_reason", "")
        private val SINCE = pref("safe_mode_since", "0")
        private val BAD = setOf(
            ApplicationExitInfo.REASON_CRASH, ApplicationExitInfo.REASON_CRASH_NATIVE, ApplicationExitInfo.REASON_ANR,
        )
        const val WINDOW_MS = 2 * 60_000L
        const val MAX_CRASHES = 3

        internal fun tooManyCrashes(times: List<Long>, since: Long, now: Long) =
            times.count { it > since && now - it in 0..WINDOW_MS } >= MAX_CRASHES
    }
}

/**
 * Emergency exit. Sent by our notification, by a gesture, or from a computer:
 * `adb shell am broadcast -n com.trew.dotlook/.core.EmergencyReceiver`
 * The manifest requires the DUMP permission, which adb has and other apps cannot get.
 */
class EmergencyReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) = goAsync(context) {
        context.dotCore.safeMode().enter("manual")
    }
}
