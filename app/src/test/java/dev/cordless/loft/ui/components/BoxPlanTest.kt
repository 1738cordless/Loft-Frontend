package dev.cordless.loft.ui.components

import org.junit.Assert.assertFalse
import dev.cordless.loft.core.input.PadAction
import dev.cordless.loft.core.input.PadAction.Down
import dev.cordless.loft.core.input.PadAction.Left
import dev.cordless.loft.core.input.PadAction.Right
import dev.cordless.loft.core.input.PadAction.Up
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BoxPlanTest {
    private fun ones(count: Int) = List(count) { BoxSpan.One }
    private fun plan(columns: Int, vararg spans: BoxSpan) = planBoxes(spans.mapIndexed { i, span -> BoxWish(i, span) }, columns)
    private fun plan(columns: Int, spans: List<BoxSpan>) = plan(columns, *spans.toTypedArray())

    /** Starts on box 0 and says which box each step leads to; null is the edge. */
    private fun BoxPlan.walk(from: Int, vararg ways: PadAction): List<Int?> {
        var at = cursorOn(from)!!
        return ways.map { way -> move(at, way)?.also { at = it }?.index }
    }

    @Test
    fun `the game page fills four columns and three rows with its art in the corner`() {
        val page = plan(4, listOf(BoxSpan.Big) + ones(8))
        assertEquals("0 0 1 2\n0 0 3 4\n5 6 7 8", page.toString())
    }

    @Test
    fun `a wide box that does not fit goes to the next row and a later one takes the room it left`() {
        assertEquals("0 1 2 4\n3 3 5 5", plan(4, BoxSpan.One, BoxSpan.One, BoxSpan.One, BoxSpan.Wide, BoxSpan.One, BoxSpan.One).toString())
    }

    @Test
    fun `the last row closes by growing its last boxes`() {
        assertEquals("0 1 2 3\n4 5 6 6", plan(4, ones(7)).toString())
        assertEquals("0 0 1 1", plan(4, ones(2)).toString())
        assertEquals("0 0 0 0", plan(4, ones(1)).toString())
    }

    @Test
    fun `a last row that cannot be closed evenly is left as it is`() {
        assertEquals("0 1 2 3\n4 . . .", plan(4, ones(5)).toString())
    }

    @Test
    fun `a box with a line to itself takes all of a short one`() {
        assertEquals("0 1 2\n3 3 3", plan(3, ones(4)).toString())
        assertEquals("0 0 0 0\n1 1 1 1", plan(4, BoxSpan(3, 1), BoxSpan.Wide).toString())
        assertEquals("0 0 1\n0 0 .", plan(3, BoxSpan.Big, BoxSpan.One).toString())
    }

    @Test
    fun `beside a taller box the last one of a line reaches to the edge`() {
        val sizes = List(4) { BoxSpan.One }
        assertEquals("0 0 1 2\n0 0 3 3\n4 5 6 7", plan(4, BoxSpan.Big, BoxSpan.One, BoxSpan.One, BoxSpan.Wide, *sizes.toTypedArray()).toString())
        assertEquals("0 0 1 1\n0 0 2 2", plan(4, BoxSpan.Big, BoxSpan.Wide, BoxSpan.One).toString())
    }

    @Test
    fun `spans never outgrow a narrow page`() {
        assertEquals("0 0 0\n1 1 2", plan(3, BoxSpan(6, 1), BoxSpan.Wide, BoxSpan.One).toString())
    }

    @Test
    fun `a name starts a new part, and one with nothing under it is dropped`() {
        val page = planBoxes(
            listOf(BoxWish(0), BoxWish(1), BoxWish(2, isLabel = true), BoxWish(3), BoxWish(4), BoxWish(5), BoxWish(6, isLabel = true)), 3,
        )
        assertEquals("0 1 1\n3 4 5", page.toString())
        assertEquals(listOf(1 to 2), page.labels)
    }

    @Test
    fun `up and down keep the column across a wide box`() {
        // 0 1 2 3 / 4 4 5 5 / 6 7 8 9
        val page = plan(4, ones(4) + BoxSpan.Wide + BoxSpan.Wide + ones(4))
        assertEquals(listOf(5, 9, 5, 3), page.walk(3, Down, Down, Up, Up))
        assertEquals(listOf(4, 7), page.walk(1, Down, Down))
    }

    @Test
    fun `left and right keep the row across a tall box`() {
        // 0 0 1 2 / 0 0 3 4
        val page = plan(4, BoxSpan.Big, BoxSpan.One, BoxSpan.One, BoxSpan.One, BoxSpan.One)
        assertEquals(listOf(0, 3, 4), page.walk(3, Left, Right, Right))
        assertEquals(listOf(0, 1), page.walk(1, Left, Right))
    }

    @Test
    fun `every side of the page is an edge`() {
        val page = plan(4, ones(8))
        assertEquals(listOf(null, null), page.walk(0, Up, Left))
        assertEquals(listOf(null, null), page.walk(7, Down, Right))
    }

    @Test
    fun `down over a short last row lands on its nearest box and up returns to the column`() {
        val page = plan(4, ones(5))
        assertEquals(listOf(4, 3), page.walk(3, Down, Up))
    }

    @Test
    fun `boxes that cannot be used are passed over`() {
        val page = planBoxes(List(8) { BoxWish(it, enabled = it != 1 && it !in 4..7) }, 4)
        assertEquals(listOf(2, null), page.walk(0, Right, Down))
    }

    @Test
    fun `everything can be reached from the first box`() {
        for (columns in 3..7) for (count in 1..14) {
            val page = plan(columns, listOf(BoxSpan.Big, BoxSpan.Wide).take(count) + ones((count - 2).coerceAtLeast(0)))
            val seen = mutableSetOf(0)
            val open = ArrayDeque(listOf(page.cursorOn(0)!!))
            while (open.isNotEmpty()) {
                val at = open.removeFirst()
                listOf(Up, Down, Left, Right).mapNotNull { page.move(at, it) }.forEach { if (seen.add(it.index)) open += page.cursorOn(it.index)!! }
            }
            assertEquals("$columns columns, $count boxes\n$page", count, seen.size)
        }
    }

    @Test
    fun `no two boxes ever overlap and none leaves the page`() {
        for (columns in 3..7) for (count in 1..14) {
            val page = plan(columns, List(count) { if (it % 5 == 0) BoxSpan.Big else if (it % 3 == 0) BoxSpan.Wide else BoxSpan.One })
            val taken = page.cells.flatMap { cell -> (cell.row until cell.bottom).flatMap { r -> (cell.col until cell.right).map { r to it } } }
            assertEquals(taken.size, taken.toSet().size)
            assertTrue(page.cells.all { it.right <= columns && it.bottom <= page.rows })
        }
    }

    @Test
    fun `columns follow the room there is`() {
        assertEquals(4, boxColumns(432f, 100f, 10f))
        assertEquals(6, boxColumns(690f, 100f, 10f))
        assertEquals(3, boxColumns(200f, 100f, 10f))
    }

    @Test
    fun `choices stand in one line while they fit and in even lines after that`() {
        assertEquals(listOf(1, 2, 4, 3, 3, 4, 4), listOf(1, 2, 4, 5, 6, 8, 12).map { optionColumns(it, 4) })
    }

    @Test
    fun `boxes stand in one line only where the line is long enough for them`() {
        assertTrue(fitsInLine(760f, 8, 84f, 10f))
        assertFalse("they would be slivers", fitsInLine(440f, 8, 84f, 10f))
    }

    @Test
    fun `a card, boxes and pills lie in lines of their own and end at the same edge`() {
        val page = plan(4, BoxSpan.Hero, BoxSpan.One, BoxSpan.One, BoxSpan.Wide, BoxSpan.Pill, BoxSpan.Pill, BoxSpan.Pill, BoxSpan.Pill)
        assertEquals(12, page.columns)
        assertEquals(listOf(BoxKind.Hero, BoxKind.Box, BoxKind.Pill, BoxKind.Pill), (0 until page.rows).map(page::kindOf))
        for (row in 0..2) assertEquals(12, page.cells.filter { it.row == row }.maxOf { it.col + it.cols })
        assertEquals("a wide box is still two boxes wide", 2, page.cellOf(3)!!.across)
        assertEquals("the last pill takes what is left", 0, page.cellOf(7)!!.col)
    }

    @Test
    fun `down from the card and up from the pills reach every line`() {
        val page = plan(4, BoxSpan.Hero, BoxSpan.One, BoxSpan.One, BoxSpan.Wide, BoxSpan.Pill, BoxSpan.Pill, BoxSpan.Pill)
        var at = page.cursorOn(0, null)!!
        val seen = mutableListOf(at.index)
        while (true) { at = page.move(at, PadAction.Down) ?: break; seen += at.index }
        assertEquals(3, seen.size)
        assertEquals(0, seen.first())
        assertTrue(seen.last() in 4..6)
        while (true) at = page.move(at, PadAction.Up) ?: break
        assertEquals(0, at.index)
    }

    @Test
    fun `as many pills stand in line as there is room for`() {
        assertEquals(3, pillsInLine(424f, 128f, 12f))
        assertEquals(2, pillsInLine(376f, 128f, 12f))
        assertEquals(5, pillsInLine(2000f, 128f, 12f))
    }

    @Test
    fun `a cursor on a box that is gone is nowhere`() {
        assertNull(plan(4, ones(2)).cursorOn(5))
    }
}
