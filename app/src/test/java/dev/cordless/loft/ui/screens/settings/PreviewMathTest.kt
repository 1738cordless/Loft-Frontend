package dev.cordless.loft.ui.screens.settings

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PreviewMathTest {
    private val top = PanelShape(16f / 9, 4.8f)
    private val bottom = PanelShape(1.15f, 3.4f)

    @Test
    fun `both panels fit, keep their shape and share a centre line`() {
        for ((width, height) in listOf(224f to 240f, 224f to 102f, 90f to 240f)) {
            val (first, second) = panelRects(Panels(top, bottom, usesBoth = true, stageOnTop = true), width, height, hinge = 8f)
            assertTrue(first.top >= -0.01f && second!!.bottom <= height + 0.01f)
            assertTrue(first.left >= 0f && first.right <= width + 0.01f)
            assertEquals(top.aspect, first.width / first.height, 0.01f)
            assertEquals(bottom.aspect, second!!.width / second.height, 0.01f)
            assertEquals(8f, second.top - first.bottom, 0.01f)
            assertEquals(first.center.x, second.center.x, 0.01f)
        }
    }

    @Test
    fun `one panel is centred and fits both ways`() {
        val (only, none) = panelRects(Panels(top, null, usesBoth = false, stageOnTop = true), 100f, 200f, hinge = 8f)
        assertNull(none)
        assertEquals(100f, only.width, 0.01f)
        assertEquals(100f, only.center.y, 0.01f)
    }

    @Test
    fun `the version splits into a number and a build`() {
        assertEquals("0.1.0" to "12", splitVersion("0.1.0 (12)"))
        assertEquals("0.1.0" to null, splitVersion("0.1.0"))
    }

    @Test
    fun `scrolling stays inside the text`() {
        assertEquals(80, scrollTarget(0, 80, 300))
        assertEquals(300, scrollTarget(280, 80, 300))
        assertEquals(0, scrollTarget(30, -80, 300))
        assertEquals(20, scrollTarget(500, -80, 100))
        assertEquals(0, scrollTarget(0, 80, 0))
    }
}
