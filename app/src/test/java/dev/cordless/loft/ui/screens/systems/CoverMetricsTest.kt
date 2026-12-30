package dev.cordless.loft.ui.screens.systems

import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.cordless.loft.ui.theme.Motion
import dev.cordless.loft.ui.theme.Size
import dev.cordless.loft.ui.theme.Space
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Nothing may clip or touch an edge on any screen Loft is made for, at any size and cover shape. */
class CoverMetricsTest {
    /** The hands below the header: the two dual-screen shapes, then a Retroid Pocket 5. */
    private val areas = listOf(
        472.dp to 411.dp - 52.dp - HandsHeader,
        620.dp to 350.dp - 52.dp - HandsHeader,
        731.dp to 208.dp - HandsHeader,
    )
    private val aspects = listOf(0.58f, 0.71f, SYSTEM_ASPECT, 0.98f, 1f, 1.38f)
    private val line = 18.dp
    private val looks = CoverGap.entries.flatMap { gap ->
        listOf(true, false).flatMap { titles -> (0..ShelfLook.SIZE_STEPS).map { ShelfLook(null, it, gap, titles) } }
    }

    private fun everywhere(check: (width: Dp, height: Dp, aspect: Float, look: ShelfLook) -> Unit) {
        for ((width, height) in areas) for (aspect in aspects) for (look in looks) check(width, height, aspect, look)
    }

    private fun atLeast(floor: Dp, actual: Dp, what: String) =
        assertTrue("$what: $actual should be at least $floor", actual.value >= floor.value - 0.01f)

    @Test
    fun `a focused carousel cover, its outline and its title all fit`() = everywhere { width, height, aspect, look ->
        val m = carouselMetrics(width, height, aspect, look, line)
        val grow = (Motion.FOCUS_SCALE - 1) / 2
        val where = "$width x $height at $aspect, $look"
        atLeast(OutlineRoom, m.top - m.coverHeight * grow, "top of $where")
        val under = if (look.titles) m.top + m.titleTop + line else m.top + m.coverHeight * (1 + grow) + OutlineRoom
        atLeast(0.dp, height - under, "bottom of $where")
        atLeast(Size.marginHands, m.anchor - m.coverHeight * aspect * Motion.FOCUS_SCALE / 2 - OutlineRoom, "left of $where")
        atLeast(80.dp, m.coverHeight, "cover height of $where")
    }

    @Test
    fun `the next cover is always partly in sight`() = everywhere { width, height, aspect, look ->
        val m = carouselMetrics(width, height, aspect, look, line)
        val next = m.anchor + m.coverHeight * aspect / 2 + look.gap.dp + m.coverHeight * aspect * (1 - Motion.NEIGHBOUR_SCALE) / 2
        atLeast(Space.x6, width - next, "next cover on $width x $height at $aspect, $look")
    }

    @Test
    fun `carousel stays centred as the selection moves`() {
        val (width, height) = areas.first()
        assertEquals((width / 2).value, carouselMetrics(width, height, SYSTEM_ASPECT, ShelfLook(), line).anchor.value, 0.01f)
    }

    @Test
    fun `grid covers fill the width exactly and one whole row always fits`() = everywhere { width, height, aspect, look ->
        val m = gridMetrics(width, height, aspect, look, line)
        val used = m.coverWidth * m.columns + look.gap.dp * (m.columns - 1) + Size.marginHands * 2
        assertEquals(width.value, used.value, 0.05f)
        atLeast(Space.x4 * 2 + m.coverHeight + m.under, height + 0.01.dp, "one row of $width x $height at $aspect, $look")
        val reach = m.coverHeight * (Motion.FOCUS_SCALE - 1) / 2 + OutlineRoom
        atLeast(reach, Space.x4, "outline room above $width x $height at $aspect, $look")
        atLeast(reach - Space.x1, GridTitleTop, "title clear of the outline")
    }

    @Test
    fun `larger sizes never give smaller covers`() {
        for ((width, height) in areas) for (aspect in aspects) {
            val row = (0..ShelfLook.SIZE_STEPS).map { carouselMetrics(width, height, aspect, ShelfLook(size = it), line).coverHeight }
            val grid = (0..ShelfLook.SIZE_STEPS).map { gridMetrics(width, height, aspect, ShelfLook(size = it), line).coverHeight }
            assertEquals(row.sorted(), row)
            assertEquals(grid.sorted(), grid)
        }
    }

    @Test
    fun `the cross fits its plates above the beam and at least one whole row below`() {
        for ((width, height) in areas) for (shelf in listOf(0f, 0.5f, 1f)) for (games in listOf(0f, 0.5f, 1f)) {
            val m = crossMetrics(width, height, shelf, games)
            val where = "$width x $height at $shelf, $games"
            atLeast(OutlineRoom, m.plateTop - m.plate * (Motion.FOCUS_SCALE - 1) / 2, "above the plate, $where")
            atLeast(OutlineRoom, m.beam - m.plateTop - m.plate * (Motion.FOCUS_SCALE + 1) / 2, "above the beam, $where")
            atLeast(48.dp, m.plate, "plate, $where")
            atLeast(OutlineRoom, height - m.beam - Space.x3 - m.rowHeight, "below the first row, $where")
            atLeast(200.dp, width - m.listStart - Size.marginHands - m.rowCover * 1.38f, "room for titles, $where")
        }
    }

    @Test
    fun `detail and poster covers leave the words their room`() {
        for (aspect in aspects) {
            for ((width, height) in listOf(440.dp to 335.dp, 588.dp to 274.dp, 699.dp to 184.dp)) {
                val cover = detailCover(width, height, aspect)
                atLeast(200.dp, width - cover.width - Space.x6, "detail words")
                atLeast(0.dp, height - cover.height, "detail cover")
            }
            for ((width, height) in listOf(683.dp to 323.dp, 683.dp to 110.dp)) {
                val cover = posterCover(width, height, aspect)
                atLeast(400.dp, width - cover.width - Space.x6, "poster words")
                atLeast(0.dp, height - cover.height, "poster cover")
            }
        }
    }

    @Test
    fun `a cover too small for words shows its number or first letter`() {
        assertEquals("20", shortMark("Sample game 20"))
        assertEquals("S", shortMark("Sample game"))
        assertEquals("R", shortMark("Race 19940"))
        assertEquals("", shortMark(""))
    }
}
