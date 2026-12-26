package com.trew.dotlook.overlays

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.trew.dotlook.core.timeFormat
import com.trew.dotlook.design.*
import java.time.LocalDateTime
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import com.trew.dotlook.core.R as Core

/** Ways to show the time on the lock clock and the screen saver. */
enum class ClockStyle(val title: Int) { LINE(Core.string.ck_line), STACK(Core.string.ck_stack), DIAL(Core.string.ck_dial), RING(Core.string.ck_ring), GRID(Core.string.ck_grid), BINARY(Core.string.ck_binary) }

/** Lit bits of the four digits of a time, lowest bit first: 21:07 gives 2, 1, 0 and 7. */
internal fun binary(hour: Int, minute: Int): List<List<Boolean>> = listOf(hour / 10, hour % 10, minute / 10, minute % 10).map { n -> List(4) { n shr it and 1 == 1 } }

/** [height] is the height of the digits; the round and grid styles grow from it. */
@Composable
fun ClockFace(style: ClockStyle, now: LocalDateTime, height: Dp, accent: Boolean) {
    val look = Dot.look
    val text = now.format(LocalContext.current.timeFormat())
    val hours = text.substringBefore(':'); val rest = text.substringAfter(':')
    val second = if (accent) look.accent else look.text
    val spoken = Modifier.clearAndSetSemantics { contentDescription = text }
    when (style) {
        ClockStyle.LINE -> if (!accent) MatrixText(text, height) else Row(spoken) { MatrixText("$hours:", height); Spacer(Modifier.size(height / 7)); MatrixText(rest, height, color = second) }
        ClockStyle.STACK -> Column(spoken, Arrangement.spacedBy(height / 4), Alignment.CenterHorizontally) { MatrixText(hours.padStart(2, '0'), height * 1.35f); MatrixText(rest, height * 1.35f, color = second) }
        ClockStyle.DIAL -> Canvas(Modifier.size(height * 3.4f).then(spoken)) {
            val r = size.minDimension / 2 * 0.95f
            for (i in 0 until 60) dot(if (i % 5 == 0) look.text else look.line, r * if (i % 5 == 0) 0.026f else 0.013f, center + turn(i / 60f, r))
            hand((now.hour % 12 + now.minute / 60f) / 12, r * 0.52f, r * 0.045f, look.text)
            hand(now.minute / 60f, r * 0.8f, r * 0.034f, second)
            dot(look.accent, r * 0.06f, center)
        }
        ClockStyle.RING -> DotRing(now.minute / 60f, Modifier.size(height * 3.6f).then(spoken), 60, second) { MatrixText(text, height * 0.85f) }
        ClockStyle.GRID -> Row(spoken, Arrangement.spacedBy(height / 3), Alignment.CenterVertically) {
            MatrixText(hours.padStart(2, '0'), height * 1.2f)
            // One dot per minute, a row for every ten.
            Canvas(Modifier.size(height * 2f, height * 1.2f)) {
                val p = size.width / 10
                for (i in 0 until 60) dot(if (i < now.minute) second else look.line, p * 0.36f, Offset((i % 10 + 0.5f) * p, (i / 10 + 0.5f) * size.height / 6))
            }
        }
        ClockStyle.BINARY -> Canvas(Modifier.size(height * 2.6f, height * 2f).then(spoken)) {
            val p = size.height / 4
            binary(now.hour, now.minute).forEachIndexed { x, bits -> bits.forEachIndexed { y, on ->
                dot(if (!on) look.line else if (x > 1) second else look.text, p * 0.34f, Offset((x + 0.5f + if (x > 1) 0.35f else -0.35f) * p + (size.width - 4 * p) / 2, size.height - (y + 0.5f) * p))
            } }
        }
    }
}

private fun turn(part: Float, r: Float) = (part * 2 * PI).let { Offset((r * sin(it)).toFloat(), (-r * cos(it)).toFloat()) }

/** A clock hand made of dots. */
private fun DrawScope.hand(part: Float, length: Float, r: Float, color: Color) {
    val n = (length / (r * 2.3f)).toInt()
    for (i in 1..n) dot(color, r, center + turn(part, length * i / n))
}

