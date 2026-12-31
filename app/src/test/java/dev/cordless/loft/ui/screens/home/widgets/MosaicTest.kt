package dev.cordless.loft.ui.screens.home.widgets

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MosaicTest {
    @Test
    fun `pictures always cover the whole tile and never each other`() {
        for ((cols, rows) in listOf(1 to 1, 1 to 2, 2 to 1, 2 to 2)) for (count in 1..6) {
            val parts = mosaic(cols, rows, count)
            assertTrue(parts.size <= minOf(count, cols * rows))
            val halves = parts.flatMap { part ->
                (part.x until part.x + part.width).flatMap { x -> (part.y until part.y + part.height).map { y -> x to y } }
            }
            assertEquals("$cols x $rows with $count", listOf(0 to 0, 0 to 1, 1 to 0, 1 to 1), halves.sortedWith(compareBy({ it.first }, { it.second })))
        }
    }

    @Test
    fun `two pictures lie along the longer side`() {
        assertEquals(listOf(MosaicPart(0, 0, 1, 2), MosaicPart(1, 0, 1, 2)), mosaic(2, 1, 5))
        assertEquals(listOf(MosaicPart(0, 0, 2, 1), MosaicPart(0, 1, 2, 1)), mosaic(1, 2, 5))
    }

    @Test
    fun `nothing to show takes no room`() = assertEquals(emptyList<MosaicPart>(), mosaic(2, 2, 0))

    @Test
    fun `bars are shares of the longest day, also in a week without play`() {
        assertEquals(listOf(0.5f, 0f, 1f), barShares(listOf(30L, 0L, 60L)))
        assertEquals(List(7) { 0f }, barShares(List(7) { 0L }))
        assertEquals(emptyList<Float>(), barShares(emptyList()))
    }
}
