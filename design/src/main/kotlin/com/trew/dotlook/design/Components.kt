package com.trew.dotlook.design

import androidx.compose.ui.semantics.selected
import android.graphics.Paint
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.horizontalDrag
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.foundation.layout.aspectRatio
import com.trew.dotlook.core.R
import java.time.ZoneId
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.trew.dotlook.core.Pref
import com.trew.dotlook.core.asState
import com.trew.dotlook.core.rememberSettings
import kotlin.math.roundToInt
import com.trew.dotlook.core.R as Core

// ---------- text and drawing ----------

@Composable
fun DotText(
    text: String,
    modifier: Modifier = Modifier,
    style: TextStyle = Type.body,
    color: Color = Dot.look.text,
    maxLines: Int = Int.MAX_VALUE,
    align: TextAlign = TextAlign.Unspecified,
) = BasicText(text, modifier, style.copy(color = color, textAlign = align), maxLines = maxLines, overflow = TextOverflow.Ellipsis)

/** Text on the adjustable dot grid, for clocks and numbers. [height] is the height of the letters. */
@Composable
fun MatrixText(
    text: String,
    height: Dp,
    modifier: Modifier = Modifier,
    color: Color = Dot.look.text,
    showOff: Boolean = Dot.look.ghost,
    label: String = text,
) {
    val look = Dot.look
    val on = remember(color) { Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = color.toArgb() } }
    val off = remember(look, showOff) { if (showOff) Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = look.raised.toArgb() } else null }
    Canvas(modifier.size(height * DotFont.width(text) / DotFont.HEIGHT, height).clearAndSetSemantics { contentDescription = label }) {
        drawIntoCanvas { DotFont.draw(it.nativeCanvas, text, 0f, 0f, size.height / DotFont.HEIGHT, look.dot, on, off) }
    }
}

@Composable
fun GlyphIcon(name: String, modifier: Modifier = Modifier, size: Dp = 24.dp, color: Color = Dot.look.text, dots: Boolean = false) {
    val look = Dot.look
    val paint = remember(color) { Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = color.toArgb() } }
    Canvas(modifier.size(size)) {
        drawIntoCanvas {
            if (dots) Glyphs.drawDots(it.nativeCanvas, name, 0f, 0f, this.size.width, paint, look.dot)
            else Glyphs.draw(it.nativeCanvas, name, 0f, 0f, this.size.width, color.toArgb())
        }
    }
}

/** Click handling with a small press-in movement instead of a ripple, plus sound and touch feedback. */
fun Modifier.press(
    enabled: Boolean = true,
    role: Role? = Role.Button,
    onLongClick: (() -> Unit)? = null,
    longLabel: String? = null,
    onClick: () -> Unit,
): Modifier = composed {
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val scale by animateFloatAsState(if (pressed) 0.96f else 1f, Dot.look.move(90), label = "press")
    val feedback = rememberFeedback()
    scale(scale).combinedClickable(
        source, indication = null, enabled = enabled, role = role,
        onLongClickLabel = longLabel, onLongClick = onLongClick?.let { { feedback.play(Tick.HEAVY); it() } },
    ) { feedback.play(Tick.TAP); onClick() }
}

// ---------- containers ----------

@Composable
fun DotCard(modifier: Modifier = Modifier, color: Color = Dot.look.surface, padding: Int = 18, content: @Composable ColumnScope.() -> Unit) {
    Column(modifier.fillMaxWidth().sheet(color).padding(Dot.look.space(padding)),
        verticalArrangement = Arrangement.spacedBy(6.dp), content = content)
}

