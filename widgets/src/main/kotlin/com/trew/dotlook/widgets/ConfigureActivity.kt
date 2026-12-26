package com.trew.dotlook.widgets

import androidx.compose.ui.graphics.Color
import android.appwidget.AppWidgetManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.ContactsContract
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.trew.dotlook.core.settings
import com.trew.dotlook.design.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.time.LocalDate
import com.trew.dotlook.core.R as Core

/** Opened when a widget is added, or later from the launcher's edit button. */
class ConfigureActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val id = intent.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID)
        val info = AppWidgetManager.getInstance(this).getAppWidgetInfo(id)
        val kind = WIDGET_CLASSES.entries.find { it.value.name == info?.provider?.className }?.key
            ?: intent.getStringExtra("kind")?.let { name -> WidgetKind.entries.find { it.name == name } }
        // Cancelled is the answer until the owner presses Save, so the launcher does not keep an unfinished widget.
        setResult(RESULT_CANCELED, Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id))
        if (kind == null) return finish()
        enableEdgeToEdge()
        setContent {
            DotTheme {
                val scope = rememberCoroutineScope()
                var config by remember { mutableStateOf(WidgetConfig.read(settings, id)) }
                Editor(kind, config, ::finish, { config = it }) {
                    scope.launch {
                        WidgetConfig.write(settings, id, config)
                        if (id > 0) { Widgets.draw(this@ConfigureActivity, kind, id); Widgets.scheduleMinute(this@ConfigureActivity) }
                        setResult(RESULT_OK, Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id)); finish()
                    }
                }
            }
        }
    }
}

@Composable
private fun Editor(kind: WidgetKind, config: WidgetConfig, onBack: () -> Unit, change: (WidgetConfig) -> Unit, save: () -> Unit) {
    val context = LocalContext.current
    val preview by produceState<Face?>(null, config) { value = withContext(Dispatchers.Default) { Widgets.face(context, kind, if (kind.zones.size > 2) 300 else 220, if (kind == WidgetKind.MONTH) 240 else 150, config) } }
    DotScreen(stringResource(kind.title), onBack, footer = { DotButton(stringResource(Core.string.save), Modifier.fillMaxWidth(), "check", onClick = save) }) {
        item { Box(Modifier.fillMaxWidth().heightIn(min = 160.dp), Alignment.Center) { preview?.let { Image(it.bitmap.asImageBitmap(), it.spoken) } } }
        when (kind.option) {
            Option.ZONE -> { item { ZoneSearch { change(config.copy(option = it, title = "")) } }; item { TitleField(config, change) } }
            Option.DATE -> { item { DatePart(config, change) }; item { TitleField(config, change) } }
            Option.PHOTO -> item { PhotoPart(config, change) }
            Option.CONTACTS -> item { ContactPart(config, change) }
            Option.NONE -> Unit
        }
        item { Choice(Core.string.wi_style, listOf(Core.string.icon_dots, Core.string.wi_display, Core.string.wi_plain), config.style) { change(config.copy(style = it)) } }
        item { Choice(Core.string.icon_back, listOf(Core.string.theme_auto, Core.string.theme_dark, Core.string.theme_light, Core.string.none, Core.string.glass), config.back) { change(config.copy(back = it)) } }
        if (config.back != WidgetConfig.CLEAR) item { SliderCard(stringResource(Core.string.look_opacity), config.alpha, 0.2f..1f, { "${(it * 100).toInt()} %" }) { change(config.copy(alpha = it)) } }
        item { SwitchRow(stringResource(Core.string.icon_outline), config.line) { change(config.copy(line = it)) } }
        item { SwitchRow(stringResource(Core.string.look_accent), config.accent) { change(config.copy(accent = it)) } }
        if (config.accent) item { DotCard {
            DotText(stringResource(Core.string.color), style = Type.strong)
            androidx.compose.foundation.layout.FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                (listOf(0) + Look.ACCENTS).forEachIndexed { i, c -> Swatch(if (c == 0) Dot.look.accent else Color(c), if (i == 0) stringResource(Core.string.icon_auto) else accentName(i - 1), config.color == c) { change(config.copy(color = c)) } }
            }
        } }
        item { SliderCard(stringResource(Core.string.look_radius), config.round, 0f..3f, { "${(it * 100).toInt()} %" }) { change(config.copy(round = it)) } }
    }
}

