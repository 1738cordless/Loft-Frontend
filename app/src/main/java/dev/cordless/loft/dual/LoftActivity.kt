package dev.cordless.loft.dual

import android.annotation.SuppressLint
import android.content.ActivityNotFoundException
import android.content.Intent
import android.content.res.Configuration
import android.os.Bundle
import android.view.Display
import android.view.KeyEvent
import android.view.MotionEvent
import androidx.activity.ComponentActivity
import androidx.activity.OnBackPressedCallback
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import dev.cordless.loft.core.storage.startingInStorage
import dev.cordless.loft.AppContainer
import dev.cordless.loft.core.input.PadAction
import dev.cordless.loft.loft
import dev.cordless.loft.ui.shell.LoftRoot

/** What both screens have in common: draw the shared session and pass every input to it. */
abstract class LoftActivity : ComponentActivity() {
    protected val app: AppContainer by lazy { loft }
    private val romFolder = folderPicker { uri, flags -> app.library.folders.choose(uri, flags) }

    private fun folderPicker(onPicked: (uri: String, flags: Int) -> Unit) = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        app.keepSecondScreen = false
        if (result.resultCode != RESULT_OK) return@registerForActivityResult
        val intent = result.data ?: return@registerForActivityResult
        val uri = intent.data ?: return@registerForActivityResult
        if (uri.scheme == "content") onPicked(uri.toString(), intent.flags)
    }

    private val artworkPicker = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        app.keepSecondScreen = false
        app.session.artwork.picked(result.data?.data?.takeIf { result.resultCode == RESULT_OK })
    }

    /** One of its own, so an answer that comes after a restart still knows that the folder joins the others. */
    private val moreFolder = folderPicker { uri, flags -> app.library.folders.add(uri, flags) }

    internal fun chooseArtwork(folder: Boolean): Boolean {
        val intent = if (folder) Intent(Intent.ACTION_OPEN_DOCUMENT_TREE) else
            Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("image/*").startingInStorage()
        intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        return try {
            app.keepSecondScreen = true
            artworkPicker.launch(intent)
            true
        } catch (_: ActivityNotFoundException) {
            app.keepSecondScreen = false
            false
        } catch (_: SecurityException) {
            app.keepSecondScreen = false
            false
        }
    }

    internal fun chooseRomFolder(adds: Boolean = false): Boolean {
        val intent = Intent(Intent.ACTION_OPEN_DOCUMENT_TREE).addFlags(
            Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION or
                Intent.FLAG_GRANT_PREFIX_URI_PERMISSION,
        )
        return try {
            app.keepSecondScreen = true
            (if (adds) moreFolder else romFolder).launch(intent)
            true
        } catch (_: ActivityNotFoundException) {
            app.keepSecondScreen = false
            false
        } catch (_: SecurityException) {
            app.keepSecondScreen = false
            false
        }
    }

    /** Reactive display id so Compose and role sync stay in step if Android moves this activity between displays. */
    private val windowToken = Any()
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
            app.windows.moved(windowToken, actual)
            onScreenIdChanged(actual)
        }
        return actual
    }

    protected open fun onScreenIdChanged(newId: Int) {}

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        currentScreenId = resolveDisplayId()
        WindowCompat.setDecorFitsSystemWindows(window, false)
        hideSystemBars()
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
        app.library.plays.screenBack(refreshScreenId())
        app.windows.started(windowToken, currentScreenId)
    }

    override fun onStop() {
        app.windows.stopped(windowToken)
        if (!isChangingConfigurations) app.library.plays.screenCovered(screenId)
        super.onStop()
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

    /** A touch that wakes resting screens does nothing else, up to the moment the finger leaves. */
    private var isWaking = false

    override fun dispatchTouchEvent(event: MotionEvent): Boolean {
        if (event.actionMasked == MotionEvent.ACTION_DOWN) {
            SecondScreenActivity.handoff.disarm()
            isWaking = app.attention.touched()
        }
        return isWaking || super.dispatchTouchEvent(event)
    }

    override fun onPause() {
        app.focus.reset()
        super.onPause()
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        app.attention.window(this, hasFocus)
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
    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        if (event.action == KeyEvent.ACTION_DOWN) SecondScreenActivity.handoff.disarm()
        return app.focus.onKey(event) || super.dispatchKeyEvent(event)
    }

    override fun dispatchGenericMotionEvent(event: MotionEvent): Boolean {
        if (!app.focus.onMotion(event)) return super.dispatchGenericMotionEvent(event)
        SecondScreenActivity.handoff.disarm()
        return true
    }

    private fun hideSystemBars() {
        WindowInsetsControllerCompat(window, window.decorView).apply {
            systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            hide(WindowInsetsCompat.Type.systemBars())
        }
    }
}
