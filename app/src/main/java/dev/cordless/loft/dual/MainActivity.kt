package dev.cordless.loft.dual

import android.app.ActivityManager
import android.app.ActivityOptions
import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.Looper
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
import dev.cordless.loft.ui.theme.Loft
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/** Only watch the first launcher transition. A timeout is never an instruction to take focus. */
internal class SecondHandoff {
    private val frame = CompletableDeferred<Unit>()
    private val leaving = CompletableDeferred<Boolean>()
    private val interruption = CompletableDeferred<Boolean>()

    fun drawn() { frame.complete(Unit) }
    fun lostForeground() { leaving.complete(frame.isCompleted) }
    fun regainedForeground() { if (leaving.isCompleted) disarm() }
    fun covered() { interruption.complete(frame.isCompleted && leaving.isCompleted) }
    fun disarm() {
        if (!leaving.isCompleted) leaving.complete(false)
        if (!interruption.isCompleted) interruption.complete(false)
    }

    suspend fun awaitInterruption(): Boolean {
        withTimeoutOrNull(4000L) { frame.await() } ?: return false
        // Android may defer onStop until the covering window's animation has finished.
        // Only an early loss of foreground qualifies. A focus transfer alone is not a stop.
        if (withTimeoutOrNull(1100L) { leaving.await() } != true) return false
        return withTimeoutOrNull(1250L) { interruption.await() } == true
    }
}

private fun Intent.isLauncherEntry() = action == Intent.ACTION_MAIN &&
    (hasCategory(Intent.CATEGORY_LAUNCHER) || hasCategory(Intent.CATEGORY_HOME))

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

/**
 * Whether [MainActivity.onStop] represents genuinely leaving Loft (so the second screen should
 * close once the stop settles) versus staying behind an app Loft launched or rotating/recreating.
 */
internal fun shouldCloseSecondOnStop(
    isChangingConfigurations: Boolean,
    keepSecondScreen: Boolean,
    wasBehindApp: Boolean,
    shownForMs: Long,
    glimpseMs: Long = 1500L,
): Boolean {
    val wasGlimpse = wasBehindApp && shownForMs < glimpseMs
    val behindApp = keepSecondScreen || wasGlimpse
    return !isChangingConfigurations && !behindApp
}

/**
 * Whether [MainActivity] should issue one bounded retry after launching [SecondScreenActivity]
 * onto [targetDisplayId]. Guards against a dual-screen launcher (e.g. one with its own bottom
 * `SecondaryHomeActivity`) briefly re-asserting itself over the external display during a launch
 * from the internal display, without ever stealing focus from a game/app Loft launched.
 */
internal fun shouldRetrySecondLaunch(
    targetDisplayId: Int,
    currentDesiredDisplayId: Int?,
    isSecondOpenOnTarget: Boolean,
    isMainResumed: Boolean,
    secondScreenRefused: Boolean,
    isBehindApp: Boolean,
    keepSecondScreen: Boolean,
    launchedAppSince: Boolean,
    attempt: Int,
    maxRetries: Int = 1,
): Boolean =
    attempt < maxRetries &&
        isMainResumed &&
        !secondScreenRefused &&
        !isBehindApp &&
        !keepSecondScreen &&
        !launchedAppSince &&
        currentDesiredDisplayId == targetDisplayId &&
        !isSecondOpenOnTarget

/** Loft itself. On dual-screen devices it also opens [SecondScreenActivity] on the other display. */
class MainActivity : LoftActivity() {
    private val mainHandler = Handler(Looper.getMainLooper())
    private var pendingClose: Runnable? = null
    private var pendingVerify: Job? = null
    private var shownAt = 0L
    private var isBehindApp = false
    private var leftLoft = false
    private var launchingDisplayId = Display.INVALID_DISPLAY
    private var launchingAt = 0L
    private var restoreSecondOnResume = false
    private var launcherEntry = false
    private var relaunchTick by mutableIntStateOf(0)
    private var isReplaced = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Android keeps a home screen in a task of its own. Without this, one Loft opened with the Home button and one
        // opened from its icon would both be alive, and each would look after the second screen.
        current?.takeIf { it !== this }?.retire()
        current = this
        launcherEntry = savedInstanceState == null && intent.isLauncherEntry()
        app.mainDisplayId = screenId
        // Android brings back what it had put away; the player was already here.
        if (savedInstanceState != null) app.intro.cancel()
        DebugLog.add("Screens", "main activity created on display $screenId")
        lifecycleScope.launch {
            // Wait until MainActivity is RESUMED so we never race a launcher transition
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
        cancelPendingClose()
        cancelPendingVerify()
        launcherEntry = intent.isLauncherEntry()
        isBehindApp = false
        leftLoft = false
        launchingDisplayId = Display.INVALID_DISPLAY
        restoreSecondOnResume = true
        if (app.secondScreenRefused) {
            app.secondScreenRefused = false
            DebugLog.add("Screens", "relaunch intent; retrying second screen")
        }
        super.onNewIntent(intent)
        DebugLog.add("Screens", "main activity onNewIntent on display $screenId")
        relaunchTick++
    }