// ---------- battery ----------

/** 0 number, 1 percent, 2 dots, 3 ring, 4 cell */
@Composable
fun BatteryMark(level: Int, style: Int, height: Dp) {
    val look = Dot.look
    val color = if (level <= 15) look.accent else look.text
    when (style) {
        2 -> Canvas(Modifier.size(height * 2.8f, height)) { val p = size.width / 5; for (i in 0 until 5) dot(if (level > i * 20) color else look.line, p * 0.38f, Offset((i + 0.5f) * p, size.height / 2)) }
        3 -> DotRing(level / 100f, Modifier.size(height * 1.5f), 12, color)
        4 -> BatteryCell(level / 100f, 7, 3, Modifier.size(height * 2.1f, height * 1.05f), color)
        else -> MatrixText(if (style == 1) "$level%" else "$level", height, color = color)
    }
}

/** Battery outline filled with columns of dots. Lies on its side when it is wider than tall. */
@Composable
fun BatteryCell(part: Float, columns: Int, rows: Int, modifier: Modifier, color: Color = Dot.look.text) {
    val look = Dot.look
    Canvas(modifier) {
        val nose = size.width * 0.05f; val w = size.width - nose; val line = (size.height * 0.05f).coerceAtLeast(1f)
        val corner = androidx.compose.ui.geometry.CornerRadius(size.height * 0.22f)
        drawRoundRect(look.dim, Offset(line / 2, line / 2), androidx.compose.ui.geometry.Size(w - line, size.height - line), corner, androidx.compose.ui.graphics.drawscope.Stroke(line))
        drawRect(look.dim, Offset(w, size.height * 0.32f), androidx.compose.ui.geometry.Size(nose, size.height * 0.36f))
        val inset = line * 2.4f; val px = (w - 2 * inset) / columns; val py = (size.height - 2 * inset) / rows
        for (x in 0 until columns) for (y in 0 until rows) dot(if ((x + 0.5f) / columns <= part || x == 0) color else look.line.copy(alpha = 0.5f), minOf(px, py) * 0.38f, Offset(inset + (x + 0.5f) * px, inset + (y + 0.5f) * py))
    }
}

// ---------- charging ----------

/** 0 ring, 1 cell, 2 wave, 3 big number. [part] grows to the level while it is shown. */
@Composable
fun ChargeFace(style: Int, part: Float, level: Int) {
    val look = Dot.look
    val spoken = stringResource(Core.string.battery_n, level)
    val number = "${(part * 100).toInt()}"
    @Composable fun bolt(size: Dp) = GlyphIcon("bolt", size = size, color = look.accent, dots = true)
    when (style) {
        1 -> Column(horizontalAlignment = Alignment.CenterHorizontally) {
            BatteryCell(part, 16, 7, Modifier.size(210.dp, 94.dp)); Spacer(Modifier.height(18.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) { bolt(24.dp); MatrixText(number, 30.dp, label = spoken) }
        }
        2 -> Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Canvas(Modifier.size(200.dp, 150.dp)) {
                val p = size.width / 24; val rows = (size.height / p).toInt()
                for (x in 0 until 24) {
                    val top = rows * (1 - part) + sin(x * 0.55f + part * 9) * 1.1f
                    for (y in 0 until rows) dot(if (y < top) look.line.copy(alpha = 0.45f) else if (y < top + 1) look.accent else look.text, p * if (y < top) 0.12f else 0.36f, Offset((x + 0.5f) * p, (y + 0.5f) * p))
                }
            }
            Spacer(Modifier.height(16.dp)); MatrixText(number, 30.dp, label = spoken)
        }
        3 -> Row(horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) { MatrixText(number, 84.dp, label = spoken); bolt(44.dp) }
        else -> DotRing(part, Modifier.size(190.dp)) { Column(horizontalAlignment = Alignment.CenterHorizontally) { MatrixText(number, 38.dp, label = spoken); Spacer(Modifier.height(12.dp)); bolt(26.dp) } }
    }
}
