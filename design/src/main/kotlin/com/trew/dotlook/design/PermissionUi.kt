package com.trew.dotlook.design

import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.os.SystemClock
import android.content.ContextWrapper
import android.app.Activity
import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Process
import com.trew.dotlook.core.ShellOp
import kotlinx.coroutines.launch
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.trew.dotlook.core.Feature
import com.trew.dotlook.core.Permission
import com.trew.dotlook.core.SafeMode
import com.trew.dotlook.core.ShellState
import com.trew.dotlook.core.asState
import com.trew.dotlook.core.dotCore
import com.trew.dotlook.core.rememberSettings
import com.trew.dotlook.core.R as Core

/** Runs [read] again each time the screen comes back to the front, for example after a visit to system settings. */
@Composable
fun <T> onEachResume(vararg keys: Any?, read: (Context) -> T): T {
    val context = LocalContext.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val value by produceState(read(context), lifecycle, *keys) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) { value = read(context) }
    }
    return value
}

/** Opens a system page. Some pages do not exist on every phone, so fall back to the app's own page. */
/** Opens on top of the current screen, so Back returns here. Services have no screen and need a new task. */
fun Context.openSafely(intent: Intent): Boolean = try {
    if (generateSequence(this) { (it as? ContextWrapper)?.baseContext }.none { it is Activity }) intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    startActivity(intent); true
} catch (_: ActivityNotFoundException) { false } catch (_: SecurityException) { false }

fun Context.appInfo() = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", packageName, null))

/** Explains a permission first, then asks for it. Declining is always fine. */
@Composable
fun PermissionDialog(permission: Permission, onClose: () -> Unit) {
    val context = LocalContext.current
    var asked by remember { mutableLongStateOf(0) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { result ->
        // After two refusals Android answers at once without showing its dialog. Then open the app page instead.
        if (result.values.any { !it } && SystemClock.elapsedRealtime() - asked < 500) context.openSafely(context.appInfo())
        onClose()
    }
    val role = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { onClose() }
    DotDialog(onClose, stringResource(permission.title)) {
        DotText(stringResource(permission.why))
        val restricted = permission == Permission.ACCESSIBILITY || permission == Permission.NOTIFICATION_ACCESS
        if (restricted) {
            DotText(stringResource(Core.string.restricted_how), style = Type.small, color = Dot.look.dim)
            DotButton(stringResource(Core.string.open_app_info), Modifier.fillMaxWidth(), "info", primary = false) { context.openSafely(context.appInfo()) }
        }
        if (permission == Permission.SECURE_SETTINGS) { SecureAccessGuide(); return@DotDialog }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            DotButton(stringResource(Core.string.not_now), Modifier.weight(1f), primary = false, onClick = onClose)
            DotButton(stringResource(Core.string.allow), Modifier.weight(1f)) {
                val intent = permission.intent(context)
                when {
                    permission == Permission.HOME_ROLE && intent != null -> role.launch(intent)
                    intent != null -> { if (!context.openSafely(intent)) context.openSafely(context.appInfo()); onClose() }
                    else -> { asked = SystemClock.elapsedRealtime(); launcher.launch(permission.runtime.toTypedArray()) }
                }
            }
        }
    }
}

const val ADB_GRANT = "adb shell pm grant com.trew.dotlook android.permission.WRITE_SECURE_SETTINGS"

