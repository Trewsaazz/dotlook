package com.trew.dotlook.overlays

import android.annotation.SuppressLint
import android.bluetooth.BluetoothManager
import android.content.Context
import android.content.Intent
import android.location.LocationManager
import android.media.AudioManager
import android.net.wifi.WifiManager
import android.nfc.NfcAdapter
import android.provider.Settings
import android.telephony.TelephonyManager
import com.trew.dotlook.core.Act
import com.trew.dotlook.core.DeviceInfo
import com.trew.dotlook.core.Feature
import com.trew.dotlook.core.Permission
import com.trew.dotlook.core.R
import com.trew.dotlook.core.ShellState
import com.trew.dotlook.core.Torch
import com.trew.dotlook.core.dotCore
import com.trew.dotlook.core.gb
import com.trew.dotlook.core.settings
import com.trew.dotlook.revert.controls
import com.trew.dotlook.revert.dndOn
import com.trew.dotlook.revert.rotationOn

class TileState(val on: Boolean = false, val detail: String = "", val glyph: String? = null)

/** Everything that can sit in the panel. */
enum class Tile(val title: Int, val glyph: String) {
    WIFI(R.string.s_wifi, "wifi"), DATA(R.string.t_data, "data"), BLUETOOTH(R.string.s_bluetooth, "bluetooth"), NFC(R.string.s_nfc, "nfc"),
    AIRPLANE(R.string.t_airplane, "airplane"), HOTSPOT(R.string.t_hotspot, "hotspot"), LOCATION(R.string.s_location, "pin"),
    TORCH(R.string.torch, "torch"), SOUND(R.string.t_sound, "volume"), DND(R.string.dnd, "dnd"), ROTATE(R.string.rotation, "rotate"),
    DARK(R.string.o_dark_mode, "moon"), MONO(R.string.f_mono, "eye"), SCREENSHOT(R.string.a_screenshot, "screenshot"), LOCK(R.string.a_lock, "lock"),
    POWER(R.string.f_power, "power"), CAPTURE(R.string.a_capture, "add"), BATTERY(R.string.wi_battery, "battery"), DEVICE(R.string.t_device, "memory"),
    ;

    private fun yes(c: Context, on: Boolean) = TileState(on, c.getString(if (on) R.string.on else R.string.off))

    @SuppressLint("MissingPermission") // a missing permission ends in the empty state below
    fun state(c: Context): TileState = runCatching {
        when (this) {
            WIFI -> yes(c, c.applicationContext.getSystemService(WifiManager::class.java).isWifiEnabled)
            DATA -> yes(c, c.getSystemService(TelephonyManager::class.java).isDataEnabled)
            BLUETOOTH -> yes(c, c.getSystemService(BluetoothManager::class.java).adapter?.isEnabled == true)
            NFC -> yes(c, NfcAdapter.getDefaultAdapter(c)?.isEnabled == true)
            AIRPLANE -> yes(c, Settings.Global.getInt(c.contentResolver, Settings.Global.AIRPLANE_MODE_ON, 0) == 1)
            LOCATION -> yes(c, c.getSystemService(LocationManager::class.java).isLocationEnabled)
            TORCH -> yes(c, Torch.on.value)
            SOUND -> when (c.getSystemService(AudioManager::class.java).ringerMode) {
                AudioManager.RINGER_MODE_SILENT -> TileState(false, c.getString(R.string.t_silent), "mute"); AudioManager.RINGER_MODE_VIBRATE -> TileState(false, c.getString(R.string.t_vibrate), "vibrate")
                else -> TileState(true, c.getString(R.string.t_sound))
            }
            DND -> yes(c, c.dndOn)
            ROTATE -> yes(c, c.rotationOn)
            DARK -> yes(c, c.resources.configuration.isNightModeActive)
            MONO -> yes(c, c.settings.now(Feature.MONOCHROME.switch))
            BATTERY -> DeviceInfo.battery(c).let { TileState(it.charging, "${it.level} %  ${it.celsius.toInt()} °C") }
            DEVICE -> DeviceInfo.ram(c).let { r -> DeviceInfo.storage(c).let { s -> TileState(false, "RAM ${r.first * 100 / r.second} %  ${(s.second - s.first).gb()} GB") } }
            else -> TileState()
        }
    }.getOrDefault(TileState())

