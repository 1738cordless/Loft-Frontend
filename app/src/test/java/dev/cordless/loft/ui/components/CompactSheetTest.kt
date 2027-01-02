package dev.cordless.loft.ui.components

import androidx.compose.ui.unit.dp
import dev.cordless.loft.core.input.PadResult
import dev.cordless.loft.ui.theme.Size
import dev.cordless.loft.ui.theme.Space
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class CompactSheetTest {
    private fun action(id: String, feature: Boolean = false) =
        RowItem.Action(id, text(id), isFeature = feature) { PadResult.Opened }

    private fun tab(id: String) = RowItem.Header(id, text(id), isTab = true)
    private val shortcuts = listOf(tab("loft")) + List(5) { action("p$it").copy(span = BoxSpan.Pill) }

    @Test
    fun `short start pages stay four columns wide with or without a featured picture`() {
        val home = listOf(tab("home"), action("add", true), action("layout"))
        val app = listOf(tab("app"), action("launch", true), action("customize"), action("pin"))
        val pinned = listOf(tab("home"), action("launch", true).copy(art = {}), action("move"), action("layout"))
        for (rows in listOf(home, app, pinned)) {
            assertEquals(4, compactSheetColumns(rows + shortcuts, tabTitles = true, low = false))
        }
    }

    @Test
    fun `a bare rail includes only its tabs and the gaps between them`() {
        assertEquals(0.dp, RailSize.high(0, caps = false))
        val bare = RailSize.tab * 3 + Space.x2 * 2
        assertEquals(bare, RailSize.high(3, caps = false))
        assertEquals(bare + (Size.iconSm + Space.x2) * 2, RailSize.high(3, caps = true))
    }

    @Test
    fun `app actions fill two short rows or a single line on a low display`() {
        val app = listOf(action("launch", true).copy(art = {}), action("pin"), action("group"), action("reset"), action("uninstall"))
        assertEquals(4, compactSheetColumns(app, tabTitles = false, low = false))
        assertEquals(5, compactSheetColumns(app + action("screen"), tabTitles = false, low = false))
        assertEquals(6, compactSheetColumns(app, tabTitles = false, low = true))
    }

    @Test
    fun `long pages and composed sections retain the normal grid`() {
        val long = listOf(tab("library")) + List(14) { action("game$it") }
        assertNull(compactSheetColumns(long + shortcuts, tabTitles = true, low = false))
        assertNull(compactSheetColumns(listOf(action("open", true), RowItem.Header("part", text("Part")), action("a")), true, false))
        assertNull(compactSheetColumns(emptyList(), true, false))
    }
}