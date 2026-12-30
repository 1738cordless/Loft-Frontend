package dev.cordless.loft.dual

import dev.cordless.loft.core.display.ScreenRoles
import org.junit.Assert.assertEquals
import org.junit.Test

class SecondScreenPolicyTest {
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
    fun `stopped second screen pushed behind another launcher is restored on its display`() {
        assertEquals(
            SecondScreenAction.Launch(displayId = 4, closeExistingFirst = false),
            secondScreenAction(dual, mainDisplayId = 0, currentSecondDisplayId = 4, isSecondVisible = false),
        )
    }

    @Test
    fun `moving main activity to the other display closes old second screen before relaunching`() {
        // MainActivity moved to display 4 (e.g. launched from iiSU on bottom) while SecondScreenActivity was still on 4.
        assertEquals(
            SecondScreenAction.Launch(displayId = 0, closeExistingFirst = true),
            secondScreenAction(dual, mainDisplayId = 4, currentSecondDisplayId = 4, isSecondVisible = true),
        )
    }
}
