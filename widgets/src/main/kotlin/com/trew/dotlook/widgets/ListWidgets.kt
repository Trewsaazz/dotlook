package com.trew.dotlook.widgets

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.graphics.createBitmap
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.LocalContext
import androidx.glance.action.ActionParameters
import androidx.glance.action.actionParametersOf
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.action.ActionCallback
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.lazy.LazyColumn
import androidx.glance.appwidget.lazy.items
import androidx.glance.appwidget.provideContent
import androidx.glance.appwidget.updateAll
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.layout.width
import androidx.glance.semantics.contentDescription
import androidx.glance.semantics.semantics
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextDecoration
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import com.trew.dotlook.core.DataEvents
import com.trew.dotlook.core.R
import com.trew.dotlook.core.data
import com.trew.dotlook.core.settings
import com.trew.dotlook.design.DotFont
import com.trew.dotlook.design.Glyphs
import com.trew.dotlook.design.Look
import com.trew.dotlook.design.Palette
import android.graphics.Canvas
import android.graphics.Paint

/** The scrolling widgets. Glance builds these from composables, much like normal Compose screens. */
object ListWidgets {
    suspend fun update(c: Context) { NotesGlance().updateAll(c); TodoGlance().updateAll(c) }
}

class NotesWidget : GlanceAppWidgetReceiver() { override val glanceAppWidget = NotesGlance() }
class TodoWidget : GlanceAppWidgetReceiver() { override val glanceAppWidget = TodoGlance() }

private fun companion(c: Context, link: String) =
    Intent().setClassName(c.packageName, "com.trew.dotlook.companion.CompanionActivity").setData(Uri.parse("dotlook:$link")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

private fun color(value: Int) = ColorProvider(Color(value))

@Composable
private fun Frame(title: Int, addLink: String, p: Palette, content: @Composable () -> Unit) {
    val c = LocalContext.current
    Column(GlanceModifier.fillMaxSize().background(Color(p.surface)).cornerRadius(c.settings.now(Look.RADIUS).dp).padding(16.dp)) {
        Row(GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Image(ImageProvider(title(c, c.getString(title), p)), c.getString(title), GlanceModifier.height(16.dp))
            Spacer(GlanceModifier.defaultWeight())
            Image(ImageProvider(icon(c, "add", p.accent)), c.getString(R.string.add), GlanceModifier.size(40.dp).padding(8.dp).clickable(actionStartActivity(companion(c, addLink))))
        }
        content()
    }
}

private fun title(c: Context, text: String, p: Palette) = (3 * c.resources.displayMetrics.density).let { pitch ->
    DotFont.load(c)
    createBitmap((DotFont.width(text) * pitch).toInt().coerceAtLeast(1), (7 * pitch).toInt()).also { DotFont.draw(Canvas(it), text, 0f, 0f, pitch, c.settings.now(Look.DOT), Paint(Paint.ANTI_ALIAS_FLAG).apply { color = p.text }) }
}

private fun icon(c: Context, name: String, color: Int) = (28 * c.resources.displayMetrics.density).let { s ->
    Glyphs.load(c); createBitmap(s.toInt(), s.toInt()).also { Glyphs.draw(Canvas(it), name, 0f, 0f, s, color) }
}

class NotesGlance : GlanceAppWidget() {
    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val dao = context.data.notes()
        provideContent {
            val notes by dao.notes().collectAsState(emptyList())
            val p = Look.palette(context, context.settings)
            Frame(R.string.wi_notes, "notes/new", p) {
                if (notes.isEmpty()) Text(context.getString(R.string.notes_empty), style = TextStyle(color(p.dim), 14.sp))
                LazyColumn(GlanceModifier.fillMaxSize()) {
                    items(notes, { it.id }) { n ->
                        Column(GlanceModifier.fillMaxWidth().padding(vertical = 7.dp).clickable(actionStartActivity(companion(context, "notes/${n.id}")))) {
                            Text(n.text.lineSequence().first(), style = TextStyle(color(p.text), 15.sp, FontWeight.Medium), maxLines = 1)
                            n.text.lines().drop(1).firstOrNull { it.isNotBlank() }?.let { Text(it, style = TextStyle(color(p.dim), 13.sp), maxLines = 1) }
                        }
                    }
                }
            }
        }
    }
}

class TodoGlance : GlanceAppWidget() {
    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val dao = context.data.notes()
        provideContent {
            val todos by dao.todos().collectAsState(emptyList())
            val p = Look.palette(context, context.settings)
            Frame(R.string.wi_todo, "todo/new", p) {
                if (todos.isEmpty()) Text(context.getString(R.string.todo_empty), style = TextStyle(color(p.dim), 14.sp))
                LazyColumn(GlanceModifier.fillMaxSize()) {
                    items(todos, { it.id }) { t ->
                        val state = context.getString(if (t.done) R.string.todo_done else R.string.todo_open)
                        Row(GlanceModifier.fillMaxWidth().height(44.dp).semantics { contentDescription = "${t.text}, $state" }
                            .clickable(actionRunCallback<ToggleTodo>(actionParametersOf(ToggleTodo.ID to t.id))), verticalAlignment = Alignment.CenterVertically) {
                            Image(ImageProvider(icon(context, if (t.done) "todo" else "ring", if (t.done) p.dim else p.text)), null, GlanceModifier.size(22.dp))
                            Spacer(GlanceModifier.width(12.dp))
                            Text(t.text, style = TextStyle(color(if (t.done) p.dim else p.text), 15.sp, textDecoration = if (t.done) TextDecoration.LineThrough else null), maxLines = 1)
                        }
                    }
                }
            }
        }
    }
}

class ToggleTodo : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        parameters[ID]?.let { context.data.notes().toggle(it) }
        DataEvents.send(context, DataEvents.NOTES)
    }
    companion object { val ID = ActionParameters.Key<Long>("id") }
}
