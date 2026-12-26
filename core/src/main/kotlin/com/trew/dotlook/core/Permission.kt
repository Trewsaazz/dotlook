package com.trew.dotlook.core

import android.Manifest
import android.annotation.SuppressLint
import android.app.AlarmManager
import android.app.AppOpsManager
import android.app.NotificationManager
import android.app.role.RoleManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.os.Process
import android.provider.Settings
import androidx.annotation.StringRes
import androidx.core.app.NotificationManagerCompat

/**
 * Everything DotLook may ask for. [why] is shown before asking.
 * [runtime] permissions use the normal dialog; the others open a settings page ([intent]).
 */
enum class Permission(
    @param:StringRes val title: Int,
    @param:StringRes val why: Int,
    val glyph: String,
    val runtime: List<String> = emptyList(),
) {
    HOME_ROLE(R.string.p_home, R.string.p_home_why, "home"),
    ACCESSIBILITY(R.string.p_accessibility, R.string.p_accessibility_why, "sliders"),
    NOTIFICATION_ACCESS(R.string.p_listener, R.string.p_listener_why, "bell"),
    NOTIFICATIONS(R.string.p_notifications, R.string.p_notifications_why, "message",
        if (Build.VERSION.SDK_INT >= 33) listOf(Manifest.permission.POST_NOTIFICATIONS) else emptyList()),
    MODIFY_SETTINGS(R.string.p_write, R.string.p_write_why, "settings"),
    SECURE_SETTINGS(R.string.p_secure, R.string.p_secure_why, "terminal"),
    DND(R.string.p_dnd, R.string.p_dnd_why, "dnd"),
    USAGE(R.string.p_usage, R.string.p_usage_why, "bars"),
    FULL_SCREEN(R.string.p_full_screen, R.string.p_full_screen_why, "resize"),
    EXACT_ALARM(R.string.p_alarm, R.string.p_alarm_why, "alarm"),
    BATTERY(R.string.p_battery, R.string.p_battery_why, "battery"),
    CALENDAR(R.string.p_calendar, R.string.p_calendar_why, "calendar", listOf(Manifest.permission.READ_CALENDAR)),
    CONTACTS(R.string.p_contacts, R.string.p_contacts_why, "contacts", listOf(Manifest.permission.READ_CONTACTS)),
    STEPS(R.string.p_steps, R.string.p_steps_why, "steps", listOf(Manifest.permission.ACTIVITY_RECOGNITION)),
    NEARBY(R.string.p_nearby, R.string.p_nearby_why, "bluetooth", listOf(Manifest.permission.BLUETOOTH_CONNECT)),
    LOCATION(R.string.p_location, R.string.p_location_why, "pin", listOf(Manifest.permission.ACCESS_COARSE_LOCATION)),
    MICROPHONE(R.string.p_mic, R.string.p_mic_why, "mic", listOf(Manifest.permission.RECORD_AUDIO)),
    AUDIO(R.string.p_audio, R.string.p_audio_why, "music",
        listOf(if (Build.VERSION.SDK_INT >= 33) Manifest.permission.READ_MEDIA_AUDIO else Manifest.permission.READ_EXTERNAL_STORAGE)),
    PHOTOS(R.string.p_photos, R.string.p_photos_why, "photo",
        listOf(if (Build.VERSION.SDK_INT >= 33) Manifest.permission.READ_MEDIA_IMAGES else Manifest.permission.READ_EXTERNAL_STORAGE)),
    ;

    fun granted(c: Context): Boolean = when (this) {
        HOME_ROLE -> c.getSystemService(RoleManager::class.java).isRoleHeld(RoleManager.ROLE_HOME)
        ACCESSIBILITY -> Settings.Secure.getString(c.contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES)
            .orEmpty().split(':').any { ComponentName.unflattenFromString(it)?.packageName == c.packageName }
        NOTIFICATION_ACCESS -> c.packageName in NotificationManagerCompat.getEnabledListenerPackages(c)
        NOTIFICATIONS -> NotificationManagerCompat.from(c).areNotificationsEnabled()
        MODIFY_SETTINGS -> Settings.System.canWrite(c)
        SECURE_SETTINGS -> has(c, Manifest.permission.WRITE_SECURE_SETTINGS) || c.dotCore.shell().state.value == ShellState.READY
        DND -> c.getSystemService(NotificationManager::class.java).isNotificationPolicyAccessGranted
        USAGE -> c.getSystemService(AppOpsManager::class.java)
            .unsafeCheckOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), c.packageName) == AppOpsManager.MODE_ALLOWED
        FULL_SCREEN -> Build.VERSION.SDK_INT < 34 || c.getSystemService(NotificationManager::class.java).canUseFullScreenIntent()
        EXACT_ALARM -> c.getSystemService(AlarmManager::class.java).canScheduleExactAlarms()
        BATTERY -> c.getSystemService(PowerManager::class.java).isIgnoringBatteryOptimizations(c.packageName)
        else -> runtime.all { has(c, it) }
    }

    /** Settings page for permissions that have no dialog. Null when [runtime] should be requested instead. */
    @SuppressLint("BatteryLife", "InlinedApi") // sideloaded app; the owner chooses this knowingly on the permission page
    fun intent(c: Context): Intent? {
        val self = Uri.fromParts("package", c.packageName, null)
        return when (this) {
            HOME_ROLE -> c.getSystemService(RoleManager::class.java).createRequestRoleIntent(RoleManager.ROLE_HOME)
            ACCESSIBILITY -> Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)
            NOTIFICATION_ACCESS -> Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)
            NOTIFICATIONS -> if (runtime.isNotEmpty()) null else
                Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, c.packageName)
            MODIFY_SETTINGS -> Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS, self)
            DND -> Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS)
            USAGE -> Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS)
            FULL_SCREEN -> Intent(Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT, self)
            EXACT_ALARM -> Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, self)
            BATTERY -> Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, self)
            else -> null
        }
    }

    private fun has(c: Context, name: String) = c.checkSelfPermission(name) == PackageManager.PERMISSION_GRANTED
}
