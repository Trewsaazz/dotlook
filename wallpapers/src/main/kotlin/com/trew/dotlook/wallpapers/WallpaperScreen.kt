package com.trew.dotlook.wallpapers

import android.app.WallpaperManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.core.graphics.createBitmap
import com.trew.dotlook.core.asState
import com.trew.dotlook.core.rememberSettings
import com.trew.dotlook.design.*
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import com.trew.dotlook.core.R as Core

@EntryPoint
@InstallIn(SingletonComponent::class)
interface WallpaperEntryPoint { fun applier(): WallpaperApplier }

val Context.wallpapers: WallpaperApplier
    get() = EntryPointAccessors.fromApplication(applicationContext, WallpaperEntryPoint::class.java).applier()

private const val HOME = WallpaperManager.FLAG_SYSTEM
private const val LOCK = WallpaperManager.FLAG_LOCK

@Composable
fun WallpaperScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val store = rememberSettings()
    val scope = rememberCoroutineScope()
    val applier = remember { context.wallpapers }
    val resources = LocalResources.current
    val screen = remember(resources) { resources.displayMetrics.let { it.widthPixels.coerceAtMost(it.heightPixels) to it.widthPixels.coerceAtLeast(it.heightPixels) } }
    var pattern by remember { mutableIntStateOf(0) }
    var photo by remember { mutableStateOf<Uri?>(null) }
    var mode by remember { mutableStateOf(DotMode.HALFTONE) }
    var across by remember { mutableFloatStateOf(90f) }
    var contrast by remember { mutableFloatStateOf(1.2f) }
    var invert by remember { mutableStateOf(false) }
    var target by remember { mutableIntStateOf(HOME or LOCK) }
    var asking by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }
    val seed by WallPrefs.SEED.asState()
    val colors by WallPrefs.COLORS.asState(); val grid by WallPrefs.GRID.asState()
    val base = Dot.look.palette; val palette = remember(base, colors) { WallColors.at(colors).of(base) }
    val dot = Dot.look.dot

    fun make(w: Int, h: Int): Bitmap {
        val uri = photo
        return if (uri != null) PhotoDots.convert(PhotoDots.load(context, uri, w, h), mode, across.toInt(), contrast, invert, dot, palette)
        else createBitmap(w, h).also { Pattern.entries[pattern].paint(Canvas(it), w, h, palette, dot, seed, scale = grid) }
    }
    val preview by produceState<Bitmap?>(null, pattern, photo, mode, across, contrast, invert, seed, palette, dot, grid, Dots.shape) {
        value = withContext(Dispatchers.Default) { runCatching { make(540, 540 * screen.second / screen.first) }.getOrNull() }
    }
    val applied = stringResource(Core.string.wall_applied); val failed = stringResource(Core.string.wall_failed)
    fun apply() { scope.launch {
        message = runCatching { applier.apply(withContext(Dispatchers.Default) { make(screen.first, screen.second) }, target) }
            .fold({ applied }, { failed + " " + it.message.orEmpty() })
    } }

    val pick = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { if (it != null) photo = it }
    val export = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("image/png")) { uri ->
        if (uri != null) scope.launch(Dispatchers.IO) { context.contentResolver.openOutputStream(uri)?.use { make(screen.first, screen.second).compress(Bitmap.CompressFormat.PNG, 100, it) } }
    }

    DotScreen(stringResource(Core.string.wallpapers), onBack) {
        item {
            Box(Modifier.fillMaxWidth(), Alignment.Center) {
                Box(Modifier.width(210.dp).aspectRatio(screen.first.toFloat() / screen.second).clip(Dot.look.shape()).border(1.dp, Dot.look.line, Dot.look.shape())) {
                    preview?.let { Image(it.asImageBitmap(), stringResource(Core.string.preview), Modifier.fillMaxWidth(), contentScale = ContentScale.FillWidth) }
                }
            }
        }
        item { PrefPick(stringResource(Core.string.colors), WallPrefs.COLORS, WallColors.entries.map { it.ordinal to stringResource(it.title) }) }
        if (photo == null) {
            item { PrefSlider(stringResource(Core.string.wall_grid), WallPrefs.GRID, 0.6f..1.6f) }
            item { PatternStrip(pattern) { pattern = it } }
            item { TwoRow({ m -> DotButton(stringResource(Core.string.wall_shuffle), m, "dice", primary = false) { store.put(WallPrefs.SEED, seed % 997 + 1) } },
                { m -> DotButton(stringResource(Core.string.wall_photo), m, "photo", primary = false) { pick.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) } }) }
        } else {
            item { DotSegmented(listOf(DotMode.HALFTONE to stringResource(Core.string.wall_halftone), DotMode.MATRIX to stringResource(Core.string.wall_matrix), DotMode.SHADES to stringResource(Core.string.wall_shades)), mode) { mode = it } }
            item { SliderCard(stringResource(Core.string.wall_dots_across), across, 40f..200f, { it.toInt().toString() }) { across = it } }
            item { SliderCard(stringResource(Core.string.wall_contrast), contrast, 0.5f..2.5f, { "${(it * 100).toInt()} %" }) { contrast = it } }
            item { SwitchRow(stringResource(Core.string.wall_invert), invert) { invert = it } }
            item { DotButton(stringResource(Core.string.wall_no_photo), Modifier.fillMaxWidth(), "close", primary = false) { photo = null } }
        }
        item { DotSegmented(listOf(HOME to stringResource(Core.string.wall_home), LOCK to stringResource(Core.string.wall_lock), (HOME or LOCK) to stringResource(Core.string.wall_both)), target) { target = it } }
        item {
            DotButton(stringResource(Core.string.wall_apply), Modifier.fillMaxWidth(), "check") {
                scope.launch {
                    val settled = listOf(HOME, LOCK).filter { target and it != 0 }.all { applier.hasOriginal(it) || applier.isJournaled(it) }
                    if (settled) apply() else asking = true
                }
            }
        }
        message?.let { item { DotText(it, color = Dot.look.dim) } }
        item { DotButton(stringResource(Core.string.wall_save), Modifier.fillMaxWidth(), "download", primary = false) { export.launch("dotlook.png") } }

        item { SectionTitle(stringResource(Core.string.wall_live)) }
        item { LivePart() }
        item { SectionTitle(stringResource(Core.string.wall_schedule)) }
        item { SchedulePart(applier) { make(screen.first, screen.second) } }
    }
    if (asking) OriginalDialog(applier, target, onDismiss = { asking = false }) { asking = false; apply() }
}

