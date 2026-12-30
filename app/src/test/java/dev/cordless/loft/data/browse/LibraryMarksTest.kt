package dev.cordless.loft.data.browse

import dev.cordless.loft.core.settings.LoftJson
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Test

class LibraryMarksTest {
    private fun LibraryMarks.made(name: String): Pair<LibraryMarks, String> {
        val (marks, result) = create(name)
        return marks to (result as CollectionResult.Done).id
    }

    @Test
    fun `favourites and hidden games are kept by id`() {
        val marks = LibraryMarks().withFavourite("a", true).withFavourite("b", true).withFavourite("a", false).withHidden("c", true)
        assertEquals(setOf("b"), marks.favourites)
        assertEquals(setOf("c"), marks.hidden)
        assertSame(marks, marks.withFavourite("b", true))
        assertEquals(emptySet<String>(), marks.withHidden("c", false).hidden)
    }

    @Test
    fun `a collection can be made, renamed and removed`() {
        val (one, id) = LibraryMarks().made("  Rainy \n days ")
        assertEquals("Rainy days", one.collection(id)?.name)
        val (renamed, result) = one.rename(id, "Sunny days")
        assertEquals(CollectionResult.Done(id), result)
        assertEquals("Sunny days", renamed.collection(id)?.name)
        assertEquals(emptyList<GameCollection>(), renamed.without(id).collections)
        // A new collection never gets the id of one that was removed.
        assertEquals(false, renamed.without(id).made("Other").second == id)
    }

    @Test
    fun `names must say something and be different`() {
        val (marks, id) = LibraryMarks().made("Rainy days")
        assertEquals(CollectionResult.NameEmpty, marks.create(" \t").second)
        assertEquals(CollectionResult.NameTaken, marks.create("rainy  DAYS").second)
        assertEquals(CollectionResult.Done(id), marks.rename(id, "RAINY DAYS").second)
        assertEquals(CollectionResult.Missing, marks.rename("nope", "Other").second)
    }

    @Test
    fun `games are added once, removed and put in order`() {
        val (made, id) = LibraryMarks().made("Mix")
        val marks = made.withGames(id, listOf("a", "b")).withGames(id, listOf("b", "c"))
        assertEquals(listOf("a", "b", "c"), marks.collection(id)?.games)
        assertEquals(listOf("c", "a", "b"), marks.moveGame(id, "c", before = "a").collection(id)?.games)
        assertEquals(listOf("b", "c", "a"), marks.moveGame(id, "a", before = null).collection(id)?.games)
        assertSame(marks, marks.moveGame(id, "a", before = "a"))
        assertSame(marks, marks.moveGame(id, "x", before = "a"))
        assertEquals(listOf("a", "c"), marks.withoutGames(id, listOf("b")).collection(id)?.games)
        assertSame(marks, marks.withGames("nope", listOf("a")))
    }

    @Test
    fun `collections can be put in order`() {
        val (one, a) = LibraryMarks().made("A")
        val (two, b) = one.made("B")
        val (three, c) = two.made("C")
        assertEquals(listOf(c, a, b), three.moveCollection(c, before = a).collections.map { it.id })
        assertEquals(listOf(b, c, a), three.moveCollection(a, before = null).collections.map { it.id })
    }

    @Test
    fun `everything survives being saved and read again`() {
        val (made, id) = LibraryMarks().withFavourite("a", true).withHidden("z", true).made("伝説")
        val marks = made.withGames(id, listOf("a", "b"))
        val text = LoftJson.encodeToString(LibraryMarks.serializer(), marks)
        assertEquals(marks, LoftJson.decodeFromString(LibraryMarks.serializer(), text))
    }

    @Test
    fun `a game keeps the date it was first seen, also after being away`() {
        val first = AddedGames().withScan(listOf("a", "b"), 100)
        val second = first.withScan(listOf("b", "c"), 200)
        val third = second.withScan(listOf("a", "b", "c"), 300)
        assertSame(second, third)
        assertEquals(100L, third.addedAt("a"))
        assertEquals(200L, third.addedAt("c"))
        assertEquals(null, third.addedAt("x"))
    }

    @Test
    fun `games that are long gone are forgotten before the file grows without end`() {
        var added = AddedGames()
        repeat(5) { round -> added = added.withScan((1..10).map { "$round-$it" }, round.toLong(), keepGone = 15) }
        assertEquals(25, added.scans.sumOf { it.games.size })
        assertEquals(4L, added.addedAt("4-1"))
        assertEquals(null, added.addedAt("0-1"))
    }
}
