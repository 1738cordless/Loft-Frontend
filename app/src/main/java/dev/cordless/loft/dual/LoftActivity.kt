package dev.cordless.loft.dual

import android.annotation.SuppressLint
import android.os.Bundle
import android.view.Display
import android.view.KeyEvent
import android.view.MotionEvent
import androidx.activity.ComponentActivity
import androidx.activity.OnBackPressedCallback
import androidx.activity.compose.setContent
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

    protected val screenId: Int
        get() = display?.displayId ?: Display.DEFAULT_DISPLAY

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        onBackPressedDispatcher.addCallback(
            this,
            object : OnBackPressedCallback(true) {
                override fun handleOnBackPressed() = app.focus.press(PadAction.Back)
            },
        )
        setContent { LoftRoot(app, screenId) }
        window.decorView.post(::hideSystemBars)
    }

    override fun onResume() {
        super.onResume()
        app.host = this
        app.status.refresh()
        // Only one display has window focus at a time, so waiting for focus would leave bars on the other.
        hideSystemBars()
    }

    override fun onPause() {
        app.focus.reset()
        super.onPause()
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) hideSystemBars() else app.focus.reset()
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
