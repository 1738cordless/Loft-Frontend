package dev.cordless.loft.data.scrape

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class FramingTest {
    private val hero = 3840f / 1240f
    private val screen = 16f / 9f

    @Test fun `a wide background moves sideways and not up, where nothing is left over`() {
        val right = Framing().pushed(0.1f, 0.1f, hero, screen)
        assertTrue("pushing the picture to the right shows more of its left", right.x < 0f)
        assertEquals(0f, right.y)
    }

    @Test fun `one press moves the picture by the same share of the window at any zoom`() {
        for (zoom in listOf(1f, 1.5f, 2.5f)) {
            val start = Framing(zoom = zoom)
            val (wide, _) = start.share(hero, screen)
            val moved = start.pushed(0.05f, 0f, hero, screen)
            assertEquals(0.05f, (start.x - moved.x) / 2 * (1f / wide - 1f), 0.001f)
        }
    }

    @Test fun `it stops at the edges`() {
        var now = Framing(zoom = 2f)
        repeat(200) { now = now.pushed(-0.1f, 0.1f, 1f, 1f) }
        assertEquals(Framing(1f, -1f, 2f), now)
        assertEquals(now, now.pushed(-0.1f, 0.1f, 1f, 1f))
        assertEquals(1f, now.zoomed(-5f).zoom)
        assertEquals(Framing.CLOSEST, now.zoomed(5f).zoom)
    }
}
