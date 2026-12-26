package com.trew.dotlook.launcher

import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProviderInfo
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.graphics.drawable.toBitmap
import com.trew.dotlook.core.asPref
import com.trew.dotlook.core.asSet
import com.trew.dotlook.core.asState
import com.trew.dotlook.core.rememberSettings
import com.trew.dotlook.design.*
import com.trew.dotlook.icons.IconPicker
import com.trew.dotlook.icons.IconPrefs
import com.trew.dotlook.widgets.WidgetKind
import com.trew.dotlook.widgets.WIDGET_CLASSES
import com.trew.dotlook.widgets.Widgets
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import com.trew.dotlook.core.R as Core

/** Open folder. Long press and drag an app to take it out. */
@Composable
fun FolderView(activity: LauncherActivity, folder: Item, all: List<App>) {
    val state = activity.home
    var name by remember(folder.id) { mutableStateOf(folder.label) }
    fun close() { if (name != folder.label) activity.homeStore.edit { l -> l.find(folder.id)?.let { l.update(it.copy(label = name.trim())) } ?: l }; state.folder = null }
    BackHandler { close() }
    val closeLabel = stringResource(Core.string.close)
    Box(Modifier.fillMaxSize().background(Dot.look.background.copy(alpha = if (Dot.look.glass == null) 0.72f else 0.35f)).quietClick(::close), Alignment.Center) {
        Column(Modifier.padding(24.dp).widthIn(max = 420.dp).fillMaxWidth().sheet().quietClick { }.padding(18.dp)) {
            DotField(name, { name = it.take(24) }, stringResource(Core.string.folder_name)) { DotIconButton("close", closeLabel, size = 36.dp) { close() } }
            LazyVerticalGrid(GridCells.Fixed(HomePrefs.FOLDER_COLS.asState().value), Modifier.heightIn(max = 380.dp).padding(top = 14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                items(folder.apps, { it }) { id ->
                    val app = all.find { it.id == id }
                    val hit = Hit.InFolder(folder.id, id)
                    ForgetArea(state, hit)
                    IconCell(Modifier.area(state, hit), app?.label.orEmpty(), true, Dot.look.text, { app?.let { activity.apps.launch(it) }; close() }) { AppFace(id, app?.work == true, 52.dp) }
                }
            }
        }
    }
}

/** What a long press without moving shows. */
@Composable
fun ItemMenu(activity: LauncherActivity, hit: Hit, l: Layout, close: () -> Unit) {
    val store = activity.homeStore
    val settings = rememberSettings()
    val locked by HomePrefs.LOCKED.asState()
    val item = (hit as? Hit.Placed)?.let { l.find(it.id) }
    val appId = when (hit) { is Hit.InDrawer -> hit.app; is Hit.InFolder -> hit.app; is Hit.Placed -> item?.key?.takeIf { item.kind == Kind.APP } }
    val app = appId?.let(activity.apps::find)
    var picking by remember { mutableStateOf(false) }
    if (picking && app != null) {
        IconPicker(app.label, close) { glyph ->
            settings.update(IconPrefs.OVERRIDES) { t -> (t.asSet().filterNot { it.startsWith(app.pkg + ":") } + listOfNotNull(glyph?.let { "${app.pkg}:$it" })).toSet().asPref() }
            close()
        }
        return
    }
    if (item == null && app == null) return close()
    val title = app?.label ?: item?.label?.ifBlank { null } ?: item?.let { i -> WidgetKind.entries.find { it.name == i.key }?.let { stringResource(it.title) } } ?: stringResource(Core.string.folder)
    DotDialog(close, title) {
        @Composable fun row(text: Int, glyph: String, act: () -> Unit) = DotRow(stringResource(text), Modifier.press { act(); close() }, glyph = glyph)
        Column {
            app?.let { a ->
                val shortcuts by produceState(emptyList<android.content.pm.ShortcutInfo>()) { value = withContext(Dispatchers.IO) { activity.apps.shortcuts(a) } }
                shortcuts.forEach { s ->
                    DotRow((s.shortLabel ?: s.longLabel ?: "").toString(), Modifier.press { activity.apps.open(s); close() }) {
                        if (!locked) DotIconButton("pin", stringResource(Core.string.pin_to_home), size = 38.dp) {
                            val key = activity.apps.key(s)
                            val pinned = l.items.filter { it.kind == Kind.SHORTCUT && it.key.startsWith(a.pkg + "/") }.map { it.key.split('/')[1] } + s.id
                            runCatching { activity.apps.launcher.pinShortcuts(a.pkg, pinned, a.user) }
                            store.edit { it.add(Item(it.nextId(), Kind.SHORTCUT, activity.home.page, key = key, label = (s.shortLabel ?: "").toString())) }; close()
                        }
                    }
                }
            }
            if (hit is Hit.InDrawer && !locked) row(Core.string.add_to_home, "add") { store.edit { it.add(Item(it.nextId(), Kind.APP, activity.home.page, key = hit.app)) } }
            if (item != null && !locked) {
                if (item.kind == Kind.FACE) row(Core.string.edit, "edit") {
                    WidgetKind.entries.find { it.name == item.key }?.let { activity.openSafely(Widgets.configureIntent(activity, HomeStore.faceId(item), it)) }
                }
                if (item.kind == Kind.WIDGET) {
                    val info = remember { AppWidgetManager.getInstance(activity).getAppWidgetInfo(item.widget) }
                    if (info?.configure != null && info.widgetFeatures and AppWidgetProviderInfo.WIDGET_FEATURE_RECONFIGURABLE != 0) row(Core.string.edit, "edit") { activity.reconfigure(item.widget) }
                }
                if (item.kind == Kind.FACE || item.kind == Kind.WIDGET) row(Core.string.resize, "resize") { activity.home.resizing = item.id }
                else if (!item.inDock) row(if (item.big) Core.string.make_small else Core.string.make_big, "resize") { store.edit { it.toggleBig(item.id) ?: it } }
                if (item.kind == Kind.FOLDER) row(Core.string.open, "folder") { activity.home.folder = item.id }
                if (!item.inDock) row(Core.string.next_page, "forward") { store.edit { it.remove(item.id).add(item.copy(page = item.page + 1)).clean() } }
            }
            if (app != null) {
                DotRow(stringResource(Core.string.icon_change), Modifier.press { picking = true }, glyph = "brush")
                if (hit is Hit.InDrawer) row(Core.string.hide_app, "eyeoff") { activity.apps.hide(app.id, true) }
                row(Core.string.open_app_info, "info") { activity.apps.info(app) }
                val system = remember { runCatching { activity.packageManager.getApplicationInfo(app.pkg, 0).flags and android.content.pm.ApplicationInfo.FLAG_SYSTEM != 0 }.getOrDefault(true) }
                if (!system && !app.work) row(Core.string.uninstall_app, "trash") { activity.openSafely(Intent(Intent.ACTION_DELETE, Uri.fromParts("package", app.pkg, null))) }
            }
            if (item != null && !locked) row(Core.string.remove_from_home, "close") { store.edit { it.remove(item.id).clean() } }
        }
    }
}

/** Long press on an empty place. */
@Composable
fun HomeOptions(activity: LauncherActivity, close: () -> Unit) = DotDialog(close, stringResource(Core.string.f_launcher)) {
    val settings = rememberSettings()
    val locked by HomePrefs.LOCKED.asState()
    Column {
        if (!locked) DotRow(stringResource(Core.string.widgets), Modifier.press { close(); activity.home.widgets = true }, glyph = "widget")
        listOf(Triple(Core.string.wallpapers, "wallpaper", "wallpapers"), Triple(Core.string.icons, "grid", "icons"), Triple(Core.string.home_settings, "settings", "feature/LAUNCHER")).forEach { (s, glyph, route) ->
            DotRow(stringResource(s), Modifier.press { close(); activity.openSafely(settingsRoute(activity, route)) }, glyph = glyph)
        }
        SwitchRow(stringResource(Core.string.home_lock), locked, glyph = "lock") { settings.put(HomePrefs.LOCKED, it) }
    }
}

/** DotLook widgets first: they need no permission. Then the widgets of every other app. */
@Composable
fun WidgetPicker(activity: LauncherActivity, l: Layout, close: () -> Unit) {
    val context = LocalContext.current
    var query by remember { mutableStateOf("") }
    val own = remember { WIDGET_CLASSES.values.map { it.name }.toSet() }
    val groups by produceState(emptyList<Pair<String, List<AppWidgetProviderInfo>>>()) {
        value = withContext(Dispatchers.IO) {
            val pm = context.packageManager
            AppWidgetManager.getInstance(context).installedProviders.filter { it.provider.className !in own && it.widgetCategory and AppWidgetProviderInfo.WIDGET_CATEGORY_HOME_SCREEN != 0 }
                .groupBy { i -> runCatching { pm.getApplicationLabel(pm.getApplicationInfo(i.provider.packageName, 0)).toString() }.getOrDefault(i.provider.packageName) }.toList().sortedBy { it.first.lowercase() }
        }
    }
    val resources = LocalResources.current
    DotScreen(stringResource(Core.string.widgets), close) {
        item { DotField(query, { query = it }, stringResource(Core.string.search), glyph = "search") }
        val kinds = WidgetKind.entries.filter { query.isBlank() || resources.getString(it.title).contains(query, true) }
        if (kinds.isNotEmpty()) item { SectionTitle("DotLook") }
        kinds.forEach { kind -> item(key = kind.name) {
            NavRow(stringResource(kind.title), glyph = kind.glyph) {
                val wide = kind.zones.size > 2 || kind in setOf(WidgetKind.DIGITAL, WidgetKind.MONTH, WidgetKind.EVENT, WidgetKind.WEATHER, WidgetKind.DEVICES, WidgetKind.STORAGE, WidgetKind.QUOTE)
                val low = kind in setOf(WidgetKind.ALARM, WidgetKind.DEVICES, WidgetKind.STORAGE, WidgetKind.CONTACTS, WidgetKind.TOGGLES)
                val page = activity.home.page
                activity.homeStore.edit { it.add(Item(it.nextId(), Kind.FACE, page, w = if (wide) l.cols else 2, h = if (kind == WidgetKind.MONTH) 3 else if (low) 1 else 2, key = kind.name)) }
                close()
            }
        } }
        groups.forEach { (name, list) ->
            val hits = list.filter { query.isBlank() || name.contains(query, true) || it.loadLabel(context.packageManager).contains(query, true) }
            if (hits.isNotEmpty()) item(key = "t$name") { SectionTitle(name) }
            hits.forEach { info -> item(key = info.provider.flattenToString() + info.profile) {
                DotCard(Modifier.press { close(); activity.addWidget(info) }) {
                    val picture by produceState<android.graphics.Bitmap?>(null) {
                        value = withContext(Dispatchers.IO) { runCatching { (info.loadPreviewImage(context, 0) ?: info.loadIcon(context, 0))?.let { d ->
                            val r = d.intrinsicWidth.coerceAtLeast(1).toFloat() / d.intrinsicHeight.coerceAtLeast(1); d.toBitmap((300 * r).toInt().coerceIn(60, 700), 300) } }.getOrNull() }
                    }
                    picture?.let { Image(it.asImageBitmap(), null, Modifier.height(96.dp)) }
                    val cells = if (info.targetCellWidth > 0) "  ${info.targetCellWidth} × ${info.targetCellHeight}" else ""
                    DotText(info.loadLabel(context.packageManager) + cells, style = Type.strong)
                }
            } }
        }
    }
}
