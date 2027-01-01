package dev.cordless.loft.ui.screens.home.widgets

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AppWashTest {
    @Test
    fun `overlapping samples soften a hard colour boundary without losing both sides`() {
        val wash = appWash(Color.Black) { x, _ -> if (x < 0.5f) Color.Red else Color.Blue }
        val left = wash.first()
        val middle = wash[wash.size / 2]
        val right = wash.last()
        assertTrue(left.red > middle.red && middle.red > right.red)
        assertTrue(left.blue < middle.blue && middle.blue < right.blue)
    }

    @Test
    fun `cutouts do not introduce black fringes and empty icons keep the fallback`() {
        val solid = appWash(Color.Blue) { _, _ -> Color.Green }
        val cutout = appWash(Color.Blue) { x, _ -> if (x in 0.3f..0.7f) Color.Green else Color.Transparent }
        assertEquals(solid, cutout)
        assertTrue(appWash(Color.Blue) { _, _ -> Color.Transparent }.all { it == Color.Blue })
    }

    @Test
    fun `white lettering stays readable over the brightest samples`() {
        val wash = appWash(Color.Yellow) { _, _ -> Color.White }
        assertTrue(wash.all { it.alpha == 1f && 1.05f / (it.luminance() + 0.05f) >= 4.5f })
    }
}