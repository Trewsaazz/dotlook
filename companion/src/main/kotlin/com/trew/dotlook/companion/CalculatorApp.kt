package com.trew.dotlook.companion

import android.content.ClipData
import android.content.ClipboardManager
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.trew.dotlook.core.Calc
import com.trew.dotlook.design.*
import com.trew.dotlook.core.R as Core

/** Text after pressing [key]. Keeps the sum well formed: operators replace each other, a second comma is ignored. */
internal fun press(text: String, key: String): String {
    val last = text.lastOrNull()
    return when (key) {
        "C" -> ""
        "⌫" -> text.dropLast(if (text.endsWith("(") && text.dropLast(1).lastOrNull()?.isLetter() == true) text.length - text.dropLast(1).indexOfLast { !it.isLetter() } - 1 else 1)
        "+", "×", "÷", "^" -> if (text.isEmpty() || last == '(') text else text.trimEnd('+', '−', '×', '÷', '^') + key
        "−" -> if (last == '−' || last == '+') text.dropLast(1) + key else text + key
        "%" -> if (last != null && (last.isDigit() || last == ')')) text + key else text
        "." -> text.takeLastWhile { it.isDigit() || it == '.' }.let { if ('.' in it) text else if (it.isEmpty()) text + "0." else "$text." }
        "( )" -> if (text.count { it == '(' } > text.count { it == ')' } && last != null && (last.isDigit() || last in ")π%")) "$text)" else "$text("
        "sin", "cos", "tan", "ln", "log" -> "$text$key("
        else -> text + key
    }
}

@Composable
fun CalculatorApp(onBack: () -> Unit) {
    val look = Dot.look; val context = LocalContext.current
    var text by rememberSaveable { mutableStateOf("") }
    var done by rememberSaveable { mutableStateOf(false) }
    var degrees by rememberSaveable { mutableStateOf(true) }
    var history by rememberSaveable { mutableStateOf(listOf<String>()) }
    val value = remember(text, degrees) { Calc.eval(text, degrees)?.let(Calc::format) }
    fun tap(key: String) {
        if (key == "=") { if (value != null) { if (text != value) history = (history + "$text = $value").takeLast(30); text = value.replace('-', '−'); done = true } }
        else { text = if (done && (key[0].isDigit() || key == "." || key == "π")) press("", key) else press(text, key); done = false }
    }
    Column(Modifier.fillMaxSize().background(look.background).safeDrawingPadding().padding(horizontal = 18.dp)) {
        Row(Modifier.fillMaxWidth().padding(vertical = 10.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
            DotIconButton("back", stringResource(Core.string.back), onClick = onBack)
            DotText(stringResource(Core.string.t_calculator), Modifier.weight(1f), Type.title)
            DotChip(if (degrees) "DEG" else "RAD", false) { degrees = !degrees }
        }
        BoxWithConstraints(Modifier.weight(1f)) {
            val wide = maxWidth > maxHeight * 1.2f // landscape: sum on the left, keys on the right
            val screen: @Composable (Modifier) -> Unit = { m ->
                Column(m, Arrangement.Bottom, Alignment.End) {
                    Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState(), reverseScrolling = true), Arrangement.Bottom, Alignment.End) {
                        history.forEach { h -> DotText(h, Modifier.press { text = h.substringAfter("= ").replace('-', '−'); done = true }.padding(vertical = 6.dp), color = look.dim, align = TextAlign.End) }
                    }
                    DotText(text.ifEmpty { "0" }, Modifier.fillMaxWidth(), Type.body.copy(fontSize = 30.sp, lineHeight = 38.sp), if (done) look.dim else look.text, align = TextAlign.End, maxLines = 4)
                    Spacer(Modifier.height(12.dp))
                    val shown = (value ?: "").replace('-', '−')
                    val label = stringResource(Core.string.copy)
                    Box(Modifier.fillMaxWidth().heightIn(min = 56.dp).press(value != null, longLabel = label) { context.getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText("", value)) }, Alignment.CenterEnd) {
                        // Long results get smaller dots instead of being cut off.
                        if (shown.isNotEmpty()) MatrixText(shown, (56 - (shown.length - 6).coerceIn(0, 12) * 3).dp, color = if (done) look.accent else look.text)
                    }
                    Spacer(Modifier.height(16.dp))
                }
            }
            if (wide) Row(horizontalArrangement = Arrangement.spacedBy(20.dp)) { screen(Modifier.weight(1f).fillMaxHeight()); Keys(Modifier.weight(1f).fillMaxHeight(), ::tap) }
            else Column { screen(Modifier.weight(0.42f).fillMaxWidth()); Keys(Modifier.weight(0.58f).fillMaxWidth().padding(bottom = 12.dp), ::tap) }
        }
    }
}

private val KEYS = listOf(
    listOf("sin", "cos", "tan", "ln", "log"), listOf("√", "^", "π", "( )", "÷"), listOf("7", "8", "9", "%", "×"), listOf("4", "5", "6", "C", "−"), listOf("1", "2", "3", "⌫", "+"), listOf("0", "00", ".", "="),
)

@Composable
private fun Keys(modifier: Modifier, tap: (String) -> Unit) = Column(modifier, Arrangement.spacedBy(8.dp)) {
    val look = Dot.look
    KEYS.forEachIndexed { r, row -> Row(Modifier.weight(if (r == 0) 0.7f else 1f).fillMaxWidth(), Arrangement.spacedBy(8.dp)) { row.forEach { k ->
        val digit = k[0].isDigit() || k == "."
        val back = when { k == "=" -> look.accent; k in "÷×−+" -> look.text; digit -> look.surface; else -> look.raised }
        val spoken = when (k) { "⌫" -> stringResource(Core.string.delete); "C" -> stringResource(Core.string.clear); "√" -> "√"; else -> k }
        Box(Modifier.weight(if (k == "=") 2.08f else 1f).fillMaxHeight().press { tap(k) }.semantics { contentDescription = spoken }.clip(CircleShape).background(back), Alignment.Center) {
            if (k == "⌫") GlyphIcon("backspace", size = 24.dp) else DotText(k, style = Type.strong.copy(fontSize = if (k.length > 1 && !digit) 17.sp else 24.sp, lineHeight = 30.sp), color = onColor(back))
        }
    } } }
}
