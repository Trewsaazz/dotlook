package com.trew.dotlook.overlays

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.TrafficStats
import android.telephony.TelephonyManager
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.produceState
import androidx.compose.ui.platform.LocalContext
import com.trew.dotlook.core.Battery
import com.trew.dotlook.core.DeviceInfo
import kotlinx.coroutines.delay
import java.time.LocalDateTime
import java.util.Locale

/** Live values for status bar, panel and screen saver. Each one only listens while something shows it. */
@Composable
fun rememberBattery(): State<Battery> {
    val c = LocalContext.current.applicationContext // a stopped service loses its receivers before Compose can remove them
    return produceState(DeviceInfo.battery(c)) {
        val r = object : BroadcastReceiver() { override fun onReceive(x: Context, i: Intent) { value = DeviceInfo.battery(c, i) } }
        c.registerReceiver(r, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        awaitDispose { c.unregisterReceiver(r) }
    }
}

/** Current minute. Waits for Android's own minute signal instead of polling, unless [seconds] are shown. */
@Composable
fun rememberNow(seconds: Boolean = false): State<LocalDateTime> {
    val c = LocalContext.current.applicationContext
    if (seconds) return produceState(LocalDateTime.now()) {
        val power = c.getSystemService(android.os.PowerManager::class.java)
        while (true) { if (power.isInteractive) value = LocalDateTime.now(); delay(1_000 - System.currentTimeMillis() % 1_000) }
    }
    return produceState(LocalDateTime.now()) {
        val r = object : BroadcastReceiver() { override fun onReceive(x: Context, i: Intent) { value = LocalDateTime.now() } }
        c.registerReceiver(r, IntentFilter(Intent.ACTION_TIME_TICK).apply { addAction(Intent.ACTION_TIME_CHANGED); addAction(Intent.ACTION_TIMEZONE_CHANGED); addAction(Intent.ACTION_SCREEN_ON) })
        awaitDispose { c.unregisterReceiver(r) }
    }
}

/** Bars 0..4 for the mobile network, null without a SIM or signal. */
@Composable
fun rememberSignal(): State<Int?> {
    val phone = LocalContext.current.getSystemService(TelephonyManager::class.java)
    return produceState<Int?>(null) { while (true) { value = runCatching { phone?.signalStrength?.level }.getOrNull(); delay(10_000) } }
}

/** Wi-Fi strength 0..4, null when not connected over Wi-Fi. */
@Composable
fun rememberWifi(): State<Int?> {
    val net = LocalContext.current.getSystemService(ConnectivityManager::class.java)
    return produceState<Int?>(null) {
        val cb = object : ConnectivityManager.NetworkCallback() {
            override fun onCapabilitiesChanged(n: Network, k: NetworkCapabilities) { value = if (k.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)) bars(k.signalStrength) else null }
            override fun onLost(n: Network) { value = null }
        }
        net.registerDefaultNetworkCallback(cb)
        awaitDispose { net.unregisterNetworkCallback(cb) }
    }
}

/** -88 dBm and worse is empty, -55 and better is full. */
internal fun bars(dbm: Int): Int = if (dbm == NetworkCapabilities.SIGNAL_STRENGTH_UNSPECIFIED) 4 else ((dbm + 88) * 5 / 33).coerceIn(0, 4)

/** Received plus sent bytes per second, measured every two seconds. */
@Composable
fun rememberSpeed(): State<String> = produceState("") {
    fun total() = TrafficStats.getTotalRxBytes() + TrafficStats.getTotalTxBytes()
    var last = total()
    while (true) { delay(2_000); val now = total(); value = speed((now - last) / 2); last = now }
}

internal fun speed(bytes: Long): String = when {
    bytes < 1_000 -> "0 K"
    bytes < 1_000_000 -> "${bytes / 1_000} K"
    bytes < 10_000_000 -> String.format(Locale.US, "%.1f M", bytes / 1e6)
    else -> "${bytes / 1_000_000} M"
}
