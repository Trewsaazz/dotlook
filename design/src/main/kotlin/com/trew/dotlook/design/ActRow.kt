package com.trew.dotlook.design

import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.trew.dotlook.core.Act
import com.trew.dotlook.core.Pref
import com.trew.dotlook.core.asState
import com.trew.dotlook.core.rememberSettings

/** Row that opens a list of actions for a gesture. Shared with the navigation pill and edge gestures. */
@Composable
fun ActRow(title: Int, pref: Pref<String>, options: List<Act>) {
    val store = rememberSettings()
    val value by pref.asState()
    var open by remember { mutableStateOf(false) }
    val now = Act.entries.find { it.name == value } ?: Act.NONE
    NavRow(stringResource(title), stringResource(now.title), now.glyph) { open = true }
    if (open) DotDialog({ open = false }, stringResource(title)) {
        options.forEach { a -> DotRow(stringResource(a.title), Modifier.press { store.put(pref, a.name); open = false }, glyph = a.glyph) { if (a == now) GlyphIcon("check", size = 18.dp) } }
    }
}
