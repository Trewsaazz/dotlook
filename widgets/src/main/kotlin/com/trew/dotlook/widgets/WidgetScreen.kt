package com.trew.dotlook.widgets

import android.appwidget.AppWidgetManager
import android.content.ComponentName
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.trew.dotlook.design.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import com.trew.dotlook.core.R as Core

/** All widgets with a live picture and a button that asks the launcher to place one. */
@Composable
fun WidgetScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val manager = remember { AppWidgetManager.getInstance(context) }
    val canPin = manager.isRequestPinAppWidgetSupported
    DotScreen(stringResource(Core.string.widgets), onBack) {
        item { DotText(stringResource(if (canPin) Core.string.widgets_how else Core.string.widgets_how_hold), color = Dot.look.dim) }
        fun add(title: Int, glyph: String, cls: Class<*>, kind: WidgetKind?) = item(key = cls.name) {
            DotCard {
                if (kind != null) {
                    val face by produceState<Face?>(null, kind) { value = withContext(Dispatchers.Default) { Widgets.face(context, kind, if (kind.zones.size > 2 || kind.ordinal % 2 == 0) 280 else 150, 140, WidgetConfig(option = if (kind == WidgetKind.COUNTDOWN) java.time.LocalDate.now().plusDays(12).toString() else "")) } }
                    Box(Modifier.fillMaxWidth().heightIn(min = 140.dp).padding(bottom = 10.dp), Alignment.Center) { face?.let { Image(it.bitmap.asImageBitmap(), it.spoken) } }
                }
                DotRow(stringResource(title), glyph = glyph) {
                    if (canPin) DotIconButton("add", stringResource(Core.string.add), size = 44.dp) { manager.requestPinAppWidget(ComponentName(context, cls), null, null) }
                }
            }
        }
        add(Core.string.wi_notes, "note", NotesWidget::class.java, null)
        add(Core.string.wi_todo, "todo", TodoWidget::class.java, null)
        WIDGET_CLASSES.forEach { (kind, cls) -> add(kind.title, kind.glyph, cls, kind) }
    }
}
