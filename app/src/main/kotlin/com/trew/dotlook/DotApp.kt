package com.trew.dotlook

import android.app.Application
import com.trew.dotlook.core.AppScope
import com.trew.dotlook.core.SafeMode
import com.trew.dotlook.design.DotFont
import com.trew.dotlook.design.Glyphs
import com.trew.dotlook.revert.RevertEngine
import dagger.hilt.android.HiltAndroidApp
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltAndroidApp
class DotApp : Application() {
    @Inject lateinit var safeMode: SafeMode
    @Inject lateinit var engine: RevertEngine

    override fun onCreate() {
        super.onCreate()
        DotFont.load(this)
        Glyphs.load(this)
        AppScope.launch {
            safeMode.checkCrashes()
            engine.recover()
        }
    }
}
