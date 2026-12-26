package com.trew.dotlook.launcher

import android.view.WindowManager
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.Canvas
import androidx.compose.ui.draw.blur
import androidx.compose.ui.text.TextStyle
import android.os.Bundle
import android.util.SizeF
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerInputScope
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.graphics.drawable.toBitmap
import androidx.core.view.WindowCompat
import com.trew.dotlook.core.Notices
import com.trew.dotlook.core.asState
import com.trew.dotlook.core.settings
import com.trew.dotlook.design.*
import com.trew.dotlook.icons.AppIcon
import com.trew.dotlook.widgets.WidgetConfig
import com.trew.dotlook.widgets.WidgetKind
import com.trew.dotlook.widgets.Widgets
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.abs
import kotlin.math.floor
import com.trew.dotlook.core.R as Core

/** What a long press can grab. */
sealed interface Hit {
    data class Placed(val id: Long) : Hit
    data class InFolder(val folder: Long, val app: String) : Hit
    data class InDrawer(val app: String) : Hit
}

class Drag(val item: Item, val from: Hit, start: Offset) { var pos by mutableStateOf(start) }

/** Everything the home screen shows that is not saved. */
class HomeState {
    val drawer = Animatable(0f) // 0 closed, 1 open
    var searchFocus by mutableStateOf(false)
    var folder by mutableStateOf<Long?>(null)
    var menu by mutableStateOf<Hit?>(null)
    var drag by mutableStateOf<Drag?>(null)
    var resizing by mutableStateOf<Long?>(null)
    var options by mutableStateOf(false)
    var widgets by mutableStateOf(false)
    var request by mutableStateOf<String?>(null) // from outside: HOME, DRAWER, SEARCH
    var page = 0
    var grid = Rect.Zero
    var dock = Rect.Zero
    val areas = HashMap<Hit, Rect>()

    /** Tidy up when leaving, so coming back shows a clean home screen. */
    fun closeSoon() { menu = null; drag = null; resizing = null }

    fun hit(at: Offset): Hit? = areas.entries.filter { (h, r) ->
        at in r && when (h) {
            is Hit.InDrawer -> drawer.value > 0.9f && folder == null
            is Hit.InFolder -> folder == h.folder
            is Hit.Placed -> drawer.value < 0.1f && folder == null
        }
    }.minByOrNull { it.value.width * it.value.height }?.key
}

/** Remembers where something is on screen, so the gesture code can find it. */
fun Modifier.area(state: HomeState, hit: Hit): Modifier = onGloballyPositioned { state.areas[hit] = it.boundsInRoot() }

@Composable
fun ForgetArea(state: HomeState, hit: Hit) = DisposableEffect(hit) { onDispose { state.areas.remove(hit) } }

