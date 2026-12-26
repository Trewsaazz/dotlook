package com.trew.dotlook.icons

import android.content.Context
import android.content.Intent
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.trew.dotlook.core.asPref
import com.trew.dotlook.core.asSet
import com.trew.dotlook.core.asState
import com.trew.dotlook.core.rememberSettings
import com.trew.dotlook.design.*
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import com.trew.dotlook.core.R as Core

@EntryPoint
@InstallIn(SingletonComponent::class)
interface IconEntryPoint { fun icons(): IconRenderer }

val Context.icons: IconRenderer get() = EntryPointAccessors.fromApplication(applicationContext, IconEntryPoint::class.java).icons()

data class AppEntry(val pkg: String, val label: String)

fun Context.launchableApps(): List<AppEntry> = packageManager
    .queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), 0)
    .map { AppEntry(it.activityInfo.packageName, it.loadLabel(packageManager).toString()) }
    .distinctBy { it.pkg }.sortedBy { it.label.lowercase() }

@Composable
fun rememberApps(): List<AppEntry> {
    val context = LocalContext.current
    val apps by produceState(emptyList<AppEntry>()) { value = withContext(Dispatchers.IO) { context.launchableApps() } }
    return apps
}

/** Finished icons, up to 24 MB, so scrolling does not draw them again. */
private val cache = object : android.util.LruCache<List<Any?>, android.graphics.Bitmap>(24 * 1024 * 1024) {
    override fun sizeOf(key: List<Any?>, value: android.graphics.Bitmap) = value.byteCount
}

/** App icon in the current DotLook style, drawn off the main thread. [id] is a package or a launcher id. [minute] redraws the clock icon. */
@Composable
fun AppIcon(id: String, size: Dp, modifier: Modifier = Modifier, minute: Int = 0) {
    val context = LocalContext.current
    // DotLook itself has several entries: "package#class". All other apps have one icon per package.
    val pkg = if (id.startsWith(context.packageName + "#")) id.split('#').take(2).joinToString("#") else id.substringBefore('#')
    val renderer = remember { context.icons }
    val px = (size.value * LocalResources.current.displayMetrics.density).toInt()
    val style by IconPrefs.STYLE.asState(); val back by IconPrefs.BACK.asState(); val round by IconPrefs.ROUND.asState()
    val overrides by IconPrefs.OVERRIDES.asState(); val use by IconPrefs.USE.asState()
    // Only the clock and calendar icons depend on the time.
    val key = listOf(pkg, px, use, style, back, round, Dot.look.dot, Dots.shape, IconPrefs.overrides(overrides)[pkg], Dot.look.palette, if (renderer.isDynamic(pkg)) minute else 0)
    val bmp by produceState(cache[key], key) {
        if (cache[key] != null) { value = cache[key]; return@produceState }
        value = withContext(Dispatchers.Default) {
            renderer.render(pkg, px) { runCatching { context.packageManager.getApplicationIcon(pkg.substringBefore('#')) }.getOrNull() }.also { cache.put(key, it) }
        }
    }
    Box(modifier.size(size)) { bmp?.let { Image(it.asImageBitmap(), null, Modifier.size(size)) } }
}

/** Whether apps get DotLook icons at all. Shown on the icon page and in the launcher settings. */
@Composable
fun IconUse() = PrefPick(stringResource(Core.string.icon_use), IconPrefs.USE, listOf(
    0 to stringResource(Core.string.icon_use_all), 1 to stringResource(Core.string.icon_use_drawn), 2 to stringResource(Core.string.icon_use_off)))

@Composable
fun IconScreen(onBack: () -> Unit) {
    val apps = rememberApps()
    val store = rememberSettings()
    val overrides by IconPrefs.OVERRIDES.asState()
    val chosen = IconPrefs.overrides(overrides)
    var query by remember { mutableStateOf("") }
    var editing by remember { mutableStateOf<AppEntry?>(null) }
    DotScreen(stringResource(Core.string.icons), onBack) {
        item {
            DotCard {
                apps.take(12).chunked(6).forEach { row ->
                    Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) { row.forEach { AppIcon(it.pkg, 46.dp) } }
                }
            }
        }
        item { IconUse() }
        item { PrefChoice(stringResource(Core.string.icon_style), IconPrefs.STYLE, listOf(
            0 to stringResource(Core.string.icon_line), 1 to stringResource(Core.string.icon_dots), 2 to stringResource(Core.string.icon_bold))) }
        item { PrefChoice(stringResource(Core.string.icon_back), IconPrefs.BACK, listOf(
            0 to stringResource(Core.string.theme_dark), 1 to stringResource(Core.string.theme_light),
            2 to stringResource(Core.string.icon_outline), 3 to stringResource(Core.string.none))) }
        item { PrefSlider(stringResource(Core.string.icon_round), IconPrefs.ROUND, 0.2f..1f) }
        item { SectionTitle(stringResource(Core.string.icon_per_app)) }
        item { DotField(query, { query = it }, stringResource(Core.string.search), glyph = "search") }
        apps.filter { query.isBlank() || it.label.contains(query, true) }.forEach { app ->
            item(key = app.pkg) {
                DotRow(app.label, Modifier.press { editing = app }, if (app.pkg in chosen) stringResource(Core.string.icon_changed) else null) { AppIcon(app.pkg, 40.dp) }
            }
        }
        item { SectionTitle(stringResource(Core.string.icon_other)) }
        item { DotText(stringResource(Core.string.icon_other_how), color = Dot.look.dim) }
    }
    editing?.let { app ->
        IconPicker(app.label, onDismiss = { editing = null }) { glyph ->
            store.update(IconPrefs.OVERRIDES) { text ->
                (text.asSet().filterNot { it.startsWith(app.pkg + ":") } + listOfNotNull(glyph?.let { "${app.pkg}:$it" })).toSet().asPref()
            }
            editing = null
        }
    }
}

/** Lets the owner choose a glyph for one app. Null means automatic. */
@Composable
fun IconPicker(title: String, onDismiss: () -> Unit, onPick: (String?) -> Unit) = DotDialog(onDismiss, title) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        DotChip(stringResource(Core.string.icon_auto), false) { onPick(null) }
        DotChip(stringResource(Core.string.icon_original), false) { onPick(IconPrefs.ORIGINAL) }
    }
    val names = remember { Glyphs.names.toList() }
    LazyVerticalGrid(GridCells.Adaptive(52.dp), Modifier.fillMaxWidth().heightIn(max = 360.dp)) {
        items(names) { name ->
            Column(Modifier.press { onPick(name) }.size(52.dp).semantics { contentDescription = name }, Arrangement.Center, Alignment.CenterHorizontally) { GlyphIcon(name, size = 28.dp) }
        }
    }
}