    override fun onScreenIdChanged(newId: Int) {
        app.mainDisplayId = newId
        launchingDisplayId = Display.INVALID_DISPLAY
        DebugLog.add("Screens", "main activity moved to display $newId")
    }

    override fun onStart() {
        cancelPendingClose()
        super.onStart()
        shownAt = SystemClock.uptimeMillis()
        app.mainDisplayId = screenId
        if (leftLoft) {
            leftLoft = false
            launcherEntry = intent.isLauncherEntry()
            // Returning to Loft from a launcher may bring the task to front without
            // delivering onNewIntent; restore the second screen and retry any prior refusal.
            restoreSecondOnResume = true
            if (app.secondScreenRefused) {
                app.secondScreenRefused = false
                DebugLog.add("Screens", "returning to Loft; retrying second screen")
            }
        }
        app.screens.refresh()
        app.feedback.sounds.hush()
        app.updater.checkIfDue()
    }

    override fun onResume() {
        cancelPendingClose()
        super.onResume()
        app.mainDisplayId = screenId
    }

    private fun retire() {
        DebugLog.add("Screens", "a newer main activity takes over from the one on display $screenId")
        isReplaced = true
        cancelPendingClose()
        cancelPendingVerify()
        finishAndRemoveTask()
    }

    override fun onStop() {
        super.onStop()
        launcherEntry = false
        cancelPendingVerify()
        // The second screen belongs to the newer one now.
        if (isReplaced) return
        launchingDisplayId = Display.INVALID_DISPLAY
        restoreSecondOnResume = false
        val shownFor = SystemClock.uptimeMillis() - shownAt
        // Some apps close one of their pages and open the next, and Loft shows for a moment in between.
        val wasGlimpse = isBehindApp && shownFor < GLIMPSE
        val keep = app.keepSecondScreen
        val shouldClose = shouldCloseSecondOnStop(isChangingConfigurations, keep, isBehindApp, shownFor, GLIMPSE)
        isBehindApp = keep || wasGlimpse
        app.keepSecondScreen = false
        DebugLog.add(
            "Screens",
            "main stopped on $screenId (changingConfig=$isChangingConfigurations, keep=$keep, behindApp=$isBehindApp, close=$shouldClose)",
        )
        // Leaving Loft leaves both screens, unless Loft itself just opened something on this one.
        if (shouldClose) {
            leftLoft = true
            scheduleSecondScreenClose()
        }
    }

    override fun onDestroy() {
        cancelPendingClose()
        cancelPendingVerify()
        if (current === this) current = null
        if (!isChangingConfigurations && !isBehindApp && !isReplaced) {
            SecondScreenActivity.close()
        }
        super.onDestroy()
    }

