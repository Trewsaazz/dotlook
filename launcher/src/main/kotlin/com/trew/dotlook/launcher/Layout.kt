package com.trew.dotlook.launcher

import org.json.JSONArray
import org.json.JSONObject

enum class Kind { APP, SHORTCUT, FOLDER, WIDGET, FACE } // FACE: a DotLook widget drawn by the launcher itself

/** One thing on the home screen. [key] is an app id, a shortcut id or the name of a DotLook widget. */
data class Item(
    val id: Long, val kind: Kind, val page: Int = 0, val x: Int = 0, val y: Int = 0, val w: Int = 1, val h: Int = 1,
    val key: String = "", val label: String = "", val widget: Int = 0, val apps: List<String> = emptyList(),
) {
    val big get() = w > 1 || h > 1
    val inDock get() = page == DOCK
}

const val DOCK = -1

/**
 * The whole home screen as an unchangeable value. Every change returns a new layout, so a change is either
 * complete or did not happen, and no item can get lost halfway.
 */
data class Layout(val cols: Int = 4, val rows: Int = 6, val dock: Int = 4, val items: List<Item> = emptyList()) {
    val pages get() = (items.maxOfOrNull { it.page } ?: 0).coerceAtLeast(0) + 1
    fun find(id: Long) = items.find { it.id == id }
    fun nextId() = (items.maxOfOrNull { it.id } ?: 0) + 1
    fun at(page: Int, x: Int, y: Int, except: Long = 0) = items.find { it.id != except && it.page == page && x in it.x until it.x + it.w && y in it.y until it.y + it.h }

    fun fits(page: Int, x: Int, y: Int, w: Int, h: Int, except: Long = 0): Boolean {
        val (maxX, maxY) = if (page == DOCK) dock to 1 else cols to rows
        if (x < 0 || y < 0 || x + w > maxX || y + h > maxY) return false
        return items.none { it.id != except && it.page == page && it.x < x + w && x < it.x + it.w && it.y < y + h && y < it.y + it.h }
    }

    /** Free spot on [page] closest to ([x], [y]). */
    private fun nearest(page: Int, x: Int, y: Int, w: Int, h: Int, except: Long): Pair<Int, Int>? =
        (0 until if (page == DOCK) 1 else rows).flatMap { r -> (0 until if (page == DOCK) dock else cols).map { it to r } }
            .filter { (cx, cy) -> fits(page, cx, cy, w, h, except) }.minByOrNull { (cx, cy) -> (cx - x) * (cx - x) + (cy - y) * (cy - y) }

    private fun put(item: Item) = copy(items = items.filter { it.id != item.id } + item)
    fun update(item: Item) = put(item)
    fun remove(id: Long) = copy(items = items.filter { it.id != id })

    /**
     * Drops [item] (new or already placed) on a cell. App on app makes a folder, app on folder goes inside.
     * If there is no room on that page an existing item stays where it was and a new one goes to the first free place.
     */
    fun drop(item: Item, page: Int, x: Int, y: Int): Layout {
        val target = at(page, x, y, item.id)
        if (item.kind == Kind.APP && target != null) when (target.kind) {
            Kind.APP -> return remove(item.id).put(target.copy(kind = Kind.FOLDER, key = "", label = "", apps = listOf(target.key, item.key).distinct())).unfold(target.id)
            Kind.FOLDER -> return remove(item.id).put(target.copy(apps = (target.apps + item.key).distinct()))
            else -> Unit
        }
        val dockable = item.kind != Kind.WIDGET && item.kind != Kind.FACE
        val sized = if (page == DOCK && dockable) item.copy(w = 1, h = 1) else item
        val spot = if (page == DOCK && !dockable) null
            else if (fits(page, x, y, sized.w, sized.h, item.id)) x to y else nearest(page, x, y, sized.w, sized.h, item.id)
        return when {
            spot != null -> put(sized.copy(page = page, x = spot.first, y = spot.second))
            find(item.id) != null -> this
            else -> add(item)
        }
    }

