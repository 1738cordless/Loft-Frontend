package dev.cordless.loft.dual

import android.app.ActivityOptions
import android.content.Intent
import android.os.Bundle
import android.os.SystemClock
import android.view.Display
import androidx.compose.runtime.snapshotFlow
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import dev.cordless.loft.core.device.DebugLog
import dev.cordless.loft.core.display.ScreenRoles
import kotlinx.coroutines.launch

/** What [MainActivity] should do with [SecondScreenActivity] for the current display state. */
internal sealed interface SecondScreenAction {
    data object None : SecondScreenAction
    data object Close : SecondScreenAction
    data class Launch(val displayId: Int, val closeExistingFirst: Boolean) : SecondScreenAction
}

internal fun secondScreenAction(
    roles: ScreenRoles,
    mainDisplayId: Int,
    currentSecondDisplayId: Int?,
    isSecondVisible: Boolean,
): SecondScreenAction {
    val target = roles.otherThan(mainDisplayId)
        ?: return if (currentSecondDisplayId != null) SecondScreenAction.Close else SecondScreenAction.None
    if (isSecondVisible && currentSecondDisplayId == target) return SecondScreenAction.None
    val closeFirst = currentSecondDisplayId != null && currentSecondDisplayId != target
    return SecondScreenAction.Launch(target, closeExistingFirst = closeFirst)
}

/** Loft itself. On dual-screen devices it also opens [SecondScreenActivity] on the other display. */
class MainActivity : LoftActivity() {
    private var shownAt = 0L
    private var isBehindApp = false
    private var launchingDisplayId = Display.INVALID_DISPLAY
    private var launchingAt = 0L

    override fun onCreate(savedInstanceState: Bundle?) {
        app.mainDisplayId = resolveDisplayId()
        super.onCreate(savedInstanceState)
        lifecycleScope.launch {
            // Wait until MainActivity is RESUMED so we never race a launcher (e.g. iiSU) transition
            // on the opposite display, and so returning to Loft restores a covered second screen.
            repeatOnLifecycle(Lifecycle.State.RESUMED) {
                snapshotFlow { Triple(app.isReady, app.roles, screenId) }.collect { (ready, roles, mainId) ->
                    if (!ready) return@collect
                    syncSecondScreen(roles, mainId)
                }
            }
        }
    }

    override fun onScreenIdChanged(newId: Int) {
        app.mainDisplayId = newId
        DebugLog.add("Screens", "main activity moved to display $newId")
    }

    override fun onStart() {
        super.onStart()
        shownAt = SystemClock.uptimeMillis()
        app.mainDisplayId = screenId
        app.screens.refresh()
        app.feedback.sounds.hush()
        app.updater.checkIfDue()
    }

    override fun onStop() {
        super.onStop()
        launchingDisplayId = Display.INVALID_DISPLAY
        // Some apps close one of their pages and open the next, and Loft shows for a moment in between.
        val wasGlimpse = isBehindApp && SystemClock.uptimeMillis() - shownAt < GLIMPSE
        isBehindApp = app.keepSecondScreen || wasGlimpse
        // Leaving Loft leaves both screens, unless Loft itself just opened something on this one.
        if (!isChangingConfigurations && !isBehindApp) SecondScreenActivity.close()
        app.keepSecondScreen = false
    }

    private fun syncSecondScreen(roles: ScreenRoles, mainId: Int) {
        when (val action = secondScreenAction(roles, mainId, SecondScreenActivity.currentDisplayId(), SecondScreenActivity.isVisible())) {
            SecondScreenAction.None -> Unit
            SecondScreenAction.Close -> {
                launchingDisplayId = Display.INVALID_DISPLAY
                SecondScreenActivity.close()
            }
            is SecondScreenAction.Launch -> {
                if (action.closeExistingFirst) {
                    launchingDisplayId = Display.INVALID_DISPLAY
                    SecondScreenActivity.close()
                }
                openSecond(action.displayId)
            }
        }
    }

    private fun openSecond(displayId: Int) {
        val now = SystemClock.uptimeMillis()
        if (launchingDisplayId == displayId && now - launchingAt < LAUNCH_COOLDOWN) return
        launchingDisplayId = displayId
        launchingAt = now
        val intent = Intent(this, SecondScreenActivity::class.java)
            .putExtra(SecondScreenActivity.EXTRA_TARGET_DISPLAY, displayId)
            // MULTIPLE_TASK with standard launchMode guarantees a clean task on the requested
            // display instead of pulling or reparenting an older task across displays.
            .addFlags(
                Intent.FLAG_ACTIVITY_NEW_TASK or
                    Intent.FLAG_ACTIVITY_MULTIPLE_TASK or
                    Intent.FLAG_ACTIVITY_NO_ANIMATION,
            )
        try {
            startActivity(intent, ActivityOptions.makeBasic().setLaunchDisplayId(displayId).toBundle())
            DebugLog.add("Screens", "opening the second screen on $displayId")
        } catch (e: SecurityException) {
            launchingDisplayId = Display.INVALID_DISPLAY
            DebugLog.add("Screens", "display $displayId refused Loft: ${e.message}")
            app.secondScreenRefused = true
        }
    }

    private companion object {
        const val GLIMPSE = 1500L
        const val LAUNCH_COOLDOWN = 400L
    }
}
