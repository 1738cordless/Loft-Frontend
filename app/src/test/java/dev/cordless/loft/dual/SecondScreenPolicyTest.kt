package dev.cordless.loft.dual

import android.view.Display
import dev.cordless.loft.core.display.ScreenRoles
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SecondScreenPolicyTest {
    @Test fun `only a brief interruption after a launcher start can request recovery`() = runTest {
        val handoff = SecondHandoff()
        launch {
            delay(2800)
            handoff.drawn()
            delay(560)
            handoff.lostForeground()
            handoff.covered()
        }
        assertTrue(handoff.awaitInterruption())
    }

    @Test fun `early foreground loss can precede the actual stop by a slow window transition`() = runTest {
        val handoff = SecondHandoff()
        handoff.drawn()
        launch {
            delay(713)
            handoff.lostForeground()
            delay(991)
            handoff.covered()
        }
        assertTrue(handoff.awaitInterruption())
    }

    @Test fun `focus loss alone or a user action during the transition never reopens Loft`() = runTest {
        for (interrupt in listOf(false, true)) {
            val handoff = SecondHandoff()
            handoff.drawn()
            handoff.lostForeground()
            if (interrupt) {
                handoff.disarm()
                handoff.covered()
            } else launch { delay(1800); handoff.covered() }
            assertFalse(handoff.awaitInterruption())
        }
    }

    @Test fun `a partner regaining focus invalidates any earlier focus loss`() = runTest {
        val handoff = SecondHandoff()
        handoff.drawn()
        handoff.lostForeground()
        handoff.regainedForeground()
        handoff.lostForeground()
        handoff.covered()
        assertFalse(handoff.awaitInterruption())
    }

    @Test fun `missing frame or later app on partner never causes a delayed reclaim`() = runTest {
        assertFalse(SecondHandoff().awaitInterruption())
        val settled = SecondHandoff()
        settled.drawn()
        launch { delay(1250); settled.lostForeground(); settled.covered() }
        assertFalse(settled.awaitInterruption())
    }

    @Test fun `user input or an unrendered partner disarms the launcher handoff`() = runTest {
        val used = SecondHandoff()
        used.drawn()
        used.disarm()
        used.covered()
        assertFalse(used.awaitInterruption())
        val notShown = SecondHandoff()
        notShown.covered()
        notShown.drawn()
        assertFalse(notShown.awaitInterruption())
    }

    private val dual = ScreenRoles(stageId = 0, handsId = 4)
    private val single = ScreenRoles(stageId = 0, handsId = null)

    @Test
    fun `single screen closes any lingering second screen`() {
        assertEquals(
            SecondScreenAction.None,
            secondScreenAction(single, mainDisplayId = 0, currentSecondDisplayId = null, isSecondVisible = false),
        )
        assertEquals(
            SecondScreenAction.Close,
            secondScreenAction(single, mainDisplayId = 0, currentSecondDisplayId = 4, isSecondVisible = true),
        )
    }

    @Test
    fun `dual screen launches opposite display from either top or bottom`() {
        assertEquals(
            SecondScreenAction.Launch(displayId = 4, closeExistingFirst = false),
            secondScreenAction(dual, mainDisplayId = 0, currentSecondDisplayId = null, isSecondVisible = false),
        )
        assertEquals(
            SecondScreenAction.Launch(displayId = 0, closeExistingFirst = false),
            secondScreenAction(dual, mainDisplayId = 4, currentSecondDisplayId = null, isSecondVisible = false),
        )
    }

    @Test
    fun `visible second screen on the right display is left untouched`() {
        assertEquals(
            SecondScreenAction.None,
            secondScreenAction(dual, mainDisplayId = 0, currentSecondDisplayId = 4, isSecondVisible = true),
        )
        // Swapping roles keeps both activities on their current displays without restarting either.
        val swapped = ScreenRoles(stageId = 4, handsId = 0)
        assertEquals(
            SecondScreenAction.None,
            secondScreenAction(swapped, mainDisplayId = 0, currentSecondDisplayId = 4, isSecondVisible = true),
        )
    }

    @Test
    fun `covered second screen does not steal focus from a running game unless explicitly relaunched`() {
        // A game/app running on the bottom screen covers SecondScreenActivity; brief pause/resume
        // on Top must never pull Loft back over the game.
        assertEquals(
            SecondScreenAction.None,
            secondScreenAction(
                dual,
                mainDisplayId = 0,
                currentSecondDisplayId = 4,
                isSecondVisible = false,
                restoreIfCovered = false,
            ),
        )
        // Explicit re-launch (onNewIntent from a launcher) restores the covered second screen.
        assertEquals(
            SecondScreenAction.Launch(displayId = 4, closeExistingFirst = false),
            secondScreenAction(
                dual,
                mainDisplayId = 0,
                currentSecondDisplayId = 4,
                isSecondVisible = false,
                restoreIfCovered = true,
            ),
        )
    }

    @Test
    fun `moving main activity to the other display closes old second screen before relaunching`() {
        // MainActivity moved to display 4 (e.g. launched from a launcher on the bottom) while SecondScreenActivity was still on 4.
        assertEquals(
            SecondScreenAction.Launch(displayId = 0, closeExistingFirst = true),
            secondScreenAction(dual, mainDisplayId = 4, currentSecondDisplayId = 4, isSecondVisible = true),
        )
    }

    @Test
    fun `second screen verification distinguishes firmware refusal from main moving onto its display`() {
        assertEquals(
            SecondDisplayCheck.Ok,
            checkSecondDisplay(actualDisplayId = 4, mainDisplayId = 0, targetDisplayId = 4),
        )
        // Main moved onto display 4 where SecondScreenActivity was legitimately launched:
        // must close cleanly without poisoning secondScreenRefused.
        assertEquals(
            SecondDisplayCheck.CloseWithoutRefusing,
            checkSecondDisplay(actualDisplayId = 4, mainDisplayId = 4, targetDisplayId = 4),
        )
        // Firmware ignored setLaunchDisplayId(4) and placed SecondScreenActivity onto main display 0.
        assertEquals(
            SecondDisplayCheck.RefuseAndClose,
            checkSecondDisplay(actualDisplayId = 0, mainDisplayId = 0, targetDisplayId = 4),
        )
        assertEquals(
            SecondDisplayCheck.RefuseAndClose,
            checkSecondDisplay(actualDisplayId = 0, mainDisplayId = 0, targetDisplayId = Display.INVALID_DISPLAY),
        )
    }

    @Test
    fun `stop close policy keeps second screen when Loft launched an app and closes when leaving Loft`() {
        // Leaving Loft to Home closes the second screen.
        assertTrue(
            shouldCloseSecondOnStop(
                isChangingConfigurations = false,
                keepSecondScreen = false,
                wasBehindApp = false,
                shownForMs = 5000L,
            ),
        )
        // Configuration change never closes the second screen.
        assertFalse(
            shouldCloseSecondOnStop(
                isChangingConfigurations = true,
                keepSecondScreen = false,
                wasBehindApp = false,
                shownForMs = 5000L,
            ),
        )
        // Launching a game/app on MainActivity's display keeps the second screen alive.
        assertFalse(
            shouldCloseSecondOnStop(
                isChangingConfigurations = false,
                keepSecondScreen = true,
                wasBehindApp = false,
                shownForMs = 5000L,
            ),
        )
        // Brief glimpse between pages of a running app keeps the second screen alive.
        assertFalse(
            shouldCloseSecondOnStop(
                isChangingConfigurations = false,
                keepSecondScreen = false,
                wasBehindApp = true,
                shownForMs = 400L,
            ),
        )
        // After genuinely returning to Loft and then leaving to Home, close the second screen.
        assertTrue(
            shouldCloseSecondOnStop(
                isChangingConfigurations = false,
                keepSecondScreen = false,
                wasBehindApp = true,
                shownForMs = 3000L,
            ),
        )
    }

    @Test
    fun `launch token rejects superseded out-of-order launches and in-flight launches after close`() {
        // Active launch matches its token.
        assertTrue(isLaunchTokenCurrent(intentToken = 2L, activeToken = 2L))
        // Older launch arriving out of order after a newer launch must not kill the newer instance.
        assertFalse(isLaunchTokenCurrent(intentToken = 1L, activeToken = 2L))
        // In-flight launch arriving after SecondScreenActivity.close() cleared activeToken (0) must finish.
        assertFalse(isLaunchTokenCurrent(intentToken = 2L, activeToken = 0L))
        // Missing/zero token is never current.
        assertFalse(isLaunchTokenCurrent(intentToken = 0L, activeToken = 0L))
        assertFalse(isLaunchTokenCurrent(intentToken = -1L, activeToken = 1L))
    }

    @Test
    fun `post-launch verify retries once when external second screen is immediately covered and never steals game focus`() {
        // Second screen covered by a launcher's own second screen right after launching from Internal (0) -> retry once.
        assertTrue(
            shouldRetrySecondLaunch(
                targetDisplayId = 4,
                currentDesiredDisplayId = 4,
                isSecondOpenOnTarget = false,
                isMainResumed = true,
                secondScreenRefused = false,
                isBehindApp = false,
                keepSecondScreen = false,
                launchedAppSince = false,
                attempt = 0,
            ),
        )
        // Bounded to 1 retry so it never loops.
        assertFalse(
            shouldRetrySecondLaunch(
                targetDisplayId = 4,
                currentDesiredDisplayId = 4,
                isSecondOpenOnTarget = false,
                isMainResumed = true,
                secondScreenRefused = false,
                isBehindApp = false,
                keepSecondScreen = false,
                launchedAppSince = false,
                attempt = 1,
            ),
        )
        // No-op when second screen is already visible on target.
        assertFalse(
            shouldRetrySecondLaunch(
                targetDisplayId = 4,
                currentDesiredDisplayId = 4,
                isSecondOpenOnTarget = true,
                isMainResumed = true,
                secondScreenRefused = false,
                isBehindApp = false,
                keepSecondScreen = false,
                launchedAppSince = false,
                attempt = 0,
            ),
        )
        // Never steals focus when Loft launched a game/app (on either screen) or main left foreground.
        assertFalse(
            shouldRetrySecondLaunch(
                targetDisplayId = 4,
                currentDesiredDisplayId = 4,
                isSecondOpenOnTarget = false,
                isMainResumed = true,
                secondScreenRefused = false,
                isBehindApp = false,
                keepSecondScreen = false,
                launchedAppSince = true,
                attempt = 0,
            ),
        )
        assertFalse(
            shouldRetrySecondLaunch(
                targetDisplayId = 4,
                currentDesiredDisplayId = 4,
                isSecondOpenOnTarget = false,
                isMainResumed = true,
                secondScreenRefused = false,
                isBehindApp = true,
                keepSecondScreen = false,
                launchedAppSince = false,
                attempt = 0,
            ),
        )
        assertFalse(
            shouldRetrySecondLaunch(
                targetDisplayId = 4,
                currentDesiredDisplayId = 4,
                isSecondOpenOnTarget = false,
                isMainResumed = false,
                secondScreenRefused = false,
                isBehindApp = false,
                keepSecondScreen = false,
                launchedAppSince = false,
                attempt = 0,
            ),
        )
        // Never retries if firmware refused the display or target changed.
        assertFalse(
            shouldRetrySecondLaunch(
                targetDisplayId = 4,
                currentDesiredDisplayId = 4,
                isSecondOpenOnTarget = false,
                isMainResumed = true,
                secondScreenRefused = true,
                isBehindApp = false,
                keepSecondScreen = false,
                launchedAppSince = false,
                attempt = 0,
            ),
        )
        assertFalse(
            shouldRetrySecondLaunch(
                targetDisplayId = 4,
                currentDesiredDisplayId = 0,
                isSecondOpenOnTarget = false,
                isMainResumed = true,
                secondScreenRefused = false,
                isBehindApp = false,
                keepSecondScreen = false,
                launchedAppSince = false,
                attempt = 0,
            ),
        )
    }
}