@Composable
fun HomeRoot(activity: LauncherActivity) {
    val state = activity.home
    val store = activity.homeStore
    val apps = activity.apps
    val layout by store.layout.collectAsState()
    val all by apps.all.collectAsState()
    val scope = rememberCoroutineScope()
    val feedback = rememberFeedback()
    val look = Dot.look
    val l = layout ?: return
    val pager = rememberPagerState { l.pages + if (state.drag != null) 1 else 0 }
    LaunchedEffect(pager.currentPage) { state.page = pager.currentPage }

    fun drawer(open: Boolean) = scope.launch { state.drawer.animateTo(if (open) 1f else 0f, look.move(260)); if (!open) state.searchFocus = false }
    LaunchedEffect(state.request) {
        val what = state.request ?: return@LaunchedEffect
        state.request = null
        when (what) {
            "HOME" -> {
                val busy = state.drawer.value > 0 || state.folder != null || state.widgets || state.options
                state.folder = null; state.widgets = false; state.options = false; state.menu = null; state.resizing = null
                drawer(false); if (!busy) scope.launch { pager.animateScrollToPage(0) }
            }
            else -> { state.folder = null; state.widgets = false; state.searchFocus = what == "SEARCH"; drawer(true) }
        }
    }
    BackHandler { // a home screen never closes
        when {
            state.resizing != null -> state.resizing = null
            state.folder != null -> state.folder = null
            state.widgets -> state.widgets = false
            state.drawer.value > 0 -> drawer(false)
        }
    }
    val covered = state.drawer.value > 0.5f || state.widgets
    val lightBars = if (covered) !look.palette.dark else activity.darkText
    LaunchedEffect(lightBars) { WindowCompat.getInsetsController(activity.window, activity.window.decorView).run { isAppearanceLightStatusBars = lightBars; isAppearanceLightNavigationBars = lightBars } }

    // The whole button counts, which reaches a little into the first row.
    val removeBelow = with(LocalDensity.current) { 30.dp.toPx() }
    fun removing(d: Drag) = d.pos.y < state.grid.top + removeBelow

    /** Cell under the finger for the item being dragged. */
    fun target(d: Drag): Triple<Int, Int, Int>? {
        if (d.pos in state.dock) return Triple(DOCK, ((d.pos.x - state.dock.left) / state.dock.width * l.dock).toInt().coerceIn(0, l.dock - 1), 0)
        if (removing(d) || d.pos !in state.grid) return null
        fun cell(at: Float, size: Float, n: Int, span: Int) = floor(at / size * n - (span - 1) / 2f).toInt().coerceIn(0, (n - span).coerceAtLeast(0))
        return Triple(pager.currentPage, cell(d.pos.x - state.grid.left, state.grid.width, l.cols, d.item.w), cell(d.pos.y - state.grid.top, state.grid.height, l.rows, d.item.h))
    }

    fun drop(d: Drag) {
        val to = target(d)
        val removeZone = removing(d)
        store.edit { now ->
            when (val from = d.from) {
                is Hit.Placed -> if (removeZone) now.remove(from.id) else if (to == null) now else now.drop(now.find(from.id) ?: return@edit now, to.first, to.second, to.third)
                is Hit.InFolder -> if (to == null && !removeZone) now else now.takeOut(from.folder, from.app).let { out ->
                    if (removeZone) out else out.drop(d.item.copy(id = out.nextId()), to!!.first, to.second, to.third)
                }
                is Hit.InDrawer -> if (to == null) now else now.drop(d.item.copy(id = now.nextId()), to.first, to.second, to.third)
            }.clean()
        }
    }

    // While dragging, holding at the left or right edge turns the page.
    val edge by remember { derivedStateOf { state.drag?.let { if (it.pos.x < 90f) -1 else if (it.pos.x > state.grid.right - 60f && state.grid.right > 0) 1 else 0 } ?: 0 } }
    LaunchedEffect(edge) { while (edge != 0) { delay(600); pager.animateScrollToPage((pager.currentPage + edge).coerceIn(0, pager.pageCount - 1)); feedback.play(Tick.STEP) } }

    val gestures = remember(activity) {
        GestureHost(
            begin = { hit, at ->
                val locked = activity.settings.now(HomePrefs.LOCKED)
                val item = when (hit) {
                    is Hit.Placed -> store.layout.value?.find(hit.id)
                    is Hit.InFolder -> Item(0, Kind.APP, key = hit.app)
                    is Hit.InDrawer -> Item(0, Kind.APP, key = hit.app)
                }
                if (locked) Toast.makeText(activity, activity.getString(Core.string.home_is_locked), Toast.LENGTH_SHORT).show()
                if (item != null && !locked) { state.drag = Drag(item, hit, at); state.folder = null; if (hit is Hit.InDrawer) drawer(false) }
            },
            hold = { feedback.play(Tick.HEAVY) },
            menu = { hit -> if (hit == null) state.options = true else state.menu = hit },
            swipe = { two, down -> activity.gesture(activity.settings.now(if (!down) HomePrefs.UP else if (two) HomePrefs.TWO_DOWN else HomePrefs.DOWN)) },
            doubleTap = { activity.gesture(activity.settings.now(HomePrefs.DOUBLE)) },
            drawer = { p -> scope.launch { state.drawer.snapTo(p) } },
            settle = { open -> drawer(open) },
        )
    }

    Box(Modifier.fillMaxSize().pointerInput(gestures) { gestures.run { listen(state, activity) { state.drag?.let { d -> state.drag = null; drop(d) } } } }) {
        val textColor = if (activity.darkText) Color(0xFF111111) else Color.White
        val landscape = LocalConfiguration.current.run { screenWidthDp > screenHeightDp && screenHeightDp < 600 }
        val progress = state.drawer.value
        val dim by HomePrefs.DIM.asState()
        if (dim > 0f) Box(Modifier.fillMaxSize().background((if (activity.darkText) Color.White else Color.Black).copy(alpha = dim)))
        HomeBlur(activity, progress > 0.02f || state.folder != null)
        val sharp by animateDpAsState(if (state.folder != null && look.glass != null) 14.dp else 0.dp, look.move(), label = "blur")
        Box(Modifier.fillMaxSize().graphicsLayer { alpha = (1 - progress * 1.6f).coerceIn(0f, 1f); scaleX = 1 - progress * 0.05f; scaleY = scaleX }.then(if (sharp > 0.dp) Modifier.blur(sharp) else Modifier)) {
            val pages: @Composable (Modifier) -> Unit = { m -> Pages(m, activity, l, all, pager, textColor, landscape) }
            if (landscape) Row(Modifier.fillMaxSize().safeDrawingPadding()) { pages(Modifier.weight(1f).fillMaxHeight()); Dock(activity, l, all, textColor, vertical = true) }
            else Column(Modifier.fillMaxSize().safeDrawingPadding()) { pages(Modifier.weight(1f).fillMaxWidth()); Dock(activity, l, all, textColor, vertical = false) }
        }
        if (progress > 0f) Drawer(activity, all, Modifier.fillMaxSize().graphicsLayer { translationY = (1 - progress) * size.height * 0.35f; alpha = (progress * 1.8f - 0.3f).coerceIn(0f, 1f) }, l.items) { drawer(false) }
        state.folder?.let { id -> l.find(id)?.let { FolderView(activity, it, all) } ?: run { state.folder = null } }
        if (state.widgets) WidgetPicker(activity, l) { state.widgets = false }
        state.drag?.let { d ->
            val density = LocalDensity.current
            val to = target(d)
            if (to != null && to.first != DOCK) {
                val cw = state.grid.width / l.cols; val ch = state.grid.height / l.rows
                Box(Modifier.offset { IntOffset((state.grid.left + to.second * cw).toInt(), (state.grid.top + to.third * ch).toInt()) }
                    .size(with(density) { (cw * d.item.w).toDp() }, with(density) { (ch * d.item.h).toDp() }).padding(4.dp).border(2.dp, textColor.copy(alpha = 0.6f), look.shape(0.8f)))
            }
            Row(Modifier.fillMaxWidth().statusBarsPadding().padding(top = 2.dp), Arrangement.Center) {
                val hot = removing(d)
                Row(Modifier.clip(CircleShape).background(if (hot) look.accent else look.raised).padding(horizontal = 20.dp, vertical = 9.dp), verticalAlignment = Alignment.CenterVertically) {
                    GlyphIcon("close", size = 16.dp, color = if (hot) onColor(look.accent) else look.text); Spacer(Modifier.width(8.dp))
                    DotText(stringResource(if (d.from is Hit.InDrawer) Core.string.cancel else Core.string.remove), style = Type.small, color = if (hot) onColor(look.accent) else look.text)
                }
            }
            Box(Modifier.offset { IntOffset((d.pos.x - 40.dp.toPx()).toInt(), (d.pos.y - 48.dp.toPx()).toInt()) }.size(80.dp).alpha(0.92f), Alignment.Center) {
                when (d.item.kind) {
                    Kind.APP -> AppIcon(d.item.key, 64.dp)
                    Kind.FOLDER -> FolderPlate(d.item, 64.dp)
                    else -> Box(Modifier.size(72.dp).clip(look.shape(0.7f)).background(look.surface), Alignment.Center) { GlyphIcon("widget", size = 32.dp) }
                }
            }
        }
        state.menu?.let { ItemMenu(activity, it, l) { state.menu = null } }
        if (state.options) HomeOptions(activity) { state.options = false }
    }
}

