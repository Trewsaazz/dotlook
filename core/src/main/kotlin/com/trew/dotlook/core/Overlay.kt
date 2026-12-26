package com.trew.dotlook.core

import android.view.KeyEvent

/** One feature that runs inside the accessibility service, usually by drawing over other apps. All calls come on the main thread. */
interface Overlay {
    val feature: Feature
    /** The feature was switched on, or its service just started. */
    fun start() {}
    /** The screen changed: another app, full screen, rotation, lock... */
    fun scene(scene: Scene) {}
    /** Remove every window at once. */
    fun stop()
    fun key(event: KeyEvent): Boolean = false
}
