package dev.cordless.loft.dual

import android.app.ActivityOptions
import android.content.Intent
import android.os.Bundle
import android.os.SystemClock
import android.view.Display
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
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
    restoreIfCovered: Boolean = false,
): SecondScreenAction {
    val target = roles.otherThan(mainDisplayId)
        ?: return if (currentSecondDisplayId != null) SecondScreenAction.Close else SecondScreenAction.None
    if (currentSecondDisplayId == target) {
        if (isSecondVisible || !restoreIfCovered) return SecondScreenAction.None
        return SecondScreenAction.Launch(target, closeExistingFirst = false)
    }
    val closeFirst = currentSecondDisplayId != null
    return SecondScreenAction.Launch(target, closeExistingFirst = closeFirst)
}

/** Loft itself. On dual-screen devices it also opens [SecondScreenActivity] on the other display. */
class MainActivity : LoftActivity() {
    private var shownAt = 0L
    private var isBehindApp = false
    private var launchingDisplayId = Display.INVALID_DISPLAY
    private var launchingAt = 0L
    private var restoreSecondOnResume = false
    private var relaunchTick by mutableIntStateOf(0)

    override fun onCreate(savedInstanceState: Bundle?) {
        app.mainDisplayId = resolveDisplayId()
        super.onCreate(savedInstanceState)
        lifecycleScope.launch {
            // Wait until MainActivity is RESUMED so we never race a launcher (e.g. iiSU) transition
            // on the opposite display, and so explicit re-launches restore a covered second screen
            // without ever stealing focus from a game running on the opposite display.
            repeatOnLifecycle(Lifecycle.State.RESUMED) {
                snapshotFlow { SyncInput(app.isReady, app.roles, screenId, relaunchTick) }.collect { (ready, roles, mainId, _) ->
                    if (!ready) return@collect
                    syncSecondScreen(roles, mainId)
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        restoreSecondOnResume = true
        super.onNewIntent(intent)
        relaunchTick++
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
        restoreSecondOnResume = false
        // Some apps close one of their pages and open the next, and Loft shows for a moment in between.
        val wasGlimpse = isBehindApp && SystemClock.uptimeMillis() - shownAt < GLIMPSE
        isBehindApp = app.keepSecondScreen || wasGlimpse
        // Leaving Loft leaves both screens, unless Loft itself just opened something on this one.
        if (!isChangingConfigurations && !isBehindApp) SecondScreenActivity.close()
        app.keepSecondScreen = false
    }

    private fun syncSecondScreen(roles: ScreenRoles, mainId: Int) {
        val restoreIfCovered = restoreSecondOnResume
        restoreSecondOnResume = false
        when (
            val action = secondScreenAction(
                roles = roles,
                mainDisplayId = mainId,
                currentSecondDisplayId = SecondScreenActivity.currentDisplayId(),
                isSecondVisible = SecondScreenActivity.isVisible(),
                restoreIfCovered = restoreIfCovered,
            )
        ) {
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

    private data class SyncInput(val ready: Boolean, val roles: ScreenRoles, val mainId: Int, val tick: Int)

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
