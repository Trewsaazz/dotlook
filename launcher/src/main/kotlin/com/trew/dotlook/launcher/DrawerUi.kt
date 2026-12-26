package com.trew.dotlook.launcher

import android.content.Intent
import android.net.Uri
import android.provider.ContactsContract
import android.provider.Settings
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.trew.dotlook.core.Calc
import com.trew.dotlook.core.Permission
import com.trew.dotlook.core.asSet
import com.trew.dotlook.core.asState
import com.trew.dotlook.core.settings
import com.trew.dotlook.design.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import com.trew.dotlook.core.R as Core

/** Pages of the system settings that search can open. */
private val SYSTEM_PAGES = listOf(
    Core.string.s_wifi to Settings.ACTION_WIFI_SETTINGS, Core.string.s_bluetooth to Settings.ACTION_BLUETOOTH_SETTINGS,
    Core.string.s_display to Settings.ACTION_DISPLAY_SETTINGS, Core.string.s_sound to Settings.ACTION_SOUND_SETTINGS,
    Core.string.s_battery to Intent.ACTION_POWER_USAGE_SUMMARY, Core.string.s_storage to Settings.ACTION_INTERNAL_STORAGE_SETTINGS,
    Core.string.s_location to Settings.ACTION_LOCATION_SOURCE_SETTINGS, Core.string.s_security to Settings.ACTION_SECURITY_SETTINGS,
    Core.string.s_apps to Settings.ACTION_APPLICATION_SETTINGS, Core.string.s_date to Settings.ACTION_DATE_SETTINGS,
    Core.string.s_language to Settings.ACTION_LOCALE_SETTINGS, Core.string.s_accessibility to Settings.ACTION_ACCESSIBILITY_SETTINGS,
    Core.string.s_developer to Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS, Core.string.s_nfc to Settings.ACTION_NFC_SETTINGS,
    Core.string.s_data to Settings.ACTION_DATA_USAGE_SETTINGS, Core.string.s_vpn to Settings.ACTION_VPN_SETTINGS,
    Core.string.s_keyboard to Settings.ACTION_INPUT_METHOD_SETTINGS, Core.string.s_about to Settings.ACTION_DEVICE_INFO_SETTINGS,
    Core.string.s_home to Settings.ACTION_HOME_SETTINGS, Core.string.s_all to Settings.ACTION_SETTINGS,
)

