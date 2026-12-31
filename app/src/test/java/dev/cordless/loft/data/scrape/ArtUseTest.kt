package dev.cordless.loft.data.scrape

import org.junit.Assert.assertEquals
import org.junit.Test

class ArtUseTest {
    private fun picture(id: String, system: String, bytes: Long, source: ArtSource = ArtSource.SteamGridDb) =
        CachedMedia(id, system, MediaKind.Cover, "$system/$id", bytes, source = source)

    @Test
    fun `room is told for everything and per platform, the largest first`() {
        val use = artUse(listOf(picture("a", "nes", 10), picture("b", "psx", 70), picture("c", "nes", 20), picture("d", "gba", 30)))
        assertEquals(130, use.total.bytes)
        assertEquals(4, use.total.files)
        assertEquals("the same room goes by name", listOf("psx", "gba", "nes"), use.systems.map { it.first })
        assertEquals(30, use.of("nes").bytes)
        assertEquals(use.total, use.of(null))
        assertEquals(ArtRoom(), use.of("snes"))
    }

    @Test
    fun `what the player chose is counted apart and is not what a plain clear gives back`() {
        val use = artUse(listOf(picture("a", "nes", 10), picture("b", "nes", 5, ArtSource.Player), picture("c", "nes", 7, ArtSource.Folder)))
        val room = use.of("nes")
        assertEquals(1, room.own)
        assertEquals(17, room.clearableBytes)
        assertEquals(2, room.clearable)
    }

    @Test
    fun `nothing stored is nothing to clear`() {
        assertEquals(ArtUse(), artUse(emptyList()))
        assertEquals(0, ArtUse().total.clearable)
    }
}