/**
 * One gesture detector for the whole screen. It looks at touches before the icons and widgets do (the "Initial" pass)
 * and only takes over after a long press or a vertical swipe, so taps, widget buttons and page swipes work as usual.
 */
class GestureHost(
    val begin: (Hit, Offset) -> Unit, val hold: () -> Unit, val menu: (Hit?) -> Unit, val swipe: (Boolean, Boolean) -> Unit,
    val doubleTap: () -> Unit, val drawer: (Float) -> Unit, val settle: (Boolean) -> Unit,
) {
    private enum class First { UP, VERTICAL, OTHER }

    suspend fun PointerInputScope.listen(state: HomeState, activity: LauncherActivity, drop: () -> Unit) {
        var lastTap = 0L
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
            if (state.resizing != null || state.widgets) return@awaitEachGesture
            val slop = viewConfiguration.touchSlop * 1.2f
            val hit = state.hit(down.position)
            var two = false
            var last = down.position
            val first = withTimeoutOrNull(viewConfiguration.longPressTimeoutMillis) {
                var result: First? = null
                while (result == null) {
                    val e = awaitPointerEvent(PointerEventPass.Initial)
                    if (e.changes.size > 1) two = true
                    val c = e.changes.find { it.id == down.id }
                    if (c == null || !c.pressed) { result = First.UP; continue }
                    last = c.position
                    val d = c.position - down.position
                    if (d.getDistance() > slop) result = if (abs(d.y) > abs(d.x) * 1.4f) First.VERTICAL else First.OTHER
                }
                result
            }
            val atHome = state.drawer.value < 0.05f && state.folder == null
            when (first) {
                First.OTHER -> Unit
                First.UP -> if (hit == null && atHome) {
                    if (down.uptimeMillis - lastTap < 320) { lastTap = 0; doubleTap() } else lastTap = down.uptimeMillis
                }
                First.VERTICAL -> {
                    if (!atHome || (hit as? Hit.Placed)?.let { scrolls(activity, it.id, down.position, last.y < down.position.y) } == true) return@awaitEachGesture
                    val up = last.y < down.position.y
                    val follow = up && activity.settings.now(HomePrefs.UP) == "DRAWER"
                    val reach = size.height * 0.45f
                    var speed = 0f; var time = down.uptimeMillis
                    while (true) {
                        val e = awaitPointerEvent(PointerEventPass.Initial)
                        if (e.changes.size > 1) two = true
                        val c = e.changes.find { it.id == down.id }
                        e.changes.forEach { it.consume() }
                        if (c == null || !c.pressed) break
                        speed = (last.y - c.position.y) / (c.uptimeMillis - time).coerceAtLeast(1); time = c.uptimeMillis; last = c.position
                        if (follow) drawer(((down.position.y - last.y) / reach).coerceIn(0f, 1f))
                    }
                    val way = down.position.y - last.y
                    if (follow) settle(way > reach * 0.35f || speed > 0.7f) else if (abs(way) > slop * 3) swipe(two, !up)
                }
                null -> { // held still: a long press
                    if (hit == null && !atHome) return@awaitEachGesture
                    hold()
                    var dragging = false
                    while (true) {
                        val e = awaitPointerEvent(PointerEventPass.Initial)
                        val c = e.changes.find { it.id == down.id }
                        e.changes.forEach { it.consume() }
                        if (c == null) { state.drag = null; return@awaitEachGesture }
                        if (!c.pressed) break
                        if (!dragging && hit != null && (c.position - down.position).getDistance() > slop) { dragging = true; begin(hit, c.position) }
                        state.drag?.pos = c.position
                    }
                    if (dragging) drop() else menu(hit)
                }
            }
        }
    }

    /** True when the touched widget contains a list that can still move in this direction. */
    private fun scrolls(activity: LauncherActivity, id: Long, at: Offset, up: Boolean): Boolean {
        val view = activity.window.decorView.findViewWithTag<View>("item$id") ?: return false
        fun search(v: View): Boolean {
            val r = IntArray(2).also(v::getLocationInWindow)
            if (at.x < r[0] || at.x > r[0] + v.width || at.y < r[1] || at.y > r[1] + v.height) return false
            return v.canScrollVertically(if (up) 1 else -1) || v is ViewGroup && (0 until v.childCount).any { search(v.getChildAt(it)) }
        }
        return search(view)
    }
}

