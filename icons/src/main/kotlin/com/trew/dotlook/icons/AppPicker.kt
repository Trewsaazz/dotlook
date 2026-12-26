package com.trew.dotlook.icons

import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.trew.dotlook.core.Pref
import com.trew.dotlook.core.asPref
import com.trew.dotlook.core.asSet
import com.trew.dotlook.core.asState
import com.trew.dotlook.core.rememberSettings
import com.trew.dotlook.design.*
import com.trew.dotlook.core.R as Core

/** Row that opens a list of all apps with check marks; [pref] keeps the chosen packages. */
@Composable
fun AppSetRow(title: String, pref: Pref<String>, summary: String? = null, glyph: String = "grid") {
    val store = rememberSettings()
    val chosen = pref.asState().value.asSet()
    var open by remember { mutableStateOf(false) }
    NavRow(title, listOfNotNull(summary, if (chosen.isEmpty()) null else stringResource(Core.string.n_apps, chosen.size)).joinToString(". ").ifEmpty { null }, glyph) { open = true }
    if (open) AppPicker(title, chosen, { open = false }) { pkg -> store.update(pref) { t -> t.asSet().let { if (pkg in it) it - pkg else it + pkg }.asPref() } }
}

@Composable
fun AppPicker(title: String, chosen: Set<String>, onDismiss: () -> Unit, onPick: (String) -> Unit) = DotDialog(onDismiss, title) {
    val apps = rememberApps()
    var query by remember { mutableStateOf("") }
    // The order is fixed while the list is open, so rows do not jump away under the finger.
    val first = remember { chosen }
    DotField(query, { query = it }, stringResource(Core.string.search), glyph = "search")
    apps.filter { it.label.contains(query, true) }.sortedByDescending { it.pkg in first }.take(if (query.isEmpty()) 60 else 30).forEach { a ->
        DotRow(a.label, Modifier.press { onPick(a.pkg) }, glyph = null) { AppIcon(a.pkg, 32.dp); if (a.pkg in chosen) GlyphIcon("check", size = 20.dp, color = Dot.look.accent) }
    }
    DotButton(stringResource(Core.string.done), onClick = onDismiss)
}