@Composable
fun Drawer(activity: LauncherActivity, all: List<App>, modifier: Modifier, placed: List<Item>, close: () -> Unit) {
    val look = Dot.look
    val state = activity.home
    val hiddenText by HomePrefs.HIDDEN.asState()
    val columns by HomePrefs.DRAWER_COLS.asState()
    val showCategories by HomePrefs.DRAWER_CATEGORIES.asState()
    val suggest by HomePrefs.SUGGEST.asState()
    val hidden = remember(hiddenText) { hiddenText.asSet() }
    var query by remember { mutableStateOf("") }
    var category by remember { mutableIntStateOf(-1) }
    var work by remember { mutableStateOf(false) }
    val hasWork = all.any { it.work }
    val visible = remember(all, hidden, category, work) { all.filter { it.id !in hidden && it.work == (work && hasWork) && (category < 0 || it.category in CATEGORIES[category].second) } }
    val grid = rememberLazyGridState()
    val scope = rememberCoroutineScope()
    val focus = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current
    val focusManager = LocalFocusManager.current
    LaunchedEffect(state.searchFocus) { if (state.searchFocus) { delay(150); focus.requestFocus(); keyboard?.show() } else { focusManager.clearFocus(); keyboard?.hide() } }
    LaunchedEffect(state.drawer.value == 0f) { if (state.drawer.value == 0f) { query = ""; category = -1 } }

    // Pulling down when the list is already at the top closes the drawer, following the finger.
    val pull = remember {
        object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                if (state.drawer.value >= 1f || available.y >= 0 || source != NestedScrollSource.UserInput) return Offset.Zero
                scope.launch { state.drawer.snapTo((state.drawer.value - available.y / 1400f).coerceIn(0f, 1f)) }
                return available
            }
            override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
                if (available.y <= 0 || source != NestedScrollSource.UserInput) return Offset.Zero
                scope.launch { state.drawer.snapTo((state.drawer.value - available.y / 1400f).coerceIn(0f, 1f)) }
                return available
            }
            override suspend fun onPreFling(available: Velocity): Velocity {
                if (state.drawer.value >= 1f) return Velocity.Zero
                if (state.drawer.value < 0.85f || available.y > 1500) close() else state.drawer.animateTo(1f, look.move())
                return available
            }
        }
    }
    fun open(app: App) { activity.apps.launch(app); scope.launch { delay(400); state.drawer.snapTo(0f) } }

    Column(modifier.background(look.background.copy(alpha = look.glass?.veil ?: HomePrefs.DRAWER_BACK.asState().value)).safeDrawingPadding().imePadding().padding(horizontal = 14.dp)) {
        Spacer(Modifier.height(8.dp))
        var first: (() -> Unit)? = null
        DotField(query, { query = it }, stringResource(Core.string.search_all), Modifier.focusRequester(focus), "search",
            keyboard = KeyboardOptions(imeAction = ImeAction.Go), actions = KeyboardActions(onGo = { first?.invoke() })) {
            if (query.isNotEmpty()) DotIconButton("close", stringResource(Core.string.clear), size = 36.dp) { query = "" }
        }
        if (query.isNotBlank()) {
            Results(activity, all.filter { it.id !in hidden }, query, { first = it }, ::open)
            return@Column
        }
        if (hasWork) Row(Modifier.padding(top = 10.dp), Arrangement.spacedBy(8.dp)) {
            DotChip(stringResource(Core.string.personal), !work) { work = false }
            DotChip(stringResource(Core.string.work), work, glyph = "suitcase") { work = true }
            if (work) { var paused by remember { mutableStateOf(activity.apps.workPaused()) }; DotChip(stringResource(Core.string.work_pause), paused, glyph = "pause") { paused = !paused; activity.apps.pauseWork(paused) } }
        }
        if (showCategories && !work) Row(Modifier.padding(top = 10.dp).horizontalScroll(rememberScrollState()), Arrangement.spacedBy(8.dp)) {
            DotChip(stringResource(Core.string.all), category < 0) { category = -1 }
            CATEGORIES.forEachIndexed { i, (glyph, _) -> DotChip(categoryName(i), category == i, glyph = glyph) { category = if (category == i) -1 else i } }
        }
        val suggested = remember(all, state.drawer.value > 0f) { if (suggest) activity.apps.suggestions(columns).filter { it.id !in hidden } else emptyList() }
        Row(Modifier.weight(1f).padding(top = 10.dp)) {
            LazyVerticalGrid(GridCells.Fixed(columns), Modifier.weight(1f).fillMaxHeight().nestedScroll(pull), grid, contentPadding = PaddingValues(bottom = 16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (suggested.size == columns && category < 0 && !work) {
                    items(suggested, { "s" + it.id }) { DrawerApp(activity, it, 54.dp) { open(it) } }
                    item(key = "line", span = { GridItemSpan(maxLineSpan) }) { Box(Modifier.fillMaxWidth().padding(vertical = 4.dp).height(1.dp).background(look.line)) }
                }
                items(visible, { it.id }, contentType = { 0 }) { DrawerApp(activity, it, 54.dp) { open(it) } }
                if (visible.isEmpty()) item(span = { GridItemSpan(maxLineSpan) }) { DotEmpty("grid", stringResource(Core.string.no_apps_here)) }
            }
            if (visible.size > 24) Letters(visible) { i -> scope.launch { grid.scrollToItem(i + if (suggested.size == columns && category < 0 && !work) columns + 1 else 0) } }
        }
    }
}

@Composable
private fun categoryName(i: Int) = stringResource(listOf(Core.string.c_social, Core.string.c_media, Core.string.c_photo, Core.string.c_maps, Core.string.c_work, Core.string.c_games)[i])

@Composable
private fun DrawerApp(activity: LauncherActivity, app: App, size: Dp, onClick: () -> Unit) {
    val hit = Hit.InDrawer(app.id)
    ForgetArea(activity.home, hit)
    val options = stringResource(Core.string.options)
    IconCell(Modifier.area(activity.home, hit).semantics { customActions = listOf(CustomAccessibilityAction(options) { activity.home.menu = hit; true }) },
        app.label, true, Dot.look.text, onClick) { AppFace(app.id, app.work, size, activity.refresh) }
}

