package dev.cordless.loft.ui.screens.home.picker

import dev.cordless.loft.core.input.PadAction
import dev.cordless.loft.core.launch.AppRef
import dev.cordless.loft.core.launch.InstalledApp
import dev.cordless.loft.data.catalog.Game
import dev.cordless.loft.data.catalog.SystemDef
import dev.cordless.loft.data.catalog.SystemEntry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PickerStateTest {
    private var installed: List<InstalledApp>? = null
    private val picker = PickerState(emptyList()) { installed }.apply {
        open("s", preferApps = true)
        columns = 4
        rowsInView = 2
    }

    private fun apps(count: Int) = List(count) { InstalledApp(AppRef("p$it", "a", "App $it"), null) }

    @Test
    fun `a grid is walked row by row and stops at its sides`() {
        assertEquals(1, gridStep(0, 10, 4, PadAction.Right))
        assertNull(gridStep(3, 10, 4, PadAction.Right))
        assertNull(gridStep(4, 10, 4, PadAction.Left))
        assertNull(gridStep(9, 10, 4, PadAction.Right))
        assertEquals(4, gridStep(0, 10, 4, PadAction.Down))
        assertNull(gridStep(2, 10, 4, PadAction.Up))
    }

    @Test
    fun `a short last row can be reached from any column`() {
        assertEquals(9, gridStep(7, 10, 4, PadAction.Down))
        assertNull(gridStep(8, 10, 4, PadAction.Down))
    }

    @Test
    fun `nothing moves while apps are loading`() {
        assertNull(picker.focusedApp)
        assertFalse(picker.step(PadAction.Down))
        assertFalse(picker.page(1))
    }

    @Test
    fun `pages jump a screenful and stop at the ends`() {
        installed = apps(20)
        assertTrue(picker.page(1))
        assertEquals(8, picker.focus)
        picker.page(1)
        assertTrue(picker.page(1))
        assertEquals(19, picker.focus)
        assertFalse(picker.page(1))
        assertTrue(picker.page(-1))
        assertEquals(11, picker.focus)
    }

    @Test
    fun `focus stays on the list when it gets shorter`() {
        installed = apps(20)
        picker.focusOn(19)
        installed = apps(3)
        assertEquals("p2", picker.focusedApp?.ref?.packageName)
    }

    @Test
    fun `each section remembers its place`() {
        installed = apps(20)
        picker.focusOn(5)
        assertTrue(picker.show(PickerSection.Widgets))
        assertFalse(picker.show(PickerSection.Widgets))
        picker.show(PickerSection.Apps)
        assertEquals(5, picker.focus)
    }

    private fun platform(id: String, games: Int) = SystemEntry(
        SystemDef(id, id, id, emptyList(), emptyList(), coverAspect = 1f), List(games) { Game("$id$it", id, "Game $it") }, isSample = false,
    )

    private var platforms = listOf(platform("nes", 3), platform("gba", 0), platform("psx", 1))
    private val forGrid = PickerState(emptyList(), { platforms }) { installed }.apply {
        open("grid", preferApps = true, forGrid = true)
        columns = 2
        rowsInView = 2
    }

    @Test
    fun `the grid gets widgets, apps and every platform with games, and opens on the apps`() {
        assertEquals(listOf(null, null, "nes", "psx"), forGrid.tabs.map { it.systemId })
        assertEquals(PickerSection.Apps, forGrid.section)
        assertTrue(forGrid.stepTab(-1))
        assertFalse(forGrid.stepTab(-1))
        assertTrue(forGrid.stepTab(1))
        assertTrue(forGrid.stepTab(1))
        forGrid.focusOn(2)
        assertEquals("nes2", forGrid.focusedGame?.id)
        assertNull(forGrid.focusedApp)
        assertTrue(forGrid.stepTab(1))
        assertEquals("psx0", forGrid.focusedGame?.id)
        assertFalse(forGrid.stepTab(1))
    }

    @Test
    fun `collections have a tab of their own as soon as there is one`() {
        var groups = emptyList<SystemEntry>()
        val state = PickerState(emptyList(), { platforms }, { groups }) { installed }.apply { open("shelf", preferApps = false) }
        assertEquals(listOf(PickerSection.Widgets, PickerSection.Apps), state.tabs.map { it.section })
        groups = listOf(platform("collection:favourites", 2))
        assertTrue(state.show(PickerSection.Shelves))
        assertEquals("collection:favourites", state.focusedShelf?.system?.id)
        assertNull(state.focusedGame)
        state.open("grid", preferApps = true, forGrid = true)
        assertEquals(listOf(PickerSection.Widgets, PickerSection.Apps, PickerSection.Shelves, PickerSection.Games, PickerSection.Games), state.tabs.map { it.section })
        groups = emptyList()
        assertEquals("the last collection went away while it was open", PickerSection.Apps, state.section)
        assertNull(state.focusedShelf)
    }

    @Test
    fun `up from the first row reaches the tabs and down comes back`() {
        installed = apps(6)
        forGrid.focusOn(1)
        assertTrue(forGrid.step(PadAction.Up))
        assertTrue(forGrid.onTabs)
        assertTrue(forGrid.step(PadAction.Right))
        assertEquals("nes", forGrid.tab.systemId)
        assertTrue(forGrid.onTabs)
        assertFalse(forGrid.step(PadAction.Up))
        assertTrue(forGrid.step(PadAction.Down))
        assertFalse(forGrid.onTabs)
        assertEquals("nes0", forGrid.focusedGame?.id)
    }

    @Test
    fun `it opens again on the tab the last thing came from`() {
        forGrid.stepTab(1)
        forGrid.close()
        forGrid.open("grid", preferApps = true, forGrid = true)
        assertEquals("nes", forGrid.tab.systemId)
        // The platform is gone, so the apps take over.
        platforms = emptyList()
        assertEquals(PickerSection.Apps, forGrid.section)
    }
}
