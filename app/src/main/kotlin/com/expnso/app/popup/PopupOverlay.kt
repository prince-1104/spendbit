package com.expnso.app.popup

import android.app.Application
import android.content.Context
import android.graphics.PixelFormat
import android.hardware.display.DisplayManager
import android.os.Build
import android.view.Display
import android.view.WindowManager
import android.view.WindowManager.LayoutParams
import androidx.activity.OnBackPressedDispatcher
import androidx.activity.OnBackPressedDispatcherOwner
import androidx.activity.setViewTreeOnBackPressedDispatcherOwner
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
import com.expnso.app.ui.ExpnsoTheme

/** A window above other apps that holds the payment card. It stands in for the activity that Compose expects. */
class PopupOverlay(private val app: Context) : SavedStateRegistryOwner, ViewModelStoreOwner, OnBackPressedDispatcherOwner {
    private val registry = LifecycleRegistry(this)
    private val saved = SavedStateRegistryController.create(this)
    override val lifecycle: Lifecycle get() = registry
    override val savedStateRegistry get() = saved.savedStateRegistry
    override val viewModelStore = ViewModelStore()
    /** Never called: the window does not take the keyboard, so Back goes to the app underneath. */
    override val onBackPressedDispatcher = OnBackPressedDispatcher()

    private val model = PopupViewModel(app.applicationContext as Application).also { viewModelStore.put("popup", it) }
    private var windows: WindowManager? = null
    private var view: ComposeView? = null
    var closed = false
        private set

    fun add(paymentId: Long) { model.add(paymentId) }
    fun remove(paymentId: Long) = model.remove(paymentId)

    fun open(paymentId: Long) {
        val context = windowContext()
        val card = ComposeView(context).apply {
            setViewTreeLifecycleOwner(this@PopupOverlay)
            setViewTreeSavedStateRegistryOwner(this@PopupOverlay)
            setViewTreeViewModelStoreOwner(this@PopupOverlay)
            setViewTreeOnBackPressedDispatcherOwner(this@PopupOverlay)
            setContent { ExpnsoTheme { PaymentPopup(model, onClose = ::close) } }
        }
        saved.performRestore(null)
        registry.currentState = Lifecycle.State.RESUMED
        val manager = context.getSystemService(WindowManager::class.java)
        manager.addView(card, params())
        windows = manager
        view = card
        add(paymentId)
    }

    fun close() {
        if (closed) return
        closed = true
        registry.currentState = Lifecycle.State.DESTROYED
        viewModelStore.clear()
        view?.let { windows?.removeViewImmediate(it) }
        view = null
    }

    private fun windowContext(): Context {
        if (Build.VERSION.SDK_INT < 30) return app
        val display = app.getSystemService(DisplayManager::class.java).getDisplay(Display.DEFAULT_DISPLAY)
        return app.createDisplayContext(display).createWindowContext(LayoutParams.TYPE_APPLICATION_OVERLAY, null)
    }

    private fun params() = LayoutParams(
        LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT, LayoutParams.TYPE_APPLICATION_OVERLAY,
        LayoutParams.FLAG_NOT_FOCUSABLE or LayoutParams.FLAG_LAYOUT_IN_SCREEN or LayoutParams.FLAG_HARDWARE_ACCELERATED,
        PixelFormat.TRANSLUCENT,
    ).apply { title = "SpendBit payment card" }
}
