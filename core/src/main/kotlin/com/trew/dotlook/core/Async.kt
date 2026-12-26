package com.trew.dotlook.core

import android.content.BroadcastReceiver
import android.content.Context
import android.util.Log
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/** Scope for short work that must finish even if the screen that started it closes. */
val AppScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

/** Lets a broadcast receiver do suspend work; Android keeps the process alive until it ends (max about 10 s). */
fun BroadcastReceiver.goAsync(context: Context, block: suspend () -> Unit) {
    val pending = goAsync()
    AppScope.launch {
        try {
            block()
        } catch (e: Exception) {
            Log.e("DotLook", "${javaClass.simpleName} failed", e)
        } finally {
            pending.finish()
        }
    }
}
