package com.trew.dotlook.core

import android.annotation.SuppressLint
import android.app.ActivityManager
import android.app.usage.StorageStatsManager
import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.BatteryManager
import android.os.storage.StorageManager
import android.provider.CalendarContract
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import java.time.LocalDate
import java.time.ZoneId
import kotlin.coroutines.resume

data class Battery(val level: Int, val charging: Boolean, val celsius: Float)
data class BtDevice(val name: String, val level: Int, val glyph: String)
data class Event(val id: Long, val title: String, val begin: Long, val end: Long, val allDay: Boolean, val place: String)

/** Reads values from the phone once. Nothing here polls. */
object DeviceInfo {
    fun battery(c: Context, sticky: Intent? = c.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))): Battery {
        val level = sticky?.getIntExtra(BatteryManager.EXTRA_LEVEL, 0) ?: 0
        val scale = sticky?.getIntExtra(BatteryManager.EXTRA_SCALE, 100)?.coerceAtLeast(1) ?: 100
        return Battery(level * 100 / scale, (sticky?.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) ?: 0) != 0,
            (sticky?.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 0) ?: 0) / 10f)
    }

    /** Used and total bytes. */
    fun ram(c: Context): Pair<Long, Long> = ActivityManager.MemoryInfo().also { c.getSystemService(ActivityManager::class.java).getMemoryInfo(it) }.let { it.totalMem - it.availMem to it.totalMem }

    fun storage(c: Context): Pair<Long, Long> {
        val stats = c.getSystemService(StorageStatsManager::class.java)
        val total = stats.getTotalBytes(StorageManager.UUID_DEFAULT)
        return total - stats.getFreeBytes(StorageManager.UUID_DEFAULT) to total
    }

    /** Connected Bluetooth devices that report a battery level. */
    @SuppressLint("MissingPermission", "DiscouragedPrivateApi")
    fun devices(c: Context): List<BtDevice> {
        if (!Permission.NEARBY.granted(c)) return emptyList()
        val adapter = c.getSystemService(BluetoothManager::class.java)?.adapter ?: return emptyList()
        return adapter.bondedDevices.orEmpty().mapNotNull { d ->
            // Android has the value but no public method for it. If the method disappears the device is simply not listed.
            val level = runCatching { BluetoothDevice::class.java.getMethod("getBatteryLevel").invoke(d) as Int }.getOrDefault(-1)
            if (level !in 0..100) null else BtDevice(d.alias ?: d.name ?: "?", level, when (d.bluetoothClass?.majorDeviceClass) {
                0x700 -> "watch"; 0x400 -> "headphones"; 0x500 -> "game"; else -> "bluetooth"
            })
        }
    }

    /** Screen time today in minutes, and the most used apps with their minutes. */
    fun screenTime(c: Context): Pair<Int, List<Pair<String, Int>>>? {
        if (!Permission.USAGE.granted(c)) return null
        val start = LocalDate.now().atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()
        val now = System.currentTimeMillis()
        val events = c.getSystemService(UsageStatsManager::class.java).queryEvents(start, now)
        val list = ArrayList<Triple<String, Int, Long>>()
        val e = UsageEvents.Event()
        while (events.getNextEvent(e)) list += Triple(e.packageName ?: "", e.eventType, e.timeStamp)
        val perApp = foreground(list, start, now)
        return (perApp.values.sum() / 60_000).toInt() to perApp.entries.sortedByDescending { it.value }.take(5).map { it.key to (it.value / 60_000).toInt() }
    }

    /** Adds up the time each app was in front, from resume and pause events. */
    internal fun foreground(events: List<Triple<String, Int, Long>>, start: Long, now: Long): Map<String, Long> {
        val total = HashMap<String, Long>()
        var pkg: String? = null; var since = start
        fun close(at: Long) { pkg?.let { total.merge(it, (at - since).coerceAtLeast(0), Long::plus) }; pkg = null }
        for ((p, type, time) in events) when (type) {
            UsageEvents.Event.ACTIVITY_RESUMED -> { if (p != pkg) { close(time); pkg = p; since = time } }
            UsageEvents.Event.ACTIVITY_PAUSED, UsageEvents.Event.ACTIVITY_STOPPED -> if (p == pkg) close(time)
            UsageEvents.Event.SCREEN_NON_INTERACTIVE, UsageEvents.Event.DEVICE_SHUTDOWN -> close(time)
        }
        close(now)
        return total
    }

    private val STEP_BASE = pref("step_base", "")

    /** Steps since midnight. The sensor counts since the last reboot, so the first reading of a day is the base. */
    suspend fun steps(c: Context): Int? {
        if (!Permission.STEPS.granted(c)) return null
        val total = readSensor(c, Sensor.TYPE_STEP_COUNTER)?.get(0)?.toInt() ?: return null
        val today = LocalDate.now().toString()
        val (count, base) = stepsToday(c.settings.now(STEP_BASE), today, total)
        c.settings.set(STEP_BASE, base)
        return count
    }

    /** Stored text is "date|sensor value at the last reading|steps counted today". */
    internal fun stepsToday(stored: String, today: String, sensor: Int): Pair<Int, String> {
        val p = stored.split('|')
        val last = p.getOrNull(1)?.toIntOrNull() ?: sensor
        val before = if (p[0] == today) p.getOrNull(2)?.toIntOrNull() ?: 0 else 0
        val added = if (p[0] == today) { if (sensor >= last) sensor - last else sensor } else 0 // sensor < last: the phone was restarted
        return before + added to "$today|$sensor|${before + added}"
    }

    /** One reading of a sensor, or null if there is none within two seconds. */
    suspend fun readSensor(c: Context, type: Int): FloatArray? {
        val manager = c.getSystemService(SensorManager::class.java)
        val sensor = manager.getDefaultSensor(type) ?: return null
        return withTimeoutOrNull(2_000) {
            suspendCancellableCoroutine { cont ->
                val listener = object : SensorEventListener {
                    override fun onSensorChanged(e: SensorEvent) { manager.unregisterListener(this); if (cont.isActive) cont.resume(e.values.clone()) }
                    override fun onAccuracyChanged(s: Sensor?, a: Int) = Unit
                }
                cont.invokeOnCancellation { manager.unregisterListener(listener) }
                manager.registerListener(listener, sensor, SensorManager.SENSOR_DELAY_UI)
            }
        }
    }

    /** Compass heading in degrees from the rotation sensor values. */
    fun heading(rotation: FloatArray): Float {
        val m = FloatArray(9); val o = FloatArray(3)
        SensorManager.getRotationMatrixFromVector(m, rotation.copyOf(minOf(rotation.size, 4))); SensorManager.getOrientation(m, o)
        return (Math.toDegrees(o[0].toDouble()).toFloat() + 360) % 360
    }

    fun events(c: Context, days: Int = 14, limit: Int = 8): List<Event>? {
        if (!Permission.CALENDAR.granted(c)) return null
        val now = System.currentTimeMillis()
        val uri = CalendarContract.Instances.CONTENT_URI.buildUpon().appendPath("$now").appendPath("${now + days * 86_400_000L}").build()
        val cols = arrayOf(CalendarContract.Instances.EVENT_ID, CalendarContract.Instances.TITLE, CalendarContract.Instances.BEGIN,
            CalendarContract.Instances.END, CalendarContract.Instances.ALL_DAY, CalendarContract.Instances.EVENT_LOCATION)
        val list = ArrayList<Event>()
        c.contentResolver.query(uri, cols, "${CalendarContract.Instances.VISIBLE} = 1", null, "${CalendarContract.Instances.BEGIN} ASC")?.use {
            while (it.moveToNext() && list.size < limit) {
                var begin = it.getLong(2); var end = it.getLong(3); val allDay = it.getInt(4) == 1
                if (allDay) { // all-day events are stored in UTC; move them to local midnight
                    val zone = java.util.TimeZone.getDefault(); begin -= zone.getOffset(begin); end -= zone.getOffset(end)
                }
                if (end > now) list += Event(it.getLong(0), it.getString(1).orEmpty(), begin, end, allDay, it.getString(5).orEmpty())
            }
        }
        return list
    }
}

/** "1.2 GB" style text without a locale dependent unit. */
fun Long.gb(): String = "%.0f".format(this / 1e9)
