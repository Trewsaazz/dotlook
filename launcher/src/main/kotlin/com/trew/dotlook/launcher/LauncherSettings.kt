package com.trew.dotlook.launcher

import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.trew.dotlook.core.Act
import com.trew.dotlook.core.Feature
import com.trew.dotlook.core.asSet
import com.trew.dotlook.core.asState
import com.trew.dotlook.design.*
import com.trew.dotlook.icons.AppIcon
import com.trew.dotlook.icons.IconUse
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import com.trew.dotlook.core.R as Core

@Composable
fun LauncherSettings(onBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val resources = LocalResources.current
    fun say(text: Int) = Toast.makeText(context, resources.getString(text), Toast.LENGTH_LONG).show()
    val save = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null) scope.launch { say(if (withContext(Dispatchers.IO) { runCatching { context.contentResolver.openOutputStream(uri, "wt")!!.use { it.write(context.homeStore.export().toByteArray()) } }.isSuccess }) Core.string.saved else Core.string.file_failed) }
    }
    val load = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) scope.launch { say(if (withContext(Dispatchers.IO) { runCatching { context.homeStore.import(context.contentResolver.openInputStream(uri)!!.use { it.readBytes().decodeToString() }) }.isSuccess }) Core.string.restored else Core.string.file_failed) }
    }
    val all by context.apps.all.collectAsState()
    val hidden by HomePrefs.HIDDEN.asState()
    DotScreen(stringResource(Core.string.f_launcher), onBack) {
        item { FeatureRow(Feature.LAUNCHER) }
        item { SectionTitle(stringResource(Core.string.home_grid)) }
        item { PrefIntSlider(stringResource(Core.string.columns), HomePrefs.COLS, 3..7) }
        item { PrefIntSlider(stringResource(Core.string.rows), HomePrefs.ROWS, 4..9) }
        item { PrefIntSlider(stringResource(Core.string.dock_icons), HomePrefs.DOCK, 3..7) }
        item { IconUse() }
        item { PrefSlider(stringResource(Core.string.icon_size), HomePrefs.ICON, 0.8f..1.3f) }
        item { PrefSwitch(stringResource(Core.string.show_labels), HomePrefs.LABELS) }
        item { PrefSwitch(stringResource(Core.string.notification_dots), HomePrefs.DOTS, stringResource(Core.string.notification_dots_sum)) }
        item { PrefSwitch(stringResource(Core.string.home_lock), HomePrefs.LOCKED, stringResource(Core.string.home_lock_sum)) }
        item { PrefChoice(stringResource(Core.string.transition), HomePrefs.TRANSITION, listOf(0 to stringResource(Core.string.tr_slide), 1 to stringResource(Core.string.tr_fade), 2 to stringResource(Core.string.tr_scale), 3 to stringResource(Core.string.tr_turn))) }
        item { SectionTitle(stringResource(Core.string.look)) }
        item { PrefChoice(stringResource(Core.string.indicator), HomePrefs.INDICATOR, listOf(0 to stringResource(Core.string.icon_dots), 1 to stringResource(Core.string.pill_line), 2 to stringResource(Core.string.bat_number), 3 to stringResource(Core.string.none))) }
        item { PrefSwitch(stringResource(Core.string.dock_plate), HomePrefs.DOCK_PLATE) }
        item { PrefSwitch(stringResource(Core.string.lattice), HomePrefs.LATTICE) }
        item { PrefSlider(stringResource(Core.string.home_dim), HomePrefs.DIM, 0f..0.7f) }
        item { PrefIntSlider(stringResource(Core.string.home_margin), HomePrefs.MARGIN, 0..28) { "$it dp" } }
        item { PrefSlider(stringResource(Core.string.label_size), HomePrefs.LABEL_SIZE, 0.8f..1.4f) }
        item { PrefSwitch(stringResource(Core.string.label_dots), HomePrefs.LABEL_DOTS) }
        item { PrefSwitch(stringResource(Core.string.folder_round), HomePrefs.FOLDER_ROUND) }
        item { PrefIntSlider(stringResource(Core.string.folder_cols), HomePrefs.FOLDER_COLS, 3..5) }
        item { SectionTitle(stringResource(Core.string.a_drawer)) }
        item { PrefSlider(stringResource(Core.string.look_opacity), HomePrefs.DRAWER_BACK, 0.6f..1f) }
        item { PrefIntSlider(stringResource(Core.string.columns), HomePrefs.DRAWER_COLS, 3..6) }
        item { PrefSwitch(stringResource(Core.string.categories), HomePrefs.DRAWER_CATEGORIES) }
        item { PrefSwitch(stringResource(Core.string.suggestions), HomePrefs.SUGGEST, stringResource(Core.string.suggestions_sum)) }
        item { SectionTitle(stringResource(Core.string.gestures)) }
        val options = Act.entries.filter { it != Act.HOME && it != Act.BACK }
        item { ActRow(Core.string.g_up, HomePrefs.UP, options) }
        item { ActRow(Core.string.g_down, HomePrefs.DOWN, options) }
        item { ActRow(Core.string.g_two_down, HomePrefs.TWO_DOWN, options) }
        item { ActRow(Core.string.g_double, HomePrefs.DOUBLE, options) }
        item { SectionTitle(stringResource(Core.string.backup)) }
        item { Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(10.dp)) {
            DotButton(stringResource(Core.string.save), Modifier.weight(1f), "download", primary = false) { save.launch("dotlook-home.json") }
            DotButton(stringResource(Core.string.restore), Modifier.weight(1f), "upload", primary = false) { load.launch(arrayOf("application/json", "application/octet-stream", "text/plain")) }
        } }
        val gone = all.filter { it.id in hidden.asSet() }
        if (gone.isNotEmpty()) item { SectionTitle(stringResource(Core.string.hidden_apps)) }
        gone.forEach { a -> item(key = a.id) { DotRow(a.label) { AppIcon(a.id, 36.dp); DotIconButton("eye", stringResource(Core.string.show), size = 44.dp) { context.apps.hide(a.id, false) } } } }
        item { SectionTitle(stringResource(Core.string.good_to_know)) }
        item { DotText(stringResource(Core.string.secure_folder_note), color = Dot.look.dim) }
    }
}
