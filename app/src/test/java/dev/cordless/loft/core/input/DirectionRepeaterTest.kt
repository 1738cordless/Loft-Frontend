package dev.cordless.loft.core.input

import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DirectionRepeaterTest {
    private data class Step(val action: PadAction, val isRepeat: Boolean, val at: Long)

    private val steps = mutableListOf<Step>()

    private fun TestScope.repeater(mayGoFast: Boolean = false) =
        DirectionRepeater(backgroundScope, mayGoFast = { mayGoFast }) { action, isRepeat ->
            steps += Step(action, isRepeat, currentTime)
        }

    private fun TestScope.pass(ms: Long) {
        advanceTimeBy(ms)
        runCurrent()
    }

    @Test
    fun `the first step is immediate and is not a repeat`() = runTest {
        repeater().press(PadAction.Right)
        assertEquals(listOf(Step(PadAction.Right, false, 0)), steps)
    }

    @Test
    fun `repeats start after 350 ms and then come every 90 ms`() = runTest {
        repeater().press(PadAction.Down)
        pass(349)
        assertEquals(1, steps.size)
        pass(1 + 90 * 2)
        assertEquals(listOf(0L, 350L, 440L, 530L), steps.map { it.at })
        assertTrue(steps.drop(1).all { it.isRepeat })
    }

    @Test
    fun `long lists speed up to 45 ms after 1200 ms`() = runTest {
        repeater(mayGoFast = true).press(PadAction.Down)
        pass(2000)
        val gaps = steps.zipWithNext { a, b -> b.at - a.at to a.at }.drop(1)
        assertTrue(gaps.filter { it.second < 1200 }.all { it.first == 90L })
        val fast = gaps.filter { it.second >= 1200 }
        assertFalse(fast.isEmpty())
        assertTrue(fast.all { it.first == 45L })
    }

    @Test
    fun `everything else keeps the steady pace however long it is held`() = runTest {
        repeater().press(PadAction.Down)
        pass(3000)
        assertTrue(steps.drop(1).zipWithNext { a, b -> b.at - a.at }.all { it == 90L })
    }

    @Test
    fun `releasing stops the repeats`() = runTest {
        val repeater = repeater()
        repeater.press(PadAction.Up)
        pass(400)
        repeater.release(PadAction.Up)
        val before = steps.size
        pass(1000)
        assertEquals(before, steps.size)
    }

    @Test
    fun `a new direction takes over and the old release does not stop it`() = runTest {
        val repeater = repeater()
        repeater.press(PadAction.Up)
        pass(100)
        repeater.press(PadAction.Left)
        repeater.release(PadAction.Up)
        pass(350)
        assertEquals(
            listOf(Step(PadAction.Up, false, 0), Step(PadAction.Left, false, 100), Step(PadAction.Left, true, 450)), steps,
        )
    }

    @Test
    fun `pressing what is already held does nothing`() = runTest {
        val repeater = repeater()
        repeater.press(PadAction.Up)
        repeater.press(PadAction.Up)
        assertEquals(1, steps.size)
    }

    @Test
    fun `a step may stop the repeater`() = runTest {
        lateinit var repeater: DirectionRepeater
        var count = 0
        repeater = DirectionRepeater(backgroundScope) { _, isRepeat ->
            count++
            if (isRepeat) repeater.stop()
        }
        repeater.press(PadAction.Right)
        pass(2000)
        assertEquals(2, count)
    }
}
