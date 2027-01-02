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
     * (meaning [MainActivity] moved onto this display, e.g. opened again from a launcher). Close cleanly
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

/**
 * Whether an arriving [SecondScreenActivity] launch still matches the latest active request.
 * Rejects launches superseded by a newer launch (out-of-order `onCreate`) and launches cancelled
 * by [SecondScreenActivity.close] while the activity was still in flight.
 */
internal fun isLaunchTokenCurrent(intentToken: Long, activeToken: Long): Boolean =
    intentToken > 0L && intentToken == activeToken

/** The other display. It draws whichever part the session gives that display, and owns nothing. */
class SecondScreenActivity : LoftActivity() {
    private var isStarted = false
    private var launchHandoff: SecondHandoff? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val token = intent.getLongExtra(EXTRA_LAUNCH_TOKEN, 0L)
        val active = currentActiveToken()
        if (!isLaunchTokenCurrent(token, active)) {
            DebugLog.add("Screens", "ignoring stale second screen launch (token=$token, active=$active)")
            finishAndRemoveTask()
            return
        }
        val previous = current.get()
        if (previous != null && previous !== this && !previous.isFinishing) {
            previous.finishAndRemoveTask()
        }
        current = WeakReference(this)
        // Capture this launch's signal, never the one belonging to a replacement task.
        launchHandoff = handoff
        val target = intent.getIntExtra(EXTRA_TARGET_DISPLAY, Display.INVALID_DISPLAY)
        DebugLog.add(
            "Screens",
            "second screen created on display $screenId (target=$target, main=${app.mainDisplayId}, token=$token)",
        )
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        verifyDisplay()
        val launch = launchHandoff ?: return
        window.decorView.viewTreeObserver.registerFrameCommitCallback { launch.drawn() }
    }

    override fun onTopResumedActivityChanged(isTopResumedActivity: Boolean) {
        super.onTopResumedActivityChanged(isTopResumedActivity)
        if (isTopResumedActivity) launchHandoff?.regainedForeground() else launchHandoff?.lostForeground()
    }

    override fun onPause() {
        launchHandoff?.lostForeground()
        super.onPause()
    }

    override fun onStart() {
        super.onStart()
        isStarted = !isFinishing
    }

    override fun onResume() {
        super.onResume()
        launchHandoff?.regainedForeground()
        if (isFinishing) return
        if (isWindowAttached) {
            verifyDisplay()
        } else {
            window?.peekDecorView()?.post { if (isStarted && !isFinishing) verifyDisplay() }
        }
    }

    override fun onStop() {
        isStarted = false
        super.onStop()
        if (current.get() === this && !isFinishing && !isChangingConfigurations &&
            isLaunchTokenCurrent(intent.getLongExtra(EXTRA_LAUNCH_TOKEN, 0L), currentActiveToken())) {
            launchHandoff?.covered()
        }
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
        const val EXTRA_LAUNCH_TOKEN = "dev.cordless.loft.extra.LAUNCH_TOKEN"

        private var nextToken = 0L
        private var activeToken = 0L
        internal var handoff = SecondHandoff()
            private set
        private var current = WeakReference<SecondScreenActivity>(null)

        @Synchronized
        fun nextLaunchToken(): Long {
            val token = ++nextToken
            activeToken = token
            handoff = SecondHandoff()
            return token
        }

        @Synchronized
        fun invalidateLaunchToken(token: Long) {
            if (activeToken == token) activeToken = 0L
        }

        @Synchronized
        private fun currentActiveToken(): Long = activeToken

        fun currentDisplayId(): Int? = current.get()?.takeIf { !it.isFinishing && !it.isDestroyed }?.screenId

        fun isVisible(): Boolean = current.get()?.let { !it.isFinishing && !it.isDestroyed && it.isStarted } == true

        fun isOpenOn(displayId: Int): Boolean = isVisible() && currentDisplayId() == displayId

        fun close() {
            synchronized(this) {
                // Invalidate any in-flight launch that has not reached onCreate() yet.
                activeToken = 0L
                handoff = SecondHandoff()
            }
            current.get()?.let { activity ->
                if (!activity.isFinishing && !activity.isDestroyed) activity.finishAndRemoveTask()
            }
        }
    }
}