@Composable
fun SecureAccessGuide() {
    val context = LocalContext.current
    val shell = remember { context.dotCore.shell() }
    val state = onEachResume { shell.refresh(); shell.state.value }
    val installed = remember { context.packageManager.getLaunchIntentForPackage(SHIZUKU) }
    DotText(stringResource(when (state) {
        ShellState.READY -> Core.string.shizuku_ready
        ShellState.NO_PERMISSION -> Core.string.shizuku_no_permission
        ShellState.NOT_RUNNING -> if (installed == null) Core.string.shizuku_missing else Core.string.shizuku_stopped
    }), style = Type.strong)
    when {
        state == ShellState.NO_PERMISSION -> DotButton(stringResource(Core.string.allow), Modifier.fillMaxWidth()) { shell.requestPermission() }
        state == ShellState.NOT_RUNNING && installed != null -> {
            DotButton(stringResource(Core.string.shizuku_open), Modifier.fillMaxWidth()) { context.openSafely(installed) }
            DotButton(stringResource(Core.string.shizuku_connect), Modifier.fillMaxWidth(), "refresh", primary = false) { context.restartApp() }
            DotText(stringResource(Core.string.shizuku_connect_how), color = Dot.look.dim, style = Type.small)
        }
        state == ShellState.NOT_RUNNING -> DotButton(stringResource(Core.string.shizuku_guide), Modifier.fillMaxWidth()) {
            context.openSafely(Intent(Intent.ACTION_VIEW, Uri.parse("https://shizuku.rikka.app/guide/setup/")))
        }
    }
    var kept by remember { mutableStateOf(context.checkSelfPermission(Manifest.permission.WRITE_SECURE_SETTINGS) == PackageManager.PERMISSION_GRANTED) }
    if (kept) { DotText(stringResource(Core.string.shizuku_kept), color = Dot.look.dim, style = Type.small); return }
    val scope = rememberCoroutineScope()
    if (state == ShellState.READY) DotButton(stringResource(Core.string.shizuku_keep), Modifier.fillMaxWidth()) {
        scope.launch { kept = runCatching { shell.run(ShellOp.Grant(Manifest.permission.WRITE_SECURE_SETTINGS)) }.isSuccess }
    }
    DotText(stringResource(Core.string.adb_alternative), color = Dot.look.dim, style = Type.small)
    DotText(ADB_GRANT, style = Type.small)
    DotButton(stringResource(Core.string.copy), Modifier.fillMaxWidth(), "copy", primary = false) {
        context.getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText("adb", ADB_GRANT))
    }
}

/**
 * Shizuku only connects to processes that start after it, and the accessibility service keeps ours alive.
 * Android starts the process again for this activity and binds the service again.
 */
private fun Context.restartApp() {
    startActivity(Intent.makeRestartActivityTask(packageManager.getLaunchIntentForPackage(packageName)!!.component).putExtra("route", "permissions"))
    Process.killProcess(Process.myPid())
}

const val SHIZUKU = "moe.shizuku.privileged.api"

/** Switch for one feature. If a permission is missing it says which one, and tapping asks for it. */
@Composable
fun FeatureRow(feature: Feature, onSettings: (() -> Unit)? = null) {
    val store = rememberSettings()
    val context = LocalContext.current
    val on by feature.switch.asState()
    var asking by remember { mutableStateOf<Permission?>(null) }
    val missing = onEachResume(asking, on) { c -> feature.needs.filterNot { it.granted(c) } }
    val safe by SafeMode.ACTIVE.asState()
    val summary = if (on && safe && feature.overlay) stringResource(Core.string.paused_safe) else if (on && missing.isNotEmpty()) {
        stringResource(Core.string.waiting_for, missing.map { stringResource(it.title) }.joinToString())
    } else stringResource(feature.summary)
    var warn by remember { mutableStateOf(false) }
    fun set(value: Boolean) {
        store.put(feature.switch, value)
        context.dotCore.guard().clear(feature)
        if (value) asking = feature.needs.firstOrNull { !it.granted(context) }
    }
    SwitchRow(stringResource(feature.title), on, summary, feature.glyph) { value -> if (value && feature == Feature.GLYPH_TORCH) warn = true else set(value) }
    if (warn) ConfirmDialog(stringResource(feature.title), stringResource(Core.string.torch_warning), stringResource(Core.string.torch_accept), onDismiss = { warn = false }) { set(true) }
    if (on && missing.isNotEmpty()) DotButton(stringResource(Core.string.fix_permission), Modifier.fillMaxWidth(), "key") { asking = missing.first() }
    if (on && onSettings != null) NavRow(stringResource(Core.string.customise, stringResource(feature.title)), glyph = "sliders", onClick = onSettings)
    asking?.let { p ->
        PermissionDialog(p) { asking = null }
    }
}