@Composable
private fun TwoRow(a: @Composable (Modifier) -> Unit, b: @Composable (Modifier) -> Unit) =
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) { a(Modifier.weight(1f)); b(Modifier.weight(1f)) }

@Composable
private fun PatternStrip(selected: Int, onSelect: (Int) -> Unit) {
    val base = Dot.look.palette; val dot = Dot.look.dot; val colors by WallPrefs.COLORS.asState(); val palette = remember(base, colors) { WallColors.at(colors).of(base) }
    val thumbs by produceState(emptyList<Bitmap>(), palette, dot, Dots.shape) {
        value = withContext(Dispatchers.Default) { Pattern.entries.map { p -> createBitmap(140, 240).also { p.paint(Canvas(it), 140, 240, palette, dot) } } }
    }
    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        thumbs.forEachIndexed { i, b ->
            Column(Modifier.width(84.dp).press { onSelect(i) }.semantics { this.selected = i == selected }, horizontalAlignment = Alignment.CenterHorizontally) {
                Image(b.asImageBitmap(), null, Modifier.fillMaxWidth().clip(Dot.look.shape(0.6f))
                    .border(if (i == selected) 2.dp else 1.dp, if (i == selected) Dot.look.accent else Dot.look.line, Dot.look.shape(0.6f)), contentScale = ContentScale.FillWidth)
                DotText(stringResource(Pattern.entries[i].title), style = Type.small, maxLines = 1)
            }
        }
    }
}

