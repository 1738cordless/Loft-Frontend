package dev.cordless.loft.ui.screens.debug

import android.view.Display
import android.view.InputDevice
import dev.cordless.loft.R
import dev.cordless.loft.core.display.ScreenInfo
import dev.cordless.loft.core.display.ScreenRoles
import dev.cordless.loft.core.input.PadAction
import dev.cordless.loft.ui.components.UiText
import dev.cordless.loft.ui.components.text
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DebugReportTest {
    private val names = mapOf(R.string.debug_pixels to "Pixels", R.string.debug_kind to "Kind", R.string.debug_built_in to "Built in")
    private val say = { words: UiText ->
        when (words) {
            is UiText.Raw -> words.value
            is UiText.Res -> names[words.id] ?: "?"
            is UiText.Count -> words.count.toString()
        }
    }
    private val screen = ScreenInfo(
        id = 4, name = "Lower", widthPx = 1240, heightPx = 1080, densityDpi = 420, xDpi = 400f, yDpi = 400f, refreshRate = 59.96f,
        rotation = 90, flags = Display.FLAG_SECURE, state = Display.STATE_ON, isExternal = false,
    )

    private fun valueOf(label: Int, facts: List<Fact>) = facts.single { it.label == label }.value

    @Test
    fun `sections, groups, facts and lines each get their own line`() {
        val report = formatReport(
            text("Report"),
            listOf(
                ReportSection(
                    text("Screens"),
                    listOf(
                        ReportGroup(
                            "4  Lower", listOf(Fact(R.string.debug_pixels, text("10 x 20")), Fact(R.string.debug_kind, text(R.string.debug_built_in))),
                        ),
                    ),
                ),
                ReportSection(text("Log"), lines = listOf("one", "two")),
                ReportSection(text("Controllers"), empty = text("None found")),
            ),
            say,
        )
        assertEquals(
            """
            Report

            == Screens ==
            [4  Lower]
            Pixels: 10 x 20
            Kind: Built in

            == Log ==
            one
            two

            == Controllers ==
            None found

            """.trimIndent(),
            report,
        )
    }

    @Test
    fun `presses and samples read as one line each`() {
        assertEquals("10:00:00.000  Down (held)  +90 ms", pressLine(PressRecord(1, PadAction.Down, true, "10:00:00.000", 90)))
        assertEquals("10:00:00.000  Open", pressLine(PressRecord(0, PadAction.Open, false, "10:00:00.000", null)))
        assertEquals("1.0 / - / 12.3 ms", sampleLine(LatencySample(1f, null, 12.34f)))
    }

    @Test
    fun `a screen says its role and what is really drawn on it`() {
        val facts = screenFacts(screen, ScreenRoles(0, 4), stage = 4, hands = 0)
        assertEquals(text(R.string.debug_role_hands), valueOf(R.string.debug_role, facts))
        assertEquals(text(R.string.debug_role_stage), valueOf(R.string.debug_drawn, facts))
        assertEquals(text("472 x 411"), valueOf(R.string.debug_dp, facts))
        assertEquals(text("60.0 Hz"), valueOf(R.string.debug_refresh, facts))
        assertEquals(text("secure"), valueOf(R.string.debug_flags, facts))
        assertEquals(text("on"), valueOf(R.string.debug_state, facts))
    }

    @Test
    fun `roles cover one screen and unused ones`() {
        assertEquals(R.string.debug_role_both, roleOf(0, ScreenRoles(0, null)))
        assertEquals(R.string.debug_role_none, roleOf(2, ScreenRoles(0, 4)))
        assertEquals(R.string.debug_role_both, drawnOn(0, 0, 0))
        assertEquals(R.string.debug_drawn_nothing, drawnOn(2, 0, null))
    }

    @Test
    fun `the diagonal needs a believable density`() {
        assertEquals(4.11f, diagonalInches(screen)!!, 0.01f)
        assertNull(diagonalInches(screen.copy(xDpi = 0f)))
    }

    @Test
    fun `a controller is known by its sources`() {
        val pad = InputDevice.SOURCE_GAMEPAD or InputDevice.SOURCE_JOYSTICK or InputDevice.SOURCE_KEYBOARD
        assertEquals(listOf("gamepad", "joystick", "keyboard"), sourceNames(pad))
        assertTrue(isController(pad))
        assertFalse(isController(InputDevice.SOURCE_KEYBOARD))
        assertFalse(isController(InputDevice.SOURCE_TOUCHSCREEN))
    }

    @Test
    fun `controller ids are hexadecimal and axes show their range`() {
        val facts = controllerFacts(
            Controller(3, "Pad", 0x045e, 0x028e, listOf("gamepad"), listOf(Axis("X", -1f, 1f, 0.1f), Axis("LTRIGGER", 0f, 1f, 0f)), false),
        )
        assertEquals(text("045e:028e"), valueOf(R.string.debug_ids, facts))
        assertEquals(text("X -1.0 to 1.0, LTRIGGER 0.0 to 1.0"), valueOf(R.string.debug_axes, facts))
    }
}
