package dev.cordless.loft.dual

import android.annotation.SuppressLint
import android.content.Intent
import android.content.res.Configuration
import android.os.Bundle
import android.view.Display
import android.view.KeyEvent
import android.view.MotionEvent
import androidx.activity.ComponentActivity
import androidx.activity.OnBackPressedCallback
import androidx.activity.compose.setContent
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import dev.cordless.loft.AppContainer
import dev.cordless.loft.core.input.PadAction
import dev.cordless.loft.loft
import dev.cordless.loft.ui.shell.LoftRoot

/** What both screens have in common: draw the shared session and pass every input to it. */
abstract class LoftActivity : ComponentActivity() {
    protected val app: AppContainer by lazy { loft }

    /** Reactive display id so Compose and role sync stay in step if Android moves this activity between displays. */
    private var currentScreenId by mutableIntStateOf(Display.DEFAULT_DISPLAY)

    protected val screenId: Int
        get() = currentScreenId

    protected val isWindowAttached: Boolean
        get() = window?.peekDecorView()?.isAttachedToWindow == true

    /**
     * Prefers [getDisplay] (API 30+), which ActivityThread updates immediately when Android
     * reparents an activity onto another display; [View.getDisplay] on the decor view can lag
     * behind on the old display until the next traversal. Uses [Window.peekDecorView] so calling
     * this early never forces DecorView installation before [onCreate].
     */
    protected fun resolveDisplayId(): Int =
        display?.displayId
            ?: window?.peekDecorView()?.display?.displayId
            ?: Display.DEFAULT_DISPLAY

    protected fun refreshScreenId(): Int {
        val actual = resolveDisplayId()
        if (actual != currentScreenId) {
            currentScreenId = actual
            onScreenIdChanged(actual)
        }
        return actual
    }

    protected open fun onScreenIdChanged(newId: Int) {}

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        currentScreenId = resolveDisplayId()
        WindowCompat.setDecorFitsSystemWindows(window, false)
        onBackPressedDispatcher.addCallback(
            this,
            object : OnBackPressedCallback(true) {
                override fun handleOnBackPressed() = app.focus.press(PadAction.Back)
            },
        )
        setContent { LoftRoot(app, currentScreenId) }
        window.decorView.post {
            refreshScreenId()
            hideSystemBars()
        }
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        refreshScreenId()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        refreshScreenId()
        window?.peekDecorView()?.post { refreshScreenId() }
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        refreshScreenId()
        window?.peekDecorView()?.post { refreshScreenId() }
    }

    override fun onStart() {
        super.onStart()
        refreshScreenId()
    }

    override fun onResume() {
        super.onResume()
        refreshScreenId()
        app.host = this
        app.status.refresh()
        // Only one display has window focus at a time, so waiting for focus would leave bars on the other.
        hideSystemBars()
    }

    override fun onTopResumedActivityChanged(isTopResumedActivity: Boolean) {
        super.onTopResumedActivityChanged(isTopResumedActivity)
        if (isTopResumedActivity) refreshScreenId()
    }

    override fun onPause() {
        app.focus.reset()
        super.onPause()
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) {
            refreshScreenId()
            app.host = this
            hideSystemBars()
        } else {
            app.focus.reset()
        }
    }

    // Overriding this is the documented way to see every key; lint flags the androidx base class.
    @SuppressLint("RestrictedApi")
    override fun dispatchKeyEvent(event: KeyEvent): Boolean =
        app.focus.onKey(event) || super.dispatchKeyEvent(event)

    override fun dispatchGenericMotionEvent(event: MotionEvent): Boolean =
        app.focus.onMotion(event) || super.dispatchGenericMotionEvent(event)

    private fun hideSystemBars() {
        WindowInsetsControllerCompat(window, window.decorView).apply {
            systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            hide(WindowInsetsCompat.Type.systemBars())
        }
    }
}
