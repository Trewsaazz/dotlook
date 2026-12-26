package com.trew.dotlook

import android.app.UiModeManager
import android.content.Context
import android.content.Intent
import android.hardware.Sensor
import android.hardware.SensorManager
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.os.Build
import android.os.Debug
import android.os.Process
import android.os.SystemClock
import android.os.VibrationEffect
import android.os.VibratorManager
import android.provider.Settings
import android.view.Display
import android.hardware.display.DisplayManager
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.trew.dotlook.core.*
import com.trew.dotlook.design.*
import com.trew.dotlook.revert.Backup
import com.trew.dotlook.revert.Change
import com.trew.dotlook.revert.Status
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import com.trew.dotlook.core.R as Core

// ---------- health check ----------

private class Report(val drifted: List<Change>, val failed: List<Change>, val open: Int, val script: Boolean)

/** Looks at the real state each time the page opens or is returned to. A line without a problem is a check that passed. */
@Composable
fun HealthScreen(nav: Nav, deps: Deps) {
    val context = LocalContext.current; val look = Dot.look
    var asking by remember { mutableStateOf<Permission?>(null) }
    val errors by context.dotCore.guard().errors.collectAsStateWithLifecycle()
    val safe by SafeMode.ACTIVE.asState()
    var round by remember { mutableIntStateOf(0) }
    val back = onEachResume { SystemClock.elapsedRealtime() } // a new value after each return to the page
    val on = Feature.entries.filter { it.switch.asState().value }
    val missing = onEachResume(asking, on, round) { c -> on.flatMap { it.needs }.distinct().filterNot { it.granted(c) } }
    val battery = onEachResume(asking, round) { Permission.BATTERY.granted(it) }
    val service = on.any { Permission.ACCESSIBILITY in it.needs } && Permission.ACCESSIBILITY !in missing
    // The service needs a moment after the app starts, so a missing one only counts after two seconds.
    val bound by produceState(true, back, round) { delay(2_000); value = Act.service != null }
    val report by produceState<Report?>(null, back, round) { value = withContext(Dispatchers.IO) {
        val open = deps.engine.open()
        Report(deps.engine.drifted(), open.filter { it.status == Status.FAILED }, open.size, deps.backup.find(Backup.SCRIPT) != null)
    } }
    val r = report
    val problems = missing.size + errors.size + (r?.let { it.drifted.size + it.failed.size + if (it.open > 0 && !it.script) 1 else 0 } ?: 0) + listOf(safe, !battery && on.any { it.overlay }, service && !bound).count { it }

    @Composable fun Passed(title: Int) = DotRow(stringResource(title), summary = stringResource(Core.string.hc_ok), glyph = "check")
    DotScreen(stringResource(Core.string.health), nav.back) {
        item { DotCard {
            DotText(if (r == null) stringResource(Core.string.hc_busy) else if (problems == 0) stringResource(Core.string.hc_good) else stringResource(Core.string.hc_problems, problems), style = Type.title, color = if (r != null && problems > 0) look.accent else look.text)
        } }
        if (safe) item { SafeModeCard() }
        if (missing.isEmpty()) item { Passed(Core.string.hc_permissions) }
        missing.forEach { p -> item(key = p.name) { NavRow(stringResource(p.title), stringResource(Core.string.hc_needed_by, on.filter { p in it.needs }.map { stringResource(it.title) }.joinToString()), p.glyph, badge = true) { asking = p } } }
        if (service && !bound) item { NavRow(stringResource(Core.string.hc_service), stringResource(Core.string.hc_service_sum), "sos", badge = true) { context.openSafely(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) } }
        else if (service) item { Passed(Core.string.p_accessibility) }
        if (errors.isEmpty()) item { Passed(Core.string.hc_errors) }
        errors.forEach { (f, text) -> item(key = "e${f.name}") { NavRow(stringResource(f.title), stringResource(Core.string.hc_error, text), "sos", badge = true) { context.dotCore.guard().clear(f); nav.go(f.category.route) } } }
        if (r != null) {
            if (r.drifted.isEmpty() && r.failed.isEmpty()) item { Passed(Core.string.hc_values) }
            r.failed.forEach { c -> item(key = "f${c.id}") { NavRow(c.label(), stringResource(Core.string.st_failed) + ": " + c.note, "sos", badge = true) { nav.go("revert") } } }
            r.drifted.forEach { c -> item(key = "d${c.id}") { NavRow(c.label(), stringResource(Core.string.hc_drifted), "refresh", badge = true) { nav.go("revert") } } }
            if (r.open > 0 && !r.script) item { NavRow(stringResource(Core.string.backup), stringResource(Core.string.hc_script), "terminal", badge = true) { nav.go("revert") } }
        }
        if (!battery && on.any { it.overlay }) item { NavRow(stringResource(Permission.BATTERY.title), stringResource(Permission.BATTERY.why), "battery", badge = true) { asking = Permission.BATTERY } }
        item { DotButton(stringResource(Core.string.hc_again), Modifier.fillMaxWidth(), "refresh", primary = false) { round++ } }
        item { SectionTitle(stringResource(Core.string.wel_2)) }
        samsungSteps()
    }
    asking?.let { PermissionDialog(it) { asking = null } }
}

