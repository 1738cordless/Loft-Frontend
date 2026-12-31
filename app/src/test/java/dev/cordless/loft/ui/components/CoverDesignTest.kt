package dev.cordless.loft.ui.components

import androidx.compose.ui.graphics.Color
import dev.cordless.loft.data.catalog.Game
import dev.cordless.loft.ui.screens.systems.WORD_CONTRAST
import dev.cordless.loft.ui.screens.systems.contrast
import dev.cordless.loft.ui.theme.SampleThemes
import dev.cordless.loft.ui.theme.SystemHues
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CoverDesignTest {
    @Test
    fun `a game keeps its cover however its title is written`() {
        assertEquals(CoverDesign.of("Moss Kingdom"), CoverDesign.of(" moss kingdom "))
    }

    @Test
    fun `games of a series do not look alike side by side`() {
        val series = (1..9).map { CoverDesign.of("Night Ferry $it") }
        series.zipWithNext().forEach { (a, b) -> assertTrue("$a $b", a != b) }
    }

    @Test
    fun `every design is used, and titles of any script have one`() {
        assertEquals(CoverDesign.entries.toSet(), (1..200).map { CoverDesign.of("Game ${it * 7} of the north") }.toSet())
        listOf("", "ゼルダ", "🎮", "x".repeat(500)).forEach { CoverDesign.of(it) }
    }

    @Test
    fun `white words read on both colours of every cover`() {
        val misses = SampleThemes.flatMap { theme ->
            SystemHues.flatMap { hue ->
                val (ground, shape) = theme.colors.coverInks(hue, isBright = false)
                (ground + shape).map { contrast(Color.White, it) }.filter { it < WORD_CONTRAST }.map { "${theme.id} $hue: $it" }
            }
        }
        assertTrue(misses.take(20).joinToString("\n"), misses.isEmpty())
    }
}
