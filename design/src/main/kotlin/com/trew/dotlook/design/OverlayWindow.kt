package com.trew.dotlook.design

import android.content.Context
import android.graphics.PixelFormat
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.view.WindowManager
import android.view.WindowManager.LayoutParams
import android.window.OnBackInvokedDispatcher
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.ComposeView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.ViewModelStoreOwner
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.lifecycle.setViewTreeViewModelStoreOwner
import androidx.savedstate.SavedStateRegistryController
import androidx.savedstate.SavedStateRegistryOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner

/**
 * Compose expects to live inside an Activity, which provides a lifecycle and saved state.
 * Services and keyboards have neither, so this object plays that role for them.
 */
class ComposeOwner : SavedStateRegistryOwner, ViewModelStoreOwner {
    private val registry = LifecycleRegistry(this)
    private val saved = SavedStateRegistryController.create(this).apply { performRestore(null) }
    override val lifecycle: Lifecycle get() = registry
    override val savedStateRegistry get() = saved.savedStateRegistry
    override val viewModelStore = ViewModelStore()

    fun attach(view: View) {
        view.setViewTreeLifecycleOwner(this)
        view.setViewTreeSavedStateRegistryOwner(this)
        view.setViewTreeViewModelStoreOwner(this)
    }

    fun resume() { registry.currentState = Lifecycle.State.RESUMED }
    fun destroy() {
        registry.currentState = Lifecycle.State.DESTROYED
        viewModelStore.clear()
    }
}

/** A Compose window drawn over other apps by the accessibility service. Call from the main thread. */
class OverlayWindow(
    private val context: Context,
    val params: LayoutParams,
    private val onBack: (() -> Unit)? = null, // only for focusable windows
    private val place: GlassPlace = GlassPlace.POPUP,
    private val content: @Composable () -> Unit,
) {
    private val manager = context.getSystemService(WindowManager::class.java)
    private var view: ComposeView? = null
    private var owner: ComposeOwner? = null
    val isShown get() = view != null

    fun show() {
        if (view != null) return
        val newOwner = ComposeOwner()
        val newView = ComposeView(context).apply {
            newOwner.attach(this)
            setContent { DotTheme(place = place, content = content) }
        }
        manager.addView(newView, params)
        onBack?.let { back ->
            // Gestures report Back through this callback, a keyboard sends a key.
            newView.findOnBackInvokedDispatcher()?.registerOnBackInvokedCallback(OnBackInvokedDispatcher.PRIORITY_DEFAULT) { back() }
            newView.setOnKeyListener { _, code, e -> (code == KeyEvent.KEYCODE_BACK).also { if (it && e.action == KeyEvent.ACTION_UP) back() } }
            newView.isFocusableInTouchMode = true
        }
        newOwner.resume()
        view = newView
        owner = newOwner
    }

    fun update(change: LayoutParams.() -> Unit) {
        params.change()
        view?.let { manager.updateViewLayout(it, params) }
    }

    fun hide() {
        val v = view ?: return
        view = null // first, because removing the window cancels a touch and its handler asks isShown
        owner?.destroy()
        owner = null
        manager.removeViewImmediate(v)
    }

    companion object {
        /** Parameters for an accessibility overlay that never takes keyboard focus unless [focusable]. */
        fun params(
            width: Int = LayoutParams.MATCH_PARENT,
            height: Int = LayoutParams.WRAP_CONTENT,
            gravity: Int = Gravity.TOP or Gravity.START,
            touchable: Boolean = true,
            focusable: Boolean = false,
        ) = LayoutParams(
            width, height, LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            LayoutParams.FLAG_LAYOUT_IN_SCREEN or LayoutParams.FLAG_LAYOUT_NO_LIMITS or
                LayoutParams.FLAG_HARDWARE_ACCELERATED or
                (if (focusable) 0 else LayoutParams.FLAG_NOT_FOCUSABLE) or
                (if (touchable) 0 else LayoutParams.FLAG_NOT_TOUCHABLE),
            PixelFormat.TRANSLUCENT,
        ).apply {
            this.gravity = gravity
            layoutInDisplayCutoutMode = LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
            title = "DotLook"
        }
    }
}
