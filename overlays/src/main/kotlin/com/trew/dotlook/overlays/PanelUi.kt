package com.trew.dotlook.overlays

import android.content.Intent
import android.media.AudioManager
import android.provider.Settings
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import com.trew.dotlook.core.Act
import com.trew.dotlook.core.MediaHub
import com.trew.dotlook.core.Permission
import com.trew.dotlook.core.asState
import com.trew.dotlook.core.cap
import com.trew.dotlook.core.day
import com.trew.dotlook.core.rememberSettings
import com.trew.dotlook.core.timeFormat
import com.trew.dotlook.design.*
import com.trew.dotlook.revert.controls
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.pow
import com.trew.dotlook.core.R as Core

@Composable
fun PanelScreen(panel: Panel) {
    val look = Dot.look
    val context = LocalContext.current
    val progress = panel.progress.value
    var editing by remember { mutableStateOf(false) }
    // Pushing up at the end of the list closes the panel.
    val push = remember {
        object : NestedScrollConnection {
            var way = 0f
            override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
                if (source == NestedScrollSource.UserInput && available.y < 0) { way -= available.y; if (way > 160) { way = 0f; panel.close() } } else way = 0f
                return Offset.Zero
            }
        }
    }
    Box(Modifier.fillMaxSize().background(look.background.copy(alpha = progress * (look.glass?.veil ?: (0.72f + 0.26f * look.opacity)))).quietClick { panel.close() }) {
        Column(
            Modifier.fillMaxSize().graphicsLayer { translationY = (progress - 1) * size.height * 0.25f; alpha = (progress * 1.6f - 0.4f).coerceIn(0f, 1f) }
                .safeDrawingPadding().padding(horizontal = 14.dp),
        ) {
            Header(panel, editing) { editing = !editing }
            val wide = LocalConfiguration.current.run { screenWidthDp > screenHeightDp }
            val history by OverlayPrefs.PANEL_HISTORY.asState(); val sliders by OverlayPrefs.PANEL_SLIDERS.asState(); val media by OverlayPrefs.PANEL_MEDIA.asState()
            if (wide) Row(Modifier.weight(1f), Arrangement.spacedBy(14.dp)) {
                LazyColumn(Modifier.weight(1f).nestedScroll(push), verticalArrangement = Arrangement.spacedBy(10.dp)) { item { TileGrid(panel, editing) }; if (sliders) item { Sliders() }; if (media) item { MediaCard() } }
                LazyColumn(Modifier.weight(1f).nestedScroll(push), verticalArrangement = Arrangement.spacedBy(8.dp)) { notices(panel, history) }
            } else LazyColumn(Modifier.weight(1f).nestedScroll(push), verticalArrangement = Arrangement.spacedBy(10.dp), contentPadding = PaddingValues(bottom = 24.dp)) {
                item(key = "tiles") { TileGrid(panel, editing) }
                if (sliders) item(key = "sliders") { Sliders() }
                if (media) item(key = "media") { MediaCard() }
                notices(panel, history)
            }
            // Large, always visible way to the original panel and out of ours.
            Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), Arrangement.spacedBy(8.dp)) {
                DotButton(stringResource(Core.string.samsung_panel), Modifier.weight(1f), "settings", primary = false) { panel.act(Act.SYSTEM_PANEL) }
                DotIconButton("up", stringResource(Core.string.close), size = 52.dp) { panel.close() }
            }
        }
    }
    LaunchedEffect(Unit) { com.trew.dotlook.core.Torch.watch(context) }
}

@Composable
private fun Header(panel: Panel, editing: Boolean, edit: () -> Unit) {
    val context = LocalContext.current
    val now by rememberNow()
    Row(Modifier.fillMaxWidth().padding(vertical = 12.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            val clock by OverlayPrefs.PANEL_CLOCK.asState()
            if (clock != 2) { MatrixText(now.format(context.timeFormat()), if (clock == 1) 46.dp else 30.dp); Spacer(Modifier.height(6.dp)) }
            DotText(now.format(day("EEEEdMMMM")).cap(), style = Type.small, color = Dot.look.dim)
        }
        DotIconButton(if (editing) "check" else "edit", stringResource(if (editing) Core.string.done else Core.string.edit), active = editing, size = 44.dp, onClick = edit)
        DotIconButton("settings", stringResource(Core.string.settings), size = 44.dp) { panel.leave { context.openSafely(Intent(Settings.ACTION_SETTINGS)) } }
        DotIconButton("power", stringResource(Core.string.f_power), size = 44.dp) { panel.act(Act.POWER) }
    }
}