// ---------- pages ----------

@Composable
private fun Pages(modifier: Modifier, activity: LauncherActivity, l: Layout, all: List<App>, pager: PagerState, textColor: Color, landscape: Boolean) {
    val state = activity.home
    val transition by HomePrefs.TRANSITION.asState(); val margin by HomePrefs.MARGIN.asState(); val indicator by HomePrefs.INDICATOR.asState(); val lattice by HomePrefs.LATTICE.asState()
    Column(modifier) {
        HorizontalPager(pager, Modifier.weight(1f).fillMaxWidth().padding(horizontal = margin.dp).onGloballyPositioned { state.grid = it.boundsInRoot() }, userScrollEnabled = state.drag == null && state.resizing == null, beyondViewportPageCount = 1) { page ->
            BoxWithConstraints(Modifier.fillMaxSize().graphicsLayer {
                val away = (pager.currentPage - page) + pager.currentPageOffsetFraction
                when (transition) {
                    1 -> alpha = 1 - abs(away).coerceAtMost(1f)
                    2 -> { val s = 1 - abs(away).coerceAtMost(1f) * 0.2f; scaleX = s; scaleY = s; alpha = s }
                    3 -> { rotationY = -away * 40f; cameraDistance = 16 * density }
                }
            }) {
                val seen by remember(page) { derivedStateOf { pager.currentPage == page || pager.isScrollInProgress } }
                val cw = maxWidth / l.cols; val ch = maxHeight / l.rows
                if (lattice) Canvas(Modifier.fillMaxSize()) {
                    for (x in 0..l.cols) for (y in 0..l.rows) dot(textColor.copy(alpha = 0.35f), 1.4.dp.toPx(), Offset(size.width * x / l.cols, size.height * y / l.rows))
                }
                l.items.filter { it.page == page }.forEach { item ->
                    key(item.id) {
                        Box(Modifier.offset(cw * item.x, ch * item.y).size(cw * item.w, ch * item.h), Alignment.Center) { Placed(activity, item, all, cw * item.w, ch * item.h, textColor, !landscape, seen) }
                        if (state.resizing == item.id) ResizeFrame(activity, l, item, cw, ch)
                    }
                }
            }
        }
        val label = stringResource(Core.string.page_n_of_m, pager.currentPage + 1, pager.pageCount)
        Row(Modifier.fillMaxWidth().height(18.dp).semantics { contentDescription = label }, Arrangement.Center, Alignment.CenterVertically) {
            if (pager.pageCount > 1) when (indicator) {
                1 -> repeat(pager.pageCount) { i -> Box(Modifier.padding(horizontal = 2.dp).size(if (i == pager.currentPage) 26.dp else 14.dp, 3.dp).clip(CircleShape).background(if (i == pager.currentPage) Dot.look.accent else textColor.copy(alpha = 0.4f))) }
                2 -> MatrixText("${pager.currentPage + 1}/${pager.pageCount}", 11.dp, color = textColor, showOff = false, label = label)
                3 -> Unit
                else -> repeat(pager.pageCount) { i ->
                Box(Modifier.padding(3.dp).size(if (i == pager.currentPage) 7.dp else 5.dp).clip(CircleShape).background(textColor.copy(alpha = if (i == pager.currentPage) 1f else 0.4f)))
                }
            }
        }
    }
}

