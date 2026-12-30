package dev.cordless.loft.dual

import android.os.Bundle
import dev.cordless.loft.core.device.DebugLog
import java.lang.ref.WeakReference

/** The other display. It draws whichever part the session gives that display, and owns nothing. */
class SecondScreenActivity : LoftActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        current = WeakReference(this)
        if (screenId == app.mainDisplayId) {
            // Some firmware ignores the requested display. One screen for everything beats two on top of each other.
            DebugLog.add("Screens", "the second screen opened on the main display; using one screen")
            app.secondScreenRefused = true
            finish()
        }
    }

    override fun onDestroy() {
        if (current.get() === this) current = WeakReference(null)
        super.onDestroy()
    }

    companion object {
        private var current = WeakReference<SecondScreenActivity>(null)

        fun isOpenOn(displayId: Int) = current.get()?.let { !it.isFinishing && it.screenId == displayId } == true

        fun close() {
            current.get()?.finishAndRemoveTask()
        }
    }
}