    /** Runs the tile. Returns a page to open instead when Android does not let apps switch this directly. */
    suspend fun tap(c: Context): Any? {
        fun page(action: String) = Intent(action)
        suspend fun radio(name: String, action: String): Any? =
            if (c.dotCore.shell().run { refresh(); state.value } == ShellState.READY) { c.controls.run { radio(name, !radioOn(name)) }; null } else page(action)
        return when (this) {
            WIFI -> radio("wifi", Settings.Panel.ACTION_INTERNET_CONNECTIVITY)
            DATA -> radio("data", Settings.Panel.ACTION_INTERNET_CONNECTIVITY)
            BLUETOOTH -> radio("bluetooth", Settings.ACTION_BLUETOOTH_SETTINGS)
            NFC -> radio("nfc", Settings.ACTION_NFC_SETTINGS)
            AIRPLANE -> page(Settings.ACTION_AIRPLANE_MODE_SETTINGS)
            HOTSPOT -> page("android.settings.TETHER_SETTINGS")
            LOCATION -> page(Settings.ACTION_LOCATION_SOURCE_SETTINGS)
            TORCH -> { Torch.toggle(c); null }
            SOUND -> {
                val mode = c.getSystemService(AudioManager::class.java).ringerMode
                val silent = Permission.DND.granted(c) // silent mode needs Do not disturb access
                c.controls.ringer(when (mode) { AudioManager.RINGER_MODE_NORMAL -> AudioManager.RINGER_MODE_VIBRATE; AudioManager.RINGER_MODE_VIBRATE -> if (silent) AudioManager.RINGER_MODE_SILENT else AudioManager.RINGER_MODE_NORMAL; else -> AudioManager.RINGER_MODE_NORMAL })
                null
            }
            DND -> if (!Permission.DND.granted(c)) Permission.DND.intent(c) else try { c.controls.toggleDnd(c); null } catch (_: IllegalStateException) { page("android.settings.ZEN_MODE_SETTINGS") } // switched on by someone else
            ROTATE -> if (!Permission.MODIFY_SETTINGS.granted(c)) Permission.MODIFY_SETTINGS.intent(c) else { c.controls.toggleRotation(c); null }
            DARK -> if (c.dotCore.shell().run { refresh(); state.value } == ShellState.READY) { c.controls.dark(!c.resources.configuration.isNightModeActive); null } else page(Settings.ACTION_DISPLAY_SETTINGS)
            MONO -> { c.settings.run { put(Feature.MONOCHROME.switch, !now(Feature.MONOCHROME.switch)) }; null }
            SCREENSHOT -> Act.SCREENSHOT
            LOCK -> Act.LOCK
            POWER -> Act.POWER
            CAPTURE -> Act.CAPTURE
            BATTERY -> page(Intent.ACTION_POWER_USAGE_SUMMARY)
            DEVICE -> page(Settings.ACTION_DEVICE_INFO_SETTINGS)
        }
    }

    /** Settings page behind a long press. */
    fun details(): Intent? = when (this) {
        WIFI -> Settings.ACTION_WIFI_SETTINGS; DATA -> Settings.ACTION_DATA_USAGE_SETTINGS; BLUETOOTH -> Settings.ACTION_BLUETOOTH_SETTINGS; NFC -> Settings.ACTION_NFC_SETTINGS
        SOUND -> Settings.ACTION_SOUND_SETTINGS; DND -> "android.settings.ZEN_MODE_SETTINGS"; ROTATE, DARK -> Settings.ACTION_DISPLAY_SETTINGS; LOCATION -> Settings.ACTION_LOCATION_SOURCE_SETTINGS
        BATTERY -> Intent.ACTION_POWER_USAGE_SUMMARY; else -> null
    }?.let { Intent(it) }
}

data class Placed(val tile: Tile, val span: Int)

/** Text form "WIFI:2,TORCH:1", used for settings and presets. */
object TileLayout {
    fun parse(text: String): List<Placed> = text.split(',').mapNotNull { p ->
        val (name, span) = p.split(':').takeIf { it.size == 2 } ?: return@mapNotNull null
        Tile.entries.find { it.name == name }?.let { Placed(it, (span.toIntOrNull() ?: 1).coerceIn(1, 4)) }
    }.distinctBy { it.tile }

    fun text(list: List<Placed>) = list.joinToString(",") { "${it.tile.name}:${it.span}" }

    /** Rows from left to right; a tile that does not fit starts the next row. */
    fun rows(list: List<Placed>, columns: Int): List<List<Placed>> = list.fold(mutableListOf(mutableListOf<Placed>())) { rows, p ->
        val q = p.copy(span = p.span.coerceAtMost(columns))
        if (rows.last().sumOf { it.span } + q.span > columns) rows += mutableListOf(q) else rows.last() += q
        rows
    }.filter { it.isNotEmpty() }

    fun move(list: List<Placed>, tile: Tile, to: Tile): List<Placed> {
        val from = list.indexOfFirst { it.tile == tile }; val at = list.indexOfFirst { it.tile == to }
        return if (from < 0 || at < 0) list else list.toMutableList().apply { add(at, removeAt(from)) }
    }
}
