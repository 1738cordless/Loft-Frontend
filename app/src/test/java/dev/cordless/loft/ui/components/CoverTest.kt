package dev.cordless.loft.ui.components

import androidx.compose.ui.unit.IntSize
import org.junit.Assert.assertEquals
import org.junit.Test

class CoverTest {
    private val screen = IntSize(1920, 1080)

    @Test
    fun `the ground is only left out while something solid lies still over it`() {
        val cover = Cover()
        assertEquals("nothing there", false, cover.hides())
        var isStill = false
        val picture = { isStill }
        cover.add(picture)
        assertEquals("still fading in", false, cover.hides())
        isStill = true
        assertEquals(true, cover.hides())
        isStill = false
        assertEquals("it begins to leave", false, cover.hides())
        isStill = true
        cover.remove(picture)
        assertEquals("gone", false, cover.hides())
    }

    @Test
    fun `one of two is enough, and the other may go`() {
        val cover = Cover()
        val old = { true }
        val new = { true }
        cover.add(old)
        cover.add(new)
        cover.remove(old)
        assertEquals(true, cover.hides())
    }

    @Test
    fun `only what is at least as large as the screen hides it`() {
        assertEquals(true, IntSize(1920, 1080).covers(screen))
        assertEquals(true, IntSize(1920, 1400).covers(screen))
        assertEquals("a strip above the shelf", false, IntSize(1920, 500).covers(screen))
        assertEquals("a small picture of a screen", false, IntSize(600, 340).covers(screen))
        assertEquals("not measured yet", false, IntSize.Zero.covers(IntSize.Zero))
    }
}
