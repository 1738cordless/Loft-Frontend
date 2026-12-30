package dev.cordless.loft.data.scrape

import org.junit.Assert.assertEquals
import org.junit.Test

class ArtworkSelectionTest {
    @Test fun `an explicit cover-only run cannot download backgrounds or unrelated media`() {
        val chosen = requestedArt(setOf(MediaKind.Cover, MediaKind.Video, MediaKind.Manual))
        assertEquals(setOf(MediaKind.Cover), chosen)
        assertEquals(emptySet<MediaKind>(), requestedArt(emptySet()))
        assertEquals(listOf(MediaKind.Cover, MediaKind.Icon, MediaKind.Logo, MediaKind.Hero), requestedArt(MediaKind.entries.toSet()).toList())
    }

    @Test fun `platform art and all its games are distinct even for an identical title`() {
        val platform = ArtworkTarget("switch", "Switch")
        val game = ArtworkTarget("switch", "Switch", "f00d")
        assertEquals("platform-switch", platform.id)
        assertEquals("f00d", game.id)
        assertEquals(true, platform.platform)
        assertEquals(false, game.platform)
    }
}
