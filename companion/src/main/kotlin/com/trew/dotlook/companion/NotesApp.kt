package com.trew.dotlook.companion

import android.content.Intent
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.Lifecycle
import com.trew.dotlook.core.*
import com.trew.dotlook.core.Note
import com.trew.dotlook.design.*
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.ZoneId
import com.trew.dotlook.core.R as Core

/** [open] is a note id or "new"; for the to-do list "new" puts the cursor into the field. */
@Composable
fun NotesApp(todo: Boolean, open: String, onBack: () -> Unit) {
    var tasks by rememberSaveable { mutableStateOf(todo) }
    // 0 = new note, -1 = list
    var id by rememberSaveable { mutableLongStateOf(if (todo) -1 else if (open == "new") 0 else open.toLongOrNull() ?: -1) }
    val direct = remember { id >= 0 }
    if (id >= 0) { NoteEditor(id) { if (direct) onBack() else id = -1 }; return }

    val context = LocalContext.current; val dao = remember { context.data.notes() }
    val notes by dao.notes().collectAsState(null); val todos by dao.todos().collectAsState(null)
    var query by rememberSaveable { mutableStateOf("") }
    DotScreen(stringResource(if (tasks) Core.string.wi_todo else Core.string.wi_notes), onBack,
        actions = { if (!tasks) DotIconButton("add", stringResource(Core.string.add)) { id = 0 } },
        footer = { DotSegmented(listOf(false to stringResource(Core.string.wi_notes), true to stringResource(Core.string.wi_todo)), tasks) { tasks = it } }) {
        if (tasks) {
            item { NewTask(open == "new" && todo) }
            if (todos?.isEmpty() == true) item { DotEmpty("todo", stringResource(Core.string.todo_none)) }
            todos?.forEach { t -> item(key = "t${t.id}") { TaskRow(t) } }
            if (todos?.any { it.done } == true) item { DotButton(stringResource(Core.string.clear_done), Modifier.fillMaxWidth(), "trash", primary = false) { change(context) { dao.clearDone() } } }
        } else {
            if ((notes?.size ?: 0) > 5) item { DotField(query, { query = it }, stringResource(Core.string.search), glyph = "search") }
            if (notes?.isEmpty() == true) item { DotEmpty("note", stringResource(Core.string.notes_empty), stringResource(Core.string.add)) { id = 0 } }
            notes?.filter { it.text.contains(query, true) }?.forEach { n -> item(key = n.id) {
                DotCard(Modifier.press { id = n.id }) {
                    Row { DotText(n.text.trim().lineSequence().first(), Modifier.weight(1f), Type.strong, maxLines = 2); if (n.pinned) GlyphIcon("pin", size = 18.dp, color = Dot.look.accent) }
                    n.text.trim().lines().drop(1).filter { it.isNotBlank() }.take(3).joinToString("\n").ifEmpty { null }?.let { DotText(it, color = Dot.look.dim, maxLines = 3) }
                    DotText(Instant.ofEpochMilli(n.time).atZone(ZoneId.systemDefault()).format(day("dMMM")), Modifier.padding(top = 6.dp), Type.small, Dot.look.dim)
                }
            } }
        }
    }
}

/** Saves in AppScope, so closing the page cannot stop it, and refreshes the widgets. */
internal fun change(c: android.content.Context, block: suspend () -> Unit) { val app = c.applicationContext; AppScope.launch { block(); DataEvents.send(app, DataEvents.NOTES) } }

@Composable
internal fun NewTask(focus: Boolean = false, onAdded: () -> Unit = {}) {
    val context = LocalContext.current
    var text by rememberSaveable { mutableStateOf("") }
    val requester = remember { FocusRequester() }
    fun add() { val t = text.trim(); if (t.isNotEmpty()) { change(context) { context.data.notes().save(Todo(text = t, time = System.currentTimeMillis())) }; text = ""; onAdded() } }
    DotField(text, { text = it }, stringResource(Core.string.new_task), Modifier.focusRequester(requester), "todo", keyboard = KeyboardOptions(KeyboardCapitalization.Sentences, imeAction = ImeAction.Done), actions = KeyboardActions(onDone = { add() })) {
        if (text.isNotBlank()) DotIconButton("add", stringResource(Core.string.add), size = 40.dp) { add() }
    }
    if (focus) LaunchedEffect(Unit) { runCatching { requester.requestFocus() } }
}