/** Standard screen: a back button, a dot-type title and a scrolling list, kept clear of bars and cutouts. */
@Composable
fun DotScreen(
    title: String,
    onBack: (() -> Unit)? = null,
    actions: @Composable RowScope.() -> Unit = {},
    footer: (@Composable () -> Unit)? = null,
    content: LazyListScope.() -> Unit,
) {
    val look = Dot.look
    val insets = WindowInsets.safeDrawing.asPaddingValues()
    val dir = LocalLayoutDirection.current
    Column(Modifier.fillMaxSize().backdrop(), horizontalAlignment = Alignment.CenterHorizontally) {
        LazyColumn(
            Modifier.weight(1f).widthIn(max = 720.dp).fillMaxWidth(),
            contentPadding = PaddingValues(
                start = insets.calculateStartPadding(dir) + look.space(18), end = insets.calculateEndPadding(dir) + look.space(18),
                top = insets.calculateTopPadding() + look.space(8),
                bottom = if (footer == null) insets.calculateBottomPadding() + look.space(28) else look.space(16),
            ),
            verticalArrangement = Arrangement.spacedBy(look.space(12)),
        ) {
            item(key = "title") {
                Row(Modifier.fillMaxWidth().padding(vertical = look.space(8)), verticalAlignment = Alignment.CenterVertically) {
                    if (onBack != null) {
                        DotIconButton("back", stringResource(Core.string.back), onClick = onBack)
                        Spacer(Modifier.width(look.space(12)))
                    }
                    DotText(title, Modifier.weight(1f).semantics { heading() }, if (onBack == null) Type.display else Type.title)
                    actions()
                }
            }
            content()
        }
        if (footer != null) Box(
            Modifier.widthIn(max = 720.dp).fillMaxWidth()
                .padding(horizontal = look.space(18)).padding(top = look.space(8), bottom = insets.calculateBottomPadding() + look.space(12)),
        ) { footer() }
    }
}

@Composable
fun DotDialog(onDismiss: () -> Unit, title: String? = null, content: @Composable ColumnScope.() -> Unit) {
    val look = Dot.look
    Dialog(onDismiss) {
        val window = (androidx.compose.ui.platform.LocalView.current.parent as? androidx.compose.ui.window.DialogWindowProvider)?.window
        val blur = look.glass?.takeIf { it.blurs && !it.solid }?.blur ?: 0
        androidx.compose.runtime.LaunchedEffect(window, blur) {
            if (window != null && blur > 0) { window.addFlags(android.view.WindowManager.LayoutParams.FLAG_BLUR_BEHIND); window.attributes = window.attributes.also { it.blurBehindRadius = blur } }
        }
        Column(
            Modifier.widthIn(max = 480.dp).fillMaxWidth().sheet(outline = true).verticalScroll(rememberScrollState()).padding(look.space(22)),
            verticalArrangement = Arrangement.spacedBy(look.space(14)),
        ) {
            if (title != null) DotText(title, Modifier.semantics { heading() }, Type.title)
            content()
        }
    }
}

@Composable
fun ConfirmDialog(title: String, text: String, confirm: String, danger: Boolean = false, onDismiss: () -> Unit, onConfirm: () -> Unit) {
    DotDialog(onDismiss, title) {
        DotText(text, color = Dot.look.dim)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            DotButton(stringResource(Core.string.cancel), Modifier.weight(1f), primary = false, onClick = onDismiss)
            DotButton(confirm, Modifier.weight(1f), danger = danger) { onDismiss(); onConfirm() }
        }
    }
}

// ---------- controls ----------