@Composable
private fun Dock(activity: LauncherActivity, l: Layout, all: List<App>, textColor: Color, vertical: Boolean) {
    val m = Modifier.onGloballyPositioned { activity.home.dock = it.boundsInRoot() }
    val margin by HomePrefs.MARGIN.asState(); val plate by HomePrefs.DOCK_PLATE.asState()
    // In landscape the dock stands on the right; its cells still count from the first one.
    BoxWithConstraints(if (vertical) m.fillMaxHeight().width(76.dp) else m.fillMaxWidth().padding(horizontal = margin.dp).height(84.dp)) {
        if (plate) Box(Modifier.matchParentSize().padding(if (vertical) 4.dp else 3.dp).sheet(Dot.look.surface.copy(alpha = if (Dot.look.glass == null) 0.75f else 1f)))
        val cell = (if (vertical) maxHeight else maxWidth) / l.dock
        l.items.filter { it.inDock }.forEach { item -> key(item.id) {
            Box(if (vertical) Modifier.offset(y = cell * item.x).size(maxWidth, cell) else Modifier.offset(x = cell * item.x).size(cell, maxHeight), Alignment.Center) {
                Placed(activity, item, all, 76.dp, 76.dp, textColor, false)
            }
        } }
    }
}

@Composable
private fun Placed(activity: LauncherActivity, item: Item, all: List<App>, w: Dp, h: Dp, textColor: Color, labelRoom: Boolean, seen: Boolean = true) {
    val state = activity.home
    val hit = Hit.Placed(item.id)
    ForgetArea(state, hit)
    val labels by HomePrefs.LABELS.asState()
    val iconScale by HomePrefs.ICON.asState()
    val showLabel = labels && labelRoom && !item.inDock
    val icon = if (item.big) minOf(w, h) - 38.dp else minOf(54.dp * iconScale, minOf(w, h) - if (showLabel) 24.dp else 6.dp)
    val options = stringResource(Core.string.options)
    val hidden = (state.drag?.from as? Hit.Placed)?.id == item.id
    val m = Modifier.area(state, hit).alpha(if (hidden) 0.25f else 1f).semantics { customActions = listOf(CustomAccessibilityAction(options) { state.menu = hit; true }) }
    when (item.kind) {
        Kind.APP -> {
            val app = all.find { it.id == item.key }
            IconCell(m, item.label.ifBlank { app?.label ?: "" }, showLabel, textColor, { if (app != null) activity.apps.launch(app, state.areas[hit]?.toScreen()) }) { AppFace(item.key, app?.work == true, icon, activity.refresh) }
        }
        Kind.FOLDER -> IconCell(m, item.label, showLabel && item.label.isNotBlank(), textColor, { if (!item.big) state.folder = item.id }, stringResource(Core.string.folder)) {
            if (item.big) BigFolder(activity, item, all, icon) else FolderPlate(item, icon)
        }
        Kind.SHORTCUT -> {
            val info by produceState<android.content.pm.ShortcutInfo?>(null, item.key) { value = withContext(Dispatchers.IO) { activity.apps.pinned(item.key) } }
            IconCell(m, item.label, showLabel, textColor, { info?.let(activity.apps::open) }) {
                val picture = remember(info) { info?.let { activity.apps.launcher.getShortcutIconDrawable(it, activity.resources.displayMetrics.densityDpi)?.toBitmap(160, 160)?.asImageBitmap() } }
                Box(Modifier.size(icon).clip(CircleShape).background(Dot.look.raised), Alignment.Center) { picture?.let { Image(it, null, Modifier.fillMaxSize(0.8f)) } ?: GlyphIcon("link") }
            }
        }
        Kind.FACE -> Face(activity, item, m.fillMaxSize().padding(5.dp), w - 10.dp, h - 10.dp)
        Kind.WIDGET -> AndroidView({ c -> activity.widgetView(item.widget) ?: FrameLayout(c) }, m.fillMaxSize().padding(5.dp)) { v ->
            v.tag = "item${item.id}"
            v.visibility = if (seen) View.VISIBLE else View.INVISIBLE // a clock on a page nobody sees must not tick
            (v as? android.appwidget.AppWidgetHostView)?.updateAppWidgetSize(Bundle(), listOf(SizeF(w.value - 10, h.value - 10)))
        }
    }
}

