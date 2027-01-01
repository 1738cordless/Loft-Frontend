package dev.cordless.loft.ui.screens.home.widgets

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PictureLooksTest {
    private val look = PictureLook(first = "a", more = listOf("b", "c"), caption = "Trip")
    private val book = PictureLooks.Book(mapOf("t1" to look, "t2" to PictureLook(first = "gone", more = listOf("d"))))

    @Test
    fun `a tile from before looks as it always did`() {
        assertEquals(PictureLook(first = "x"), lookFor(PictureLooks.Book(), "old", "x"))
        assertFalse(PictureLook().whole)
        assertEquals(PictureStage.Framed, PictureLook().stage)
    }

    @Test
    fun `a new first picture keeps the others`() {
        assertEquals(look.copy(first = "new"), lookFor(book, "t1", "new"))
    }

    @Test
    fun `tiles that are gone take their looks with them`() {
        assertEquals(setOf("t1"), keptLooks(book, setOf("a")).looks.keys)
    }

    @Test
    fun `pictures take turns and come round again`() {
        assertEquals(listOf(0, 0, 1, 2, 0), listOf(0L, 9_999, 10_000, 20_000, 30_000).map { turnOf(3, 10, it) })
        assertEquals(0, turnOf(1, 10, 55_000))
        assertEquals(1, untilNext(10, 9_999))
        assertEquals(10_000, untilNext(10, 20_000))
    }

    @Test
    fun `a picture fills or fits its room and the kept part stays in sight`() {
        val spot = Spot()
        spot.place(100f, 100f, 200f, 100f, whole = false)
        assertEquals(listOf(-50f, 0f, 200f, 100f), listOf(spot.left, spot.top, spot.wide, spot.high))
        spot.place(100f, 100f, 200f, 100f, whole = false, x = 0f)
        assertEquals(0f, spot.left, 0.01f)
        spot.place(100f, 100f, 200f, 100f, whole = true)
        assertEquals(listOf(0f, 25f, 100f, 50f), listOf(spot.left, spot.top, spot.wide, spot.high))
    }

    @Test
    fun `native animation frames keep their pixel size even with an odd crop`() {
        val spot = Spot()
        for (room in listOf(1920f, 1279f)) {
            spot.place(room, 1080f, 1920f, 1080f, whole = false)
            assertEquals(1920, spot.rightPx - spot.leftPx)
            assertEquals(1080, spot.bottomPx - spot.topPx)
            assertTrue(spot.leftPx <= 0 && spot.rightPx >= room)
        }
    }

    @Test
    fun `films are known by their name`() {
        assertTrue(isFilm("abc.film"))
        assertFalse(isFilm("abc"))
    }
}
