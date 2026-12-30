package dev.cordless.loft.dual

import android.os.Bundle
import android.view.Display
import dev.cordless.loft.core.device.DebugLog
import java.lang.ref.WeakReference

/** The other display. It draws whichever part the session gives that display, and owns nothing. */
class SecondScreenActivity : LoftActivity() {
    private var isStarted = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val previous = current.get()
        if (previous != null && previous !== this && !previous.isFinishing) {
            previous.finishAndRemoveTask()
        }
        current = WeakReference(this)
    }

    override fun onStart() {
        super.onStart()
        isStarted = true
        verifyDisplay()
    }

    override fun onStop() {
        isStarted = false
        super.onStop()
    }

    override fun onScreenIdChanged(newId: Int) {
        if (isStarted) verifyDisplay()
    }

    override fun onDestroy() {
        if (current.get() === this) current = WeakReference(null)
        super.onDestroy()
    }

    private fun verifyDisplay() {
        if (isFinishing) return
        if (screenId == app.mainDisplayId) {
            // Some firmware ignores the requested display. One screen for everything beats two on top of each other.
            DebugLog.add("Screens", "the second screen opened on display $screenId (same as main); using one screen")
            app.secondScreenRefused = true
            finishAndRemoveTask()
            return
        }
        val target = intent.getIntExtra(EXTRA_TARGET_DISPLAY, Display.INVALID_DISPLAY)
        if (target != Display.INVALID_DISPLAY && screenId != target) {
            DebugLog.add("Screens", "the second screen opened on display $screenId instead of $target")
        }
    }

    companion object {
        const val EXTRA_TARGET_DISPLAY = "dev.cordless.loft.extra.TARGET_DISPLAY"

        private var current = WeakReference<SecondScreenActivity>(null)

        fun currentDisplayId(): Int? = current.get()?.takeIf { !it.isFinishing && !it.isDestroyed }?.screenId

        fun isVisible(): Boolean = current.get()?.let { !it.isFinishing && !it.isDestroyed && it.isStarted } == true

        fun isOpenOn(displayId: Int): Boolean = isVisible() && currentDisplayId() == displayId

        fun close() {
            current.get()?.let { activity ->
                if (!activity.isFinishing && !activity.isDestroyed) activity.finishAndRemoveTask()
            }
        }
    }
}
