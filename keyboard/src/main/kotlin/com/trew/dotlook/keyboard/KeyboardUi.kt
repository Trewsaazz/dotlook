package com.trew.dotlook.keyboard

import androidx.compose.foundation.border
import androidx.compose.ui.graphics.Brush
import android.content.res.Configuration
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.dp
import com.trew.dotlook.core.asState
import com.trew.dotlook.design.*
import kotlin.math.abs
import kotlin.math.roundToInt
import com.trew.dotlook.core.R as Core

private const val HOLD = 350L

/** The letters offered while a key is held, and the one the finger points at. */
private data class Offer(val list: List<String>, val index: Int = 0)

@Composable
fun KeyboardUi(ime: DotKeyboard) {
    val look = Dot.look
    val es by KeyboardPrefs.SPANISH.asState(); val en by KeyboardPrefs.ENGLISH.asState(); val now by KeyboardPrefs.NOW.asState()
    val numbers by KeyboardPrefs.NUMBERS.asState(); val height by KeyboardPrefs.HEIGHT.asState()
    val flat = LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE
    val spanish = if (es == en) now == "es" else es
    val numberRow = numbers && !flat // landscape has no room for a fifth row
    // The symbol pages have four rows. With a number row they get taller keys, so the keyboard does not jump.
    val rowHeight = (if (flat) 38.dp else height.dp) * if (numberRow && (ime.page == Page.SYMBOLS || ime.page == Page.MORE)) 1.25f else 1f
    var offer by remember { mutableStateOf<Offer?>(null) }
    val rows = remember(ime.page, spanish, numberRow, es, en, ime.corner) { Keys.rows(ime.page, spanish, numberRow, es == en, ime.corner) }

    LaunchedEffect(look) { ime.barIcons(dark = look.background.luminance() > 0.5f) }

    Column(Modifier.fillMaxWidth().background(look.background)
        // Android draws its own hide and switch buttons in the lowest 48 dp.
        .windowInsetsPadding(WindowInsets.navigationBars.union(WindowInsets(bottom = 48.dp))).padding(horizontal = 4.dp, vertical = 4.dp)) {
        Row(Modifier.fillMaxWidth().height(40.dp), verticalAlignment = Alignment.CenterVertically) {
            val shown = offer
            if (shown != null) shown.list.forEachIndexed { i, s -> Box(Modifier.weight(1f, fill = false).widthIn(max = 44.dp).fillMaxSize().clip(RoundedCornerShape(10.dp)).background(if (i == shown.index) look.accent else look.background), Alignment.Center) {
                DotText(s, style = Type.strong, color = if (i == shown.index) onColor(look.accent) else look.text)
            } } else {
                Tool("smile", Core.string.kb_emoji) { ime.press(Act.EMOJI) }
                Tool("back", Core.string.kb_left) { ime.move(-1) }
                Tool("forward", Core.string.kb_right) { ime.move(1) }
                Tool("copy", Core.string.kb_paste) { ime.paste() }
                Tool("keyboard", Core.string.kb_change) { ime.pickKeyboard() }
                Tool("down", Core.string.kb_hide) { ime.requestHideSelf(0) }
            }
        }
        if (ime.page == Page.EMOJI) LazyVerticalGrid(GridCells.Adaptive(44.dp), Modifier.fillMaxWidth().height(rowHeight * 3)) {
            items(Keys.EMOJI) { e -> Box(Modifier.size(44.dp).clickable(role = Role.Button) { ime.type(e) }, Alignment.Center) { DotText(e, style = Type.title) } }
        }
        for (row in rows) Row(Modifier.fillMaxWidth().height(rowHeight), Arrangement.Center) {
            // A short letter row keeps the key width of the full ones.
            val space = if (ime.page == Page.LETTERS) (10f - row.sumOf { it.weight.toDouble() }.toFloat()).coerceAtLeast(0f) / 2 else 0f
            if (space > 0.1f) Spacer(Modifier.weight(space))
            for (key in row) key(key) { KeyView(ime, key, spanish, numberRow, if (flat) 38f else height.toFloat()) { offer = it } }
            if (space > 0.1f) Spacer(Modifier.weight(space))
        }
    }
}