fun Rect.toScreen() = android.graphics.Rect(left.toInt(), top.toInt(), right.toInt(), bottom.toInt())

@Composable
fun IconCell(modifier: Modifier, label: String, showLabel: Boolean, color: Color, onClick: () -> Unit, spoken: String = label, icon: @Composable () -> Unit) {
    Column(modifier.press(onClick = onClick).semantics(mergeDescendants = true) { contentDescription = label.ifBlank { spoken } }.padding(vertical = 3.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        icon()
        if (showLabel) DotText(label, Modifier.padding(top = 5.dp, start = 2.dp, end = 2.dp), labelStyle(), color, 1, TextAlign.Center)
    }
}

@Composable
private fun labelStyle(): TextStyle {
    val size by HomePrefs.LABEL_SIZE.asState(); val dots by HomePrefs.LABEL_DOTS.asState()
    return (if (dots) Type.title else Type.small).copy(fontSize = 12.sp * size, lineHeight = 14.sp * size)
}

/** Blurs the wallpaper behind the drawer and open folders. It is a window setting, so it changes only when they open or close. */
@Composable
private fun HomeBlur(activity: LauncherActivity, open: Boolean) {
    val glass = Dot.look.glass
    LaunchedEffect(open, glass) {
        val radius = if (open && glass != null && glass.blurs) glass.blur else 0
        val p = activity.window.attributes
        if (p.blurBehindRadius == radius) return@LaunchedEffect
        p.blurBehindRadius = radius
        // Android skips the blur of an activity whose dimming is zero, so a little dimming goes with it.
        p.dimAmount = 0.12f
        val both = WindowManager.LayoutParams.FLAG_BLUR_BEHIND or WindowManager.LayoutParams.FLAG_DIM_BEHIND
        p.flags = if (radius > 0) p.flags or both else p.flags and both.inv()
        activity.window.attributes = p
    }
}

/** Icon plus notification dot and work badge. */
@Composable
fun AppFace(id: String, work: Boolean, size: Dp, refresh: Int = 0) {
    val dots by HomePrefs.DOTS.asState()
    val waiting by Notices.packages.collectAsState()
    Box(Modifier.size(size)) {
        AppIcon(id, size, minute = refresh)
        if (dots && id.substringBefore('#') in waiting) Box(Modifier.align(Alignment.TopEnd).size(size * 0.2f).clip(CircleShape).background(Dot.look.accent))
        if (work) Box(Modifier.align(Alignment.BottomEnd).size(size * 0.36f).clip(CircleShape).background(Dot.look.text), Alignment.Center) { GlyphIcon("suitcase", size = size * 0.24f, color = Dot.look.background) }
    }
}

@Composable
fun FolderPlate(item: Item, size: Dp) {
    val round by HomePrefs.FOLDER_ROUND.asState()
    Column(Modifier.size(size).sheet(Dot.look.surface.copy(alpha = 0.92f), 0.7f, round).padding(size * if (round) 0.17f else 0.12f), Arrangement.SpaceEvenly) {
        item.apps.take(4).chunked(2).forEach { row -> Row(Modifier.fillMaxWidth(), Arrangement.SpaceEvenly) { row.forEach { AppIcon(it, size * if (round) 0.29f else 0.33f) }; if (row.size == 1) Spacer(Modifier.size(size * if (round) 0.29f else 0.33f)) } }
    }
}

/** 2 x 2 folder: the first apps open directly, the last cell opens the folder. */
@Composable
private fun BigFolder(activity: LauncherActivity, item: Item, all: List<App>, size: Dp) {
    val cell = size * 0.27f
    Column(Modifier.size(size).sheet(Dot.look.surface.copy(alpha = 0.92f)).padding(size * 0.05f), Arrangement.SpaceEvenly) {
        val direct = if (item.apps.size > 9) 8 else 9
        val cells = item.apps.take(direct) + if (item.apps.size > 9) listOf("") else emptyList()
        cells.chunked(3).forEach { row -> Row(Modifier.fillMaxWidth(), Arrangement.SpaceEvenly) {
            row.forEach { id ->
                val app = all.find { it.id == id }
                if (id == "") DotIconButton("more", stringResource(Core.string.folder), size = cell) { activity.home.folder = item.id }
                else Box(Modifier.press { app?.let { activity.apps.launch(it) } }.semantics { contentDescription = app?.label.orEmpty() }) { AppFace(id, app?.work == true, cell) }
            }
            repeat(3 - row.size) { Spacer(Modifier.size(cell)) }
        } }
    }
}

/** A DotLook widget. RemoteViews is the format widgets are sent in; here we unpack it ourselves. */
@Composable
private fun Face(activity: LauncherActivity, item: Item, modifier: Modifier, w: Dp, h: Dp) {
    val kind = WidgetKind.entries.find { it.name == item.key } ?: return
    val id = HomeStore.faceId(item)
    val palette = Dot.look.palette
    val views by produceState<android.widget.RemoteViews?>(null, activity.refresh, w, h, palette) {
        value = withContext(Dispatchers.Default) { runCatching { Widgets.views(activity, kind, w.value.toInt().coerceAtLeast(40), h.value.toInt().coerceAtLeast(30), WidgetConfig.read(activity.settings, id), id) }.getOrNull() }
    }
    AndroidView({ FrameLayout(it) }, modifier) { frame ->
        frame.tag = "item${item.id}"
        val v = views ?: return@AndroidView
        runCatching { if (frame.childCount == 1) v.reapply(activity, frame.getChildAt(0)) else frame.addView(v.apply(activity, frame)) }
    }
}

/** Frame with two handles; each step changes the size by one cell. */
@Composable
private fun ResizeFrame(activity: LauncherActivity, l: Layout, item: Item, cw: Dp, ch: Dp) {
    val look = Dot.look
    val density = LocalDensity.current
    val feedback = rememberFeedback()
    fun resize(w: Int, h: Int) = activity.homeStore.edit { it.resize(item.id, item.x, item.y, w, h) }
    val current by rememberUpdatedState(item)
    Box(Modifier.offset(cw * item.x, ch * item.y).size(cw * item.w, ch * item.h)) {
        Box(Modifier.fillMaxSize().padding(3.dp).border(2.dp, look.accent, look.shape()))
        Box(Modifier.align(Alignment.BottomEnd).size(44.dp).pointerInput(cw, ch) {
            awaitEachGesture {
                val start = awaitFirstDown().also { it.consume() }
                val from = current
                while (true) {
                    val c = awaitPointerEvent().changes.first(); c.consume()
                    if (!c.pressed) break
                    // The handle moves with the frame, so add the size already gained.
                    val w = from.w + Math.round(((c.position.x - start.position.x) + (current.w - from.w) * cw.toPx()) / cw.toPx())
                    val h = from.h + Math.round(((c.position.y - start.position.y) + (current.h - from.h) * ch.toPx()) / ch.toPx())
                    if ((w != current.w || h != current.h) && w in 1..l.cols && h in 1..l.rows) { resize(w, h); feedback.play(Tick.STEP) }
                }
            }
        }.padding(8.dp).clip(CircleShape).background(look.accent), Alignment.Center) { GlyphIcon("resize", size = 16.dp, color = onColor(look.accent)) }
        Row(Modifier.align(Alignment.Center).clip(CircleShape).background(look.surface).padding(4.dp), Arrangement.spacedBy(4.dp)) {
            val narrow = with(density) { cw * item.w < 180.dp }
            if (!narrow) {
                DotIconButton("remove", stringResource(Core.string.narrower), size = 40.dp) { resize(item.w - 1, item.h) }
                DotIconButton("add", stringResource(Core.string.wider), size = 40.dp) { resize(item.w + 1, item.h) }
            }
            DotIconButton("check", stringResource(Core.string.done), size = 40.dp, active = true) { activity.home.resizing = null }
        }
    }
}