@Composable
fun DotButton(
    text: String,
    modifier: Modifier = Modifier,
    glyph: String? = null,
    primary: Boolean = true,
    danger: Boolean = false,
    enabled: Boolean = true,
    onClick: () -> Unit,
) {
    val look = Dot.look
    val back = when { !enabled -> look.raised; danger -> look.accent; primary -> look.text; else -> Color.Transparent }
    val front = when { !enabled -> look.dim; danger -> onColor(look.accent); primary -> look.background; else -> look.text }
    Row(
        modifier.press(enabled, onClick = onClick).clip(CircleShape).background(back)
            .then(if (primary || danger || !enabled) Modifier else Modifier.border(1.dp, look.line, CircleShape))
            .heightIn(min = 48.dp).padding(horizontal = 20.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically,
    ) {
        if (glyph != null) { GlyphIcon(glyph, size = 20.dp, color = front); Spacer(Modifier.width(10.dp)) }
        DotText(text, style = Type.strong, color = front, align = TextAlign.Center)
    }
}

/** Black or white, whichever is readable on [back]. */
fun onColor(back: Color): Color {
    val light = 0.299f * back.red + 0.587f * back.green + 0.114f * back.blue
    return if (light > 0.55f) Color.Black else Color.White
}

@Composable
fun DotIconButton(glyph: String, label: String, modifier: Modifier = Modifier, active: Boolean = false, size: Dp = 48.dp, onLongClick: (() -> Unit)? = null, onClick: () -> Unit) {
    val look = Dot.look
    val back by animateColorAsState(if (active) look.text else look.raised, look.move(), label = "back")
    Box(
        modifier.press(onLongClick = onLongClick, onClick = onClick).size(size).clip(CircleShape).background(back)
            .semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) { GlyphIcon(glyph, size = size * 0.46f, color = if (active) look.background else look.text) }
}

@Composable
fun DotSwitch(checked: Boolean, modifier: Modifier = Modifier) {
    val look = Dot.look
    val x by animateDpAsState(if (checked) 25.dp else 3.dp, look.move(160), label = "knob")
    val track by animateColorAsState(if (checked) look.text else look.raised, look.move(160), label = "track")
    Box(modifier.size(52.dp, 30.dp).clip(CircleShape).background(track).border(1.dp, if (checked) look.text else look.dim, CircleShape)) {
        Box(Modifier.offset { IntOffset(x.roundToPx(), 3.dp.roundToPx()) }.size(24.dp).clip(CircleShape).background(if (checked) look.background else look.dim), Alignment.Center) {
            if (checked) Box(Modifier.size(7.dp).clip(CircleShape).background(look.accent))
        }
    }
}

/** A row of dots that fills up to the value. Drag or tap to change it. */
@Composable
fun DotSlider(
    value: Float,
    onChange: (Float) -> Unit,
    modifier: Modifier = Modifier,
    range: ClosedFloatingPointRange<Float> = 0f..1f,
    label: String = "",
    dots: Int = 25,
    height: Dp = 40.dp,
    onDone: () -> Unit = {},
) {
    val look = Dot.look
    val feedback = rememberFeedback()
    val change by rememberUpdatedState(onChange)
    val done by rememberUpdatedState(onDone)
    val span = range.endInclusive - range.start
    val part = ((value - range.start) / span).coerceIn(0f, 1f)
    var last by remember { mutableIntStateOf((part * (dots - 1)).roundToInt()) }
    Canvas(
        modifier.fillMaxWidth().height(height)
            .semantics {
                contentDescription = label
                stateDescription = "${(part * 100).roundToInt()} %"
                progressBarRangeInfo = ProgressBarRangeInfo(value, range)
                setProgress { change(it.coerceIn(range)); done(); true }
            }
            .pointerInput(range) {
                fun at(x: Float) {
                    val p = (x / size.width).coerceIn(0f, 1f)
                    val step = (p * (dots - 1)).roundToInt()
                    if (step != last) { last = step; feedback.play(Tick.STEP) }
                    change(range.start + p * span)
                }
                awaitEachGesture {
                    val down = awaitFirstDown()
                    at(down.position.x)
                    horizontalDrag(down.id) { at(it.position.x); it.consume() }
                    done()
                }
            },
    ) {
        val gap = size.width / dots
        val lit = part * (dots - 1)
        for (i in 0 until dots) {
            val on = i <= lit + 0.01f
            val head = i == lit.roundToInt()
            dot(
                color = if (head) look.accent else if (on) look.text else look.line,
                r = if (head) gap * 0.48f.coerceAtMost(size.height / gap / 2) else gap * 0.42f * look.dot,
                center = Offset(gap * (i + 0.5f), size.height / 2),
            )
        }
    }
}

@Composable
fun <T> DotSegmented(options: List<Pair<T, String>>, selected: T, modifier: Modifier = Modifier, onSelect: (T) -> Unit) {
    val look = Dot.look
    val feedback = rememberFeedback()
    // With large text the words no longer fit side by side, so they go below each other.
    val tall = options.size > 2 && LocalDensity.current.fontScale > 1.3f
    @Composable fun Options(each: Modifier) {
        for ((value, text) in options) {
            val on = value == selected
            val back by animateColorAsState(if (on) look.text else Color.Transparent, look.move(140), label = "seg")
            Box(
                each.clip(CircleShape).background(back)
                    .selectable(on, role = Role.RadioButton) { feedback.play(Tick.TAP); onSelect(value) }
                    .heightIn(min = 40.dp).padding(horizontal = 6.dp, vertical = 8.dp),
                Alignment.Center,
            ) { DotText(text, style = Type.small.copy(fontSize = 14.sp), color = if (on) look.background else look.text, maxLines = 2, align = TextAlign.Center) }
        }
    }
    val box = modifier.fillMaxWidth().clip(if (tall) look.shape() else CircleShape).background(look.raised).padding(4.dp)
    if (tall) Column(box, Arrangement.spacedBy(2.dp)) { Options(Modifier.fillMaxWidth()) }
    else Row(box, Arrangement.spacedBy(2.dp)) { Options(Modifier.weight(1f)) }
}

@Composable
fun DotChip(text: String, on: Boolean, modifier: Modifier = Modifier, glyph: String? = null, onClick: () -> Unit) {
    val look = Dot.look
    Row(
        modifier.press(onClick = onClick, role = Role.Checkbox).semantics { stateDescription = if (on) "✓" else "" }
            .clip(CircleShape).background(if (on) look.text else look.raised).heightIn(min = 40.dp).padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val front = if (on) look.background else look.text
        if (glyph != null) { GlyphIcon(glyph, size = 18.dp, color = front); Spacer(Modifier.width(8.dp)) }
        DotText(text, style = Type.small.copy(fontSize = 14.sp), color = front, maxLines = 1)
    }
}

@Composable
fun DotField(
    value: String,
    onChange: (String) -> Unit,
    hint: String,
    modifier: Modifier = Modifier,
    glyph: String? = null,
    singleLine: Boolean = true,
    keyboard: KeyboardOptions = KeyboardOptions.Default,
    actions: KeyboardActions = KeyboardActions.Default,
    trailing: @Composable () -> Unit = {},
) {
    val look = Dot.look
    // Keeps the cursor through rotation and theme changes. Text set from outside puts it at the end.
    var field by rememberSaveable(stateSaver = TextFieldValue.Saver) { mutableStateOf(TextFieldValue(value, TextRange(value.length))) }
    BasicTextField(
        if (field.text == value) field else TextFieldValue(value, TextRange(value.length)), { field = it; if (it.text != value) onChange(it.text) }, modifier.fillMaxWidth(), textStyle = Type.body.copy(color = look.text), singleLine = singleLine,
        cursorBrush = SolidColor(look.accent), keyboardOptions = keyboard, keyboardActions = actions,
        decorationBox = { field ->
            Row(
                Modifier.clip(look.shape()).background(look.raised).heightIn(min = 52.dp).padding(horizontal = 18.dp, vertical = 12.dp),
                verticalAlignment = if (singleLine) Alignment.CenterVertically else Alignment.Top,
            ) {
                if (glyph != null) { GlyphIcon(glyph, size = 20.dp, color = look.dim); Spacer(Modifier.width(12.dp)) }
                Box(Modifier.weight(1f)) {
                    if (value.isEmpty()) DotText(hint, color = look.dim, maxLines = 1)
                    field()
                }
                trailing()
            }
        },
    )
}

// ---------- meters ----------

@Composable
fun DotMeter(part: Float, modifier: Modifier = Modifier, dots: Int = 20, color: Color = Dot.look.text) {
    val look = Dot.look
    Canvas(modifier.fillMaxWidth().height(10.dp)) {
        val gap = size.width / dots
        for (i in 0 until dots) dot(
            if (i < part * dots) color else look.line, minOf(gap, size.height) / 2 * look.dot, Offset(gap * (i + 0.5f), size.height / 2),
        )
    }
}

/** Dots on a circle, filled clockwise from the top. */
@Composable
fun DotRing(part: Float, modifier: Modifier = Modifier, dots: Int = 48, color: Color = Dot.look.text, content: @Composable BoxScope.() -> Unit = {}) {
    val look = Dot.look
    Box(modifier, Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val r = size.minDimension / 2 * 0.94f
            val dot = (Math.PI * r / dots).toFloat() * 0.8f * look.dot
            for (i in 0 until dots) {
                val a = Math.toRadians(i * 360.0 / dots - 90)
                dot(if (i < part * dots) color else look.line, dot, center + Offset((r * Math.cos(a)).toFloat(), (r * Math.sin(a)).toFloat()))
            }
        }
        content()
    }
}

