package dev.cordless.loft.ui.screens.systems

import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import dev.cordless.loft.ui.theme.Motion
import dev.cordless.loft.ui.theme.Size
import dev.cordless.loft.ui.theme.Space
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Nothing may clip or touch an edge on any screen Loft is made for, at any size and cover shape. */
class CoverMetricsTest {
    @Test fun `carousel bands mirror each other and keep chrome clear`() {
        val safe = Covered(48.dp, 36.dp)
        for (height in listOf(130.dp, 240.dp, 412.dp, 720.dp)) {
            val bottom = carouselBands(height, safe, ShelfLook())
            val top = carouselBands(height, safe, ShelfLook(position = RowPosition.Top))
            assertEquals(bottom.logoHeight, top.logoHeight)
            assertEquals((bottom.covers.top - safe.top).value, (top.covers.bottom - safe.bottom).value, 0.001f)
            assertTrue(bottom.logoHeight == 0.dp || bottom.logoTop + bottom.logoHeight <= bottom.covers.top)
            assertTrue(top.logoHeight == 0.dp || top.logoTop >= height - top.covers.bottom)
            assertEquals(safe, carouselBands(height, safe, ShelfLook(position = RowPosition.Middle)).covers)
        }
    }

    @Test fun `row positions persist separately for platforms games and overrides`() {
        val prefs = LibraryPrefs(games = ShelfLook(position = RowPosition.Top)).with("psx") {
            it.copy(look = it.look.copy(position = RowPosition.Middle))
        }
        val restored = dev.cordless.loft.core.settings.LoftJson.run {
            decodeFromString(LibraryPrefs.serializer(), encodeToString(LibraryPrefs.serializer(), prefs))
        }
        assertEquals(RowPosition.Bottom, restored.shelf.position)
        assertEquals(RowPosition.Top, restored.of("gc").look.position)
        assertEquals(RowPosition.Middle, restored.of("psx").look.position)
    }

    @Test
    fun `wide heroes keep enough real pixels to crop to both panels without enlarging the source`() {
        val banner = IntSize(3840, 1240)
        val top = heroDecodeSize(banner, IntSize(1920, 1080), 1f)
        assertEquals(banner, top)
        assertEquals(top, heroDecodeSize(banner, IntSize(1240, 1080), 1f))
        assertEquals(banner, heroDecodeSize(banner, IntSize(1920, 1080), 2f))
        val small = IntSize(1920, 620)
        assertEquals(small, heroDecodeSize(small, IntSize(1920, 1080), 1f))
        assertEquals(IntSize(1280, 720), heroDecodeSize(IntSize.Zero, IntSize(1280, 720), 1f))
    }