@Composable
private fun RowScope.Tool(glyph: String, name: Int, onClick: () -> Unit) {
    val label = stringResource(name)
    Box(Modifier.weight(1f).fillMaxHeight().press(onClick = onClick).semantics { contentDescription = label }, Alignment.Center) { GlyphIcon(glyph, size = 20.dp, color = Dot.look.dim) }
}

@Composable
private fun RowScope.KeyView(ime: DotKeyboard, key: Key, spanish: Boolean, numbers: Boolean, height: Float, onOffer: (Offer?) -> Unit) {
    val look = Dot.look; val feedback = rememberFeedback()
    val gap by KeyboardPrefs.GAP.asState()
    var pressed by remember { mutableStateOf(false) }
    val upper = ime.shift != Shift.OFF && ime.page == Page.LETTERS
    val label = Keys.shown(key.text, upper)
    val variants = remember(key, upper, numbers) { if (key.act == null) Keys.variants(key.text, upper, numbers) else emptyList() }
    val name = keyName(key, ime, label)
    // The gesture below lives longer than one drawing pass, so it must read the newest letter, not the first one.
    val text by rememberUpdatedState(label); val more by rememberUpdatedState(variants)

    Box(
        // The touch area is the whole cell. The gap around the drawn key belongs to it, so no tap falls between two keys.
        Modifier.weight(key.weight).fillMaxHeight().clearAndSetSemantics {
            contentDescription = name; role = Role.Button
            onClick { if (key.act == null) ime.type(text) else ime.press(key.act); true }
            if (more.isNotEmpty()) customActions = more.map { v -> CustomAccessibilityAction(v) { ime.type(v); true } }
        }.pointerInput(key) {
            val step = 34.dp.toPx(); val cursor = 12.dp.toPx()
            awaitEachGesture {
                val down = awaitFirstDown(); down.consume()
                pressed = true; feedback.play(if (key.act == null || key.act == Act.SPACE) Tick.TAP else Tick.ON)
                if (key.act == Act.DELETE) ime.press(Act.DELETE)
                var held = false; var choice = -1; var moved = 0; var cancelled = false
                try {
                    var until = down.uptimeMillis + HOLD
                    var last = down.uptimeMillis
                    while (true) {
                        // Once held, only the delete key needs a clock: it repeats.
                        val wait = if (!held || key.act == Act.DELETE) (until - last).coerceAtLeast(1) else null
                        val event = if (wait == null) awaitPointerEvent() else withTimeoutOrNull(wait) { awaitPointerEvent() }
                        if (event == null) {
                            last = until
                            if (key.act == Act.DELETE) { ime.press(Act.DELETE); until += 45 }
                            else if (key.act == null && more.isNotEmpty()) { choice = 0; onOffer(Offer(more)); feedback.play(Tick.STEP) }
                            else if (key.act == Act.LANGUAGE) { ime.pickKeyboard(); cancelled = true }
                            held = true
                            continue
                        }
                        val change = event.changes.firstOrNull { it.id == down.id } ?: continue
                        last = change.uptimeMillis; change.consume()
                        if (!change.pressed) break
                        val dx = change.position.x - down.position.x
                        if (choice >= 0) {
                            val i = (dx / step).roundToInt().coerceIn(0, more.lastIndex)
                            if (i != choice) { choice = i; onOffer(Offer(more, i)); feedback.play(Tick.STEP) }
                        }
                        if (key.act == Act.SPACE) {
                            val steps = (dx / cursor).toInt()
                            if (moved != 0 || abs(dx) > cursor * 2) { ime.move(steps - moved); moved = steps; cancelled = true }
                        }
                    }
                    when {
                        cancelled || key.act == Act.DELETE -> Unit
                        key.act != null -> ime.press(key.act)
                        else -> ime.type(more.getOrNull(choice) ?: text)
                    }
                } finally { pressed = false; if (choice >= 0) onOffer(null) }
            }
        }.padding(horizontal = 2.5.dp * gap, vertical = 3.5.dp * gap),
        Alignment.Center,
    ) {
        val strong = key.act == Act.ENTER && KeyboardPrefs.ACCENT.asState().value; val locked = key.act == Act.SHIFT && ime.shift != Shift.OFF
        val back = when { pressed -> look.line; strong -> look.accent; locked -> look.text; key.act != null && key.act != Act.SPACE -> look.raised; else -> look.surface }
        val front = when { pressed -> look.text; strong -> onColor(look.accent); locked -> look.background; else -> look.text }
        val shape = RoundedCornerShape(KeyboardPrefs.ROUND.asState().value.dp); val style by KeyboardPrefs.STYLE.asState()
        val filled = pressed || strong || locked
        val face = when {
            filled || style == 0 -> Modifier.background(back)
            style == 1 -> Modifier.border(1.dp, look.line, shape)
            // Glass keys: light from the top, a bright rim. Plain gradients, because thirty shaders would slow typing down.
            style == 3 -> Modifier.background(Brush.verticalGradient(listOf(back.copy(alpha = 0.95f), back.copy(alpha = 0.45f)))).border(1.dp, Brush.verticalGradient(listOf(look.text.copy(alpha = 0.45f), look.text.copy(alpha = 0.06f))), shape)
            else -> Modifier
        }
        Box(Modifier.fillMaxSize().clip(shape).then(face), Alignment.Center) {
            val glyph = when (key.act) { Act.SHIFT -> "shift"; Act.DELETE -> "backspace"; Act.ENTER -> ime.enter; Act.EMOJI -> "smile"; else -> null }
            // Key size, not the font size setting, decides how large a letter may be.
            val size = with(LocalDensity.current) { (height * if (key.act == null) 0.46f else 0.28f).dp.toSp() }
            val dots by KeyboardPrefs.DOTS.asState() // punctuation is too small to read in dots
            if (glyph != null) GlyphIcon(glyph, size = (height * 0.42f).dp, color = front)
            else DotText(when (key.act) { Act.SYMBOLS -> "?123"; Act.LETTERS -> "ABC"; Act.MORE -> "=\\<"; Act.LANGUAGE -> if (spanish) "ES" else "EN"; Act.SPACE -> if (spanish) "español" else "English"; else -> if (dots) label.replace('0', 'O') else label }, // the zero of this font looks like a diamond
                style = (if (dots && key.act == null && key.text[0].isLetterOrDigit()) Type.title else Type.strong).copy(fontSize = size, lineHeight = size), color = if (key.act == Act.SPACE) look.dim else front, maxLines = 1)
            if (key.act == Act.SHIFT && ime.shift == Shift.LOCK) Box(Modifier.align(Alignment.BottomCenter).padding(bottom = 4.dp).size(12.dp, 2.dp).background(look.accent))
        }
    }
}

@Composable
private fun keyName(key: Key, ime: DotKeyboard, label: String): String = when (key.act) {
    null -> label
    Act.SHIFT -> stringResource(if (ime.shift == Shift.LOCK) Core.string.kb_shift_lock else if (ime.shift == Shift.ONCE) Core.string.kb_shift_on else Core.string.kb_shift)
    Act.DELETE -> stringResource(Core.string.delete)
    Act.LETTERS -> stringResource(Core.string.kb_letters)
    Act.SYMBOLS, Act.MORE -> stringResource(Core.string.kb_symbols)
    Act.EMOJI -> stringResource(Core.string.kb_emoji)
    Act.LANGUAGE -> stringResource(Core.string.kb_language)
    Act.SPACE -> stringResource(Core.string.kb_space)
    Act.ENTER -> stringResource(when (ime.enter) { "search" -> Core.string.search; "send" -> Core.string.kb_send; "check" -> Core.string.kb_done; "forward" -> Core.string.kb_next; else -> Core.string.kb_enter })
}