// ---------- setting rows ----------

@Composable
fun DotRow(
    title: String,
    modifier: Modifier = Modifier,
    summary: String? = null,
    glyph: String? = null,
    trailing: @Composable () -> Unit = {},
) {
    val look = Dot.look
    Row(
        modifier.fillMaxWidth().sheet().heightIn(min = 64.dp)
            .padding(horizontal = look.space(18), vertical = look.space(13)),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (glyph != null) { GlyphIcon(glyph); Spacer(Modifier.width(look.space(16))) }
        Column(Modifier.weight(1f)) {
            DotText(title, style = Type.strong)
            if (!summary.isNullOrBlank()) DotText(summary, style = Type.small, color = look.dim)
        }
        Spacer(Modifier.width(12.dp))
        trailing()
    }
}

@Composable
fun NavRow(title: String, summary: String? = null, glyph: String? = null, badge: Boolean = false, onClick: () -> Unit) =
    DotRow(title, Modifier.press(onClick = onClick), summary, glyph) {
        if (badge) Box(Modifier.padding(end = 10.dp).size(9.dp).clip(CircleShape).background(Dot.look.accent))
        GlyphIcon("forward", size = 18.dp, color = Dot.look.dim)
    }

@Composable
fun SwitchRow(title: String, checked: Boolean, summary: String? = null, glyph: String? = null, enabled: Boolean = true, onChange: (Boolean) -> Unit) {
    val feedback = rememberFeedback()
    DotRow(title, Modifier.toggleable(checked, enabled, Role.Switch) { feedback.play(if (it) Tick.ON else Tick.OFF); onChange(it) }, summary, glyph) {
        DotSwitch(checked)
    }
}

