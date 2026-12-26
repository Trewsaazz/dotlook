package com.trew.dotlook

import com.trew.dotlook.design.Dots
import com.trew.dotlook.design.Look
import com.trew.dotlook.widgets.refreshAllWidgets
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.drop
import android.app.Application
import android.content.ComponentName
import android.content.pm.PackageManager
import com.trew.dotlook.core.AppScope
import com.trew.dotlook.core.Feature
import com.trew.dotlook.core.SafeMode
import com.trew.dotlook.core.settings
import com.trew.dotlook.automation.Rules
import com.trew.dotlook.design.DotFont
import com.trew.dotlook.design.Glyphs
import com.trew.dotlook.revert.RevertEngine
import com.trew.dotlook.systemlook.SystemLook
import com.trew.dotlook.wallpapers.WallpaperApplier
import androidx.hilt.work.HiltWorkerFactory
import androidx.work.Configuration
import com.trew.dotlook.widgets.Widgets
import dagger.hilt.android.HiltAndroidApp
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltAndroidApp
class DotApp : Application(), Configuration.Provider {
    @Inject lateinit var safeMode: SafeMode
    @Inject lateinit var engine: RevertEngine

    @Inject lateinit var workers: HiltWorkerFactory
    @Inject lateinit var wallpapers: WallpaperApplier

    // Lets Hilt build our background workers.
    override val workManagerConfiguration get() = Configuration.Builder().setWorkerFactory(workers).build()

    override fun onConfigurationChanged(newConfig: android.content.res.Configuration) {
        super.onConfigurationChanged(newConfig)
        AppScope.launch { runCatching { wallpapers.checkSchedule() } } // light and dark theme may have switched
    }

    override fun onCreate() {
        super.onCreate()
        DotFont.load(this)
        Glyphs.load(this)
        // Drawing code all over the app reads the dot shape from one place.
        AppScope.launch { settings.flow(Look.SHAPE).collect { Dots.shape = it } }
        AppScope.launch { settings.flow(Look.GLOW).collect { Dots.glow = it } }
        // Widgets are pictures, so they need a new one when the look changes. Wait until a slider rests.
        AppScope.launch { combine<Any, List<Any>>(settings.flow(Look.SHAPE), settings.flow(Look.GLOW), settings.flow(Look.ACCENT), settings.flow(Look.THEME), settings.flow(Look.DOT)) { it.toList() }.drop(1).collectLatest { delay(700); refreshAllWidgets(this@DotApp) } }
        // The home screen exists for Android only while the launcher is switched on. Off means One UI Home comes back.
        AppScope.launch {
            settings.flow(Feature.LAUNCHER.switch).collect { on ->
                packageManager.setComponentEnabledSetting(ComponentName(this@DotApp, "com.trew.dotlook.launcher.LauncherActivity"),
                    if (on) PackageManager.COMPONENT_ENABLED_STATE_ENABLED else PackageManager.COMPONENT_ENABLED_STATE_DEFAULT, PackageManager.DONT_KILL_APP)
            }
        }
        AppScope.launch {
            safeMode.checkCrashes()
            engine.recover()
            SystemLook.start(this@DotApp)
            Rules.start(this@DotApp)
            Widgets.publishPreviews(this@DotApp, BuildConfig.VERSION_CODE)
        }
    }
}
