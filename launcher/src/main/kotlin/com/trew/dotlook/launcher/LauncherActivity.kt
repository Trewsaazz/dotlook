package com.trew.dotlook.launcher

import android.annotation.SuppressLint
import android.app.WallpaperColors
import android.app.WallpaperManager
import android.appwidget.AppWidgetHost
import android.appwidget.AppWidgetHostView
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProviderInfo
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.res.Configuration
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import androidx.lifecycle.lifecycleScope
import com.trew.dotlook.core.Act
import com.trew.dotlook.core.DataEvents
import com.trew.dotlook.design.DotTheme
import kotlinx.coroutines.launch
import com.trew.dotlook.core.R as Core

/** The home screen. Everything visible is Compose; only widgets of other apps are classic views. */
class LauncherActivity : ComponentActivity() {
    val home = HomeState()
    lateinit var host: AppWidgetHost private set
    /** Grows whenever DotLook's own widgets and the clock icon should be drawn again. */
    var refresh by mutableIntStateOf(0)
    var darkText by mutableStateOf(false)
    private var pendingWidget: Pair<Int, AppWidgetProviderInfo>? = null

    private val wallpaper get() = WallpaperManager.getInstance(this)
    private val colors = WallpaperManager.OnColorsChangedListener { c, which -> if (which and WallpaperManager.FLAG_SYSTEM != 0) readColors(c) }
    private val events = object : BroadcastReceiver() { override fun onReceive(c: Context, i: Intent) { refresh++ } }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        window.isNavigationBarContrastEnforced = false
        host = AppWidgetHost(applicationContext, HomeStore.HOST)
        wallpaper.addOnColorsChangedListener(colors, Handler(Looper.getMainLooper()))
        readColors(wallpaper.getWallpaperColors(WallpaperManager.FLAG_SYSTEM))
        setContent { DotTheme(place = com.trew.dotlook.design.GlassPlace.HOME) { HomeRoot(this) } }
        act(intent)
    }

    /** Android's own hint is strict: a few dark dots on a light picture are enough for white text. So look at the main colour too. */
    private fun readColors(c: WallpaperColors?) { darkText = c != null && (c.colorHints and WallpaperColors.HINT_SUPPORTS_DARK_TEXT != 0 || c.primaryColor.luminance() > 0.5f) }

    override fun onStart() {
        super.onStart()
        // A widget with too much data can make this call fail; the home screen must open anyway.
        runCatching { host.startListening() }.onFailure { Log.w("DotLook", "Widgets not listening", it) }
        ContextCompat.registerReceiver(this, events, IntentFilter(DataEvents.ACTION).apply {
            addAction(Intent.ACTION_TIME_TICK); addAction(Intent.ACTION_TIME_CHANGED); addAction(Intent.ACTION_POWER_CONNECTED); addAction(Intent.ACTION_POWER_DISCONNECTED)
        }, ContextCompat.RECEIVER_NOT_EXPORTED)
    }

    override fun onResume() { super.onResume(); refresh++ }

    override fun onStop() {
        super.onStop()
        runCatching { host.stopListening() }
        unregisterReceiver(events)
        home.closeSoon()
    }

    override fun onDestroy() { wallpaper.removeOnColorsChangedListener(colors); super.onDestroy() }

    override fun onConfigurationChanged(newConfig: Configuration) { super.onConfigurationChanged(newConfig); refresh++ }

    /** Home button pressed, or another part of DotLook asked for the drawer. */
    override fun onNewIntent(intent: Intent) { super.onNewIntent(intent); if (!act(intent)) home.request = "HOME" }

    private fun act(i: Intent): Boolean = (i.getStringExtra("act") ?: return false).let { home.request = it; i.removeExtra("act"); true }

    fun gesture(name: String) {
        val act = Act.entries.find { it.name == name } ?: return
        if (act == Act.DRAWER || act == Act.SEARCH) home.request = name
        else if (!act.run(this)) Toast.makeText(this, getString(Core.string.needs_service), Toast.LENGTH_LONG).show()
    }

    // ---------- widgets of other apps ----------

    /** Reserve an id, get the owner's permission if needed, run the widget's own setup, then place it. */
    @Suppress("DEPRECATION") // AppWidgetHost only offers the old result API
    fun addWidget(info: AppWidgetProviderInfo) {
        val id = host.allocateAppWidgetId()
        pendingWidget = id to info
        if (AppWidgetManager.getInstance(this).bindAppWidgetIdIfAllowed(id, info.profile, info.provider, null)) configure(id, info)
        else startActivityForResult(Intent(AppWidgetManager.ACTION_APPWIDGET_BIND).putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id)
            .putExtra(AppWidgetManager.EXTRA_APPWIDGET_PROVIDER, info.provider).putExtra(AppWidgetManager.EXTRA_APPWIDGET_PROVIDER_PROFILE, info.profile), BIND)
    }

    private fun configure(id: Int, info: AppWidgetProviderInfo) {
        val optional = info.widgetFeatures and AppWidgetProviderInfo.WIDGET_FEATURE_CONFIGURATION_OPTIONAL != 0
        if (info.configure == null || optional) place(id, info)
        else runCatching { host.startAppWidgetConfigureActivityForResult(this, id, 0, SETUP, null) }.onFailure { place(id, info) }
    }

    fun reconfigure(id: Int) { runCatching { host.startAppWidgetConfigureActivityForResult(this, id, 0, AGAIN, null) } }

    private fun place(id: Int, info: AppWidgetProviderInfo) {
        pendingWidget = null
        val l = homeStore.layout.value ?: return
        val (w, h) = cells(info, l)
        val page = home.page
        homeStore.edit { it.add(Item(it.nextId(), Kind.WIDGET, page, w = w, h = h, widget = id, label = info.loadLabel(packageManager))) }
    }

    private fun cells(info: AppWidgetProviderInfo, l: Layout): Pair<Int, Int> {
        val d = resources.displayMetrics.density
        fun fromDp(px: Int) = ((px / d + 30) / 70).toInt()
        return (if (info.targetCellWidth > 0) info.targetCellWidth else fromDp(info.minWidth)).coerceIn(1, l.cols) to
            (if (info.targetCellHeight > 0) info.targetCellHeight else fromDp(info.minHeight)).coerceIn(1, l.rows)
    }

    @Deprecated("AppWidgetHost only offers the old result API")
    @Suppress("DEPRECATION")
    override fun onActivityResult(request: Int, result: Int, data: Intent?) {
        super.onActivityResult(request, result, data)
        if (request != BIND && request != SETUP) return
        val (id, info) = pendingWidget ?: return
        when {
            result != RESULT_OK -> { host.deleteAppWidgetId(id); pendingWidget = null }
            request == BIND -> configure(id, info)
            else -> place(id, info)
        }
    }

    @SuppressLint("ResourceType")
    fun widgetView(id: Int): AppWidgetHostView? {
        val info = AppWidgetManager.getInstance(this).getAppWidgetInfo(id) ?: return null
        return host.createView(applicationContext, id, info).apply { setAppWidget(id, info); setPadding(0, 0, 0, 0) }
    }

    fun later(block: suspend () -> Unit) = lifecycleScope.launch { block() }

    private companion object { const val BIND = 1; const val SETUP = 2; const val AGAIN = 3 }
}
