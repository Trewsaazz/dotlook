package com.trew.dotlook

import android.content.Intent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.trew.dotlook.companion.Tool
import com.trew.dotlook.core.Act
import com.trew.dotlook.core.Category
import com.trew.dotlook.core.Feature
import com.trew.dotlook.core.Permission
import com.trew.dotlook.core.SafeMode
import com.trew.dotlook.core.asState
import com.trew.dotlook.core.dotCore
import com.trew.dotlook.design.Dot
import com.trew.dotlook.design.DotButton
import com.trew.dotlook.design.DotCard
import com.trew.dotlook.design.DotScreen
import com.trew.dotlook.design.DotText
import com.trew.dotlook.design.FeatureRow
import com.trew.dotlook.design.NavRow
import com.trew.dotlook.design.PermissionDialog
import com.trew.dotlook.design.SectionTitle
import com.trew.dotlook.design.SwitchRow
import com.trew.dotlook.design.Type
import com.trew.dotlook.design.onEachResume
import com.trew.dotlook.revert.Status
import com.trew.dotlook.icons.IconScreen
import com.trew.dotlook.glyph.GlyphSettings
import com.trew.dotlook.keyboard.KeyboardActivity
import com.trew.dotlook.launcher.LauncherSettings
import com.trew.dotlook.overlays.OVERLAY_SETTINGS
import com.trew.dotlook.overlays.OverlaySettings
import com.trew.dotlook.overlays.SaverScreen
import com.trew.dotlook.sounds.SoundScreen
import com.trew.dotlook.automation.AutomationScreen
import com.trew.dotlook.systemlook.GoodLockScreen
import com.trew.dotlook.systemlook.SystemLookScreen
import com.trew.dotlook.wallpapers.WallpaperScreen
import com.trew.dotlook.widgets.WidgetScreen
import kotlinx.coroutines.launch
import com.trew.dotlook.core.R as Core

/** Maps a route to its screen. */
@Composable
fun Screen(route: String, nav: Nav, deps: Deps) {
    val arg = route.substringAfter('/', "")
    when (route.substringBefore('/')) {
        "category" -> CategoryScreen(Category.valueOf(arg), nav)
        "feature" -> FeatureScreen(Feature.valueOf(arg), nav)
        "saver" -> SaverScreen(nav.back)
        "systemlook" -> SystemLookScreen({ nav.go("goodlock") }, nav.back)
        "goodlock" -> GoodLockScreen(nav.back)
        "automation" -> AutomationScreen(nav.back)
        "look" -> LookScreen(nav)
        "icons" -> IconScreen(nav.back)
        "widgets" -> WidgetScreen(nav.back)
        "wallpapers" -> WallpaperScreen(nav.back)
        "sounds" -> SoundScreen(nav.back)
        "gallery" -> GalleryScreen(nav)
        "permissions" -> PermissionScreen(nav)
        "revert" -> RevertScreen(nav, deps)
        "uninstall" -> UninstallScreen(nav, deps)
        else -> HomeScreen(nav, deps)
    }
}

@Composable
private fun HomeScreen(nav: Nav, deps: Deps) {
    val changes by deps.engine.journal.collectAsStateWithLifecycle(emptyList())
    val open = changes.count { it.status != Status.RESTORED }
    DotScreen(stringResource(Core.string.app_name)) {
        item { SafeModeCard() }
        items(Category.entries.size) { i ->
            val c = Category.entries[i]
            NavRow(stringResource(c.title), categorySummary(c), c.glyph) { nav.go(when (c) { Category.SOUND -> "sounds"; Category.LOOK -> "systemlook"; else -> "category/${c.name}" }) }
        }
        item { NavRow(stringResource(Core.string.widgets), glyph = "widget") { nav.go("widgets") } }
        item { NavRow(stringResource(Core.string.wallpapers), glyph = "wallpaper") { nav.go("wallpapers") } }
        item { NavRow(stringResource(Core.string.icons), glyph = "grid") { nav.go("icons") } }
        item { NavRow(stringResource(Core.string.look), stringResource(Core.string.look_sum), "brush") { nav.go("look") } }
        item { NavRow(stringResource(Core.string.permissions), stringResource(Core.string.permissions_sum), "key") { nav.go("permissions") } }
        item { NavRow(stringResource(Core.string.revert), if (open == 0) stringResource(Core.string.revert_nothing) else stringResource(Core.string.revert_open_n, open), "undo") { nav.go("revert") } }
    }
}

