package com.trew.dotlook

import android.graphics.Canvas
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.graphics.createBitmap
import com.trew.dotlook.core.asState
import com.trew.dotlook.core.timeFormat
import com.trew.dotlook.design.*
import com.trew.dotlook.wallpapers.Pattern
import com.trew.dotlook.wallpapers.WallPrefs
import java.time.LocalTime
import com.trew.dotlook.core.R as Core

private val APPS = listOf("phone", "message", "camera", "music", "map", "mail", "calendar", "settings")
private val PLAIN = listOf(0xFF3FB36B, 0xFF4C8DF6, 0xFF8A8F98, 0xFFE4588F, 0xFF43A6A0, 0xFFE8A33D, 0xFF6C74E0, 0xFF7D8590).map { Color(it) }

/**
 * A small drawn phone. With [dotted] it uses the owner's own theme, accent and dot size, so it changes with the
 * appearance settings. Without it, it shows a plain coloured phone. It is a drawing, not a screenshot.
 */
@Composable
fun PhonePreview(dotted: Boolean, modifier: Modifier = Modifier) {
    val look = Dot.look
    val label = stringResource(if (dotted) Core.string.after else Core.string.before)
    val time = LocalTime.now().format(LocalContext.current.timeFormat())
    val seed by WallPrefs.SEED.asState()
    val wall = remember(look.palette, look.dot, seed) { createBitmap(360, 760).also { Pattern.SPHERE.paint(Canvas(it), 360, 760, look.palette, look.dot, seed) }.asImageBitmap() }
    val front = if (dotted) look.text else Color.White
    Box(modifier.width(190.dp).aspectRatio(0.474f).clip(RoundedCornerShape(26.dp)).border(2.dp, look.line, RoundedCornerShape(26.dp)).clearAndSetSemantics { contentDescription = label }) {
        if (dotted) Image(wall, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        else Box(Modifier.fillMaxSize().background(Brush.linearGradient(listOf(Color(0xFF35508C), Color(0xFF9A6FB0), Color(0xFFE59A7B)))))
        Column(Modifier.fillMaxSize().padding(12.dp)) {
            Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
                if (dotted) MatrixText(time, 7.dp) else DotText(time, style = Type.small.copy(fontSize = 8.sp), color = front)
                Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) { listOf("signal", "wifi", "battery").forEach { GlyphIcon(it, size = 9.dp, color = front, dots = dotted) } }
            }
            Spacer(Modifier.height(14.dp))
            if (dotted) Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                val card = Modifier.weight(1f).aspectRatio(1f).clip(RoundedCornerShape(14.dp)).background(look.surface).padding(10.dp)
                Box(card, Alignment.Center) { MatrixText(time, 17.dp) }
                Box(card, Alignment.Center) { DotRing(0.8f, Modifier.fillMaxSize(), 24, look.text) { MatrixText("80", 12.dp, color = look.accent) } }
            } else DotText(time, Modifier.fillMaxWidth().padding(vertical = 10.dp), Type.body.copy(fontSize = 34.sp, lineHeight = 40.sp), front)
            Spacer(Modifier.weight(1f))
            for (row in APPS.chunked(4)) Row(Modifier.fillMaxWidth().padding(vertical = 5.dp), Arrangement.SpaceBetween) {
                for (app in row) Box(
                    Modifier.size(32.dp).clip(if (dotted) CircleShape else RoundedCornerShape(10.dp)).background(if (dotted) look.text else PLAIN[APPS.indexOf(app)]), Alignment.Center,
                ) { GlyphIcon(app, size = 18.dp, color = if (dotted) look.background else Color.White) }
            }
            Spacer(Modifier.height(6.dp))
            Canvas(Modifier.align(Alignment.CenterHorizontally).size(56.dp, 3.dp)) { drawRoundRect(front.copy(alpha = 0.6f), cornerRadius = androidx.compose.ui.geometry.CornerRadius(4f)) }
        }
    }
}

/** The drawing with a switch between the plain phone and the DotLook one. */
@Composable
fun BeforeAfter() {
    var after by remember { mutableStateOf(true) }
    DotCard {
        Box(Modifier.fillMaxWidth(), Alignment.Center) { PhonePreview(after) }
        Spacer(Modifier.height(14.dp))
        DotSegmented(listOf(false to stringResource(Core.string.before), true to stringResource(Core.string.after)), after) { after = it }
    }
}
