package com.trew.dotlook

import android.app.Application
import com.trew.dotlook.core.AppScope
import com.trew.dotlook.core.SafeMode
import com.trew.dotlook.design.DotFont
import com.trew.dotlook.design.Glyphs
import com.trew.dotlook.revert.RevertEngine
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
        AppScope.launch {
            safeMode.checkCrashes()
            engine.recover()
            Widgets.publishPreviews(this@DotApp, BuildConfig.VERSION_CODE)
        }
    }
}