    private fun scheduleSecondScreenClose() {
        cancelPendingClose()
        val task = Runnable {
            pendingClose = null
            if (!lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED) && !isChangingConfigurations && !isBehindApp) {
                DebugLog.add("Screens", "closing second screen after main left foreground")
                SecondScreenActivity.close()
            }
        }
        pendingClose = task
        // Defer briefly so a display reparent or launcher transition (onStop -> onStart) never kills
        // the second screen, while genuinely leaving Loft still cleans up promptly.
        mainHandler.postDelayed(task, CLOSE_DELAY)
    }

    private fun cancelPendingClose() {
        pendingClose?.let {
            mainHandler.removeCallbacks(it)
            pendingClose = null
        }
    }

    private fun cancelPendingVerify() {
        pendingVerify?.cancel()
        pendingVerify = null
    }

    private fun scheduleSecondLaunchVerify(displayId: Int, startedAt: Long, attempt: Int) {
        cancelPendingVerify()
        if (attempt >= MAX_LAUNCH_RETRIES) return
        val handoff = SecondScreenActivity.handoff
        pendingVerify = lifecycleScope.launch {
            val interrupted = handoff.awaitInterruption()
            pendingVerify = null
            if (!interrupted || handoff !== SecondScreenActivity.handoff) return@launch
            val desired = app.roles.otherThan(screenId)
            val retry = shouldRetrySecondLaunch(
                targetDisplayId = displayId,
                currentDesiredDisplayId = desired,
                isSecondOpenOnTarget = SecondScreenActivity.isOpenOn(displayId),
                isMainResumed = lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED),
                secondScreenRefused = app.secondScreenRefused,
                isBehindApp = isBehindApp,
                keepSecondScreen = app.keepSecondScreen,
                launchedAppSince = app.lastAppLaunchAt >= startedAt,
                attempt = attempt,
                maxRetries = MAX_LAUNCH_RETRIES,
            )
            if (retry) {
                DebugLog.add(
                    "Screens",
                    "second screen not visible on $displayId during launcher handoff after ${SystemClock.uptimeMillis() - startedAt}ms; retrying",
                )
                openSecond(displayId, attempt = attempt + 1)
            }
        }
    }

    private fun syncSecondScreen(roles: ScreenRoles, mainId: Int) {
        val fromLauncher = launcherEntry
        launcherEntry = false
        val restoreIfCovered = restoreSecondOnResume
        restoreSecondOnResume = false
        val currentSecond = SecondScreenActivity.currentDisplayId()
        val secondVisible = SecondScreenActivity.isVisible()
        when (
            val action = secondScreenAction(
                roles = roles,
                mainDisplayId = mainId,
                currentSecondDisplayId = currentSecond,
                isSecondVisible = secondVisible,
                restoreIfCovered = restoreIfCovered,
            )
        ) {
            SecondScreenAction.None -> Unit
            SecondScreenAction.Close -> {
                DebugLog.add("Screens", "closing second screen on $currentSecond (single-screen mode)")
                cancelPendingVerify()
                launchingDisplayId = Display.INVALID_DISPLAY
                SecondScreenActivity.close()
            }
            is SecondScreenAction.Launch -> {
                if (action.closeExistingFirst) {
                    DebugLog.add("Screens", "closing second screen on $currentSecond before launching on ${action.displayId}")
                    launchingDisplayId = Display.INVALID_DISPLAY
                    SecondScreenActivity.close()
                }
                openSecond(action.displayId, fromLauncher = fromLauncher)
            }
        }
    }

    private data class SyncInput(val ready: Boolean, val roles: ScreenRoles, val mainId: Int, val tick: Int)

    private fun openSecond(displayId: Int, attempt: Int = 0, fromLauncher: Boolean = false) {
        val now = SystemClock.uptimeMillis()
        if (attempt == 0 && launchingDisplayId == displayId && now - launchingAt < LAUNCH_COOLDOWN) return
        cancelPendingVerify()
        launchingDisplayId = displayId
        launchingAt = now
        val token = SecondScreenActivity.nextLaunchToken()
        val intent = Intent(this, SecondScreenActivity::class.java)
            .putExtra(SecondScreenActivity.EXTRA_TARGET_DISPLAY, displayId)
            .putExtra(SecondScreenActivity.EXTRA_LAUNCH_TOKEN, token)
            // MULTIPLE_TASK with standard launchMode guarantees a clean task on the requested
            // display instead of pulling or reparenting an older task across displays.
            .addFlags(
                Intent.FLAG_ACTIVITY_NEW_TASK or
                    Intent.FLAG_ACTIVITY_MULTIPLE_TASK or
                    Intent.FLAG_ACTIVITY_NO_ANIMATION,
            )
        val allowed = getSystemService(ActivityManager::class.java)
            ?.isActivityStartAllowedOnDisplay(this, displayId, intent)
        try {
            startActivity(intent, ActivityOptions.makeBasic().setLaunchDisplayId(displayId).toBundle())
            DebugLog.add(
                "Screens",
                "opening second screen on $displayId from main=$screenId (token=$token, allowed=$allowed, attempt=$attempt)",
            )
            if (fromLauncher) scheduleSecondLaunchVerify(displayId, startedAt = now, attempt = attempt)
        } catch (e: SecurityException) {
            SecondScreenActivity.invalidateLaunchToken(token)
            launchingDisplayId = Display.INVALID_DISPLAY
            DebugLog.add("Screens", "display $displayId refused Loft: ${e.message}")
            app.secondScreenRefused = true
        } catch (e: IllegalArgumentException) {
            SecondScreenActivity.invalidateLaunchToken(token)
            launchingDisplayId = Display.INVALID_DISPLAY
            DebugLog.add("Screens", "display $displayId unavailable for Loft: ${e.message}")
            app.screens.refresh()
        }
    }

    private companion object {
        /** The one that is alive. It lets go of itself when it is destroyed. */
        var current: MainActivity? = null
        const val GLIMPSE = 1500L
        const val CLOSE_DELAY = 350L
        const val LAUNCH_COOLDOWN = 1000L
        const val MAX_LAUNCH_RETRIES = 1
    }
}
