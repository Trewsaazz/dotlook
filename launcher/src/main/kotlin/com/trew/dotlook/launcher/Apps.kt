package com.trew.dotlook.launcher

import android.content.ActivityNotFoundException
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.LauncherApps
import android.content.pm.PackageManager
import android.content.pm.ShortcutInfo
import android.graphics.Rect
import android.os.Process
import android.os.UserHandle
import android.os.UserManager
import android.provider.MediaStore
import android.provider.Telephony
import android.telecom.TelecomManager
import com.trew.dotlook.core.AppScope
import com.trew.dotlook.core.SettingsStore
import com.trew.dotlook.core.asPref
import com.trew.dotlook.core.asSet
import com.trew.dotlook.core.pref
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import java.text.Collator
import java.text.Normalizer
import javax.inject.Inject
import javax.inject.Singleton

/** One launchable activity. [id] is "package#class#user", stable across reboots. */
data class App(val id: String, val label: String, val pkg: String, val user: UserHandle, val work: Boolean, val category: Int, val plain: String)

object HomePrefs {
    val COLS = pref("home_cols", 4); val ROWS = pref("home_rows", 6); val DOCK = pref("home_dock", 4)
    val LABELS = pref("home_labels", true); val ICON = pref("home_icon", 1f)
    val LOCKED = pref("home_locked", false); val TRANSITION = pref("home_transition", 0)
    val DOTS = pref("home_dots", true); val SUGGEST = pref("home_suggest", true); val HIDDEN = pref("home_hidden", "")
    val DRAWER_COLS = pref("drawer_cols", 4); val DRAWER_CATEGORIES = pref("drawer_categories", true)
    val UP = pref("gesture_up", "DRAWER"); val DOWN = pref("gesture_down", "PANEL")
    val DOUBLE = pref("gesture_double", "LOCK"); val TWO_DOWN = pref("gesture_two_down", "SYSTEM_PANEL")
    /** 0 dots, 1 line, 2 numbers, 3 none */
    val INDICATOR = pref("home_indicator", 0); val DOCK_PLATE = pref("home_dock_plate", false); val LATTICE = pref("home_lattice", false)
    val DIM = pref("home_dim", 0f); val LABEL_SIZE = pref("home_label_size", 1f); val LABEL_DOTS = pref("home_label_dots", false); val MARGIN = pref("home_margin", 6)
    val DRAWER_BACK = pref("drawer_back", 0.97f); val FOLDER_COLS = pref("folder_cols", 4); val FOLDER_ROUND = pref("folder_round", false)
    val WEB = pref("search_web", "https://duckduckgo.com/?q=")
    /** "app id=launches" per line, only used for suggestions and never leaves the phone. */
    val COUNTS = pref("home_counts", "")
}

/** Lower case without accents, so "cam" finds "Cámara". */
fun String.plain(): String = Normalizer.normalize(lowercase(), Normalizer.Form.NFD).replace(Regex("\\p{M}+"), "")

/** Better matches first: start of the name, start of a word, anywhere, initials. Null when it does not match. */
fun score(plainName: String, plainQuery: String): Int? = when {
    plainName.startsWith(plainQuery) -> 0
    plainName.split(' ', '-').any { it.startsWith(plainQuery) } -> 1
    plainQuery.length > 1 && plainQuery in plainName -> 2
    plainQuery.length > 1 && plainName.split(' ').mapNotNull { it.firstOrNull() }.joinToString("").startsWith(plainQuery) -> 3
    else -> null
}

@Singleton
class Apps @Inject constructor(@param:ApplicationContext private val context: Context, private val store: SettingsStore) {
    val launcher: LauncherApps = context.getSystemService(LauncherApps::class.java)
    private val users = context.getSystemService(UserManager::class.java)
    private val _all = MutableStateFlow<List<App>>(emptyList())
    val all: StateFlow<List<App>> = _all
    fun find(id: String) = _all.value.find { it.id == id }

    init {
        launcher.registerCallback(object : LauncherApps.Callback() {
            override fun onPackageRemoved(p: String, u: UserHandle) = reload()
            override fun onPackageAdded(p: String, u: UserHandle) = reload()
            override fun onPackageChanged(p: String, u: UserHandle) = reload()
            override fun onPackagesAvailable(p: Array<String>, u: UserHandle, replacing: Boolean) = reload()
            override fun onPackagesUnavailable(p: Array<String>, u: UserHandle, replacing: Boolean) = Unit // an update; it comes back
        }, android.os.Handler(android.os.Looper.getMainLooper()))
        reload()
    }

    fun reload() { AppScope.launch { _all.value = load() } }

    private fun load(): List<App> {
        val order = Collator.getInstance()
        val me = Process.myUserHandle()
        return users.userProfiles.flatMap { user ->
            // Android can refuse a profile while it is locked.
            runCatching { launcher.getActivityList(null, user) }.getOrDefault(emptyList()).map { a ->
                val label = a.label.toString()
                App("${a.componentName.packageName}#${a.componentName.className}#${users.getSerialNumberForUser(user)}", label, a.componentName.packageName, user, user != me,
                    a.applicationInfo.category, label.plain())
            }
        }.sortedWith { a, b -> order.compare(a.label, b.label) }
    }