/** Android does not let apps read the wallpaper, so ask for the original before the first change. */
@Composable
fun OriginalDialog(applier: WallpaperApplier, target: Int, onDismiss: () -> Unit, onContinue: () -> Unit) {
    val scope = rememberCoroutineScope()
    var home by remember { mutableStateOf(applier.hasOriginal(HOME)) }
    var lock by remember { mutableStateOf(applier.hasOriginal(LOCK)) }
    val pickHome = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { u -> if (u != null) scope.launch { applier.saveOriginal(u, HOME); home = true } }
    val pickLock = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { u -> if (u != null) scope.launch { applier.saveOriginal(u, LOCK); lock = true } }
    val images = PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
    DotDialog(onDismiss, stringResource(Core.string.wall_original)) {
        DotText(stringResource(Core.string.wall_original_why), color = Dot.look.dim)
        if (target and HOME != 0) DotButton(stringResource(Core.string.wall_original_home), Modifier.fillMaxWidth(), if (home) "check" else "photo", primary = false) { pickHome.launch(images) }
        if (target and LOCK != 0) DotButton(stringResource(Core.string.wall_original_lock), Modifier.fillMaxWidth(), if (lock) "check" else "photo", primary = false) { pickLock.launch(images) }
        val complete = (target and HOME == 0 || home) && (target and LOCK == 0 || lock)
        if (!complete) DotText(stringResource(Core.string.wall_original_skip), style = Type.small, color = Dot.look.dim)
        DotButton(stringResource(if (complete) Core.string.wall_apply else Core.string.wall_continue), Modifier.fillMaxWidth(), onClick = onContinue)
    }
}

@Composable
private fun LivePart() {
    val context = LocalContext.current
    val store = rememberSettings()
    val current by WallPrefs.LIVE_PATTERN.asState()
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        PatternStrip(current) { store.put(WallPrefs.LIVE_PATTERN, it) }
        PrefSwitch(stringResource(Core.string.wall_live_clock), WallPrefs.LIVE_CLOCK, glyph = "clock")
        PrefSwitch(stringResource(Core.string.wall_live_move), WallPrefs.LIVE_MOVE, stringResource(Core.string.wall_live_move_sum), "wave")
        DotText(stringResource(Core.string.wall_live_note), style = Type.small, color = Dot.look.dim)
        DotButton(stringResource(Core.string.wall_live_set), Modifier.fillMaxWidth(), "wallpaper") {
            context.openSafely(Intent(WallpaperManager.ACTION_CHANGE_LIVE_WALLPAPER)
                .putExtra(WallpaperManager.EXTRA_LIVE_WALLPAPER_COMPONENT, ComponentName(context, DotWallpaperService::class.java)))
        }
    }
}

@Composable
private fun SchedulePart(applier: WallpaperApplier, make: () -> Bitmap) {
    val scope = rememberCoroutineScope()
    val store = rememberSettings()
    val mode by WallPrefs.SCHEDULE.asState()
    var day by remember { mutableStateOf(applier.slot("day").exists()) }
    var night by remember { mutableStateOf(applier.slot("night").exists()) }
    fun save(name: String) = scope.launch { applier.saveSlot(name, withContext(Dispatchers.Default) { make() }); if (name == "day") day = true else night = true }
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        DotText(stringResource(Core.string.wall_schedule_how), color = Dot.look.dim)
        TwoRow({ m -> DotButton(stringResource(Core.string.wall_as_day), m, if (day) "check" else "sun", primary = false) { save("day") } },
            { m -> DotButton(stringResource(Core.string.wall_as_night), m, if (night) "check" else "moon", primary = false) { save("night") } })
        DotSegmented(listOf(0 to stringResource(Core.string.off), 1 to stringResource(Core.string.wall_with_theme), 2 to stringResource(Core.string.wall_by_hour)), mode) {
            scope.launch { store.set(WallPrefs.SCHEDULE, it); applier.updateSchedule(); runCatching { applier.checkSchedule() } }
        }
        if (mode == 2) {
            PrefIntSlider(stringResource(Core.string.wall_day_from), WallPrefs.DAY_FROM, 0..23) { "%02d:00".format(it) }
            PrefIntSlider(stringResource(Core.string.wall_night_from), WallPrefs.NIGHT_FROM, 0..23) { "%02d:00".format(it) }
        }
    }
}
