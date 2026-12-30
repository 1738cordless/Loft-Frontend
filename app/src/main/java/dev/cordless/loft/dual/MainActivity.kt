package dev.cordless.loft.dual

import android.app.ActivityOptions
import android.content.Intent
import android.os.Bundle
import android.os.SystemClock
import androidx.compose.runtime.snapshotFlow
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import dev.cordless.loft.core.device.DebugLog
import kotlinx.coroutines.launch

/** Loft itself. On dual-screen devices it also opens [SecondScreenActivity] on the other display. */
class MainActivity : LoftActivity() {
    private var shownAt = 0L
    private var isBehindApp = false

    override fun onCreate(savedInstanceState: Bundle?) {
        app.mainDisplayId = screenId
        super.onCreate(savedInstanceState)
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                snapshotFlow { app.isReady to app.roles }.collect { (ready, roles) ->
                    if (!ready) return@collect
                    val other = roles.otherThan(screenId)
                    if (other == null) SecondScreenActivity.close() else openSecond(other)
                }
            }
        }
    }

    override fun onStart() {
        super.onStart()
        shownAt = SystemClock.uptimeMillis()
        app.mainDisplayId = screenId
        app.feedback.sounds.hush()
        app.updater.checkIfDue()
    }

    override fun onStop() {
        super.onStop()
        // Some apps close one of their pages and open the next, and Loft shows for a moment in between.
        val wasGlimpse = isBehindApp && SystemClock.uptimeMillis() - shownAt < GLIMPSE
        isBehindApp = app.keepSecondScreen || wasGlimpse
        // Leaving Loft leaves both screens, unless Loft itself just opened something on this one.
        if (!isChangingConfigurations && !isBehindApp) SecondScreenActivity.close()
        app.keepSecondScreen = false
    }

    private fun openSecond(displayId: Int) {
        if (SecondScreenActivity.isOpenOn(displayId)) return
        val intent = Intent(this, SecondScreenActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_NO_ANIMATION)
        try {
            startActivity(intent, ActivityOptions.makeBasic().setLaunchDisplayId(displayId).toBundle())
            DebugLog.add("Screens", "opening the second screen on $displayId")
        } catch (e: SecurityException) {
            DebugLog.add("Screens", "display $displayId refused Loft: ${e.message}")
            app.secondScreenRefused = true
        }
    }

    private companion object {
        const val GLIMPSE = 1500L
    }
}
