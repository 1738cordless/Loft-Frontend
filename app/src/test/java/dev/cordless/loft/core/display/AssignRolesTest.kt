package dev.cordless.loft.core.display

import android.hardware.display.DeviceProductInfo
import android.view.Display
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AssignRolesTest {
    private fun screen(
        id: Int,
        inches: Float,
        flags: Int = 0,
        external: Boolean = false,
        virtualOrWireless: Boolean = false,
        widthPx: Int = (inches * 300).toInt(),
        heightPx: Int = 900,
        xDpi: Float = 300f,
        yDpi: Float = 300f,
        state: Int = Display.STATE_ON,
    ) = ScreenInfo(
        id = id, name = "Screen $id", widthPx = widthPx, heightPx = heightPx, densityDpi = 300, xDpi = xDpi, yDpi = yDpi,
        refreshRate = 60f, rotation = 0, flags = flags, state = state, isExternal = external,
        isVirtualOrWireless = virtualOrWireless,
    )

    private val large = screen(0, 5f)
    private val small = screen(4, 3f)

    @Test
    fun `one screen shows everything`() {
        val roles = assignRoles(listOf(large), 0, allowSecond = true, swapped = false)
        assertEquals(ScreenRoles(0, null), roles)
        assertFalse(roles.isDual)
        assertNull(roles.otherThan(0))
    }

    @Test
    fun `the larger panel is the stage whichever one Loft opened on`() {
        assertEquals(ScreenRoles(0, 4), assignRoles(listOf(large, small), 0, true, swapped = false))
        assertEquals(ScreenRoles(0, 4), assignRoles(listOf(large, small), 4, true, swapped = false))
    }

    @Test
    fun `swapping trades the roles from either screen`() {
        assertEquals(ScreenRoles(4, 0), assignRoles(listOf(large, small), 0, true, swapped = true))
        assertEquals(ScreenRoles(4, 0), assignRoles(listOf(large, small), 4, true, swapped = true))
    }

    @Test
    fun `equal panels keep their roles whichever one Loft opened on`() {
        val twins = listOf(screen(0, 4f), screen(1, 4f))
        for (main in 0..1) {
            assertEquals(ScreenRoles(0, 1), assignRoles(twins, main, true, swapped = false))
            assertEquals(ScreenRoles(1, 0), assignRoles(twins, main, true, swapped = true))
        }
    }

    @Test
    fun `turning the second screen off leaves the main one`() {
        assertEquals(ScreenRoles(4, null), assignRoles(listOf(large, small), 4, allowSecond = false, swapped = true))
    }

    @Test
    fun `auto pairs the same two panels from either launcher even when firmware reports monitor size`() {
        val panel = small.copy(
            name = "HDMI Screen", densityDpi = 160, widthPx = 1240, heightPx = 1080,
            xDpi = 72f, yDpi = 72f, flags = Display.FLAG_PRESENTATION,
        )
        val external = isExternalDisplay(4, panel.name, panel.diagonalInches, DeviceProductInfo.CONNECTION_TO_SINK_DIRECT)
        assertTrue(external)
        val pair = listOf(large, panel.copy(isExternal = external))
        for (swapped in listOf(false, true)) {
            val fromBottom = assignRoles(pair, 4, true, swapped)
            assertEquals(0, fromBottom.otherThan(4))
            assertEquals(fromBottom, assignRoles(pair.reversed(), 0, true, swapped))
        }
    }

    @Test
    fun `a sole wired partner waking during launch keeps its role`() {
        val partner = small.copy(isExternal = true)
        val waking = listOf(large, partner.copy(state = Display.STATE_OFF))
        assertEquals(ScreenRoles(0, 4), assignRoles(waking, 0, true, swapped = false))
        assertEquals(ScreenRoles(0, 4), assignRoles(waking, 4, true, swapped = false))
        assertEquals(ScreenRoles(0, 4), assignRoles(listOf(large, partner), 0, true, swapped = false))
    }

    @Test
    fun `auto counts only eligible screens and prefers the handheld pair when docked`() {
        val excluded = listOf(screen(2, 5f, flags = Display.FLAG_PRIVATE), screen(3, 5f, virtualOrWireless = true))
        val docked = excluded + large + screen(1, 30f, external = true)
        assertEquals(ScreenRoles(0, null), assignRoles(excluded + large, 0, true, swapped = false))
        assertEquals(1, assignRoles(docked, 0, true, swapped = false).otherThan(0))
        assertEquals(ScreenRoles(0, null), assignRoles(docked, 0, false, swapped = false))
        assertEquals(ScreenRoles(0, 4), assignRoles(docked + small, 0, true, swapped = false))
    }

    @Test
    fun `an unknown main display falls back to one screen`() {
        assertEquals(ScreenRoles(9, null), assignRoles(listOf(large, small), 9, true, swapped = false))
    }

    @Test
    fun `each role knows the other display and rejects unrelated ids`() {
        val roles = ScreenRoles(0, 4)
        assertEquals(4, roles.otherThan(0))
        assertEquals(0, roles.otherThan(4))
        assertNull(roles.otherThan(9))
    }

    @Test
    fun `missing dpi falls back to pixel area when picking stage`() {
        val bigPx = screen(0, 0f, widthPx = 1920, heightPx = 1080, xDpi = 0f, yDpi = 0f)
        val smallPx = screen(4, 0f, widthPx = 1240, heightPx = 1080, xDpi = 0f, yDpi = 0f)
        assertEquals(ScreenRoles(0, 4), assignRoles(listOf(bigPx, smallPx), 0, true, swapped = false))
        assertEquals(ScreenRoles(0, 4), assignRoles(listOf(bigPx, smallPx), 4, true, swapped = false))
        assertEquals(ScreenRoles(4, 0), assignRoles(listOf(bigPx, smallPx), 4, true, swapped = true))
    }

    @Test
    fun `handheld second panels over direct link are not misclassified as external monitors`() {
        // AYN Thor built-in / DP-bridged 3.92" bottom screen
        assertFalse(
            isExternalDisplay(
                displayId = 4,
                name = "Built-in Screen",
                diagonalInches = 3.92f,
                connectionToSinkType = DeviceProductInfo.CONNECTION_TO_SINK_DIRECT,
            ),
        )
        // Retroid Dual Screen 5.5" USB-C DP add-on, even if Snapdragon HAL calls it "HDMI Screen"
        assertFalse(
            isExternalDisplay(
                displayId = 2,
                name = "HDMI Screen",
                diagonalInches = 5.5f,
                connectionToSinkType = DeviceProductInfo.CONNECTION_TO_SINK_DIRECT,
            ),
        )
        // 1080p handheld add-on when firmware falls back to 160 dpi (hypot(1920/160, 1080/160) = 13.77")
        assertFalse(
            isExternalDisplay(
                displayId = 2,
                name = "HDMI Screen",
                diagonalInches = 13.77f,
                connectionToSinkType = DeviceProductInfo.CONNECTION_TO_SINK_DIRECT,
            ),
        )
        // Sizeless generic Snapdragon "HDMI Screen" (0 dpi / missing EDID on USB-C DP add-on)
        assertFalse(
            isExternalDisplay(
                displayId = 2,
                name = "HDMI Screen",
                diagonalInches = null,
                connectionToSinkType = DeviceProductInfo.CONNECTION_TO_SINK_DIRECT,
            ),
        )
        // Built-in secondary panel with missing DPI
        assertFalse(
            isExternalDisplay(
                displayId = 1,
                name = "Built-in Screen",
                diagonalInches = null,
                connectionToSinkType = DeviceProductInfo.CONNECTION_TO_SINK_BUILT_IN,
            ),
        )
        // Built-in secondary panel is never external, even with odd diagonal or name
        assertFalse(
            isExternalDisplay(
                displayId = 4,
                name = "Built-in Screen",
                diagonalInches = 24f,
                connectionToSinkType = DeviceProductInfo.CONNECTION_TO_SINK_BUILT_IN,
            ),
        )
        // Small handheld USB-C add-on behind a passthrough DP hub/bridge reports small EDID diagonal
        assertFalse(
            isExternalDisplay(
                displayId = 2,
                name = "HDMI Screen",
                diagonalInches = 5.5f,
                connectionToSinkType = DeviceProductInfo.CONNECTION_TO_SINK_TRANSITIVE,
            ),
        )
        // USB-C DP add-on behind passthrough hub/bridge with 160 dpi fallback (10.3" or 13.8") or missing EDID
        assertFalse(
            isExternalDisplay(
                displayId = 4,
                name = "HDMI Screen",
                diagonalInches = 10.28f,
                connectionToSinkType = DeviceProductInfo.CONNECTION_TO_SINK_TRANSITIVE,
            ),
        )
        assertFalse(
            isExternalDisplay(
                displayId = 2,
                name = "HDMI Screen",
                diagonalInches = 13.77f,
                connectionToSinkType = DeviceProductInfo.CONNECTION_TO_SINK_TRANSITIVE,
            ),
        )
        assertFalse(
            isExternalDisplay(
                displayId = 2,
                name = "HDMI Screen",
                diagonalInches = null,
                connectionToSinkType = DeviceProductInfo.CONNECTION_TO_SINK_TRANSITIVE,
            ),
        )
        // Panel model codes containing "TV" substring without word boundaries are not TVs
        assertFalse(
            isExternalDisplay(
                displayId = 4,
                name = "LTV392 Panel",
                diagonalInches = null,
                connectionToSinkType = DeviceProductInfo.CONNECTION_TO_SINK_DIRECT,
            ),
        )
        // Primary display is never external
        assertFalse(
            isExternalDisplay(
                displayId = Display.DEFAULT_DISPLAY,
                name = "HDMI Screen",
                diagonalInches = 55f,
                connectionToSinkType = DeviceProductInfo.CONNECTION_TO_SINK_TRANSITIVE,
            ),
        )
    }

    @Test
    fun `televisions, desktop monitors, docks and wireless casts are classified as external`() {
        // 55" HDMI TV
        assertTrue(
            isExternalDisplay(
                displayId = 2,
                name = "HDMI Screen",
                diagonalInches = 55f,
                connectionToSinkType = DeviceProductInfo.CONNECTION_TO_SINK_DIRECT,
            ),
        )
        // 24" desktop monitor
        assertTrue(
            isExternalDisplay(
                displayId = 2,
                name = "USB-C Monitor",
                diagonalInches = 24f,
                connectionToSinkType = DeviceProductInfo.CONNECTION_TO_SINK_DIRECT,
            ),
        )
        // Sizeless explicitly-named TV (missing EDID)
        assertTrue(
            isExternalDisplay(
                displayId = 2,
                name = "Living Room TV",
                diagonalInches = null,
                connectionToSinkType = DeviceProductInfo.CONNECTION_TO_SINK_DIRECT,
            ),
        )
        assertTrue(
            isExternalDisplay(
                displayId = 2,
                name = "HDTV",
                diagonalInches = null,
                connectionToSinkType = DeviceProductInfo.CONNECTION_TO_SINK_DIRECT,
            ),
        )
        // Dock / AVR transitive link to a real monitor or TV
        assertTrue(
            isExternalDisplay(
                displayId = 3,
                name = "HDMI Screen",
                diagonalInches = 24f,
                connectionToSinkType = DeviceProductInfo.CONNECTION_TO_SINK_TRANSITIVE,
            ),
        )
        assertTrue(
            isExternalDisplay(
                displayId = 3,
                name = "Living Room TV",
                diagonalInches = null,
                connectionToSinkType = DeviceProductInfo.CONNECTION_TO_SINK_TRANSITIVE,
            ),
        )
        // Wireless cast / virtual display
        assertTrue(
            isExternalDisplay(
                displayId = 5,
                name = "Wireless Display",
                diagonalInches = 5f,
                connectionToSinkType = null,
            ),
        )
    }

    @Test
    fun `bogus physical dpi on high-density handheld panels is ignored while real TVs stay detected`() {
        // Handheld 1240x1080 @ 420dpi with broken EDID xDpi/yDpi=72 would otherwise compute 22.8" (TV)
        assertNull(trustedDiagonalInches(1240, 1080, densityDpi = 420, xDpi = 72f, yDpi = 72f))
        assertNull(trustedDiagonalInches(1920, 1080, densityDpi = 320, xDpi = 25.4f, yDpi = 25.4f))
        // Handheld 1080p @ 240dpi with bogus xDpi=100 would otherwise compute 22.0" (monitor)
        assertNull(trustedDiagonalInches(1920, 1080, densityDpi = 240, xDpi = 100f, yDpi = 100f))
        // Absurdly huge diagonal from 1 dpi fallback
        assertNull(trustedDiagonalInches(1920, 1080, densityDpi = 160, xDpi = 1f, yDpi = 1f))
        // Real 3.92" AYN Thor bottom panel
        val thor = trustedDiagonalInches(1240, 1080, densityDpi = 420, xDpi = 420f, yDpi = 420f)!!
        assertEquals(3.92f, thor, 0.05f)
        // Real 24" 1080p desktop monitor (densityDpi 160)
        val monitor24 = trustedDiagonalInches(1920, 1080, densityDpi = 160, xDpi = 92f, yDpi = 92f)!!
        assertEquals(23.94f, monitor24, 0.1f)
        // Real 55" 1080p TV (densityDpi 160)
        val tv1080 = trustedDiagonalInches(1920, 1080, densityDpi = 160, xDpi = 40f, yDpi = 40f)!!
        assertEquals(55.07f, tv1080, 0.1f)
        // Real 55" 4K TV (densityDpi 320, pixel count > 2.5M)
        val tv4k = trustedDiagonalInches(3840, 2160, densityDpi = 320, xDpi = 80f, yDpi = 80f)!!
        assertEquals(55.07f, tv4k, 0.1f)
    }

    @Test
    fun `internal and external launch assign identical dual roles for bridged handheld displays`() {
        val internalTop = ScreenInfo(
            id = 0, name = "Built-in Screen", widthPx = 1920, heightPx = 1080, densityDpi = 420,
            xDpi = 368f, yDpi = 368f, refreshRate = 120f, rotation = 0, flags = 0,
            state = Display.STATE_ON, isExternal = false,
        )
        // Bridged bottom display with FLAG_PRESENTATION, TRANSITIVE link and 160 dpi fallback
        val diagBottom = trustedDiagonalInches(1240, 1080, densityDpi = 160, xDpi = 160f, yDpi = 160f)
        val externalBottom = ScreenInfo(
            id = 4, name = "HDMI Screen", widthPx = 1240, heightPx = 1080, densityDpi = 160,
            xDpi = 160f, yDpi = 160f, refreshRate = 60f, rotation = 0, flags = Display.FLAG_PRESENTATION,
            state = Display.STATE_ON,
            isExternal = isExternalDisplay(4, "HDMI Screen", diagBottom, DeviceProductInfo.CONNECTION_TO_SINK_TRANSITIVE),
        )
        assertFalse(externalBottom.isExternal)
        val fromInternal = assignRoles(listOf(internalTop, externalBottom), mainId = 0, allowSecond = true, swapped = false)
        val fromExternal = assignRoles(listOf(internalTop, externalBottom), mainId = 4, allowSecond = true, swapped = false)
        assertEquals(ScreenRoles(stageId = 0, handsId = 4), fromInternal)
        assertEquals(fromInternal, fromExternal)
    }

    @Test
    fun `includeExternal lets Always mode use external physical displays symmetrically while excluding virtual and private ones`() {
        val internal = screen(0, 6f)
        val externalMonitor = screen(2, 24f, external = true)
        val wirelessCast = screen(5, 5f, external = true, virtualOrWireless = true)
        val privateDisplay = screen(6, 5f, flags = Display.FLAG_PRIVATE)
        val screens = listOf(internal, externalMonitor, wirelessCast, privateDisplay)

        // With multiple external choices Auto avoids guessing; Always accepts the first active display.
        val many = screens + screen(7, 27f, external = true)
        assertEquals(ScreenRoles(0, null), assignRoles(many, mainId = 0, allowSecond = true, swapped = false, includeExternal = false))
        assertEquals(2, assignRoles(many, 0, true, false, includeExternal = true).otherThan(0))
        // Always includes external physical display symmetrically from either screen
        val fromInternal = assignRoles(screens, mainId = 0, allowSecond = true, swapped = false, includeExternal = true)
        val fromExternal = assignRoles(screens, mainId = 2, allowSecond = true, swapped = false, includeExternal = true)
        assertEquals(ScreenRoles(stageId = 2, handsId = 0), fromInternal)
        assertEquals(fromInternal, fromExternal)
        // Always still never picks wireless/virtual or private displays
        assertEquals(
            ScreenRoles(0, null),
            assignRoles(listOf(internal, wirelessCast, privateDisplay), mainId = 0, allowSecond = true, swapped = false, includeExternal = true),
        )
    }

    @Test
    fun `assignRoles prefers an active secondary display over an off one`() {
        val offDisplay = screen(2, 4f, state = Display.STATE_OFF)
        val onDisplay = screen(4, 3f, state = Display.STATE_ON)
        assertEquals(
            ScreenRoles(0, 4),
            assignRoles(listOf(large, offDisplay, onDisplay), mainId = 0, allowSecond = true, swapped = false),
        )
    }

    @Test
    fun `bogus low physical dpi on bottom panel falls back to pixel area so stage stays on top`() {
        val top = ScreenInfo(
            id = 0, name = "Top", widthPx = 1920, heightPx = 1080, densityDpi = 420,
            xDpi = 368f, yDpi = 368f, refreshRate = 120f, rotation = 0, flags = 0,
            state = Display.STATE_ON, isExternal = false,
        )
        // Bogus xDpi=72, yDpi=72 on 1240x1080 @ 420dpi would produce 258 sq in if untrusted,
        // flipping Stage onto the smaller bottom screen.
        val bottomWithBogusDpi = ScreenInfo(
            id = 4, name = "Bottom", widthPx = 1240, heightPx = 1080, densityDpi = 420,
            xDpi = 72f, yDpi = 72f, refreshRate = 60f, rotation = 0, flags = 0,
            state = Display.STATE_ON, isExternal = false,
        )
        assertEquals(0f, bottomWithBogusDpi.areaInches)
        assertNull(bottomWithBogusDpi.diagonalInches)
        assertEquals(
            ScreenRoles(stageId = 0, handsId = 4),
            assignRoles(listOf(top, bottomWithBogusDpi), mainId = 0, allowSecond = true, swapped = false),
        )
        assertEquals(
            ScreenRoles(stageId = 0, handsId = 4),
            assignRoles(listOf(top, bottomWithBogusDpi), mainId = 4, allowSecond = true, swapped = false),
        )
    }
}
