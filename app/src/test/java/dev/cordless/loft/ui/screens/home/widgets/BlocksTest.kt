package dev.cordless.loft.ui.screens.home.widgets

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import dev.cordless.loft.ui.theme.SampleThemes
import dev.cordless.loft.ui.theme.SystemHues
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class BlocksTest {
    private fun contrast(a: Color, b: Color): Float {
        val (dark, light) = listOf(a.luminance(), b.luminance()).sorted()
        return (light + 0.05f) / (dark + 0.05f)
    }

    @Test
    fun `words and marks can be read on paper of every colour`() = SampleThemes.forEach { theme ->
        val colors = theme.colors
        SystemHues.forEach { hue ->
            val paper = colors.paper(hue)
            listOf(colors.textPrimary, colors.textSecondary).forEach { ink ->
                assertTrue("${theme.id} $hue ${contrast(ink, paper)}", contrast(ink, paper) >= 4.5f)
            }
            assertTrue("${theme.id} mark $hue ${contrast(colors.ringFor(hue), paper)}", contrast(colors.ringFor(hue), paper) >= 3f)
        }
    }

    @Test
    fun `white words can be read on every solid block`() = (SystemHues + Color.Yellow + Color.White).forEach { hue ->
        assertTrue("$hue ${contrast(Color.White, hue.asWordFace())}", contrast(Color.White, hue.asWordFace()) >= 4.5f)
    }

    private val clear = 0x00000000
    private val white = 0xFFFFFFFF.toInt()
    private val black = 0xFF000000.toInt()
    private val red = 0xFFCC2222.toInt()

    @Test
    fun `an icon that reaches every edge needs nothing behind it`() =
        assertEquals(IconGround.None, groundFor(IntArray(8) { white }, IntArray(9) { white }))

    @Test
    fun `an icon with a shape of its own gets something it stands out on`() {
        val corners = IntArray(8) { if (it < 4) clear else red }
        assertEquals(IconGround.Paper, groundFor(corners, IntArray(9) { red }))
        assertEquals(IconGround.Strong, groundFor(corners, IntArray(9) { if (it < 3) clear else white }))
        assertEquals(IconGround.Pale, groundFor(corners, IntArray(9) { black }))
        assertEquals(IconGround.Paper, groundFor(corners, IntArray(9) { clear }))
    }
}