    /** The inside of the tray: the two dual-screen shapes, then a Retroid Pocket 5. */
    private val areas = listOf(
        472.dp to 411.dp - Size.titleRoom,
        620.dp to 350.dp - Size.titleRoom,
        731.dp - Size.barMargin * 2 to 208.dp - 36.dp,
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
    fun `a few games stand large in one line that fits, and more than a line stay a grid`() = everywhere { width, height, aspect, look ->
        val m = gridMetrics(width, height, aspect, look, line)
        for (count in 1..m.columns + 1) {
            val few = m.forFew(count, width, height, aspect, look)
            val where = "$count on $width x $height at $aspect, $look"
            if (count >= m.columns) {
                assertEquals(m, few)
                continue
            }
            assertEquals(where, count, few.columns)
            atLeast(m.coverHeight, few.coverHeight + 0.01.dp, where)
            atLeast(few.coverWidth * count + look.gap.dp * (count - 1), width - Size.marginHands * 2 + 0.01.dp, where)
            atLeast(Space.x4 * 2 + few.coverHeight + few.under, height + 0.01.dp, where)
        }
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
    fun `a detail cover leaves the words their room`() {
        for (aspect in aspects) {
            for ((width, height) in listOf(440.dp to 335.dp, 588.dp to 274.dp, 699.dp to 184.dp)) {
                val cover = detailCover(width, height, aspect)
                atLeast(200.dp, width - cover.width - Space.x6, "detail words")
                atLeast(0.dp, height - cover.height, "detail cover")
            }
        }
    }

    @Test
    fun `the bottom screen shows four platforms in a row at the usual size`() {
        val (width, height) = areas.first()
        val m = gridMetrics(width, height, SYSTEM_ASPECT, ShelfLook(), line)
        assertEquals(4, m.columns)
        assertEquals(m.coverWidth, m.coverHeight)
    }

    @Test
    fun `art close to the shape of the shelf fills it, other art keeps its own shape inside`() {
        val cell = DpSize(72.dp, 100.dp)
        assertEquals(cell, fitted(cell, null))
        assertEquals(cell, fitted(cell, 0f))
        assertEquals(cell, fitted(cell, 0.67f))
        assertEquals(DpSize(72.dp, 72.dp), fitted(cell, 1f))
        assertEquals(50f, fitted(cell, 0.5f).width.value, 0.01f)
        assertEquals(100f, fitted(cell, 0.5f).height.value, 0.01f)
    }

    @Test
    fun `a shelf takes the shape of its art once a good part of the games has some`() {
        assertEquals(1f, shelfAspect(1f, emptyList(), 0), 0f)
        assertEquals(1f, shelfAspect(1f, listOf(0.67f), 10), 0f)
        assertEquals(0.67f, shelfAspect(1f, listOf(0.67f, 0.67f, 1f, 0.67f), 10), 0f)
        assertEquals(1.8f, shelfAspect(1f, listOf(9f), 1), 0f)
    }

    @Test
    fun `art of nearly the shape of its card fills it, and any other is shown whole`() {
        assertEquals(true, fills(0.667f, 0.71f))
        assertEquals(true, fills(1f, 1f))
        assertEquals(false, fills(0.667f, 1f))
        assertEquals(false, fills(1f, 0.667f))
    }

    @Test
    fun `a marquee stays in its room, keeps its shape and is never blown up until it is soft`() {
        val room = DpSize(438.dp, 185.dp)
        for ((w, h) in listOf(1024 to 300, 400 to 1000, 1024 to 1024, 90 to 40)) {
            val size = marqueeSize(IntSize(w, h), room, 2.625f)
            assertTrue(size.width <= room.width + 0.01.dp && size.height <= room.height + 0.01.dp)
            assertEquals(w / h.toFloat(), size.width / size.height, 0.01f)
            assertTrue(size.width.value * 2.625f <= w * 1.61f)
        }
    }

    @Test
    fun `a cover too small for words shows its number or first letter`() {
        assertEquals("20", shortMark("Sample game 20"))
        assertEquals("S", shortMark("Sample game"))
        assertEquals("R", shortMark("Race 19940"))
        assertEquals("", shortMark(""))
    }

    @Test
    fun `a title that is too long loses whole words, never half of one`() {
        assertEquals("Short name", wholeWords("Short name") { it.length <= 12 })
        assertEquals("The Voyage of\u2026", wholeWords("The Voyage of Captain") { it.length <= 16 })
        assertEquals("Stonebridge\u2026", wholeWords("Stonebridge - The Lantern") { it.length <= 14 })
        assertEquals("Extraordinary", wholeWords("Extraordinary") { it.length <= 5 })
    }
}

class SpotlightPlanTest {
    @Test
    fun `every style leaves the one in front straight, and treats both sides the same`() {
        for (kind in dev.cordless.loft.core.settings.ShelfKind.entries) {
            val plan = SpotlightPlan(count = 20, big = 200f, small = 110f, gap = 20f, anchor = 300f, middle = 200f, viewport = 600f, kind = kind)
            org.junit.Assert.assertEquals(0f, plan.turn(5, 5f), 0f)
            org.junit.Assert.assertEquals(0f, plan.lean(5, 5f), 0f)
            org.junit.Assert.assertEquals(100f, plan.top(5, 5f), 0f)
            for (step in 1..3) {
                org.junit.Assert.assertEquals(plan.turn(5 - step, 5f), -plan.turn(5 + step, 5f), 0.001f)
                org.junit.Assert.assertEquals(plan.lean(5 - step, 5f), -plan.lean(5 + step, 5f), 0.001f)
                org.junit.Assert.assertEquals(plan.top(5 - step, 5f), plan.top(5 + step, 5f), 0.001f)
                org.junit.Assert.assertTrue(plan.left(5 + step, 5f) > plan.left(4 + step, 5f))
            }
        }
    }

    private val plan = SpotlightPlan(count = 20, big = 200f, small = 110f, gap = 20f, anchor = 300f, middle = 200f, viewport = 600f)
    private fun middleOf(index: Int, at: Float) = plan.left(index, at) + plan.width(index) / 2

    @Test fun `passing through the anchor changes size without a sharp peak`() {
        org.junit.Assert.assertTrue(plan.scale(5, 5.02f) > 0.998f)
        org.junit.Assert.assertTrue(plan.scale(5, 5.98f) < 0.552f)
        for (i in 0..100) {
            val at = 5f + i / 100f
            org.junit.Assert.assertEquals(1.55f, plan.scale(5, at) + plan.scale(6, at), 0.0001f)
        }
    }

    @Test
    fun `the one in front is large and in the middle, the others small at even distances`() {
        org.junit.Assert.assertEquals(300f, middleOf(5, 5f), 0.01f)
        org.junit.Assert.assertEquals(1f, plan.scale(5, 5f), 0.001f)
        org.junit.Assert.assertEquals(0.55f, plan.scale(6, 5f), 0.001f)
        org.junit.Assert.assertEquals("a gap between the large one and its neighbour", 20f, middleOf(6, 5f) - 55f - (300f + 100f), 0.01f)
        org.junit.Assert.assertEquals("and the same between two small ones", 20f, middleOf(7, 5f) - middleOf(6, 5f) - 110f, 0.01f)
        org.junit.Assert.assertEquals(300f - middleOf(4, 5f), middleOf(6, 5f) - 300f, 0.01f)
    }

    @Test
    fun `nothing jumps or overlaps on the way from one to the next`() {
        var before = middleOf(6, 5f)
        for (step in 1..100) {
            val at = 5f + step / 100f
            val now = middleOf(6, at)
            org.junit.Assert.assertTrue(now < before && before - now < 5f)
            before = now
            val room = middleOf(6, at) - middleOf(5, at) - 100f * (plan.scale(5, at) + plan.scale(6, at))
            org.junit.Assert.assertTrue("$at $room", room >= 0f)
        }
    }

    @Test
    fun `whatever can be seen is there to be drawn`() {
        val shown = plan.window(5f)
        for (i in 0 until 20) {
            val half = 100f * plan.scale(i, 5f)
            if (middleOf(i, 5f) + half > 0 && middleOf(i, 5f) - half < 600) org.junit.Assert.assertTrue("$i", i in shown)
        }
    }
}
