package com.trew.dotlook.core

import android.content.Context
import android.content.Intent
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.net.Uri
import androidx.annotation.StringRes
import kotlinx.coroutines.flow.MutableStateFlow

/** Things a gesture or button can do. Used by launcher gestures, navigation pill, edge gestures and tiles. */
enum class Act(@param:StringRes val title: Int, val glyph: String, val viaService: Boolean = true) {
    NONE(R.string.none, "close", false),
    DRAWER(R.string.a_drawer, "grid", false),
    SEARCH(R.string.search, "search", false),
    PANEL(R.string.f_panel, "sliders"),
    NOTIFICATIONS(R.string.a_system_notifications, "bell"),
    SYSTEM_PANEL(R.string.a_system_panel, "settings"),
    LOCK(R.string.a_lock, "lock"),
    SCREENSHOT(R.string.a_screenshot, "screenshot"),
    BACK(R.string.back, "back"),
    HOME(R.string.a_home, "home"),
    RECENTS(R.string.a_recents, "files"),
    POWER(R.string.f_power, "power"),
    TORCH(R.string.torch, "torch", false),
    CAPTURE(R.string.a_capture, "add", false),
    DOTLOOK(R.string.a_dotlook, "glyph", false),
    ;

    /** Returns false when the accessibility service is needed but not running. */
    fun run(c: Context): Boolean {
        when (this) {
            NONE -> Unit
            DRAWER, SEARCH -> c.open(Intent().setClassName(c.packageName, "com.trew.dotlook.launcher.LauncherActivity").putExtra("act", name))
            CAPTURE -> c.open(companion(c, "capture"))
            DOTLOOK -> c.open(Intent().setClassName(c.packageName, "com.trew.dotlook.MainActivity"))
            TORCH -> Torch.toggle(c)
            else -> return service?.invoke(this) ?: false
        }
        return true
    }

    companion object {
        /** Set by the accessibility service while it runs. */
        @Volatile var service: ((Act) -> Boolean)? = null

        /** Opens one of the companion apps, for example "notes/3". */
        fun companion(c: Context, link: String): Intent =
            Intent().setClassName(c.packageName, "com.trew.dotlook.companion.CompanionActivity").setData(Uri.parse("dotlook:$link"))

        private fun Context.open(intent: Intent) = startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }
}

/** The rear flash. [on] follows changes made by any app once [watch] was called. */
object Torch {
    val on = MutableStateFlow(false)
    private var watching = false

    fun camera(c: Context): String? = c.getSystemService(CameraManager::class.java).run {
        runCatching { cameraIdList.firstOrNull { getCameraCharacteristics(it).get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true } }.getOrNull()
    }

    fun watch(c: Context) {
        if (watching) return
        watching = true
        val main = camera(c)
        c.getSystemService(CameraManager::class.java).registerTorchCallback(c.mainExecutor, object : CameraManager.TorchCallback() {
            override fun onTorchModeChanged(id: String, enabled: Boolean) { if (id == main) on.value = enabled }
        })
    }

    /** Returns false when there is no flash or the camera is using it. */
    fun set(c: Context, value: Boolean): Boolean = runCatching { c.getSystemService(CameraManager::class.java).setTorchMode(camera(c)!!, value); on.value = value }.isSuccess
    fun toggle(c: Context) { watch(c); set(c, !on.value) }
}

/** Packages with open notifications. Filled by the notification listener, read by the launcher for its dots. */
object Notices { val packages = MutableStateFlow<Set<String>>(emptySet()) }