@Composable
private fun TileGrid(panel: Panel, editing: Boolean) {
    val context = LocalContext.current
    val store = rememberSettings()
    val scope = rememberCoroutineScope()
    val text by OverlayPrefs.TILES.asState()
    val columns by OverlayPrefs.PANEL_COLUMNS.asState()
    val tiles = remember(text) { TileLayout.parse(text) }
    var again by remember { mutableIntStateOf(0) }
    val states by produceState(emptyMap<Tile, TileState>(), tiles, again) {
        while (true) { value = withContext(Dispatchers.IO) { tiles.associate { it.tile to it.tile.state(context) } }; delay(1_500) }
    }
    val places = remember { HashMap<Tile, Rect>() }
    var dragged by remember { mutableStateOf<Tile?>(null) }
    val current by rememberUpdatedState(tiles)
    fun save(list: List<Placed>) = store.put(OverlayPrefs.TILES, TileLayout.text(list))

    val gap = OverlayPrefs.TILE_GAP.asState().value.dp
    BoxWithConstraints { val unit = (maxWidth - gap * (columns - 1)) / columns
    Column(verticalArrangement = Arrangement.spacedBy(gap)) {
        TileLayout.rows(tiles, columns).forEach { row ->
            Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(gap)) {
                row.forEach { p -> key(p.tile) {
                    val m = Modifier.width(unit * p.span + gap * (p.span - 1)).onGloballyPositioned { places[p.tile] = it.boundsInWindow() }.alpha(if (dragged == p.tile) 0.4f else 1f)
                    if (editing) EditTile(p, columns, m.pointerInput(p.tile) {
                        // Hold and drag over another tile to swap places.
                        detectDragGesturesAfterLongPress(onDragStart = { dragged = p.tile }, onDragEnd = { dragged = null }, onDragCancel = { dragged = null }) { change, _ ->
                            change.consume()
                            val at = (places[p.tile] ?: return@detectDragGesturesAfterLongPress).topLeft + change.position
                            val over = places.entries.find { (t, r) -> t != p.tile && at in r && current.any { it.tile == t } }?.key
                            if (over != null) save(TileLayout.move(current, p.tile, over))
                        }
                    }, onSize = { save(tiles.map { if (it.tile == p.tile) it.copy(span = if (it.span == 1) 2 else 1) else it }) }, onRemove = { save(tiles - p) },
                        onMove = { step -> tiles.getOrNull(tiles.indexOf(p) + step)?.let { save(TileLayout.move(tiles, p.tile, it.tile)) } })
                    else TileButton(p, states[p.tile] ?: TileState(), m, onLong = { p.tile.details()?.let { i -> panel.leave { context.openSafely(i) } } }) {
                        scope.launch {
                            when (val next = runCatching { p.tile.tap(context) }.getOrNull()) { is Act -> panel.act(next); is Intent -> panel.leave { context.openSafely(next) } }
                            again++
                        }
                    }
                } }
            }
        }
        if (editing) {
            DotText(stringResource(Core.string.tiles_how), style = Type.small, color = Dot.look.dim)
            Tile.entries.filter { t -> tiles.none { it.tile == t } }.chunked(4).forEach { row -> Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp)) {
                row.forEach { t -> val name = stringResource(t.title); Column(Modifier.weight(1f).press { save(tiles + Placed(t, 1)) }.semantics { contentDescription = name }.sheet(scale = 0.8f).padding(8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    GlyphIcon(t.glyph, size = 20.dp, color = Dot.look.dim); Spacer(Modifier.height(4.dp)); DotText(name, style = Type.small, color = Dot.look.dim, maxLines = 1) } }
                repeat(4 - row.size) { Spacer(Modifier.weight(1f)) }
            } }
        }
    } }
}

@Composable
private fun TileButton(p: Placed, s: TileState, modifier: Modifier, onLong: () -> Unit, onClick: () -> Unit) {
    val look = Dot.look
    val accent by OverlayPrefs.TILE_ACCENT.asState(); val shape by OverlayPrefs.TILE_SHAPE.asState(); val height by OverlayPrefs.TILE_HEIGHT.asState()
    val names by OverlayPrefs.TILE_NAMES.asState(); val dots by OverlayPrefs.TILE_DOTS.asState()
    val lit = if (accent) look.accent else look.text
    val back by animateColorAsState(if (s.on) lit else look.surface, look.move(160), label = "tile")
    val front = if (!s.on) look.text else if (accent) onColor(lit) else look.background
    val outer = if (shape == 1) CircleShape else look.shape(if (shape == 2) 0.15f else 1f)
    val name = stringResource(p.tile.title)
    Row(modifier.height(height.dp * LocalDensity.current.fontScale.coerceIn(1f, 1.5f)).press(onLongClick = onLong, longLabel = stringResource(Core.string.settings), onClick = onClick).semantics(mergeDescendants = true) { contentDescription = name; stateDescription = s.detail }
        .then(if (s.on) Modifier.clip(outer).background(back) else Modifier.sheet(back, if (shape == 2) 0.15f else 1f, shape == 1)).padding(horizontal = if (p.span > 1) 16.dp else 4.dp), Arrangement.spacedBy(12.dp, if (p.span > 1) Alignment.Start else Alignment.CenterHorizontally), Alignment.CenterVertically) {
        if (p.span == 1 && names) Column(horizontalAlignment = Alignment.CenterHorizontally) {
            GlyphIcon(s.glyph ?: p.tile.glyph, size = 22.dp, color = front, dots = dots)
            DotText(name, Modifier.padding(top = 3.dp), Type.small.copy(fontSize = Type.small.fontSize * 0.8f, lineHeight = Type.small.fontSize), front, 1)
        } else GlyphIcon(s.glyph ?: p.tile.glyph, size = 24.dp, color = front, dots = dots)
        if (p.span > 1) Column {
            DotText(name, style = Type.strong.copy(fontSize = Type.small.fontSize * 1.1f), color = front, maxLines = 1)
            if (s.detail.isNotEmpty()) DotText(s.detail, style = Type.small, color = if (s.on) front.copy(alpha = 0.7f) else look.dim, maxLines = 1)
        }
    }
}

