package com.trew.dotlook

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.trew.dotlook.core.asState
import com.trew.dotlook.core.rememberSettings
import com.trew.dotlook.design.*
import com.trew.dotlook.core.R as Core

@Composable
fun LookScreen(nav: Nav) {
    val store = rememberSettings()
    val accent by Look.ACCENT.asState()
    DotScreen(stringResource(Core.string.look), nav.back) {
        item { Box(Modifier.fillMaxWidth(), Alignment.Center) { PhonePreview(dotted = true) } }
        item {
            DotCard {
                MatrixText("20:47", 64.dp, showOff = true)
                Spacer(Modifier.height(18.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    listOf("phone", "camera", "music", "bolt").forEach { GlyphIcon(it, size = 36.dp, dots = true) }
                    Box(Modifier.size(14.dp).align(Alignment.CenterVertically).clip(CircleShape).background(Dot.look.accent))
                }
            }
        }
        item {
            PrefChoice(stringResource(Core.string.look_theme), Look.THEME, listOf(
                Look.AUTO to stringResource(Core.string.theme_auto), Look.LIGHT to stringResource(Core.string.theme_light),
                Look.DARK to stringResource(Core.string.theme_dark), Look.OLED to stringResource(Core.string.theme_oled),
            ))
        }
        item {
            DotCard {
                DotText(stringResource(Core.string.look_accent), style = Type.strong)
                Row(Modifier.fillMaxWidth().padding(top = 12.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                    val names = listOf(Core.string.c_red, Core.string.c_orange, Core.string.c_yellow, Core.string.c_green, Core.string.c_blue, Core.string.c_mono)
                    Look.ACCENTS.forEachIndexed { i, c ->
                        val label = stringResource(names[i])
                        Box(
                            Modifier.press { store.put(Look.ACCENT, c) }.size(44.dp).clip(CircleShape)
                                .border(if (accent == c) 3.dp else 1.dp, if (accent == c) Dot.look.text else Dot.look.line, CircleShape)
                                .padding(7.dp).clip(CircleShape).background(Color(c))
                                .semantics { contentDescription = label; selected = accent == c },
                        )
                    }
                }
            }
        }
        item { PrefSlider(stringResource(Core.string.look_dot), Look.DOT, 0.5f..1f) }
        item { PrefSlider(stringResource(Core.string.look_density), Look.DENSITY, 0.7f..1.3f) }
        item { PrefIntSlider(stringResource(Core.string.look_radius), Look.RADIUS, 0..40) }
        item { PrefSlider(stringResource(Core.string.look_opacity), Look.OPACITY, 0.6f..1f) }
        item { PrefSlider(stringResource(Core.string.look_motion), Look.MOTION, 0f..2f) }
        item { PrefSwitch(stringResource(Core.string.look_contrast), Look.CONTRAST, stringResource(Core.string.look_contrast_sum), "eye") }
        item { DotButton(stringResource(Core.string.reset), Modifier.fillMaxWidth(), "undo", primary = false) {
            store.put(Look.ACCENT, Look.ACCENT.default); store.put(Look.DOT, Look.DOT.default); store.put(Look.DENSITY, Look.DENSITY.default)
            store.put(Look.RADIUS, Look.RADIUS.default); store.put(Look.OPACITY, Look.OPACITY.default); store.put(Look.MOTION, Look.MOTION.default)
            store.put(Look.CONTRAST, false)
        } }
    }
}

/** Hidden screen (tap the version seven times): every component in every state. */
@Composable
fun GalleryScreen(nav: Nav) = DotScreen("Gallery", nav.back) {
    item { DotCard { MatrixText("ABCDEFGHIJ", 22.dp); Spacer(Modifier.height(8.dp)); MatrixText("KLMNÑOPQRS", 22.dp); Spacer(Modifier.height(8.dp)); MatrixText("TUVWXYZ 0123", 22.dp); Spacer(Modifier.height(8.dp)); MatrixText("456789:%°!?", 22.dp); Spacer(Modifier.height(8.dp)); MatrixText("abcdefghijklm", 22.dp); Spacer(Modifier.height(8.dp)); MatrixText("nñopqrstuvwxyz", 22.dp) } }
    item { DotCard { DotText("Display", style = Type.display); DotText("Title", style = Type.title); DotText("Body text in Geist"); DotText("Strong", style = Type.strong); DotText("Small", style = Type.small, color = Dot.look.dim) } }
    item { DotButton("Primary", Modifier.fillMaxWidth(), "check") {} }
    item { DotButton("Secondary", Modifier.fillMaxWidth(), primary = false) {} }
    item { DotButton("Danger", Modifier.fillMaxWidth(), danger = true) {} }
    item { DotButton("Disabled", Modifier.fillMaxWidth(), enabled = false) {} }
    item { var on by remember { mutableStateOf(true) }; SwitchRow("Switch row", on, "With a summary", "bolt") { on = it } }
    item { var v by remember { mutableFloatStateOf(0.6f) }; SliderCard("Slider", v, 0f..1f, { "%.2f".format(it) }) { v = it } }
    item { var s by remember { mutableIntStateOf(1) }; DotSegmented(listOf(1 to "One", 2 to "Two", 3 to "Three"), s) { s = it } }
    item { var t by remember { mutableStateOf("") }; DotField(t, { t = it }, "Field", glyph = "search") }
    item { Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) { DotIconButton("wifi", "Wi-Fi", active = true) {}; DotIconButton("bluetooth", "Bluetooth") {}; DotChip("Chip", true) {}; DotChip("Chip", false, glyph = "add") {} } }
    item { DotCard { DotMeter(0.62f); Spacer(Modifier.height(14.dp)); DotRing(0.7f, Modifier.size(120.dp)) { MatrixText("70", 34.dp) } } }
    item { NavRow("Navigation row", "Summary", "settings", badge = true) {} }
    item { DotEmpty("note", "Empty state", "Action") }
    Glyphs.names.toList().chunked(7).forEach { row -> item { Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) { row.forEach { GlyphIcon(it, size = 28.dp); } } } }
    Glyphs.names.toList().chunked(7).forEach { row -> item { Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) { row.forEach { GlyphIcon(it, size = 34.dp, dots = true); } } } }
}
