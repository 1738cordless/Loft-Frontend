package dev.cordless.loft.dual

import android.os.Bundle
import android.view.Display
import dev.cordless.loft.core.device.DebugLog
import java.lang.ref.WeakReference

/** Outcome of checking whether [SecondScreenActivity] landed on an independent display. */
internal enum class SecondDisplayCheck {
    /** On a distinct display from [MainActivity]. */
    Ok,

    /**
     * Shares a display with [MainActivity], but actually landed on the display we asked for
     * (meaning [MainActivity] moved onto this display, e.g. relaunched from iiSU). Close cleanly
     * without poisoning `secondScreenRefused` so [MainActivity] can reopen on the opposite panel.
     */
    CloseWithoutRefusing,

    /** Android ignored `setLaunchDisplayId` and placed both activities on the same display. */
    RefuseAndClose,
}

internal fun checkSecondDisplay(
    actualDisplayId: Int,
    mainDisplayId: Int,
    targetDisplayId: Int,
): SecondDisplayCheck {
    if (actualDisplayId != mainDisplayId) return SecondDisplayCheck.Ok
    if (targetDisplayId != Display.INVALID_DISPLAY && actualDisplayId == targetDisplayId) {
        return SecondDisplayCheck.CloseWithoutRefusing
    }
    return SecondDisplayCheck.RefuseAndClose
}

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
        val target = intent.getIntExtra(EXTRA_TARGET_DISPLAY, Display.INVALID_DISPLAY)
        DebugLog.add("Screens", "second screen created on display $screenId (target=$target, main=${app.mainDisplayId})")
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        verifyDisplay()
    }

    override fun onStart() {
        super.onStart()
        isStarted = true
    }

    override fun onResume() {
        super.onResume()
        if (isWindowAttached) {
            verifyDisplay()
        } else {
            window?.peekDecorView()?.post { if (isStarted) verifyDisplay() }
        }
    }

    override fun onStop() {
        isStarted = false
        super.onStop()
    }

    override fun onScreenIdChanged(newId: Int) {
        DebugLog.add("Screens", "second screen moved to display $newId")
        if (isStarted && isWindowAttached) verifyDisplay()
    }

    override fun onDestroy() {
        if (current.get() === this) current = WeakReference(null)
        DebugLog.add("Screens", "second screen destroyed on display $screenId")
        super.onDestroy()
    }

    private fun verifyDisplay() {
        if (isFinishing || isDestroyed) return
        val target = intent.getIntExtra(EXTRA_TARGET_DISPLAY, Display.INVALID_DISPLAY)
        when (checkSecondDisplay(screenId, app.mainDisplayId, target)) {
            SecondDisplayCheck.Ok -> {
                if (target != Display.INVALID_DISPLAY && screenId != target) {
                    DebugLog.add("Screens", "second screen opened on display $screenId instead of $target")
                }
            }
            SecondDisplayCheck.CloseWithoutRefusing -> {
                DebugLog.add(
                    "Screens",
                    "second screen on $screenId now shares display with main (target=$target); closing for relocate",
                )
                finishAndRemoveTask()
            }
            SecondDisplayCheck.RefuseAndClose -> {
                // Some firmware ignores the requested display. One screen for everything beats two on top of each other.
                DebugLog.add(
                    "Screens",
                    "second screen opened on display $screenId (same as main, wanted $target); using one screen",
                )
                app.secondScreenRefused = true
                finishAndRemoveTask()
            }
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
