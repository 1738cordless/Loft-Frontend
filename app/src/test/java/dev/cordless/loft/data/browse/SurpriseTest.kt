package dev.cordless.loft.data.browse

import dev.cordless.loft.data.play.HOUR
import dev.cordless.loft.data.play.PlayHistory
import dev.cordless.loft.data.play.at
import dev.cordless.loft.data.play.played
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class SurpriseTest {
    private val now = at("2026-03-10T20:00")
    private val games = List(8) { "g$it" }

    @Test
    fun `there is always a game while there is any`() {
        assertNull(surprise(emptyList(), PlayHistory(), emptyList(), now))
        assertEquals("only", surprise(listOf("only"), PlayHistory(), listOf("only"), now))
        repeat(200) { assertTrue(surprise(games, PlayHistory(), emptyList(), now, Random(it)) in games) }
    }

    @Test
    fun `nothing comes twice before everything had its turn`() {
        val shown = mutableListOf<String>()
        repeat(8) { shown += surprise(games, PlayHistory(), shown, now, Random(it))!! }
        assertEquals(games.toSet(), shown.toSet())
        repeat(50) { assertNotEquals("not the same again right after", shown.last(), surprise(games, PlayHistory(), shown, now, Random(it))) }
    }

    @Test
    fun `what was not played lately comes up more often, and nothing never`() {
        val plays = played(Triple("g0", at("2026-03-10T12:00"), HOUR), Triple("g1", at("2025-06-01T12:00"), HOUR))
        val random = Random(1)
        val counts = List(6000) { surprise(listOf("g0", "g1", "g2"), plays, emptyList(), now, random)!! }.groupingBy { it }.eachCount()
        assertTrue(counts.getValue("g0") in 300..700)
        assertTrue(counts.getValue("g1") > 4 * counts.getValue("g0"))
        assertTrue(counts.getValue("g2") > 4 * counts.getValue("g0"))
    }

    @Test
    fun `a play in the future counts as just now`() {
        val plays = played(Triple("g0", at("2031-01-01T12:00"), HOUR))
        val random = Random(2)
        val counts = List(700) { surprise(listOf("g0", "g1"), plays, emptyList(), now, random)!! }.count { it == "g0" }
        assertTrue(counts in 50..160)
    }
}