@Composable
private fun TaskRow(t: Todo) {
    val context = LocalContext.current; val dao = remember { context.data.notes() }
    val look = Dot.look
    DotCard(Modifier.press(onClick = { change(context) { dao.toggle(t.id) } }), padding = 10) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Spacer(Modifier.width(8.dp))
            GlyphIcon(if (t.done) "todo" else "ring", Modifier.semanticsLabel(stringResource(if (t.done) Core.string.todo_done else Core.string.todo_open), t.done), color = if (t.done) look.dim else look.text)
            Spacer(Modifier.width(14.dp))
            DotText(t.text, Modifier.weight(1f), if (t.done) Type.body.copy(textDecoration = TextDecoration.LineThrough) else Type.body, if (t.done) look.dim else look.text)
            DotIconButton("close", stringResource(Core.string.delete), size = 44.dp) { change(context) { dao.deleteTodo(t.id) } }
        }
    }
}

@Composable
private fun NoteEditor(start: Long, onBack: () -> Unit) {
    val context = LocalContext.current; val dao = remember { context.data.notes() }
    // A new note gets its number here and not from the database, so a rotation in the middle cannot save it twice.
    val id = rememberSaveable { if (start == 0L) System.currentTimeMillis() else start }
    var text by rememberSaveable { mutableStateOf<String?>(if (start == 0L) "" else null) }
    var pinned by rememberSaveable { mutableStateOf(false) }
    var saved by rememberSaveable { mutableStateOf("") }
    var deleting by remember { mutableStateOf(false) }
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) {
        if (text == null) dao.note(start).let { text = it?.text.orEmpty(); saved = text!!; pinned = it?.pinned == true }
        if (start == 0L) runCatching { focus.requestFocus() }
    }
    fun save() {
        val now = text ?: return
        if (now == saved || (now.isBlank() && saved.isEmpty())) return
        saved = now
        val note = Note(id, now, System.currentTimeMillis(), pinned)
        // An emptied note is removed, so no blank rows pile up.
        change(context) { if (now.isBlank()) dao.deleteNote(note.id) else dao.save(note) }
    }
    LifecycleEventEffect(Lifecycle.Event.ON_PAUSE) { save() }
    fun leave() { save(); onBack() }
    BackHandler { leave() }
    DotScreen(stringResource(Core.string.note), ::leave, actions = {
        DotIconButton("pin", stringResource(Core.string.pin), active = pinned) { pinned = !pinned; val p = pinned; change(context) { dao.note(id)?.let { dao.save(it.copy(pinned = p)) } } }
        Spacer(Modifier.width(8.dp))
        DotIconButton("share", stringResource(Core.string.share)) { context.openSafely(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text.orEmpty()), null)) }
        Spacer(Modifier.width(8.dp))
        DotIconButton("trash", stringResource(Core.string.delete)) { deleting = true }
    }) {
        item { DotField(text.orEmpty(), { text = it }, stringResource(Core.string.note_hint), Modifier.focusRequester(focus).heightIn(min = 320.dp), singleLine = false, keyboard = KeyboardOptions(KeyboardCapitalization.Sentences)) }
    }
    if (deleting) ConfirmDialog(stringResource(Core.string.delete), stringResource(Core.string.note_delete), stringResource(Core.string.delete), danger = true, onDismiss = { deleting = false }) {
        deleting = false; text = null; val gone = id; if (gone > 0) change(context) { dao.deleteNote(gone) }; onBack()
    }
}