@Composable
private fun categorySummary(category: Category): String {
    val features = Feature.entries.filter { it.category == category }
    val on = features.count { it.switch.asState().value }
    return stringResource(Core.string.n_of_m_on, on, features.size)
}

@Composable
private fun CategoryScreen(category: Category, nav: Nav) = DotScreen(stringResource(category.title), nav.back) {
    Feature.entries.filter { it.category == category }.forEach { f -> item(key = f.name) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) { FeatureRow(f, if (f in WITH_SETTINGS) ({ nav.go("feature/${f.name}") }) else null) }
    } }
    if (category == Category.TOOLS) {
        item { SectionTitle(stringResource(Core.string.tools)) }
        Tool.entries.forEach { t -> item(key = "tool_${t.name}") { val c = LocalContext.current; NavRow(stringResource(t.title), glyph = t.glyph) { c.startActivity(Act.companion(c, t.link)) } } }
        item { val c = LocalContext.current; NavRow(stringResource(Core.string.keyboard), glyph = "keyboard") { c.startActivity(Intent(c, KeyboardActivity::class.java)) } }
        item { val c = LocalContext.current; var on by remember { mutableStateOf(Tool.isSeparate(c)) }; SwitchRow(stringResource(Core.string.tools_separate), on, stringResource(Core.string.tools_separate_sum), "grid") { on = it; Tool.separate(c, it) } }
    }
    if (category == Category.SYSTEM) item { NavRow(stringResource(Core.string.saver), glyph = "moon") { nav.go("saver") } }
}

private val WITH_SETTINGS = OVERLAY_SETTINGS + Feature.LAUNCHER + Feature.GLYPH_EDGE + Feature.GLYPH_TORCH + Feature.AUTOMATION

/** Own settings page of a feature. */
@Composable
private fun FeatureScreen(feature: Feature, nav: Nav) = when (feature) {
    Feature.LAUNCHER -> LauncherSettings(nav.back)
    Feature.GLYPH_EDGE, Feature.GLYPH_TORCH -> GlyphSettings(feature, nav.back)
    Feature.AUTOMATION -> AutomationScreen(nav.back)
    in OVERLAY_SETTINGS -> OverlaySettings(feature, nav.back)
    else -> CategoryScreen(feature.category, nav)
}

/** Shown only while safe mode is on. */
@Composable
fun SafeModeCard() {
    val active by SafeMode.ACTIVE.asState()
    val reason by SafeMode.REASON.asState()
    if (!active) return
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    DotCard(color = Dot.look.raised) {
        DotText(stringResource(Core.string.safe_mode), style = Type.title)
        DotText(stringResource(if (reason == "crashes") Core.string.safe_mode_crashes else Core.string.safe_mode_manual), color = Dot.look.dim)
        DotButton(stringResource(Core.string.safe_mode_leave), Modifier.fillMaxWidth()) { scope.launch { context.dotCore.safeMode().leave() } }
    }
}

@Composable
private fun PermissionScreen(nav: Nav) = DotScreen(stringResource(Core.string.permissions), nav.back) {
    item { DotText(stringResource(Core.string.permissions_intro), color = Dot.look.dim) }
    Permission.entries.forEach { p -> item(key = p.name) { PermissionRow(p) } }
}

@Composable
fun PermissionRow(p: Permission) {
    var asking by remember { mutableStateOf(false) }
    val granted = onEachResume(asking) { p.granted(it) }
    NavRow(stringResource(p.title), if (granted) stringResource(Core.string.granted) else stringResource(p.why), p.glyph, badge = false) { asking = true }
    if (asking) PermissionDialog(p) { asking = false }
}

@Composable
fun TwoButtons(a: @Composable (Modifier) -> Unit, b: @Composable (Modifier) -> Unit) =
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) { a(Modifier.weight(1f)); b(Modifier.weight(1f)) }
