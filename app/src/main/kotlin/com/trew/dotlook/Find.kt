package com.trew.dotlook

import android.content.Context
import android.content.Intent
import com.trew.dotlook.companion.Tool
import com.trew.dotlook.core.Act
import com.trew.dotlook.core.Category
import com.trew.dotlook.core.Feature
import com.trew.dotlook.core.Permission
import com.trew.dotlook.keyboard.KeyboardActivity
import com.trew.dotlook.launcher.plain
import com.trew.dotlook.core.R as Core

/** Something the search on the first page can open. */
class Entry(val title: String, val summary: String, val glyph: String, val open: (Context, Nav) -> Unit)

fun entries(text: (Int) -> String): List<Entry> {
    fun page(title: Int, summary: Int?, glyph: String, route: String) = Entry(text(title), summary?.let(text).orEmpty(), glyph) { _, nav -> nav.go(route) }
    return Feature.entries.map { f -> page(f.title, f.summary, f.glyph, "feature/${f.name}") } +
        Category.entries.map { page(it.title, null, it.glyph, it.route) } +
        PAGES.map { page(it.title, it.summary, it.glyph, it.route) } +
        Tool.entries.map { t -> Entry(text(t.title), text(Core.string.tools), t.glyph) { c, _ -> c.startActivity(Act.companion(c, t.link)) } } +
        Entry(text(Core.string.keyboard), text(Core.string.tools), "keyboard") { c, _ -> c.startActivity(Intent(c, KeyboardActivity::class.java)) } +
        Permission.entries.map { page(it.title, it.why, it.glyph, "permissions") }
}

val Category.route get() = when (this) { Category.SOUND -> "sounds"; Category.LOOK -> "systemlook"; else -> "category/$name" }

private class Page(val title: Int, val summary: Int?, val glyph: String, val route: String)
private val PAGES = listOf(
    Page(Core.string.transform, Core.string.transform_sum, "sparkle", "transform"), Page(Core.string.widgets, null, "widget", "widgets"),
    Page(Core.string.wallpapers, null, "wallpaper", "wallpapers"), Page(Core.string.icons, null, "grid", "icons"),
    Page(Core.string.look, Core.string.look_sum, "brush", "look"), Page(Core.string.glass, Core.string.glass_sum, "photo", "glass"), Page(Core.string.styles, Core.string.styles_sum, "star", "styles"), Page(Core.string.saver, null, "moon", "saver"),
    Page(Core.string.presets, null, "sparkle", "automation"), Page(Core.string.health, Core.string.health_sum, "health", "health"),
    Page(Core.string.battery_page, Core.string.battery_page_sum, "battery", "battery"), Page(Core.string.compat, Core.string.compat_sum, "phone", "compat"),
    Page(Core.string.permissions, Core.string.permissions_sum, "key", "permissions"), Page(Core.string.revert, Core.string.revert_intro, "undo", "revert"),
    Page(Core.string.uninstall, Core.string.uninstall_sum, "trash", "uninstall"),
)

/** Every typed word must occur. Titles that match come before summaries that do. */
fun find(all: List<Entry>, query: String): List<Entry> {
    val words = query.plain().split(' ').filter { it.isNotBlank() }
    if (words.isEmpty()) return emptyList()
    return all.filter { e -> (e.title + " " + e.summary).plain().let { t -> words.all { it in t } } }.sortedByDescending { e -> e.title.plain().let { t -> words.count { it in t } } }
}
