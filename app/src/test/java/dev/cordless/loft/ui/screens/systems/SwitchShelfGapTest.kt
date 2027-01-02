package dev.cordless.loft.ui.screens.systems

import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import dev.cordless.loft.ui.theme.Motion
import dev.cordless.loft.ui.theme.Size
import dev.cordless.loft.ui.theme.Space
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SwitchShelfGapTest {
    private val shelf = "games/switch"

    @Test fun `tall Switch boxes sit closer without changing their fit or the saved spacing`() {
        val look = LibraryPrefs().of("switch").look
        val measured = shelfAspect(0.62f, listOf(0.61f, 0.62f, 0.67f), 6)
        val cell = DpSize(200.dp * measured, 200.dp)
        val cover = fitted(cell, measured)
        val growth = cover.width * ((FOCUS_GAIN + Resting.Carousel.scale) / 2 - 1f)
        val gap = look.shelfGap(shelf, measured, growth)
        val plan = CarouselPlan(9, measured, cover.height.value, gap.value, 300f, 0f, 600f)
        val step = plan.left(5, 4f) - plan.left(4, 4f)
        assertEquals(cover.width.value + Space.x3.value, step, 0.001f)
        assertEquals(measured, plan.width(4) / plan.height(4), 0.001f)
        assertEquals(5f, plan.dragged(4f, -step), 0.001f)
        assertEquals(CoverGap.Normal, look.gap)
    }

    @Test fun `spacing remains ordered and keeps room for the outline`() {
        for (growth in listOf(0.dp, 2.dp, 4.dp)) {
            val gaps = CoverGap.entries.map { ShelfLook(gap = it).shelfGap(shelf, 0.67f, growth) }
            assertTrue(gaps.first() > Size.focusReach + growth)
            assertTrue(gaps.zipWithNext().all { (a, b) -> a < b })
            assertTrue(gaps[1] < CoverGap.Normal.dp)
            assertEquals(CoverGap.Wide.dp, gaps.last())
        }
    }

    @Test fun `a full grid and a short row use the same horizontal gap for measuring and placing`() {
        val width = 472.dp
        val height = 320.dp
        val aspect = 0.62f
        val look = ShelfLook()
        val growth = height * aspect * ((Motion.FOCUS_SCALE - 1f) / 2)
        val gap = look.shelfGap(shelf, aspect, growth)
        val grid = gridMetrics(width, height, aspect, look, 18.dp, gap)
        assertTrue(gap < look.gap.dp)
        for (count in 2..grid.columns) {
            val row = grid.forFew(count, width, height, aspect, look, gap)
            val used = row.coverWidth * count + gap * (count - 1) + Size.marginHands * 2
            assertTrue(used <= width + 0.01.dp)
            if (count == grid.columns) assertEquals(width.value, used.value, 0.01f)
            assertEquals(aspect, row.coverWidth / row.coverHeight, 0.001f)
            assertTrue(gap > Size.focusReach + row.coverWidth * ((Motion.FOCUS_SCALE - 1f) / 2))
        }
    }

    @Test fun `XMB already accounts for neighbour scale in its vertical step`() {
        val look = ShelfLook()
        val gap = look.shelfGap(shelf, 0.62f).value
        val height = crossHeight(400f, gap, look.sizeFraction)
        val plan = CrossPlan(9, 180f, height, gap, 400f, CROSS_SCALE)
        val step = plan.top(5, 4f) - plan.top(4, 4f)
        assertEquals(Space.x3.value, step - height * (1f + plan.scale(5, 4f)) / 2, 0.001f)
    }

    @Test fun `other shelves and custom cards keep their spacing even at the same ratio`() {
        for (setting in CoverGap.entries) {
            val look = ShelfLook(gap = setting)
            for (name in listOf("systems", "games/psp", "games/switch2", "games/steam")) {
                assertEquals(setting.dp, look.shelfGap(name, 0.62f))
            }
            assertEquals(setting.dp, look.shelfGap(shelf, 1f))
            assertEquals(setting.dp, look.copy(shape = CoverShape.Poster).shelfGap(shelf, 2 / 3f))
        }
    }
}