/** A switch bound directly to a setting. */
@Composable
fun PrefSwitch(title: String, pref: Pref<Boolean>, summary: String? = null, glyph: String? = null) {
    val store = rememberSettings()
    val value by pref.asState()
    SwitchRow(title, value, summary, glyph) { store.put(pref, it) }
}

@Composable
fun <T : Any> PrefChoice(title: String, pref: Pref<T>, options: List<Pair<T, String>>) {
    val store = rememberSettings()
    val value by pref.asState()
    DotCard {
        DotText(title, style = Type.strong)
        Spacer(Modifier.height(10.dp))
        DotSegmented(options, value) { store.put(pref, it) }
    }
}

/** Like [PrefChoice], for more options than fit side by side. */
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
fun <T : Any> PrefPick(title: String, pref: Pref<T>, options: List<Pair<T, String>>) {
    val store = rememberSettings()
    val value by pref.asState()
    DotCard {
        DotText(title, style = Type.strong)
        androidx.compose.foundation.layout.FlowRow(Modifier.padding(top = 6.dp), Arrangement.spacedBy(8.dp), Arrangement.spacedBy(8.dp)) {
            for ((v, text) in options) DotChip(text, v == value) { store.put(pref, v) }
        }
    }
}

/** Every colour of the hue circle in one strip. Tap or drag to choose. [strong] goes from pale to full. */
@Composable
fun HueCard(title: String, color: Int, onChange: (Int) -> Unit) {
    val now = remember(color) { FloatArray(3).also { android.graphics.Color.colorToHSV(color, it) } }
    var hue by remember { androidx.compose.runtime.mutableFloatStateOf(now[0]) }
    var strong by remember { androidx.compose.runtime.mutableFloatStateOf(((now[1] - 0.25f) / 0.7f).coerceIn(0f, 1f)) }
    val change by rememberUpdatedState(onChange)
    val strips = remember(hue) { listOf(List(36) { Color(Look.hue(it * 10f, 1f)) }, List(24) { Color(Look.hue(hue, it / 23f)) }) }
    DotCard {
        DotText(title, style = Type.strong)
        strips.forEachIndexed { row, colors ->
            val part = if (row == 0) hue / 360f else strong
            val label = title + " " + stringResource(if (row == 0) Core.string.hue else Core.string.strength)
            fun set(p: Float) { if (row == 0) hue = p * 359f else strong = p; change(Look.hue(hue, strong)) }
            val latest by rememberUpdatedState(::set)
            Canvas(Modifier.fillMaxWidth().height(40.dp).semantics {
                contentDescription = label; stateDescription = "${(part * 100).roundToInt()} %"; progressBarRangeInfo = ProgressBarRangeInfo(part, 0f..1f); setProgress { latest(it.coerceIn(0f, 1f)); true }
            }.pointerInput(row) {
                fun at(x: Float) = latest((x / size.width).coerceIn(0f, 1f))
                awaitEachGesture { val down = awaitFirstDown(); at(down.position.x); horizontalDrag(down.id) { at(it.position.x); it.consume() } }
            }) {
                val gap = size.width / colors.size
                val at = (part * (colors.size - 1)).roundToInt()
                colors.forEachIndexed { i, c -> dot(c, if (i == at) minOf(gap * 0.9f, size.height / 2) else gap * 0.36f, Offset(gap * (i + 0.5f), size.height / 2)) }
            }
        }
    }
}

@Composable
fun PrefSlider(title: String, pref: Pref<Float>, range: ClosedFloatingPointRange<Float>, format: (Float) -> String = { "${(it * 100).roundToInt()} %" }) {
    val store = rememberSettings()
    val value by pref.asState()
    SliderCard(title, value, range, format) { store.put(pref, it) }
}