@Composable
private fun EditTile(p: Placed, columns: Int, modifier: Modifier, onSize: () -> Unit, onRemove: () -> Unit, onMove: (Int) -> Unit) {
    val name = stringResource(p.tile.title)
    Column(modifier.clip(Dot.look.shape(0.8f)).background(Dot.look.raised).padding(6.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        GlyphIcon(p.tile.glyph, Modifier.padding(6.dp), 20.dp)
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            if (columns > 1) DotIconButton("resize", stringResource(Core.string.resize) + " " + name, size = 32.dp, onClick = onSize)
            DotIconButton("close", stringResource(Core.string.remove) + " " + name, size = 32.dp, onClick = onRemove)
        }
        if (p.span > 1) Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            DotIconButton("back", stringResource(Core.string.previous) + " " + name, size = 32.dp) { onMove(-1) }
            DotIconButton("forward", stringResource(Core.string.next) + " " + name, size = 32.dp) { onMove(1) }
        }
    }
}

/** Sends slider steps one after another and skips the ones that are already out of date. */
@Composable
fun <T> rememberSink(write: suspend (T) -> Unit): (T) -> Unit {
    val channel = remember { Channel<T>(Channel.CONFLATED) }
    val latest by rememberUpdatedState(write)
    LaunchedEffect(Unit) { for (v in channel) runCatching { latest(v) } }
    return remember { { v -> channel.trySend(v) } }
}

@Composable
private fun Sliders() {
    val context = LocalContext.current
    val audio = remember { context.getSystemService(AudioManager::class.java) }
    val canWrite = Permission.MODIFY_SETTINGS.granted(context)
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        // The eye sees brightness on a curve, so the slider follows one too.
        var light by remember { mutableFloatStateOf((Settings.System.getInt(context.contentResolver, Settings.System.SCREEN_BRIGHTNESS, 128) / 255f).pow(1 / 2.2f)) }
        val setLight = rememberSink<Float> { context.controls.brightness((it.pow(2.2f) * 254).toInt() + 1) }
        if (canWrite) SliderLine("sun", stringResource(Core.string.brightness), light) { light = it; setLight(it) }
        else NavRow(stringResource(Core.string.brightness), stringResource(Core.string.p_write), "sun") { Permission.MODIFY_SETTINGS.intent(context)?.let(context::openSafely) }
        val max = audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
        var level by remember { mutableFloatStateOf(audio.getStreamVolume(AudioManager.STREAM_MUSIC) / max.toFloat()) }
        val setLevel = rememberSink<Float> { context.controls.volume(AudioManager.STREAM_MUSIC, Math.round(it * max)) }
        SliderLine(if (level == 0f) "mute" else "volume", stringResource(Core.string.media_volume), level) { level = it; setLevel(it) }
    }
}

@Composable
private fun SliderLine(glyph: String, label: String, value: Float, onChange: (Float) -> Unit) =
    Row(Modifier.fillMaxWidth().sheet().padding(horizontal = 16.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        GlyphIcon(glyph, size = 20.dp); Spacer(Modifier.width(12.dp))
        DotSlider(value, onChange, Modifier.weight(1f), label = label)
    }

@Composable
fun MediaCard() {
    val context = LocalContext.current
    val media by NoticeHub.media.collectAsState()
    val m = media ?: return
    if (m.title.isBlank()) return
    DotCard(padding = 14) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                DotText(m.title, style = Type.strong, maxLines = 1)
                DotText(m.artist, style = Type.small, color = Dot.look.dim, maxLines = 1)
            }
            DotIconButton("previous", stringResource(Core.string.previous), size = 44.dp) { MediaHub.send(context, "previous") }
            DotIconButton(if (m.playing) "pause" else "play", stringResource(Core.string.play_pause), active = true, size = 44.dp) { MediaHub.send(context, "play") }
            DotIconButton("next", stringResource(Core.string.next), size = 44.dp) { MediaHub.send(context, "next") }
        }
    }
}