// ---------- battery ----------

private enum class Cost(val title: Int) { NONE(Core.string.cost_none), LOW(Core.string.cost_low), MORE(Core.string.cost_more) }

/** Why each feature costs what it costs. Judged from how it is built; the measured numbers are above the list. */
private fun Feature.cost(): Pair<Cost, Int> = when (this) {
    Feature.STATUS_BAR -> Cost.LOW to Core.string.why_status
    Feature.GLYPH_EDGE -> Cost.MORE to Core.string.why_edge
    Feature.GLYPH_TORCH -> Cost.MORE to Core.string.why_torch
    Feature.LOCK_CLOCK -> Cost.LOW to Core.string.why_lock
    Feature.WEATHER -> Cost.LOW to Core.string.why_weather
    Feature.FLIP_SILENCE -> Cost.LOW to Core.string.why_flip
    Feature.AUTOMATION -> Cost.LOW to Core.string.why_rules
    else -> Cost.NONE to Core.string.why_none
}

@Composable
fun BatteryScreen(nav: Nav) {
    val context = LocalContext.current
    // Processor time DotLook used since its process started, as a share of that time. Both numbers come from Android.
    val load by produceState(0f to 0) { while (true) {
        val used = Process.getElapsedCpuTime(); val lived = SystemClock.elapsedRealtime() - Process.getStartElapsedRealtime()
        value = withContext(Dispatchers.Default) { used * 100f / lived.coerceAtLeast(1) to (Debug.getPss() / 1024).toInt() }
        delay(3_000)
    } }
    val minutes = (SystemClock.elapsedRealtime() - Process.getStartElapsedRealtime()) / 60_000
    DotScreen(stringResource(Core.string.battery_page), nav.back) {
        item { DotText(stringResource(Core.string.bat_intro), color = Dot.look.dim) }
        item { DotRow(stringResource(Core.string.bat_cpu), summary = if (minutes < 5) stringResource(Core.string.bat_cpu_wait) else stringResource(Core.string.bat_cpu_sum, if (minutes < 60) "$minutes min" else "${minutes / 60} h ${minutes % 60} min"), glyph = "bars") { if (minutes >= 5) MatrixText("%.1f%%".format(load.first), 18.dp) } }
        item { DotRow(stringResource(Core.string.bat_memory), glyph = "memory") { MatrixText("${load.second} MB", 18.dp) } }
        item { NavRow(stringResource(Core.string.bat_open), stringResource(Core.string.bat_open_sum), "battery") { context.openSafely(Intent(Intent.ACTION_POWER_USAGE_SUMMARY)) } }
        item { NavRow(stringResource(Core.string.pre_saver), stringResource(Core.string.bat_mode), "bolt") { nav.go("automation") } }
        val on = Feature.entries.filter { context.settings.now(it.switch) }
        for (cost in Cost.entries.reversed()) {
            val list = on.filter { it.cost().first == cost }
            if (list.isNotEmpty()) item { SectionTitle(stringResource(cost.title)) }
            list.forEach { f -> item(key = f.name) { DotRow(stringResource(f.title), summary = stringResource(f.cost().second), glyph = f.glyph) } }
        }
    }
}

// ---------- compatibility ----------

