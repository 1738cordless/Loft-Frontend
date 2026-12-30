package dev.cordless.loft.core.input

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class StickInterpreterTest {
    private val stick = StickInterpreter()

    @Test
    fun `a direction starts at the engage point and not before`() {
        assertNull(stick.update(0.49f, 0f))
        assertEquals(PadAction.Right, stick.update(0.5f, 0f))
    }

    @Test
    fun `each way maps to its direction`() {
        assertEquals(PadAction.Left, StickInterpreter().update(-1f, 0f))
        assertEquals(PadAction.Right, StickInterpreter().update(1f, 0f))
        assertEquals(PadAction.Up, StickInterpreter().update(0f, -1f))
        assertEquals(PadAction.Down, StickInterpreter().update(0f, 1f))
    }

    @Test
    fun `a held direction survives a wobble between release and engage`() {
        stick.update(0.6f, 0f)
        assertEquals(PadAction.Right, stick.update(0.4f, 0f))
        assertEquals(PadAction.Right, stick.update(0.35f, 0f))
        assertNull(stick.update(0.34f, 0f))
        assertNull(stick.update(0.45f, 0f))
    }

    @Test
    fun `a diagonal keeps the first axis until the other clearly leads`() {
        stick.update(0.7f, 0.2f)
        assertEquals(PadAction.Right, stick.update(0.6f, 0.7f))
        assertEquals(PadAction.Down, stick.update(0.5f, 0.8f))
    }

    @Test
    fun `flicking to the opposite side changes direction at once`() {
        stick.update(0.9f, 0f)
        assertEquals(PadAction.Left, stick.update(-0.9f, 0f))
    }

    @Test
    fun `reset forgets the held direction`() {
        stick.update(0.9f, 0f)
        stick.reset()
        assertNull(stick.direction)
        assertNull(stick.update(0.4f, 0f))
    }
}