@Composable
private fun Choice(title: Int, options: List<Int>, value: Int, onChange: (Int) -> Unit) = DotCard {
    DotText(stringResource(title), style = Type.strong)
    DotSegmented(options.mapIndexed { i, s -> i to stringResource(s) }, value) { onChange(it) }
}

@Composable
private fun TitleField(config: WidgetConfig, change: (WidgetConfig) -> Unit) = DotField(config.title, { change(config.copy(title = it.take(30))) }, stringResource(Core.string.name))

@Composable
private fun DatePart(config: WidgetConfig, change: (WidgetConfig) -> Unit) {
    val context = LocalContext.current
    val date = runCatching { LocalDate.parse(config.option) }.getOrDefault(LocalDate.now())
    DotButton(config.option.ifEmpty { stringResource(Core.string.wi_pick_date) }, Modifier.fillMaxWidth(), "calendar", primary = false) {
        android.app.DatePickerDialog(context, { _, y, m, d -> change(config.copy(option = LocalDate.of(y, m + 1, d).toString())) }, date.year, date.monthValue - 1, date.dayOfMonth).show()
    }
}

@Composable
private fun PhotoPart(config: WidgetConfig, change: (WidgetConfig) -> Unit) {
    val context = LocalContext.current; val scope = rememberCoroutineScope()
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) scope.launch { copyPhoto(context, uri)?.let { change(config.copy(option = it)) } }
    }
    DotButton(stringResource(Core.string.wi_pick_photo), Modifier.fillMaxWidth(), "photo", primary = false) { pick.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }
}

/** The picker only lends the picture, so keep a small copy of our own. */
private suspend fun copyPhoto(c: Context, uri: Uri): String? = withContext(Dispatchers.IO) {
    runCatching {
        val bmp = android.graphics.ImageDecoder.decodeBitmap(android.graphics.ImageDecoder.createSource(c.contentResolver, uri)) { d, info, _ ->
            d.allocator = android.graphics.ImageDecoder.ALLOCATOR_SOFTWARE
            val s = maxOf(info.size.width, info.size.height) / 1200f
            if (s > 1) d.setTargetSize((info.size.width / s).toInt(), (info.size.height / s).toInt())
        }
        val file = File(c.filesDir, "widget_${System.currentTimeMillis()}.jpg")
        file.outputStream().use { bmp.compress(android.graphics.Bitmap.CompressFormat.JPEG, 90, it) }
        file.path
    }.getOrNull()
}

/** Uses Android's contact picker, which needs no permission. */
@Composable
private fun ContactPart(config: WidgetConfig, change: (WidgetConfig) -> Unit) {
    val context = LocalContext.current
    val list = Contact.parse(config.option)
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.PickContact()) { uri ->
        if (uri != null) context.contentResolver.query(uri, arrayOf(ContactsContract.Contacts.DISPLAY_NAME), null, null, null)?.use {
            if (it.moveToFirst()) change(config.copy(option = Contact.join(list + Contact(it.getString(0) ?: "?", uri.toString()))))
        }
    }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        list.forEach { c -> DotRow(c.name) { DotIconButton("close", stringResource(Core.string.remove), size = 40.dp) { change(config.copy(option = Contact.join(list - c))) } } }
        if (list.size < 4) DotButton(stringResource(Core.string.wi_pick_contacts), Modifier.fillMaxWidth(), "add", primary = false) { pick.launch(null) }
    }
}