/** One line of the report: null [ok] is plain information. */
private class Line(val name: Int, val value: String, val ok: Boolean? = null)

/** One UI keeps its version in a hidden number: 170000 means 8.0. Other phones do not have it. */
internal fun oneUi(raw: Int): String? = (raw - 90_000).takeIf { it >= 10_000 }?.let { "${it / 10_000}.${it % 10_000 / 100}" }

private fun report(c: Context, text: (Int) -> String): List<Line> {
    val sensors = c.getSystemService(SensorManager::class.java)
    val vibrator = c.getSystemService(VibratorManager::class.java).defaultVibrator
    val camera = c.getSystemService(CameraManager::class.java)
    val torch = runCatching { camera.cameraIdList.maxOfOrNull { camera.getCameraCharacteristics(it).get(CameraCharacteristics.FLASH_INFO_STRENGTH_MAXIMUM_LEVEL) ?: 0 } }.getOrNull() ?: 0
    val display = c.getSystemService(DisplayManager::class.java).getDisplay(Display.DEFAULT_DISPLAY)
    @Suppress("PrivateApi") val sem = runCatching { Build.VERSION::class.java.getField("SEM_PLATFORM_INT").getInt(null) }.getOrDefault(0)
    fun yes(ok: Boolean) = text(if (ok) Core.string.co_yes else Core.string.co_no)
    fun sensor(name: Int, type: Int) = (sensors.getDefaultSensor(type) != null).let { Line(name, yes(it), it) }
    val shell = c.dotCore.shell().state.value
    return listOf(
        Line(Core.string.co_model, "${Build.MANUFACTURER} ${Build.MODEL}"),
        Line(Core.string.co_android, "${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})"),
        Line(Core.string.co_oneui, oneUi(sem) ?: text(Core.string.co_not_samsung), oneUi(sem) != null),
        Line(Core.string.co_screen, display.supportedModes.maxOf { it.refreshRate }.toInt().let { "$it Hz" }),
        Line(Core.string.co_haptics, yes(vibrator.areAllPrimitivesSupported(VibrationEffect.Composition.PRIMITIVE_TICK)), vibrator.areAllPrimitivesSupported(VibrationEffect.Composition.PRIMITIVE_TICK)),
        Line(Core.string.co_torch, if (torch > 1) "$torch" else yes(false), torch > 1),
        sensor(Core.string.co_compass, Sensor.TYPE_ROTATION_VECTOR), sensor(Core.string.co_steps, Sensor.TYPE_STEP_COUNTER), sensor(Core.string.co_flip, Sensor.TYPE_ACCELEROMETER),
        Line(Core.string.p_secure, text(when (shell) { ShellState.READY -> Core.string.shizuku_ready; ShellState.NO_PERMISSION -> Core.string.shizuku_no_permission; ShellState.NOT_RUNNING -> Core.string.shizuku_stopped }), shell == ShellState.READY),
        Line(Core.string.co_contrast, yes(c.getSystemService(UiModeManager::class.java).contrast > 0f)),
    )
}

private val LIMITS = listOf(Core.string.no_recents, Core.string.no_lock, Core.string.no_aod, Core.string.no_font, Core.string.no_panel, Core.string.no_radios, Core.string.no_glyph, Core.string.no_wall)

@Composable
fun CompatScreen(nav: Nav) {
    val context = LocalContext.current
    val resources = LocalResources.current
    val lines = onEachResume(resources) { report(it, resources::getString) }
    DotScreen(stringResource(Core.string.compat), nav.back) {
        lines.forEach { l -> item(key = l.name) { DotRow(stringResource(l.name), summary = l.value, glyph = when (l.ok) { true -> "check"; false -> "remove"; null -> "info" }) } }
        item { SectionTitle(stringResource(Core.string.co_limits)) }
        item { DotText(stringResource(Core.string.co_limits_sum), color = Dot.look.dim) }
        LIMITS.forEach { l -> item(key = "l$l") { DotRow(stringResource(l), glyph = "remove") } }
        item { DotButton(stringResource(Core.string.share), Modifier.fillMaxWidth(), "share", primary = false) {
            val text = lines.joinToString("\n") { resources.getString(it.name) + ": " + it.value }
            context.openSafely(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text), null))
        } }
    }
}