@Composable
fun PrefIntSlider(title: String, pref: Pref<Int>, range: IntRange, format: (Int) -> String = { it.toString() }) {
    val store = rememberSettings()
    val value by pref.asState()
    SliderCard(title, value.toFloat(), range.first.toFloat()..range.last.toFloat(), { format(it.roundToInt()) }) { store.put(pref, it.roundToInt()) }
}

@Composable
fun SliderCard(title: String, value: Float, range: ClosedFloatingPointRange<Float>, format: (Float) -> String, onDone: () -> Unit = {}, onChange: (Float) -> Unit) = DotCard {
    Row(verticalAlignment = Alignment.CenterVertically) {
        DotText(title, Modifier.weight(1f), Type.strong)
        DotText(format(value), style = Type.small, color = Dot.look.dim)
    }
    DotSlider(value, onChange, range = range, label = title, onDone = onDone)
}

@Composable
fun SectionTitle(text: String) =
    DotText(text, Modifier.padding(top = Dot.look.space(14), start = 4.dp).semantics { heading() }, Type.title)

/** Shown when a list is empty: what it is and what to do next. */
@Composable
fun DotEmpty(glyph: String, text: String, action: String? = null, onAction: () -> Unit = {}) {
    val look = Dot.look
    Column(Modifier.fillMaxWidth().padding(vertical = 40.dp, horizontal = 20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        GlyphIcon(glyph, size = 72.dp, color = look.dim, dots = true)
        DotText(text, Modifier.padding(top = 16.dp), color = look.dim, align = TextAlign.Center)
        if (action != null) DotButton(action, Modifier.padding(top = 18.dp), onClick = onAction)
    }
}

internal val Dp.px: Float @Composable get() = with(LocalDensity.current) { toPx() }

/** Plain clickable without movement, for full-width backgrounds and scrims. */
@Composable
fun Modifier.quietClick(onClick: () -> Unit): Modifier =
    clickable(remember { MutableInteractionSource() }, indication = null, onClick = onClick)

/** Search field for the world clock; [onPick] gets a zone id such as "Asia/Tokyo". */
@Composable
fun ZoneSearch(onPick: (String) -> Unit) {
    var query by remember { mutableStateOf("") }
    val zones = remember { ZoneId.getAvailableZoneIds().filter { '/' in it && !it.startsWith("Etc") && !it.startsWith("SystemV") }.sorted() }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        DotField(query, { query = it }, stringResource(R.string.wi_search_city), glyph = "search")
        if (query.length > 1) zones.filter { it.substringAfter('/').replace('_', ' ').contains(query, true) }.take(5).forEach { z ->
            NavRow(z.substringAfterLast('/').replace('_', ' '), z.substringBefore('/')) { onPick(z); query = "" }
        }
    }
}

/** Round toggle for one weekday. */
@Composable
fun RowScope.DayDot(short: String, full: String, on: Boolean, onClick: () -> Unit) {
    val look = Dot.look
    Box(Modifier.weight(1f).aspectRatio(1f).clip(CircleShape).background(if (on) look.text else look.raised).toggleable(on, role = Role.Checkbox) { onClick() }.semantics { contentDescription = full }, Alignment.Center) {
        DotText(short, Modifier.clearAndSetSemantics { }, Type.strong, if (on) look.background else look.text)
    }
}

/** Gives a drawn switch inside a larger card its own name for TalkBack. */
fun Modifier.semanticsLabel(label: String, on: Boolean): Modifier = semantics { contentDescription = label; toggleableState = ToggleableState(on) }

/** Round colour button. */
@Composable
fun Swatch(color: Color, label: String, on: Boolean, onClick: () -> Unit) = Box(
    Modifier.press(onClick = onClick).size(44.dp).clip(CircleShape).border(if (on) 3.dp else 1.dp, if (on) Dot.look.text else Dot.look.line, CircleShape)
        .padding(7.dp).clip(CircleShape).background(color).semantics { contentDescription = label; selected = on },
)

/** Name of one of [Look.ACCENTS]. */
@Composable
fun accentName(i: Int) = stringResource(listOf(Core.string.c_red, Core.string.c_orange, Core.string.c_yellow, Core.string.c_green, Core.string.c_blue, Core.string.c_mono,
    Core.string.c_cyan, Core.string.c_violet, Core.string.c_pink, Core.string.c_lime, Core.string.c_mint, Core.string.c_amber)[i])