    /** False only when the app is really gone, not while a profile is paused or an update is running. */
    fun exists(idOrPkg: String): Boolean = runCatching {
        context.packageManager.getPackageInfo(idOrPkg.substringBefore('#'), PackageManager.PackageInfoFlags.of(PackageManager.MATCH_UNINSTALLED_PACKAGES.toLong())); true
    }.getOrDefault(false) || _all.value.any { it.id == idOrPkg }

    fun launch(app: App, from: Rect? = null) {
        val part = app.id.split('#')
        try { launcher.startMainActivity(ComponentName(part[0], part[1]), app.user, from, null) }
        catch (_: SecurityException) { return } catch (_: ActivityNotFoundException) { reload(); return }
        store.update(HomePrefs.COUNTS) { text ->
            val counts = counts(text).toMutableMap()
            counts[app.id] = (counts[app.id] ?: 0) + 1
            // Halve everything now and then, so old habits fade.
            if (counts.values.sum() > 400) counts.replaceAll { _, n -> n / 2 }
            counts.filterValues { it > 0 }.entries.joinToString("\n") { "${it.key}=${it.value}" }
        }
    }

    fun suggestions(n: Int): List<App> = counts(store.now(HomePrefs.COUNTS)).entries.sortedByDescending { it.value }.mapNotNull { find(it.key) }.take(n)
    private fun counts(text: String) = text.lines().mapNotNull { l -> l.substringAfterLast('=').toIntOrNull()?.let { l.substringBeforeLast('=') to it } }.toMap()

    fun hidden() = store.now(HomePrefs.HIDDEN).asSet()
    fun hide(id: String, value: Boolean) = store.update(HomePrefs.HIDDEN) { (if (value) it.asSet() + id else it.asSet() - id).asPref() }

    fun info(app: App) = app.id.split('#').let { launcher.startAppDetailsActivity(ComponentName(it[0], it[1]), app.user, null, null) }

    /** Shortcuts an app offers on long press. Android only answers the current home app. */
    fun shortcuts(app: App): List<ShortcutInfo> = if (!launcher.hasShortcutHostPermission()) emptyList() else runCatching {
        launcher.getShortcuts(LauncherApps.ShortcutQuery().setPackage(app.pkg).setQueryFlags(
            LauncherApps.ShortcutQuery.FLAG_MATCH_DYNAMIC or LauncherApps.ShortcutQuery.FLAG_MATCH_MANIFEST), app.user).orEmpty()
            .filter { it.isEnabled }.sortedBy { it.rank }.take(5)
    }.getOrDefault(emptyList())

    /** [key] is "package/shortcut id/user". */
    fun pinned(key: String): ShortcutInfo? = runCatching {
        val (pkg, id, user) = key.split('/', limit = 3).let { Triple(it[0], it[1], it[2]) }
        launcher.getShortcuts(LauncherApps.ShortcutQuery().setPackage(pkg).setShortcutIds(listOf(id)).setQueryFlags(LauncherApps.ShortcutQuery.FLAG_MATCH_PINNED or
            LauncherApps.ShortcutQuery.FLAG_MATCH_DYNAMIC or LauncherApps.ShortcutQuery.FLAG_MATCH_MANIFEST), users.getUserForSerialNumber(user.toLong()))?.firstOrNull()
    }.getOrNull()
    fun open(s: ShortcutInfo) { runCatching { launcher.startShortcut(s, null, null) } }
    fun key(s: ShortcutInfo) = "${s.`package`}/${s.id}/${users.getSerialNumberForUser(s.userHandle)}"

    fun workUser(): UserHandle? = users.userProfiles.find { it != Process.myUserHandle() }
    fun workPaused() = workUser()?.let { users.isQuietModeEnabled(it) } ?: false
    fun pauseWork(pause: Boolean) { workUser()?.let { runCatching { users.requestQuietModeEnabled(pause, it) } } }

    /** Phone, messages, browser and camera of this phone, for the first layout. */
    fun essentials(): List<App> {
        val pm = context.packageManager
        fun handler(i: Intent) = pm.resolveActivity(i, PackageManager.MATCH_DEFAULT_ONLY)?.activityInfo?.packageName
        return listOfNotNull(
            context.getSystemService(TelecomManager::class.java)?.defaultDialerPackage, Telephony.Sms.getDefaultSmsPackage(context),
            handler(Intent(Intent.ACTION_VIEW, android.net.Uri.parse("https://example.com"))), handler(Intent(MediaStore.ACTION_IMAGE_CAPTURE)),
        ).mapNotNull { p -> _all.value.find { it.pkg == p } }
    }
}

/** Android's app categories, as chips in the drawer. */
val CATEGORIES = listOf(
    "chat" to setOf(ApplicationInfo.CATEGORY_SOCIAL), "music" to setOf(ApplicationInfo.CATEGORY_AUDIO, ApplicationInfo.CATEGORY_VIDEO), "photo" to setOf(ApplicationInfo.CATEGORY_IMAGE),
    "map" to setOf(ApplicationInfo.CATEGORY_MAPS), "doc" to setOf(ApplicationInfo.CATEGORY_PRODUCTIVITY, ApplicationInfo.CATEGORY_NEWS), "game" to setOf(ApplicationInfo.CATEGORY_GAME),
)

@EntryPoint
@InstallIn(SingletonComponent::class)
interface LauncherEntryPoint { fun apps(): Apps; fun home(): HomeStore }
private val Context.point get() = EntryPointAccessors.fromApplication(applicationContext, LauncherEntryPoint::class.java)
val Context.apps: Apps get() = point.apps()
val Context.homeStore: HomeStore get() = point.home()
