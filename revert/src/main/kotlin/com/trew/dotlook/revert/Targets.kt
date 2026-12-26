package com.trew.dotlook.revert

import android.Manifest
import android.app.NotificationManager
import android.app.WallpaperManager
import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.BitmapFactory
import android.media.AudioManager
import android.media.RingtoneManager
import android.net.Uri
import android.nfc.NfcAdapter
import android.provider.Settings
import androidx.core.content.edit
import com.trew.dotlook.core.Shell
import com.trew.dotlook.core.ShellOp
import com.trew.dotlook.core.ShellState
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

/** Something outside the app that can be read, changed and read back. [id] is stored in the journal. */
interface Target {
    val id: String
    suspend fun read(): String?
    suspend fun write(value: String?)
    suspend fun matches(value: String?): Boolean = read() == value

    /** adb shell command that puts [value] back, or null when adb cannot do it. */
    fun adb(value: String?): String? = null
}

/** Finds the target for an id from the journal. An interface so tests can use fake targets. */
fun interface TargetResolver { fun find(id: String): Target? }

enum class Table { SYSTEM, SECURE, GLOBAL; val shell = name.lowercase() }

@Singleton
class Targets @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val shell: Shell,
) : TargetResolver {

    override fun find(id: String): Target? {
        val parts = id.split(':', limit = 3)
        return when (parts[0]) {
            "setting" -> setting(Table.valueOf(parts[1].uppercase()), parts[2])
            "sound" -> Sound(parts[1].toInt())
            "night" -> Night()
            "dnd" -> Dnd()
            "volume" -> Volume(parts[1].toInt())
            "ringer" -> Ringer()
            "radio" -> Radio(parts[1])
            "wallpaper" -> Wallpaper(parts[1].toInt())
            else -> null
        }
    }

    fun setting(table: Table, key: String): Target = SettingTarget(table, key)
    fun sound(type: Int): Target = Sound(type)
    fun night(): Target = Night()
    fun wallpaper(which: Int): Target = Wallpaper(which)
    fun dnd(): Target = Dnd()
    fun volume(stream: Int): Target = Volume(stream)
    fun ringer(): Target = Ringer()
    fun radio(name: String): Target = Radio(name)

    /** True when secure and global settings can be changed, through the adb grant or Shizuku. */
    fun canWriteSecure() = hasGrant() || shell.state.value == ShellState.READY

    private fun hasGrant() =
        context.checkSelfPermission(Manifest.permission.WRITE_SECURE_SETTINGS) == PackageManager.PERMISSION_GRANTED

    private inner class SettingTarget(private val table: Table, private val key: String) : Target {
        override val id = "setting:${table.shell}:$key"
        private val resolver get() = context.contentResolver

        override suspend fun read(): String? = withContext(Dispatchers.IO) {
            try {
                when (table) {
                    Table.SYSTEM -> Settings.System.getString(resolver, key)
                    Table.SECURE -> Settings.Secure.getString(resolver, key)
                    Table.GLOBAL -> Settings.Global.getString(resolver, key)
                }
            } catch (_: SecurityException) { // some keys are hidden from apps; the shell user can read them
                shell.run(ShellOp.GetSetting(table.shell, key)).takeIf { it != "null" }
            }
        }

        override suspend fun write(value: String?): Unit = withContext(Dispatchers.IO) {
            val direct = if (table == Table.SYSTEM) Settings.System.canWrite(context) else hasGrant()
            if (direct) {
                try {
                    when (table) {
                        Table.SYSTEM -> Settings.System.putString(resolver, key, value)
                        Table.SECURE -> Settings.Secure.putString(resolver, key, value)
                        Table.GLOBAL -> Settings.Global.putString(resolver, key, value)
                    }
                    return@withContext
                } catch (e: IllegalArgumentException) { // non-public system keys need the shell
                    if (shell.state.value != ShellState.READY) throw e
                }
            }
            shell.run(if (value == null) ShellOp.DeleteSetting(table.shell, key) else ShellOp.PutSetting(table.shell, key, value))
        }

        override fun adb(value: String?) =
            if (value == null) "settings delete ${table.shell} $key" else "settings put ${table.shell} $key ${value.shellQuote()}"
    }

    private inner class Sound(private val type: Int) : Target {
        override val id = "sound:$type"
        private val key = when (type) {
            RingtoneManager.TYPE_RINGTONE -> Settings.System.RINGTONE
            RingtoneManager.TYPE_NOTIFICATION -> Settings.System.NOTIFICATION_SOUND
            else -> Settings.System.ALARM_ALERT
        }

        override suspend fun read(): String? = RingtoneManager.getActualDefaultRingtoneUri(context, type)?.toString()
        override suspend fun write(value: String?) =
            RingtoneManager.setActualDefaultRingtoneUri(context, type, value?.let(Uri::parse))
        // Android may add or drop query parameters such as ?title= when it stores the address.
        override suspend fun matches(value: String?) = read()?.substringBefore('?') == value?.substringBefore('?')
        override fun adb(value: String?) =
            if (value == null) "settings delete system $key" else "settings put system $key ${value.shellQuote()}"
    }

    private val audio get() = context.getSystemService(AudioManager::class.java)
    private val notifications get() = context.getSystemService(NotificationManager::class.java)

    /** Do not disturb, as an interruption filter number. */
    private inner class Dnd : Target {
        override val id = "dnd"
        override suspend fun read() = notifications.currentInterruptionFilter.toString()
        override suspend fun write(value: String?) { notifications.setInterruptionFilter(value!!.toInt()); settle(value) }
        override fun adb(value: String?) = "cmd notification set_dnd " + when (value?.toInt()) {
            NotificationManager.INTERRUPTION_FILTER_PRIORITY -> "priority"; NotificationManager.INTERRUPTION_FILTER_ALARMS -> "alarms"
            NotificationManager.INTERRUPTION_FILTER_NONE -> "none"; else -> "off"
        }
    }

    private inner class Volume(private val stream: Int) : Target {
        override val id = "volume:$stream"
        override suspend fun read() = audio.getStreamVolume(stream).toString()
        override suspend fun write(value: String?) { audio.setStreamVolume(stream, value!!.toInt(), 0); settle(value) }
        override fun adb(value: String?) = "cmd audio set-volume $stream $value"
    }

    /** Sound, vibrate or silent. */
    private inner class Ringer : Target {
        override val id = "ringer"
        override suspend fun read() = audio.ringerMode.toString()
        override suspend fun write(value: String?) { audio.ringerMode = value!!.toInt(); settle(value) }
        override fun adb(value: String?) = "cmd audio set-ringer-mode " + when (value?.toInt()) {
            AudioManager.RINGER_MODE_SILENT -> "SILENT"; AudioManager.RINGER_MODE_VIBRATE -> "VIBRATE"; else -> "NORMAL"
        }
    }

    /** Wi-Fi, mobile data, Bluetooth and NFC. Only the shell user may switch these. Values "1" and "0". */
    private inner class Radio(private val name: String) : Target {
        override val id = "radio:$name"
        private val key = mapOf("wifi" to "wifi_on", "data" to "mobile_data", "bluetooth" to "bluetooth_on")[name]
        override suspend fun read() = if (key == null) (if (NfcAdapter.getDefaultAdapter(context)?.isEnabled == true) "1" else "0")
            else if ((SettingTarget(Table.GLOBAL, key).read() ?: "0") == "0") "0" else "1" // wifi_on is 2 while in flight mode
        override suspend fun write(value: String?) { shell.run(ShellOp.Radio(name, value == "1")); settle(value) }
        override fun adb(value: String?) = "svc $name " + if (value == "1") "enable" else "disable"
    }

    /** These services answer before the change is visible; wait for it, at most two seconds. */
    private suspend fun Target.settle(value: String?) { withTimeoutOrNull(2_000) { while (read() != value) delay(30) } }

    /** Values: "yes", "no", "auto". */
    private inner class Night : Target {
        override val id = "night"
        override suspend fun read(): String = shell.run(ShellOp.GetNightMode).substringAfter(':').trim().substringBefore(' ')
        override suspend fun write(value: String?) { shell.run(ShellOp.NightMode(value ?: "auto")) }
        override fun adb(value: String?) = "cmd uimode night ${value ?: "auto"}"
    }

    /**
     * Android does not let apps read the current wallpaper. Values are "file:<path>", "live:<component>" or null
     * for the system default. A change is confirmed through the wallpaper id, which grows with every change.
     */
    private inner class Wallpaper(private val which: Int) : Target {
        override val id = "wallpaper:$which"
        private val manager = WallpaperManager.getInstance(context)
        private val memory = context.getSharedPreferences("wallpaper_ids", Context.MODE_PRIVATE)

        override suspend fun read(): String? = memory.getString("value_$which", null)
            ?.takeIf { memory.getInt("id_$which", -1) == manager.getWallpaperId(which) }

        override suspend fun write(value: String?): Unit = withContext(Dispatchers.IO) {
            when {
                value == null -> manager.clear(which)
                value.startsWith("file:") -> {
                    val file = File(value.removePrefix("file:"))
                    val size = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                    BitmapFactory.decodeFile(file.path, size)
                    check(size.outWidth > 0) { "Picture is missing" }
                    file.inputStream().use { manager.setStream(it, null, true, which) }
                }
                else -> error("This live wallpaper must be chosen by hand")
            }
            memory.edit(commit = true) {
                putString("value_$which", value).putInt("id_$which", manager.getWallpaperId(which))
            }
        }

        override suspend fun matches(value: String?) =
            memory.getInt("id_$which", -1) == manager.getWallpaperId(which) && memory.getString("value_$which", null) == value
    }

    /** What is on screen now, as far as Android tells: a live wallpaper's component, or nothing. */
    fun currentLiveWallpaper(): ComponentName? = WallpaperManager.getInstance(context).wallpaperInfo?.component
}

internal fun String.shellQuote() = "'" + replace("'", "'\\''") + "'"