    /** First free place on any page; a new page if everything is full. */
    fun add(item: Item): Layout {
        val i = item.copy(w = item.w.coerceIn(1, cols), h = item.h.coerceIn(1, rows))
        for (p in i.page.coerceAtLeast(0)..pages) nearest(p, 0, 0, i.w, i.h, i.id)?.let { (x, y) -> return put(i.copy(page = p, x = x, y = y)) }
        return put(i.copy(page = pages, x = 0, y = 0))
    }

    /** A folder with one app becomes that app, an empty one disappears. */
    private fun unfold(id: Long): Layout {
        val f = find(id) ?: return this
        return if (f.kind != Kind.FOLDER) this else when (f.apps.size) { 0 -> remove(id); 1 -> put(f.copy(kind = Kind.APP, key = f.apps[0], label = "", apps = emptyList())); else -> this }
    }

    fun takeOut(folder: Long, app: String): Layout = find(folder)?.let { put(it.copy(apps = it.apps - app)).unfold(folder) } ?: this

    fun resize(id: Long, x: Int, y: Int, w: Int, h: Int): Layout =
        find(id)?.takeIf { w > 0 && h > 0 && fits(it.page, x, y, w, h, id) }?.let { put(it.copy(x = x, y = y, w = w, h = h)) } ?: this

    /** Single icon or folder <-> 2 x 2. Moves to the nearest place with room, null if this page is full. */
    fun toggleBig(id: Long): Layout? {
        val i = find(id) ?: return null
        val size = if (i.big) 1 else 2
        val (x, y) = nearest(i.page, i.x, i.y, size, size, id) ?: return null
        return put(i.copy(x = x, y = y, w = size, h = size))
    }

    /** New grid size: whatever still fits stays, the rest moves to the next free place. */
    fun regrid(cols: Int, rows: Int, dock: Int): Layout {
        val sorted = items.sortedWith(compareBy({ it.page }, { it.y }, { it.x }))
        val empty = Layout(cols, rows, dock)
        val (stay, move) = sorted.partition { empty.fits(it.page, it.x, it.y, it.w, it.h) }
        return move.fold(empty.copy(items = stay)) { l, i -> l.add(i) }
    }

    /** Forgets apps that are gone and pages that are empty. */
    fun clean(exists: (String) -> Boolean = { true }): Layout {
        var l = this
        for (i in items) when (i.kind) {
            Kind.APP -> if (!exists(i.key)) l = l.remove(i.id)
            Kind.SHORTCUT -> if (!exists(i.key.substringBefore('/'))) l = l.remove(i.id)
            Kind.FOLDER -> l = l.put(i.copy(apps = i.apps.filter(exists))).unfold(i.id)
            else -> Unit
        }
        val used = l.items.map { it.page }.filter { it >= 0 }.distinct().sorted()
        return l.copy(items = l.items.map { if (it.page < 0) it else it.copy(page = used.indexOf(it.page)) }.sortedBy { it.id })
    }

    fun json(): String = JSONObject().put("version", 1).put("cols", cols).put("rows", rows).put("dock", dock).put("items", JSONArray(items.map {
        JSONObject().put("id", it.id).put("kind", it.kind.name).put("page", it.page).put("x", it.x).put("y", it.y).put("w", it.w).put("h", it.h)
            .put("key", it.key).put("label", it.label).put("widget", it.widget).put("apps", JSONArray(it.apps))
    })).toString()

    companion object {
        /** Throws on anything that is not a valid layout. */
        fun parse(text: String): Layout {
            val o = JSONObject(text)
            val list = o.getJSONArray("items")
            val items = (0 until list.length()).map { n ->
                val i = list.getJSONObject(n); val apps = i.getJSONArray("apps")
                Item(i.getLong("id"), Kind.valueOf(i.getString("kind")), i.getInt("page"), i.getInt("x"), i.getInt("y"), i.getInt("w"), i.getInt("h"),
                    i.getString("key"), i.getString("label"), i.getInt("widget"), (0 until apps.length()).map(apps::getString))
            }
            val base = Layout(o.getInt("cols").coerceIn(3, 7), o.getInt("rows").coerceIn(3, 9), o.getInt("dock").coerceIn(3, 7))
            // Placing items one by one also repairs overlaps in a file edited by hand.
            return items.distinctBy { it.id }.fold(base) { l, i -> if (l.fits(i.page, i.x, i.y, i.w, i.h)) l.put(i) else l.add(i) }
        }
    }
}