/** Letter strip for fast scrolling. TalkBack users have search, so it is hidden from them. */
@Composable
private fun Letters(apps: List<App>, jump: (Int) -> Unit) {
    val index = remember(apps) { apps.withIndex().distinctBy { (_, a) -> letter(a) }.map { letter(it.value) to it.index } }
    val feedback = rememberFeedback()
    var current by remember { mutableIntStateOf(-1) }
    fun at(y: Float, h: Int) { val i = (y / h * index.size).toInt().coerceIn(0, index.lastIndex); if (i != current) { current = i; feedback.play(Tick.STEP); jump(index[i].second) } }
    val live by rememberUpdatedState(::at)
    Column(Modifier.width(26.dp).fillMaxHeight().padding(vertical = 8.dp).clearAndSetSemantics { }
        .pointerInput(Unit) { detectTapGestures { live(it.y, size.height); current = -1 } }
        .pointerInput(Unit) { detectVerticalDragGestures(onDragEnd = { current = -1 }, onDragCancel = { current = -1 }) { c, _ -> live(c.position.y, size.height) } },
        Arrangement.SpaceEvenly, Alignment.CenterHorizontally) {
        index.forEachIndexed { i, (l, _) -> DotText(l, style = Type.small.copy(fontSize = 11.sp, lineHeight = 12.sp), color = if (i == current) Dot.look.accent else Dot.look.dim) }
    }
}
private fun letter(a: App) = a.plain.firstOrNull()?.takeIf { it.isLetter() }?.uppercase() ?: "#"

private data class Person(val name: String, val uri: Uri)

/** Apps, a calculation, contacts, settings pages and the web, best match first. Enter opens the first one. */
@Composable
private fun Results(activity: LauncherActivity, all: List<App>, query: String, first: ((() -> Unit)?) -> Unit, open: (App) -> Unit) {
    val q = query.trim().plain()
    val apps = remember(all, q) { all.mapNotNull { a -> score(a.plain, q)?.let { it to a } }.sortedBy { it.first }.map { it.second }.take(8) }
    val sum = remember(query) { if (Calc.looksLikeSum(query)) Calc.eval(query)?.let(Calc::format) else null }
    val pages = SYSTEM_PAGES.map { (s, action) -> stringResource(s) to action }.filter { score(it.first.plain(), q) != null }.take(4)
    val canContacts = onEachResume { Permission.CONTACTS.granted(it) }
    val people by produceState(emptyList<Person>(), q, canContacts) { value = if (canContacts && q.length > 1) withContext(Dispatchers.IO) { people(activity, query.trim()) } else emptyList() }
    fun web() { activity.openSafely(Intent(Intent.ACTION_VIEW, Uri.parse(activity.settings.now(HomePrefs.WEB) + Uri.encode(query.trim())))) }
    first(when { sum != null -> null; apps.isNotEmpty() -> ({ open(apps[0]) }); else -> ({ web() }) })
    LazyVerticalGrid(GridCells.Fixed(4), Modifier.fillMaxSize().padding(top = 12.dp), contentPadding = PaddingValues(bottom = 20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        val wide: androidx.compose.foundation.lazy.grid.LazyGridItemSpanScope.() -> GridItemSpan = { GridItemSpan(maxLineSpan) }
        if (sum != null) item(span = wide) { DotCard { DotText(query, color = Dot.look.dim); DotText("= $sum", style = Type.display) } }
        items(apps, { it.id }) { DrawerApp(activity, it, 54.dp) { open(it) } }
        items(people, { it.uri.toString() }, span = { GridItemSpan(maxLineSpan) }) { p -> NavRow(p.name, stringResource(Core.string.wi_contacts), "person") { activity.openSafely(Intent(Intent.ACTION_VIEW, p.uri)) } }
        items(pages, { it.second }, span = { GridItemSpan(maxLineSpan) }) { (name, action) -> NavRow(name, stringResource(Core.string.settings), "settings") { activity.openSafely(Intent(action)) } }
        item(span = wide) { NavRow(stringResource(Core.string.search_web, query.trim()), glyph = "browser", onClick = ::web) }
        if (!canContacts) item(span = wide) { NavRow(stringResource(Core.string.search_contacts_too), glyph = "contacts") { activity.openSafely(settingsRoute(activity, "permissions")) } }
    }
}

fun settingsRoute(activity: LauncherActivity, route: String): Intent = Intent().setClassName(activity, "com.trew.dotlook.MainActivity").putExtra("route", route)

private fun people(activity: LauncherActivity, q: String): List<Person> = runCatching {
    val uri = Uri.withAppendedPath(ContactsContract.Contacts.CONTENT_FILTER_URI, Uri.encode(q))
    activity.contentResolver.query(uri, arrayOf(ContactsContract.Contacts._ID, ContactsContract.Contacts.LOOKUP_KEY, ContactsContract.Contacts.DISPLAY_NAME), null, null, null)?.use { c ->
        generateSequence { if (c.moveToNext()) Person(c.getString(2).orEmpty(), ContactsContract.Contacts.getLookupUri(c.getLong(0), c.getString(1))) else null }.take(4).toList()
    }.orEmpty()
}.getOrDefault(emptyList())
